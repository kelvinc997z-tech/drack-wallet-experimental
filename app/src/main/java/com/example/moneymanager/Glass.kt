package com.example.moneymanager

import androidx.compose.ui.res.imageResource
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.R
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as backdropBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged

val BankBg: Color get() = Fresh.DarkBg                 // latar dasar malam: grafit sage (Embun gelap)
val BankBlueDeep = Color(0xFF4C2FB0)    // lavender tua brand (selaras web): blob latar
val BankBlueMid = Color(0xFF7C5CE6)     // blob terang, ujung gradient
val BankBlueNavy = Color(0xFF2A1F66)    // blob gelap
/** Warna aksi lavender (sama dengan web): tombol utama, FAB, indikator aktif. Tema kustom → warna tombol tema. */
val BankBlue: Color get() = ThemeState.theme?.cta ?: if (ThemeState.isDark) Fresh.Ivory else Fresh.LightInk
/** Teks di atas BankBlue (kontras ≥ 7:1; tema kustom ≥ 4.5:1, diuji di web/src/data/themes.test.ts). */
val BankOnPrimary: Color get() = ThemeState.theme?.ctaInk ?: if (ThemeState.isDark) Fresh.LightInk else Color.White
val BankSurface: Color get() = Fresh.DarkSurface      // sheet, dialog, navigasi (grafit)
val BankGlassTint: Color get() = Fresh.DarkCard        // dasar kartu malam
val Amber = Color(0xFFFFD166)           // peringatan

val Mint = Color(0xFF5BE6A8)   // pemasukan (kontras >= 5.8 di kartu)
val Coral = Color(0xFFFF9B9B)  // pengeluaran (kontras >= 4.5 di kartu)

/*
 * Token adaptif Day/Night.
 * Dibaca dari ThemeState (snapshot state), sehingga setiap composable yang memakainya
 * otomatis recompose saat pengguna menggeser toggle Night & Day — tanpa perlu
 * meneruskan parameter isDark ke setiap layar.
 */
private val SkyNight: Color get() = Fresh.DarkAccent
private val SkyDay: Color get() = Fresh.LightAccent
private val DimNight: Color get() = Fresh.DarkDim
private val DimDay: Color get() = Fresh.LightDim
private val InkDay: Color get() = Fresh.LightInk

/** Aksen teks/tautan: sage muda di malam, sage tua di siang (kontras AA). */
val Sky: Color get() = ThemeState.theme?.accent ?: if (ThemeState.isDark) SkyNight else SkyDay

/** Teks sekunder. */
val Dim: Color get() = ThemeState.theme?.let { readableDim(it) } ?: if (ThemeState.isDark) DimNight else DimDay

/** Teks sekunder tema kustom, dijamin ≥4,5:1 di atas kartunya (dihitung sekali per tema). */
private var dimCache: Pair<ThemeDef, Color>? = null
private fun readableDim(t: ThemeDef): Color {
    dimCache?.let { if (it.first === t || it.first == t) return it.second }
    // Tema kaca penuh: ukur di atas kaca buram dengan wallpaper terburuk (putih di gelap, hitam di terang) di belakangnya.
    val bg = if (t.fx == "lgfull" || t.fx == "nature") GlassFrost.fill(t.dark).compositeOver(if (t.dark) Color.White else Color.Black) else t.card
    val c = NavInk.readable(t.dim, bg)
    dimCache = t to c
    return c
}

/** Teks utama di atas latar/permukaan aplikasi (putih di malam, navy di siang). */
val Ink: Color get() = ThemeState.theme?.ink ?: if (ThemeState.isDark) Fresh.DarkInk else InkDay

/**
 * Warna dasar garis tipis, divider, dan latar transparan (pakai dengan .copy(alpha = …)).
 * Di malam berupa putih tipis, di siang berupa navy tipis agar tetap terlihat di atas putih.
 */
val Hairline: Color get() = ThemeState.theme?.ink ?: if (ThemeState.isDark) Fresh.DarkInk else InkDay

/** Konten (teks/ikon) di atas latar solid [Sky]: navy di malam, putih di siang (Sky siang lebih gelap). */
val OnSky: Color get() = ThemeState.theme?.let { if (it.accent.luminance() > 0.195f) Color(0xFF14111F) else Color.White } ?: if (ThemeState.isDark) Fresh.LightInk else Color.White

