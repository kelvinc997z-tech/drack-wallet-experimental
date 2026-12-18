package com.example.moneymanager

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Ekspresi Drako, maskot naga DRACK. */
enum class DrakoMood { IDLE, CHEER, SLEEPY, SHY }

private val DrakoBody = Color(0xFFD9483B)
private val DrakoShade = Color(0xFF9E2A22)
private val DrakoLight = Color(0xFFF08A72)
private val DrakoBelly = Color(0xFFEFD69A)
private val DrakoBellyLine = Color(0xFFC9A86A)
private val DrakoHorn = Color(0xFFCDAA62)
private val DrakoHornDark = Color(0xFF8A6A2E)
private val DrakoInk = Color(0xFF2A0F0C)
private val DrakoIris = Color(0xFF6B3A1E)
private val DrakoIrisRim = Color(0xFFB8783E)
private val DrakoSnout = Color(0xFFE8705C)

/**
 * Drako: naga Timur kecil berwarna merah (badan panjang bersisik, perut krem bergaris, tanduk emas
 * bercabang, surai, kumis panjang). Digambar sebagai vektor agar bisa bergerak: melayang dengan badan
 * meliuk, berkedip, kumis bergoyang. Bersorak: mulut terbuka dan melompat kecil. Mengantuk: mata
 * terpejam. Malu: kedua kaki depan menutup mata (dipakai saat kata sandi diketik).
 */
@Composable
fun DrakoMascot(mood: DrakoMood, modifier: Modifier = Modifier, animate: Boolean = !rememberReduceMotion(), sample: Int = 1, bust: Float = 1f) {
    // Render 3D (Blender) bila asetnya ada; gambar vektor sebagai cadangan
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val anim = moodAnim(mood)
    val has3d = androidx.compose.runtime.remember(anim) { DrakoFrames.has(ctx, anim) }
    if (has3d) {
        val frames = rememberDrakoFrames(anim, sample = sample)
        // Saat ekspresi berganti, bingkai lama tetap tampil sampai bingkai baru selesai dimuat
        val list = frames?.get(anim) ?: frames?.values?.firstOrNull()
        if (list == null) androidx.compose.foundation.layout.Box(modifier) else DrakoLoop(list, modifier, crop = if (bust < 1f) (DrakoFrames.crop(ctx, "${anim}_bust") ?: bustCrop(DrakoFrames.crop(ctx, anim), bust)) else DrakoFrames.crop(ctx, anim), sample = sample, still = !animate)
        return
    }
    val t: androidx.compose.runtime.State<Float> = if (animate) {
        val inf = rememberInfiniteTransition(label = "drako")
        inf.animateFloat(0f, 1f, infiniteRepeatable(tween(if (mood == DrakoMood.SLEEPY) 3600 else 2400, easing = LinearEasing), RepeatMode.Restart), label = "t")
    } else androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.2f) }
    Canvas(modifier.semantics { contentDescription = tr("Drako, maskot naga DRACK") }) { drawDrako(mood, t.value) }
}

private fun smooth01(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3 - 2 * k) }

private const val SPINE_N = 72

/**
 * Titik-titik tulang punggung (koordinat 0..100) dari pangkal leher ke ujung ekor.
 * Tiga bentuk dasar dicampur: tegak meliuk (melayang), melingkar (tidur), dan mendatar (terbang).
 */
private fun spine(phase: Float, coil: Float, glide: Float): List<Offset> = List(SPINE_N) { i ->
    val s = i / (SPINE_N - 1f)
    val neck = smooth01(s / 0.18f)
    // Tegak: leher lurus ke bawah lalu badan meliuk huruf S
    val v = Offset(50f + 10f * sin(2f * PI.toFloat() * 1.05f * s - phase) * neck, 36f + s * 56f)
    // Mendatar: kepala di kanan, badan ekor melambai ke kiri
    val h = Offset(62f - s * 56f, 54f + 8f * sin(2f * PI.toFloat() * 1.2f * s - phase) * neck + s * 4f)
    // Melingkar: spiral pipih (seperti dilihat agak dari atas), kepala bersandar di kiri
    val th = PI.toFloat() - s * 2.25f * PI.toFloat()
    val r = 21f - 13f * s
    val c = Offset(55f + r * cos(th), 76f + 0.55f * r * sin(th))
    val a = lerpO(v, h, glide)
    lerpO(a, c, coil)
}

