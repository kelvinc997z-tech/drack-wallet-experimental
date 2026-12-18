package com.example.moneymanager

import androidx.compose.animation.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.draggable
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Harga live yang sedang tampil. sample = harga contoh (tes / pratinjau), bukan harga sungguhan. */
@Stable
class LivePrices(quotes: Map<String, Quote>, updatedAt: Long, val sample: Boolean = false) {
    var quotes by mutableStateOf(quotes)
    var updatedAt by mutableStateOf(updatedAt)
    var error by mutableStateOf(false)
    var loading by mutableStateOf(false)
}

/** Harga contoh untuk tes/pratinjau; null = ambil dari Worker. */
val LocalSamplePrices = staticCompositionLocalOf<Map<String, Quote>?> { null }

/**
 * Harga live untuk [keys]: dimuat segera (setelah jeda 300 ms agar mengetik simbol tidak membanjiri), lalu tiap
 * 45 detik selama layar terlihat (RESUMED). Offline → harga terakhir dari cache dengan error = true.
 */
@Composable
fun rememberLivePrices(keys: List<String>): LivePrices {
    val ctx = LocalContext.current
    val sample = LocalSamplePrices.current
    val state = remember { if (sample != null) LivePrices(sample, System.currentTimeMillis(), sample = true) else Holdings.cached(ctx).let { LivePrices(it.first, it.second) } }
    val sig = keys.distinct().sorted().joinToString(",")
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (sample == null) LaunchedEffect(sig) {
        if (sig.isEmpty()) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(300)
            while (true) {
                state.loading = true
                runCatching { Holdings.fetch(ctx, sig.split(',')) }
                    .onSuccess { (q, at) -> state.quotes = q; state.updatedAt = at; state.error = false; DrackWidget.updateAll(ctx, DrackWidget.MARKET_KINDS) }
                    .onFailure { state.error = true }
                state.loading = false
                delay(Holdings.POLL_MS)
            }
        }
    }
    return state
}

private val GainColor @Composable get() = if (LocalIsDark.current) Color(0xFF4ADE80) else Color(0xFF15803D)
private val LossColor @Composable get() = if (LocalIsDark.current) Color(0xFFF87171) else Color(0xFFDC2626)
/** Baris untung/rugi berjalan: "label  +Rp X (+Y%)", hijau untung, merah rugi. */
@Composable
fun PnlLine(label: String, pnl: Pnl, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = appTextDim(), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(
            (if (pnl.rp >= 0) "+" else "−") + kotlin.math.abs(pnl.rp).rp() + " (" + Holdings.fmtChange(pnl.pct) + ")",
            color = if (pnl.rp == 0L) appTextDim() else if (pnl.rp > 0) GainColor else LossColor,
            fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.testTag("pnl_line")
        )
    }
}

@Composable private fun changeColor(c: Double?) = when { c == null || c == 0.0 -> appTextDim(); c > 0 -> GainColor; else -> LossColor }

private fun kindColor(kind: String) = when (kind) { "CRYPTO" -> Color(0xFFB45309); "ETF" -> Color(0xFF1D4ED8); "GOLD" -> Color(0xFFC9A227); else -> Color(0xFF047857) }
private fun kindLabel(kind: String) = when (kind) { "CRYPTO" -> tr("Kripto"); "ETF" -> tr("ETF"); "GOLD" -> tr("Emas"); else -> tr("Saham") }

/** Angka yang berkedip hijau/merah sekilas saat nilainya naik/turun (tanpa kedip bila "kurangi gerakan"). */
@Composable
fun LiveText(text: String, value: Double, color: Color, size: Int, bold: Boolean = false, modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    var prev by remember { mutableStateOf(value) }
    val bg = remember { Animatable(Color.Transparent) }
    val gain = GainColor; val loss = LossColor
    LaunchedEffect(value) {
        if (value != prev && !reduce) {
            bg.snapTo((if (value > prev) gain else loss).copy(alpha = 0.25f))
            bg.animateTo(Color.Transparent, tween((900 * AppPrefs.animScale).toInt()))
        }
        prev = value
    }
    Text(text, color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(4.dp)).background(bg.value))
}