/**
 * Sumber blur (Haze) untuk efek kaca buram. Disediakan oleh AppRoot; konten layar ditandai
 * sebagai sumber, dan permukaan melayang (mis. tab bar) memburamkan konten di belakangnya.
 */
val LocalHazeState = androidx.compose.runtime.staticCompositionLocalOf<dev.chrisbanes.haze.HazeState?> { null }

/**
 * Saklar blur latar sungguhan (Haze). Dimatikan sementara sambil menyelidiki laporan force close
 * setelah update Tilt & Glassmorphism; tab bar tetap tampil sebagai kaca tembus pandang.
 */
const val ENABLE_BACKDROP_BLUR = false

/** Permukaan dialog/sheet. */
val DialogSurface: Color get() = ThemeState.theme?.card ?: if (ThemeState.isDark) Fresh.DarkSurface else Fresh.LightSurface

/** Latar lembar bawah (ModalBottomSheet): tema bergaya kaca/bergambar memakai kartu hampir solid (93%) agar sedikit kesan kaca tersisa tetapi layar di belakang tidak menimpa teks formulir. */
val SheetSurface: Color get() {
    val t = ThemeState.theme ?: return DialogSurface
    return if (t.fx in setOf("flowers", "glass", "liquid", "frost", "lgfull", "nature")) t.card.copy(alpha = 0.93f) else t.card
}

/** Uang untuk TAMPILAN: rupiah, atau mata uang pilihan di Pengaturan (dikonversi dengan kurs terakhir). */
fun Long.rp(): String = Money.format(this, DisplayCurrency.code, DisplayCurrency.rate)

/** Selalu rupiah (input nominal, laporan PDF, pesan yang menyebut nominal yang diketik). */
fun Long.idr(): String = Money.idr(this)

/** Tanggal ringkas: tahun disembunyikan bila tahun berjalan (agar tidak terpotong di baris sempit). */
fun Long.fmtDateShort(): String {
    val d = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
    return d.format(DateTimeFormatter.ofPattern(if (d.year == java.time.LocalDate.now().year) "d MMM" else "d MMM yyyy", I18n.locale))
}

fun Long.fmtDate(): String = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
    .format(DateTimeFormatter.ofPattern("d MMM yyyy", I18n.locale))

@Composable
fun appBgColor(): Color = ThemeState.theme?.bg ?: if (LocalIsDark.current) BankBg else Fresh.LightBg

@Composable
fun appSurfaceColor(): Color = ThemeState.theme?.card ?: if (LocalIsDark.current) BankGlassTint else Color.White

@Composable
fun appTextPrimary(): Color = ThemeState.theme?.ink ?: if (LocalIsDark.current) Fresh.DarkInk else Fresh.LightInk

@Composable
fun appTextDim(): Color = ThemeState.theme?.let { Dim } ?: if (LocalIsDark.current) Dim else Fresh.LightDim

/** Permukaan kartu terang? Tema bermotif (Thumbelina malam) punya kartu terang walau mode gelap. */
@Composable
internal fun onLightSurface(): Boolean = ThemeState.theme?.let { it.card.luminance() > 0.5f } ?: !LocalIsDark.current

@Composable
fun appIncomeColor(): Color = if (onLightSurface()) Color(0xFF047857) else Mint

@Composable
fun appExpenseColor(): Color = when {
    // Tema bawaan: pengeluaran memakai tinta biasa (tanda minus sudah cukup), hanya pemasukan yang hijau
    ThemeState.theme == null -> appTextPrimary()
    onLightSurface() -> Color(0xFFC62828)
    else -> Coral
}

/**
 * High-performance background optimized for 60Hz silky smooth scrolling.
 * Uses cached static gradients based on Day/Night theme without per-frame animation allocations.
 */
/** Latar yang direkam untuk efek Liquid Glass (bias cahaya di tepi kaca); null bila tema bukan Aqua. */
val LocalGlassBackdrop = androidx.compose.runtime.staticCompositionLocalOf<com.kyant.backdrop.backdrops.LayerBackdrop?> { null }

