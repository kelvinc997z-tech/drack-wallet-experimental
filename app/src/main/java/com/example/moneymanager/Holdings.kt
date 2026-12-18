package com.example.moneymanager

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** Harga satu aset dari Worker /prices (IDR). */
data class Quote(val price: Double, val change24h: Double?, val currency: String, val native: Double?)

/** Untung/rugi terhadap harga beli rata-rata. */
data class Pnl(val rp: Long, val pct: Double)

/**
 * Pelacak aset kripto / ETF / saham: logika murni. Sama dengan web/src/data/holdings.ts.
 * qty = string desimal kanonik ("0.0025"); nilai = qty × harga live, dibulatkan ke rupiah (HALF_UP).
 */
object Holdings {
    // Lewat proxy drack.site/api (web/functions): *.workers.dev diblokir sebagian ISP Indonesia
    const val PRICES_URL = "https://drack.site/api/prices"
    const val POLL_MS = 45_000L
    val KINDS = listOf("CRYPTO", "ETF", "STOCK", "GOLD")
    private val QTY = Regex("^[0-9]{1,15}(\\.[0-9]{1,10})?$")
    private val SYMBOL = Regex("^[A-Z0-9^][A-Z0-9.=-]{0,19}$")

    /** "0,0025" / " 1.50 " → "0.0025" / "1.5"; tidak valid atau 0 → null. */
    fun normQty(input: String): String? {
        val s = input.trim().replace(Regex("\\s"), "").replaceFirst(',', '.')
        if (!QTY.matches(s)) return null
        val bd = BigDecimal(s)
        if (bd.signum() <= 0) return null
        return bd.stripTrailingZeros().toPlainString()
    }

    fun normSymbol(s: String): String? = s.trim().uppercase().takeIf { SYMBOL.matches(it) }

    fun priceKey(kind: String, symbol: String) = (when (kind) { "CRYPTO" -> "c:"; "GOLD" -> "g:"; else -> "s:" }) + symbol
    fun priceKey(h: HoldingEntity) = priceKey(h.kind, h.symbol)

    fun value(qty: String, price: Double): Long =
        BigDecimal(qty).multiply(BigDecimal.valueOf(price)).setScale(0, RoundingMode.HALF_UP).toLong()

    fun pnl(qty: String, price: Double, avgCost: Long): Pnl? {
        if (avgCost <= 0) return null
        val cost = BigDecimal(qty).multiply(BigDecimal.valueOf(avgCost)).setScale(0, RoundingMode.HALF_UP).toLong()
        val rp = value(qty, price) - cost
        return Pnl(rp, if (cost > 0) rp.toDouble() / cost * 100 else 0.0)
    }

    /** Untung/rugi gabungan semua aset yang punya harga dan harga beli rata-rata; null bila tak ada satu pun. */
    fun totalPnl(hs: List<HoldingEntity>, q: Map<String, Quote>): Pnl? {
        var cost = 0L; var value = 0L
        for (h in hs) {
            val p = q[priceKey(h)] ?: continue
            if (h.avgCost <= 0) continue
            cost += BigDecimal(h.qty).multiply(BigDecimal.valueOf(h.avgCost)).setScale(0, RoundingMode.HALF_UP).toLong()
            value += value(h.qty, p.price)
        }
        if (cost <= 0) return null
        return Pnl(value - cost, (value - cost).toDouble() / cost * 100)
    }

    fun total(hs: List<HoldingEntity>, q: Map<String, Quote>): Long = hs.sumOf { h -> q[priceKey(h)]?.let { value(h.qty, it.price) } ?: 0L }

    /** Dokumen cloud → entitas; dokumen rusak dibuang (null). */
    fun fromDoc(id: Long, kind: String, symbol: String, qty: String, name: String, avgCost: Long, note: String): HoldingEntity? {
        val k = kind.takeIf { it in KINDS } ?: return null
        val sym = normSymbol(symbol) ?: return null
        val q = normQty(qty) ?: return null
        return HoldingEntity(id = id, kind = k, symbol = sym, name = name.take(60), qty = q, avgCost = avgCost.coerceAtLeast(0), note = note.take(200))
    }