/** Logo kripto WebP 128 px (res/drawable-nodpi): CC0 cryptocurrency-icons + @web3icons/core (MIT), lihat third_party/. Aplikasi memakai vektor CryptoIconData bila ada; widget (RemoteViews) selalu memakai WebP ini. */
val CRYPTO_RASTER: Map<String, Int> = mapOf(
    "AAVE" to R.drawable.crypto_aave, "ADA" to R.drawable.crypto_ada, "ALGO" to R.drawable.crypto_algo, "APT" to R.drawable.crypto_apt, "ARB" to R.drawable.crypto_arb, "ATOM" to R.drawable.crypto_atom, "AVAX" to R.drawable.crypto_avax, "BCH" to R.drawable.crypto_bch, "BNB" to R.drawable.crypto_bnb, "BTC" to R.drawable.crypto_btc, "DOGE" to R.drawable.crypto_doge, "DOT" to R.drawable.crypto_dot, "ETC" to R.drawable.crypto_etc, "ETH" to R.drawable.crypto_eth, "FET" to R.drawable.crypto_fet, "FIL" to R.drawable.crypto_fil, "HBAR" to R.drawable.crypto_hbar, "HYPE" to R.drawable.crypto_hype, "ICP" to R.drawable.crypto_icp, "INJ" to R.drawable.crypto_inj, "JUP" to R.drawable.crypto_jup, "KAS" to R.drawable.crypto_kas, "LINK" to R.drawable.crypto_link, "LTC" to R.drawable.crypto_ltc, "MATIC" to R.drawable.crypto_matic, "NEAR" to R.drawable.crypto_near, "OP" to R.drawable.crypto_op, "PEPE" to R.drawable.crypto_pepe, "POL" to R.drawable.crypto_pol, "RENDER" to R.drawable.crypto_render, "SEI" to R.drawable.crypto_sei, "SHIB" to R.drawable.crypto_shib, "SOL" to R.drawable.crypto_sol, "SUI" to R.drawable.crypto_sui, "TIA" to R.drawable.crypto_tia, "TON" to R.drawable.crypto_ton, "TRX" to R.drawable.crypto_trx, "UNI" to R.drawable.crypto_uni, "USDC" to R.drawable.crypto_usdc, "USDT" to R.drawable.crypto_usdt, "XLM" to R.drawable.crypto_xlm, "XMR" to R.drawable.crypto_xmr, "XRP" to R.drawable.crypto_xrp, "STRK" to R.drawable.crypto_strk, "QRL" to R.drawable.crypto_qrl, "QANX" to R.drawable.crypto_qanx, "QNT" to R.drawable.crypto_qnt, "ABEL" to R.drawable.crypto_abel, "MCM" to R.drawable.crypto_mcm, "CELL" to R.drawable.crypto_cell, "TAO" to R.drawable.crypto_tao, "ENA" to R.drawable.crypto_ena, "ONDO" to R.drawable.crypto_ondo, "WIF" to R.drawable.crypto_wif, "BONK" to R.drawable.crypto_bonk, "WLD" to R.drawable.crypto_wld
)
/** Logo ETF/saham WebP 128 px (res/drawable-nodpi/logo_*): ETF memakai logo penerbit. */
val STOCK_RASTER: Map<String, Int> = mapOf(
    "AAPL" to R.drawable.logo_aapl, "AMD" to R.drawable.logo_amd, "AMZN" to R.drawable.logo_amzn, "ANTM.JK" to R.drawable.logo_antm_jk, "ARKK" to R.drawable.logo_arkk, "ASII.JK" to R.drawable.logo_asii_jk, "AVGO" to R.drawable.logo_avgo, "BABA" to R.drawable.logo_baba, "BBCA.JK" to R.drawable.logo_bbca_jk, "BBNI.JK" to R.drawable.logo_bbni_jk, "BBRI.JK" to R.drawable.logo_bbri_jk, "BMRI.JK" to R.drawable.logo_bmri_jk, "BRK-B" to R.drawable.logo_brk_b, "COIN" to R.drawable.logo_coin, "COST" to R.drawable.logo_cost, "DIA" to R.drawable.logo_dia, "DIS" to R.drawable.logo_dis, "ETHA" to R.drawable.logo_etha, "GLD" to R.drawable.logo_gld, "GOOGL" to R.drawable.logo_googl, "GOTO.JK" to R.drawable.logo_goto_jk, "HOOD" to R.drawable.logo_hood, "IBIT" to R.drawable.logo_ibit, "INTC" to R.drawable.logo_intc, "IVV" to R.drawable.logo_ivv, "IWM" to R.drawable.logo_iwm, "JEPI" to R.drawable.logo_jepi, "JPM" to R.drawable.logo_jpm, "KO" to R.drawable.logo_ko, "MA" to R.drawable.logo_ma, "META" to R.drawable.logo_meta, "MSFT" to R.drawable.logo_msft, "MSTR" to R.drawable.logo_mstr, "NFLX" to R.drawable.logo_nflx, "NVDA" to R.drawable.logo_nvda, "ORCL" to R.drawable.logo_orcl, "PLTR" to R.drawable.logo_pltr, "QQQ" to R.drawable.logo_qqq, "SCHD" to R.drawable.logo_schd, "SLV" to R.drawable.logo_slv, "SMH" to R.drawable.logo_smh, "SOXX" to R.drawable.logo_soxx, "SPY" to R.drawable.logo_spy, "TLKM.JK" to R.drawable.logo_tlkm_jk, "TLT" to R.drawable.logo_tlt, "TSLA" to R.drawable.logo_tsla, "TSM" to R.drawable.logo_tsm, "UBER" to R.drawable.logo_uber, "V" to R.drawable.logo_v, "VGT" to R.drawable.logo_vgt, "VNQ" to R.drawable.logo_vnq, "VOO" to R.drawable.logo_voo, "VT" to R.drawable.logo_vt, "VTI" to R.drawable.logo_vti, "VUG" to R.drawable.logo_vug, "WMT" to R.drawable.logo_wmt, "XLK" to R.drawable.logo_xlk
)

fun rasterFor(kind: String, symbol: String): Int? = when (kind) { "CRYPTO" -> CRYPTO_RASTER[symbol]; "ETF", "STOCK" -> STOCK_RASTER[symbol]; else -> null }