@Composable
fun GlassBackground(content: @Composable BoxScope.() -> Unit) {
    val isDark = LocalIsDark.current
    val bgColor by animateColorAsState(
        targetValue = ThemeState.theme?.bg ?: if (isDark) BankBg else Fresh.LightBg,
        // Bila tidak ada transisi lingkaran (ThemeFade), latar memudar 600 ms
        animationSpec = if (ThemeFade.active) androidx.compose.animation.core.snap() else tween(600),
        label = "bgColorAnim"
    )

    // Latar direkam sebagai "backdrop" agar semua kartu kaca bisa membiaskan dan mengaburkannya (Liquid Glass).
    val glassBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    // Liquid Glass Penuh: wallpaper diam diburamkan sekali, kartu kaca tidak menjalankan blur sendiri tiap frame
    var bgSize by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val preBlurred = if (ThemeState.theme?.fx == "lgfull" && !Perf.lite)
        rememberPreBlurredWallpaper(R.drawable.lg_wallpaper, bgSize, with(density) { GlassFrost.blur().dp.toPx() }).value
    else null
    // Liquid Glass Penuh mode gelap: wallpaper yang sama, diredupkan seperti wallpaper malam iOS
    val lgNightFilter = if (isDark && ThemeState.theme?.fx == "lgfull")
        androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF05070F).copy(alpha = 0.55f), androidx.compose.ui.graphics.BlendMode.SrcAtop) else null
    Box(Modifier.fillMaxSize().onSizeChanged { bgSize = it }) {
    Box(
        Modifier
            .matchParentSize()
            // Mode ringan: latar tidak direkam, kartu kaca memakai isian tembus pandang biasa.
            // Wallpaper buram siap: yang direkam hanya wallpaper buram itu (lihat di bawah).
            .then(if (Perf.lite || preBlurred != null) Modifier else Modifier.layerBackdrop(glassBackdrop))
            .background(bgColor)
            .drawBehind {
                val fx = ThemeState.theme?.fx
                if (fx == "liquid") return@drawBehind // bunga digambar di lapisan blur di bawah
                if (fx == "flowers") return@drawBehind // foto bunga digambar oleh Image di bawah
                if (fx == "frost") return@drawBehind // foto digambar oleh Image di bawah
                if (fx == "lgfull") return@drawBehind // wallpaper gaya Apple digambar oleh Image di bawah
                if (fx == "nature") return@drawBehind // lanskap digambar NatureBackdrop di bawah
                if (fx == "dotmatrix") { drawDotGrid(); return@drawBehind }
                if (fx == "rainbow" || fx == "glass") {
                    // Rainbow: cahaya pelangi lembut; Clear Glass: cahaya biru/merah muda/mint di balik kartu kaca
                    val cs = if (fx == "rainbow") RAINBOW.map { it.copy(alpha = 0.22f) }
                        else listOf(Color(0xFF9EC5FF), Color(0xFFFFC2E2), Color(0xFFA8F0D8), Color(0xFFD9C8FF)).map { it.copy(alpha = 0.85f) }
                    cs.forEachIndexed { i, c ->
                        val o = Offset(size.width * (if (i % 2 == 0) 0.15f else 0.88f), size.height * (0.08f + i * 0.84f / (cs.size - 1)))
                        drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), o, size.width * 0.8f), size.width * 0.8f, o)
                    }
                    return@drawBehind
                }
                // Tema bawaan: dengan Efek kaca, tiga cahaya besar yang sangat lembut (ikut palet dan mode)
                // supaya kartu kaca punya sesuatu untuk dikaburkan. Statis, tanpa gerak. Efek kaca mati: latar polos.
                if (ThemeState.theme == null && AppPrefs.glassFx) drawLuxGlows()
            }
    ) {
        if (ThemeState.theme?.fx == "flowers") {
            // Kolam Senja: lukisan piksel statis (gaya sama dengan tema Alam): digambar apa adanya, tanpa blur, tanpa biaya per bingkai.
            val art = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.thumbelina_bg)
            androidx.compose.foundation.Image(
                bitmap = art, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
                modifier = Modifier.matchParentSize()
            )
            // Thumbelina Malam: taman bunga digelapkan, kartu memakai warna malam tema (kaca plum gelap).
            if (ThemeState.theme?.dark == true) Box(Modifier.matchParentSize().background(Color(0xFF1A0F1C).copy(alpha = 0.6f)))
        }
        if (ThemeState.theme?.fx == "nature") {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            androidx.compose.runtime.LaunchedEffect(Unit) {
                while (true) { NatureWeather.refresh(ctx); kotlinx.coroutines.delay(15 * 60_000L) }
            }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                while (true) { NatureWeather.tick(); kotlinx.coroutines.delay(30_000L) }
            }
            // Mode gelap/terang mengikuti siang-malam di lokasi
            androidx.compose.runtime.LaunchedEffect(NatureWeather.night) {
                val dark = NatureWeather.night
                ThemeState.isDark = dark
                val prefs = ThemePreference(ctx)
                if (prefs.isDark != dark) {
                    prefs.isDark = dark
                    DrackWidget.updateAll(ctx)
                }
            }
            NatureBackdrop(Modifier.matchParentSize())
        }
        // Liquid Glass Penuh: wallpaper berlapis gelombang warna (gaya iOS/macOS) supaya pembiasan kaca terlihat jelas
        // Salinan buram (tidak terlihat, tertutup wallpaper tajam di atasnya) menjadi bahan kaca semua kartu
        if (preBlurred != null) androidx.compose.foundation.Image(
            bitmap = preBlurred, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            colorFilter = lgNightFilter,
            modifier = Modifier.matchParentSize().layerBackdrop(glassBackdrop)
        )
        if (ThemeState.theme?.fx == "lgfull") androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.lg_wallpaper),
            contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, colorFilter = lgNightFilter, modifier = Modifier.matchParentSize()
        )
        if (ThemeState.theme?.fx == "frost") androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(frostBg(isDark)),
            contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.matchParentSize()
        )
        if (ThemeState.theme.isAqua) Box(Modifier.matchParentSize().drawBehind { drawAquaLandscape() })
        else if (ThemeState.theme?.fx == "liquid") Box(
            // Bunga brand DRACK di balik kaca, dibuat buram (Android 12+) agar kartu terasa seperti kaca beku;
            // Compose tidak bisa mem-blur latar tepat di bawah kartu saja seperti backdrop-filter web.
            Modifier.matchParentSize().blur(18.dp).drawBehind {
                if (size.minDimension < 1f) return@drawBehind
                val r = size.width * 0.62f
                val petal = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, 0f); cubicTo(26f, -58f, 92f, -62f, 112f, -18f); cubicTo(96f, 22f, 40f, 34f, 0f, 0f); close()
                }
                val fill = Brush.linearGradient(listOf(Color(0xFFEDE6FF), Color(0xFF9F84F0), Color(0xFF5B3FC4)), Offset.Zero, Offset(112f, 60f))
                for ((cx, cy, k) in listOf(Triple(0.92f, 0.12f, 1f), Triple(0.04f, 0.78f, 0.8f))) translate(size.width * cx, size.height * cy) {
                    scale(r * k / 112f, Offset.Zero) {
                        for (i in 0 until 18) rotate(i * 20f, Offset.Zero) {
                            drawPath(petal, fill, alpha = 0.5f)
                        }
                    }
                }
            }
        )
    }
    // Saat daftar digulir, animasi latar Alam Live dibekukan sejenak: kaca di atasnya tidak perlu diburamkan ulang tiap frame.
    val scrollPulse = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { scrollPulse.intValue }.collectLatest { v ->
            if (v == 0) return@collectLatest
            NatureMotion.scrolling = true
            kotlinx.coroutines.delay(220)
            NatureMotion.scrolling = false
        }
    }
    val scrollSpy = androidx.compose.runtime.remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (available.y != 0f && ThemeState.theme?.fx == "nature") scrollPulse.intValue++
                return Offset.Zero
            }
        }
    }
    // Thumbelina: wallpaper foto bunga membuat tangkapan latar kaca tertinggal/terpotong saat digulir (pita tak sejajar); pakai isian tembus pandang biasa.
    androidx.compose.runtime.CompositionLocalProvider(
        LocalGlassBackdrop provides (if (ThemeState.theme?.fx == "flowers" || Perf.lite) null else glassBackdrop),
        LocalBackdropPreBlurred provides (preBlurred != null)
    ) {
        // Titik Matriks: seluruh teks memakai Doto
        val dotText = dotTextFamily()
        val base = androidx.compose.material3.LocalTextStyle.current
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides (if (dotText != null) base.copy(fontFamily = dotText) else base)) {
            Box(Modifier.fillMaxSize().nestedScroll(scrollSpy)) { content() }
        }
    }
    }
}