    /** Jawaban Worker → (kunci → harga, waktu); entri rusak dibuang. */
    fun parsePrices(body: String): Pair<Map<String, Quote>, Long> {
        val o = runCatching { JSONObject(body) }.getOrNull() ?: return emptyMap<String, Quote>() to System.currentTimeMillis()
        val ps = o.optJSONObject("prices")
        val out = LinkedHashMap<String, Quote>()
        ps?.keys()?.forEach { k ->
            val v = ps.optJSONObject(k) ?: return@forEach
            val price = v.optDouble("price", Double.NaN)
            if (!Regex("^(c|s|fx|g):").containsMatchIn(k) || price.isNaN() || price.isInfinite() || price < 0) return@forEach
            fun d(n: String) = if (v.isNull(n)) null else v.optDouble(n, Double.NaN).takeIf { !it.isNaN() && !it.isInfinite() }
            out[k] = Quote(price, d("change24h"), v.optString("currency", "IDR"), d("native"))
        }
        val at = o.optLong("updatedAt", 0L).takeIf { it > 0 } ?: System.currentTimeMillis()
        return out to at
    }

    fun fmtQty(q: String): String {
        val parts = q.split('.')
        val int = parts[0].reversed().chunked(3).joinToString(".").reversed()
        return if (parts.size > 1) "$int,${parts[1]}" else int
    }

