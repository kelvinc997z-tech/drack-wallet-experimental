package com.example.moneymanager

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Preferensi tampilan lokal (tidak disinkron): mata uang tampilan + kurs, bahasa suara, pita harga, gaya bilah
 * navigasi, tingkat animasi. Tema tetap di ThemeState (ditambah mode dua nada).
 */
object AppPrefs {
    private var sp: SharedPreferences? = null

    var voiceLang by mutableStateOf("id"); private set
    var currency by mutableStateOf("IDR"); private set
    /** Kurs rupiah per 1 unit, per kode; diperbarui dari Worker /prices fx:KODE. */
    var fxRates by mutableStateOf<Map<String, Double>>(emptyMap()); private set
    var fxAt by mutableStateOf(0L); private set
    var tickerOn by mutableStateOf(false); private set
    var tickerMove by mutableStateOf(true); private set
    /** Daftar pantau harga (kunci c:BTC, s:SPY, …); null = belum pernah diubah, pakai bawaan (lihat [Holdings.watchKeys]). */
    var watchlist by mutableStateOf<List<String>?>(null); private set
    var navGlass by mutableStateOf(true); private set
    /** Warna tema bawaan: id [FreshScheme] ("netral", "mint"). */
    var palette by mutableStateOf("netral"); private set
    /** Efek kaca (latar blur + kartu kaca beku) di tema bawaan. Bawaan: nyala. */
    var glassFx by mutableStateOf(true); private set
    /** Lencana streak (api) di kartu saldo Beranda. Bawaan: tampil. */
    var showStreak by mutableStateOf(true); private set
    /** Mode ringan: "auto" (ikut kemampuan HP), "on" (selalu ringan), "off" (selalu efek penuh). */
    var perfMode by mutableStateOf("auto"); private set
    /** Gaya ikon pengaturan: "line" (ikon garis satu warna di ubin kotak bulat, bawaan) atau "color" (ikon berwarna di lingkaran). */
    var iconStyle by mutableStateOf("line"); private set
    /** Bagian daftar yang sedang dilipat (mis. "rekening", "investasi"); diingat antar buka aplikasi. */
    var collapsed by mutableStateOf<Set<String>>(emptySet()); private set
    /** Pilihan animasi: "auto" (Otomatis, bawaan) | "fast" (Penuh) | "off" (Cepat). Animasi panjang lama sudah dibuang. */
    var animChoice by mutableStateOf("auto"); private set
    /** Animasi yang berlaku: Otomatis memilih Cepat ("off") di HP lemah atau saat hemat baterai, selain itu Penuh ("fast"). */
    val animation: String get() = if (animChoice != "auto") animChoice else if (Perf.weakDevice || Perf.powerSave) "off" else "fast"
    /** Kecepatan refresh layar: "max" (bawaan), "adaptive", atau "60". Lihat [RefreshRate]. */
    var refreshRate by mutableStateOf(RefreshRate.DEFAULT); private set
    /** Warna kartu rekening pilihan pengguna: id rekening → ARGB. Hanya di perangkat ini (tidak ikut sinkron). */
    var cardColors by mutableStateOf<Map<Long, Long>>(emptyMap()); private set

    /** Template kartu bank pilihan: id rekening → id template produk (mis. "gold"). Hanya di perangkat ini. */
    var cardTemplates by mutableStateOf<Map<Long, String>>(emptyMap()); private set

    /** Tes: lupakan berkas yang terbuka supaya [init] membaca ulang seperti saat aplikasi dibuka lagi. */
    internal fun forgetForTest() { sp = null }

    fun init(ctx: Context) {
        if (sp != null) return
        val p = ctx.applicationContext.getSharedPreferences("drack_prefs", Context.MODE_PRIVATE).also { sp = it }
        voiceLang = p.getString("voice_lang", "id") ?: "id"
        currency = p.getString("currency", "IDR")?.takeIf { it in Money.CURRENCIES } ?: "IDR"
        fxRates = (p.getString("fx_rates", "") ?: "").split(';').mapNotNull { e ->
            val (k, v) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            v.toDoubleOrNull()?.takeIf { it > 0 }?.let { k to it }
        }.toMap()
        fxAt = p.getLong("fx_at", 0L)
        tickerOn = p.getBoolean("ticker_on", false)
        tickerMove = p.getBoolean("ticker_move", true)
        watchlist = p.getString("watchlist", null)?.split(',')?.filter { it.isNotBlank() }
        navGlass = p.getBoolean("nav_glass", true)
        palette = p.getString("palette", "netral") ?: "netral"
        glassFx = p.getBoolean("glass_fx", true)
        showStreak = p.getBoolean("show_streak", true)
        perfMode = p.getString("perf_mode", "auto")?.takeIf { it in listOf("auto", "on", "off") } ?: "auto"
        iconStyle = p.getString("icon_style", "line")?.takeIf { it == "line" || it == "color" } ?: "line"
        collapsed = p.getStringSet("collapsed_sections", emptySet())?.toSet() ?: emptySet()
        // "full" lama (animasi panjang) menjadi Otomatis
        animChoice = p.getString("animation", "auto")?.takeIf { it == "off" || it == "fast" } ?: "auto"
        refreshRate = p.getString("refresh_rate", RefreshRate.DEFAULT)?.takeIf { it in RefreshRate.ALL } ?: RefreshRate.DEFAULT
        cardColors = (p.getString("card_colors", "") ?: "").split(';').mapNotNull { e ->
            val (k, v) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val id = k.toLongOrNull() ?: return@mapNotNull null
            val c = v.toLongOrNull() ?: return@mapNotNull null
            id to c
        }.toMap()
        cardTemplates = (p.getString("card_templates", "") ?: "").split(';').mapNotNull { e ->
            val (k, v) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            k.toLongOrNull()?.let { it to v }
        }.toMap()
        applyCurrency()
    }