/** Thumbelina: ubin bunga warna-warni (FLOWERS dari tools/gen_themes.py, sama dengan web) diulang menutup area gambar. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlowers(tile: Float, alpha: Float, fromX: Float = 0f) {
    if (tile < 1f) return
    var oy = 0f
    while (oy < size.height + tile) {
        var ox = fromX
        while (ox < size.width + tile) {
            for (fl in FLOWERS) {
                val c = Offset(ox + fl.x * tile, oy + fl.y * tile); val r = fl.r * tile
                for (k in 0 until 5) {
                    val a = Math.toRadians(k * 72.0 + fl.x * 360.0)
                    drawCircle(fl.petal, r * 0.5f, Offset(c.x + kotlin.math.cos(a).toFloat() * r * 0.55f, c.y + kotlin.math.sin(a).toFloat() * r * 0.55f), alpha)
                }
                drawCircle(fl.center, r * 0.32f, c, alpha)
            }
            ox += tile
        }
        oy += tile
    }
}

/** Cahaya latar kaca tema bawaan: gradasi radial lebar yang memudar ke transparan (tampak seperti noda warna yang sangat buram). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLuxGlows() {
    val g = Fresh.Glows
    val w = size.width; val h = size.height
    val spots = listOf(
        Triple(g[0], Offset(w * 0.05f, h * 0.10f), w * 0.95f),
        Triple(g[1], Offset(w * 1.00f, h * 0.42f), w * 0.90f),
        Triple(g[2], Offset(w * 0.15f, h * 0.86f), w * 0.85f)
    )
    spots.forEach { (c, o, r) ->
        if (c.alpha > 0f) drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = c.alpha * 0.45f), Color.Transparent), o, r), r, o)
    }
}

/**
 * Permukaan kaca beku tema bawaan: latar dikaburkan kuat di balik [tint] tembus pandang, tepi cahaya 1dp.
 * Android 11 ke bawah (tanpa RenderEffect) atau tanpa backdrop: isian tembus pandang yang lebih pekat, tanpa blur.
 */
