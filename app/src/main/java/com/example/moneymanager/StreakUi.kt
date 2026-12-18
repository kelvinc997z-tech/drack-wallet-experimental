package com.example.moneymanager

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin

internal val FlameOuter = Color(0xFFFF7A1A)
internal val FlameInner = Color(0xFFFFC53D)
internal val FlameCore = Color(0xFFFFF1C7)
internal val IceBlue = Color(0xFF4FB3F0)
private val StreakGrey = Color(0xFFB9BEC7)

/**
 * Api streak (digambar sendiri): tiga lapis tetes api yang bergoyang. [lit] = false menggambar api abu-abu
 * (belum mencatat hari ini). [t] 0..1 berulang menggerakkan goyangannya.
 */
internal fun DrawScope.drawStreakFlame(t: Float, lit: Boolean = true) {
    val w = size.width; val h = size.height
    val sway = sin(t * 2f * PI.toFloat())
    fun drop(scale: Float, color: Brush, lean: Float) {
        val cx = w / 2f; val base = h * 0.97f
        val ww = w * 0.44f * scale; val hh = h * 0.9f * scale
        val tipX = cx + lean * w * 0.06f
        val p = Path().apply {
            moveTo(tipX, base - hh)
            cubicTo(cx + ww * 0.55f, base - hh * 0.62f, cx + ww * 1.05f, base - hh * 0.38f, cx + ww * 0.92f, base - hh * 0.22f)
            cubicTo(cx + ww * 0.85f, base + hh * 0.02f, cx - ww * 0.85f, base + hh * 0.02f, cx - ww * 0.92f, base - hh * 0.22f)
            cubicTo(cx - ww * 1.0f, base - hh * 0.42f, cx - ww * 0.62f, base - hh * 0.55f, cx - ww * 0.42f, base - hh * 0.68f)
            cubicTo(cx - ww * 0.3f, base - hh * 0.5f, cx - ww * 0.08f, base - hh * 0.62f, tipX, base - hh)
            close()
        }
        drawPath(p, color)
    }
    if (lit) {
        drop(1f, Brush.verticalGradient(listOf(FlameInner, FlameOuter), 0f, h), sway)
        drop(0.66f, Brush.verticalGradient(listOf(FlameCore, FlameInner), h * 0.3f, h), -sway * 0.8f)
        drop(0.34f, Brush.verticalGradient(listOf(Color.White, FlameCore), h * 0.6f, h), sway * 0.5f)
    } else {
        drop(1f, Brush.verticalGradient(listOf(StreakGrey.copy(alpha = 0.7f), StreakGrey), 0f, h), 0f)
        drop(0.5f, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.4f)), h * 0.4f, h), 0f)
    }
}

@Composable
fun StreakFlame(lit: Boolean, modifier: Modifier = Modifier) {
    val calm = rememberReduceMotion()
    // Nilai animasi dibaca di fase gambar: api bergerak tanpa recomposition per frame
    val t: androidx.compose.runtime.State<Float> = if (calm || !lit) androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.25f) } else {
        val inf = rememberInfiniteTransition(label = "flame")
        inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "t")
    }
    Canvas(modifier) { drawStreakFlame(t.value, lit) }
}

/** Status satu hari di kalender streak. */
enum class StreakDay { LOGGED, FROZEN, TODAY_PENDING, MISSED, FUTURE }

fun streakDayState(streak: Streak, d: LocalDate, today: LocalDate): StreakDay = when {
    d in streak.logged -> StreakDay.LOGGED
    d in streak.frozen -> StreakDay.FROZEN
    d == today -> StreakDay.TODAY_PENDING
    d.isAfter(today) -> StreakDay.FUTURE
    else -> StreakDay.MISSED
}

private val DAY_LABELS = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

