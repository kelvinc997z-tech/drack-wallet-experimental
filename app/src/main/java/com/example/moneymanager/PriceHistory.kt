package com.example.moneymanager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Riwayat harga untuk grafik di lembar detail harga (ketuk item pita harga).
 * Sumbernya sama dengan Worker /prices: kripto dari CoinGecko (langsung dalam IDR), ETF/saham/emas/kurs dari
 * Yahoo Finance chart (dikonversi ke IDR memakai rasio harga/native dari kutipan live, jadi kursnya sama).
 * Diambil saat lembar dibuka, disimpan di memori 60 detik per aset + rentang.
 */
object PriceHistory {
    enum class Range(val label: String, val spanMs: Long) {
        H1("1 jam", 3_600_000L), H24("24 jam", 86_400_000L), D7("7 hari", 7 * 86_400_000L), M1("1 bulan", 30 * 86_400_000L)
    }

    /** Simbol kripto → id CoinGecko. Sama dengan COINS di otp-worker/src/prices.js. */
    val COINS = mapOf(
        "BTC" to "bitcoin", "ETH" to "ethereum", "SOL" to "solana", "BNB" to "binancecoin", "XRP" to "ripple", "USDT" to "tether",
        "USDC" to "usd-coin", "DOGE" to "dogecoin", "ADA" to "cardano", "TRX" to "tron", "TON" to "the-open-network",
        "AVAX" to "avalanche-2", "DOT" to "polkadot", "LINK" to "chainlink", "POL" to "polygon-ecosystem-token",
        "MATIC" to "polygon-ecosystem-token", "SHIB" to "shiba-inu", "LTC" to "litecoin", "BCH" to "bitcoin-cash", "ATOM" to "cosmos",
        "NEAR" to "near", "APT" to "aptos", "ARB" to "arbitrum", "OP" to "optimism", "SUI" to "sui", "KAS" to "kaspa", "PEPE" to "pepe",
        "UNI" to "uniswap", "XLM" to "stellar", "ETC" to "ethereum-classic", "FIL" to "filecoin", "HYPE" to "hyperliquid",
        "TAO" to "bittensor", "ENA" to "ethena", "ONDO" to "ondo-finance", "AAVE" to "aave", "RENDER" to "render-token",
        "FET" to "fetch-ai", "INJ" to "injective-protocol", "SEI" to "sei-network", "TIA" to "celestia",
        "JUP" to "jupiter-exchange-solana", "WIF" to "dogwifcoin", "BONK" to "bonk", "ICP" to "internet-computer",
        "HBAR" to "hedera-hashgraph", "XMR" to "monero", "ALGO" to "algorand", "WLD" to "worldcoin-wld", "STRK" to "starknet",
        "QRL" to "quantum-resistant-ledger", "QANX" to "qanplatform", "ABEL" to "abelian", "MCM" to "mochimo", "CELL" to "cellframe",
        "QNT" to "quant-network"
    )
    private val YAHOO_ID = mapOf("POL" to "POL28321", "MATIC" to "POL28321", "SUI" to "SUI20947", "APT" to "APT21794", "PEPE" to "PEPE24478", "HYPE" to "HYPE32196", "TAO" to "TAO22974", "JUP" to "JUP29210")
    private const val GRAM_PER_OZ = 31.1034768

    /** Titik grafik: waktu (ms) → harga IDR. */
    data class Point(val t: Long, val price: Double)

    /** Ringkasan satu rentang: titik, tertinggi, terendah, perubahan dari titik pertama. */
    data class Series(val points: List<Point>) {
        val high get() = points.maxOfOrNull { it.price }
        val low get() = points.minOfOrNull { it.price }
        val changePct: Double? get() {
            val a = points.firstOrNull()?.price ?: return null; val b = points.last().price
            return if (a > 0) (b - a) / a * 100 else null
        }
    }

    /** Untuk tes/pratinjau: ganti pengambil data jaringan. */
    @Volatile var override: (suspend (String, Range) -> Series?)? = null

    private val cache = HashMap<String, Pair<Long, Series>>()

    /** Rupiah naik/turun 24 jam dari harga sekarang dan persen perubahannya. */
    fun changeAmount(price: Double, pct: Double?): Double? = pct?.let { price - price / (1 + it / 100.0) }

    /** Yahoo symbol + faktor konversi ke IDR untuk satu kunci harga; null = pakai CoinGecko. */
    internal fun yahooTarget(key: String, quote: Quote?): Pair<String, Double>? {
        val sym = key.substringAfter(':')
        val ratio = quote?.native?.takeIf { it > 0 }?.let { quote.price / it } ?: if (quote?.currency == "IDR") 1.0 else null
        return when {
            key.startsWith("c:") -> if (COINS.containsKey(sym)) null else ratio?.let { "${YAHOO_ID[sym] ?: sym}-USD" to it }
            key == "g:XAU" -> ratio?.let { "GC=F" to it / GRAM_PER_OZ }
            key.startsWith("fx:") -> (if (sym == "USD") "IDR=X" else "${sym}IDR=X") to 1.0
            key.startsWith("s:") -> ratio?.let { sym to it }
            else -> null
        }
    }

    fun coinGeckoUrl(id: String, r: Range) =
        "https://api.coingecko.com/api/v3/coins/$id/market_chart?vs_currency=idr&days=" + when (r) { Range.H1, Range.H24 -> "1"; Range.D7 -> "7"; Range.M1 -> "30" }