@Composable
fun Modifier.luxGlass(shape: androidx.compose.ui.graphics.Shape, tint: Color, blur: androidx.compose.ui.unit.Dp = 26.dp, lensed: Boolean = true, sheen: Boolean = false): Modifier {
    // Kilau tipis diagonal (kartu saldo): terang di kiri atas, memudar ke tengah, sedikit memantul di kanan bawah
    val sheenBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.05f)))
    val lg = LocalGlassBackdrop.current
    val dark = ThemeState.isDark
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) 0.20f else 0.95f), Color.White.copy(alpha = if (dark) 0.05f else 0.45f), Color.White.copy(alpha = if (dark) 0.12f else 0.80f)))
    val base = if (lg != null && android.os.Build.VERSION.SDK_INT >= 31 && !Perf.lite) this.drawBackdrop(
        backdrop = lg,
        shape = { shape },
        effects = {
            vibrancy()
            backdropBlur(blur.toPx())
            if (lensed) lens(10f.dp.toPx(), 20f.dp.toPx())
        },
        highlight = { Highlight.Default.copy(alpha = if (dark) 0.30f else 0.55f) },
        shadow = { Shadow(alpha = if (dark) 0.20f else 0.07f) },
        innerShadow = { null },
        onDrawSurface = { drawRect(tint); if (sheen) drawRect(sheenBrush) }
    ) else this.clip(shape).background(tint.copy(alpha = (tint.alpha + 0.22f).coerceAtMost(0.97f))).then(if (sheen) Modifier.background(sheenBrush) else Modifier)
    return base.border(1.dp, rim, shape)
}

/** Isian kartu kaca tema bawaan: putih/grafit tembus pandang. */
fun luxCardTint(dark: Boolean): Color = if (dark) Fresh.DarkSurface.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.72f)