@Composable
private fun Mono(kind: String, symbol: String, size: Int = 38) {
    val raster = rasterFor(kind, symbol)
    val layers = if (kind == "CRYPTO" && raster == null) CryptoIconData.icons[symbol] else null
    val badge = if (kind == "CRYPTO") Holdings.CRYPTO_BADGE[symbol] else null
    val desc = Modifier.semantics { contentDescription = symbol }
    when {
        // Logo kripto CC0 (cryptocurrency-icons): lapisan path SVG 32×32 digambar langsung, bulat penuh
        layers != null -> {
            val paths = remember(symbol) {
                layers.map { l -> PathParser().parsePathString(l.d).toPath().apply { fillType = if (l.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero } }
            }
            Canvas(Modifier.size(size.dp).clip(CircleShape).then(desc)) {
                scale(this.size.width / 32f, pivot = Offset.Zero) {
                    layers.forEachIndexed { i, l -> translate(l.dx, l.dy) { drawPath(paths[i], Color(l.color)) } }
                }
            }
        }
        raster != null -> Image(painterResource(raster), contentDescription = null, modifier = Modifier.size(size.dp).clip(CircleShape).then(desc))
        kind == "ETF" || kind == "STOCK" -> RemoteLogo(Holdings.priceKey(kind, symbol), size.dp, label = symbol) { MonoBadge(kind, symbol, size, badge) }
        else -> MonoBadge(kind, symbol, size, badge)
    }
}

@Composable
private fun MonoBadge(kind: String, symbol: String, size: Int, badge: Pair<Long, String>?) {
    val brand = badge?.first ?: if (kind == "CRYPTO") null else Holdings.TICKER_COLOR[symbol]
    val bg = brand?.let { Color(it) } ?: kindColor(kind)
    val fg = if (brand != null && !BrandLogos.whiteBetter(brand)) Color(0xFF111111) else Color.White
    Box(Modifier.size(size.dp).clip(CircleShape).background(bg).semantics { contentDescription = symbol }, contentAlignment = Alignment.Center) {
        Text(badge?.second ?: Holdings.monogram(symbol), color = fg, fontWeight = FontWeight.ExtraBold, fontSize = (size * 0.28f).sp, maxLines = 1, softWrap = false)
    }
}

private fun tickerSymbol(k: String) = if (k == Holdings.GOLD_KEY) "AU" else k.substringAfter(':')
/** Label pita: kurs "USD/IDR", emas "Emas/oz", lainnya simbol. */
fun tickerLabel(k: String) = when {
    k.startsWith("fx:") -> k.removePrefix("fx:") + "/IDR"
    k == Holdings.GOLD_KEY -> tr("Emas/oz")
    k == "g:XAU" -> tr("Emas/g")
    else -> k.substringAfter(':')
}

private fun tickerKind(k: String) = if (k.startsWith("c:")) "CRYPTO" else if (k.startsWith("g:")) "GOLD" else "ETF"

/**
 * Pita harga berjalan (statis bila "kurangi gerakan"). Ketuk pita di mana saja untuk membuka daftar harga;
 * dari daftar, ketuk satu aset untuk detailnya. Berjalan lewat posisi gulir dengan kecepatan berbasis waktu
 * (40 dp per detik), sama di 60, 90, atau 120 Hz; berhenti selama daftar terbuka.
 */
@Composable
fun PriceTicker(keys: List<String>, prices: LivePrices, owned: Set<String> = emptySet(), editWatch: Boolean = false) {
    val quotes = prices.quotes
    val items = keys.distinct().filter { quotes[it] != null }
    if (items.isEmpty()) return
    // Diam bila "kurangi gerakan" atau Pengaturan → Gerak pita: Diam
    val reduce = rememberReduceMotion() || !AppPrefs.tickerMove
    var listOpen by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    var copyWidth by remember { mutableIntStateOf(0) }
    var viewWidth by remember { mutableIntStateOf(0) }
    // Seperti basicMarquee: hanya berjalan bila isinya lebih lebar dari pita
    val moving = !reduce && copyWidth > viewWidth && viewWidth > 0
    val speed = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() } / 1000f
    // Posisi pecahan piksel, digeser lewat graphicsLayer (tanpa pembulatan per frame, tanpa komposisi ulang):
    // kecepatan dihitung dari waktu frame, jadi sama halusnya di 60, 90, dan 120 Hz.
    val offset = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    if (moving && !listOpen) LaunchedEffect(copyWidth, speed) {
        var pos = offset.floatValue
        var last = androidx.compose.animation.core.withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = androidx.compose.animation.core.withInfiniteAnimationFrameNanos { it }
            pos += ((now - last) / 1_000_000f).coerceAtMost(100f) * speed
            if (pos >= copyWidth) pos -= copyWidth
            offset.floatValue = pos
            last = now
        }
    }
    Row(
        Modifier.fillMaxWidth().themeScrim(0.dp, 0.dp).glassSurface(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = tr("Lihat semua harga")) { listOpen = true }
            .onSizeChanged { viewWidth = it.width }
            .clipToBounds()
            .then(if (moving) Modifier else Modifier.horizontalScroll(scroll))
            .padding(vertical = 8.dp).testTag("price_ticker")
            .semantics { contentDescription = tr("Harga live") }
    ) {
        Row(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                .graphicsLayer { translationX = if (moving) -offset.floatValue else 0f }
        ) {
            Row(Modifier.onSizeChanged { copyWidth = it.width }) { items.forEach { k -> TickerItem(k, quotes.getValue(k)) } }
            // Salinan kedua supaya pita menyambung tanpa jeda saat berputar
            if (moving) Row { items.forEach { k -> TickerItem(k, quotes.getValue(k)) } }
        }
    }
    if (listOpen) PriceListScreen(keys.distinct(), prices, owned, editWatch) { listOpen = false }
}

