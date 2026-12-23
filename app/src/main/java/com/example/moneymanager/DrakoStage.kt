package com.example.moneymanager

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.sin

/**
 * Drako tumbuh bersama streak: mulai dari telur di hari ke-0, retak, menetas jadi bayi,
 * lalu naga muda (Drako biasa), dan naga besar. Streak putus berarti kembali ke telur.
 */
enum class DrakoStage(val fromDays: Int, val anim: String?, val label: String, val sizeFrac: Float) {
    EGG(0, "egg", "Telur naga", 0.55f),
    CRACK(1, "egg_crack", "Telur mulai retak", 0.58f),
    BABY(3, "baby", "Bayi naga", 0.72f),
    YOUNG(7, null, "Drako muda", 1f),
    ADULT(30, "adult", "Naga dewasa", 1f);

    val next: DrakoStage? get() = entries.getOrNull(ordinal + 1)
}

fun drakoStage(days: Int): DrakoStage = DrakoStage.entries.last { days >= it.fromDays }

/** Tahap baru dicapai tepat hari ini (streak naik dari days-1 ke days)? */
fun stageUpToday(days: Int): DrakoStage? =
    if (days > 0 && drakoStage(days) != drakoStage(days - 1)) drakoStage(days) else null

/** Hari tersisa menuju tahap berikutnya, atau null di tahap terakhir. */
fun daysToNextStage(days: Int): Int? = drakoStage(days).next?.let { it.fromDays - days }

/** Kemajuan 0..1 di dalam tahap saat ini. */
fun stageProgress(days: Int): Float {
    val s = drakoStage(days); val n = s.next ?: return 1f
    return ((days - s.fromDays).toFloat() / (n.fromDays - s.fromDays)).coerceIn(0f, 1f)
}

internal fun stageUpMessage(s: DrakoStage): String = when (s) {
    DrakoStage.CRACK -> tr("Telurnya mulai retak. Ada yang bergerak di dalam!")
    DrakoStage.BABY -> tr("Telurnya menetas! Kenalkan, bayi Drako.")
    DrakoStage.YOUNG -> tr("Bayi Drako tumbuh jadi naga muda.")
    DrakoStage.ADULT -> tr("Drako sudah jadi naga dewasa yang gagah!")
    DrakoStage.EGG -> ""
}

/**
 * Maskot sesuai tahap. Ukuran tampil mengikuti tahap (telur kecil, naga dewasa penuh) supaya terasa tumbuh.
 * [hatch] memutar animasi menetas sekali sebelum bayi bergerak biasa.
 */
@Composable
fun DrakoStageMascot(stage: DrakoStage, modifier: Modifier = Modifier, cheer: Boolean = false, hatch: Boolean = false, sample: Int = 1, bust: Boolean = false, still: Boolean = false) {
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        // Mode "bust" (lencana kecil): naga hanya kepala-dada dan mengisi kotak; telur dan bayi tetap utuh
        val inner = Modifier.fillMaxWidth().fillMaxHeight(if (bust) 1f else stage.sizeFrac)
        when (stage) {
            DrakoStage.YOUNG -> DrakoMascot(if (cheer) DrakoMood.CHEER else DrakoMood.IDLE, inner, animate = !still && !rememberReduceMotion(), sample = sample, bust = if (bust) 0.36f else 1f)
            else -> StageFrames(stage, inner, hatch && stage == DrakoStage.BABY, sample, if (bust && stage != DrakoStage.EGG && stage != DrakoStage.CRACK) 0.36f else 1f, still)
        }
    }
}

@Composable
private fun StageFrames(stage: DrakoStage, modifier: Modifier, hatch: Boolean, sample: Int = 1, bust: Float = 1f, still: Boolean = false) {
    val ctx = LocalContext.current
    val anim = stage.anim!!
    val has3d = remember(anim) { DrakoFrames.has(ctx, anim) }
    if (!has3d) { StageFallback(stage, modifier, sample, bust); return }
    val hasHatch = remember { hatch && DrakoFrames.has(ctx, "hatch") }
    val frames = if (hasHatch) rememberDrakoFrames("hatch", anim, sample = sample) else rememberDrakoFrames(anim, sample = sample)
    val loop = frames?.get(anim)
    if (frames == null || loop == null) { Box(modifier); return }
    // Semua bingkai gagal di-decode (mis. memori habis): gambar vektornya, jangan dibiarkan kosong
    if (loop.isEmpty()) { StageFallback(stage, modifier, sample, bust); return }
    val once = frames["hatch"]
    // Animasi menetas memakai kotak potong bayi, supaya bingkai terakhirnya pas di posisi bayi (tutup telur terbang keluar kotak)
    if (once != null && !rememberReduceMotion()) {
        val idx = remember { Animatable(0f) }
        LaunchedEffect(Unit) { idx.animateTo(once.size.toFloat(), tween(once.size * 1000 / DrakoFrames.FPS, easing = LinearEasing)) }
        if (idx.value < once.size) {
            val i = idx.value.toInt().coerceIn(0, once.size - 1)
            Canvas(modifier.semantics { contentDescription = tr("Drako, maskot naga DRACK") }) { drawDrakoFrame(once[i], crop = DrakoFrames.crop(ctx, anim), sample = sample) }
            return
        }
    }
    // Bayi 3D sudah ringkas, jadi tetap utuh; naga dewasa dipotong kepala-dada
    DrakoLoop(loop, modifier, crop = if (stage == DrakoStage.ADULT && bust < 1f) (DrakoFrames.crop(ctx, "${anim}_bust") ?: bustCrop(DrakoFrames.crop(ctx, anim), bust)) else DrakoFrames.crop(ctx, anim), sample = sample, still = still)
}

