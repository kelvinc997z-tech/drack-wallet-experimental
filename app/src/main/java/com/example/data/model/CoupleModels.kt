package com.example.data.model


data class UserProfile(
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val coupleId: String? = null,
    val role: String = "Pasangan",
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class CoupleSpace(
    val id: String = "",
    val inviteCode: String = "",
    val coupleName: String = "Rumah Tangga Kita",
    val partner1Uid: String = "",
    val partner1Name: String = "",
    val partner1Email: String = "",
    val partner1Role: String = "Suami",
    val partner2Uid: String? = null,
    val partner2Name: String? = null,
    val partner2Email: String? = null,
    val partner2Role: String? = null,
    val memberUids: List<String> = emptyList(),
    val partner1Income: Double = 0.0,
    val partner2Income: Double = 0.0,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val isPaired: Boolean
        get() = !partner2Uid.isNullOrBlank()

    val inviteLink: String
        get() = "https://drack.site/join?code=$inviteCode"

    val deepLink: String
        get() = "drackwallet://couple/join?code=$inviteCode"

    fun getPartnerName(myUid: String): String {
        return if (myUid == partner1Uid) {
            partner2Name ?: "Menunggu Pasangan..."
        } else {
            partner1Name
        }
    }

    fun getPartnerEmail(myUid: String): String {
        return if (myUid == partner1Uid) {
            partner2Email ?: ""
        } else {
            partner1Email
        }
    }

    fun getMyRole(myUid: String): String {
        return if (myUid == partner1Uid) partner1Role else (partner2Role ?: "Pasangan")
    }

    fun getPartnerRole(myUid: String): String {
        return if (myUid == partner1Uid) (partner2Role ?: "Pasangan") else partner1Role
    }
}

data class SharedTransaction(
    val id: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val type: String = "EXPENSE", // EXPENSE or INCOME
    val category: String = "Kebutuhan Rumah Tangga",
    val wallet: String = "Kantong Bersama",
    val paidByUid: String = "",
    val paidByName: String = "",
    val splitType: String = "50_50", // 50_50, 100_PAID_BY_ME, 100_PAID_BY_PARTNER, FAIR_SHARE
    val dateMillis: Long = System.currentTimeMillis(),
    val notes: String = "",
    val reactions: Map<String, String> = emptyMap(), // partnerUid -> "❤️" or "👍"
    val createdAt: Long? = null
)

data class FamilyGoal(
    val id: String = "",
    val title: String = "",
    val targetAmount: Double = 0.0,
    val currentAmount: Double = 0.0,
    val category: String = "Tabungan Bersama",
    val targetDateMillis: Long? = null,
    val createdAt: Long? = null
)

data class GroceryItem(
    val id: String = "",
    val item: String = "",
    val isDone: Boolean = false,
    val addedByName: String = "",
    val createdAt: Long? = null,
    val price: Double = 0.0,
    val category: String = "",
    val subCategory: String = "",
    val txId: String = "" // pengeluaran Kas Bersama yang dibuat saat barang dicentang
)

/** Satu pesan obrolan pasangan (tabel couple_messages). */
data class ChatMessage(
    val id: String,
    val senderUid: String,
    val senderName: String,
    /** Isi yang sudah didekripsi: teks, id stiker, atau catatan; kosong bila [kind] == "locked". */
    val body: String,
    val createdAt: Long,
    /** text | sticker | log (catatan otomatis transaksi/belanja) | locked (terenkripsi, kunci belum ada atau berbeda). */
    val kind: String = "text",
    /** Hanya pesan saya: pending (belum sampai server) | sent | read. Kosong untuk pesan pasangan. */
    val delivery: String = ""
) {
    val isLog: Boolean get() = kind == "log"
    val isSticker: Boolean get() = kind == "sticker"
    val isLocked: Boolean get() = kind == "locked"
    val text: String get() = body
}

/** Awalan catatan otomatis versi lama (sebelum enkripsi); pesan baru membawa jenisnya di dalam muatan terenkripsi. */
const val CHAT_LOG_PREFIX = "::log:: "

/**
 * Tugas bersama. [assigneeUid] kosong = berdua. [remindBeforeMin] null = tanpa pengingat;
 * selain itu alarm berbunyi [remindBeforeMin] menit sebelum [dueAt] (0 = tepat waktu).
 */
data class CoupleTask(
    val id: String = "",
    val title: String = "",
    val notes: String = "",
    val assigneeUid: String = "",
    val dueAt: Long? = null,
    val remindBeforeMin: Int? = null,
    val done: Boolean = false,
    val doneByName: String = "",
    val createdByName: String = "",
    val createdByUid: String = "",
    val createdAt: Long = 0L
) {
    /** Saat alarm berbunyi, atau null bila tanpa jatuh tempo/pengingat. */
    val remindAt: Long? get() = if (dueAt != null && remindBeforeMin != null) dueAt - remindBeforeMin * 60_000L else null
    fun isMine(uid: String) = assigneeUid.isBlank() || assigneeUid == uid
}

data class FinancialHealthReport(
    val score: Int, // 0 - 100
    val status: String,
    val savingsRatio: Double,
    val expensesTotal: Double,
    val incomeTotal: Double,
    val balance: Double,
    val adviceList: List<String>
)

/** Jenis kantong kas bersama. Transaksi menyimpan nama kantong sebagai teks. */
data class CoupleWallet(
    val id: String,
    val name: String,
    val icon: String = "",
    val order: Int = 0,
    val note: String = "",
    /** Saldo awal (rupiah) dan jenis rekening, sama seperti rekening pribadi. Saldo kini = saldo awal + transaksi bersama di kantong ini. */
    val initialBalance: Long = 0,
    val type: String = "BANK",
    val archived: Boolean = false
)

/** Aset investasi bersama (kripto, ETF, saham, emas). [qty] dan [avgCost] mengikuti HoldingEntity pribadi. */
data class CoupleHolding(
    val id: String,
    val kind: String,
    val symbol: String,
    val name: String = "",
    val qty: String,
    val avgCost: Long = 0
)

/** Alasan nama kantong ditolak, atau null bila boleh dipakai. [selfId] = kantong yang sedang diubah. */
fun walletNameProblem(name: String, others: List<CoupleWallet>, selfId: String? = null): String? {
    val n = name.replace(Regex("\\s+"), " ").trim()
    return when {
        n.isEmpty() -> "Nama kantong wajib diisi"
        n.length > 40 -> "Nama kantong maksimal 40 karakter"
        others.any { it.id != selfId && it.name.equals(n, ignoreCase = true) } -> "Nama kantong sudah ada"
        else -> null
    }
}

object SerumaConstants {
    val WALLETS = listOf(
        "Kantong Bersama (Kas Dapur/Rumah)",
        "Tabungan Impian",
        "Rekening Darurat",
        "Dompet Pribadi"
    )

    /** Kantong bawaan (nama, ikon). Muncul sampai pasangan mengubah daftar kantongnya. */
    val DEFAULT_WALLETS = listOf(
        "Kantong Bersama (Kas Dapur/Rumah)" to "🏠",
        "Tabungan Impian" to "🎯",
        "Rekening Darurat" to "🛡",
        "Dompet Pribadi" to "👛"
    )

    val SPLIT_OPTIONS = listOf(
        "Patungan Bersama (50% : 50%)",
        "Dibayar Penuh oleh Kamu (100%)",
        "Dibayar Penuh oleh Pasangan (100%)",
        "Proporsional Gaji (Fair Share)"
    )

    fun calculateFinancialHealth(
        transactions: List<SharedTransaction>,
        goals: List<FamilyGoal>
    ): FinancialHealthReport {
        val income = transactions.filter { it.type == "INCOME" }.sumOf { it.amount }
        val expense = transactions.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val balance = income - expense
        val totalSavedInGoals = goals.sumOf { it.currentAmount }

        val savingsRatio = if (income > 0) (balance.coerceAtLeast(0.0) / income) * 100.0 else 0.0

        var score = 50
        val advice = mutableListOf<String>()

        if (income > 0) {
            if (savingsRatio >= 20.0) {
                score += 25
                advice.add("Hebat! Rasio tabungan rumah tangga mencapai ${savingsRatio.toInt()}%, melampaui batas aman 20%.")
            } else if (savingsRatio > 0) {
                score += 10
                advice.add("Tabungan positif (${savingsRatio.toInt()}%). Tingkatkan pos tabungan hingga mencapai minimal 20% penghasilan.")
            } else {
                score -= 15
                advice.add("Pengeluaran melebihi pemasukan. Evaluasi pengeluaran non-primer bersama pasangan.")
            }
        } else {
            advice.add("Catat pemasukan rutin bersama agar evaluasi keuangan lebih akurat.")
        }

        if (totalSavedInGoals > 0) {
            score += 15
            advice.add("Kalian aktif menabung untuk target impian bersama. Teruskan komitmen ini!")
        } else {
            advice.add("Belum ada tabungan impian aktif. Mulai tentukan 1 target masa depan berdua.")
        }

        if (transactions.size >= 5) {
            score += 10
            advice.add("Pencatatan keuangan sangat transparan dan konsisten antara kedua pasangan.")
        }

        val finalScore = score.coerceIn(10, 100)
        val status = when {
            finalScore >= 80 -> "Sangat Sehat & Harmonis"
            finalScore >= 60 -> "Kondisi Baik & Terkendali"
            else -> "Perlu Perhatian & Diskusi"
        }

        return FinancialHealthReport(
            score = finalScore,
            status = status,
            savingsRatio = savingsRatio,
            expensesTotal = expense,
            incomeTotal = income,
            balance = balance,
            adviceList = advice
        )
    }
}
