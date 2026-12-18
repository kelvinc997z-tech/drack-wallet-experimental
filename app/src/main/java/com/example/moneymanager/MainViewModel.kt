package com.example.moneymanager

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.notification.ReminderScheduler
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

data class CategoryExpenseItem(
    val category: Category,
    val totalAmount: Long,
    val percentage: Float,
    val count: Int
)

sealed interface AiAnalysisState {
    data object Idle : AiAnalysisState
    data object Loading : AiAnalysisState
    data class Success(
        val healthStatus: String,
        val savingsRate: String,
        val summary: String,
        val topCategoryObservations: List<String>,
        val recommendations: List<String>,
        val generatedAt: Long = System.currentTimeMillis(),
        val v2: KleponV2Ui? = null
    ) : AiAnalysisState
    data class Error(val message: String) : AiAnalysisState
}

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class Deleted(val txs: List<TxEntity>) : UiEvent
}

data class PocketUi(
    val p: PocketEntity,
    val balance: Long,      // sesuai mode: sampai akhir bulan terpilih ATAU total keseluruhan
    val monthMove: Long,    // gerakan di bulan terpilih
    val available: Long     // saldo saat ini (semua waktu), dipakai untuk validasi tarik
)

data class UiState(
    val month: YearMonth = YearMonth.now(),
    val offset: Int = 0,
    val allTime: Boolean = false,
    val accounts: List<Pair<AccountEntity, Long>> = emptyList(),          // hanya yang aktif
    val archivedAccounts: List<Pair<AccountEntity, Long>> = emptyList(),
    val accountTotal: Long = 0,
    val pockets: List<PocketUi> = emptyList(),
    val pocketTotal: Long = 0,
    val pocketMonthMove: Long = 0,
    val pocketAllTime: Long = 0,
    val wealth: Long = 0,
    val income: Long = 0,
    val expense: Long = 0,
    val monthTx: List<TxEntity> = emptyList(),
    val recent: List<TxEntity> = emptyList(),
    /** Per rekening: keluar minggu ini + saldo 30 hari (tumpukan kartu). */
    val cardStats: Map<Long, CardStats> = emptyMap()
)

/**
 * Dispatcher untuk hitungan berat atas seluruh data (saldo, tren, deteksi rutin), supaya tidak jalan di
 * jalur tampilan. Tes boleh menggantinya agar hasil langsung tersedia.
 */
internal object Compute {
    @Volatile var dispatcher: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.Default
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val appDb = AppDb.build(app)
    private val dao = appDb.dao()
    private val offset = MutableStateFlow(0)
    private val allTime = MutableStateFlow(false)
    private val zone = ZoneId.systemDefault()
    private val writeLock = Mutex() // cegah dobel-tap / balapan saat validasi saldo lalu menulis

    private val prefs = app.getSharedPreferences("finease_prefs", Context.MODE_PRIVATE)
    private val _hide = MutableStateFlow(prefs.getBoolean("hide_balance", false))
    val hideBalance: StateFlow<Boolean> = _hide.asStateFlow()
    fun toggleHide() {
        val v = !_hide.value
        _hide.value = v
        prefs.edit().putBoolean("hide_balance", v).apply()
    }

    /**
     * Satu aliran tabel transaksi untuk semua pemakai di ViewModel (saldo, widget, daftar, tren, deteksi rutin).
     * Sebelumnya tiap pemakai membuka query SELECT * sendiri, jadi satu perubahan memicu beberapa kali baca penuh.
     */
    private val txsShared: SharedFlow<List<TxEntity>> = dao.txs()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()
    private fun reject(c: Check): Boolean {
        if (c is Check.Error) { _events.tryEmit(UiEvent.Message(c.message)); return true }
        return false
    }

    init {
        viewModelScope.launch {
            // Data bawaan hanya untuk mode tamu. Bila sudah masuk akun, data datang dari cloud
            // (CloudSync melengkapi data bawaan sendiri bila akun masih kosong).
            val signedIn = Supa.currentUser() != null
            if (!signedIn) LocalDataLock.mutex.withLock { LocalData.seedDefaultsIfEmpty(dao) }
        }
        repairDebtLinks()
        viewModelScope.launch {
            dao.categories().collect { list ->
                CategoryRegistry.all = if (list.isEmpty()) DEFAULT_CATEGORIES
                else list.map { Category(it.id, it.name, Color(it.color), it.isIncome, it.icon, it.isArchived) }
            }
        }
        viewModelScope.launch {
            processDueRecurringTransactions()
        }
        // Perbarui widget layar utama setiap data berubah (dijeda sebentar agar tidak berulang-ulang)
        viewModelScope.launch {
            combine(listOf(dao.accounts(), dao.pockets(), txsShared, _hide, dao.spendLimits(), dao.remindersAll(), dao.categories(), dao.holdings())) { Unit }.collectLatest {
                kotlinx.coroutines.delay(1_500)
                DrackWidget.updateAll(getApplication())
            }
        }

    }

    val state: StateFlow<UiState> = combine(
        dao.accounts(), dao.pockets(), txsShared, offset, allTime
    ) { accs, pks, txs, off, all ->
        val ym = YearMonth.now().plusMonths(off.toLong())
        val start = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val accBalAll = accs.map { a -> a to Ledger.accountBalance(a.initialBalance, a.id, txs) }
        val accBal = accBalAll.filter { !it.first.isArchived }
        val pockets = pks.map { p ->
            PocketUi(
                p = p,
                balance = Ledger.pocketBalance(p.id, txs, if (all) Long.MAX_VALUE else end),
                monthMove = txs.filter { it.pocketId == p.id && it.date in start until end }.sumOf { Ledger.pocketDelta(it) },
                available = Ledger.pocketBalance(p.id, txs)
            )
        }
        val monthTx = txs.filter { it.date in start until end }
        val accTotal = accBalAll.sumOf { it.second }
        val pkAll = pockets.sumOf { it.available }
        UiState(
            month = ym, offset = off, allTime = all,
            accounts = accBal, archivedAccounts = accBalAll.filter { it.first.isArchived }, accountTotal = accTotal,
            pockets = pockets,
            pocketTotal = pockets.sumOf { it.balance },
            pocketMonthMove = pockets.sumOf { it.monthMove },
            pocketAllTime = pkAll,
            wealth = accTotal + pkAll,
            income = Ledger.monthIncome(monthTx),
            expense = Ledger.monthExpense(monthTx),
            monthTx = monthTx,
            recent = txs.take(5),
            cardStats = accBalAll.associate { (a, bal) -> a.id to AccountCards.stats(a.id, bal, txs, System.currentTimeMillis(), zone) }
        )
    }.flowOn(Compute.dispatcher) // hitungan seluruh transaksi di luar jalur tampilan
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    // Akun (Supabase Auth)
    private val _user = MutableStateFlow(Supa.currentUser())
    val user: StateFlow<AccountUser?> = _user.asStateFlow()

    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    /** Email yang perlu verifikasi kode OTP sebelum bisa masuk (daftar baru atau masuk dengan email belum terverifikasi). */
    private val _pendingVerifyEmail = MutableStateFlow<String?>(null)
    val pendingVerifyEmail: StateFlow<String?> = _pendingVerifyEmail.asStateFlow()
    fun clearPendingVerify() { _pendingVerifyEmail.value = null }