/** Kaca: fill + sheen diagonal + border gradient. Adaptif terhadap Day/Night mode. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, contentPadding: androidx.compose.ui.unit.Dp = 16.dp,
    /** Panel tembus pandang dengan tepi kaca (mis. layar masuk di atas bola warna); null = isi kartu biasa. */
    frostAlpha: Float? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDark.current
    // Embun: tema bawaan memakai kaca cair di kedua mode (dulu terang = kartu datar)
    val flatLight = false
    val shape = RoundedCornerShape(if (flatLight) 24.dp else 28.dp)
    val base = if (onClick != null) modifier.pressScale(onClick = onClick) else modifier
    // Gaya Apple: tema bawaan memakai permukaan solid datar (tanpa kilau, garis cahaya, atau tepi bergradien); tema bergaya kaca tetap
    val flat = ThemeState.theme == null

    // Glassmorphism: isi tembus pandang tipis, kilau diagonal, border bergradien, highlight tepi atas
    val cardBg by animateColorAsState(
        targetValue = ThemeState.theme?.let { it.card.copy(alpha = when (it.fx) { "glass" -> if (it.dark) 0.84f else 0.78f; "liquid" -> if (it.isAqua) 0.62f else 0.78f; "flowers" -> 0.78f; "frost" -> 0.6f; "lgfull" -> if (it.dark) 0.86f else 0.8f; "nature" -> if (it.dark) 0.84f else 0.8f; else -> 0.94f }) } ?: if (isDark) Fresh.DarkCard.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.72f),
        animationSpec = tween(260),
        label = "cardBgAnim"
    )
    val fill = if (frostAlpha != null) cardBg.copy(alpha = frostAlpha) else cardBg
    val sheen = if (flat) {
        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    } else if (isDark) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.01f), Color.White.copy(alpha = 0.03f)))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.15f)))
    }
    val borderBrush = if (flat) {
        Brush.linearGradient(listOf(Color.Gray.copy(alpha = if (isDark) 0.22f else 0.18f), Color.Gray.copy(alpha = if (isDark) 0.22f else 0.18f)))
    } else if (ThemeState.theme?.fx == "flowers") {
        // Thumbelina: kaca terang, tepi putih berkilau di kiri atas
        if (isDark) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.4f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.2f)))
        else Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.7f)))
    } else if (ThemeState.theme?.fx == "frost") {
        // Kaca beku: tepi putih tipis, lebih terang di kiri atas
        Brush.linearGradient(listOf(Color.White.copy(alpha = if (isDark) 0.28f else 0.9f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = if (isDark) 0.14f else 0.6f)))
    } else if (ThemeState.theme?.fx == "liquid") {
        // Liquid Glass: tepi berkilau terang di kiri atas, redup di kanan bawah
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.22f)))
    } else if (isDark) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.12f)))
    } else {
        Brush.linearGradient(listOf(Color.White, Fresh.LightOutline.copy(alpha = 0.7f), Color.White.copy(alpha = 0.9f)))
    }

    // Tema bawaan (bersih): kartu datar padat dengan garis tipis, tanpa blur, bayangan, atau kilau.
    // Kaca cair cukup di bilah navigasi bawah supaya layar tetap rapi.
    if (ThemeState.theme == null && AppPrefs.glassFx) {
        // Kaca sebagai lapisan di belakang isi, supaya isi kartu ikut kabur di balik bilah navigasi bawah
        Box(base, propagateMinConstraints = true) {
            Box(Modifier.matchParentSize().luxGlass(shape, luxCardTint(isDark)))
            Column(Modifier.padding(contentPadding), content = content)
        }
        return
    }
    if (ThemeState.theme == null) {
        val lux = if (isDark) Fresh.DarkSurface else Fresh.LightSurface
        val fillLux = if (frostAlpha != null) lux.copy(alpha = frostAlpha.coerceAtLeast(0.9f)) else lux
        Column(
            base.clip(shape).background(fillLux)
                .then(if (Fresh.BlockBorder.alpha > 0f) Modifier.border(1.dp, Fresh.BlockBorder, shape) else Modifier)
                .padding(contentPadding),
            content = content
        )
        return
    }

    val lg = LocalGlassBackdrop.current
    val full = isFullGlassTheme()
    val preBlurred = LocalBackdropPreBlurred.current
    val plainBg = ThemeState.theme?.fx == null
    // Alam Live: lanskap bergerak di belakang, jadi bias + blur latar per kartu terlalu berat saat digulir; kartu memakai isi tembus pandang biasa.
    if (lg != null && !flatLight && frostAlpha == null && ThemeState.theme?.fx != "nature") {
        Column(
            base
                .drawBackdrop(
                    backdrop = lg,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        if (full) { if (!preBlurred) backdropBlur(GlassFrost.blur().dp.toPx()); lens(GlassFrost.lens().dp.toPx(), 28f.dp.toPx(), chromaticAberration = true) }
                        // Embun: kaca beku yang lebih buram dan lensa tipis di tepi, terasa tebal dan tenang
                        else if (flat) { backdropBlur(14f.dp.toPx()); lens(12f.dp.toPx(), 24f.dp.toPx()) }
                        // Tema berlatar polos (Stroberi, Matcha, Boba, Kapas): blur dan lensa atas warna rata tidak mengubah
                        // gambar sama sekali, jadi dilewati (hemat dua efek GPU per kartu per frame)
                        else if (!plainBg) { backdropBlur(3f.dp.toPx()); lens(16f.dp.toPx(), 32f.dp.toPx()) }
                    },
                    highlight = { if (full) Highlight.Default.copy(alpha = 0.95f) else if (flat) Highlight.Default.copy(alpha = if (isDark) 0.55f else 0.85f) else Highlight.Default },
                    shadow = { if (full) Shadow(alpha = 0.22f) else if (flat) Shadow(alpha = if (isDark) 0.28f else 0.10f) else Shadow.Default },
                    innerShadow = { if (full) InnerShadow(radius = 6f.dp, alpha = 0.45f) else InnerShadow.Default },
                    onDrawSurface = { drawRect(if (full) GlassFrost.fill(isDark) else cardBg.copy(alpha = minOf(cardBg.alpha, if (isDark) 0.82f else 0.78f))) }
                )
                .padding(contentPadding),
            content = content
        )
        return
    }
    Column(
        base
            .then(if (isDark) Modifier else Modifier.shadow(8.dp, shape, ambientColor = Fresh.LightShadow.copy(alpha = if (flat) 0.18f else 0.25f), spotColor = Fresh.LightShadow.copy(alpha = if (flat) 0.22f else 0.35f)))
            .clip(shape)
            .background(fill)
            .background(sheen)
            .drawBehind {
                if (flat) return@drawBehind
                // Garis cahaya tipis di tepi atas, seperti pantulan pada kaca
                drawLine(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (isDark) 0.35f else 0.9f), Color.Transparent)),
                    start = Offset(size.width * 0.12f, 0.75f), end = Offset(size.width * 0.88f, 0.75f), strokeWidth = 1.5f
                )
            }
            .then(if (flatLight) Modifier else Modifier.border(1.dp, borderBrush, shape))
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GlassIconButton(label: String, enabled: Boolean = true, desc: String? = null, onClick: () -> Unit) {
    val isDark = LocalIsDark.current
    val bg = if (isDark) Color.White.copy(alpha = if (enabled) 0.12f else 0.05f) else Fresh.LightControl.copy(alpha = if (enabled) 0.85f else 0.40f)
    val fg = if (isDark) (if (enabled) Fresh.DarkInk else Dim) else (if (enabled) Fresh.LightInk else Fresh.LightMuted)
    Box(
        // Lingkaran 40dp, area sentuh 48dp; desc dibaca TalkBack sebagai pengganti simbol
        Modifier.minimumInteractiveComponentSize().size(40.dp)
            .glassSurface(CircleShape)
            .semantics { if (desc != null) contentDescription = desc }
            .pressScale(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { androidx.compose.material3.Text(label, color = fg) }
}


/** Latar tema Kaca: Kaca Waktu mengikuti jam perangkat (pagi 05-10, siang 10-15, sore 15-18, malam), tema lain tetap. */
@Composable
private fun frostBg(isDark: Boolean): Int {
    if (ThemeState.theme?.id != "waktu") return if (isDark) R.drawable.frost_dark else R.drawable.frost_light
    val hour = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(java.time.LocalTime.now().hour) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); hour.value = java.time.LocalTime.now().hour } }
    return when (hour.value) { in 5..9 -> R.drawable.frost_pagi; in 10..14 -> R.drawable.frost_siang; in 15..17 -> R.drawable.frost_light; else -> R.drawable.frost_dark }
}

