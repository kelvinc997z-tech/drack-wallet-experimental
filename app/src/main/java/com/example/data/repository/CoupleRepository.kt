package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.ChatMessage
import com.example.data.model.CoupleTask
import com.example.data.model.CoupleSpace
import com.example.data.model.CoupleWallet
import com.example.data.model.FamilyGoal
import com.example.data.model.GroceryItem
import com.example.data.model.SerumaConstants
import com.example.data.model.SharedTransaction
import com.example.data.model.UserProfile
import com.example.moneymanager.AccountUser
import com.example.moneymanager.Supa
import com.example.moneymanager.toJsonObject
import com.example.moneymanager.tr
import com.example.moneymanager.toPlainMap
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.UUID

/** Satu perangkat di tabel pertukaran kunci obrolan: kunci publik, dan amplop kode obrolan bila sudah diisi perangkat lain. */
data class ChatKeyRow(val id: String, val userId: String, val deviceId: String, val pub: String, val wrapped: String?, val wrappedByPub: String?, val createdAt: Long)

/**
 * Ruang Pasangan di Supabase: tabel `couples` (anggota di kolom partner1_uid/partner2_uid, sisanya JSON `data`)
 * dan `couple_docs` (subkoleksi transactions/goals/groceries/cards). Bergabung lewat fungsi SQL `join_couple`.
 * Akses dibatasi RLS: hanya dua anggota ruang yang bisa membaca/menulis.
 */
class CoupleRepository(@Suppress("unused") private val context: Context) {

    private val sb get() = Supa.client

    private fun requireUserId(): String = Supa.currentUser()?.uid ?: throw IllegalStateException(tr("Masuk ke akun DRACK dulu."))

    // ------------------------------------------------------------------ util realtime

    /**
     * Flow yang memuat ulang [load] setiap ada perubahan di [table] dengan [column] = [value].
     * Gagal memuat dicoba lagi 3 kali (jeda bertambah); setelah itu galat diteruskan ke pemanggil.
     */
    private fun <T> liveOrThrow(table: String, column: String, value: String, load: suspend () -> T): Flow<T> = callbackFlow {
        // Muat dulu: bila gagal, flow berhenti sebelum kanal realtime dibuat (tidak ada kanal yang bocor)
        send(load())
        val ch = sb.channel("${table}_${value.take(40)}_${UUID.randomUUID().toString().take(6)}")
        val changes = ch.postgresChangeFlow<PostgresAction>(schema = "public") {
            this.table = table
            filter(column, FilterOperator.EQ, value)
        }
        val job = launch { changes.collect { runCatching { trySend(load()) }.onFailure { Log.w(TAG, "Muat ulang $table gagal", it) } } }
        // Realtime gagal tidak menghalangi data yang sudah dimuat
        runCatching { ch.subscribe() }.onFailure { Log.w(TAG, "Langganan realtime $table gagal", it) }
        awaitClose {
            job.cancel()
            kotlinx.coroutines.CoroutineScope(NonCancellable).launch { runCatching { ch.unsubscribe(); sb.realtime.removeChannel(ch) } }
        }
    }.conflate().retryWhen { e, attempt ->
        Log.w(TAG, "Realtime $table gagal (percobaan ${attempt + 1})", e)
        if (attempt < 3) { delay(1_500L * (attempt + 1)); true } else false
    }

    /** Seperti [liveOrThrow], tetapi galat hanya dicatat (daftar tetap menampilkan data terakhir). */
    private fun <T> live(table: String, column: String, value: String, load: suspend () -> T): Flow<T> =
        liveOrThrow(table, column, value, load).catch { e -> Log.e(TAG, "Realtime $table gagal", e) }

