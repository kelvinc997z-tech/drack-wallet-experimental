package com.example.moneymanager

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * Mata uang TAMPILAN. Data tetap disimpan dalam rupiah; hanya teks yang dikonversi (kurs = rupiah per 1 unit,
 * dari Worker /prices fx:KODE). Kurs hilang → tetap rupiah. Sama dengan web/src/data/money.ts.
 */
object Money {
    val CURRENCIES = listOf("IDR", "USD", "SGD", "MYR", "EUR", "JPY", "CNY", "AUD", "GBP")
    private val SYMBOL = mapOf("IDR" to "Rp", "USD" to "US$", "SGD" to "S$", "MYR" to "RM", "EUR" to "€", "JPY" to "¥", "CNY" to "CN¥", "AUD" to "A$", "GBP" to "£")
    fun symbol(code: String) = SYMBOL[code] ?: code
    fun decimals(code: String) = if (code == "IDR" || code == "JPY") 0 else 2

    /** Format rupiah lama: "Rp 1.234" / "-Rp 1.234". */
    fun idr(v: Long): String = (if (v < 0) "-" else "") + "Rp " + dots(kotlin.math.abs(v))

    /** Pemisah ribuan titik, "1234567" menjadi "1.234.567". Ditulis sendiri karena dipakai di tiap baris dan tiap frame hitungan saldo. */
    fun dots(v: Long): String {
        val t = v.toString(); val sign = if (v < 0) 1 else 0; val n = t.length - sign
        if (n <= 3) return t
        val b = StringBuilder(t.length + n / 3)
        for (i in t.indices) { if (i > sign && (t.length - i) % 3 == 0) b.append('.'); b.append(t[i]) }
        return b.toString()
    }

    /** Pemformat angka Indonesia per jumlah desimal, dibuat sekali per utas (membuatnya mahal, dan tidak aman dipakai bersama antar utas). */
    private val formats = object : ThreadLocal<HashMap<Int, NumberFormat>>() { override fun initialValue() = HashMap<Int, NumberFormat>() }
    internal fun numberFormat(min: Int, max: Int): NumberFormat = formats.get()!!.getOrPut(min * 100 + max) {
        NumberFormat.getNumberInstance(Locale("id", "ID")).apply { minimumFractionDigits = min; maximumFractionDigits = max }
    }

    /** idr dalam mata uang [code] dengan kurs [rate] (rupiah per unit); kurs tidak ada/≤0 atau IDR → rupiah. */
    fun format(v: Long, code: String, rate: Double?): String {
        if (code == "IDR" || rate == null || !(rate > 0)) return idr(v)
        val d = decimals(code)
        val x = BigDecimal.valueOf(kotlin.math.abs(v)).divide(BigDecimal.valueOf(rate), d, RoundingMode.HALF_UP)
        val nf = numberFormat(d, d)
        return (if (v < 0 && x.signum() != 0) "-" else "") + symbol(code) + " " + nf.format(x)
    }
}

/** Mata uang tampilan aktif (diisi AppPrefs). */
object DisplayCurrency {
    @Volatile var code: String = "IDR"
    @Volatile var rate: Double? = null
}