@Composable
private fun TickerItem(k: String, q: Quote) {
    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Mono(tickerKind(k), tickerSymbol(k), 18)
        Text(tickerLabel(k), color = appTextPrimary(), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
        LiveText(Holdings.fmtPrice(q.price), q.price, appTextPrimary(), 12)
        Text(Holdings.fmtChange(q.change24h), color = changeColor(q.change24h), fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

/** Nama lengkap aset untuk daftar harga (Bitcoin, SPDR S&P 500, Emas…); simbol bila tidak dikenal. */
private fun tickerName(k: String): String = when {
    k.startsWith("fx:") -> tr("Kurs {0} ke rupiah", k.removePrefix("fx:"))
    k.startsWith("g:") -> tr("Emas")
    else -> {
        val sym = k.substringAfter(':')
        val kinds = if (k.startsWith("c:")) listOf("CRYPTO") else listOf("ETF", "STOCK")
        kinds.firstNotNullOfOrNull { kd -> Holdings.POPULAR[kd]?.firstOrNull { it.first == sym }?.second } ?: sym
    }
}

/**
 * Layar daftar harga dari pita: semua aset yang dipantau, dengan harga live, perubahan 24 jam, dan grafik mini 7 hari.
 * Tampil seketika dengan harga yang sudah ada; grafik mini menyusul. Ketuk baris → detail harga. Kembali → Aset.
 */
@Composable
fun PriceListScreen(keys: List<String>, prices: LivePrices, owned: Set<String> = emptySet(), editWatch: Boolean = false, onClose: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    var swiped by remember { mutableStateOf<String?>(null) }
    var removed by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val watch = Holdings.watchKeys(owned, AppPrefs.watchlist)
    // "Urungkan" tampil sebentar setelah menghapus
    removed?.let { r -> LaunchedEffect(r) { delay(4000); if (removed == r) removed = null } }
    var sparks by remember { mutableStateOf<Map<String, List<Double>>>(emptyMap()) }
    LaunchedEffect(keys) { sparks = runCatching { PriceHistory.sparks(keys, prices.quotes) }.getOrDefault(emptyMap()) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        GlassBackground {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp).testTag("price_list"),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                item(key = "head") {
                    Column {
                        Spacer(Modifier.height(4.dp))
                        ScreenHeader(tr("Harga live"), onBack = onClose)
                        val status = when {
                            prices.sample -> tr("Harga contoh, bukan harga sungguhan")
                            prices.error && prices.updatedAt > 0 -> tr("Offline · terakhir diperbarui {0}", timeOf(prices.updatedAt))
                            prices.updatedAt > 0 -> tr("Diperbarui {0} · otomatis tiap 45 dtk", timeOf(prices.updatedAt))
                            else -> tr("Memuat harga…")
                        }
                        Text(status, color = appTextDim(), fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp))
                    }
                }
                item(key = "card") {
                    // Tanpa jarak dalam kartu: blok aksi geser menempel di tepi kanan kartu; isi diberi jarak sendiri
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                        Spacer(Modifier.height(12.dp))
                        // Kepala kolom sejajar dengan isi baris: "Aset" di atas nama (setelah logo), "7 hari" di atas grafik mini,
                        // "Harga · 24 jam" di kolom harga, lalu tombol + di ujung kanan.
                        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(horizontal = 16.dp).padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(48.dp))
                            Text(tr("Aset"), color = appTextDim(), fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Text(tr("7 hari"), color = appTextDim(), fontSize = 11.sp, modifier = Modifier.width(60.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(tr("Harga · 24 jam"), color = appTextDim(), fontSize = 11.sp, maxLines = 1,
                                modifier = Modifier.padding(start = 10.dp).width(if (editWatch) PRICE_COL - 42.dp else PRICE_COL),
                                textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            if (editWatch) {
                                Spacer(Modifier.width(8.dp))
                                HeaderRoundButton(Icons.Default.Add, tr("Tambah ke daftar pantau"), Modifier.testTag("btn_watch_add")) { adding = true }
                            }
                        }
                        keys.forEachIndexed { i, k ->
                            if (i > 0) HorizontalDivider(color = Hairline.copy(alpha = 0.08f), modifier = Modifier.padding(horizontal = 16.dp))
                            val editable = editWatch && k in watch && k !in owned
                            SwipeActionsRow(
                                key = k, enabled = editable, open = swiped == k,
                                onOpenChange = { o -> swiped = if (o) k else if (swiped == k) null else swiped },
                                onEdit = { swiped = null; replacing = k },
                                onDelete = { swiped = null; removed = k to watch.indexOf(k); AppPrefs.saveWatchlist(watch - k) }
                            ) {
                                PriceListRow(k, prices.quotes[k], sparks[k], owned = k in owned) {
                                    if (swiped != null) swiped = null else if (prices.quotes[k] != null) open = k
                                }
                            }
                        }
                        if (keys.isEmpty()) Text(tr("Daftar pantau masih kosong. Ketuk + untuk menambah."), color = appTextDim(), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
                        Text(
                            (if (editWatch) tr("Ketuk aset untuk grafik dan detail. Geser ke kiri untuk mengganti atau menghapus.") else tr("Ketuk aset untuk melihat grafik dan detailnya.")) +
                                " " + tr("Harga bisa tertunda dan hanya perkiraan. Bukan saran investasi."),
                            color = appTextDim(), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 16.dp))
                    }
                }
            }
            removed?.let { (k, idx) ->
                Row(
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp)).background(appTextPrimary()).padding(start = 16.dp, end = 4.dp).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("{0} dihapus dari daftar pantau", tickerLabel(k)), color = com.example.moneymanager.inverseOnInk(), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        val cur = Holdings.watchKeys(owned, AppPrefs.watchlist)
                        AppPrefs.saveWatchlist(cur.toMutableList().apply { if (k !in this) add(idx.coerceIn(0, size), k) })
                        removed = null
                    }, modifier = Modifier.testTag("watch_undo")) { Text(tr("Urungkan"), color = com.example.moneymanager.inverseOnInk(), fontWeight = FontWeight.Bold) }
                }
            }
            open?.let { k -> prices.quotes[k]?.let { q -> PriceDetailSheet(k, q, prices.updatedAt) { open = null } } }
            if (adding) WatchAddSheet(existing = keys.toSet(), onDismiss = { adding = false }) { k -> adding = false; AppPrefs.saveWatchlist(watch + k) }
            replacing?.let { old ->
                // Ubah = ganti aset ini dengan aset lain, di posisi yang sama
                WatchAddSheet(existing = keys.toSet(), replacing = old, onDismiss = { replacing = null }) { k ->
                    replacing = null
                    AppPrefs.saveWatchlist(watch.map { if (it == old) k else it })
                }
            }
        }
    }
}