/** Baris Senin sampai Minggu minggu ini: api untuk hari bercatat, es untuk hari yang dibekukan. */
@Composable
fun StreakWeekRow(streak: Streak, today: LocalDate = LocalDate.now(), modifier: Modifier = Modifier, ink: Color = appTextPrimary(), dim: Color = appTextDim(), todayFill: Float = 1f) {
    val monday = weekStart(today)
    Row(modifier.fillMaxWidth().testTag("streak_week"), horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in 0..6) {
            val d = monday.plusDays(i.toLong())
            val state = streakDayState(streak, d, today)
            val isToday = d == today
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr(DAY_LABELS[i]), color = if (isToday) ink else dim, fontSize = 12.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium)
                Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    when (state) {
                        StreakDay.LOGGED -> {
                            val k = if (isToday) todayFill else 1f
                            Box(Modifier.size(34.dp).graphicsLayer { scaleX = k; scaleY = k }.clip(CircleShape).background(Brush.verticalGradient(listOf(FlameInner, FlameOuter))), contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(14.dp)) {
                                    val p = Path().apply { moveTo(size.width * 0.12f, size.height * 0.55f); lineTo(size.width * 0.42f, size.height * 0.82f); lineTo(size.width * 0.9f, size.height * 0.2f) }
                                    drawPath(p, Color.White, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
                                }
                            }
                        }
                        StreakDay.FROZEN -> Box(Modifier.size(34.dp).clip(CircleShape).background(IceBlue), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(16.dp)) { drawSnowflake(Color.White) }
                        }
                        StreakDay.TODAY_PENDING -> Canvas(Modifier.size(34.dp)) {
                            drawCircle(FlameOuter, size.minDimension / 2f - 1.dp.toPx(), style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
                        }
                        StreakDay.MISSED -> Box(Modifier.size(34.dp).clip(CircleShape).background(dim.copy(alpha = 0.16f)))
                        StreakDay.FUTURE -> Box(Modifier.size(34.dp).clip(CircleShape).border(1.5.dp, dim.copy(alpha = 0.25f), CircleShape))
                    }
                }
            }
        }
    }
}

internal fun DrawScope.drawSnowflake(c: Color) {
    val r = size.minDimension / 2f
    for (k in 0 until 3) {
        val a = k * PI.toFloat() / 3f
        val d = Offset(kotlin.math.cos(a) * r, kotlin.math.sin(a) * r)
        drawLine(c, center - d, center + d, strokeWidth = r * 0.22f, cap = StrokeCap.Round)
    }
}

/** Tonggak berikutnya di atas [days], atau null bila semua sudah lewat. */
fun nextMilestone(days: Int): Int? = STREAK_MILESTONES.firstOrNull { it > days }