private fun lerpO(a: Offset, b: Offset, k: Float) = Offset(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k)

/** Tebal badan di titik s: leher sedang, dada paling tebal, meruncing ke ekor. */
private fun bodyR(s: Float): Float = when {
    s < 0.25f -> 6.6f + 2.4f * (s / 0.25f)
    else -> 9f - 7.4f * ((s - 0.25f) / 0.75f)
}

/**
 * Gambar Drako memenuhi kotak gambar. [t] 0..1 berulang menggerakkan liukan badan, kedip, dan kumis.
 * [coil] 0..1 = melingkar tidur, [glide] 0..1 = terbang mendatar. [stride] mempercepat liukan saat terbang.
 */
internal fun DrawScope.drawDrako(mood: DrakoMood, t: Float, stride: Float = 0f, zzz: Boolean = true, coil: Float = 0f, glide: Float = 0f) {
    val u = minOf(size.width, size.height) / 100f
    val ox = (size.width - 100f * u) / 2f
    val oy = (size.height - 100f * u) / 2f
    val wave = sin(t * 2f * PI.toFloat())
    val hop = if (mood == DrakoMood.CHEER) -maxOf(0f, sin(t * 4f * PI.toFloat())) * 5f else 0f
    val float = (1f - coil) * wave * 1.4f
    fun o(p: Offset) = Offset(ox + p.x * u, oy + (p.y + hop + float) * u)
    fun o(x: Float, y: Float) = o(Offset(x, y))
    fun sz(w: Float, h: Float) = Size(w * u, h * u)
    val blink = if (mood == DrakoMood.SLEEPY) 0f else { val d = abs(t - 0.62f); if (d < 0.03f) d / 0.03f else 1f }
    val phase = t * 2f * PI.toFloat() * (1f + abs(stride) * 0.6f)

    // Bola bercahaya dari kiri atas (dasar semua bentuk bulat)
    fun ball(base: Color, c: Offset, r: Float, spec: Float = 0f) {
        drawCircle(Brush.radialGradient(0f to lerp(base, Color.White, 0.28f), 0.5f to base, 1f to lerp(base, Color.Black, 0.35f),
            center = Offset(c.x - r * 0.35f, c.y - r * 0.4f), radius = r * 1.35f), r, c)
        if (spec > 0f) drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = spec), Color.White.copy(alpha = 0f)), center = Offset(c.x - r * 0.35f, c.y - r * 0.45f), radius = r * 0.45f), r, c)
    }
    fun oval(base: Color, tl: Offset, s: Size, spec: Float = 0.4f) {
        drawOval(Brush.radialGradient(0f to lerp(base, Color.White, 0.3f), 0.5f to base, 1f to lerp(base, Color.Black, 0.35f),
            center = Offset(tl.x + s.width * 0.38f, tl.y + s.height * 0.3f), radius = maxOf(s.width, s.height) * 0.85f), tl, s)
        if (spec > 0f) drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = spec), Color.White.copy(alpha = 0f)), center = Offset(tl.x + s.width * 0.32f, tl.y + s.height * 0.22f), radius = minOf(s.width, s.height) * 0.3f), tl, s)
    }

    val pts = spine(phase, coil, glide)
    val n = pts.size
    fun dir(i: Int): Offset { val a = pts[(i - 1).coerceAtLeast(0)]; val b = pts[(i + 1).coerceAtMost(n - 1)]; val l = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(0.001f); return Offset((b.x - a.x) / l, (b.y - a.y) / l) }
    fun nrm(i: Int): Offset { val d = dir(i); return Offset(-d.y, d.x) }
    // Sisi perut: saat tegak di tengah (terlihat dari depan), saat terbang di bawah
    val bellySide = 0.08f + 0.4f * glide + 0.25f * coil

    // Bayangan di lantai
    val floorY = oy + 97f * u
    val sw = (34f + 20f * maxOf(coil, glide)) * (1f + hop / 25f)
    drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent), center = Offset(ox + 50f * u, floorY), radius = sw / 2f * u), Offset(ox + (50f - sw / 2f) * u, floorY - 3f * u), sz(sw, 6f))

    // Sirip punggung di belakang badan, hanya ujungnya yang terlihat
    for (i in 6 until n - 6 step 4) {
        val s = i / (n - 1f); val p = pts[i]; val nn = nrm(i); val d = dir(i)
        val side = 1f
        val r = bodyR(s)
        val base1 = p - d * (r * 0.5f); val base2 = p + d * (r * 0.5f)
        val tip = p + nn * (side * (r + 3.2f)) - d * 1.2f
        drawPath(Path().apply { val a = o(base1); val b = o(tip); val c = o(base2); moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() },
            Brush.linearGradient(listOf(DrakoShade, DrakoBody), o(p), o(tip)))
    }

    // Sirip ekor: jumbai seperti api di ujung ekor
    run {
        val p = pts[n - 1]; val d = dir(n - 1); val nn = nrm(n - 1)
        for (k in -2..2) {
            val ang = k * 0.38f + sin(phase + k) * 0.08f
            val dirK = Offset(d.x * cos(ang) - d.y * sin(ang), d.x * sin(ang) + d.y * cos(ang))
            val len = 9f - abs(k) * 1.4f
            val tip = p + dirK * len
            val side = nn * 1.8f
            val path = Path().apply {
                val a = o(p + side); val b = o(p - side); val c = o(tip); val m = o(p + dirK * (len * 0.55f) + nn * (k * 0.8f))
                moveTo(a.x, a.y); quadraticBezierTo(m.x, m.y, c.x, c.y); quadraticBezierTo(m.x, m.y, b.x, b.y); close()
            }
            drawPath(path, Brush.linearGradient(listOf(DrakoBody, DrakoLight), o(p), o(tip)))
        }
    }

    // Kaki belakang (di balik badan) lalu badan dari ekor ke leher, bola demi bola: sisi terang
    // tiap bola bertumpuk seperti sisik
    fun legs(at: Float, front: Boolean) {
        val i = (at * (n - 1)).toInt(); val p = pts[i]; val nn = nrm(i); val r = bodyR(at)
        val down = Offset(0f, 1f)
        val sides = if (glide > 0.5f) listOf(0f) else listOf(-1f, 1f)
        for (sd in sides) {
            val hip = if (sd == 0f) p + down * (r * 0.6f) else p + nn * (sd * r * 0.85f)
            val foot = hip + down * 4f + (if (sd == 0f) Offset(0f, 0f) else nn * (sd * 1.6f))
            drawLine(lerp(DrakoBody, DrakoShade, 0.35f), o(hip), o(foot), strokeWidth = 5f * u, cap = StrokeCap.Round)
            ball(lerp(DrakoBody, DrakoShade, 0.15f), o(foot), 3f * u, spec = 0.3f)
            for (k in -1..1) drawCircle(Color(0xFFF4E6C8), 0.75f * u, o(foot + Offset(k * 1.6f, 2.4f)))
        }
        if (!front) return
    }
    if (mood != DrakoMood.SHY || coil > 0.5f) legs(0.62f, false)
    for (i in n - 1 downTo 0) {
        val s = i / (n - 1f)
        ball(DrakoBody, o(pts[i]), bodyR(s) * u)
    }
    // Perut krem bergaris, di sisi depan badan
    for (i in n * 8 / 10 downTo 0) {
        val s = i / (n - 1f); val r = bodyR(s)
        val c = pts[i] + nrm(i) * (-bellySide * r) * (if (glide > 0.5f) 1f else 1f)
        val br = r * (0.58f - 0.2f * s)
        drawCircle(Brush.radialGradient(listOf(lerp(DrakoBelly, Color.White, 0.25f), DrakoBelly, lerp(DrakoBelly, DrakoBellyLine, 0.7f)), center = o(c) - Offset(br * 0.3f * u, br * 0.3f * u), radius = br * 1.4f * u), br * u, o(c))
    }
    for (i in 2 until n * 8 / 10 step 3) {
        val s = i / (n - 1f); val r = bodyR(s)
        val c = pts[i] + nrm(i) * (-bellySide * r)
        val br = r * (0.58f - 0.2f * s)
        val nn = nrm(i)
        drawLine(DrakoBellyLine.copy(alpha = 0.8f), o(c - nn * (br * 0.85f)), o(c + nn * (br * 0.85f)), strokeWidth = 0.45f * u, cap = StrokeCap.Round)
    }
    // Sisik: lengkung kecil di sisi punggung
    for (i in 4 until n - 4 step 3) {
        val s = i / (n - 1f); val r = bodyR(s); val nn = nrm(i)
        for (k in listOf(0.55f, 0.85f)) {
            val c = pts[i] + nn * (k * r)
            drawArc(DrakoShade.copy(alpha = 0.45f), 20f, 140f, false, o(c) - Offset(1.3f * u, 1.1f * u), sz(2.6f, 2.2f), style = Stroke(width = 0.35f * u))
        }
    }
    legs(0.2f, true)

    // Kepala, tegak di atas pangkal leher
    val neck0 = pts[0]
    val hc = Offset(neck0.x + (if (coil > 0.5f) -3f else 0f), neck0.y - 11f + coil * 3f)
    val tilt = coil * -12f
    rotate(tilt, o(hc)) {
        // Tanduk rusa emas bercabang
        for (sd in listOf(-1f, 1f)) {
            val root = hc + Offset(sd * 6f, -8f)
            val mid = hc + Offset(sd * 9f, -16f)
            val top = hc + Offset(sd * 8f, -24f)
            val branch = hc + Offset(sd * 15f, -19f)
            val hornBrush = Brush.linearGradient(listOf(lerp(DrakoHorn, Color.White, 0.35f), DrakoHorn, DrakoHornDark), o(top), o(root))
            val main = Path().apply { val a = o(root); val m = o(mid); val b = o(top); moveTo(a.x, a.y); quadraticBezierTo(m.x, m.y, b.x, b.y) }
            drawPath(main, hornBrush, style = Stroke(width = 3.2f * u, cap = StrokeCap.Round))
            drawLine(hornBrush, o(hc + Offset(sd * 8.6f, -15f)), o(branch), strokeWidth = 2.3f * u, cap = StrokeCap.Round)
        }
        // Surai: jumbai runcing mengelilingi kepala
        // Jumbai lembut melengkung ke belakang seperti nyala api, lebih panjang di samping
        for (k in 0..8) {
            val deg = -195f + k * 26.25f
            val ang = deg * PI.toFloat() / 180f
            val dirK = Offset(cos(ang), sin(ang))
            val sideness = abs(dirK.x)
            val len = 4.5f + 4.5f * sideness
            val base = hc + Offset(dirK.x * 12f, dirK.y * 9.5f)
            val tip = base + Offset(dirK.x * len, dirK.y * len * 0.8f + 2.2f * sideness) + Offset(0f, sin(phase + k) * 0.5f)
            val perp = Offset(-dirK.y, dirK.x) * 3.6f
            val bend = base + (tip - base) * 0.55f + perp * 0.35f
            drawPath(Path().apply { val a = o(base + perp); val b = o(tip); val c = o(base - perp); val m = o(bend)
                moveTo(a.x, a.y); quadraticBezierTo(m.x, m.y, b.x, b.y); quadraticBezierTo(m.x, m.y, c.x, c.y); close() },
                Brush.linearGradient(listOf(DrakoShade, DrakoBody, DrakoLight), o(base), o(tip)))
        }
        // Telinga
        for (sd in listOf(-1f, 1f)) {
            val e = Path().apply {
                val a = o(hc + Offset(sd * 11f, -4f)); val b = o(hc + Offset(sd * 20f, -9f)); val c = o(hc + Offset(sd * 13f, 1f)); val m = o(hc + Offset(sd * 17f, -1f))
                moveTo(a.x, a.y); lineTo(b.x, b.y); quadraticBezierTo(m.x, m.y, c.x, c.y); close()
            }
            drawPath(e, Brush.linearGradient(listOf(DrakoBody, DrakoLight), o(hc + Offset(sd * 11f, 0f)), o(hc + Offset(sd * 20f, -9f))))
        }
        // Kepala bulat lebar
        oval(DrakoBody, o(hc.x - 14f, hc.y - 11f), sz(28f, 23f), spec = 0.45f)
        // Jambul kecil di dahi
        for (k in -1..1) ball(lerp(DrakoBody, DrakoShade, 0.25f), o(hc + Offset(k * 3.2f, -10.5f + abs(k) * 0.8f)), (1.9f - abs(k) * 0.3f) * u)
        // Moncong menonjol
        drawOval(Brush.radialGradient(listOf(DrakoShade.copy(alpha = 0.45f), Color.Transparent), center = o(hc + Offset(0f, 9f)), radius = 9f * u), o(hc.x - 9f, hc.y + 4f), sz(18f, 9f))
        oval(DrakoSnout, o(hc.x - 8.5f, hc.y + 0.5f), sz(17f, 11f), spec = 0.5f)
        for (sd in listOf(-1f, 1f)) {
            drawOval(DrakoShade, o(hc.x + sd * 3.2f - 1.3f, hc.y + 2.6f), sz(2.6f, 1.7f))
        }
        // Kumis panjang yang bergoyang
        for (sd in listOf(-1f, 1f)) {
            val sway = sin(phase * 1.3f + sd) * 2f
            val p = Path().apply {
                val a = o(hc + Offset(sd * 7.5f, 5f)); val b = o(hc + Offset(sd * 20f, 1f + sway)); val c = o(hc + Offset(sd * 27f, 9f + sway * 1.5f)); val d = o(hc + Offset(sd * 31f, 6f + sway))
                moveTo(a.x, a.y); cubicTo(b.x, b.y, c.x, c.y, d.x, d.y)
            }
            drawPath(p, Brush.linearGradient(listOf(DrakoBody, DrakoLight), o(hc), o(hc + Offset(sd * 31f, 6f))), style = Stroke(width = 0.9f * u, cap = StrokeCap.Round))
        }

        // Mata besar berkilau dengan alis
        for (sd in listOf(-1f, 1f)) {
            val c = hc + Offset(sd * 6.8f, -2.5f)
            when {
                mood == DrakoMood.SLEEPY || coil > 0.6f -> drawArc(DrakoInk, 15f, 150f, false, o(c.x - 3.6f, c.y - 1.5f), sz(7.2f, 4f), style = Stroke(width = 1.1f * u, cap = StrokeCap.Round))
                else -> {
                    val h = 9.4f * blink.coerceAtLeast(0.1f)
                    drawOval(Color.White, o(c.x - 4.3f, c.y - h / 2f), sz(8.6f, h))
                    if (blink > 0.4f) {
                        val ic = c + Offset(sd * -0.4f, 0.4f)
                        drawCircle(Brush.radialGradient(listOf(DrakoIrisRim, DrakoIris, DrakoInk), center = o(ic + Offset(0f, 1.2f)), radius = 4f * u), 3.6f * u, o(ic))
                        drawCircle(DrakoInk, 1.8f * u, o(ic))
                        drawCircle(Color.White, 1.25f * u, o(ic + Offset(1.2f, -1.3f)))
                        drawCircle(Color.White.copy(alpha = 0.8f), 0.6f * u, o(ic + Offset(-1.3f, 1.4f)))
                    }
                    // Kelopak atas
                    drawArc(DrakoShade, 200f, 140f, false, o(c.x - 4.6f, c.y - h / 2f - 0.4f), sz(9.2f, 5f), style = Stroke(width = 0.9f * u, cap = StrokeCap.Round))
                }
            }
            // Alis
            drawArc(DrakoShade, 215f, 110f, false, o(c.x - 4.5f + sd * 0.6f, c.y - 8.2f), sz(9f, 5f), style = Stroke(width = 1.3f * u, cap = StrokeCap.Round))
        }

        // Mulut di bawah moncong
        val m = hc + Offset(0f, 8.6f)
        when (mood) {
            DrakoMood.CHEER -> {
                val mouth = Path().apply { val a = o(m + Offset(-4.5f, -0.6f)); val b = o(m + Offset(0f, 5.5f)); val c = o(m + Offset(4.5f, -0.6f)); moveTo(a.x, a.y); quadraticBezierTo(b.x, b.y, c.x, c.y); close() }
                drawPath(mouth, DrakoInk)
                drawOval(Color(0xFFF59AA0), o(m.x - 2f, m.y + 1.3f), sz(4f, 2.2f))
                for (sd in listOf(-1f, 1f)) drawCircle(Color.White, 0.7f * u, o(m + Offset(sd * 2.6f, 0f)))
            }
            DrakoMood.SLEEPY -> drawCircle(DrakoInk, 0.9f * u, o(m + Offset(0f, 0.5f)))
            else -> drawArc(DrakoInk, 15f, 150f, false, o(m.x - 4f, m.y - 1.8f), sz(8f, 3.6f), style = Stroke(width = 0.9f * u, cap = StrokeCap.Round))
        }

        // Malu: kedua kaki depan menutup mata
        if (mood == DrakoMood.SHY && coil < 0.5f) for (sd in listOf(-1f, 1f)) {
            val shoulder = pts[(0.2f * (n - 1)).toInt()] + Offset(sd * 5f, 0f)
            val paw = hc + Offset(sd * 6.8f, -2.2f + wave * 0.3f)
            drawLine(lerp(DrakoBody, DrakoShade, 0.3f), o(shoulder), o(paw), strokeWidth = 3.8f * u, cap = StrokeCap.Round)
            ball(lerp(DrakoBody, DrakoShade, 0.15f), o(paw), 4.6f * u, spec = 0.4f)
            for (k in -1..1) drawCircle(Color(0xFFF4E6C8), 0.7f * u, o(paw + Offset(k * 1.8f, -3.6f)))
        }
    }

    // Zzz saat tidur
    if (zzz && (mood == DrakoMood.SLEEPY || coil > 0.6f)) {
        val zy = (t * 3f) % 1f
        for (k in 0..1) {
            val ph = (zy + k * 0.5f) % 1f
            val zs = (3.5f + 2f * ph) * u
            val z0 = o(hc + Offset(12f + ph * 6f, -14f - ph * 12f))
            drawPath(Path().apply { moveTo(z0.x, z0.y); lineTo(z0.x + zs, z0.y); lineTo(z0.x, z0.y + zs); lineTo(z0.x + zs, z0.y + zs) },
                DrakoInk.copy(alpha = 0.75f * (1f - ph)), style = Stroke(width = 0.9f * u, cap = StrokeCap.Round))
        }
    }
}