    fun fmtPrice(v: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = if (v < 1) 6 else if (v < 1000) 2 else 0 }
        return "Rp " + nf.format(v)
    }

    fun fmtChange(c: Double?): String = if (c == null) "–" else
        (if (c > 0) "+" else if (c < 0) "−" else "") + String.format(Locale.US, "%.2f", kotlin.math.abs(c)).replace('.', ',') + "%"

    fun monogram(symbol: String) = symbol.removePrefix("^").substringBefore('.').filter { it.isLetterOrDigit() }.take(4)

    val POPULAR: Map<String, List<Pair<String, String>>> = mapOf(
        "CRYPTO" to listOf("BTC" to "Bitcoin", "ETH" to "Ethereum", "SOL" to "Solana", "BNB" to "BNB", "XRP" to "XRP", "USDT" to "Tether", "USDC" to "USD Coin", "DOGE" to "Dogecoin",
            "ADA" to "Cardano", "TRX" to "TRON", "TON" to "Toncoin", "AVAX" to "Avalanche", "DOT" to "Polkadot", "LINK" to "Chainlink", "POL" to "Polygon", "SHIB" to "Shiba Inu",
            "LTC" to "Litecoin", "BCH" to "Bitcoin Cash", "ATOM" to "Cosmos", "NEAR" to "NEAR", "APT" to "Aptos", "ARB" to "Arbitrum", "OP" to "Optimism", "SUI" to "Sui",
            "KAS" to "Kaspa", "PEPE" to "Pepe", "UNI" to "Uniswap", "XLM" to "Stellar", "ETC" to "Ethereum Classic", "FIL" to "Filecoin",
            "HYPE" to "Hyperliquid", "TAO" to "Bittensor", "ENA" to "Ethena", "ONDO" to "Ondo", "STRK" to "Starknet", "QRL" to "Quantum Resistant Ledger", "QANX" to "QANplatform", "QNT" to "Quant", "ABEL" to "Abelian", "MCM" to "Mochimo", "CELL" to "Cellframe", "AAVE" to "Aave", "RENDER" to "Render", "FET" to "ASI Alliance (FET)", "INJ" to "Injective", "SEI" to "Sei", "TIA" to "Celestia", "JUP" to "Jupiter", "WIF" to "dogwifhat", "BONK" to "Bonk", "ICP" to "Internet Computer", "HBAR" to "Hedera", "XMR" to "Monero", "ALGO" to "Algorand", "WLD" to "Worldcoin"),
        "ETF" to listOf("SPY" to "SPDR S&P 500", "VOO" to "Vanguard S&P 500", "QQQ" to "Invesco QQQ", "VTI" to "Vanguard Total Market", "IVV" to "iShares Core S&P 500",
            "GLD" to "SPDR Gold", "SCHD" to "Schwab US Dividend", "VT" to "Vanguard Total World", "ARKK" to "ARK Innovation", "XLK" to "Technology Select",
            "DIA" to "SPDR Dow Jones", "IWM" to "iShares Russell 2000", "VUG" to "Vanguard Growth", "VGT" to "Vanguard Info Tech", "SMH" to "VanEck Semiconductor", "SOXX" to "iShares Semiconductor", "TLT" to "iShares 20+ Year Treasury", "IBIT" to "iShares Bitcoin Trust", "ETHA" to "iShares Ethereum Trust", "JEPI" to "JPMorgan Equity Premium", "VNQ" to "Vanguard Real Estate", "SLV" to "iShares Silver"),
        "STOCK" to listOf("BBCA.JK" to "Bank Central Asia", "BBRI.JK" to "Bank Rakyat Indonesia", "BMRI.JK" to "Bank Mandiri", "TLKM.JK" to "Telkom Indonesia", "ASII.JK" to "Astra International",
            "BBNI.JK" to "Bank Negara Indonesia", "GOTO.JK" to "GoTo", "ANTM.JK" to "Aneka Tambang", "AAPL" to "Apple", "NVDA" to "NVIDIA", "MSFT" to "Microsoft",
            "GOOGL" to "Alphabet", "AMZN" to "Amazon", "TSLA" to "Tesla", "META" to "Meta",
            "NFLX" to "Netflix", "AMD" to "AMD", "AVGO" to "Broadcom", "TSM" to "TSMC", "BRK-B" to "Berkshire Hathaway", "JPM" to "JPMorgan Chase", "V" to "Visa", "MA" to "Mastercard", "COIN" to "Coinbase", "MSTR" to "Strategy", "PLTR" to "Palantir", "HOOD" to "Robinhood", "ORCL" to "Oracle", "INTC" to "Intel", "DIS" to "Disney", "KO" to "Coca-Cola", "WMT" to "Walmart", "COST" to "Costco", "UBER" to "Uber", "BABA" to "Alibaba"),
        "GOLD" to listOf("XAU" to "Emas (per gram)")
    )

    /** Kripto tanpa logo di paket ikon: lencana bulat warna koin + teks (warna latar, teks). */
    val CRYPTO_BADGE: Map<String, Pair<Long, String>> = mapOf(
    )

    /** Warna merek ETF/saham untuk lencana bulat (teks = monogram); sama dengan TICKER_COLOR di holdings.ts. */
    val TICKER_COLOR: Map<String, Long> = mapOf(
        "AAPL" to 0xFF111111L, "NVDA" to 0xFF76B900L, "MSFT" to 0xFF00A4EFL, "GOOGL" to 0xFF4285F4L, "AMZN" to 0xFFFF9900L, "TSLA" to 0xFFE31937L, "META" to 0xFF0866FFL, "NFLX" to 0xFFE50914L, "AMD" to 0xFF111111L, "AVGO" to 0xFFCC092FL, "TSM" to 0xFFC4161CL, "BRK-B" to 0xFF000080L, "JPM" to 0xFF0F5BA7L, "V" to 0xFF1A1F71L, "MA" to 0xFFEB001BL, "COIN" to 0xFF0052FFL, "MSTR" to 0xFFFF4F00L, "PLTR" to 0xFF101113L, "HOOD" to 0xFF00C805L, "ORCL" to 0xFFC74634L, "INTC" to 0xFF0071C5L, "DIS" to 0xFF113CCFL, "KO" to 0xFFF40009L, "WMT" to 0xFF0071CEL, "COST" to 0xFFE31837L, "UBER" to 0xFF000000L, "BABA" to 0xFFFF6A00L, "XAU" to 0xFFC9A227L, "BBCA.JK" to 0xFF0060AFL, "BBRI.JK" to 0xFF00529CL, "BMRI.JK" to 0xFF003D79L, "TLKM.JK" to 0xFFE42313L, "BBNI.JK" to 0xFFF15A23L, "GOTO.JK" to 0xFF00AA13L, "ASII.JK" to 0xFF1D4F91L, "SPY" to 0xFFD6001CL, "GLD" to 0xFFD6001CL, "DIA" to 0xFFD6001CL, "XLK" to 0xFFD6001CL, "VOO" to 0xFF96151DL, "VTI" to 0xFF96151DL, "VT" to 0xFF96151DL, "VUG" to 0xFF96151DL, "VGT" to 0xFF96151DL, "VNQ" to 0xFF96151DL, "IVV" to 0xFF111111L, "IWM" to 0xFF111111L, "SOXX" to 0xFF111111L, "TLT" to 0xFF111111L, "IBIT" to 0xFF111111L, "ETHA" to 0xFF111111L, "SLV" to 0xFF111111L, "QQQ" to 0xFF001F5FL, "SCHD" to 0xFF00A0DFL, "ARKK" to 0xFF111111L, "SMH" to 0xFF0A2240L, "JEPI" to 0xFF0F5BA7L
    )

    /** Emas (kontrak berjangka COMEX, USD per troy ons) lewat Yahoo; dikonversi ke IDR oleh Worker. */
    const val GOLD_KEY = "s:GC=F"
    /** Pita harga pasar di Beranda: aset pengguna + kripto utama, emas, kurs USD. */
    /**
     * Daftar pantau yang berlaku: pilihan pengguna, atau bila belum pernah diubah, aset populer saat belum punya aset
     * (sama dengan pita lama) dan kosong bila sudah punya aset.
     */
    fun watchKeys(owned: Collection<String>, watch: List<String>?) = watch ?: if (owned.isEmpty()) TICKER_DEFAULT else emptyList()
    /** Pita di tab Investasi: aset milik + daftar pantau. */
    fun assetTickerKeys(hs: List<HoldingEntity>, watch: List<String>?): List<String> {
        val owned = hs.map { priceKey(it) }
        return (owned + watchKeys(owned, watch)).distinct().take(40)
    }
    /** Pita Beranda: aset milik + daftar pantau + emas dan kurs USD (dipakai konversi mata uang tampilan). */
    fun homeTickerKeys(hs: List<HoldingEntity>, watch: List<String>? = null): List<String> {
        val owned = hs.map { priceKey(it) }
        val w = watch ?: listOf("c:BTC", "c:ETH")
        return (owned + w + listOf(GOLD_KEY, "fx:USD")).distinct().take(40)
    }

    /** Pita harga saat belum punya aset. */
    val TICKER_DEFAULT = listOf("c:BTC", "c:ETH", "c:SOL", "c:XRP", "s:SPY", "s:QQQ", "s:BBCA.JK", "s:TLKM.JK")

    fun displayName(h: HoldingEntity) = h.name.ifBlank { POPULAR[h.kind]?.firstOrNull { it.first == h.symbol }?.second ?: h.symbol }

    // ---------------------------------------------------------------- jaringan & cache
    private const val PREFS = "drack_prices"

    /** Harga terakhir yang tersimpan (untuk offline). */
    fun cached(ctx: Context): Pair<Map<String, Quote>, Long> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return parsePrices(p.getString("body", null) ?: return emptyMap<String, Quote>() to 0L).let { it.first to p.getLong("at", 0L) }
    }

    /** GET /prices (maks. 40 kunci). Melempar exception bila gagal. */
    suspend fun fetch(ctx: Context, keys: Collection<String>): Pair<Map<String, Quote>, Long> = withContext(Dispatchers.IO) {
        val ids = keys.distinct().sorted().take(40).joinToString(",")
        val conn = java.net.URL("$PRICES_URL?ids=" + java.net.URLEncoder.encode(ids, "UTF-8")).openConnection() as java.net.HttpURLConnection
        try {
            conn.connectTimeout = 10_000; conn.readTimeout = 15_000
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val r = parsePrices(body)
            // Gabungkan dengan cache lama agar aset lain tetap punya harga terakhir saat offline
            val (old, _) = cached(ctx)
            val merged = old + r.first
            val o = JSONObject().put("prices", JSONObject().apply {
                merged.forEach { (k, q) -> put(k, JSONObject().put("price", q.price).put("change24h", q.change24h ?: JSONObject.NULL).put("currency", q.currency).put("native", q.native ?: JSONObject.NULL)) }
            }).put("updatedAt", r.second)
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("body", o.toString()).putLong("at", r.second).apply()
            merged to r.second
        } finally { conn.disconnect() }
    }
}