/**
 * Permukaan kaca kecil (chip, tombol, tab, kartu menu): memakai backdrop global bila ada
 * (blur + lensa tipis), jika tidak jatuh ke isian tembus pandang. [tint] mewarnai kaca, [rim] garis tepi.
 */
@Composable
fun Modifier.glassSurface(
    shape: androidx.compose.ui.graphics.Shape,
    tint: Color? = null,
    tintAlpha: Float = 0.18f,
    rimAlpha: Float = 0.55f
): Modifier {
    val dark = LocalIsDark.current
    val base = tint ?: if (dark) Color.White else Color.White
    val full = isFullGlassTheme()
    val fillA = if (tint != null) tintAlpha else if (dark) 0.16f else if (full) 0.42f else 0.4f
    val rim = Brush.linearGradient(
        listOf(Color.White.copy(alpha = if (dark) rimAlpha * 0.5f else rimAlpha), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = if (dark) rimAlpha * 0.25f else rimAlpha * 0.6f))
    )
    if (ThemeState.theme == null && AppPrefs.glassFx) {
        // Tema bawaan + Efek kaca: kontrol kecil kaca beku tanpa lensa
        return this.luxGlass(shape, tint?.copy(alpha = tintAlpha) ?: luxCardTint(dark), blur = 18.dp, lensed = false)
    }
    if (ThemeState.theme == null) {
        // Tema bawaan: kontrol kecil datar, satu warna, garis tipis
        val f = tint?.copy(alpha = tintAlpha) ?: if (dark) Color.White.copy(alpha = 0.08f) else Fresh.LightSurface
        val line = if (dark) Color.White.copy(alpha = 0.10f) else Fresh.LightOutline
        return this.clip(shape).background(f).border(1.dp, line, shape)
    }
    val lg = LocalGlassBackdrop.current
    val preBlurred = LocalBackdropPreBlurred.current
    val plainBg = ThemeState.theme?.fx == null
    val surface = if (lg != null && ThemeState.theme?.fx != "nature") this.drawBackdrop(
        backdrop = lg,
        shape = { shape },
        effects = {
            vibrancy()
            if (full) { if (!preBlurred) backdropBlur(GlassFrost.blur().dp.toPx()); lens(GlassFrost.lens().dp.toPx() * 0.5f, 14f.dp.toPx(), chromaticAberration = true) }
            else if (!plainBg) { backdropBlur(2f.dp.toPx()); lens(6f.dp.toPx(), 12f.dp.toPx()) }
        },
        highlight = { if (full) Highlight.Default.copy(alpha = 0.9f) else Highlight.Default },
        shadow = { if (full) Shadow(alpha = 0.18f) else Shadow.Default },
        innerShadow = { if (full) InnerShadow(radius = 4f.dp, alpha = 0.4f) else InnerShadow.Default },
        onDrawSurface = {
            // tema kaca penuh: lapisan buram dulu supaya teks tetap terbaca di atas latar yang ramai
            if (full) drawRect(GlassFrost.fill(dark, small = true))
            drawRect(base.copy(alpha = fillA))
        }
    ) else this.clip(shape).background(base.copy(alpha = fillA + 0.08f))
    return surface.border(1.dp, rim, shape)
}