/** Tombol bulat kecil (28 dp, latar tipis seperti tombol kembali; area sentuh tetap 48 dp). */
@Composable
private fun HeaderRoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        // Bulatan seperti tombol kembali: abu lembut di tema biasa, kaca di Liquid Glass
        modifier.size(34.dp)
            .then(if (isFullGlassTheme()) Modifier.glassSurface(CircleShape) else Modifier.clip(CircleShape).background(Hairline.copy(alpha = 0.10f)))
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp)) }
}

/**
 * Tambah aset ke daftar pantau: pencarian yang sama dengan "+ Aset" (jenis, simbol populer, simbol bebas, harga live),
 * tanpa jumlah. Aset baru langsung tampil di daftar Harga live dan di pita.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchAddSheet(existing: Set<String>, replacing: String? = null, onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var kind by remember { mutableStateOf("CRYPTO") }
    var symbol by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val sym = Holdings.normSymbol(symbol)
    val key = sym?.let { Holdings.priceKey(kind, it) }
    val prices = rememberLivePrices(listOfNotNull(key))
    val quote = key?.let { prices.quotes[it] }
    val already = key != null && key in existing
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetSurface, properties = ImeFirstSheetProperties) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding().testTag("watch_add_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (replacing == null) tr("Tambah ke daftar pantau") else tr("Ganti {0} dengan", tickerLabel(replacing)), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            SymbolPickerFields(kind, { kind = it; symbol = if (it == "GOLD") "XAU" else "" }, symbol, { s, _ -> symbol = s }, query, { query = it }, sym, quote, prices)
            if (already) Text(tr("Aset ini sudah ada di daftar."), color = appTextDim(), fontSize = 12.sp)
            Button({ key?.let(onAdd) }, Modifier.fillMaxWidth().testTag("btn_watch_save"), enabled = key != null && !already) { Text(if (replacing == null) tr("Tambah") else tr("Ganti")) }
        }
    }
}

private val SWIPE_ACTION = 64.dp

/**
 * Baris yang bisa digeser ke kiri untuk memperlihatkan dua blok aksi persegi di tepi kanan: Ubah (ganti aset, warna aksen)
 * lalu Hapus (merah). Lepas lewat separuh → terbuka, selain itu menutup; satu baris terbuka sekaligus (diatur pemanggil).
 */
@Composable
private fun SwipeActionsRow(
    key: String, enabled: Boolean, open: Boolean, onOpenChange: (Boolean) -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit, content: @Composable () -> Unit
) {
    if (!enabled) { Box(Modifier.padding(horizontal = 16.dp)) { content() }; return }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val reveal = with(density) { (SWIPE_ACTION * 2).toPx() }
    val offset = remember(key) { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    val reduce = rememberReduceMotion()
    val spec = androidx.compose.animation.core.tween<Float>(if (reduce) 0 else (180 * AppPrefs.animScale).toInt(), easing = androidx.compose.animation.core.FastOutSlowInEasing)
    LaunchedEffect(open) { offset.animateTo(if (open) -reveal else 0f, spec) }
    Box(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clipToBounds().testTag("swipe_$key")) {
        // Blok aksi hanya selebar bagian yang terbuka (kartu kaca tembus pandang, jadi baris tidak bisa menutupinya)
        val shown by remember(key) { derivedStateOf { offset.value < -0.5f } }
        if (shown) Row(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                .layout { m, c ->
                    val w = (-offset.value).roundToInt().coerceIn(0, c.maxWidth)
                    val p = m.measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
                    layout(w, p.height) { p.place(0, 0) }
                }
                .clipToBounds()
        ) {
            Box(
                Modifier.width(SWIPE_ACTION).fillMaxHeight().background(Sky).clickable(onClickLabel = tr("Ganti aset"), onClick = onEdit)
                    .testTag("watch_edit_$key").semantics { contentDescription = tr("Ganti aset") },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color.White) }
            Box(
                Modifier.width(SWIPE_ACTION).fillMaxHeight().background(Color(0xFFE5484D)).clickable(onClickLabel = tr("Hapus dari daftar pantau"), onClick = onDelete)
                    .testTag("watch_delete_$key").semantics { contentDescription = tr("Hapus dari daftar pantau") },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Close, contentDescription = null, tint = Color.White) }
        }
        Box(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .draggable(
                    orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                    state = androidx.compose.foundation.gestures.rememberDraggableState { d -> scope.launch { offset.snapTo((offset.value + d).coerceIn(-reveal, 0f)) } },
                    onDragStopped = { v ->
                        val o = offset.value < -reveal / 2 || v < -800f
                        offset.animateTo(if (o) -reveal else 0f, spec)
                        onOpenChange(o)
                    }
                )
                .padding(horizontal = 16.dp)
        ) { content() }
    }
}