/** Lembar streak: api besar, kalender minggu ini, pembeku, rekor, dan tonggak berikutnya. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreakSheet(streak: Streak, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetSurface) {
        StreakSheetContent(streak)
    }
}

@Composable
fun StreakSheetContent(streak: Streak, today: LocalDate = LocalDate.now()) {
    val ink = appTextPrimary(); val dim = appTextDim()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 28.dp).navigationBarsPadding().testTag("streak_sheet"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(streak.current.toString(), color = if (streak.current > 0) (if (LocalIsDark.current) FlameInner else Color(0xFFD9530A)) else dim, fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont())
                Text(tr("hari beruntun"), color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        streak.loggedToday -> tr("Hari ini sudah tercatat. Sampai besok!")
                        streak.current > 0 -> tr("Catat satu transaksi hari ini agar apinya tetap menyala.")
                        else -> tr("Catat satu transaksi untuk menyalakan api pertamamu.")
                    },
                    color = dim, fontSize = 14.sp, lineHeight = 19.sp
                )
            }
            StreakFlame(streak.loggedToday, Modifier.size(84.dp))
        }
        // Drako tumbuh bersama streak; di tahap naga muda ia hidup: tidur, bangun, jalan mondar-mandir
        val stage = drakoStage(streak.current)
        if (stage == DrakoStage.YOUNG) DrakoStroll(Modifier.fillMaxWidth().height(190.dp).testTag("streak_drako"), drakoSize = 190.dp)
        else DrakoStageMascot(stage, Modifier.fillMaxWidth().height(190.dp).testTag("streak_drako"))
        Spacer(Modifier.height(10.dp))
        StageCard(streak.current)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ink.copy(alpha = 0.05f)).padding(14.dp)) {
            StreakWeekRow(streak, today)
        }
        Spacer(Modifier.height(12.dp))
        // Pembeku
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(IceBlue.copy(alpha = 0.12f)).padding(14.dp).testTag("streak_freeze"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(IceBlue), contentAlignment = Alignment.Center) { Canvas(Modifier.size(20.dp)) { drawSnowflake(Color.White) } }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (streak.freezeLeft > 0) tr("Pembeku minggu ini siap") else tr("Pembeku minggu ini sudah terpakai"), color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(tr("Satu hari bolong per minggu (Senin sampai Minggu) dimaafkan otomatis, asal hari sebelumnya tercatat."), color = dim, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(tr("Rekor terbaik"), tr("{0} hari", streak.best), Modifier.weight(1f))
            val next = nextMilestone(streak.current)
            StatTile(tr("Tonggak berikutnya"), if (next != null) tr("{0} hari lagi", next - streak.current) else tr("Semua tercapai"), Modifier.weight(1f))
        }
    }
}

/** Tahap Drako saat ini dan berapa hari lagi menuju tahap berikutnya. */
@Composable
private fun StageCard(days: Int) {
    val ink = appTextPrimary(); val dim = appTextDim()
    val stage = drakoStage(days)
    val left = daysToNextStage(days)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ink.copy(alpha = 0.05f)).padding(14.dp).testTag("streak_stage")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr(stage.label), color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(
                when (stage.next) {
                    null -> tr("Tahap tertinggi")
                    DrakoStage.CRACK -> tr("Catat hari ini agar telurnya retak")
                    DrakoStage.BABY -> tr("Menetas dalam {0} hari", left ?: 0)
                    else -> tr("Tumbuh dalam {0} hari", left ?: 0)
                },
                color = dim, fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        val p = stageProgress(days)
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(ink.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(50)).background(FlameOuter))
        }
        Spacer(Modifier.height(6.dp))
        Text(tr("Streak putus, Drako kembali jadi telur."), color = dim, fontSize = 12.sp)
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    val ink = appTextPrimary()
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(ink.copy(alpha = 0.05f)).padding(14.dp)) {
        Text(label, color = appTextDim(), fontSize = 13.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
    }
}

private const val STREAK_PREFS = "drack_streak"
private const val KEY_CELEBRATED = "celebrated_day"

internal fun celebratedToday(c: Context, today: LocalDate = LocalDate.now()) =
    c.getSharedPreferences(STREAK_PREFS, Context.MODE_PRIVATE).getString(KEY_CELEBRATED, null) == today.toString()

internal fun markCelebrated(c: Context, today: LocalDate = LocalDate.now()) =
    c.getSharedPreferences(STREAK_PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CELEBRATED, today.toString()).apply()

/**
 * Pantau streak; saat transaksi pertama hari ini masuk (hari ini berubah dari belum ke sudah tercatat
 * selama aplikasi terbuka), tampilkan perayaan sekali per hari. Nilai pertama dari database hanya dicatat,
 * tidak dirayakan, supaya membuka aplikasi tidak memicu perayaan.
 */
@Composable
fun StreakCelebrationHost(vm: MainViewModel) {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf<Streak?>(null) }
    LaunchedEffect(Unit) {
        var prev: Boolean? = null
        vm.streakUpdates.collect { s ->
            if (prev == false && s.loggedToday && s.current > 0 && !celebratedToday(ctx)) { markCelebrated(ctx); show = s }
            prev = s.loggedToday
        }
    }
    show?.let { s -> StreakCelebration(s, onDone = { show = null }) }
}

/** Layar perayaan: api tumbuh, angka naik satu, Drako bersorak, dan hari ini terisi di kalender. */
@Composable
fun StreakCelebration(streak: Streak, onDone: () -> Unit, today: LocalDate = LocalDate.now(), progress: Float? = null) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        StreakCelebrationContent(streak, onDone, today, progress)
    }
}