/** Fase siklus Drako di lembar streak, untuk pengujian dan pratinjau. */
internal data class DrakoPose(val x: Float, val lying: Float, val mood: DrakoMood, val stride: Float, val faceLeft: Boolean, val glide: Float = 0f)

internal const val DRAKO_CYCLE_MS = 14000

/**
 * Siklus 14 detik: tidur melingkar, bangun dan melayang tegak, bersorak, terbang meliuk ke kanan lalu ke kiri,
 * kembali ke tengah, berkedip, mengantuk, lalu melingkar tidur lagi. [sec] = detik dalam siklus.
 * [x] 0..1 = posisi di panggung, [lying] = seberapa melingkar, [glide] = seberapa mendatar.
 */
internal fun drakoPose(sec: Float): DrakoPose {
    fun seg(a: Float, b: Float) = smooth01((sec - a) / (b - a))
    val walking = sec in 6f..11f
    val stride = if (walking) 1f else 0f
    val x = when {
        sec < 6f -> 0.5f
        sec < 7.5f -> 0.5f + 0.35f * seg(6f, 7.5f)
        sec < 10f -> 0.85f - 0.7f * seg(7.5f, 10f)
        sec < 11f -> 0.15f + 0.35f * seg(10f, 11f)
        else -> 0.5f
    }
    val lying = when {
        sec < 4f -> 1f
        sec < 5f -> 1f - seg(4f, 5f)
        sec < 13f -> 0f
        else -> seg(13f, 14f)
    }
    val glide = when {
        sec < 6f -> 0f
        sec < 6.5f -> seg(6f, 6.5f)
        sec < 10.6f -> 1f
        sec < 11.1f -> 1f - seg(10.6f, 11.1f)
        else -> 0f
    }
    val mood = when {
        sec < 4.6f -> DrakoMood.SLEEPY
        sec < 6f -> DrakoMood.CHEER
        sec < 12.2f -> DrakoMood.IDLE
        else -> DrakoMood.SLEEPY
    }
    return DrakoPose(x, lying, mood, stride, faceLeft = sec in 7.5f..10f, glide = glide)
}

