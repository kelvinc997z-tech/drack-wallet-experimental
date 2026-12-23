package com.example.moneymanager

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.asCoroutineDispatcher
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

const val NATURE_DAY_ID = "alam"
const val NATURE_NIGHT_ID = "alammalam"

/**
 * Tema "Alam Live": langit, matahari/bulan, awan, hujan, salju, kabut, dan petir mengikuti jam perangkat
 * serta cuaca saat ini (Open-Meteo, tanpa kunci API; lokasi kasar bila diizinkan, selain itu Jakarta).
 */
object NatureWeather {
    /** Kode cuaca WMO; -1 = belum diketahui. */
    var code by mutableIntStateOf(-1)
    var cloud by mutableIntStateOf(0)
    var tempC by mutableIntStateOf(Int.MIN_VALUE)
    /** is_day dari server: 1/0, -1 = belum diketahui. */
    private var serverDay by mutableIntStateOf(-1)
    private var fetchedAt by mutableLongStateOf(0L)
    /** Pemicu hitung ulang jam (menit). */
    var minuteTick by mutableLongStateOf(System.currentTimeMillis() / 60000)

    private fun hourFraction(): Float {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f
    }

    /** Hanya untuk tes/pratinjau: paksa jam (0-24). */
    var debugHour: Float? = null

    val hour: Float get() { minuteTick; return debugHour ?: hourFraction() }

    /** Malam bila server bilang begitu (data < 3 jam), selain itu dari jam. */
    /** Pilihan manual dari tombol siang/malam; null = otomatis (jam & cuaca). Dihapus saat tema dipilih ulang. */
    var manualNight by mutableStateOf<Boolean?>(null)

    val night: Boolean get() {
        minuteTick
        manualNight?.let { return it }
        debugHour?.let { return it < 5.75f || it >= 18.25f }
        val fresh = fetchedAt > 0 && System.currentTimeMillis() - fetchedAt < 3 * 3600_000L
        if (fresh && serverDay >= 0) return serverDay == 0
        val h = hourFraction()
        return h < 5.75f || h >= 18.25f
    }

    fun tick() { minuteTick = System.currentTimeMillis() / 60000 }
    /** Hanya untuk tes: paksa adegan dibangun ulang. */
    internal fun bumpForTest() { minuteTick++ }

    @SuppressLint("MissingPermission")
    private fun location(context: Context): Pair<Double, Double> {
        val granted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
            if (loc != null) return loc.latitude to loc.longitude
        }
        return -6.2 to 106.8 // Jakarta
    }

    suspend fun refresh(context: Context) {
        val (lat, lon) = location(context)
        val body = withContext(Dispatchers.IO) {
            runCatching {
                val u = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day,cloud_cover&timezone=auto")
                val c = u.openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
            }.getOrNull()
        } ?: return
        runCatching {
            val cur = JSONObject(body).getJSONObject("current")
            code = cur.getInt("weather_code")
            cloud = cur.optInt("cloud_cover", 0)
            tempC = Math.round(cur.optDouble("temperature_2m", Double.NaN)).toInt()
            serverDay = cur.optInt("is_day", -1)
            fetchedAt = System.currentTimeMillis()
        }
        tick()
    }

    fun isRain(c: Int = code) = c in 51..67 || c in 80..82 || c in 95..99
    fun isSnow(c: Int = code) = c in 71..77 || c in 85..86
    fun isFog(c: Int = code) = c == 45 || c == 48
    fun isStorm(c: Int = code) = c in 95..99
    /** 0 cerah … 1 mendung pekat. */
    val overcast: Float get() = when {
        code < 0 -> cloud / 140f
        isRain() || isSnow() -> 0.85f
        isFog() -> 0.6f
        code == 3 -> 0.7f
        else -> (cloud / 130f).coerceIn(0f, 0.6f)
    }

    fun label(): String {
        val d = when {
            code < 0 -> return ""
            code == 0 -> "Cerah"
            code in 1..2 -> "Cerah berawan"
            code == 3 -> "Mendung"
            isFog() -> "Berkabut"
            isStorm() -> "Badai petir"
            isRain() -> "Hujan"
            isSnow() -> "Salju"
            else -> "Berawan"
        }
        return if (tempC != Int.MIN_VALUE) "$d · $tempC°C" else d
    }
}