@Composable
fun StreakCelebrationContent(streak: Streak, onDone: () -> Unit, today: LocalDate = LocalDate.now(), progress: Float? = null) {
    val calm = rememberReduceMotion()
    val anim = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { if (!calm) anim.animateTo(1f, tween(1600, easing = FastOutSlowInEasing)) }
    val p = progress ?: anim.value
    val bg = if (LocalIsDark.current) Color(0xFF17110D) else Color(0xFFFFF7EC)
    val ink = if (LocalIsDark.current) Color(0xFFF7F1EA) else Color(0xFF2A1C10)
    val dim = ink.copy(alpha = 0.65f)
    // Oranye lebih gelap di latar terang supaya angka besar tetap terbaca (>= 3:1)
    val numColor = if (LocalIsDark.current) FlameInner else Color(0xFFD9530A)
    fun seg(a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)
    val stageUp = stageUpToday(streak.current)
    val flameIn = seg(0f, 0.35f)
    val flameScale = if (flameIn < 1f) flameIn * 1.15f else 1.15f - 0.15f * seg(0.35f, 0.5f)
    val countUp = seg(0.4f, 0.6f)
    val shown = if (countUp < 0.5f) streak.current - 1 else streak.current
    val numY = if (countUp in 0.01f..0.99f) (if (countUp < 0.5f) -countUp * 2f else (1f - countUp) * 2f) else 0f
    // Lingkaran hari ini membesar sedikit melewati ukurannya lalu kembali
    val dayFill = seg(0.6f, 0.8f).let { k -> k + sin(k * PI.toFloat()) * 0.25f }
    val textIn = seg(0.7f, 1f)
    Column(
        Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding().padding(24.dp).testTag("streak_celebration")
            .semantics { contentDescription = tr("{0} hari beruntun", streak.current) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            // Cahaya lembut di belakang api
            Box(Modifier.size(220.dp).graphicsLayer { alpha = flameIn * 0.9f }.clip(CircleShape).background(Brush.radialGradient(listOf(FlameInner.copy(alpha = 0.45f), Color.Transparent))))
            StreakFlame(true, Modifier.size(150.dp).graphicsLayer { scaleX = flameScale; scaleY = flameScale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) })
            DrakoStageMascot(drakoStage(streak.current), cheer = true, hatch = stageUp == DrakoStage.BABY, modifier = Modifier.size(170.dp).align(Alignment.BottomEnd).offset(x = 40.dp, y = 20.dp).graphicsLayer { alpha = seg(0.2f, 0.45f); translationX = (1f - seg(0.2f, 0.45f)) * 60.dp.toPx() })
        }
        Text(
            maxOf(shown, 0).toString(),
            color = numColor, fontSize = 88.sp, lineHeight = 92.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont(),
            modifier = Modifier.graphicsLayer { translationY = numY * 28.dp.toPx(); alpha = 1f - kotlin.math.abs(numY) * 0.8f }.testTag("streak_celebration_count")
        )
        Text(tr("hari beruntun!"), color = ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ink.copy(alpha = 0.06f)).padding(14.dp)) {
            StreakWeekRow(streak, today, ink = ink, dim = dim, todayFill = dayFill)
        }
        Spacer(Modifier.height(18.dp))
        val milestone = streak.current in STREAK_MILESTONES
        val next = nextMilestone(streak.current)
        Text(
            when {
                stageUp != null -> stageUpMessage(stageUp)
                milestone -> tr("Tonggak {0} hari tercapai. Drako bangga sekali!", streak.current)
                streak.current == 1 -> tr("Api pertamamu menyala. Catat lagi besok supaya tetap menyala.")
                next != null -> tr("{0} hari lagi menuju tonggak {1} hari.", next - streak.current, next)
                else -> tr("Rangkaianmu luar biasa panjang. Pertahankan!")
            },
            color = dim, fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer { alpha = textIn }
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50)).background(FlameOuter).clickable(onClick = onDone).testTag("streak_celebration_done"),
            contentAlignment = Alignment.Center
        ) { Text(tr("Lanjut"), color = Color(0xFF2A1C10), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    }
}