    /** True setelah status sesi pasti (sesi tersimpan selesai dimuat). Gate "Mulai" hanya boleh tampil setelah ini. */
    private val _authReady = MutableStateFlow(Supa.currentUser() != null)
    val authReady: StateFlow<Boolean> = _authReady.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching {
                Supa.client.auth.sessionStatus.collect { st ->
                    when (st) {
                        is io.github.jan.supabase.auth.status.SessionStatus.Initializing -> Unit
                        is io.github.jan.supabase.auth.status.SessionStatus.Authenticated -> {
                            val u = st.session.user?.let { with(Supa) { it.toAccount() } } ?: Supa.currentUser()
                            if (u != null && u != _user.value) _user.value = u
                            _authReady.value = true
                        }
                        // Refresh token gagal (mis. jaringan): akun tetap dianggap masuk, jangan lempar ke halaman Mulai
                        is io.github.jan.supabase.auth.status.SessionStatus.RefreshFailure -> _authReady.value = true
                        is io.github.jan.supabase.auth.status.SessionStatus.NotAuthenticated -> { _user.value = null; _authReady.value = true }
                    }
                }
            }.onFailure { android.util.Log.w("MainViewModel", "Status akun tidak terbaca", it); _authReady.value = true }
        }
        // Pengaman: jangan menunggu selamanya bila status sesi tidak pernah keluar dari Initializing
        viewModelScope.launch { kotlinx.coroutines.delay(5000); _authReady.value = true }
    }

    // Sinkronisasi cloud (Room ⇄ Supabase) — data yang sama dipakai website & perangkat lain
    private val cloudSync = CloudSync(app, dao, viewModelScope)
    val syncStatus: StateFlow<CloudSync.Status> = cloudSync.status

    init {
        viewModelScope.launch {
            _user.map { it?.uid }.distinctUntilChanged().collect { uid ->
                if (uid != null) {
                    cloudSync.start(uid)
                    saveAccountProfile(_user.value)
                    // Alamat publik DeFi Wallet (tanpa kunci) untuk tampilan pantau di dasbor web
                    com.example.moneymanager.defi.WalletAddressSync.push(getApplication())
                } else cloudSync.stop()
            }
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    /** Pesan error autentikasi yang jelas. */
    private fun authErrorMessage(exc: Throwable, fallback: String): String {
        val code = (exc as? AuthRestException)?.error.orEmpty()
        return when {
            exc is io.github.jan.supabase.exceptions.HttpRequestException || exc is java.io.IOException ->
                tr("Tidak ada koneksi internet. Periksa jaringan lalu coba lagi.")
            code.startsWith("over_") -> tr("Terlalu banyak percobaan. Tunggu beberapa menit lalu coba lagi.")
            code == "user_already_exists" || code == "email_exists" -> tr("Email ini sudah terdaftar. Silakan masuk.")
            code == "weak_password" -> tr("Kata sandi terlalu lemah. Gunakan minimal 6 karakter.")
            code == "email_address_invalid" || code == "validation_failed" -> tr("Format email tidak valid.")
            code == "invalid_credentials" -> tr("Email atau kata sandi tidak sesuai. Pengguna lama dari sebelum pembaruan sistem perlu membuat kata sandi baru lewat \"Lupa kata sandi?\".")
            code == "unexpected_failure" || code == "email_address_not_authorized" || (exc as? AuthRestException)?.description?.contains("sending", true) == true ->
                tr("Server gagal mengirim email kode verifikasi. Ini masalah di sisi server, bukan koneksi Anda. Coba lagi beberapa saat lagi.")
            code == "signup_disabled" -> tr("Pendaftaran akun baru sedang ditutup.")
            else -> fallback
        }
    }

    fun signInWithEmail(email: String, password: String, onSuccess: () -> Unit = {}) {
        _authLoading.value = true
        _authError.value = null
        viewModelScope.launch {
            try {
                Supa.client.auth.signInWith(Email) { this.email = email.trim(); this.password = password }
                _user.value = Supa.currentUser()
                onSuccess()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                if ((e as? AuthRestException)?.error == "email_not_confirmed") {
                    // Email belum terverifikasi: kirim kode baru dan minta kodenya
                    EmailOtpService.pendingEmail = email.trim()
                    _pendingVerifyEmail.value = email.trim()
                    _authError.value = tr("Email belum terverifikasi. Masukkan kode yang kami kirim ke email Anda.")
                } else _authError.value = authErrorMessage(e, tr("Gagal masuk. Periksa koneksi internet Anda."))
            } finally { _authLoading.value = false }
        }
    }

    /** Mencatat akun di tabel profiles (email & nama). Dipanggil setiap akun tersambung; gagal = dicoba saat berikutnya. */
    private fun saveAccountProfile(user: AccountUser?) {
        val u = user ?: return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                Supa.client.from("profiles").upsert(kotlinx.serialization.json.buildJsonObject {
                    put("user_id", kotlinx.serialization.json.JsonPrimitive(u.uid))
                    u.email?.let { put("email", kotlinx.serialization.json.JsonPrimitive(it.take(254))) }
                    u.displayName?.let { put("name", kotlinx.serialization.json.JsonPrimitive(it.take(100))) }
                    put("updated_at", kotlinx.serialization.json.JsonPrimitive(java.time.Instant.now().toString()))
                }) { onConflict = "user_id" }
            }.onFailure { e -> android.util.Log.w("MainViewModel", "Gagal menyimpan profil akun", e) }
        }
    }

    fun signUpWithEmail(email: String, password: String, name: String = "", onSuccess: () -> Unit = {}) {
        _authLoading.value = true
        _authError.value = null
        viewModelScope.launch {
            try {
                val em = email.trim()
                val created = Supa.client.auth.signUpWith(Email, redirectUrl = Supa.WEB_APP) {
                    this.email = em; this.password = password
                    if (name.isNotBlank()) data = kotlinx.serialization.json.buildJsonObject { put("display_name", kotlinx.serialization.json.JsonPrimitive(name.trim().take(60))) }
                }
                // Email sudah terdaftar & terverifikasi: Supabase membalas sukses palsu (identities kosong) tanpa mengirim email
                if (created?.identities?.isEmpty() == true) {
                    _authError.value = tr("Email ini sudah terdaftar. Silakan masuk.")
                    return@launch
                }
                // Supabase sudah mengirim email berisi kode; sesi dibuat setelah kode benar
                EmailOtpService.pendingEmail = em
                EmailOtpService.markSent(em)
                _user.value = Supa.currentUser()
                onSuccess()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                _authError.value = authErrorMessage(e, tr("Gagal mendaftar. Coba lagi sebentar lagi."))
            } finally { _authLoading.value = false }
        }
    }

    fun sendPasswordReset(email: String, onSuccess: () -> Unit = {}) {
        _authLoading.value = true
        _authError.value = null
        viewModelScope.launch {
            try {
                // Tautan membuka dasbor web, tempat kata sandi baru dibuat
                Supa.client.auth.resetPasswordForEmail(email.trim(), redirectUrl = Supa.WEB_APP)
                onSuccess()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                _authError.value = authErrorMessage(e, tr("Gagal mengirim tautan reset kata sandi."))
            } finally { _authLoading.value = false }
        }
    }

    /** Nama panggilan (metadata akun, sama dengan website). */
    fun updateDisplayName(name: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = runCatching {
                Supa.client.auth.updateUser { data = kotlinx.serialization.json.buildJsonObject { put("display_name", kotlinx.serialization.json.JsonPrimitive(name.trim().take(40))) } }
                _user.value = Supa.currentUser()
            }.isSuccess
            onDone(ok)
        }
    }

    private val _signingOut = MutableStateFlow(false)
    val signingOut: StateFlow<Boolean> = _signingOut.asStateFlow()

    /**
     * Keluar dari akun: kirim dulu perubahan yang tertunda, lalu hapus data akun dari HP ini
     * (data tetap aman di cloud dan muncul lagi saat masuk dengan email yang sama).
     */
    fun signOut() {
        if (_signingOut.value) return
        viewModelScope.launch {
            _signingOut.value = true
            try {
                val flushed = cloudSync.flush()
                runCatching { Supa.client.auth.signOut() }
                _user.value = null
                _authError.value = null
                cloudSync.clearAfterSignOut()
                GooseyCenter.toast(
                    if (flushed) tr("Anda sudah keluar. Data akun aman di cloud dan dihapus dari HP ini.")
                    else tr("Anda sudah keluar. Perubahan terakhir akan terkirim saat Anda masuk lagi di HP ini dengan internet.")
                )
            } finally {
                _signingOut.value = false
            }
        }
    }

    fun shift(d: Int) { offset.value = offset.value + d }
    fun resetToCurrentMonth() { offset.value = 0 }
    fun setAllTime(b: Boolean) { allTime.value = b }

    val allTransactions: StateFlow<List<TxEntity>> = txsShared
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Semua penulisan divalidasi di sini (sumber kebenaran) dan diserialkan dengan writeLock.
    fun addTx(
        acc: Long,
        cat: String,
        amount: Long,
        type: TxType,
        note: String,
        date: Long = System.currentTimeMillis(),
        isRecurring: Boolean = false,
        recurringFrequency: String? = null,
        nextRecurringDate: Long? = null,
        isUnlimitedRecurring: Boolean = true
    ) = viewModelScope.launch {
        writeLock.withLock {
            val exists = dao.accountsOnce().any { it.id == acc && !it.isArchived }
            if (reject(Ledger.checkTransaction(amount, exists))) return@withLock
            // Jika kategori adalah pemasukan (misal Gaji, Bonus), pastikan bertipe IN agar saldo rekening tidak minus
            val resolvedType = if (categoryOf(cat).income) TxType.IN else type
            dao.insertTx(
                TxEntity(
                    accountId = acc,
                    categoryId = cat,
                    amount = amount,
                    type = resolvedType,
                    note = note.trim(),
                    date = date,
                    isRecurring = isRecurring,
                    recurringFrequency = recurringFrequency,
                    nextRecurringDate = nextRecurringDate,
                    isUnlimitedRecurring = if (isRecurring) isUnlimitedRecurring else true
                )
            )
        }
    }

    /**
     * Pencatatan langsung dari pulau pencatat otomatis. Mengembalikan null bila belum bisa dicatat tanpa bertanya
     * (rekening asal tidak cocok, kategori tak terpilih, atau nominal ditolak): pemanggil lalu membuka formulir terisi.
     * Hanya dipanggil setelah pengguna menekan "Tambah" di pulau, jadi tetap tidak ada yang tersimpan diam-diam.
     */
    suspend fun quickAddFromOffer(d: NotifDraft, pkg: String, categoryId: String?, at: Long = System.currentTimeMillis()): QuickAdded? {
        val cat = categoryId ?: return null
        return writeLock.withLock {
            val accounts = dao.accountsOnce().filter { !it.isArchived }
            val acc = NotifSources.pickAccount(accounts.map { it.id to it.name }, NotifSources.hintsFor(pkg, d.sourceLabel)) ?: return@withLock null
            if (Ledger.checkTransaction(d.amount, true) !is Check.Ok) return@withLock null
            val type = if (categoryOf(cat).income) TxType.IN else if (d.isExpense) TxType.OUT else TxType.IN
            val entity = TxEntity(accountId = acc, categoryId = cat, amount = d.amount, type = type, note = d.note.trim(), date = at)
            dao.insertTx(entity)
            QuickAdded(entity.id, categoryOf(cat).name, budgetPercentAfter(cat, type))
        }
    }

    /** Persen anggaran bulan ini untuk kategori (batas kategori, atau batas keseluruhan bila kategori tak punya); null bila tak ada batas. */
    private suspend fun budgetPercentAfter(cat: String, type: TxType): Int? {
        if (type != TxType.OUT) return null
        val zone = ZoneId.systemDefault()
        val ym = YearMonth.now(zone)
        val from = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val limits = dao.spendLimitsOnce().filter { it.periodMonth.isBlank() || it.periodMonth == ym.toString() }
        val month = dao.txsOnce().filter { it.type == TxType.OUT && !it.isTransfer && it.date in from until to }
        val catLimit = limits.firstOrNull { it.categoryId == cat }?.monthlyLimit?.takeIf { it > 0 }
        if (catLimit != null) return (month.filter { it.categoryId == cat }.sumOf { it.amount } * 100 / catLimit).toInt()
        val global = limits.firstOrNull { it.categoryId == null }?.monthlyLimit?.takeIf { it > 0 } ?: return null
        return (month.sumOf { it.amount } * 100 / global).toInt()
    }

    /** Urungkan pencatatan dari pulau: hapus transaksi yang baru dibuat. */
    fun undoQuickAdd(txId: Long) = viewModelScope.launch {
        writeLock.withLock { dao.deleteByIds(listOf(txId)) }
    }

    /** Aliran streak pencatatan dari database, tanpa nilai awal untuk deteksi transaksi pertama. */
    val streakUpdates: Flow<Streak> = dao.txDates().map { computeStreak(it) }
    val streak: StateFlow<Streak> = streakUpdates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Streak(0, 0, false))

    // Spend Limit Management (Batas Pengeluaran Bulanan)
    val spendLimit: StateFlow<SpendLimitEntity?> = dao.globalSpendLimit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setSpendLimit(limitAmount: Long) = viewModelScope.launch {
        writeLock.withLock {
            if (limitAmount <= 0) {
                dao.deleteGlobalSpendLimit()
                _events.tryEmit(UiEvent.Message(tr("Batas pengeluaran dinonaktifkan")))
            } else {
                val existing = dao.spendLimitsOnce().firstOrNull { it.categoryId == null }
                if (existing != null) {
                    dao.upsertSpendLimit(existing.copy(monthlyLimit = limitAmount))
                } else {
                    dao.upsertSpendLimit(SpendLimitEntity(categoryId = null, monthlyLimit = limitAmount))
                }
                _events.tryEmit(UiEvent.Message(tr("Batas pengeluaran diatur ke {0}/bulan", limitAmount.rp())))
            }
        }
    }

    fun removeSpendLimit() = viewModelScope.launch {
        writeLock.withLock {
            dao.deleteGlobalSpendLimit()
            _events.tryEmit(UiEvent.Message(tr("Batas pengeluaran dihapus")))
        }
    }

    val allSpendLimits: StateFlow<List<SpendLimitEntity>> = dao.spendLimits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Nama target batas anggaran: kategori, atau "Kategori › Subkategori" bila ID-nya subkategori. */
    private suspend fun budgetTargetName(id: String): String {
        val sub = dao.subcategoriesOnce().firstOrNull { it.id == id }
        return if (sub != null) "${categoryOf(sub.parentCategoryId).name} › ${sub.name}" else categoryOf(id).name
    }

    /** [catId] boleh berupa ID kategori atau ID subkategori (batas khusus subkategori). */
    fun setCategorySpendLimit(catId: String, limitAmount: Long) = viewModelScope.launch {
        writeLock.withLock {
            if (limitAmount <= 0) {
                dao.deleteCategorySpendLimit(catId)
                val catName = budgetTargetName(catId)
                _events.tryEmit(UiEvent.Message(tr("Batas kategori {0} dinonaktifkan", catName)))
            } else {
                val existing = dao.spendLimitsOnce().firstOrNull { it.categoryId == catId }
                if (existing == null && !Pro.allow("Anggaran per kategori")) return@withLock
                if (existing != null) {
                    dao.upsertSpendLimit(existing.copy(monthlyLimit = limitAmount))
                } else {
                    dao.upsertSpendLimit(SpendLimitEntity(categoryId = catId, monthlyLimit = limitAmount))
                }
                val catName = budgetTargetName(catId)
                _events.tryEmit(UiEvent.Message(tr("Batas {0} diatur ke {1}/bulan", catName, limitAmount.rp())))
            }
        }
    }

    fun removeCategorySpendLimit(catId: String) = viewModelScope.launch {
        writeLock.withLock {
            dao.deleteCategorySpendLimit(catId)
            val catName = budgetTargetName(catId)
            _events.tryEmit(UiEvent.Message(tr("Batas kategori {0} dihapus", catName)))
        }
    }

    data class CategoryBudgetProgressItem(
        val category: Category,
        val spent: Long,
        val customLimit: Long?,
        val progress: Float,
        val percentFormatted: String,
        val isOverLimit: Boolean,
        val isNearLimit: Boolean,
        val remaining: Long?,
        val txCount: Int,
        /** Diisi bila baris ini batas khusus sebuah subkategori (category = kategori induknya). */
        val subcategory: SubcategoryEntity? = null
    ) {
        /** ID yang dipakai di SpendLimitEntity.categoryId (kategori atau subkategori). */
        val limitTargetId: String get() = subcategory?.id ?: category.id
        val displayName: String get() = subcategory?.let { "${category.name} › ${it.name}" } ?: category.name
        val displayIcon: String get() = subcategory?.icon?.takeIf { it.isNotBlank() } ?: category.icon
    }

    /**
     * Rincian anggaran per kategori, ditambah baris untuk subkategori yang punya batas khusus.
     * Pengeluaran subkategori = transaksi OUT (bukan transfer) di kategori induknya yang catatannya memuat "[Nama Sub]".
     * Total per kategori tidak berubah (subkategori hanya rincian di dalamnya).
     */
    fun getCategoryBudgetBreakdown(
        monthTx: List<TxEntity>,
        globalLimit: Long?,
        limits: List<SpendLimitEntity>,
        subcategories: List<SubcategoryEntity> = emptyList()
    ): List<CategoryBudgetProgressItem> {
        val expenses = monthTx.filter { it.type == TxType.OUT && !it.isTransfer }
        val categoryExpensesMap = expenses.groupBy { it.categoryId }
        val subById = subcategories.associateBy { it.id }
        val knownCategoryIds = CategoryRegistry.all.map { it.id }.toSet()
        val activeLimits = limits.filter { it.categoryId != null && it.monthlyLimit > 0 }
        // Batas subkategori disimpan dengan ID subkategori; jangan sampai terbaca sebagai kategori "Transfer"
        val isSubLimitId: (String) -> Boolean = { id -> id in subById || (id !in knownCategoryIds && id.startsWith("sub_")) }
        val customLimitsMap = activeLimits.filter { !isSubLimitId(it.categoryId!!) }
            .associate { it.categoryId!! to it.monthlyLimit }
        val subLimits = activeLimits.mapNotNull { l -> subById[l.categoryId!!]?.let { it to l.monthlyLimit } }

        val relevantCategoryIds = (categoryExpensesMap.keys + customLimitsMap.keys).toSet()
        if (relevantCategoryIds.isEmpty() && subLimits.isEmpty()) return emptyList()

        val gLimit = globalLimit ?: 0L

        val categoryItems = relevantCategoryIds.mapNotNull { catId ->
            val cat = categoryOf(catId)
            val txList = categoryExpensesMap[catId] ?: emptyList()
            val spent = txList.sumOf { it.amount }
            val custom = customLimitsMap[catId]

            val progress: Float
            val percentFormatted: String
            val isOver: Boolean
            val isNear: Boolean
            val remaining: Long?

            when {
                custom != null && custom > 0 -> {
                    val ratio = spent.toFloat() / custom
                    isOver = spent > custom
                    isNear = !isOver && ratio >= 0.85f
                    remaining = (custom - spent).coerceAtLeast(0L)
                    progress = ratio.coerceIn(0f, 1f)
                    percentFormatted = "${(ratio * 100).toInt()}%"
                }
                gLimit > 0 -> {
                    val ratio = spent.toFloat() / gLimit
                    isOver = spent > gLimit
                    isNear = !isOver && ratio >= 0.85f
                    remaining = null
                    progress = ratio.coerceIn(0f, 1f)
                    percentFormatted = String.format(Locale.US, "%.1f%%", (spent.toFloat() / gLimit) * 100)
                }
                else -> {
                    val totalExp = expenses.sumOf { it.amount }
                    val ratio = if (totalExp > 0) spent.toFloat() / totalExp else 0f
                    isOver = false
                    isNear = false
                    remaining = null
                    progress = ratio.coerceIn(0f, 1f)
                    percentFormatted = String.format(Locale.US, "%.1f%%", ratio * 100)
                }
            }

            CategoryBudgetProgressItem(
                category = cat,
                spent = spent,
                customLimit = custom,
                progress = progress,
                percentFormatted = percentFormatted,
                isOverLimit = isOver,
                isNearLimit = isNear,
                remaining = remaining,
                txCount = txList.size
            )
        }.sortedWith(
            compareByDescending<CategoryBudgetProgressItem> { it.isOverLimit }
                .thenByDescending { it.customLimit != null }
                .thenByDescending { it.spent }
        )

        val subItemsByParent = subLimits.map { (sub, limit) ->
            val tag = sub.noteTag
            val txList = (categoryExpensesMap[sub.parentCategoryId] ?: emptyList()).filter { it.note.contains(tag) }
            val spent = txList.sumOf { it.amount }
            val ratio = spent.toFloat() / limit
            val isOver = spent > limit
            CategoryBudgetProgressItem(
                category = categoryOf(sub.parentCategoryId),
                spent = spent,
                customLimit = limit,
                progress = ratio.coerceIn(0f, 1f),
                percentFormatted = "${(ratio * 100).toInt()}%",
                isOverLimit = isOver,
                isNearLimit = !isOver && ratio >= 0.85f,
                remaining = (limit - spent).coerceAtLeast(0L),
                txCount = txList.size,
                subcategory = sub
            )
        }.sortedWith(
            compareByDescending<CategoryBudgetProgressItem> { it.isOverLimit }.thenByDescending { it.spent }
        ).groupBy { it.category.id }

        // Baris subkategori ditempatkan tepat di bawah kategori induknya
        val result = ArrayList<CategoryBudgetProgressItem>(categoryItems.size + subLimits.size)
        val placed = HashSet<String>()
        categoryItems.forEach { item ->
            result += item
            subItemsByParent[item.category.id]?.let { result += it; placed += item.category.id }
        }
        subItemsByParent.forEach { (parentId, items) -> if (parentId !in placed) result += items }
        return result
    }

    fun transfer(
        from: Long,
        to: Long,
        amount: Long,
        date: Long = System.currentTimeMillis(),
        note: String = ""
    ) = viewModelScope.launch {
        writeLock.withLock {
            val accs = dao.accountsOnce()
            val src = accs.firstOrNull { it.id == from && !it.isArchived }
            if (src == null || accs.none { it.id == to && !it.isArchived }) {
                _events.tryEmit(UiEvent.Message(tr("Rekening tidak ditemukan"))); return@withLock
            }
            val balance = Ledger.accountBalance(src.initialBalance, from, dao.txsOnce())
            if (reject(Ledger.checkTransfer(from, to, amount, balance))) return@withLock
            val tid = Ledger.newTransferId() // mengikat kedua sisi agar dihapus bersama
            val n = note.trim()
            dao.insertTxs(listOf(
                TxEntity(accountId = from, categoryId = "tf", amount = amount, type = TxType.OUT, note = n.ifBlank { tr("Transfer keluar") }, date = date, isTransfer = true, transferId = tid),
                TxEntity(accountId = to, categoryId = "tf", amount = amount, type = TxType.IN, note = n.ifBlank { tr("Transfer masuk") }, date = date, isTransfer = true, transferId = tid)
            )) // satu insert batch Room = satu transaksi database
        }
    }

    fun addPocket(name: String, goal: Long, icon: String = "") = viewModelScope.launch {
        writeLock.withLock {
            val n = name.trim()
            val existing = state.value.pockets
            if (existing.size >= Pro.FREE_POCKETS && !Pro.allow("Lebih dari 2 kantong")) return@withLock
            when {
                n.isEmpty() -> { _events.tryEmit(UiEvent.Message(tr("Nama kantong wajib diisi"))); return@withLock }
                existing.any { it.p.name.equals(n, ignoreCase = true) } -> { _events.tryEmit(UiEvent.Message(tr("Nama kantong sudah dipakai"))); return@withLock }
                goal < 0 || goal > Ledger.MAX_AMOUNT -> { _events.tryEmit(UiEvent.Message(tr("Target tidak valid"))); return@withLock }
            }
            val palette = listOf(0xFF2DD4BFL, 0xFFFBBF24L, 0xFFA78BFAL, 0xFF5AA9F0L, 0xFFF87171L)
            dao.insertPocket(PocketEntity(name = n, goal = goal, color = palette[existing.size % palette.size], icon = icon.take(16)))
        }
    }

    /** Ganti ikon kantong (kosong = ikon bawaan). */
    fun setPocketIcon(id: Long, icon: String) = viewModelScope.launch {
        writeLock.withLock {
            val p = dao.pocketsOnce().firstOrNull { it.id == id } ?: return@withLock
            dao.insertPockets(listOf(p.copy(icon = icon.take(16))))
        }
    }

    /** Ganti ikon kategori saja (nama & warna tetap). */
    fun setCategoryIcon(id: String, icon: String) = viewModelScope.launch {
        writeLock.withLock {
            val c = dao.categoriesOnce().firstOrNull { it.id == id } ?: return@withLock
            dao.upsertCategory(c.copy(icon = icon.take(16)))
        }
    }

    fun movePocket(pocket: PocketEntity, acc: Long, amount: Long, deposit: Boolean) = viewModelScope.launch {
        writeLock.withLock {
            val a = dao.accountsOnce().firstOrNull { it.id == acc && !it.isArchived }
            if (a == null) { _events.tryEmit(UiEvent.Message(tr("Rekening tidak ditemukan"))); return@withLock }
            val txs = dao.txsOnce()
            val check = Ledger.checkPocketMove(
                deposit, amount,
                accountBalance = Ledger.accountBalance(a.initialBalance, acc, txs),
                pocketAvailable = Ledger.pocketBalance(pocket.id, txs)
            )
            if (reject(check)) return@withLock
            dao.insertTx(TxEntity(
                accountId = acc, categoryId = "tf", amount = amount,
                type = if (deposit) TxType.OUT else TxType.IN,
                note = (if (deposit) tr("Setor ke ") else tr("Tarik dari ")) + pocket.name,
                date = System.currentTimeMillis(), pocketId = pocket.id, isTransfer = true
            ))
        }
    }

    private suspend fun debtOwnedTxIds(): Set<Long> =
        (dao.debtsOnce().flatMap { listOfNotNull(it.linkedTxId, it.settleTxId) } + dao.debtEntriesOnce().mapNotNull { it.txId }).toSet()

    /**
     * Memperbaiki catatan Utang & Piutang yang menunjuk transaksi saldo yang sudah terhapus (sisa versi lama,
     * saat transaksinya masih bisa dihapus dari daftar transaksi). Tautan yatim dilepas supaya catatan tidak
     * mengaku mengubah saldo padahal transaksinya tidak ada, dan tidak menghidupkan transaksi itu lagi saat diubah.
     */
    fun repairDebtLinks() = viewModelScope.launch {
        writeLock.withLock {
            appDb.withTransaction {
                val txIds = dao.txsOnce().map { it.id }.toSet()
                dao.debtsOnce().forEach { d ->
                    val lostOpening = d.linkedTxId != null && d.linkedTxId !in txIds
                    val lostSettle = d.settleTxId != null && d.settleTxId !in txIds
                    if (lostOpening || lostSettle) {
                        dao.upsertDebt(d.copy(
                            linkedTxId = d.linkedTxId.takeIf { !lostOpening }, settleTxId = d.settleTxId.takeIf { !lostSettle },
                            recordToBalance = if (lostOpening) false else d.recordToBalance
                        ))
                    }
                }
                dao.debtEntriesOnce().filter { it.txId != null && it.txId !in txIds }.forEach { dao.upsertDebtEntry(it.copy(txId = null)) }
            }
        }
    }

    /** Menghapus transaksi beserta pasangannya (transfer) lalu memberi kesempatan Urungkan lewat events. */
    fun deleteTx(t: TxEntity) = viewModelScope.launch {
        writeLock.withLock {
            val victims = Ledger.deletionGroup(dao.txsOnce(), t).filterIsInstance<TxEntity>()
            // Transaksi milik Utang & Piutang hanya dihapus lewat menu itu, agar catatan dan saldo tetap sinkron
            val owned = debtOwnedTxIds()
            if (victims.any { it.id in owned }) {
                _events.tryEmit(UiEvent.Message(tr("Transaksi ini milik Utang & Piutang. Hapus dari menu Utang & Piutang.")))
                return@withLock
            }
            dao.deleteByIds(victims.map { it.id })
            _events.tryEmit(UiEvent.Deleted(victims))
        }
    }

    /**
     * Mengubah transaksi biasa (nominal, jenis, kategori, rekening, catatan, tanggal & jam).
     * Transfer antar rekening, gerakan kantong, dan transaksi milik Utang & Piutang tidak bisa diubah di sini
     * (pasangannya bisa tidak sinkron) — hapus lalu catat ulang.
     */
    fun updateTx(t: TxEntity) = viewModelScope.launch {
        writeLock.withLock {
            val old = dao.txById(t.id)
            if (old == null) { _events.tryEmit(UiEvent.Message(tr("Transaksi tidak ditemukan"))); return@withLock }
            if (old.isTransfer || old.transferId != null || old.pocketId != null) {
                _events.tryEmit(UiEvent.Message(tr("Transfer/gerakan kantong tidak bisa diubah, hapus lalu catat ulang")))
                return@withLock
            }
            if (dao.debtsOnce().any { it.linkedTxId == old.id || it.settleTxId == old.id } || dao.debtEntriesOnce().any { it.txId == old.id }) {
                _events.tryEmit(UiEvent.Message(tr("Transaksi ini milik Utang & Piutang. Ubah dari menu Utang & Piutang.")))
                return@withLock
            }
            // Rekening harus ada dan aktif (rekening lama yang sudah diarsipkan tetap boleh dipertahankan)
            val exists = dao.accountsOnce().any { it.id == t.accountId && (!it.isArchived || it.id == old.accountId) }
            if (reject(Ledger.checkTransaction(t.amount, exists))) return@withLock
            val resolvedType = if (categoryOf(t.categoryId).income) TxType.IN else t.type
            dao.updateTx(
                old.copy(
                    accountId = t.accountId,
                    categoryId = t.categoryId,
                    amount = t.amount,
                    type = resolvedType,
                    note = t.note.trim().take(1000),
                    date = t.date
                )
            )
            _events.tryEmit(UiEvent.Message(tr("Transaksi diperbarui")))
        }
    }

    // ---------------- Rekening: tambah / ubah / arsip / hapus ----------------
    fun addAccount(name: String, initial: Long, type: String = "BANK", icon: String = "", credit: CreditInput? = null) = viewModelScope.launch {
        writeLock.withLock {
            val n = Ledger.cleanName(name)
            val accs = dao.accountsOnce()
            // Paket Gratis: maks. 3 rekening aktif, rekening investasi khusus Pro
            if (type == "INVESTASI" && !Pro.allow("Investasi")) return@withLock
            if (accs.count { !it.isArchived } >= Pro.FREE_ACCOUNTS && !Pro.allow("Lebih dari 3 rekening")) return@withLock
            if (reject(Ledger.checkName(tr("Nama rekening"), n, accs.map { it.name }))) return@withLock
            // Kartu kredit boleh mulai dengan pemakaian (saldo negatif)
            val isCard = AccountType.from(type) == AccountType.KARTU_KREDIT
            if (reject(Ledger.checkInitialBalance(initial, allowNegative = isCard))) return@withLock
            if (isCard && credit != null && credit.limit > 0 && reject(CreditCards.checkLimit(credit.limit))) return@withLock
            val acc = AccountEntity(name = n, initialBalance = initial, type = type, icon = icon.take(16))
            dao.insertAccount(acc)
            if (isCard && credit != null) dao.upsertCreditCard(CreditCardEntity(acc.id, credit.limit, credit.dueDay.coerceIn(0, 31)))
            _events.tryEmit(UiEvent.Message(tr("Rekening \"{0}\" ditambahkan", n)))
        }
    }

    fun updateAccount(id: Long, name: String, initial: Long, type: String = "BANK", icon: String? = null, credit: CreditInput? = null) = viewModelScope.launch {
        writeLock.withLock {
            val n = Ledger.cleanName(name)
            val accs = dao.accountsOnce()
            val old = accs.firstOrNull { it.id == id } ?: return@withLock
            if (reject(Ledger.checkName(tr("Nama rekening"), n, accs.filter { it.id != id }.map { it.name }))) return@withLock
            val isCard = AccountType.from(type) == AccountType.KARTU_KREDIT
            if (reject(Ledger.checkInitialBalance(initial, allowNegative = isCard))) return@withLock
            if (isCard && credit != null && credit.limit > 0 && reject(CreditCards.checkLimit(credit.limit))) return@withLock
            dao.updateAccount(old.copy(name = n, initialBalance = initial, type = type, icon = icon?.take(16) ?: old.icon))
            if (isCard && credit != null) dao.upsertCreditCard(CreditCardEntity(id, credit.limit, credit.dueDay.coerceIn(0, 31)))
            // Jenis diubah dari kartu kredit: buang pengaturan & cicilannya
            if (!isCard) { dao.deleteCreditCard(id); dao.deleteInstallmentsOf(id) }
        }
    }

    fun setAccountArchived(id: Long, archived: Boolean) = viewModelScope.launch {
        writeLock.withLock {
            val accs = dao.accountsOnce()
            val a = accs.firstOrNull { it.id == id } ?: return@withLock
            if (archived) {
                val bal = Ledger.accountBalance(a.initialBalance, id, dao.txsOnce())
                if (reject(Ledger.checkArchiveAccount(bal, accs.count { !it.isArchived }))) return@withLock
            }
            dao.updateAccount(a.copy(isArchived = archived))
        }
    }

    fun deleteAccount(id: Long) = viewModelScope.launch {
        writeLock.withLock {
            val accs = dao.accountsOnce()
            val a = accs.firstOrNull { it.id == id } ?: return@withLock
            val check = Ledger.checkDeleteAccount(dao.txCountForAccount(id), accs.count { !it.isArchived }, !a.isArchived)
            if (reject(check)) return@withLock
            dao.deleteAccountById(id)
            dao.deleteCreditCard(id); dao.deleteInstallmentsOf(id)
        }
    }

    // ---------------- Kartu kredit & cicilan ----------------
    val creditCards: StateFlow<List<CreditCardEntity>> = dao.creditCards().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val installments: StateFlow<List<InstallmentEntity>> = dao.installments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveInstallment(accountId: Long, name: String, monthly: Long, months: Int, startDate: Long) = viewModelScope.launch {
        writeLock.withLock {
            val n = name.trim().take(60)
            if (reject(CreditCards.checkInstallment(n, monthly, months))) return@withLock
            dao.upsertInstallment(InstallmentEntity(accountId = accountId, name = n, monthlyAmount = monthly, months = months, startDate = startDate))
        }
    }

    fun deleteInstallment(id: Long) = viewModelScope.launch { writeLock.withLock { dao.deleteInstallment(id) } }

    // ---------------- Pelacak aset kripto/ETF/saham ----------------
    val holdings: StateFlow<List<HoldingEntity>> = dao.holdings().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** qty berupa teks pengguna ("0,0025"); disimpan sebagai string desimal kanonik. */
    fun saveHolding(id: Long?, kind: String, symbol: String, name: String, qty: String, avgCost: Long) = viewModelScope.launch {
        if (!Pro.allow("Investasi")) return@launch
        val sym = Holdings.normSymbol(symbol)
        val q = Holdings.normQty(qty)
        when {
            kind !in Holdings.KINDS || sym == null -> _events.tryEmit(UiEvent.Message(tr("Simbol tidak valid (huruf besar/angka, maks. 20)")))
            q == null -> _events.tryEmit(UiEvent.Message(tr("Jumlah harus lebih dari 0 (maks. 10 angka desimal)")))
            avgCost < 0 || avgCost > Ledger.MAX_AMOUNT -> _events.tryEmit(UiEvent.Message(tr("Harga beli tidak valid")))
            else -> {
                dao.insertHoldings(listOf(HoldingEntity(id = id ?: LocalIds.next(), kind = kind, symbol = sym, name = name.trim().take(60), qty = q, avgCost = avgCost)))
                _events.tryEmit(UiEvent.Message(tr("{0} disimpan", sym)))
            }
        }
    }

    fun deleteHolding(id: Long) = viewModelScope.launch { dao.deleteHoldingById(id) }

    // ---------------- Kategori custom ----------------
    fun addCategory(name: String, income: Boolean, color: Long, icon: String = "") = viewModelScope.launch {
        writeLock.withLock {
            val n = Ledger.cleanName(name)
            val cats = dao.categoriesOnce()
            if (reject(Ledger.checkName(tr("Nama kategori"), n, cats.filter { it.isIncome == income }.map { it.name }))) return@withLock
            dao.upsertCategory(CategoryEntity("c_" + Ledger.shortId(), n, color, income, false, (cats.maxOfOrNull { it.sortOrder } ?: 0) + 1, icon = icon))
        }
    }

    /**
     * Kategori yang diketik sendiri di layar Catat Transaksi: memakai kategori yang namanya sama (tanpa beda huruf
     * besar/kecil, termasuk yang diarsipkan → diaktifkan lagi), atau membuat kategori baru. [onReady] menerima ID-nya.
     */
    fun categoryFromTyped(name: String, income: Boolean, onReady: (String) -> Unit) = viewModelScope.launch {
        val n = Ledger.cleanName(name).take(60)
        if (n.isEmpty()) return@launch
        val id = writeLock.withLock {
            val cats = dao.categoriesOnce()
            val existing = cats.firstOrNull { it.isIncome == income && it.name.equals(n, ignoreCase = true) }
            when {
                existing == null -> {
                    val palette = listOf(0xFFF59E0BL, 0xFF22C55EL, 0xFF3B82F6L, 0xFFEC4899L, 0xFF8B5CF6L, 0xFF14B8A6L, 0xFFF97316L, 0xFF06B6D4L)
                    val newId = "c_" + Ledger.shortId()
                    dao.upsertCategory(CategoryEntity(newId, n, palette[cats.size % palette.size], income, false,
                        (cats.maxOfOrNull { it.sortOrder } ?: 0) + 1, icon = ""))
                    newId
                }
                existing.isArchived -> { dao.upsertCategory(existing.copy(isArchived = false)); existing.id }
                else -> existing.id
            }
        }
        onReady(id)
    }

    fun updateCategory(id: String, name: String, color: Long, icon: String = "") = viewModelScope.launch {
        writeLock.withLock {
            val n = Ledger.cleanName(name)
            val cats = dao.categoriesOnce()
            val old = cats.firstOrNull { it.id == id } ?: return@withLock
            val others = cats.filter { it.id != id && it.isIncome == old.isIncome }.map { it.name }
            if (reject(Ledger.checkName(tr("Nama kategori"), n, others))) return@withLock
            dao.upsertCategory(old.copy(name = n, color = color, icon = icon))
        }
    }

    fun setCategoryArchived(id: String, archived: Boolean) = viewModelScope.launch {
        writeLock.withLock {
            val cats = dao.categoriesOnce()
            val c = cats.firstOrNull { it.id == id } ?: return@withLock
            if (archived && reject(Ledger.checkArchiveCategory(cats.count { it.isIncome == c.isIncome && !it.isArchived }))) return@withLock
            dao.upsertCategory(c.copy(isArchived = archived))
        }
    }

    /** Jumlah transaksi & pengingat yang memakai kategori (untuk menu tekan lama). */
    suspend fun categoryUsage(id: String): Pair<Int, Int> = dao.txCountForCategory(id) to dao.reminderCountForCategory(id)

    /**
     * Menghapus kategori yang tidak terpakai beserta subkategori dan batas pengeluarannya.
     * Ditolak bila masih dipakai transaksi/pengingat (arsipkan saja) atau bila tinggal satu kategori aktif.
     */
    fun deleteCategory(id: String, onDeleted: () -> Unit = {}) = viewModelScope.launch {
        val deleted = writeLock.withLock {
            val cats = dao.categoriesOnce()
            val c = cats.firstOrNull { it.id == id } ?: return@withLock false
            if (reject(Ledger.checkDeleteCategory(dao.txCountForCategory(id), dao.reminderCountForCategory(id)))) return@withLock false
            if (!c.isArchived && reject(Ledger.checkArchiveCategory(cats.count { it.isIncome == c.isIncome && !it.isArchived }))) return@withLock false
            val subIds = dao.subcategoriesOnce().filter { it.parentCategoryId == id }.map { it.id }
            if (subIds.isNotEmpty()) dao.deleteSpendLimitsFor(subIds)
            dao.deleteSubcategoriesOf(id)
            dao.deleteCategorySpendLimit(id)
            dao.deleteCategoryById(id)
            _events.tryEmit(UiEvent.Message(tr("Kategori \"{0}\" dihapus", c.name)))
            true
        }
        if (deleted) onDeleted()
    }

    // ---------------- Subkategori Custom ----------------
    val subcategories: StateFlow<List<SubcategoryEntity>> = dao.subcategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addSubcategory(parentId: String, name: String, icon: String = "") = viewModelScope.launch {
        writeLock.withLock {
            val clean = Ledger.cleanName(name).take(60)
            if (clean.isBlank()) {
                _events.tryEmit(UiEvent.Message(tr("Nama subkategori tidak boleh kosong")))
                return@withLock
            }
            if (clean.contains('[') || clean.contains(']')) {
                _events.tryEmit(UiEvent.Message(tr("Nama subkategori tidak boleh memuat tanda [ atau ]")))
                return@withLock
            }
            val all = dao.subcategoriesOnce()
            val existing = all.filter { it.parentCategoryId == parentId }
            if (existing.any { it.name.equals(clean, ignoreCase = true) }) {
                _events.tryEmit(UiEvent.Message(tr("Subkategori '{0}' sudah ada", clean)))
                return@withLock
            }
            // ID unik antar perangkat (sebelumnya millis % 100000 bisa bentrok)
            var id: String
            do { id = "sub_${parentId.take(40)}_${Ledger.shortId()}" } while (all.any { it.id == id })
            dao.upsertSubcategory(
                SubcategoryEntity(id, parentId, clean, false, (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1, icon = icon.take(16))
            )
            _events.tryEmit(UiEvent.Message(tr("Subkategori '{0}' berhasil ditambahkan", clean)))
        }
    }

    /**
     * Mengubah nama dan/atau ikon subkategori (nama unik di dalam kategori induknya).
     * [icon] null = ikon tidak diubah, "" = kembali ke ikon kategori induk.
     * Bila nama berubah, penanda "[Nama Lama]" di catatan transaksi kategori induk ikut diganti
     * agar riwayat & batas anggaran subkategori tetap terhitung.
     */
    fun updateSubcategory(id: String, name: String, icon: String? = null) = viewModelScope.launch {
        writeLock.withLock {
            val clean = Ledger.cleanName(name).take(60)
            if (clean.isBlank()) {
                _events.tryEmit(UiEvent.Message(tr("Nama subkategori tidak boleh kosong")))
                return@withLock
            }
            if (clean.contains('[') || clean.contains(']')) {
                _events.tryEmit(UiEvent.Message(tr("Nama subkategori tidak boleh memuat tanda [ atau ]")))
                return@withLock
            }
            val all = dao.subcategoriesOnce()
            val old = all.firstOrNull { it.id == id } ?: return@withLock
            if (all.any { it.id != id && it.parentCategoryId == old.parentCategoryId && it.name.equals(clean, ignoreCase = true) }) {
                _events.tryEmit(UiEvent.Message(tr("Subkategori '{0}' sudah ada", clean)))
                return@withLock
            }
            val renamed = clean != old.name
            appDb.withTransaction {
                dao.upsertSubcategory(old.copy(name = clean, icon = icon?.take(16) ?: old.icon))
                if (renamed) {
                    val oldTag = old.noteTag
                    val newTag = "[$clean]"
                    val touched = dao.txsOnce()
                        .filter { it.categoryId == old.parentCategoryId && it.note.contains(oldTag) }
                        .map { it.copy(note = it.note.replace(oldTag, newTag)) }
                    if (touched.isNotEmpty()) dao.insertTxs(touched)
                }
            }
            _events.tryEmit(UiEvent.Message(if (renamed) tr("Subkategori diganti menjadi '{0}'", clean) else tr("Subkategori '{0}' diperbarui", clean)))
        }
    }

    /** Menghapus subkategori beserta batas anggaran khususnya. Catatan transaksi lama tidak diubah. */
    fun deleteSubcategory(id: String) = viewModelScope.launch {
        writeLock.withLock {
            dao.deleteCategorySpendLimit(id)
            dao.deleteSubcategoryById(id)
            _events.tryEmit(UiEvent.Message(tr("Subkategori dihapus")))
        }
    }

    // ---------------- Utang & Piutang ----------------
    val debts: StateFlow<List<DebtEntity>> = dao.debts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun debtTxNote(d: DebtEntity, settle: Boolean): String {
        val label = when {
            d.isDebt && !settle -> "[Utang]"
            d.isDebt -> "[Bayar Utang]"
            !settle -> "[Piutang]"
            else -> "[Piutang Lunas]"
        }
        return (label + " " + d.personName + (if (d.note.isNotBlank()) " · ${d.note}" else "")).take(1000)
    }

    /** Transaksi pembukaan: DEBT = uang masuk ke rekening, LEND = uang keluar dari rekening. */
    private fun debtOpeningTx(d: DebtEntity, accountId: Long, existingId: Long?): TxEntity = TxEntity(
        id = existingId ?: LocalIds.next(),
        accountId = accountId,
        categoryId = "tf",
        amount = d.amount,
        type = if (d.isDebt) TxType.IN else TxType.OUT,
        note = debtTxNote(d, settle = false),
        date = d.date,
        isTransfer = true // perpindahan uang, bukan pemasukan/pengeluaran
    )

    /** Transaksi pelunasan: kebalikan transaksi pembukaan. */
    private fun debtSettleTx(d: DebtEntity, accountId: Long, existingId: Long?, at: Long): TxEntity = TxEntity(
        id = existingId ?: LocalIds.next(),
        accountId = accountId,
        categoryId = "tf",
        amount = d.amount,
        type = if (d.isDebt) TxType.OUT else TxType.IN,
        note = debtTxNote(d, settle = true),
        date = at,
        isTransfer = true
    )

    /**
     * Menambah ([existingId] null) atau mengubah utang/piutang. Bila [recordToBalance] aktif, transaksi saldo
     * rekening ikut dibuat/diperbarui; bila dimatikan, transaksi yang pernah dibuat dihapus.
     */
    fun saveDebt(
        existingId: Long?,
        type: String,
        personName: String,
        amount: Long,
        accountId: Long?,
        date: Long,
        dueDate: Long?,
        note: String,
        recordToBalance: Boolean,
        onSaved: () -> Unit = {}
    ) = viewModelScope.launch {
        val ok = writeLock.withLock {
            val name = Ledger.cleanName(personName).take(100)
            if (name.isEmpty()) { _events.tryEmit(UiEvent.Message(tr("Nama wajib diisi"))); return@withLock false }
            if (amount <= 0 || amount > Ledger.MAX_AMOUNT) { _events.tryEmit(UiEvent.Message(tr("Nominal tidak valid"))); return@withLock false }
            val old = existingId?.let { id -> dao.debtsOnce().firstOrNull { it.id == id } }
            if (existingId != null && old == null) { _events.tryEmit(UiEvent.Message(tr("Data utang/piutang tidak ditemukan"))); return@withLock false }
            val accs = dao.accountsOnce()
            val accValid = accountId != null && accs.any { it.id == accountId && (!it.isArchived || it.id == old?.accountId) }
            if (accountId != null && !accValid) { _events.tryEmit(UiEvent.Message(tr("Rekening tidak ditemukan"))); return@withLock false }
            if (recordToBalance && accountId == null) {
                _events.tryEmit(UiEvent.Message(tr("Pilih rekening untuk mencatat ke saldo"))); return@withLock false
            }
            val base = (old ?: DebtEntity(personName = name, amount = amount, date = date)).copy(
                type = if (type.equals(DEBT_TYPE_LEND, ignoreCase = true)) DEBT_TYPE_LEND else DEBT_TYPE_DEBT,
                personName = name,
                amount = amount,
                accountId = accountId,
                date = date,
                dueDate = dueDate,
                note = note.trim().take(1000),
                recordToBalance = recordToBalance
            )
            appDb.withTransaction {
                var updated = base
                if (recordToBalance && accountId != null) {
                    val opening = debtOpeningTx(updated, accountId, updated.linkedTxId)
                    dao.insertTxs(listOf(opening))
                    updated = updated.copy(linkedTxId = opening.id)
                    if (updated.isSettled && updated.settleTxId != null) { // hanya pelunasan model lama
                        val at = updated.settledAt ?: System.currentTimeMillis()
                        val settle = debtSettleTx(updated, accountId, updated.settleTxId, at)
                        dao.insertTxs(listOf(settle))
                        updated = updated.copy(settleTxId = settle.id)
                    }
                } else {
                    val stale = listOfNotNull(updated.linkedTxId, updated.settleTxId)
                    if (stale.isNotEmpty()) dao.deleteByIds(stale)
                    updated = updated.copy(linkedTxId = null, settleTxId = null)
                }
                // Transaksi cicilan/penambahan mengikuti nama terbaru; saldo berubah bila entri punya rekening
                dao.debtEntriesOnce().filter { it.debtId == updated.id }.forEach { e ->
                    val acc = e.accountId
                    if (acc != null && accs.any { it.id == acc }) { // rekening entri dipilih = saldo ikut berubah
                        val tx = debtEntryTx(updated, e, acc, e.txId)
                        dao.insertTxs(listOf(tx))
                        if (e.txId != tx.id) dao.upsertDebtEntry(e.copy(txId = tx.id))
                    } else if (e.txId != null) {
                        dao.deleteByIds(listOf(e.txId))
                        dao.upsertDebtEntry(e.copy(txId = null))
                    }
                }
                dao.upsertDebt(updated)
            }
            val label = if (base.isDebt) tr("Utang") else tr("Piutang")
            _events.tryEmit(UiEvent.Message(if (old == null) tr("{0} ke {1} {2} dicatat", label, name, amount.rp()) else tr("{0} {1} diperbarui", label, name)))
            true
        }
        if (ok) onSaved()
    }

    /**
     * Tandai lunas / batalkan lunas. Lunas = sisa yang belum dibayar dicatat sebagai satu pembayaran
     * (ikut ke saldo rekening bila "catat ke saldo" aktif). Batalkan = pembayaran pelunas itu dihapus.
     */
    fun setDebtSettled(id: Long, settled: Boolean) = viewModelScope.launch {
        writeLock.withLock {
            val d = dao.debtsOnce().firstOrNull { it.id == id } ?: return@withLock
            if (d.isSettled == settled) return@withLock
            appDb.withTransaction {
                val entries = dao.debtEntriesOnce().filter { it.debtId == id }
                val rawRemaining = d.totalOf(entries) - d.paidOf(entries)
                if (settled) {
                    val now = System.currentTimeMillis()
                    if (rawRemaining > 0) {
                        val acc = d.accountId?.takeIf { a -> dao.accountsOnce().any { it.id == a } }
                        var e = DebtEntryEntity(debtId = id, kind = DEBT_ENTRY_PAY, amount = rawRemaining, accountId = acc, date = now, note = "Pelunasan")
                        if (d.recordToBalance && acc != null) {
                            val tx = debtEntryTx(d, e, acc, null)
                            dao.insertTxs(listOf(tx))
                            e = e.copy(txId = tx.id)
                        }
                        dao.upsertDebtEntry(e)
                    }
                    dao.upsertDebt(d.copy(isSettled = true, settledAt = now))
                } else {
                    d.settleTxId?.let { dao.deleteByIds(listOf(it)) } // pelunasan model lama
                    if (d.settleTxId == null && rawRemaining <= 0) {
                        entries.filter { it.isPayment }.maxByOrNull { it.date }?.let { last ->
                            last.txId?.let { dao.deleteByIds(listOf(it)) }
                            dao.deleteDebtEntryById(last.id)
                        }
                    }
                    dao.upsertDebt(d.copy(isSettled = false, settledAt = null, settleTxId = null))
                }
            }
            val label = if (d.isDebt) tr("Utang") else tr("Piutang")
            _events.tryEmit(UiEvent.Message(if (settled) tr("{0} {1} ditandai lunas", label, d.personName) else tr("{0} {1} aktif kembali", label, d.personName)))
        }
    }

    // ---- Cicilan (bayar sebagian) & penambahan utang/piutang ----
    val debtEntries: StateFlow<List<DebtEntryEntity>> = dao.debtEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Transaksi saldo untuk satu entri: bayar utang = keluar, terima piutang = masuk, tambah utang = masuk, tambah piutang = keluar. */
    private fun debtEntryTx(d: DebtEntity, e: DebtEntryEntity, accountId: Long, existingId: Long?): TxEntity {
        val label = when {
            e.isPayment && d.isDebt -> "[Bayar Utang]"
            e.isPayment -> "[Terima Piutang]"
            d.isDebt -> "[Tambah Utang]"
            else -> "[Tambah Piutang]"
        }
        val moneyIn = if (e.isPayment) !d.isDebt else d.isDebt
        return TxEntity(
            id = existingId ?: LocalIds.next(),
            accountId = accountId,
            categoryId = "tf",
            amount = e.amount,
            type = if (moneyIn) TxType.IN else TxType.OUT,
            note = (label + " " + d.personName + (if (e.note.isNotBlank()) " · ${e.note}" else "")).take(1000),
            date = e.date,
            isTransfer = true
        )
    }

    /**
     * Mencatat pembayaran sebagian ([kind] = PAY, nominal bebas sampai sisa) atau penambahan pokok ([kind] = ADD).
     * Pembayaran yang menghabiskan sisa otomatis menandai lunas; penambahan pada catatan lunas mengaktifkannya lagi.
     */
    fun addDebtEntry(
        debtId: Long,
        kind: String,
        amount: Long,
        accountId: Long?,
        date: Long,
        note: String,
        onSaved: () -> Unit = {}
    ) = viewModelScope.launch {
        val ok = writeLock.withLock {
            val d = dao.debtsOnce().firstOrNull { it.id == debtId }
            if (d == null) { _events.tryEmit(UiEvent.Message(tr("Data utang/piutang tidak ditemukan"))); return@withLock false }
            val pay = !kind.equals(DEBT_ENTRY_ADD, ignoreCase = true)
            if (amount <= 0 || amount > Ledger.MAX_AMOUNT) { _events.tryEmit(UiEvent.Message(tr("Nominal tidak valid"))); return@withLock false }
            val entries = dao.debtEntriesOnce().filter { it.debtId == debtId }
            val rawRemaining = d.totalOf(entries) - d.paidOf(entries)
            if (pay && (d.isSettled || rawRemaining <= 0)) { _events.tryEmit(UiEvent.Message(tr("Catatan ini sudah lunas"))); return@withLock false }
            if (pay && amount > rawRemaining) {
                _events.tryEmit(UiEvent.Message(tr("Pembayaran melebihi sisa {0}", rawRemaining.rp()))); return@withLock false
            }
            val acc = accountId?.takeIf { a -> dao.accountsOnce().any { it.id == a && !it.isArchived } }
            if (accountId != null && acc == null) { _events.tryEmit(UiEvent.Message(tr("Rekening tidak ditemukan"))); return@withLock false }
            appDb.withTransaction {
                var e = DebtEntryEntity(
                    debtId = debtId, kind = if (pay) DEBT_ENTRY_PAY else DEBT_ENTRY_ADD, amount = amount,
                    accountId = acc, date = date, note = note.trim().take(1000)
                )
                if (acc != null) { // rekening dipilih = saldo ikut berubah
                    val tx = debtEntryTx(d, e, acc, null)
                    dao.insertTxs(listOf(tx))
                    e = e.copy(txId = tx.id)
                }
                dao.upsertDebtEntry(e)
                if (pay && amount >= rawRemaining) dao.upsertDebt(d.copy(isSettled = true, settledAt = date))
                else if (!pay && d.isSettled) {
                    d.settleTxId?.let { dao.deleteByIds(listOf(it)) }
                    dao.upsertDebt(d.copy(isSettled = false, settledAt = null, settleTxId = null))
                }
            }
            val label = if (d.isDebt) "utang" else "piutang"
            _events.tryEmit(UiEvent.Message(
                when {
                    pay && amount >= rawRemaining -> tr("{0}: {1} lunas", d.personName, label)
                    pay -> tr("Pembayaran {0} dicatat · sisa {1}", amount.rp(), (rawRemaining - amount).rp())
                    else -> "${label.replaceFirstChar { it.uppercase() }} ${d.personName} bertambah ${amount.rp()}"
                }
            ))
            true
        }
        if (ok) onSaved()
    }

    /** Menghapus satu entri riwayat (beserta transaksi saldonya). Bila sisa muncul lagi, catatan aktif kembali. */
    fun deleteDebtEntry(entryId: Long) = viewModelScope.launch {
        writeLock.withLock {
            val all = dao.debtEntriesOnce()
            val e = all.firstOrNull { it.id == entryId } ?: return@withLock
            val owner = dao.debtsOnce().firstOrNull { it.id == e.debtId }
            if (owner != null && !e.isPayment) {
                // Penambahan yang sudah tertutup pembayaran tidak boleh dihapus: total jadi lebih kecil dari yang dibayar
                val rest = all.filter { it.debtId == owner.id && it.id != entryId }
                if (owner.paidOf(rest) > owner.totalOf(rest)) {
                    _events.tryEmit(UiEvent.Message(tr("Penambahan ini sudah tertutup pembayaran. Hapus pembayarannya dulu.")))
                    return@withLock
                }
            }
            appDb.withTransaction {
                e.txId?.let { dao.deleteByIds(listOf(it)) }
                dao.deleteDebtEntryById(entryId)
                val d = dao.debtsOnce().firstOrNull { it.id == e.debtId }
                if (d != null && d.isSettled && d.settleTxId == null) {
                    val rest = all.filter { it.debtId == d.id && it.id != entryId }
                    if (d.totalOf(rest) - d.paidOf(rest) > 0) dao.upsertDebt(d.copy(isSettled = false, settledAt = null))
                }
            }
            _events.tryEmit(UiEvent.Message(if (e.isPayment) tr("Pembayaran dihapus") else tr("Penambahan dihapus")))
        }
    }

    /** Menghapus utang/piutang beserta transaksi saldo yang dibuat untuknya. */
    // ---------------- Kontak (daftar nama orang untuk Utang & Piutang) ----------------
    val contacts: StateFlow<List<ContactEntity>> = dao.contacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Menambah atau mengubah kontak. Nama wajib, maks. 100 karakter, tidak boleh kembar. */
    fun saveContact(name: String, note: String = "", id: Long? = null, onSaved: (ContactEntity) -> Unit = {}) = viewModelScope.launch {
        writeLock.withLock {
            val n = name.replace(Regex("\\s+"), " ").trim()
            if (n.isEmpty()) { _events.tryEmit(UiEvent.Message(tr("Nama tidak boleh kosong"))); return@withLock }
            if (n.length > 100) { _events.tryEmit(UiEvent.Message(tr("Nama maksimal 100 karakter"))); return@withLock }
            val all = contacts.value.ifEmpty { dao.contacts().first() }
            if (all.any { it.id != id && it.name.equals(n, ignoreCase = true) }) {
                _events.tryEmit(UiEvent.Message(tr("Kontak \"{0}\" sudah ada", n))); return@withLock
            }
            val c = ContactEntity(id = id ?: LocalIds.next(), name = n, note = note.trim().take(200))
            dao.insertContacts(listOf(c))
            onSaved(c)
        }
    }

    fun deleteContact(id: Long) = viewModelScope.launch {
        writeLock.withLock { dao.deleteContactById(id) }
    }

    fun deleteDebt(id: Long) = viewModelScope.launch {
        writeLock.withLock {
            val d = dao.debtsOnce().firstOrNull { it.id == id } ?: return@withLock
            appDb.withTransaction {
                val linked = listOfNotNull(d.linkedTxId, d.settleTxId) +
                    dao.debtEntriesOnce().filter { it.debtId == id }.mapNotNull { it.txId }
                if (linked.isNotEmpty()) dao.deleteByIds(linked)
                dao.deleteDebtEntriesOf(id)
                dao.deleteDebtById(id)
            }
            _events.tryEmit(UiEvent.Message(tr("{0} {1} dihapus", if (d.isDebt) tr("Utang") else tr("Piutang"), d.personName)))
        }
    }

    fun restore(txs: List<TxEntity>) = viewModelScope.launch { writeLock.withLock { dao.insertTxs(txs) } }

    // --- Klepon AI (Cloudflare Worker drack-otp) Financial Analysis ---
    private val _aiState = MutableStateFlow<AiAnalysisState>(AiAnalysisState.Idle)
    val aiState: StateFlow<AiAnalysisState> = _aiState.asStateFlow()

    fun resetAiState() {
        _aiState.value = AiAnalysisState.Idle
    }

    fun getCategoryExpenses(monthTx: List<TxEntity>): List<CategoryExpenseItem> {
        val expenses = monthTx.filter { it.type == TxType.OUT && !it.isTransfer }
        val totalExpense = expenses.sumOf { it.amount }
        if (totalExpense <= 0) return emptyList()

        return expenses.groupBy { it.categoryId }
            .map { (catId, txList) ->
                val cat = categoryOf(catId)
                val sum = txList.sumOf { it.amount }
                val pct = (sum.toFloat() / totalExpense) * 100f
                CategoryExpenseItem(
                    category = cat,
                    totalAmount = sum,
                    percentage = pct,
                    count = txList.size
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    /**
     * Local heuristic financial health engine based on Certified Financial Planner (CFP) standards.
     * Guarantees zero-timeout instant report if network or Gemini cloud inference is delayed.
     */
    private fun generateLocalFinancialHealthReport(
        monthName: String,
        income: Long,
        expense: Long,
        breakdown: List<CategoryExpenseItem>
    ): AiAnalysisState.Success {
        val net = income - expense
        val savingsRateStr = if (income > 0) {
            val pct = ((net.toDouble() / income) * 100).toInt()
            if (pct >= 0) "$pct% surplus" else "${kotlin.math.abs(pct)}% defisit"
        } else {
            if (expense > 0) tr("Defisit 100%") else "0%"
        }

        val status = when {
            net > 0 && expense <= income * 0.70 -> "Sangat Sehat"
            net > 0 -> "Sehat"
            net == 0L || expense <= income * 1.10 -> "Perlu Perhatian"
            else -> "Waspada"
        }

        val topCat = breakdown.firstOrNull()
        val observations = mutableListOf<String>()
        if (topCat != null) {
            observations.add(tr("Pos pengeluaran terbesar adalah {0} ({1}% total pengeluaran).", topCat.category.name, String.format(Locale.US, "%.1f", topCat.percentage)))
        }
        if (net >= 0) {
            observations.add(tr("Arus kas bulan {0} positif, Anda berhasil menyisihkan surplus keuangan.", monthName))
        } else {
            observations.add(tr("Pengeluaran melebihi pemasukan bulan ini sebesar {0}.", kotlin.math.abs(net).rp()))
        }
        if (breakdown.size >= 2) {
            val second = breakdown[1]
            observations.add(tr("Kategori kedua tertinggi adalah {0} ({1}).", second.category.name, second.totalAmount.rp()))
        }

        val recs = mutableListOf<String>()
        if (topCat != null) {
            recs.add(tr("Evaluasi pos '{0}' dan buat batas pengeluaran kategori bulanan.", topCat.category.name))
        }
        if (net < 0) {
            recs.add(tr("Terapkan prinsip alokasi 50/30/20 untuk memprioritaskan kebutuhan pokok dan merem belanja sekunder."))
        } else {
            recs.add(tr("Alokasikan minimal 20% dari surplus kas bulan ini ke dana darurat atau tabungan kantong."))
        }
        recs.add(tr("Pertahankan pencatatan transaksi secara rutin di DRACK Wallet agar arus kas tetap terukur."))

        val summary = if (net >= 0) {
            tr("Kondisi finansial bulan {0} tergolong {1} dengan rasio tabungan {2}. Arus kas positif menunjukkan disiplin anggaran yang sangat baik.", monthName, status, savingsRateStr)
        } else {
            tr("Kondisi finansial bulan {0} {1} karena total pengeluaran melampaui pemasukan ({2}). Diperlukan penyesuaian belanja pada kategori prioritas.", monthName, status, savingsRateStr)
        }

        return AiAnalysisState.Success(
            healthStatus = status,
            savingsRate = savingsRateStr,
            summary = summary,
            topCategoryObservations = observations,
            recommendations = recs
        )
    }

    // --- Tanya Klepon (obrolan lanjutan, sama dengan di website: Worker mode "chat") ---
    data class KleponMsg(val mine: Boolean, val text: String)
    private val _kleponMsgs = MutableStateFlow<List<KleponMsg>>(emptyList())
    val kleponMsgs: StateFlow<List<KleponMsg>> = _kleponMsgs.asStateFlow()
    private val _kleponThinking = MutableStateFlow(false)
    val kleponThinking: StateFlow<Boolean> = _kleponThinking.asStateFlow()
    private var kleponChatMonth: YearMonth? = null

    fun resetKleponChat() { _kleponMsgs.value = emptyList(); _kleponThinking.value = false }

    /** Ringkasan teks data bulan terpilih untuk konteks obrolan (angka dihitung di perangkat; tanpa nama orang). */
    private suspend fun kleponChatStats(monthName: String): String {
        val st = state.value
        val ym = st.month
        val from = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val month = dao.txsOnce().filter { !it.isTransfer && it.date in from until to }
        val income = month.filter { it.type == TxType.IN }.sumOf { it.amount }
        val expenseTx = month.filter { it.type == TxType.OUT }
        val expense = expenseTx.sumOf { it.amount }
        val today = LocalDate.now(zone)
        val dim = ym.lengthOfMonth()
        val elapsed = if (YearMonth.from(today) == ym) today.dayOfMonth else dim
        val daily = expense / elapsed.coerceAtLeast(1)
        val limits = dao.spendLimits().first()
        val budget = limits.firstOrNull { it.categoryId == null && (it.periodMonth.isBlank() || it.periodMonth == ym.toString()) }?.monthlyLimit
        val debts = dao.debts().first(); val entries = dao.debtEntries().first()
        val active = debts.map { it to it.remainingOf(entries) }.filter { it.second > 0 }
        val lines = mutableListOf(
            "Bulan: $monthName (hari ke-$elapsed dari $dim)",
            "Pemasukan: Rp $income",
            "Pengeluaran: Rp $expense",
            "Arus kas bersih: Rp ${income - expense}" + if (income > 0) " · rasio tabungan: ${((income - expense) * 100 / income)}%" else "",
            "Rata-rata pengeluaran harian: Rp $daily · proyeksi akhir bulan: Rp ${daily * dim}",
            if (budget != null && budget > 0) "Batas pengeluaran bulanan: Rp $budget (terpakai ${expense * 100 / budget}%)" else "Batas pengeluaran bulanan: belum diatur",
            "Total saldo rekening: Rp ${st.accountTotal}",
            "Pengeluaran per kategori:"
        )
        val cats = expenseTx.groupBy { categoryOf(it.categoryId).name }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }
        if (cats.isEmpty()) lines += "- tidak ada pengeluaran"
        cats.take(10).forEach { (n, a) -> lines += "- $n: Rp $a (${if (expense > 0) a * 100 / expense else 0}%)" }
        month.filter { it.type == TxType.IN }.groupBy { categoryOf(it.categoryId).name }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries
            .sortedByDescending { it.value }.take(5).takeIf { it.isNotEmpty() }?.let { src ->
                lines += "Sumber pemasukan:"; src.forEach { (n, a) -> lines += "- $n: Rp $a" }
            }
        expenseTx.sortedByDescending { it.amount }.take(5).takeIf { it.isNotEmpty() }?.let { top ->
            lines += "Transaksi terbesar: " + top.joinToString("; ") { "${it.note.take(40).ifBlank { categoryOf(it.categoryId).name }} (${categoryOf(it.categoryId).name}) Rp ${it.amount}" }
        }
        if (active.isNotEmpty()) lines += "Utang aktif: Rp ${active.filter { it.first.isDebt }.sumOf { it.second }} · piutang aktif: Rp ${active.filter { !it.first.isDebt }.sumOf { it.second }}"
        return lines.joinToString("\n")
    }

    fun askKlepon(question: String, monthName: String) {
        val q = question.trim().take(400)
        if (q.isEmpty() || _kleponThinking.value) return
        if (kleponChatMonth != state.value.month) { _kleponMsgs.value = emptyList(); kleponChatMonth = state.value.month }
        val history = _kleponMsgs.value.filter { !it.text.startsWith("⚠") }.takeLast(10)
        _kleponMsgs.value = _kleponMsgs.value + KleponMsg(true, q)
        _kleponThinking.value = true
        viewModelScope.launch {
            try {
                val token = Supa.client.auth.currentAccessTokenOrNull() ?: throw IllegalStateException(tr("Masuk untuk memakai Klepon."))
                val body = JSONObject().put("mode", "chat").put("stats", kleponChatStats(monthName)).put("question", q)
                    .put("history", org.json.JSONArray(history.map { JSONObject().put("role", if (it.mine) "user" else "model").put("text", it.text.take(800)) }))
                val answer = postKlepon(token, body, 35_000L).optString("answer").trim()
                if (answer.isBlank()) throw IllegalStateException(tr("Jawaban Klepon kosong"))
                _kleponMsgs.value = _kleponMsgs.value + KleponMsg(false, answer)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _kleponMsgs.value = _kleponMsgs.value + KleponMsg(false, "⚠ " + (e.message?.takeIf { it.isNotBlank() && e !is kotlinx.coroutines.TimeoutCancellationException } ?: tr("Klepon sedang tidak dapat dihubungi. Coba lagi nanti.")))
            } finally { _kleponThinking.value = false }
        }
    }

    /** POST ke Worker Klepon; melempar bila gagal. */
    private suspend fun postKlepon(token: String, body: JSONObject, timeoutMs: Long = 25_000L): JSONObject {
        val text = withTimeout(timeoutMs) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val conn = java.net.URL("https://drack.site/api/klepon").openConnection() as java.net.HttpURLConnection
                try {
                    conn.requestMethod = "POST"; conn.connectTimeout = 10_000; conn.readTimeout = timeoutMs.toInt(); conn.doOutput = true
                    conn.setRequestProperty("Authorization", "Bearer $token")
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                    (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                } finally { conn.disconnect() }
            }
        }
        val root = JSONObject(text.ifBlank { "{}" })
        root.optJSONObject("error")?.let { throw IllegalStateException(it.optString("message", "Klepon gagal")) }
        return root
    }

    /** Klepon 2.0: kirim ringkasan teragregasi, terima metrik pasti + narasi. null bila Worker belum mendukung v2. */
    private suspend fun analyzeV2(token: String, monthName: String, income: Long): AiAnalysisState.Success? {
        val st = state.value
        val ym = st.month
        val limits = dao.spendLimits().first()
        val budget = limits.firstOrNull { it.categoryId == null && (it.periodMonth.isBlank() || it.periodMonth == ym.toString()) }?.monthlyLimit
        val input = KleponInput.build(
            txs = dao.txsOnce(), ym = ym, zone = zone, today = LocalDate.now(zone),
            categoryName = { categoryOf(it).name }, subs = dao.subcategoriesAll().first(),
            debts = dao.debts().first(), entries = dao.debtEntries().first(),
            accountsTotal = st.accountTotal, pockets = st.pockets.map { Triple(it.p.name, it.available, it.p.goal) },
            monthName = monthName, budget = budget
        )
        val root = try { postKlepon(token, JSONObject().put("mode", "analyze2").put("input", input), 35_000L) }
        catch (e: IllegalStateException) { if (e.message?.contains("Mode tidak dikenal") == true) return null else throw e }
        val m = root.optJSONObject("metrics") ?: return null
        val v2 = KleponV2Ui.parse(m, root.optJSONObject("report"))
        val rep = root.optJSONObject("report")
        val net = m.optLong("net")
        val savings = if (m.isNull("savingsRatePct")) (if (income > 0) "0%" else "-") else "${m.optInt("savingsRatePct")}%"
        return AiAnalysisState.Success(
            healthStatus = m.optString("status", "Sehat"),
            savingsRate = savings,
            summary = rep?.optString("summary").orEmpty().ifBlank {
                tr("Skor kesehatan keuangan {0}/100 ({1}), arus kas bersih {2}.", m.optInt("score").toString(), m.optString("status"), net.rp())
            },
            topCategoryObservations = rep?.optJSONArray("observations").strings().ifEmpty { v2.fallbackObservations() },
            recommendations = rep?.optJSONArray("recommendations")?.let { a ->
                (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { r -> listOf(r.optString("title"), r.optString("action")).filter { it.isNotBlank() }.joinToString(": ") }.filter { it.isNotBlank() }
            }.orEmpty().ifEmpty { v2.weeklyPlan },
            v2 = v2
        )
    }

    fun analyzeFinancialHealth(
        monthName: String,
        income: Long,
        expense: Long,
        breakdown: List<CategoryExpenseItem>
    ) {
        viewModelScope.launch {
            _aiState.value = AiAnalysisState.Loading
            val netCashflow = income - expense

            try {
                Supa.client.auth.currentAccessTokenOrNull()?.let { tk ->
                    try { analyzeV2(tk, monthName, income)?.let { _aiState.value = it; return@launch } }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Log.w("MainViewModel", "Klepon 2.0 gagal, mencoba 1.0", e) }
                }
                val breakdownText = if (breakdown.isEmpty()) {
                    tr("Tidak ada data pengeluaran tercatat.")
                } else {
                    breakdown.take(5).joinToString("\n") {
                        "- ${it.category.name}: Rp ${it.totalAmount} (${String.format(Locale.US, "%.1f", it.percentage)}%)"
                    }
                }

                // Klepon AI lewat Cloudflare Worker drack-otp (Gemini di server, khusus pengguna yang login)
                val token = Supa.client.auth.currentAccessTokenOrNull() ?: throw IllegalStateException("Mode tamu: pakai analisis lokal")
                val stats = "Bulan: $monthName\nPemasukan: Rp $income\nPengeluaran: Rp $expense\nArus kas bersih: Rp $netCashflow\nPengeluaran per kategori:\n$breakdownText"
                val responseText = withTimeout(25_000L) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val conn = java.net.URL("https://drack.site/api/klepon").openConnection() as java.net.HttpURLConnection
                        try {
                            conn.requestMethod = "POST"; conn.connectTimeout = 10_000; conn.readTimeout = 25_000; conn.doOutput = true
                            conn.setRequestProperty("Authorization", "Bearer $token")
                            conn.setRequestProperty("Content-Type", "application/json")
                            conn.outputStream.use { it.write(JSONObject().put("mode", "analyze").put("stats", stats).toString().toByteArray()) }
                            (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                        } finally { conn.disconnect() }
                    }
                }

                if (responseText.isNotBlank()) {
                    val root = JSONObject(responseText)
                    val report = root.optJSONObject("report")
                        ?: throw IllegalStateException(root.optJSONObject("error")?.optString("message") ?: "Jawaban Klepon kosong")
                    // Petakan laporan Klepon ke bentuk yang dipakai layar Analisis
                    val json = JSONObject()
                        .put("summary", report.optString("summary"))
                        .put("topCategoryObservations", report.optJSONArray("observations") ?: org.json.JSONArray())
                        .put("recommendations", org.json.JSONArray().apply {
                            val recs = report.optJSONArray("recommendations")
                            for (i in 0 until (recs?.length() ?: 0)) {
                                val r = recs!!.optJSONObject(i) ?: continue
                                val title = r.optString("title"); val action = r.optString("action")
                                put(if (title.isNotBlank() && action.isNotBlank()) "$title: $action" else title.ifBlank { action })
                            }
                        })
                    val status = json.optString("healthStatus", if (netCashflow >= 0) "Sehat" else "Perlu Perhatian")
                    val savings = json.optString("savingsRate", if (income > 0) "${((netCashflow.toDouble() / income) * 100).toInt()}%" else "0%")
                    val summary = json.optString("summary", tr("Analisis pengeluaran bulan ini telah selesai."))

                    val obsArray = json.optJSONArray("topCategoryObservations")
                    val observations = mutableListOf<String>()
                    if (obsArray != null) {
                        for (i in 0 until obsArray.length()) {
                            observations.add(obsArray.getString(i))
                        }
                    }

                    val recArray = json.optJSONArray("recommendations")
                    val recs = mutableListOf<String>()
                    if (recArray != null) {
                        for (i in 0 until recArray.length()) {
                            recs.add(recArray.getString(i))
                        }
                    }

                    _aiState.value = AiAnalysisState.Success(
                        healthStatus = status,
                        savingsRate = savings,
                        summary = summary,
                        topCategoryObservations = observations.ifEmpty { listOf(tr("Pengeluaran terkonsentrasi pada beberapa pos utama.")) },
                        recommendations = recs.ifEmpty { listOf(tr("Pertahankan pencatatan transaksi secara rutin."), tr("Tetapkan batas anggaran untuk pos pengeluaran terbesar.")) }
                    )
                    return@launch
                } else {
                    // Fallback to local heuristic
                    _aiState.value = generateLocalFinancialHealthReport(monthName, income, expense, breakdown)
                }
            } catch (e: TimeoutCancellationException) {
                Log.w("MainViewModel", tr("AI inference timeout, serving instant local CFP analysis"))
                _aiState.value = generateLocalFinancialHealthReport(monthName, income, expense, breakdown)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MainViewModel", tr("AI inference error, serving instant local CFP analysis"), e)
                _aiState.value = generateLocalFinancialHealthReport(monthName, income, expense, breakdown)
            }
        }
    }

    // --- Payment Reminders & Recurring Expense Detection ---
    val reminders: StateFlow<List<PaymentReminderEntity>> = dao.reminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Analyzes historical stored transactions to automatically identify recurring payments
    val suggestedRecurring: StateFlow<List<SuggestedRecurringExpense>> = txsShared
        .map { Ledger.detectRecurring(it, zone) }
        .flowOn(Compute.dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    data class DailyExpenseTrend(
        val date: LocalDate,
        val dateMillis: Long,
        val amount: Long,
        val dayLabel: String,
        val fullDateLabel: String,
        val isToday: Boolean
    )

    // Expense trend over the last 30 days for D3/Recharts-style visualization
    val expenseTrend30Days: StateFlow<List<DailyExpenseTrend>> = txsShared
        .map { allTxs ->
            val today = LocalDate.now(zone)
            val expenses = allTxs.filter { it.type == TxType.OUT && !it.isTransfer }
            val dtfShort = DateTimeFormatter.ofPattern("d MMM", I18n.locale)
            val dtfFull = DateTimeFormatter.ofPattern("d MMMM yyyy", I18n.locale)
            (29 downTo 0).map { daysAgo ->
                val targetDate = today.minusDays(daysAgo.toLong())
                val startOfDay = targetDate.atStartOfDay(zone).toInstant().toEpochMilli()
                val endOfDay = targetDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val dayTotal = expenses.filter { it.date in startOfDay until endOfDay }.sumOf { it.amount }
                DailyExpenseTrend(
                    date = targetDate,
                    dateMillis = startOfDay,
                    amount = dayTotal,
                    dayLabel = targetDate.format(dtfShort),
                    fullDateLabel = targetDate.format(dtfFull),
                    isToday = daysAgo == 0
                )
            }
        }.flowOn(Compute.dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addReminder(context: Context, reminder: PaymentReminderEntity) = viewModelScope.launch {
        if (dao.remindersOnce().size >= Pro.FREE_REMINDERS && !Pro.allow("Lebih dari 3 pengingat")) return@launch
        val id = dao.insertReminder(reminder)
        val created = reminder.copy(id = id)
        ReminderScheduler.scheduleReminder(context, created)
    }

    fun updateReminder(context: Context, reminder: PaymentReminderEntity) = viewModelScope.launch {
        dao.updateReminder(reminder)
        if (reminder.isEnabled) {
            ReminderScheduler.scheduleReminder(context, reminder)
        } else {
            ReminderScheduler.cancelReminder(context, reminder.id)
        }
    }

    fun toggleReminder(context: Context, reminder: PaymentReminderEntity) = viewModelScope.launch {
        val newEnabled = !reminder.isEnabled
        dao.setReminderEnabled(reminder.id, newEnabled)
        val updated = reminder.copy(isEnabled = newEnabled)
        if (newEnabled) {
            ReminderScheduler.scheduleReminder(context, updated)
        } else {
            ReminderScheduler.cancelReminder(context, reminder.id)
        }
    }

    fun deleteReminder(context: Context, reminder: PaymentReminderEntity) = viewModelScope.launch {
        dao.deleteReminder(reminder)
        ReminderScheduler.cancelReminder(context, reminder.id)
    }

    fun testReminderNotification(context: Context, reminder: PaymentReminderEntity? = null) {
        val title = reminder?.title ?: tr("Listrik & Internet Rutin")
        val amount = reminder?.amount ?: 475000L
        ReminderScheduler.sendImmediateReminderNotification(
            context = context,
            title = title,
            amount = amount,
            frequency = reminder?.frequency ?: "MONTHLY",
            reminderId = reminder?.id ?: 888L
        )
        _events.tryEmit(UiEvent.Message(tr("⏰ Pengingat: {0} ({1})", title, amount.rp())))
    }

    // --- Recurring Room DB Transactions (Tagihan & Langganan Berulang Otomatis) ---
    val recurringTransactions: StateFlow<List<TxEntity>> = dao.recurringTxs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun advanceRecurringDate(currentMillis: Long, frequency: String?, anchorDay: Int? = null): Long =
        RecurringDates.next(currentMillis, frequency, zone, anchorDay)

    suspend fun processDueRecurringTransactions(): Int {
        return writeLock.withLock {
            val rules = dao.recurringTxsOnce()
            val now = System.currentTimeMillis()
            var totalProcessed = 0

            for (rule in rules) {
                if (!rule.isRecurring || rule.nextRecurringDate == null) continue
                var nextDue = rule.nextRecurringDate
                val anchorDay = RecurringDates.anchorDayOf(rule.date, zone)
                val newInstances = mutableListOf<TxEntity>()
                var cycleCount = 0

                // Loop up to 36 cycles to catch up on missed occurrences without runaway loops
                while (nextDue != null && nextDue <= now && cycleCount < 36) {
                    val instanceDate = nextDue
                    val freqLabel = when (rule.recurringFrequency?.uppercase()) {
                        "DAILY" -> tr("Harian")
                        "WEEKLY" -> tr("Mingguan")
                        "MONTHLY" -> tr("Bulanan")
                        else -> tr("Rutin")
                    }
                    val baseNote = rule.note.replace("\\[Tagihan[^\\]]*\\]".toRegex(), "").trim()
                    val autoNote = if (baseNote.isNotBlank()) tr("{0} [Tagihan {1}]", baseNote, freqLabel) else tr("Tagihan {0} [Otomatis]", freqLabel)

                    newInstances.add(
                        TxEntity(
                            accountId = rule.accountId,
                            categoryId = rule.categoryId,
                            amount = rule.amount,
                            type = rule.type,
                            note = autoNote,
                            date = instanceDate,
                            isRecurring = false,
                            recurringFrequency = null,
                            nextRecurringDate = null,
                            isUnlimitedRecurring = rule.isUnlimitedRecurring
                        )
                    )
                    nextDue = advanceRecurringDate(instanceDate, rule.recurringFrequency, anchorDay)
                    cycleCount++
                }

                if (newInstances.isNotEmpty()) {
                    dao.insertTxs(newInstances)
                    dao.updateTx(rule.copy(nextRecurringDate = nextDue))
                    totalProcessed += newInstances.size
                }
            }

            if (totalProcessed > 0) {
                _events.tryEmit(UiEvent.Message(tr("{0} tagihan rutin berhasil diproses otomatis", totalProcessed)))
            }
            totalProcessed
        }
    }

    fun triggerRecurringCheck() = viewModelScope.launch {
        val processed = processDueRecurringTransactions()
        if (processed == 0) {
            _events.tryEmit(UiEvent.Message(tr("Semua transaksi rutin mutakhir, belum ada tagihan jatuh tempo.")))
        }
    }

    fun stopRecurring(tx: TxEntity) = viewModelScope.launch {
        writeLock.withLock {
            dao.updateTx(tx.copy(isRecurring = false, recurringFrequency = null, nextRecurringDate = null))
            _events.tryEmit(UiEvent.Message(tr("Pengulangan transaksi '{0}' dihentikan", tx.note)))
        }
    }
}