/** Tingkat buram kaca untuk tema kaca penuh. Alam memakai foto pemandangan yang ramai, jadi kacanya lebih pekat. */
internal object GlassFrost {
    private val nature get() = ThemeState.theme?.fx == "nature"
    fun blur(): Float = if (nature) 16f else 10f
    fun lens(): Float = if (nature) 10f else 20f
    fun fill(dark: Boolean, small: Boolean = false): Color {
        val card = ThemeState.theme?.card ?: if (dark) Fresh.DarkCard else Color.White
        val a = when {
            // Cukup pekat supaya teks tetap terbaca (≥4,5:1) di atas wallpaper ramai, terutama mode gelap.
            nature && dark -> if (small) 0.76f else 0.86f
            nature -> if (small) 0.72f else 0.8f
            dark -> if (small) 0.76f else 0.86f
            else -> if (small) 0.7f else 0.8f
        }
        return card.copy(alpha = a)
    }
}

/** Tema yang memakai Liquid Glass penuh (kaca bening berlensa seperti bilah navigasi) di semua kartu dan kontrol. */
fun isFullGlassTheme(): Boolean = ThemeState.theme?.fx.let { it == "lgfull" || it == "nature" }

/** Tombol aksi di kartu hero. Tema Thumbelina: isi solid seragam agar keempat tombol sewarna (kaca biasa ikut warna bunga di belakangnya). */
@Composable
fun Modifier.heroActionSurface(shape: androidx.compose.ui.graphics.Shape, ink: Color): Modifier =
    if (ThemeState.theme?.fx == "flowers" && ThemeState.theme?.dark == true)
        this.clip(shape).background(Color.White.copy(alpha = 0.14f)).border(1.dp, Color.White.copy(alpha = 0.28f), shape)
    else if (ThemeState.theme?.fx == "flowers")
        this.clip(shape).background(Color.White.copy(alpha = 0.55f)).border(1.dp, Color.White.copy(alpha = 0.8f), shape)
    else glassSurface(shape, tint = ink, tintAlpha = 0.16f)