private val skyKeys = listOf(
    0f to (Color(0xFF071A5C) to Color(0xFF123C8C)),
    5f to (Color(0xFF0A2066) to Color(0xFF1A4A98)),
    6.25f to (Color(0xFF5B5688) to Color(0xFFE6A07E)),
    8f to (Color(0xFF34A4F2) to Color(0xFFBFE4F8)),
    12f to (Color(0xFF2E9CF0) to Color(0xFFB4E0F8)),
    16f to (Color(0xFF38A2F0) to Color(0xFFBFE4F8)),
    17.75f to (Color(0xFF7A6488) to Color(0xFFEAA27A)),
    19f to (Color(0xFF0E2670) to Color(0xFF254D9C)),
    20.5f to (Color(0xFF071A5C) to Color(0xFF123C8C)),
    24f to (Color(0xFF071A5C) to Color(0xFF123C8C))
)

private fun skyAt(h: Float): Pair<Color, Color> {
    val i = skyKeys.indexOfLast { it.first <= h }.coerceIn(0, skyKeys.size - 2)
    val (h0, c0) = skyKeys[i]; val (h1, c1) = skyKeys[i + 1]
    val f = ((h - h0) / (h1 - h0)).coerceIn(0f, 1f)
    return lerp(c0.first, c1.first, f) to lerp(c0.second, c1.second, f)
}

private fun rnd(i: Int, k: Int): Float {
    var x = i * 7919 + k * 104729
    x = x xor (x shl 13); x = x xor (x ushr 17); x = x xor (x shl 5)
    return ((x and 0xFFFF) / 65535f)
}

private val CLOUD_PUFFS = listOf(Triple(0f, 0f, 1f), Triple(0.8f, 0.1f, 0.8f), Triple(-0.8f, 0.15f, 0.7f), Triple(0.3f, -0.45f, 0.75f))

/** Dibekukan saat layar digulir agar gulir tetap mulus (lihat GlassBackground). */
object NatureMotion {
    var scrolling by mutableStateOf(false)
    /** Hitungan gambar ulang adegan dan total waktunya (ns), untuk tes kinerja. */
    @JvmField var draws = 0
    @JvmField var drawNs = 0L
    /** Satu utas latar berprioritas rendah khusus adegan Alam, supaya tidak berebut CPU dengan utas UI. */
    val renderDispatcher: kotlinx.coroutines.CoroutineDispatcher by lazy {
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "alam-adegan").apply { isDaemon = true }
        }.asCoroutineDispatcher()
    }
}

/** Salinan buram adegan Alam (kecil, lebar 72 piksel) untuk alas judul dan lembar; dibuat di utas latar, sekitar 2x per detik. */
internal object NatureScene {
    private val state = mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    val blurred: androidx.compose.runtime.State<androidx.compose.ui.graphics.ImageBitmap?> get() = state

    fun blur(src: androidx.compose.ui.graphics.ImageBitmap): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
        val w = 72; val h = (72f * src.height / src.width).toInt().coerceAtLeast(1)
        val small = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(small).drawBitmap(src.asAndroidBitmap(), null, android.graphics.Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        small.setPixels(WallpaperBlur.blur(px, w, h, 2.2f), 0, w, 0, 0, w, h)
        small.asImageBitmap()
    }.getOrNull()

    fun publish(b: androidx.compose.ui.graphics.ImageBitmap?) { if (b != null) state.value = b }
}