    fun yahooUrl(symbol: String, r: Range, host: String = "query1") =
        "https://$host.finance.yahoo.com/v8/finance/chart/" + java.net.URLEncoder.encode(symbol, "UTF-8") + "?" + when (r) {
            Range.H1 -> "range=1d&interval=2m"
            Range.H24 -> "range=5d&interval=15m"
            Range.D7 -> "range=1mo&interval=1h"
            Range.M1 -> "range=1mo&interval=90m"
        }

    /** {"prices":[[ms, harga], …]} → titik. */
    fun parseCoinGecko(body: String): List<Point> {
        val arr = runCatching { JSONObject(body).getJSONArray("prices") }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONArray(i) ?: return@mapNotNull null
            val v = p.optDouble(1, Double.NaN)
            if (v.isNaN() || v <= 0) null else Point(p.optLong(0), v)
        }
    }

    /** Yahoo chart → titik (harga penutupan per interval, null dilewati) × [factor]. */
    fun parseYahoo(body: String, factor: Double): List<Point> {
        val r = runCatching { JSONObject(body).getJSONObject("chart").getJSONArray("result").getJSONObject(0) }.getOrNull() ?: return emptyList()
        val ts = r.optJSONArray("timestamp") ?: return emptyList()
        val close = r.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close") ?: return emptyList()
        return (0 until minOf(ts.length(), close.length())).mapNotNull { i ->
            if (close.isNull(i)) return@mapNotNull null
            val v = close.optDouble(i, Double.NaN)
            if (v.isNaN() || v <= 0) null else Point(ts.optLong(i) * 1000, v * factor)
        }
    }

    /** Potong ke rentang, dihitung dari titik terakhir (pasar saham yang tutup tetap punya grafik). */
    fun clip(points: List<Point>, r: Range): List<Point> {
        val last = points.lastOrNull()?.t ?: return emptyList()
        return points.filter { it.t >= last - r.spanMs }
    }

    /** Untuk tes/pratinjau: ganti pengambil grafik mini. */
    @Volatile var sparkOverride: (suspend (List<String>) -> Map<String, List<Double>>)? = null

    fun marketsUrl(ids: Collection<String>) =
        "https://api.coingecko.com/api/v3/coins/markets?vs_currency=idr&sparkline=true&ids=" + ids.joinToString(",")

    /** Jawaban CoinGecko /coins/markets → id koin → harga 7 hari (per jam, IDR). */
    fun parseMarkets(body: String): Map<String, List<Double>> {
        val arr = runCatching { org.json.JSONArray(body) }.getOrNull() ?: return emptyMap()
        val out = HashMap<String, List<Double>>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val p = o.optJSONObject("sparkline_in_7d")?.optJSONArray("price") ?: continue
            val v = (0 until p.length()).mapNotNull { j -> p.optDouble(j, Double.NaN).takeIf { !it.isNaN() && it > 0 } }
            if (v.size >= 2) out[o.optString("id")] = v
        }
        return out
    }

    /** Kurangi jumlah titik supaya grafik mini ringan digambar. */
    fun thin(v: List<Double>, max: Int = 48): List<Double> =
        if (v.size <= max) v else (0 until max).map { i -> v[(i * (v.size - 1).toDouble() / (max - 1)).toInt()] }

    /**
     * Grafik mini 7 hari untuk daftar harga: semua kripto dalam satu panggilan CoinGecko, sisanya (ETF, saham, emas, kurs)
     * dari Yahoo per aset, berjalan bersamaan. Yang gagal dilewati (baris tetap tampil tanpa grafik mini).
     */
    suspend fun sparks(keys: List<String>, quotes: Map<String, Quote>): Map<String, List<Double>> {
        sparkOverride?.let { return it(keys) }
        val (cg, other) = keys.partition { yahooTarget(it, quotes[it]) == null && it.startsWith("c:") && COINS.containsKey(it.substringAfter(':')) }
        val out = HashMap<String, List<Double>>()
        kotlinx.coroutines.coroutineScope {
            val c = async(Dispatchers.IO) {
                if (cg.isEmpty()) emptyMap() else runCatching { parseMarkets(get(marketsUrl(cg.mapNotNull { COINS[it.substringAfter(':')] }.distinct()))) }.getOrDefault(emptyMap())
            }
            val o = other.map { k -> async { k to runCatching { load(k, quotes[k], Range.D7) }.getOrNull()?.points?.map { it.price } } }
            val byId = c.await()
            cg.forEach { k -> byId[COINS[k.substringAfter(':')]]?.let { out[k] = thin(it) } }
            o.forEach { d -> val (k, v) = d.await(); if (v != null && v.size >= 2) out[k] = thin(v) }
        }
        return out
    }

    suspend fun load(key: String, quote: Quote?, r: Range): Series? {
        override?.let { return it(key, r) }
        val ck = "$key|$r"
        synchronized(cache) { cache[ck]?.let { if (System.currentTimeMillis() - it.first < 60_000) return it.second } }
        val s = withContext(Dispatchers.IO) {
            val target = yahooTarget(key, quote)
            val pts = if (target == null) {
                COINS[key.substringAfter(':')]?.let { id -> runCatching { parseCoinGecko(get(coinGeckoUrl(id, r))) }.getOrDefault(emptyList()) }.orEmpty()
            } else {
                runCatching { parseYahoo(get(yahooUrl(target.first, r)), target.second) }
                    .recoverCatching { parseYahoo(get(yahooUrl(target.first, r, "query2")), target.second) }.getOrDefault(emptyList())
            }
            clip(pts, r).takeIf { it.size >= 2 }?.let { Series(it) }
        } ?: return null
        synchronized(cache) { cache[ck] = System.currentTimeMillis() to s }
        return s
    }

    private fun get(url: String): String {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            conn.connectTimeout = 10_000; conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; DrackWallet/1.0)")
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }
}
