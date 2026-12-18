package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChatMessage
import com.example.data.model.CoupleTask
import com.example.data.model.CoupleWallet
import com.example.data.model.CoupleSpace
import com.example.data.model.FamilyGoal
import com.example.data.model.FinancialHealthReport
import com.example.data.model.GroceryItem
import com.example.data.model.SerumaConstants
import com.example.data.model.SharedTransaction
import com.example.data.model.UserProfile
import com.example.data.repository.CoupleRepository
import com.example.moneymanager.AccountUser
import com.example.moneymanager.GooseyCenter
import com.example.moneymanager.GooseyNotification
import com.example.moneymanager.rp
import com.example.security.ChatCrypto
import com.example.security.ChatKeyExchange
import com.example.security.ChatKeyStore
import com.example.data.model.CHAT_LOG_PREFIX
import com.example.notification.CoupleNotifier
import com.example.moneymanager.Supa
import com.example.moneymanager.tr
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keadaan layar Ruang Pasangan. */
sealed interface CoupleUiState {
    /** Memuat profil atau ruang. */
    data object Loading : CoupleUiState
    /** Belum masuk akun DRACK. */
    data object SignedOut : CoupleUiState
    /** Sudah masuk, belum punya ruang: tampilkan buat/gabung. */
    data object NoSpace : CoupleUiState
    /** Gagal memuat (biasanya koneksi). */
    data class Error(val message: String) : CoupleUiState
    /** Ruang siap dipakai (pasangan mungkin belum bergabung, lihat [CoupleSpace.isPaired]). */
    data class Ready(val space: CoupleSpace) : CoupleUiState
}

/** Status muat satu sumber data. */
private sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    data class Done<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

class CoupleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CoupleRepository(application)

    private val _currentUser = MutableStateFlow<AccountUser?>(Supa.currentUser())
    val currentUser: StateFlow<AccountUser?> = _currentUser.asStateFlow()

    private val _activeCoupleId = MutableStateFlow<String?>(null)
    val activeCoupleId: StateFlow<String?> = _activeCoupleId.asStateFlow()

    /** Dinaikkan oleh [retry] untuk memuat ulang profil & ruang. */
    private val reload = MutableStateFlow(0)

    private val _busy = MutableStateFlow(false)
    /** True selama membuat/bergabung ke ruang. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private fun messageOf(e: Throwable, fallback: String): String =
        CoupleRepository.friendlyError(e).message?.takeIf { it.isNotBlank() } ?: fallback

    /**
     * Profil akun: baris `profiles` dibuat bila belum ada (agar couple_id bisa disimpan),
     * lalu diamati realtime (mis. bergabung dari web langsung terlihat di HP).
     */
    private val profileLoad: StateFlow<Load<UserProfile?>> = combine(_currentUser, reload) { user, _ -> user }
        .flatMapLatest { user ->
            if (user == null) flowOf(Load.Idle)
            else flow<Load<UserProfile?>> {
                emit(Load.Loading)
                val ensured = withContext(Dispatchers.IO) { repository.ensureUserProfile(user) }
                emit(Load.Done(ensured))
                emitAll(repository.observeUserProfile(user.uid).map { Load.Done(it ?: ensured) })
            }.catch { e ->
                Log.e(TAG, "Profil gagal dimuat", e)
                emit(Load.Failed(messageOf(e, tr("Gagal memuat ruang pasangan."))))
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Load.Idle)

    val userProfile: StateFlow<UserProfile?> = profileLoad
        .map { (it as? Load.Done)?.value }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val spaceLoad: StateFlow<Load<CoupleSpace?>> = combine(_activeCoupleId, reload) { id, _ -> id }
        .flatMapLatest { coupleId ->
            if (coupleId.isNullOrBlank()) flowOf(Load.Idle)
            else repository.observeCoupleSpace(coupleId)
                .map<CoupleSpace?, Load<CoupleSpace?>> { Load.Done(it) }
                .onStart { emit(Load.Loading) }
                .catch { e ->
                    Log.e(TAG, "Ruang gagal dimuat", e)
                    emit(Load.Failed(messageOf(e, tr("Gagal memuat ruang pasangan."))))
                }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Load.Idle)

    val coupleSpace: StateFlow<CoupleSpace?> = spaceLoad
        .map { (it as? Load.Done)?.value }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<CoupleUiState> = combine(_currentUser, profileLoad, spaceLoad) { user, profile, space ->
        when {
            user == null -> CoupleUiState.SignedOut
            space is Load.Done && space.value != null -> CoupleUiState.Ready(space.value)
            space is Load.Loading -> CoupleUiState.Loading
            space is Load.Failed -> CoupleUiState.Error(space.message)
            profile is Load.Failed -> CoupleUiState.Error(profile.message)
            // couple_id ada tetapi ruang belum mulai dimuat: tunggu, jangan sempat menampilkan buat/gabung
            profile is Load.Done && space is Load.Idle && !profile.value?.coupleId.isNullOrBlank() -> CoupleUiState.Loading
            profile is Load.Done -> CoupleUiState.NoSpace // tanpa couple_id, atau ruangnya sudah tidak ada
            else -> CoupleUiState.Loading
        }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, if (_currentUser.value == null) CoupleUiState.SignedOut else CoupleUiState.Loading)

    private fun <T> perCouple(empty: T, name: String, source: (String) -> Flow<T>): StateFlow<T> = _activeCoupleId
        .flatMapLatest { coupleId -> if (!coupleId.isNullOrBlank()) source(coupleId) else flowOf(empty) }
        .catch { e ->
            Log.e(TAG, "Error in $name flow", e)
            emit(empty)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), empty)

    val sharedTransactions: StateFlow<List<SharedTransaction>> = perCouple(emptyList(), "sharedTransactions") { repository.observeSharedTransactions(it) }
    val familyGoals: StateFlow<List<FamilyGoal>> = perCouple(emptyList(), "familyGoals") { repository.observeGoals(it) }
    val groceries: StateFlow<List<GroceryItem>> = perCouple(emptyList(), "groceries") { repository.observeGroceries(it) }
    val holdings: StateFlow<List<com.example.data.model.CoupleHolding>> = perCouple(emptyList(), "holdings") { repository.observeHoldings(it) }
    val wallets: StateFlow<List<CoupleWallet>> = perCouple(SerumaConstants.DEFAULT_WALLETS.mapIndexed { i, (n, ic) -> CoupleWallet("w_default_$i", n, ic, i) }, "wallets") { repository.observeWallets(it) }

    // Eagerly: notifikasi pesan/tugas harus jalan walau layar Obrolan atau Tugas sedang tidak dibuka
    private fun <T> eagerPerCouple(empty: T, name: String, source: (String) -> Flow<T>): StateFlow<T> = _activeCoupleId
        .flatMapLatest { coupleId -> if (!coupleId.isNullOrBlank()) source(coupleId) else flowOf(empty) }
        .catch { e -> Log.e(TAG, "Error in $name flow", e); emit(empty) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, empty)

    private val rawMessages: StateFlow<List<ChatMessage>> = eagerPerCouple(emptyList(), "messages") { repository.observeMessages(it) }

    // Obrolan terenkripsi ujung-ke-ujung: kode obrolan hanya ada di HP (Keystore), server hanya melihat "e1.<id>.<data>"
    private val chatCode = MutableStateFlow<String?>(null)
    val chatCodeState: StateFlow<String?> = chatCode.asStateFlow()
    val chatKey: StateFlow<ChatCrypto.Key?> = combine(_activeCoupleId, chatCode) { id, code -> id to code }
        .mapLatest { (id, code) ->
            if (id.isNullOrBlank() || code == null) null
            else withContext(Dispatchers.Default) { runCatching { ChatCrypto.deriveKey(code, id) }.getOrNull() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val messages: StateFlow<List<ChatMessage>> = combine(rawMessages, chatKey, _activeCoupleId) { raw, key, coupleId ->
        raw.map { m ->
            when (val o = ChatCrypto.open(key, coupleId.orEmpty(), m.body)) {
                is ChatCrypto.Opened.Ok -> m.copy(kind = o.payload.kind, body = o.payload.value)
                is ChatCrypto.Opened.Locked -> m.copy(kind = "locked", body = "")
                is ChatCrypto.Opened.Plain -> if (m.body.startsWith(CHAT_LOG_PREFIX)) m.copy(kind = "log", body = m.body.removePrefix(CHAT_LOG_PREFIX)) else m
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Waktu terakhir tiap anggota membuka obrolan; dipakai untuk tanda "dibaca". */
    private val chatReads: StateFlow<Map<String, Long>> = eagerPerCouple(emptyMap(), "chatReads") { repository.observeChatReads(it) }
    /** Pesan yang sedang dikirim (belum muncul dari server). */
    private val outbox = MutableStateFlow<List<ChatMessage>>(emptyList())

    /** Pesan untuk layar Obrolan: pesan saya diberi status pending / sent / read. */
    val chatMessages: StateFlow<List<ChatMessage>> = combine(messages, outbox, chatReads, _currentUser) { msgs, out, reads, user ->
        val me = user?.uid.orEmpty()
        val partnerRead = reads.filterKeys { it != me }.values.maxOrNull() ?: 0L
        val marked = msgs.map { m ->
            if (m.senderUid == me && !m.isLog && !m.isLocked) m.copy(delivery = if (m.createdAt <= partnerRead) "read" else "sent") else m
        }
        val now = System.currentTimeMillis()
        val pending = out.filter { o ->
            now - o.createdAt < 120_000 && marked.none { m -> m.senderUid == me && m.kind == o.kind && m.body == o.body && m.createdAt >= o.createdAt - 60_000 }
        }
        marked + pending
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tasks: StateFlow<List<CoupleTask>> = eagerPerCouple(emptyList(), "tasks") { repository.observeTasks(it) }

    private val chatPrefs = application.getSharedPreferences("couple_ui", android.content.Context.MODE_PRIVATE)
    private fun readKey() = "chat_read_${_activeCoupleId.value.orEmpty()}"
    private val readAt = MutableStateFlow(0L)
    private var chatVisible = false

    /** Pesan pasangan yang belum dibaca (lencana di tab Obrolan). */
    val unreadChat: StateFlow<Int> = combine(messages, readAt, _currentUser) { msgs, at, user ->
        msgs.count { it.senderUid != user?.uid && it.createdAt > at }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** Layar Obrolan terlihat/tidak. Saat terlihat, pesan dianggap terbaca dan tidak ada notifikasi. */
    fun setChatVisible(visible: Boolean) {
        chatVisible = visible
        if (visible) markChatRead()
        if (visible) refreshChatKeys()
    }

    /** Waktu terbaru yang sudah berhasil dikirim ke server (per ruang), terpisah dari readAt lokal agar gagal kirim bisa diulang. */
    private val syncedRead = HashMap<String, Long>()

    private fun markChatRead() {
        val latest = messages.value.maxOfOrNull { it.createdAt } ?: return
        if (latest > readAt.value) {
            readAt.value = latest
            chatPrefs.edit().putLong(readKey(), latest).apply()
        }
        // Beri tahu pasangan bahwa pesannya sudah dibuka. Diulang bila sebelumnya gagal (mis. jaringan putus);
        // readAt lokal saja tidak cukup karena bisa sudah maju sebelum tabel/koneksi siap.
        val coupleId = _activeCoupleId.value?.takeIf { it.isNotBlank() } ?: return
        val uid = _currentUser.value?.uid ?: return
        if (latest <= (syncedRead[coupleId] ?: 0L)) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.markChatRead(coupleId, uid, latest) }
                .onSuccess { synchronized(syncedRead) { syncedRead[coupleId] = maxOf(latest, syncedRead[coupleId] ?: 0L) } }
                .onFailure { android.util.Log.w(TAG, "markChatRead gagal (migrasi 0016 sudah dijalankan?)", it) }
        }
    }

    val financialHealth: StateFlow<FinancialHealthReport> = combine(sharedTransactions, familyGoals) { txs, goals ->
        SerumaConstants.calculateFinancialHealth(txs, goals)
    }
        .flowOn(com.example.moneymanager.Compute.dispatcher) // hitungan di luar jalur tampilan
        .catch { e ->
            Log.e(TAG, "Error in financialHealth flow", e)
            emit(SerumaConstants.calculateFinancialHealth(emptyList(), emptyList()))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SerumaConstants.calculateFinancialHealth(emptyList(), emptyList())
        )

    // Ruang lama dengan kode lemah otomatis diberi kode kuat (hanya oleh pembuat ruang)
    private val inviteChecked = mutableSetOf<String>()

    // Blok init sengaja diletakkan SETELAH semua properti: Kotlin menginisialisasi berurutan, dan
    // launch di Main.immediate langsung membaca properti tersebut (sebelumnya userProfile masih null di sini).
    init {
        viewModelScope.launch {
            runCatching {
                Supa.client.auth.sessionStatus.collect { status ->
                    val user = when (status) {
                        is SessionStatus.Authenticated -> with(Supa) { status.session.user?.toAccount() } ?: Supa.currentUser()
                        is SessionStatus.NotAuthenticated -> null
                        // Sesi masih dimuat dari penyimpanan, atau gagal diperbarui karena jaringan: akun tetap sama
                        else -> return@collect
                    }
                    if (user?.uid != _currentUser.value?.uid) _activeCoupleId.value = null
                    _currentUser.value = user
                    if (user == null) CoupleNotifier.cancelAll(getApplication())
                }
            }.onFailure { Log.e(TAG, "Error collecting Supabase session", it) }
        }

        // couple_id dari profil (buka ulang aplikasi, atau bergabung dari perangkat lain)
        viewModelScope.launch {
            profileLoad.collect { load ->
                val id = (load as? Load.Done)?.value?.coupleId
                if (!id.isNullOrBlank()) _activeCoupleId.value = id
            }
        }

        viewModelScope.launch {
            _activeCoupleId.collect { id ->
                readAt.value = chatPrefs.getLong(readKey(), 0L)
                chatCode.value = id?.takeIf { it.isNotBlank() }?.let { ChatKeyStore.load(getApplication(), it) }
            }
        }

        // Kunci obrolan otomatis: tukar kunci publik dengan perangkat pasangan, tanpa mengetik kode
        viewModelScope.launch {
            _activeCoupleId
                .flatMapLatest { id -> if (id.isNullOrBlank()) flowOf(null) else repository.observeChatKeys(id).map { id to it } }
                .collect { pair -> if (pair != null) runKeyExchange(pair.first, pair.second) }
        }

        // Pesan baru dari pasangan: notifikasi (lewat Goosey bila app terbuka, sistem bila di latar belakang)
        viewModelScope.launch {
            var seen: Set<String>? = null
            var scope: String? = null
            messages.collect { list ->
                val key = _activeCoupleId.value
                // Muatan pertama (atau ruang berganti) hanya mencatat; yang belum terbaca muncul sebagai lencana
                val before = if (scope == key) seen else null
                scope = key; seen = list.map { it.id }.toSet()
                val me = _currentUser.value?.uid ?: return@collect
                if (chatVisible) { markChatRead(); return@collect }
                if (before == null) return@collect
                list.filter { it.id !in before && it.senderUid != me }.lastOrNull()?.let { m ->
                    val preview = when { m.isLocked -> tr("Pesan terenkripsi"); m.isSticker -> tr("Mengirim stiker"); else -> m.text }
                    if (GooseyCenter.isForeground) GooseyCenter.show(GooseyNotification(title = m.senderName.ifBlank { tr("Pasangan") }, message = preview.take(120), iconEmoji = "💬"))
                    else CoupleNotifier.notifyMessage(getApplication(), m.senderName, preview)
                }
            }
        }

        // Tugas: pasang alarm pengingat, dan kabari bila pasangan menambahkan tugas untuk saya
        viewModelScope.launch {
            var seen: Set<String>? = null
            var scope: String? = null
            tasks.collect { list ->
                val me = _currentUser.value?.uid ?: return@collect
                runCatching { CoupleNotifier.syncTaskAlarms(getApplication(), list, me) }.onFailure { Log.w(TAG, "Alarm tugas gagal dipasang", it) }
                val key = _activeCoupleId.value
                val before = if (scope == key) seen else null
                scope = key; seen = list.map { it.id }.toSet()
                if (before == null) return@collect
                list.filter { it.id !in before && it.createdByUid.isNotBlank() && it.createdByUid != me && it.isMine(me) && !it.done }.lastOrNull()?.let { t ->
                    val msg = tr("{0} menambahkan tugas: {1}", t.createdByName.ifBlank { tr("Pasangan") }, t.title)
                    if (GooseyCenter.isForeground) GooseyCenter.show(GooseyNotification(title = tr("Tugas baru"), message = msg, iconEmoji = "✅"))
                    else CoupleNotifier.notifyTask(getApplication(), t.id, msg, t.dueAt ?: 0L)
                }
            }
        }

        viewModelScope.launch {
            coupleSpace.collect { space ->
                if (space != null && inviteChecked.add("${space.id}|${space.inviteCode}|${space.partner2Uid}")) {
                    runCatching { repository.ensureActiveInvite(space) }
                }
            }
        }
    }

    /** Muat ulang profil & ruang setelah galat. */
    fun retry() {
        reload.value++
    }

    fun createCoupleSpace(
        partnerName: String,
        partnerRole: String,
        coupleName: String,
        onSuccess: (CoupleSpace) -> Unit,
        onError: (String) -> Unit
    ) {
        val user = _currentUser.value ?: return onError(tr("Masuk ke akun DRACK dulu."))
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { repository.ensureUserProfile(user) }
                        .mapCatching { repository.createCoupleSpace(partnerName.trim(), partnerRole, coupleName.trim()).getOrThrow() }
                }
                result.onSuccess { space ->
                    _activeCoupleId.value = space.id
                    onSuccess(space)
                }.onFailure { e ->
                    onError(messageOf(e, tr("Gagal membuat ruang. Coba lagi.")))
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun joinCoupleSpace(
        inviteInput: String,
        partnerName: String,
        partnerRole: String,
        onSuccess: (CoupleSpace) -> Unit,
        onError: (String) -> Unit
    ) {
        val user = _currentUser.value ?: return onError(tr("Masuk ke akun DRACK dulu."))
        if (_busy.value) return
        _busy.value = true
        val previous = coupleSpace.value
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { repository.ensureUserProfile(user) }
                        .mapCatching { repository.joinCoupleSpace(inviteInput, partnerName.trim(), partnerRole).getOrThrow() }
                }
                result.onSuccess { space ->
                    // Ruang sendiri yang belum berpasangan tidak dipakai lagi setelah bergabung ke ruang pasangan
                    if (previous != null && previous.id != space.id && previous.partner1Uid == user.uid && !previous.isPaired) {
                        launch(Dispatchers.IO) { repository.deleteOwnUnpairedSpace(previous) }
                    }
                    _activeCoupleId.value = space.id
                    onSuccess(space)
                }.onFailure { e ->
                    onError(messageOf(e, tr("Gagal bergabung. Coba lagi.")))
                }
            } finally {
                _busy.value = false
            }
        }
    }

    /** Jalankan aksi data di ruang aktif; galat ditampilkan sebagai notifikasi singkat. */
    private fun inSpace(what: String, onFailure: (() -> Unit)? = null, block: suspend (coupleId: String) -> Result<Unit>) {
        val coupleId = _activeCoupleId.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { block(coupleId).getOrThrow() } }
            result.onFailure { e ->
                Log.e(TAG, "Error: $what", e)
                onFailure?.invoke()
                GooseyCenter.toast(messageOf(e, tr("Gagal menyimpan. Coba lagi.")))
            }
        }
    }

    /** Nama saya di ruang ini (nama panggilan saat membuat/bergabung), cadangannya nama profil. */
    private fun myNameInSpace(): String {
        val space = coupleSpace.value
        val user = _currentUser.value
        return when {
            space != null && user?.uid == space.partner1Uid && space.partner1Name.isNotBlank() -> space.partner1Name
            space != null && user?.uid == space.partner2Uid && !space.partner2Name.isNullOrBlank() -> space.partner2Name
            else -> userProfile.value?.name?.takeIf { it.isNotBlank() }
                ?: user?.displayName?.takeIf { it.isNotBlank() }
                ?: user?.email?.substringBefore("@")
                ?: tr("Pasangan")
        }
    }

    fun addSharedTransaction(
        title: String,
        amount: Double,
        type: String,
        category: String,
        wallet: String,
        splitType: String,
        notes: String
    ) {
        val user = _currentUser.value ?: return
        val paidByName = myNameInSpace()
        inSpace("addSharedTransaction") { coupleId ->
            repository.addSharedTransaction(
                coupleId = coupleId,
                tx = SharedTransaction(
                    title = title,
                    amount = amount,
                    type = type,
                    category = category,
                    wallet = wallet,
                    paidByUid = user.uid,
                    paidByName = paidByName,
                    splitType = splitType,
                    dateMillis = System.currentTimeMillis(),
                    notes = notes
                )
            ).onSuccess {
                val verb = if (type == "INCOME") tr("mencatat pemasukan") else tr("mencatat pengeluaran")
                postChatLog(coupleId, paidByName, "$verb ${amount.toLong().rp()} · $title (${tr(wallet)})")
            }
        }
    }

    fun updateSharedTransaction(
        txId: String, title: String, amount: Double, type: String, category: String, wallet: String, splitType: String, notes: String
    ) = inSpace("updateSharedTransaction") {
        repository.updateSharedTransaction(it, SharedTransaction(
            id = txId, title = title, amount = amount, type = type, category = category, wallet = wallet, splitType = splitType, notes = notes
        ))
    }

    fun deleteSharedTransaction(txId: String) = inSpace("deleteSharedTransaction") { repository.deleteSharedTransaction(it, txId) }

    fun addTransactionReaction(txId: String, emoji: String) = inSpace("addTransactionReaction") { repository.addTransactionReaction(it, txId, emoji) }

    fun renameCouple(name: String) = inSpace("renameCouple") { repository.renameCouple(it, name) }

    fun addFamilyGoal(title: String, targetAmount: Double, category: String, targetDateMillis: Long? = null) = inSpace("addFamilyGoal") { coupleId ->
        repository.addGoal(
            coupleId = coupleId,
            goal = FamilyGoal(title = title, targetAmount = targetAmount, currentAmount = 0.0, category = category, targetDateMillis = targetDateMillis)
        )
    }

    fun updateFamilyGoal(goalId: String, title: String, targetAmount: Double, targetDateMillis: Long?) =
        inSpace("updateFamilyGoal") { repository.updateGoal(it, goalId, title, targetAmount, targetDateMillis) }

    fun deleteFamilyGoal(goalId: String) = inSpace("deleteFamilyGoal") { repository.deleteGoal(it, goalId) }

    fun depositToGoal(goalId: String, amount: Double) = inSpace("depositToGoal") { repository.addGoalDeposit(it, goalId, amount) }

    fun addGroceryItem(item: String, price: Double, category: String, subCategory: String) {
        val name = myNameInSpace()
        inSpace("addGroceryItem") { id ->
            repository.addGroceryItem(id, item, name, price, category, subCategory).onSuccess {
                postChatLog(id, name, tr("menambah belanjaan") + ": $item" + if (price > 0) " (${price.toLong().rp()})" else "")
            }
        }
    }

    fun toggleGrocery(itemId: String, isDone: Boolean) {
        val uid = _currentUser.value?.uid.orEmpty()
        val name = myNameInSpace()
        inSpace("toggleGrocery") { repository.toggleGroceryItem(it, itemId, isDone, uid, name) }
    }

    fun editGrocery(itemId: String, price: Double, category: String, subCategory: String) {
        val uid = _currentUser.value?.uid.orEmpty()
        val name = myNameInSpace()
        inSpace("editGrocery") { repository.editGroceryItem(it, itemId, price, category, subCategory, uid, name) }
    }

    fun deleteGrocery(itemId: String) = inSpace("deleteGrocery") { repository.deleteGroceryItem(it, itemId) }

    fun clearBoughtGroceries(ids: List<String>) = inSpace("clearBoughtGroceries") { coupleId ->
        ids.map { repository.deleteGroceryItem(coupleId, it) }.firstOrNull { it.isFailure } ?: Result.success(Unit)
    }

    fun saveWallet(id: String?, name: String, icon: String, note: String = "") = inSpace("saveWallet") { repository.saveWallet(it, id, name, icon, note) }

    /** Tambah/ubah dompet gaya rekening pribadi (saldo awal, jenis, logo bank, arsip); catatan lama dipertahankan. */
    fun saveAccount(id: String?, name: String, initialBalance: Long, type: String, icon: String, archived: Boolean) =
        inSpace("saveAccount") { repository.saveWallet(it, id, name, icon, null, initialBalance, type, archived) }

    fun deleteWallet(id: String) = inSpace("deleteWallet") { repository.deleteWallet(it, id) }

    /** Periksa pertukaran kunci sekarang (saat layar Obrolan dibuka), bila realtime terlewat. */
    fun refreshChatKeys() {
        val id = _activeCoupleId.value?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch { runCatching { runKeyExchange(id, withContext(Dispatchers.IO) { repository.loadChatKeys(id) }) } }
    }

    private val keyExchangeLock = Mutex()
    private val keyResetTried = mutableSetOf<String>()

    /**
     * Satu putaran pertukaran kunci. Perangkat tanpa kode menunggu amplop dari perangkat lain; bila baris miliknya
     * paling awal di ruang dan belum ada amplop sama sekali, ia membuat kode baru. Perangkat dengan kode mengisi amplop
     * untuk perangkat lain yang belum punya.
     */
    private suspend fun runKeyExchange(coupleId: String, initialRows: List<com.example.data.repository.ChatKeyRow>) = keyExchangeLock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val ctx = getApplication<Application>()
                val device = ChatKeyStore.deviceId(ctx)
                val me = ChatKeyStore.keyPair(ctx)
                val myPub = ChatKeyExchange.encodePub(me.pub)
                var rows = initialRows
                var mine = rows.firstOrNull { it.deviceId == device }
                if (mine == null) {
                    repository.publishChatKey(coupleId, device, myPub)
                    // Muat ulang sekarang: tidak bergantung pada realtime untuk melihat baris sendiri
                    rows = repository.loadChatKeys(coupleId)
                    mine = rows.firstOrNull { it.deviceId == device } ?: return@runCatching
                }
                val active = { _activeCoupleId.value == coupleId }
                // Abaikan baris sampah (kunci publik tidak sah) agar tidak bisa memblokir pembuatan kode
                rows = rows.filter { it.deviceId == device || ChatKeyExchange.decodePub(it.pub) != null }
                // HP (id tanpa awalan "web-") selalu menang atas peramban; selebihnya baris paling awal
                fun rank(r: com.example.data.repository.ChatKeyRow) = if (r.deviceId.startsWith("web-")) 1 else 0
                fun earlier(a: com.example.data.repository.ChatKeyRow, b: com.example.data.repository.ChatKeyRow) =
                    if (rank(a) != rank(b)) rank(a) < rank(b) else a.createdAt < b.createdAt || (a.createdAt == b.createdAt && a.id < b.id)
                // Selalu baca kode tersimpan untuk ruang ini; hanya tampilan (chatCode) yang bergantung pada ruang aktif
                var code = ChatKeyStore.load(ctx, coupleId)
                val env = mine.wrapped
                val sender = mine.wrappedByPub?.let { ChatKeyExchange.decodePub(it) }
                if (code == null) {
                    var generated = false
                    if (env != null) {
                        code = sender?.let { ChatKeyExchange.unwrap(me, it, coupleId, env) }
                        if (code == null && keyResetTried.add(device)) {
                            // Amplop rusak atau bukan untuk kunci ini: hapus baris sendiri, lalu minta ulang (sekali per sesi)
                            repository.deleteChatKey(mine.id); return@runCatching
                        }
                    } else {
                        val first = rows.minWithOrNull(compareBy({ rank(it) }, { it.createdAt }, { it.id }))
                        if (first?.id == mine.id && rows.none { it.wrapped != null }) { code = ChatCrypto.newCode(); generated = true }
                    }
                    if (code != null) {
                        ChatKeyStore.save(ctx, coupleId, code); ChatKeyStore.setAuto(ctx, coupleId, generated)
                        if (active()) chatCode.value = code
                    }
                } else if (ChatKeyStore.isAuto(ctx, coupleId) && env != null && sender != null) {
                    // Fork (dua perangkat membuat kode bersamaan): kode buatan sendiri diganti kode dari perangkat yang barisnya lebih awal
                    val from = rows.firstOrNull { it.pub == mine.wrappedByPub }
                    val adopted = if (from != null && earlier(from, mine)) ChatKeyExchange.unwrap(me, sender, coupleId, env) else null
                    if (adopted != null && adopted != code) {
                        ChatKeyStore.save(ctx, coupleId, adopted); ChatKeyStore.setAuto(ctx, coupleId, false)
                        code = adopted
                        if (active()) chatCode.value = adopted
                    }
                }
                if (code != null) rows.filter { it.wrapped == null && it.deviceId != device }.forEach { r ->
                    val pub = ChatKeyExchange.decodePub(r.pub) ?: return@forEach
                    repository.fulfillChatKey(r.id, ChatKeyExchange.wrap(me, pub, coupleId, code), myPub)
                }
            }.onFailure { Log.w(TAG, "Pertukaran kunci obrolan gagal", it) }
        }
    }

    /** Buat kode obrolan baru (hanya bila belum ada) dan simpan di HP. Berikan kode ini ke pasangan di luar aplikasi. */
    fun createChatCode(): String? {
        val id = _activeCoupleId.value?.takeIf { it.isNotBlank() } ?: return null
        if (chatCode.value != null) return chatCode.value
        val code = ChatCrypto.newCode()
        ChatKeyStore.save(getApplication(), id, code)
        chatCode.value = code
        return code
    }

    /** Pasang kode obrolan dari pasangan. False bila bentuk kode salah. */
    fun setChatCode(input: String): Boolean {
        val id = _activeCoupleId.value?.takeIf { it.isNotBlank() } ?: return false
        val code = ChatCrypto.normalize(input)?.let { ChatCrypto.format(it) } ?: return false
        ChatKeyStore.save(getApplication(), id, code)
        ChatKeyStore.setAuto(getApplication(), id, false)
        chatCode.value = code
        return true
    }

    private suspend fun sealedBody(coupleId: String, kind: String, value: String): String? {
        val key = chatKey.value ?: return null
        val body = withContext(Dispatchers.Default) { ChatCrypto.seal(key, coupleId, ChatCrypto.Payload(kind, value)) }
        return body.takeIf { it.length <= CoupleRepository.MESSAGE_MAX }
    }

    /** Catatan aktivitas di obrolan; dilewati bila belum ada kunci (tidak pernah dikirim sebagai teks biasa) dan gagal diam-diam. */
    private suspend fun postChatLog(coupleId: String, senderName: String, text: String) {
        val body = sealedBody(coupleId, "log", text) ?: return
        repository.sendMessage(coupleId, senderName, body)
    }

    private fun sendChat(kind: String, value: String) {
        val name = myNameInSpace()
        if (_activeCoupleId.value.isNullOrBlank() || value.isBlank()) return
        val local = ChatMessage(
            id = "local-" + System.nanoTime(), senderUid = _currentUser.value?.uid.orEmpty(), senderName = name,
            body = value, createdAt = System.currentTimeMillis(), kind = kind, delivery = "pending"
        )
        outbox.value = outbox.value + local
        inSpace("sendMessage", onFailure = { outbox.value = outbox.value.filter { it.id != local.id } }) { id ->
            val body = sealedBody(id, kind, value) ?: return@inSpace Result.failure(IllegalStateException(if (chatKey.value == null) tr("Kunci obrolan belum siap. Tunggu pasangan membuka aplikasi, atau pakai kode manual.") else tr("Pesan terlalu panjang")))
            repository.sendMessage(id, name, body)
        }
    }

    fun sendMessage(body: String) = sendChat("text", body.trim().take(1000))

    fun sendSticker(id: String) = sendChat("sticker", id)

    /** Bagikan satu transaksi bersama ke obrolan (kartu transaksi, terenkripsi seperti pesan lain). */
    fun sendTransaction(tx: SharedTransaction) = sendChat(
        "tx",
        org.json.JSONObject().put("t", tx.title.take(80)).put("a", tx.amount.toLong()).put("y", tx.type).put("w", tx.wallet.take(60))
            .put("c", tx.category.take(60)).put("d", tx.dateMillis).toString()
    )

    fun deleteMessage(id: String) = inSpace("deleteMessage") { repository.deleteMessage(it, id) }

    fun saveTask(id: String?, title: String, notes: String, assigneeUid: String, dueAt: Long?, remindBeforeMin: Int?) {
        val name = myNameInSpace()
        val uid = _currentUser.value?.uid.orEmpty()
        inSpace("saveTask") { repository.saveTask(it, id, title, notes, assigneeUid, dueAt, remindBeforeMin, name, uid) }
    }

    fun setTaskDone(id: String, done: Boolean) {
        val name = myNameInSpace()
        inSpace("setTaskDone") { repository.setTaskDone(it, id, done, name) }
    }

    fun deleteTask(id: String) = inSpace("deleteTask") { repository.deleteTask(it, id) }

    fun saveHolding(id: String?, kind: String, symbol: String, name: String, qty: String, avgCost: Long) =
        inSpace("saveHolding") { repository.saveHolding(it, id, kind, symbol, name, qty, avgCost) }

    fun deleteHolding(id: String) = inSpace("deleteHolding") { repository.deleteHolding(it, id) }

    private companion object {
        const val TAG = "CoupleViewModel"
    }
}
