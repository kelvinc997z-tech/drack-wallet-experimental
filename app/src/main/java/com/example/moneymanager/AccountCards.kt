package com.example.moneymanager

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Ringkasan kartu rekening: pengeluaran minggu ini (Senin–sekarang) dan saldo akhir hari selama 30 hari. */
data class CardStats(val weekOut: Long, val spark: List<Long>)

/** Logika tampilan "tumpukan kartu" rekening. Sama dengan web/src/data/accountCards.ts. */
object AccountCards {
    /** Permukaan kartu: gelap DRACK (sama dengan DialogSurface malam), di tema terang maupun gelap (gaya dua nada). */
    const val CARD_BASE = 0xFF1A1F1C
    /** Kekuatan aksen di bagian atas kartu: kartu terbuka lebih terang, strip lebih redup. */
    const val ACCENT_OPEN = 0.45f
    const val ACCENT_STRIP = 0.28f

    /** Aksen DRACK per jenis (bukan warna merek): Bank lavender, E-Wallet ungu kebiruan, Tunai mint, Tabungan amber, Kartu kredit coral. */
    fun accent(type: String): Long = when (AccountType.from(type)) {
        AccountType.BANK -> 0xFFC4B5FD
        AccountType.EWALLET -> 0xFF8EA2FF
        AccountType.TUNAI -> 0xFF5BE6A8
        AccountType.TABUNGAN -> 0xFFFFD166
        AccountType.INVESTASI -> 0xFFC4B5FD
        AccountType.KARTU_KREDIT -> 0xFFFF9B9B
        AccountType.LAINNYA -> 0xFF94A3B8
    }

    /** Aksen kedua di bawah gradien (Investasi: lavender → mint); null = memudar ke permukaan. */
    fun accent2(type: String): Long? = if (AccountType.from(type) == AccountType.INVESTASI) 0xFF5BE6A8 else null

    /** Campuran warna ARGB: a = porsi [over] (0..1). */
    fun mix(base: Long, over: Long, a: Float): Long {
        fun ch(c: Long, sh: Int) = ((c shr sh) and 0xFF).toFloat()
        fun m(sh: Int) = (ch(base, sh) * (1 - a) + ch(over, sh) * a).toInt().coerceIn(0, 255).toLong() shl sh
        return 0xFF000000 or m(16) or m(8) or m(0)
    }

    /** Warna atas & bawah gradien kartu. */
    fun gradient(type: String, open: Boolean, custom: Long? = null): Pair<Long, Long> {
        // Warna pilihan pengguna dipakai apa adanya (sedikit lebih gelap di bawah), tidak dicampur gelap, di tema terang maupun gelap
        if (custom != null) return custom to mix(custom, 0xFF000000, 0.22f)
        val a = if (open) ACCENT_OPEN else ACCENT_STRIP
        val acc2 = accent2(type)
        return mix(CARD_BASE, accent(type), a) to (acc2?.let { mix(CARD_BASE, it, a * 0.6f) } ?: mix(CARD_BASE, accent(type), a * 0.25f))
    }

    /** Pilihan warna kartu cepat (dipakai penuh sebagai warna kartu). */
    val PALETTE = longArrayOf(0xFFC4B5FD, 0xFF8EA2FF, 0xFF5BE6A8, 0xFFFFD166, 0xFFFF9B9B, 0xFFF472B6, 0xFF38BDF8, 0xFFFB923C, 0xFF2DD4BF, 0xFFA3E635)

    /** Teks di atas kartu: putih atau hampir hitam, mana yang kontrasnya lebih tinggi (≥ 4,5:1, dites). */
    fun textOn(bg: Long): Long = if (BrandLogos.whiteBetter(bg)) 0xFFFFFFFF else 0xFF111111

    /** Pengeluaran = OUT bukan transfer dan bukan setoran ke kantong. */
    private fun isSpend(t: LedgerTx) = t.type == TxType.OUT && !t.isTransfer && t.pocketId == null

    fun stats(accountId: Long, balance: Long, txs: List<LedgerTx>, now: Long, zone: ZoneId): CardStats {
        val mine = txs.filter { it.accountId == accountId }
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        val weekOut = mine.filter { isSpend(it) && it.date in weekStart..now }.sumOf { it.amount }
        val from = today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli()
        // Tanpa transaksi 30 hari terakhir: tidak ada grafik (jangan menggambar garis datar palsu)
        if (mine.none { it.date >= from }) return CardStats(weekOut, emptyList())
        val spark = (29 downTo 0).map { back ->
            val endOfDay = endOf(today.minusDays(back.toLong()), zone)
            balance - mine.filter { it.date >= endOfDay }.sumOf { if (it.type == TxType.IN) it.amount else -it.amount }
        }
        return CardStats(weekOut, spark)
    }

    private fun endOf(d: LocalDate, zone: ZoneId) = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** "Rp 48.750.000" → ("Rp 48.750", ".000"): ribuan terakhir ditampilkan lebih tipis. */
    fun splitThousands(formatted: String): Pair<String, String> {
        val i = formatted.lastIndexOf('.')
        return if (i < 0 || formatted.length - i != 4) formatted to "" else formatted.substring(0, i) to formatted.substring(i)
    }
}