/** Cadangan vektor bila render 3D tahap ini belum ada. */
@Composable
private fun StageFallback(stage: DrakoStage, modifier: Modifier, sample: Int = 1, bust: Float = 1f) {
    when (stage) {
        DrakoStage.EGG, DrakoStage.CRACK -> {
            val t: androidx.compose.runtime.State<Float> = if (rememberReduceMotion()) androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) } else {
                val inf = rememberInfiniteTransition(label = "egg")
                inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "t")
            }
            Canvas(modifier.semantics { contentDescription = tr(stage.label) }) { drawDragonEgg(t.value, stage == DrakoStage.CRACK) }
        }
        else -> DrakoMascot(DrakoMood.IDLE, modifier, sample = sample, bust = bust)
    }
}

private val EggRed = Color(0xFFC8382D)
private val EggDeep = Color(0xFF8E1F1A)
private val EggGold = Color(0xFFE9C46A)
private val EggGlow = Color(0xFFFFB347)

/** Telur naga merah bersisik emas; [cracked] menambah retakan bercahaya dan goyangan lebih kuat. */
internal fun DrawScope.drawDragonEgg(t: Float, cracked: Boolean) {
    val h = size.height * 0.96f
    val w = minOf(size.width, h * 0.78f)
    val cx = size.width / 2f; val bottom = size.height
    // Goyang sekali (atau dua kali bila retak) per putaran, diam di sisa waktu
    val wob = if (cracked) sin(t * 4 * PI).toFloat() * 7f * (if ((t * 2) % 1f < 0.35f) 1f else 0.2f)
              else sin(t * 2 * PI * 3).toFloat() * 5f * (if (t < 0.3f) sin(t / 0.3f * PI).toFloat() else 0f)
    rotate(wob, Offset(cx, bottom)) {
        val top = bottom - h
        val egg = Path().apply {
            moveTo(cx, top)
            cubicTo(cx + w * 0.62f, top + h * 0.02f, cx + w * 0.56f, bottom, cx, bottom)
            cubicTo(cx - w * 0.56f, bottom, cx - w * 0.62f, top + h * 0.02f, cx, top)
            close()
        }
        drawPath(egg, Brush.radialGradient(listOf(Color(0xFFE8624F), EggRed, EggDeep), Offset(cx - w * 0.15f, top + h * 0.35f), h * 0.75f))
        // Sisik emas berselang, dipotong mengikuti bentuk telur
        clipPath(egg) {
        val rows = 6
        for (r in 1 until rows) {
            val y = top + h * (0.16f + r * 0.13f)
            val half = w * 0.5f * sin(PI * ((y - top) / h).coerceIn(0.05f, 0.95f)).toFloat() * 0.92f
            val n = 5
            for (i in 0 until n) {
                val x = cx - half + (i + if (r % 2 == 0) 0.5f else 0f) * (2 * half / n)
                if (x < cx - half || x > cx + half) continue
                val s = w * 0.09f
                val sc = Path().apply { moveTo(x - s, y); quadraticTo(x, y + s * 1.3f, x + s, y) }
                drawPath(sc, EggGold.copy(alpha = 0.55f), style = Stroke(width = w * 0.022f, cap = StrokeCap.Round))
            }
        }
        }
        // Kilau
        drawOval(Color.White.copy(alpha = 0.28f), Offset(cx - w * 0.3f, top + h * 0.18f), Size(w * 0.16f, h * 0.22f))
        val breathe = 0.5f + 0.5f * sin(t * 2 * PI).toFloat()
        if (cracked) {
            val crack = Path().apply {
                moveTo(cx - w * 0.32f, top + h * 0.3f)
                lineTo(cx - w * 0.18f, top + h * 0.24f); lineTo(cx - w * 0.08f, top + h * 0.32f)
                lineTo(cx + w * 0.04f, top + h * 0.22f); lineTo(cx + w * 0.16f, top + h * 0.3f)
                lineTo(cx + w * 0.3f, top + h * 0.25f)
                moveTo(cx + w * 0.04f, top + h * 0.22f); lineTo(cx + w * 0.07f, top + h * 0.12f)
            }
            drawPath(crack, EggGlow.copy(alpha = 0.35f + 0.4f * breathe), style = Stroke(width = w * 0.07f, cap = StrokeCap.Round))
            drawPath(crack, Color(0xFFFFF1C9), style = Stroke(width = w * 0.022f, cap = StrokeCap.Round))
        } else {
            drawPath(egg, EggGlow.copy(alpha = 0.08f * breathe))
        }
    }
}