/** Lanskap alam hidup sebagai latar penuh layar. */
@Composable
fun NatureBackdrop(modifier: Modifier = Modifier) {
    // Waktu adegan (detik): satu putaran 2 jam (dulu 2 menit), jadi awan/burung/kelopak tidak lompat tiap 2 menit.
    // Gambar diperbarui ~30 fps lewat derivedStateOf: cukup untuk pixel art, dan kaca di atasnya tidak diburamkan ulang 60x per detik.
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "nature")
    val tRaw = tr.animateFloat(0f, 7200f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(7_200_000, easing = androidx.compose.animation.core.LinearEasing)), label = "t")
    // 15 fps (langkah 2 dari skala 30) dan berhenti saat digulir: awan/burung bergerak lambat, jadi tidak terlihat; kaca tidak diburamkan ulang tiap frame.
    val frozenAt = remember { intArrayOf(0) }
    val tick = remember { androidx.compose.runtime.derivedStateOf { if (NatureMotion.scrolling) frozenAt[0] else ((tRaw.value * 30f).toInt() / 2 * 2).also { frozenAt[0] = it } } }
    // Pilihan manual terang/gelap menang atas jam: adegan memakai jam malam/siang yang sesuai, bukan hanya diwarnai
    val hourNow = NatureWeather.hour
    val hour = when (NatureWeather.manualNight) {
        true -> if (hourNow in 5.75f..18.25f) 21.5f else hourNow
        false -> if (hourNow in 5.75f..18.25f) hourNow else 11f
        null -> hourNow
    }
    val night = NatureWeather.night
    val over = NatureWeather.overcast
    val rain = NatureWeather.isRain(); val snow = NatureWeather.isSnow(); val fog = NatureWeather.isFog(); val storm = NatureWeather.isStorm()
    // Kedalaman 3D: tiap lapisan bergeser berbeda mengikuti kemiringan HP (paralaks); tanpa sensor, bergoyang pelan.
    val ctx = LocalContext.current
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var hasSensor by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || acc == null) { hasSensor = false; onDispose { } } else {
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    if (NatureMotion.scrolling) return // saat digulir, adegan tidak digambar ulang karena kemiringan
                    val x = (-e.values[0] / 6f).coerceIn(-1f, 1f)
                    val y = (e.values[1] / 9.8f - 0.55f).coerceIn(-1f, 1f)
                    tiltX += (x - tiltX) * 0.08f; tiltY += (y - tiltY) * 0.08f
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_UI)
            onDispose { sm.unregisterListener(l) }
        }
    }
    val imgFar = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.example.R.drawable.nature_far)
    val imgMid = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.example.R.drawable.nature_mid)
    val imgGround = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.example.R.drawable.nature_ground)
    val imgNear = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.example.R.drawable.nature_near)
    val imgGlow = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.example.R.drawable.nature_glow)
    // Piksel sungai (dari lapisan tanah) untuk kilau air yang berkelip
    val riverPx = remember(imgGround) {
        val iw = imgGround.width; val ih = imgGround.height
        val buf = IntArray(iw * ih); imgGround.readPixels(buf, 0, 0, iw, ih)
        val pts = ArrayList<Int>()
        for (i in buf.indices) {
            val c = buf[i]; val a = c ushr 24; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            if (a > 200 && b > r + 40 && b > g && b > 150) pts += i
        }
        pts.shuffle(java.util.Random(5)); pts.take(260).toIntArray()
    }
    // Adegan digambar di utas latar (bukan utas UI) ke dua bitmap kecil bergantian; utas UI hanya menempel bitmap jadi.
    // Dulu tiap gambar ulang (15x/detik plus tiap gerak sensor) memakan utas UI, jadi gulir dan sentuhan tersendat.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val front = remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var viewSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val code = NatureWeather.code
    androidx.compose.runtime.LaunchedEffect(viewSize, hour, night, over, rain, snow, fog, storm, code, hasSensor) {
        val sw0 = viewSize.width.toFloat(); val sh0 = viewSize.height.toFloat()
        if (sw0 < 1f || sh0 < 1f) return@LaunchedEffect
        // Seluruh adegan digambar di kanvas kecil (lebar 288 piksel, seperti pixel art) lalu diperbesar tanpa penghalusan.
        val pw = 288; val ph = (288f * sh0 / sw0).toInt().coerceAtLeast(1)
        val bufs = arrayOf(androidx.compose.ui.graphics.ImageBitmap(pw, ph), androidx.compose.ui.graphics.ImageBitmap(pw, ph))
        var back = 0
        val drawer = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
        fun render(pix: androidx.compose.ui.graphics.ImageBitmap, tk: Int, tiltXv: Float, tiltYv: Float) {
                val t0 = System.nanoTime()
                val t = tk / 30f
                val pc = androidx.compose.ui.graphics.Canvas(pix)
                drawer.draw(density, androidx.compose.ui.unit.LayoutDirection.Ltr, pc, Size(pw.toFloat(), ph.toFloat())) {
        drawRect(Color.Transparent, blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
        val w = size.width; val h = size.height
        val tx = if (hasSensor) tiltXv else sin(t * 0.12f) * 0.45f
        val ty = if (hasSensor) tiltYv else 0f
        fun DrawScope.layer(depth: Float, block: DrawScope.() -> Unit) = translate(tx * depth * w * 0.04f, ty * depth * h * 0.02f) { block() }
        scale(1.16f, Offset(w / 2f, h / 2f)) {
        val (top0, bot0) = skyAt(hour)
        val gray = if (night) Color(0xFF1B2233) else Color(0xFF8D98A8)
        val top = lerp(top0, gray, over * 0.65f); val bot = lerp(bot0, lerp(gray, Color.White, if (night) 0f else 0.25f), over * 0.6f)
        // Langit berpita (gaya piksel)
        val bands = 18
        for (i in 0 until bands) {
            val f = i / (bands - 1f)
            drawRect(lerp(top, bot, f), Offset(0f, h * 0.75f * i / bands), Size(w, h * 0.75f / bands + 1f))
        }
        drawRect(bot, Offset(0f, h * 0.75f), Size(w, h * 0.25f))

        // Bintang
        layer(0.2f) {
        if (night) {
            val vis = (1f - over).coerceIn(0f, 1f)
            for (i in 0 until 70) {
                val tw = 0.5f + 0.5f * sin(t * (0.6f + rnd(i, 3)) + i)
                drawCircle(Color.White.copy(alpha = vis * (0.35f + 0.55f * tw)), 1.2f + rnd(i, 4) * 1.6f, Offset(rnd(i, 1) * w, rnd(i, 2) * h * 0.5f))
            }
        }
        // Matahari / bulan mengikuti jam
        val p = if (night) (((hour - 18f + 24f) % 24f) / 12f).coerceIn(0f, 1f) else ((hour - 6f) / 12f).coerceIn(0f, 1f)
        val cx = w * (0.1f + 0.8f * p); val cy = h * (0.46f - 0.36f * sin(PI.toFloat() * p))
        val vis = (1f - over * 0.85f)
        if (night) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFDCE6FF).copy(alpha = 0.35f * vis), Color.Transparent), Offset(cx, cy), w * 0.22f), w * 0.22f, Offset(cx, cy))
            drawCircle(Color(0xFFF2F5FF).copy(alpha = vis), w * 0.055f, Offset(cx, cy))
            drawCircle(top.copy(alpha = 0.55f * vis), w * 0.05f, Offset(cx + w * 0.022f, cy - w * 0.008f))
        } else {
            val warm = if (hour < 8f || hour > 16.5f) Color(0xFFFFB067) else Color(0xFFFFF1B0)
            drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.55f * vis), Color.Transparent), Offset(cx, cy), w * 0.45f), w * 0.45f, Offset(cx, cy))
            drawCircle(warm.copy(alpha = vis), w * 0.07f, Offset(cx, cy))
        }
        }

        // Awan melayang
        val clouds = (2 + (over * 7).toInt() + if (code in 1..3) 1 else 0).coerceAtMost(10)
        val cloudCol = if (night) lerp(Color(0xFF8F9BC0), Color(0xFF3A4258), over) else lerp(Color.White, Color(0xFF9AA3B2), over * 0.8f)
        for (i in 0 until clouds) {
            val sp = 6f + rnd(i, 5) * 10f
            val x = ((rnd(i, 6) + t * sp / 1000f / 1f) % 1.4f - 0.2f) * w
            val y = h * (0.07f + rnd(i, 7) * 0.30f)
            val s = w * (0.12f + rnd(i, 8) * 0.12f)
            val a = (if (night) 0.55f else 0.78f) * (0.5f + 0.5f * (0.4f + over))
            layer(0.4f + s / w * 3f) {
            for ((dx, dy, r) in CLOUD_PUFFS)
                drawCircle(cloudCol.copy(alpha = a.coerceIn(0f, 1f)), s * r * 0.55f, Offset(x + dx * s * 0.6f, y + dy * s * 0.4f))
            }
        }

        // Lembah 3D hasil render Blender: empat lapisan kedalaman dengan paralaks, diwarnai sesuai jam/cuaca.
        val nightF = when {
            hour < 5f || hour >= 20f -> 1f
            hour < 7f -> (7f - hour) / 2f
            hour >= 17.5f -> (hour - 17.5f) / 2.5f
            else -> 0f
        }.coerceIn(0f, 1f).let { if (night && it < 0.6f) 0.6f else it }
        val duskF = (if (hour in 5.5f..7.5f) 1f - kotlin.math.abs(hour - 6.5f) else if (hour in 17f..19.5f) 1f - kotlin.math.abs(hour - 18.2f) / 1.3f else 0f).coerceIn(0f, 1f)
        var tint = lerp(Color.White, Color(0xFFFFC7A0), duskF * 0.8f)
        tint = lerp(tint, Color(0xFF5368C4), nightF * 0.85f)
        tint = lerp(tint, Color(0xFFB8C0CC), over * 0.45f)
        val cover = maxOf(w / imgGround.width, h / imgGround.height.toFloat())
        val dw = (imgGround.width * cover).toInt(); val dh = (imgGround.height * cover).toInt()
        val dx0 = ((w - dw) / 2f).toInt(); val dy0 = (h - dh).toInt()
        fun DrawScope.img(b: androidx.compose.ui.graphics.ImageBitmap, depth: Float, tintC: Color?, alpha: Float = 1f) =
            layer(depth) {
                drawImage(b, dstOffset = androidx.compose.ui.unit.IntOffset(dx0, dy0), dstSize = androidx.compose.ui.unit.IntSize(dw, dh), alpha = alpha,
                    colorFilter = tintC?.let { androidx.compose.ui.graphics.ColorFilter.tint(it, androidx.compose.ui.graphics.BlendMode.Modulate) })
            }
        img(imgFar, 0.3f, lerp(tint, top0, 0.25f))
        img(imgMid, 0.6f, tint)
        img(imgGround, 1.0f, tint)
        // Sinar matahari tipis (siang cerah)
        if (!night && over < 0.5f) layer(0.5f) {
            val p0 = ((hour - 6f) / 12f).coerceIn(0f, 1f)
            val sx0 = w * (0.1f + 0.8f * p0); val sy0 = h * (0.46f - 0.36f * sin(PI.toFloat() * p0))
            for (k in 0 until 4) {
                val ang = -0.5f + k * 0.3f + sin(t * 0.08f + k) * 0.04f
                val ray = Path().apply { moveTo(sx0, sy0); lineTo(sx0 + h * sin(ang - 0.04f), sy0 + h * kotlin.math.cos(ang - 0.04f)); lineTo(sx0 + h * sin(ang + 0.04f), sy0 + h * kotlin.math.cos(ang + 0.04f)); close() }
                drawPath(ray, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f * (1f - over)), Color.Transparent), Offset(sx0, sy0), Offset(sx0, sy0 + h * 0.7f)))
            }
        }
        img(imgNear, 1.8f, tint)
        if (nightF > 0.3f) img(imgGlow, 1.8f, Color(0xFFFFC857), alpha = nightF)
        // Kilau sungai berkelip
        layer(1.0f) {
            val iw = imgGround.width
            for ((k, idx) in riverPx.withIndex()) {
                val ph2 = (t * 1.3f + rnd(k, 40) * 6.28f)
                val on = sin(ph2) > 0.82f
                if (!on) continue
                val x = dx0 + (idx % iw) * cover; val y = dy0 + (idx / iw) * cover
                drawRect(Color.White.copy(alpha = 0.85f * (1f - nightF * 0.5f)), Offset(x, y), Size(2f * cover, cover))
            }
        }
        // Burung (siang cerah) dan kunang-kunang (malam)
        if (nightF < 0.4f && over < 0.6f) layer(0.5f) {
            for (b in 0 until 4) {
                val bx = ((rnd(b, 41) + t * 0.006f * (1f + b * 0.2f)) % 1.2f - 0.1f) * w
                val by = h * (0.18f + rnd(b, 42) * 0.18f) + sin(t * 2f + b) * 2f
                val flap = if (sin(t * 6f + b * 2f) > 0f) 1f else 0f
                val c = Color(0xFF2B2F3A)
                drawRect(c, Offset(bx - 2f, by - flap), Size(2f, 1f)); drawRect(c, Offset(bx + 1f, by - flap), Size(2f, 1f)); drawRect(c, Offset(bx, by), Size(1f, 1f))
            }
        }
        if (nightF > 0.5f) layer(1.6f) {
            for (f in 0 until 22) {
                val fx = rnd(f, 43) * w + sin(t * 0.6f + f) * 6f
                val fy = h * (0.62f + rnd(f, 44) * 0.34f) + kotlin.math.cos(t * 0.5f + f) * 4f
                val a = (0.5f + 0.5f * sin(t * 2.2f + f * 1.7f)).coerceIn(0f, 1f)
                drawRect(Color(0xFFFFF27A).copy(alpha = a), Offset(fx, fy), Size(1.5f, 1.5f))
            }
        }
        // Kelopak melayang di depan (paling dekat)
        layer(2.6f) {
            val pc = if (nightF > 0.5f) Color(0xFFB9A6F0) else Color(0xFFFFC2DE)
            for (i in 0 until 16) {
                val y = ((rnd(i, 31) * h * 1.2f + t * h * (0.012f + rnd(i, 32) * 0.02f) * 6f) % (h * 1.2f)) - h * 0.1f
                val x = ((rnd(i, 33) * w + sin(t * 0.7f + i) * 22f + t * 8f) % (w * 1.2f)) - w * 0.1f
                drawCircle(pc.copy(alpha = 0.55f), 2.5f + rnd(i, 34) * 4f, Offset(x, y))
            }
        }

        // Kabut
        if (fog) for (i in 0 until 4) {
            val y = h * (0.42f + i * 0.13f) + sin(t * 0.3f + i) * 8f
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (night) 0.14f else 0.32f), Color.Transparent), y - h * 0.09f, y + h * 0.09f), Offset(0f, y - h * 0.09f), Size(w, h * 0.18f))
        }
        // Hujan
        layer(3.2f) {
        if (rain) {
            val n = if (storm) 140 else 100
            val col = Color(0xFFCFE3FF).copy(alpha = if (night) 0.4f else 0.5f)
            for (i in 0 until n) {
                val sp = 0.9f + rnd(i, 11)
                val y = ((rnd(i, 12) * h + t * h * sp * 0.9f) % (h * 1.1f)) - h * 0.05f
                val x = (rnd(i, 13) * w + y * 0.18f) % w
                drawLine(col, Offset(x, y), Offset(x - 5f, y + 22f + rnd(i, 14) * 14f), 1.6f, StrokeCap.Round)
            }
        }
        // Salju
        if (snow) for (i in 0 until 80) {
            val sp = 0.12f + rnd(i, 15) * 0.15f
            val y = (rnd(i, 16) * h + t * h * sp) % h
            val x = (rnd(i, 17) * w + sin(t * 0.8f + i) * 14f) % w
            drawCircle(Color.White.copy(alpha = 0.85f), 1.8f + rnd(i, 18) * 2.6f, Offset(x, y))
        }
        // Petir
        if (storm) {
            val ph = (t * 0.45f) % 5f
            if (ph < 0.18f) drawRect(Color.White.copy(alpha = 0.35f * (1f - ph / 0.18f)))
        }
        }
        }
        }
                NatureMotion.draws++; NatureMotion.drawNs += System.nanoTime() - t0
        }
        // Gambar pertama langsung (supaya latar tidak kosong sekejap); berikutnya di utas latar.
        var first = true
        var count = 1
        androidx.compose.runtime.snapshotFlow { Triple(tick.value, tiltX, tiltY) }
            .collect { (tk, tx, ty) ->
                val pix = bufs[back]
                // Adegan bergerak pelan, jadi salinan buramnya cukup diperbarui tiap 8 gambar
                val soft = if (first) { render(pix, tk, tx, ty); NatureScene.blur(pix) }
                    else withContext(NatureMotion.renderDispatcher) { render(pix, tk, tx, ty); if (count % 8 == 0) NatureScene.blur(pix) else null }
                first = false; count++
                front.value = pix
                NatureScene.publish(soft)
                back = 1 - back
            }
    }
    Canvas(modifier.onSizeChanged { viewSize = it }) {
        val pix = front.value ?: return@Canvas
        drawImage(pix, dstOffset = androidx.compose.ui.unit.IntOffset.Zero, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
    }
}