/** Panggung kecil tempat Drako hidup: tidur melingkar, bangun, dan terbang mondar-mandir. */
@Composable
fun DrakoStroll(modifier: Modifier = Modifier, drakoSize: androidx.compose.ui.unit.Dp = 88.dp, fixedSec: Float? = null) {
    val calm = rememberReduceMotion()
    // Waktu dibaca di fase gambar: Drako berjalan tanpa recomposition per frame
    val msState: androidx.compose.runtime.State<Float> = if (fixedSec != null || calm) androidx.compose.runtime.remember(fixedSec) { androidx.compose.runtime.mutableFloatStateOf((fixedSec ?: 2f) * 1000f) } else {
        val inf = rememberInfiniteTransition(label = "stroll")
        inf.animateFloat(0f, DRAKO_CYCLE_MS.toFloat(), infiniteRepeatable(tween(DRAKO_CYCLE_MS, easing = LinearEasing), RepeatMode.Restart), label = "ms")
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val has3d = androidx.compose.runtime.remember { STROLL_ANIMS.all { DrakoFrames.has(ctx, it) } }
    if (has3d) {
        val frames = rememberDrakoFrames(*STROLL_ANIMS)
        if (frames == null) { androidx.compose.foundation.layout.Box(modifier); return }
        Canvas(modifier.semantics { contentDescription = tr("Drako, maskot naga DRACK") }) {
            val sec = msState.value / 1000f
            val pose = drakoPose(sec)
            val d = minOf(drakoSize.toPx(), size.height)
            val left = (size.width - d) * pose.x
            val (anim, f) = strollFrame(sec)
            val list = frames[anim] ?: return@Canvas
            inset(left, size.height - d, size.width - left - d, 0f) { drawDrakoFrame(list[if (anim == "wake") f.coerceIn(0, list.size - 1) else f % list.size], flip = pose.faceLeft) }
        }
        return
    }
    Canvas(modifier.semantics { contentDescription = tr("Drako, maskot naga DRACK") }) {
        val ms = msState.value
        val pose = drakoPose(ms / 1000f)
        val d = minOf(drakoSize.toPx(), size.height)
        val left = (size.width - d) * pose.x
        val top = size.height - d
        val t = (ms % 2400f) / 2400f
        inset(left, top, size.width - left - d, 0f) {
            val pivot = Offset(this.size.width / 2f, this.size.height / 2f)
            scale(if (pose.faceLeft) -1f else 1f, 1f, pivot) {
                drawDrako(pose.mood, t, pose.stride, zzz = true, coil = pose.lying, glide = pose.glide)
            }
        }
    }
}

private val STROLL_ANIMS = arrayOf("sleep", "wake", "cheer", "fly", "idle")

/** Animasi dan nomor bingkai mentah pada detik [sec] siklus (versi render 3D); pemanggil memutar ulang (modulo) kecuali "wake". */
internal fun strollFrame(sec: Float): Pair<String, Int> {
    val fps = DrakoFrames.FPS
    fun loopF(start: Float) = ((sec - start) * fps).toInt().coerceAtLeast(0)
    return when {
        sec < 4f -> "sleep" to loopF(0f)
        sec < 5f -> "wake" to loopF(4f)
        sec < 6f -> "cheer" to loopF(5f)
        sec < 11f -> "fly" to loopF(6f)
        sec < 12.2f -> "idle" to loopF(11f)
        sec < 13.2f -> "wake" to (fps - 1 - loopF(12.2f)).coerceAtLeast(0)
        else -> "sleep" to loopF(13.2f)
    }
}