    private fun applyCurrency() { DisplayCurrency.code = currency; DisplayCurrency.rate = fxRates[currency] }

    fun chooseVoiceLang(v: String) { voiceLang = v; sp?.edit()?.putString("voice_lang", v)?.apply() }
    fun chooseCurrency(v: String) { currency = v; sp?.edit()?.putString("currency", v)?.apply(); applyCurrency() }
    fun chooseTickerOn(v: Boolean) { tickerOn = v; sp?.edit()?.putBoolean("ticker_on", v)?.apply() }
    fun saveWatchlist(v: List<String>) {
        val w = v.distinct().take(40)
        watchlist = w; sp?.edit()?.putString("watchlist", w.joinToString(","))?.apply()
    }
    /** Kembali ke daftar pantau bawaan. */
    fun resetWatchlist() { watchlist = null; sp?.edit()?.remove("watchlist")?.apply() }
    fun chooseTickerMove(v: Boolean) { tickerMove = v; sp?.edit()?.putBoolean("ticker_move", v)?.apply() }
    fun choosePalette(v: String) { palette = v; sp?.edit()?.putString("palette", v)?.apply() }
    fun setCollapsed(key: String, v: Boolean) {
        collapsed = if (v) collapsed + key else collapsed - key
        sp?.edit()?.putStringSet("collapsed_sections", collapsed)?.apply()
    }
    fun chooseShowStreak(v: Boolean) { showStreak = v; sp?.edit()?.putBoolean("show_streak", v)?.apply() }
    fun chooseIconStyle(v: String) { iconStyle = v; sp?.edit()?.putString("icon_style", v)?.apply() }
    fun choosePerfMode(v: String) { perfMode = v; sp?.edit()?.putString("perf_mode", v)?.apply() }
    fun chooseGlassFx(v: Boolean) { glassFx = v; sp?.edit()?.putBoolean("glass_fx", v)?.apply() }
    fun chooseNavGlass(v: Boolean) { navGlass = v; sp?.edit()?.putBoolean("nav_glass", v)?.apply() }
    fun chooseAnimation(v: String) { val a = v.takeIf { it == "off" || it == "fast" } ?: "auto"; animChoice = a; sp?.edit()?.putString("animation", a)?.apply() }
    fun chooseRefreshRate(v: String) { refreshRate = v; sp?.edit()?.putString("refresh_rate", v)?.apply() }

    /** Warna kartu satu rekening; null = kembali ke warna bawaan jenis. */
    fun setCardColor(accountId: Long, color: Long?) {
        cardColors = if (color == null) cardColors - accountId else cardColors + (accountId to color)
        sp?.edit()?.putString("card_colors", cardColors.entries.joinToString(";") { "${it.key}=${it.value}" })?.apply()
    }

    fun setCardTemplate(accountId: Long, id: String?) {
        cardTemplates = if (id == null) cardTemplates - accountId else cardTemplates + (accountId to id)
        sp?.edit()?.putString("card_templates", cardTemplates.entries.joinToString(";") { "${it.key}=${it.value}" })?.apply()
    }

    /** Simpan kurs dari jawaban /prices (kunci fx:KODE). */
    fun saveFx(quotes: Map<String, Quote>, at: Long) {
        val got = quotes.filterKeys { it.startsWith("fx:") }.mapKeys { it.key.removePrefix("fx:") }.mapValues { it.value.price }.filterValues { it > 0 }
        if (got.isEmpty()) return
        fxRates = fxRates + got; fxAt = at
        sp?.edit()?.putString("fx_rates", fxRates.entries.joinToString(";") { "${it.key}=${it.value}" })?.putLong("fx_at", at)?.apply()
        applyCurrency()
    }

    /** Skala durasi animasi: Penuh ("fast") separuh durasi dasar, Cepat ("off") tanpa animasi. Durasi penuh 1x sudah dibuang. */
    val animScale: Float get() = if (animation == "off") 0f else 0.5f
}