    private suspend fun docs(coupleId: String, coll: String): List<Pair<String, Map<String, Any?>>> =
        sb.from("couple_docs").select {
            filter { eq("couple_id", coupleId); eq("coll", coll) }
        }.decodeList<JsonObject>().mapNotNull { r ->
            val id = (r["doc_id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val data = (r["data"] as? JsonObject)?.toPlainMap() ?: return@mapNotNull null
            id to data
        }

    private suspend fun putDoc(coupleId: String, coll: String, id: String, data: Map<String, Any?>) {
        sb.from("couple_docs").upsert(buildJsonObject {
            put("couple_id", coupleId); put("coll", coll); put("doc_id", id)
            put("data", data.toJsonObject())
            put("updated_at", java.time.Instant.now().toString())
        }) { onConflict = "couple_id,coll,doc_id" }
    }

    private suspend fun getDoc(coupleId: String, coll: String, id: String): Map<String, Any?>? =
        sb.from("couple_docs").select {
            filter { eq("couple_id", coupleId); eq("coll", coll); eq("doc_id", id) }
        }.decodeList<JsonObject>().firstOrNull()?.let { (it["data"] as? JsonObject)?.toPlainMap() }

    private suspend fun deleteDoc(coupleId: String, coll: String, id: String) {
        sb.from("couple_docs").delete { filter { eq("couple_id", coupleId); eq("coll", coll); eq("doc_id", id) } }
    }

    private fun Map<String, Any?>.s(k: String, d: String = "") = this[k] as? String ?: d
    private fun Map<String, Any?>.dbl(k: String) = (this[k] as? Number)?.toDouble() ?: 0.0
    private fun Map<String, Any?>.lng(k: String) = (this[k] as? Number)?.toLong()

    // ------------------------------------------------------------------ profil

    fun observeUserProfile(userId: String): Flow<UserProfile?> = live("profiles", "user_id", userId) { loadUserProfile(userId) }

    private suspend fun loadUserProfile(userId: String): UserProfile? =
        sb.from("profiles").select { filter { eq("user_id", userId) } }.decodeList<JsonObject>().firstOrNull()?.toPlainMap()?.let { p ->
            UserProfile(
                userId = userId,
                name = p.s("name"),
                email = p.s("email"),
                coupleId = (p["couple_id"] as? String)?.takeIf { it.isNotBlank() },
                role = p.s("role", "Pasangan"),
            )
        }

    /**
     * Pastikan baris `profiles` milik akun ini ada (dibutuhkan agar `couple_id` bisa disimpan), lalu kembalikan isinya.
     * Kolom yang sudah terisi tidak diubah. Melempar galat bila jaringan/server gagal.
     */
    suspend fun ensureUserProfile(user: AccountUser): UserProfile {
        loadUserProfile(user.uid)?.let { existing ->
            if (existing.name.isNotBlank()) return existing
            // Baris dibuat oleh join_couple/fitur lain tanpa nama: lengkapi nama & email saja
            val name = defaultName(user)
            sb.from("profiles").update(buildJsonObject {
                put("name", name.take(100)); put("email", user.email.orEmpty().take(254))
                put("updated_at", java.time.Instant.now().toString())
            }) { filter { eq("user_id", user.uid) } }
            return existing.copy(name = name, email = user.email.orEmpty())
        }
        val fresh = UserProfile(userId = user.uid, name = defaultName(user), email = user.email.orEmpty(), coupleId = null, role = "Pasangan")
        sb.from("profiles").upsert(buildJsonObject {
            put("user_id", fresh.userId)
            put("name", fresh.name.take(100))
            put("email", fresh.email.take(254))
            put("role", fresh.role)
            put("updated_at", java.time.Instant.now().toString())
        }) { onConflict = "user_id" }
        // Baris bisa saja dibuat bersamaan dari perangkat lain: baca ulang agar couple_id tidak terlewat
        return loadUserProfile(user.uid) ?: fresh
    }

    private fun defaultName(user: AccountUser): String =
        user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() } ?: "Pasangan"

    suspend fun saveUserProfile(profile: UserProfile): Result<Unit> = runCatching {
        sb.from("profiles").upsert(buildJsonObject {
            put("user_id", profile.userId)
            put("name", profile.name.take(100))
            put("email", profile.email.take(254))
            put("role", profile.role.take(40))
            profile.coupleId?.let { put("couple_id", it) }
            put("updated_at", java.time.Instant.now().toString())
        }) { onConflict = "user_id" }
        Unit
    }.onFailure { Log.e(TAG, "saveUserProfile", it) }

    suspend fun updateUserCoupleId(coupleId: String?): Result<Unit> = runCatching {
        val uid = requireUserId()
        sb.from("profiles").upsert(buildJsonObject {
            put("user_id", uid)
            put("couple_id", coupleId?.let { JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull)
            put("updated_at", java.time.Instant.now().toString())
        }) { onConflict = "user_id" }
        Unit
    }.onFailure { Log.e(TAG, "updateUserCoupleId", it) }

    // ------------------------------------------------------------------ ruang

    private fun spaceOf(r: JsonObject): CoupleSpace {
        val d = (r["data"] as? JsonObject)?.toPlainMap().orEmpty()
        val p1 = (r["partner1_uid"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val p2 = (r["partner2_uid"] as? JsonPrimitive)?.contentOrNull
        return CoupleSpace(
            id = (r["id"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            inviteCode = (r["invite_code"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            coupleName = d.s("coupleName", "Rumah Tangga Kita"),
            partner1Uid = p1,
            partner1Name = d.s("partner1Name"),
            partner1Email = d.s("partner1Email"),
            partner1Role = d.s("partner1Role", "Suami"),
            partner2Uid = p2,
            partner2Name = d["partner2Name"] as? String,
            partner2Email = d["partner2Email"] as? String,
            partner2Role = d["partner2Role"] as? String,
            memberUids = listOfNotNull(p1.takeIf { it.isNotBlank() }, p2),
            partner1Income = d.dbl("partner1Income"),
            partner2Income = d.dbl("partner2Income"),
        )
    }

    private suspend fun loadSpace(coupleId: String): CoupleSpace? =
        sb.from("couples").select { filter { eq("id", coupleId) } }.decodeList<JsonObject>().firstOrNull()?.let(::spaceOf)

    suspend fun createCoupleSpace(partner1Name: String, partner1Role: String, coupleName: String): Result<CoupleSpace> = runCatching {
        val uid = requireUserId()
        val email = Supa.currentUser()?.email.orEmpty()
        val coupleId = UUID.randomUUID().toString()
        val inviteCode = newInviteCode()
        val name = coupleName.ifBlank { "Rumah Tangga Kita" }.take(100)
        sb.from("couples").insert(buildJsonObject {
            put("id", coupleId); put("invite_code", inviteCode); put("partner1_uid", uid)
            put("data", mapOf(
                "coupleName" to name,
                "partner1Name" to partner1Name.ifBlank { "Pasangan 1" }.take(60),
                "partner1Email" to email,
                "partner1Role" to partner1Role.ifBlank { "Suami" }.take(40),
                "partner1Income" to 0.0, "partner2Income" to 0.0,
            ).toJsonObject())
        })
        updateUserCoupleId(coupleId).getOrThrow()
        loadSpace(coupleId) ?: throw IllegalStateException(tr("Data ruang pasangan gagal dimuat."))
    }.recoverCatching { throw friendlyError(it) }.onFailure { Log.e(TAG, "createCoupleSpace", it) }

    suspend fun joinCoupleSpace(inviteInput: String, partner2Name: String, partner2Role: String): Result<CoupleSpace> {
        val code = parseInviteCode(inviteInput)
            ?: return Result.failure(IllegalArgumentException(tr("Kode tidak valid. Bentuknya DW- lalu 8 huruf/angka, contoh DW-AB12CD34.")))
        return runCatching {
            requireUserId()
            val coupleId = try {
                sb.postgrest.rpc("join_couple", buildJsonObject {
                    put("code", code)
                    put("my_name", partner2Name.ifBlank { "Pasangan 2" }.take(60))
                    put("my_role", partner2Role.ifBlank { "Istri" }.take(40))
                }).decodeAsOrNull<String>() ?: throw IllegalArgumentException("Kode undangan tidak ditemukan")
            } catch (e: Exception) {
                val m = e.message.orEmpty()
                throw when {
                    m.contains("tidak ditemukan") -> IllegalArgumentException(tr("Kode tidak ditemukan. Cek lagi kode dari pasangan."))
                    m.contains("Terlalu banyak percobaan") -> IllegalStateException(tr("Terlalu banyak percobaan kode. Tunggu 15 menit lalu coba lagi."))
                    m.contains("penuh") -> IllegalStateException(tr("Ruang ini sudah berisi 2 akun."))
                    m.contains("milik Anda") -> IllegalStateException(tr("Ini kode ruang kamu sendiri. Kirim kode ini ke pasangan."))
                    else -> friendlyError(e)
                }
            }
            loadSpace(coupleId) ?: throw IllegalStateException(tr("Data ruang pasangan gagal dimuat."))
        }.onFailure { Log.e(TAG, "joinCoupleSpace", it) }
    }

    /** Ruang lama dengan kode undangan lemah (mis. DW-1234) diberi kode kuat baru; hanya oleh pembuat ruang. */
    suspend fun ensureActiveInvite(space: CoupleSpace) {
        val uid = Supa.currentUser()?.uid ?: return
        if (space.partner1Uid != uid || space.id.isBlank() || space.partner2Uid != null) return
        if (INVITE_CODE_REGEX.matches(space.inviteCode)) return
        runCatching {
            sb.from("couples").update(buildJsonObject { put("invite_code", newInviteCode()) }) { filter { eq("id", space.id) } }
        }.onFailure { Log.w(TAG, "Gagal memperbarui kode undangan", it) }
    }

    /** Galat jaringan diteruskan (tidak ditelan) agar layar bisa menampilkan pesan dan tombol coba lagi. */
    fun observeCoupleSpace(coupleId: String): Flow<CoupleSpace?> = liveOrThrow("couples", "id", coupleId) { loadSpace(coupleId) }

    /** Hapus ruang milik akun ini yang belum berpasangan (mis. setelah bergabung ke ruang pasangan). */
    suspend fun deleteOwnUnpairedSpace(space: CoupleSpace): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (space.partner1Uid != uid || space.isPaired) return@runCatching
        sb.from("couples").delete { filter { eq("id", space.id); eq("partner1_uid", uid) } }
        Unit
    }.onFailure { Log.w(TAG, "deleteOwnUnpairedSpace", it) }

    private suspend fun patchCoupleData(coupleId: String, patch: Map<String, Any?>) {
        val current = sb.from("couples").select { filter { eq("id", coupleId) } }.decodeList<JsonObject>().firstOrNull()
            ?: throw IllegalStateException("Ruang tidak ditemukan")
        val merged = (current["data"] as? JsonObject)?.toPlainMap().orEmpty() + patch
        sb.from("couples").update(buildJsonObject { put("data", merged.toJsonObject()) }) { filter { eq("id", coupleId) } }
    }

    // ------------------------------------------------------------------ transaksi bersama

    fun observeSharedTransactions(coupleId: String): Flow<List<SharedTransaction>> = live("couple_docs", "couple_id", coupleId) {
        docs(coupleId, "transactions").map { (id, d) ->
            @Suppress("UNCHECKED_CAST")
            SharedTransaction(
                id = id, title = d.s("title"), amount = d.dbl("amount"), type = d.s("type", "EXPENSE"),
                category = d.s("category", "Kebutuhan Rumah Tangga"), wallet = d.s("wallet", "Kantong Bersama"),
                paidByUid = d.s("paidByUid"), paidByName = d.s("paidByName"), splitType = d.s("splitType", "50_50"),
                dateMillis = d.lng("dateMillis") ?: 0L, notes = d.s("notes"),
                reactions = (d["reactions"] as? Map<String, Any?>)?.mapValues { it.value?.toString().orEmpty() }.orEmpty(),
                createdAt = d.lng("createdAt"),
            )
        }.sortedByDescending { it.dateMillis }
    }

    suspend fun addSharedTransaction(coupleId: String, tx: SharedTransaction): Result<Unit> = runCatching {
        val id = tx.id.ifBlank { UUID.randomUUID().toString() }
        putDoc(coupleId, "transactions", id, mapOf(
            "title" to tx.title.take(200), "amount" to tx.amount, "type" to tx.type, "category" to tx.category, "wallet" to tx.wallet,
            "paidByUid" to tx.paidByUid, "paidByName" to tx.paidByName, "splitType" to tx.splitType, "dateMillis" to tx.dateMillis,
            "notes" to tx.notes.take(1000), "reactions" to tx.reactions, "createdAt" to System.currentTimeMillis(),
        ))
    }.onFailure { Log.e(TAG, "addSharedTransaction", it) }

    /** Ubah isi transaksi; pembayar, tanggal, reaksi dan waktu buat tetap seperti semula. */
    suspend fun updateSharedTransaction(coupleId: String, tx: SharedTransaction): Result<Unit> = runCatching {
        val d = getDoc(coupleId, "transactions", tx.id) ?: throw IllegalStateException("Transaksi tidak ditemukan")
        putDoc(coupleId, "transactions", tx.id, d + mapOf(
            "title" to tx.title.take(200), "amount" to tx.amount, "type" to tx.type, "category" to tx.category,
            "wallet" to tx.wallet, "splitType" to tx.splitType, "notes" to tx.notes.take(1000),
        ))
    }.onFailure { Log.e(TAG, "updateSharedTransaction", it) }

    suspend fun deleteSharedTransaction(coupleId: String, txId: String): Result<Unit> = runCatching { deleteDoc(coupleId, "transactions", txId) }

    suspend fun addTransactionReaction(coupleId: String, txId: String, emoji: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val d = getDoc(coupleId, "transactions", txId) ?: throw IllegalStateException("Transaksi tidak ditemukan")
        @Suppress("UNCHECKED_CAST")
        val reactions = ((d["reactions"] as? Map<String, Any?>) ?: emptyMap()) + (uid to emoji)
        putDoc(coupleId, "transactions", txId, d + ("reactions" to reactions))
    }

    /** Ganti nama ruang (boleh oleh kedua anggota; RLS couple_update). */
    suspend fun renameCouple(coupleId: String, name: String): Result<Unit> = runCatching {
        val clean = name.replace(Regex("\\s+"), " ").trim().take(60)
        require(clean.isNotEmpty()) { tr("Nama ruang wajib diisi") }
        patchCoupleData(coupleId, mapOf("coupleName" to clean))
    }

    // ------------------------------------------------------------------ target impian

    fun observeGoals(coupleId: String): Flow<List<FamilyGoal>> = live("couple_docs", "couple_id", coupleId) {
        docs(coupleId, "goals").map { (id, d) ->
            FamilyGoal(id = id, title = d.s("title"), targetAmount = d.dbl("targetAmount"), currentAmount = d.dbl("currentAmount"),
                category = d.s("category", "Tabungan Bersama"), targetDateMillis = d.lng("targetDateMillis"), createdAt = d.lng("createdAt"))
        }.sortedByDescending { it.createdAt ?: 0L }
    }

    suspend fun addGoal(coupleId: String, goal: FamilyGoal): Result<Unit> = runCatching {
        putDoc(coupleId, "goals", goal.id.ifBlank { UUID.randomUUID().toString() }, mapOf(
            "title" to goal.title.take(200), "targetAmount" to goal.targetAmount, "currentAmount" to goal.currentAmount,
            "category" to goal.category, "targetDateMillis" to goal.targetDateMillis, "createdAt" to System.currentTimeMillis(),
        ))
    }

    suspend fun updateGoal(coupleId: String, goalId: String, title: String, targetAmount: Double, targetDateMillis: Long?): Result<Unit> = runCatching {
        val d = getDoc(coupleId, "goals", goalId) ?: throw IllegalStateException("Target tidak ditemukan")
        putDoc(coupleId, "goals", goalId, d + mapOf("title" to title.take(200), "targetAmount" to targetAmount, "targetDateMillis" to targetDateMillis))
    }

    suspend fun deleteGoal(coupleId: String, goalId: String): Result<Unit> = runCatching { deleteDoc(coupleId, "goals", goalId) }

    suspend fun addGoalDeposit(coupleId: String, goalId: String, depositAmount: Double): Result<Unit> = runCatching {
        val d = getDoc(coupleId, "goals", goalId) ?: throw IllegalStateException("Target tidak ditemukan")
        putDoc(coupleId, "goals", goalId, d + ("currentAmount" to d.dbl("currentAmount") + depositAmount))
    }

    // ------------------------------------------------------------------ belanja

    fun observeGroceries(coupleId: String): Flow<List<GroceryItem>> = live("couple_docs", "couple_id", coupleId) {
        docs(coupleId, "groceries").map { (id, d) ->
            GroceryItem(id = id, item = d.s("item"), isDone = d["isDone"] as? Boolean ?: false, addedByName = d.s("addedByName"), createdAt = d.lng("createdAt"),
                price = d.dbl("price"), category = d.s("category"), subCategory = d.s("subCategory"), txId = d.s("txId"))
        }.sortedBy { it.createdAt ?: 0L }
    }

    suspend fun addGroceryItem(
        coupleId: String, item: String, addedByName: String,
        price: Double = 0.0, category: String = "", subCategory: String = "",
    ): Result<Unit> = runCatching {
        val doc = mutableMapOf<String, Any?>(
            "item" to item.take(200), "isDone" to false, "addedByName" to addedByName.take(60), "createdAt" to System.currentTimeMillis(),
        )
        if (category.isNotBlank()) {
            doc["price"] = kotlin.math.round(price.coerceAtLeast(0.0)); doc["category"] = category.take(60); doc["subCategory"] = subCategory.take(60)
        }
        putDoc(coupleId, "groceries", UUID.randomUUID().toString(), doc)
    }

    /** Centang barang: bila berharga, otomatis jadi pengeluaran Kas Bersama; batal centang menghapus pengeluaran itu. */
    suspend fun toggleGroceryItem(coupleId: String, itemId: String, isDone: Boolean, paidByUid: String = "", paidByName: String = ""): Result<Unit> = runCatching {
        val d = getDoc(coupleId, "groceries", itemId) ?: throw IllegalStateException("Barang tidak ditemukan")
        val doc = d + ("isDone" to isDone)
        if (isDone) syncGroceryExpense(coupleId, itemId, doc, paidByUid, paidByName)
        else {
            val txId = doc.s("txId")
            if (txId.isNotBlank()) deleteDoc(coupleId, "transactions", txId)
            putDoc(coupleId, "groceries", itemId, doc + ("txId" to ""))
        }
    }

    /** Ubah harga/kategori; bila barang sudah dibeli, pengeluarannya ikut diperbarui. */
    suspend fun editGroceryItem(
        coupleId: String, itemId: String, price: Double, category: String, subCategory: String, paidByUid: String = "", paidByName: String = "",
    ): Result<Unit> = runCatching {
        val d = getDoc(coupleId, "groceries", itemId) ?: throw IllegalStateException("Barang tidak ditemukan")
        val doc = d + mapOf("price" to kotlin.math.round(price.coerceAtLeast(0.0)), "category" to category.take(60), "subCategory" to subCategory.take(60))
        if (doc["isDone"] as? Boolean == true) syncGroceryExpense(coupleId, itemId, doc, paidByUid, paidByName)
        else putDoc(coupleId, "groceries", itemId, doc)
    }

    private suspend fun syncGroceryExpense(coupleId: String, itemId: String, doc: Map<String, Any?>, paidByUid: String, paidByName: String) {
        val price = doc.dbl("price")
        var txId = doc.s("txId")
        if (price > 0.0) {
            val category = doc.s("category").ifBlank { "Makanan & Minuman" }
            val notes = listOf(doc.s("subCategory"), "Dari daftar belanja").filter { it.isNotBlank() }.joinToString(" · ")
            val existing = if (txId.isNotBlank()) getDoc(coupleId, "transactions", txId) else null
            if (existing != null) {
                putDoc(coupleId, "transactions", txId, existing + mapOf("title" to doc.s("item").take(200), "amount" to price, "category" to category, "notes" to notes))
            } else {
                txId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val wallet = seedWalletsIfEmpty(coupleId).firstOrNull()?.name ?: "Kantong Bersama"
                putDoc(coupleId, "transactions", txId, mapOf(
                    "title" to doc.s("item").take(200), "amount" to price, "type" to "EXPENSE", "category" to category, "wallet" to wallet,
                    "paidByUid" to paidByUid, "paidByName" to paidByName, "splitType" to SerumaConstants.SPLIT_OPTIONS[0], "dateMillis" to now,
                    "notes" to notes, "reactions" to emptyMap<String, String>(), "createdAt" to now,
                ))
            }
        } else if (txId.isNotBlank()) {
            deleteDoc(coupleId, "transactions", txId)
            txId = ""
        }
        putDoc(coupleId, "groceries", itemId, doc + ("txId" to txId))
    }

    suspend fun deleteGroceryItem(coupleId: String, itemId: String): Result<Unit> = runCatching { deleteDoc(coupleId, "groceries", itemId) }

    // ------------------------------------------------------------------ kantong

    private val WALLET_NOTE_MAX = 120

    private fun defaultWallets() = SerumaConstants.DEFAULT_WALLETS.mapIndexed { i, (name, icon) ->
        CoupleWallet(id = "w_default_$i", name = name, icon = icon, order = i)
    }

    /** Kantong ruang ini; bila belum pernah diubah, kantong bawaan (id tetap, jadi bisa langsung diubah). */
    fun observeWallets(coupleId: String): Flow<List<CoupleWallet>> = live("couple_docs", "couple_id", coupleId) {
        val stored = docs(coupleId, "wallets").map { (id, d) ->
            CoupleWallet(id = id, name = d.s("name"), icon = d.s("icon"), order = (d["order"] as? Number)?.toInt() ?: 0, note = d.s("note"),
                initialBalance = (d["initialBalance"] as? Number)?.toLong() ?: 0L, type = d.s("type", "BANK"), archived = d["archived"] == true)
        }.filter { it.name.isNotBlank() }.sortedBy { it.order }
        stored.ifEmpty { defaultWallets() }
    }

    /** Menulis kantong bawaan ke database saat pertama kali daftar diubah. */
    private suspend fun seedWalletsIfEmpty(coupleId: String): List<CoupleWallet> {
        val stored = docs(coupleId, "wallets")
        if (stored.isNotEmpty()) return observeStored(stored)
        defaultWallets().forEach { w -> putDoc(coupleId, "wallets", w.id, mapOf("name" to w.name, "icon" to w.icon, "order" to w.order)) }
        return defaultWallets()
    }

    private fun observeStored(stored: List<Pair<String, Map<String, Any?>>>) = stored.map { (id, d) ->
        CoupleWallet(id = id, name = d.s("name"), icon = d.s("icon"), order = (d["order"] as? Number)?.toInt() ?: 0, note = d.s("note"),
                initialBalance = (d["initialBalance"] as? Number)?.toLong() ?: 0L, type = d.s("type", "BANK"), archived = d["archived"] == true)
    }.sortedBy { it.order }

    /** Tambah ([id] null) atau ubah kantong. Mengganti nama ikut mengganti nama di transaksi yang memakainya. */
    suspend fun saveWallet(
        coupleId: String, id: String?, name: String, icon: String, note: String? = null,
        initialBalance: Long? = null, type: String? = null, archived: Boolean? = null
    ): Result<Unit> = runCatching {
        val current = seedWalletsIfEmpty(coupleId)
        val clean = name.replace(Regex("\\s+"), " ").trim()
        com.example.data.model.walletNameProblem(clean, current, id)?.let { throw IllegalStateException(tr(it)) }
        val old = id?.let { wid -> current.firstOrNull { it.id == wid } }
        if (id != null && old == null) throw IllegalStateException(tr("Kantong tidak ditemukan"))
        val docId = id ?: UUID.randomUUID().toString()
        val order = old?.order ?: ((current.maxOfOrNull { it.order } ?: -1) + 1)
        // Isian yang tidak dikirim (null) dipertahankan dari kantong lama
        putDoc(coupleId, "wallets", docId, mapOf(
            "name" to clean, "icon" to icon.take(40), "order" to order,
            "note" to (note ?: old?.note.orEmpty()).trim().take(WALLET_NOTE_MAX),
            "initialBalance" to (initialBalance ?: old?.initialBalance ?: 0L).coerceIn(-100_000_000_000_000L, 100_000_000_000_000L),
            "type" to (type ?: old?.type ?: "BANK").take(16),
            "archived" to (archived ?: old?.archived ?: false)
        ))
        if (old != null && old.name != clean) {
            docs(coupleId, "transactions").filter { (_, d) -> d.s("wallet") == old.name }
                .forEach { (txId, d) -> putDoc(coupleId, "transactions", txId, d + ("wallet" to clean)) }
        }
    }

    /** Hapus kantong. Transaksi lama tetap menyimpan nama kantongnya sebagai teks. Minimal satu kantong. */
    suspend fun deleteWallet(coupleId: String, id: String): Result<Unit> = runCatching {
        val current = seedWalletsIfEmpty(coupleId)
        if (current.size <= 1) throw IllegalStateException(tr("Minimal harus ada satu kantong"))
        deleteDoc(coupleId, "wallets", id)
    }

    // ------------------------------------------------------------------ obrolan

    /** 200 pesan terbaru, lama ke baru. Tabel sendiri (bukan couple_docs) agar tiap pesan tidak memuat ulang semua dokumen ruang. */
    private suspend fun loadMessages(coupleId: String): List<ChatMessage> =
        sb.from("couple_messages").select {
            filter { eq("couple_id", coupleId) }
            order("created_at", Order.DESCENDING)
            limit(MESSAGE_PAGE.toLong())
        }.decodeList<JsonObject>().mapNotNull { r ->
            val id = (r["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val at = (r["created_at"] as? JsonPrimitive)?.contentOrNull
                ?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L
            ChatMessage(
                id = id,
                senderUid = (r["sender_uid"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                senderName = (r["sender_name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                body = (r["body"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                createdAt = at
            )
        }.reversed()

    fun observeMessages(coupleId: String): Flow<List<ChatMessage>> = live("couple_messages", "couple_id", coupleId) { loadMessages(coupleId) }

    suspend fun sendMessage(coupleId: String, senderName: String, body: String): Result<Unit> = runCatching {
        val text = body.trim()
        if (text.isEmpty()) throw IllegalArgumentException(tr("Pesan kosong"))
        sb.from("couple_messages").insert(buildJsonObject {
            put("couple_id", coupleId); put("sender_name", senderName.take(100)); put("body", text.take(MESSAGE_MAX))
        })
        Unit
    }.recoverCatching { throw friendlyError(it) }

    /** Waktu terakhir tiap anggota membuka obrolan (uid -> epoch ms). Kosong bila tabel belum ada. */
    private suspend fun loadChatReads(coupleId: String): Map<String, Long> = runCatching {
        sb.from("couple_chat_reads").select { filter { eq("couple_id", coupleId) } }.decodeList<JsonObject>().mapNotNull { r ->
            val uid = (r["user_id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val at = (r["read_at"] as? JsonPrimitive)?.contentOrNull
                ?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: return@mapNotNull null
            uid to at
        }.toMap()
    }.getOrDefault(emptyMap())

    fun observeChatReads(coupleId: String): Flow<Map<String, Long>> = live("couple_chat_reads", "couple_id", coupleId) { loadChatReads(coupleId) }

    suspend fun markChatRead(coupleId: String, uid: String, readAtMillis: Long) {
        sb.from("couple_chat_reads").upsert(buildJsonObject {
            put("couple_id", coupleId); put("user_id", uid); put("read_at", java.time.Instant.ofEpochMilli(readAtMillis).toString())
        }) { onConflict = "couple_id,user_id" }
    }

    suspend fun deleteMessage(coupleId: String, id: String): Result<Unit> = runCatching {
        sb.from("couple_messages").delete { filter { eq("couple_id", coupleId); eq("id", id) } }
        Unit
    }.recoverCatching { throw friendlyError(it) }

    // ------------------------------------------------------------------ kunci obrolan (pertukaran otomatis)

    suspend fun loadChatKeys(coupleId: String): List<ChatKeyRow> =
        sb.from("couple_chat_keys").select {
            filter { eq("couple_id", coupleId) }
            order("created_at", Order.ASCENDING)
        }.decodeList<JsonObject>().mapNotNull { r ->
            fun str(k: String) = (r[k] as? JsonPrimitive)?.contentOrNull
            ChatKeyRow(
                id = str("id") ?: return@mapNotNull null,
                userId = str("user_id").orEmpty(),
                deviceId = str("device_id") ?: return@mapNotNull null,
                pub = str("pub") ?: return@mapNotNull null,
                wrapped = str("wrapped"), wrappedByPub = str("wrapped_by_pub"),
                createdAt = str("created_at")?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L
            )
        }

    fun observeChatKeys(coupleId: String): Flow<List<ChatKeyRow>> = live("couple_chat_keys", "couple_id", coupleId) { loadChatKeys(coupleId) }

    suspend fun publishChatKey(coupleId: String, deviceId: String, pub: String) {
        sb.from("couple_chat_keys").upsert(buildJsonObject {
            put("couple_id", coupleId); put("device_id", deviceId); put("pub", pub)
        }) { onConflict = "couple_id,device_id"; ignoreDuplicates = true }
    }

    suspend fun fulfillChatKey(rowId: String, wrapped: String, byPub: String) {
        sb.from("couple_chat_keys").update(buildJsonObject { put("wrapped", wrapped); put("wrapped_by_pub", byPub) }) { filter { eq("id", rowId) } }
    }

    suspend fun deleteChatKey(rowId: String) {
        sb.from("couple_chat_keys").delete { filter { eq("id", rowId) } }
    }

    // ------------------------------------------------------------------ tugas

    fun observeTasks(coupleId: String): Flow<List<CoupleTask>> = live("couple_docs", "couple_id", coupleId) {
        docs(coupleId, "tasks").map { (id, d) ->
            CoupleTask(
                id = id, title = d.s("title"), notes = d.s("notes"), assigneeUid = d.s("assigneeUid"),
                dueAt = d.lng("dueAt"), remindBeforeMin = d.lng("remindBeforeMin")?.toInt(),
                done = d["done"] as? Boolean ?: false, doneByName = d.s("doneByName"),
                createdByName = d.s("createdByName"), createdByUid = d.s("createdByUid"), createdAt = d.lng("createdAt") ?: 0L
            )
        }.sortedWith(compareBy<CoupleTask> { it.done }.thenBy { it.dueAt ?: Long.MAX_VALUE }.thenBy { it.createdAt })
    }

    /** Tambah ([id] null) atau ubah tugas. Status selesai dan pembuat tidak berubah saat mengubah. */
    suspend fun saveTask(
        coupleId: String, id: String?, title: String, notes: String, assigneeUid: String,
        dueAt: Long?, remindBeforeMin: Int?, createdByName: String, createdByUid: String
    ): Result<Unit> = runCatching {
        val clean = title.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) throw IllegalArgumentException(tr("Judul tugas wajib diisi"))
        val old = id?.let { getDoc(coupleId, "tasks", it) }
        // Pengingat tanpa jatuh tempo tidak punya arti
        val remind = if (dueAt != null) remindBeforeMin?.coerceIn(0, 7 * 24 * 60) else null
        putDoc(coupleId, "tasks", id ?: UUID.randomUUID().toString(), (old ?: mapOf(
            "done" to false, "doneByName" to "", "createdByName" to createdByName.take(60), "createdByUid" to createdByUid, "createdAt" to System.currentTimeMillis()
        )) + mapOf(
            "title" to clean.take(200), "notes" to notes.trim().take(1000), "assigneeUid" to assigneeUid,
            "dueAt" to dueAt, "remindBeforeMin" to remind
        ))
    }.recoverCatching { throw friendlyError(it) }

    suspend fun setTaskDone(coupleId: String, id: String, done: Boolean, byName: String): Result<Unit> = runCatching {
        val d = getDoc(coupleId, "tasks", id) ?: throw IllegalStateException(tr("Tugas tidak ditemukan"))
        putDoc(coupleId, "tasks", id, d + mapOf("done" to done, "doneByName" to if (done) byName.take(60) else ""))
    }.recoverCatching { throw friendlyError(it) }

    suspend fun deleteTask(coupleId: String, id: String): Result<Unit> = runCatching { deleteDoc(coupleId, "tasks", id) }

    // ------------------------------------------------------------------ aset investasi bersama

    fun observeHoldings(coupleId: String): Flow<List<com.example.data.model.CoupleHolding>> = live("couple_docs", "couple_id", coupleId) {
        docs(coupleId, "holdings").map { (id, d) ->
            com.example.data.model.CoupleHolding(id = id, kind = d.s("kind", "CRYPTO"), symbol = d.s("symbol"), name = d.s("name"), qty = d.s("qty"), avgCost = d.lng("avgCost") ?: 0L)
        }.filter { it.symbol.isNotBlank() }.sortedBy { it.symbol }
    }

    /** Tambah ([id] null) atau ubah aset. Simbol dan jumlah divalidasi dengan aturan yang sama seperti aset pribadi. */
    suspend fun saveHolding(coupleId: String, id: String?, kind: String, symbol: String, name: String, qty: String, avgCost: Long): Result<Unit> = runCatching {
        val sym = com.example.moneymanager.Holdings.normSymbol(symbol)
        val q = com.example.moneymanager.Holdings.normQty(qty)
        if (kind !in com.example.moneymanager.Holdings.KINDS || sym == null) throw IllegalArgumentException(tr("Simbol tidak valid (huruf besar/angka, maks. 20)"))
        if (q == null) throw IllegalArgumentException(tr("Jumlah harus lebih dari 0 (maks. 10 angka desimal)"))
        if (avgCost < 0 || avgCost > com.example.moneymanager.Ledger.MAX_AMOUNT) throw IllegalArgumentException(tr("Harga beli tidak valid"))
        putDoc(coupleId, "holdings", id ?: UUID.randomUUID().toString(), mapOf("kind" to kind, "symbol" to sym, "name" to name.trim().take(60), "qty" to q, "avgCost" to avgCost))
    }.recoverCatching { throw friendlyError(it) }

    suspend fun deleteHolding(coupleId: String, id: String): Result<Unit> = runCatching { deleteDoc(coupleId, "holdings", id) }

    companion object {
        private const val TAG = "CoupleRepository"
        private const val MESSAGE_PAGE = 200
        const val MESSAGE_MAX = 2000
        private const val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // tanpa I, O, 0, 1 (mudah tertukar)
        val INVITE_CODE_REGEX = Regex("^DW-[A-HJ-NP-Z2-9]{8}$")
        private val secureRandom = java.security.SecureRandom()

        /**
         * Ambil kode undangan dari teks yang ditempel: tautan `https://drack.site/join?code=DW-XXXXXXXX`,
         * `drackwallet://couple/join?code=...`, kode `DW-XXXXXXXX` (huruf kecil/spasi boleh), atau 8 karakternya saja.
         * Null bila tidak ada kode yang sah.
         */
        fun parseInviteCode(input: String): String? {
            val raw = input.trim()
            if (raw.isEmpty()) return null
            val fromParam = Regex("[?&]code=([^&#\\s]+)", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.get(1)
            val candidate = (fromParam ?: Regex("DW[-\\s]?[A-Za-z0-9]{8}", RegexOption.IGNORE_CASE).find(raw)?.value ?: raw)
                .let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                .uppercase().filter { it.isLetterOrDigit() }
            val body = when {
                candidate.length == 10 && candidate.startsWith("DW") -> candidate.substring(2)
                candidate.length == 8 -> candidate
                else -> return null
            }
            return "DW-$body".takeIf { INVITE_CODE_REGEX.matches(it) }
        }

        /** Pesan galat yang bisa dibaca pengguna (koneksi, sesi habis); pesan lain dibiarkan apa adanya. */
        fun friendlyError(e: Throwable): Throwable {
            val chain = generateSequence(e) { it.cause }.take(6).toList()
            val m = chain.joinToString(" ") { "${it::class.java.simpleName} ${it.message.orEmpty()}" }
            return when {
                chain.any { it is java.net.UnknownHostException || it is java.net.ConnectException || it is java.net.SocketTimeoutException } ||
                    m.contains("HttpRequestException") || m.contains("Unable to resolve host", true) || m.contains("timeout", true) ->
                    IllegalStateException(tr("Tidak ada koneksi internet. Coba lagi."), e)
                m.contains("JWT", true) || m.contains("not authenticated", true) ->
                    IllegalStateException(tr("Sesi masuk habis. Keluar lalu masuk lagi."), e)
                m.contains("row-level security", true) || m.contains("42501") ->
                    IllegalStateException(tr("Akses ditolak server. Coba keluar lalu masuk lagi."), e)
                else -> e
            }
        }

        /** Kode undangan acak 8 karakter (~1,1 triliun kemungkinan) dari SecureRandom. */
        fun newInviteCode(): String =
            "DW-" + (1..8).map { INVITE_ALPHABET[secureRandom.nextInt(INVITE_ALPHABET.length)] }.joinToString("")
    }
}