/** Pilihan jenis + cari simbol populer + simbol bebas + harga live; dipakai "+ Aset" dan daftar pantau. */
@Composable
private fun SymbolPickerFields(
    kind: String, onKind: (String) -> Unit, symbol: String, onSymbol: (String, String?) -> Unit,
    query: String, onQuery: (String) -> Unit, sym: String?, quote: Quote?, prices: LivePrices
) {
    OkxSegmentedTabs(
        selectedTab = Holdings.KINDS.indexOf(kind).coerceAtLeast(0),
        onTabSelected = { onKind(Holdings.KINDS[it]) },
        tabs = Holdings.KINDS.map { kindLabel(it) }
    )
    OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = query, onValueChange = { onQuery(it.take(30)) },
        placeholder = { Text(tr("Cari simbol populer…")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("holding_search"))
    val list = Holdings.POPULAR.getValue(kind).filter { query.isBlank() || it.first.contains(query.trim(), true) || it.second.contains(query.trim(), true) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { (s, n) ->
            val sel = sym == s
            Column(
                Modifier.width(64.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) Sky.copy(alpha = 0.18f) else Color.Transparent)
                    .border(1.dp, if (sel) Sky else Hairline.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .clickable { onSymbol(s, n) }.padding(vertical = 8.dp).testTag("sym_$s"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) { Mono(kind, s, 30); Text(s, color = if (sel) appTextPrimary() else appTextDim(), fontSize = 10.sp, maxLines = 1) }
        }
    }
    OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = symbol, onValueChange = { onSymbol(it.uppercase().take(20), null) },
        placeholder = { Text(when (kind) { "STOCK" -> "BBCA.JK / AAPL"; "ETF" -> "SPY"; "GOLD" -> "XAU"; else -> "BTC" }) }, singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("holding_symbol"))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("holding_live_price")) {
        when {
            sym == null -> Text(tr("Pilih atau ketik simbol."), color = appTextDim(), fontSize = 12.sp)
            quote != null -> {
                Text(tr("Harga live") + ": ", color = appTextDim(), fontSize = 12.sp)
                LiveText(Holdings.fmtPrice(quote.price), quote.price, appTextPrimary(), 12, bold = true)
                Text(" " + Holdings.fmtChange(quote.change24h) + if (prices.sample) " · " + tr("contoh") else "", color = changeColor(quote.change24h), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            prices.loading -> Text(tr("Memuat harga…"), color = appTextDim(), fontSize = 12.sp)
            else -> Text(tr("Harga belum tersedia untuk simbol ini."), color = appTextDim(), fontSize = 12.sp)
        }
    }
}

/** Lebar kolom harga di daftar (cukup untuk "Rp 1.520.000.000"), supaya grafik mini sejajar di semua baris. */
private val PRICE_COL = 118.dp

@Composable
private fun PriceListRow(k: String, q: Quote?, spark: List<Double>?, owned: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .clickable(onClickLabel = tr("Lihat detail harga"), onClick = onClick)
            .padding(vertical = 8.dp).testTag("price_row_$k"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Mono(tickerKind(k), tickerSymbol(k), 36)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tickerLabel(k), color = appTextPrimary(), fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(if (owned) tickerName(k) + " · " + tr("Aset kamu") else tickerName(k), color = appTextDim(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.width(60.dp).height(26.dp), contentAlignment = Alignment.Center) {
            if (spark != null && spark.size >= 2) Sparkline(spark, Modifier.fillMaxSize())
        }
        Column(Modifier.padding(start = 10.dp).widthIn(min = PRICE_COL), horizontalAlignment = Alignment.End) {
            if (q == null) Text(tr("Memuat harga…"), color = appTextDim(), fontSize = 12.sp)
            else {
                LiveText(Holdings.fmtPrice(q.price), q.price, appTextPrimary(), 14, bold = true)
                Text(Holdings.fmtChange(q.change24h), color = changeColor(q.change24h), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
    }
}

/** Grafik mini: hijau bila naik dalam rentangnya, merah bila turun. */
@Composable
private fun Sparkline(values: List<Double>, modifier: Modifier) {
    val color = if (values.last() >= values.first()) GainColor else LossColor
    Canvas(modifier) {
        val hi = values.max(); val lo = values.min(); val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        val step = size.width / (values.size - 1)
        val path = androidx.compose.ui.graphics.Path()
        values.forEachIndexed { i, v ->
            val x = i * step; val y = size.height - ((v - lo) / span).toFloat() * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** Lembar detail harga satu aset dari pita harga. Langsung tampil dengan harga yang sudah ada; grafik menyusul. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriceDetailSheet(key: String, quote: Quote, updatedAt: Long, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetSurface) {
        PriceDetailContent(key, quote, updatedAt)
    }
}

private fun kindName(k: String) = when {
    k.startsWith("c:") -> tr("Kripto"); k.startsWith("g:") -> tr("Emas"); k.startsWith("fx:") -> tr("Kurs mata uang"); else -> tr("ETF / saham")
}

private val PriceHistory.Range.trLabel: String get() = tr(label)

/** Isi lembar detail harga (dipisah supaya bisa ditangkap di tes tampilan). */
@Composable
fun PriceDetailContent(key: String, quote: Quote, updatedAt: Long) {
    var range by remember(key) { mutableStateOf(PriceHistory.Range.H24) }
    var series by remember(key) { mutableStateOf<PriceHistory.Series?>(null) }
    var day by remember(key) { mutableStateOf<PriceHistory.Series?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    var loading by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key, range) {
        loading = true; failed = false
        val s = runCatching { PriceHistory.load(key, quote, range) }.getOrNull()
        series = s; failed = s == null; loading = false
        if (range == PriceHistory.Range.H24 && s != null) day = s
    }
    LaunchedEffect(key) { if (day == null) day = runCatching { PriceHistory.load(key, quote, PriceHistory.Range.H24) }.getOrNull() }
    val amount = PriceHistory.changeAmount(quote.price, quote.change24h)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).testTag("price_detail")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono(tickerKind(key), tickerSymbol(key), 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tickerLabel(key), color = appTextPrimary(), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(kindName(key), color = appTextDim(), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        LiveText(Holdings.fmtPrice(quote.price), quote.price, appTextPrimary(), 28, bold = true, modifier = Modifier.testTag("price_detail_price"))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            val c = changeColor(quote.change24h)
            Text(Holdings.fmtChange(quote.change24h), color = c, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (amount != null) Text(" (" + (if (amount > 0) "+" else if (amount < 0) "−" else "") + Holdings.fmtPrice(kotlin.math.abs(amount)) + ")", color = c, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("  " + tr("24 jam"), color = appTextDim(), fontSize = 13.sp)
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PriceHistory.Range.entries.forEach { r ->
                val sel = r == range
                Box(
                    Modifier.weight(1f).heightIn(min = 36.dp).chipSurface(sel, Sky).clickable { range = r }.testTag("price_range_${r.name}")
                        .semantics { contentDescription = r.trLabel }, contentAlignment = Alignment.Center
                ) { Text(r.trLabel, color = chipLabel(sel, Sky), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(170.dp).testTag("price_chart"), contentAlignment = Alignment.Center) {
            val s = series
            when {
                s != null -> PriceChart(s, range)
                loading -> Text(tr("Memuat grafik…"), color = appTextDim(), fontSize = 12.sp)
                failed -> Text(tr("Grafik belum bisa dimuat. Coba lagi nanti."), color = appTextDim(), fontSize = 12.sp)
            }
        }
        series?.changePct?.let { pct ->
            Text(tr("Selama {0}: {1}", range.trLabel, Holdings.fmtChange(pct)), color = appTextDim(), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(14.dp))
        val hi = day?.high?.let { maxOf(it, quote.price) }
        val lo = day?.low?.let { minOf(it, quote.price) }
        Row(Modifier.fillMaxWidth()) {
            DetailStat(tr("Tertinggi 24 jam"), hi?.let { Holdings.fmtPrice(it) } ?: "–", Modifier.weight(1f).testTag("price_high"))
            DetailStat(tr("Terendah 24 jam"), lo?.let { Holdings.fmtPrice(it) } ?: "–", Modifier.weight(1f).testTag("price_low"))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            DetailStat(tr("Diperbarui"), if (updatedAt > 0) timeOf(updatedAt) else "–", Modifier.weight(1f))
            DetailStat(tr("Sumber"), if (key.startsWith("c:") && PriceHistory.COINS.containsKey(key.substringAfter(':'))) "CoinGecko" else "Yahoo Finance", Modifier.weight(1f))
        }
        Text(tr("Harga bisa tertunda dan hanya perkiraan. Bukan saran investasi."), color = appTextDim(), fontSize = 10.sp, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun DetailStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = appTextDim(), fontSize = 11.sp)
        Text(value, color = appTextPrimary(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Grafik garis sederhana: hijau bila naik dalam rentang, merah bila turun; label waktu awal dan akhir di bawah. */
@Composable
private fun PriceChart(s: PriceHistory.Series, range: PriceHistory.Range) {
    val pts = s.points
    val up = (s.changePct ?: 0.0) >= 0
    val line = if (up) GainColor else LossColor
    val hi = s.high ?: return; val lo = s.low ?: return
    val fmt = DateTimeFormatter.ofPattern(when (range) { PriceHistory.Range.H1 -> "HH:mm"; PriceHistory.Range.H24 -> "d MMM HH:mm"; else -> "d MMM" }, java.util.Locale(I18n.lang.code))
    Column(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val t0 = pts.first().t.toFloat(); val t1 = pts.last().t.toFloat().coerceAtLeast(t0 + 1)
            val span = (hi - lo).takeIf { it > 0 } ?: 1.0
            fun x(t: Long) = (t - t0) / (t1 - t0) * size.width
            fun y(v: Double) = (size.height * 0.92f) - ((v - lo) / span).toFloat() * size.height * 0.84f
            val path = androidx.compose.ui.graphics.Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(x(p.t), y(p.price)) else lineTo(x(p.t), y(p.price)) } }
            val fill = androidx.compose.ui.graphics.Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(fill, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(line.copy(alpha = 0.22f), line.copy(alpha = 0f))))
            drawPath(path, line, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawCircle(line, 3.5.dp.toPx(), Offset(x(pts.last().t), y(pts.last().price)))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(Instant.ofEpochMilli(pts.first().t).atZone(ZoneId.systemDefault()).format(fmt), color = appTextDim(), fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text(Instant.ofEpochMilli(pts.last().t).atZone(ZoneId.systemDefault()).format(fmt), color = appTextDim(), fontSize = 10.sp)
        }
    }
}

private fun timeOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

/** Bagian "Crypto & ETF" di tab Investasi. */
@Composable
fun HoldingsSection(holdings: List<HoldingEntity>, prices: LivePrices, keys: List<String>, onAdd: () -> Unit, onEdit: (HoldingEntity) -> Unit, editWatch: Boolean = false) {
    val q = prices.quotes
    val total = Holdings.total(holdings, q)
    val status = when {
        prices.sample -> tr("Harga contoh, bukan harga sungguhan")
        prices.error && prices.updatedAt > 0 -> tr("Offline · terakhir diperbarui {0}", timeOf(prices.updatedAt))
        prices.error -> tr("Harga belum bisa dimuat")
        prices.updatedAt > 0 -> tr("Diperbarui {0} · otomatis tiap 45 dtk", timeOf(prices.updatedAt))
        else -> tr("Memuat harga…")
    }
    GlassCard(Modifier.fillMaxWidth().testTag("holdings_section")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Crypto & ETF"), color = appTextPrimary(), fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Box(
                Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(appTextPrimary()).clickable(onClick = onAdd)
                    .padding(horizontal = 14.dp).testTag("btn_add_holding"), contentAlignment = Alignment.Center
            ) { Text("+ " + tr("Aset"), color = com.example.moneymanager.inverseOnInk(), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }
        // Baris status selebar kartu di bawah judul, supaya tidak terpotong tombol + Aset
        Text(status, color = if (prices.error) Color(0xFFD97706) else appTextDim(), fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        PriceTicker(keys, prices, holdings.map { Holdings.priceKey(it) }.toSet(), editWatch)
        if (holdings.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Nilai pasar"), color = appTextDim(), fontSize = 13.sp, modifier = Modifier.weight(1f))
                LiveText(total.rp(), total.toDouble(), appTextPrimary(), 16, bold = true, modifier = Modifier.testTag("holdings_total"))
            }
            Holdings.totalPnl(holdings, q)?.let { PnlLine(tr("Untung/rugi berjalan"), it, Modifier.padding(top = 2.dp)) }
        }
        holdings.forEach { h ->
            val quote = q[Holdings.priceKey(h)]
            val value = quote?.let { Holdings.value(h.qty, it.price) }
            val pnl = quote?.let { Holdings.pnl(h.qty, it.price, h.avgCost) }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = tr("Ubah")) { onEdit(h) }
                    .padding(vertical = 4.dp).testTag("holding_${h.symbol}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Mono(h.kind, h.symbol)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(h.symbol + "  " + Holdings.displayName(h), color = appTextPrimary(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (value != null) LiveText(value.rp(), value.toDouble(), appTextPrimary(), 14, bold = true) else Text("–", color = appTextDim())
                    }
                    val chg = changeColor(quote?.change24h)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                append(Holdings.fmtQty(h.qty) + " · ")
                                if (quote != null) {
                                    append(Holdings.fmtPrice(quote.price) + " ")
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = chg, fontWeight = FontWeight.Bold)); append(Holdings.fmtChange(quote.change24h)); pop()
                                } else append(tr("harga belum ada"))
                            },
                            color = appTextDim(), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                        )
                        if (pnl != null) Text(
                            (if (pnl.rp >= 0) "+" else "−") + kotlin.math.abs(pnl.rp).rp() + " (" + Holdings.fmtChange(pnl.pct) + ")",
                            color = changeColor(pnl.rp.toDouble()), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false
                        )
                    }
                }
            }
        }
        if (holdings.isEmpty()) Text(tr("Lacak kripto, ETF, dan saham dengan harga yang ikut diperbarui. Tidak memengaruhi saldo rekening."), color = appTextDim(), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Text(tr("Harga bisa tertunda dan hanya perkiraan. Bukan saran investasi."), color = appTextDim(), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Form tambah/ubah aset: pilih jenis & simbol → harga live tampil; nilai = jumlah × harga dihitung saat mengetik. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoldingSheet(existing: HoldingEntity?, onDismiss: () -> Unit, onSave: (String, String, String, String, Long) -> Unit, onDelete: () -> Unit) {
    var kind by remember { mutableStateOf(existing?.kind ?: "CRYPTO") }
    var symbol by remember { mutableStateOf(existing?.symbol ?: "") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var query by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf(existing?.qty?.replace('.', ',') ?: "") }
    var avg by remember { mutableStateOf(existing?.avgCost?.takeIf { it > 0 }?.toString() ?: "") }
    val sym = Holdings.normSymbol(symbol)
    val key = sym?.let { Holdings.priceKey(kind, it) }
    val prices = rememberLivePrices(listOfNotNull(key))
    val quote = key?.let { prices.quotes[it] }
    val nq = Holdings.normQty(qty)
    val value = if (quote != null && nq != null) Holdings.value(nq, quote.price) else null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetSurface, properties = ImeFirstSheetProperties) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing == null) tr("Tambah Aset") else tr("Ubah Aset"), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            SymbolPickerFields(
                kind, { kind = it; if (existing == null) { symbol = if (it == "GOLD") "XAU" else ""; name = "" } },
                symbol, { s, n -> symbol = s; if (n != null) name = n }, query, { query = it }, sym, quote, prices
            )
            OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = name, onValueChange = { name = it.take(60) },
                placeholder = { Text(tr("Nama (opsional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = qty, onValueChange = { v -> qty = v.filter { it.isDigit() || it == ',' || it == '.' }.take(27) },
                placeholder = { Text(if (kind == "GOLD") tr("Jumlah gram, mis. 1,5") else tr("Jumlah unit, mis. 0,0025")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("holding_qty"))
            Text(
                when { qty.isNotEmpty() && nq == null -> tr("Jumlah harus lebih dari 0 (maks. 10 angka desimal)"); value != null -> tr("Nilai sekarang: {0}", value.rp()); else -> " " },
                color = if (qty.isNotEmpty() && nq == null) Coral else appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("holding_value")
            )
            OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = avg, onValueChange = { v -> avg = v.filter(Char::isDigit).take(15) },
                placeholder = { Text(tr("Harga beli rata-rata per unit (opsional)")) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { if (avg.isNotEmpty()) Text((avg.toLongOrNull() ?: 0L).idr()) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing != null) OutlinedButton(onDelete, Modifier.weight(1f)) { Text(tr("Hapus"), color = appExpenseColor()) }
                Button({ onSave(kind, symbol, name, qty, avg.toLongOrNull() ?: 0L) }, Modifier.weight(1f).testTag("btn_save_holding"), enabled = sym != null && nq != null) { Text(tr("Simpan")) }
            }
        }
    }
}

/** Pita harga pasar di Beranda (Pengaturan → Pita harga pasar): aset pengguna, BTC/ETH, emas, kurs USD. */
@Composable
fun HomeMarketTicker(vm: MainViewModel) {
    val holdings by vm.holdings.collectAsState()
    val keys = Holdings.homeTickerKeys(holdings, AppPrefs.watchlist)
    val prices = rememberLivePrices(keys)
    LaunchedEffect(prices.updatedAt) { AppPrefs.saveFx(prices.quotes, prices.updatedAt) }
    Box(Modifier.fillMaxWidth().testTag("home_ticker")) { PriceTicker(keys, prices, holdings.map { Holdings.priceKey(it) }.toSet(), editWatch = true) }
}
