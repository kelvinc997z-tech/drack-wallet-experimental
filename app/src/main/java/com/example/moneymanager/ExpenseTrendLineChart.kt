package com.example.moneymanager

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Rupiah ringkas untuk label sumbu: Rp0, Rp450rb, Rp1,2jt, Rp1,5M. */
fun Long.rpShort(): String {
    // Mata uang tampilan selain rupiah: angka lengkap (singkatan jt/rb hanya untuk rupiah)
    if (DisplayCurrency.code != "IDR" && DisplayCurrency.rate != null) return rp()
    val v = abs(this).toDouble()
    val sign = if (this < 0) "-" else ""
    fun fmt(x: Double) = String.format(Locale.US, "%.1f", x).removeSuffix(".0").replace('.', ',')
    return sign + when {
        v >= 1_000_000_000 -> "Rp${fmt(v / 1_000_000_000)}M"
        v >= 1_000_000 -> "Rp${fmt(v / 1_000_000)}jt"
        v >= 1_000 -> "Rp${(v / 1_000).roundToInt()}rb"
        else -> "Rp${v.toLong()}"
    }
}

private val TrendViolet = Color(0xFFA78BFA)

/**
 * Tren Pengeluaran (7 / 14 / 30 hari) — redesign.
 *
 * Fungsi lama tetap ada: total, rata-rata per hari, hari puncak, sentuh/geser untuk detail
 * per hari, dan label tanggal. Tambahan:
 * - Pilihan rentang 7H / 14H / 30H, dengan perbandingan terhadap periode sebelumnya (7H & 14H).
 * - Statistik "hari tanpa belanja".
 * - Garis rata-rata, penanda puncak, titik "hari ini" yang berdenyut, label sumbu Y ringkas.
 * - Grafik tergambar dari kiri ke kanan saat muncul / rentang berganti.
 * - Tooltip melayang tepat di atas titik yang disentuh.
 */
@Composable
fun ExpenseTrendLineChart(
    trends: List<MainViewModel.DailyExpenseTrend>,
    modifier: Modifier = Modifier
) {
    if (trends.isEmpty()) return

    val ranges = remember(trends.size) { listOf(7, 14, 30).filter { it <= trends.size }.ifEmpty { listOf(trends.size) } }
    var range by rememberSaveable { mutableIntStateOf(30) }
    val activeRange = if (range in ranges) range else ranges.last()

    val window = remember(trends, activeRange) { trends.takeLast(activeRange) }
    val previous = remember(trends, activeRange) {
        if (trends.size >= activeRange * 2) trends.dropLast(activeRange).takeLast(activeRange) else emptyList()
    }
    val total = remember(window) { window.sumOf { it.amount } }
    val avgPerDay = remember(window) { if (window.isNotEmpty()) total / window.size else 0L }
    val peak = remember(window) { window.maxByOrNull { it.amount }?.takeIf { it.amount > 0 } }
    val zeroDays = remember(window) { window.count { it.amount == 0L } }
    val prevTotal = remember(previous) { previous.sumOf { it.amount } }
    val deltaPct: Float? = if (previous.isNotEmpty() && prevTotal > 0) (total - prevTotal) * 100f / prevTotal else null

    var selectedIndex by remember(activeRange) { mutableStateOf<Int?>(null) }
    val activeItem = selectedIndex?.let { window.getOrNull(it) }

    val reduceMotion = rememberReduceMotion()
    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(activeRange, trends) {
        if (!reduceMotion) {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    val pulse = rememberOneShot(millis = 1600, delayMs = 900)

    val textMeasurer = rememberTextMeasurer()
    val ink = Ink
    val dim = Dim
    val sky = Sky
    val surface = DialogSurface
    val hair = Hairline

    GlassCard(modifier = modifier.fillMaxWidth().testTag("expense_trend_line_chart")) {
        // Header
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(sky.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { AppIcon("📈", tint = sky, size = 18.dp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Tren Pengeluaran"), color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(tr("{0} hari terakhir", activeRange), color = dim, fontSize = 11.sp)
            }
            // Pilihan rentang
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(hair.copy(alpha = 0.06f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ranges.forEach { r ->
                    val on = r == activeRange
                    val bg by animateColorAsState(if (on) sky.copy(alpha = 0.22f) else Color.Transparent, tween(200), label = "rangeBg")
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .pressScale { range = r }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                            .testTag("trend_range_$r"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${r}H", color = if (on) ink else dim, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Angka utama + perbandingan
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedRp(value = total, hide = false, color = ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(8.dp))
            if (deltaPct != null) {
                val up = deltaPct > 0.5f
                val down = deltaPct < -0.5f
                val c = when { up -> Coral; down -> Mint; else -> dim }
                Row(
                    Modifier
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(if (up) "📈" else if (down) "📉" else "⇄", tint = c, size = 12.dp)
                    Spacer(Modifier.width(3.dp))
                    Text(
                        tr("{0}{1}% vs {2} hari sebelumnya", if (up) "+" else "", String.format(Locale.US, "%.0f", deltaPct), activeRange),
                        color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Statistik
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(hair.copy(alpha = 0.04f))
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrendStat(tr("Rata-rata/hari"), avgPerDay.rpShort(), sky, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(28.dp).background(hair.copy(alpha = 0.08f)))
            TrendStat(if (peak != null) tr("Puncak · {0}", peak.dayLabel) else tr("Puncak"), peak?.amount?.rpShort() ?: "-", Amber, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(28.dp).background(hair.copy(alpha = 0.08f)))
            TrendStat(tr("Tanpa belanja"), tr("{0} hari", zeroDays), Mint, Modifier.weight(1f))
        }

        Spacer(Modifier.height(14.dp))

        // Grafik
        val safeMax = max(window.maxOfOrNull { it.amount } ?: 0L, 100_000L).toFloat() * 1.12f
        Box(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .pointerInput(window) {
                    detectTapGestures { pos ->
                        val plotW = size.width - 44.dp.toPx()
                        val idx = ((pos.x / plotW) * (window.size - 1)).roundToInt().coerceIn(0, window.size - 1)
                        selectedIndex = if (selectedIndex == idx) null else idx
                    }
                }
                .pointerInput(window) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val plotW = size.width - 44.dp.toPx()
                        selectedIndex = ((change.position.x / plotW) * (window.size - 1)).roundToInt().coerceIn(0, window.size - 1)
                    }
                }
                .testTag("trend_chart_canvas")
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val n = window.size
                if (n < 2) return@Canvas
                val axisW = 44.dp.toPx()
                val topPad = 30.dp.toPx()
                val w = size.width - axisW
                val h = size.height
                val plotH = h - topPad
                fun yOf(v: Float) = topPad + plotH - (v / safeMax).coerceIn(0f, 1f) * plotH
                val stepX = w / (n - 1)

                // Kisi & label sumbu Y
                val labelStyle = TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = dim, fontSize = 9.sp)
                listOf(0f, 0.5f, 1f).forEach { f ->
                    val v = safeMax / 1.12f * f
                    val y = yOf(v)
                    drawLine(hair.copy(alpha = if (f == 0f) 0.14f else 0.07f), Offset(0f, y), Offset(w, y), 1f,
                        pathEffect = if (f == 0f) null else PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
                    val t = textMeasurer.measure(v.toLong().rpShort(), labelStyle)
                    drawText(t, topLeft = Offset(w + 6.dp.toPx(), y - t.size.height / 2f))
                }

                val pts = window.mapIndexed { i, d -> Offset(i * stepX, yOf(d.amount.toFloat())) }
                val curve = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 0 until n - 1) {
                        val p0 = pts[maxOf(i - 1, 0)]; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts[minOf(i + 2, n - 1)]
                        val baseY = topPad + plotH
                        cubicTo(
                            p1.x + (p2.x - p0.x) / 6f, (p1.y + (p2.y - p0.y) / 6f).coerceAtMost(baseY),
                            p2.x - (p3.x - p1.x) / 6f, (p2.y - (p3.y - p1.y) / 6f).coerceAtMost(baseY),
                            p2.x, p2.y
                        )
                    }
                }
                val area = Path().apply {
                    addPath(curve)
                    lineTo(pts.last().x, topPad + plotH)
                    lineTo(0f, topPad + plotH)
                    close()
                }

                clipRect(right = w * reveal.value + 2f) {
                    drawPath(area, Brush.verticalGradient(listOf(sky.copy(alpha = 0.30f), TrendViolet.copy(alpha = 0.10f), Color.Transparent), startY = topPad, endY = h))
                    // Cahaya lembut di bawah garis
                    drawPath(curve, sky.copy(alpha = 0.18f), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(curve, Brush.horizontalGradient(listOf(sky, TrendViolet), startX = 0f, endX = w), style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }

                // Garis rata-rata
                if (avgPerDay > 0) {
                    val ay = yOf(avgPerDay.toFloat())
                    drawLine(Amber.copy(alpha = 0.55f), Offset(0f, ay), Offset(w * reveal.value, ay), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    val t = textMeasurer.measure("rata-rata", TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = NavInk.legible(Amber), fontSize = 9.sp, fontWeight = FontWeight.Bold))
                    if (reveal.value > 0.95f) drawText(t, topLeft = Offset(4.dp.toPx(), ay - t.size.height - 2.dp.toPx()))
                }

                // Penanda puncak
                val peakIdx = window.indexOfFirst { it === peak }
                if (peakIdx >= 0 && pts[peakIdx].x <= w * reveal.value) {
                    val p = pts[peakIdx]
                    drawCircle(Amber.copy(alpha = 0.25f), 7.dp.toPx(), p)
                    drawCircle(Amber, 3.5.dp.toPx(), p)
                }

                // Titik "hari ini" berdenyut
                if (reveal.value >= 1f) {
                    val p = pts.last()
                    drawCircle(sky.copy(alpha = 0.35f * (1f - pulse)), 5.dp.toPx() + 10.dp.toPx() * pulse, p)
                    drawCircle(surface, 5.dp.toPx(), p)
                    drawCircle(sky, 3.5.dp.toPx(), p)
                }

                // Penanda sentuh + tooltip melayang
                selectedIndex?.let { idx ->
                    val d = window.getOrNull(idx) ?: return@let
                    val p = pts[idx]
                    drawLine(sky.copy(alpha = 0.6f), Offset(p.x, topPad - 4.dp.toPx()), Offset(p.x, topPad + plotH), 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
                    drawCircle(sky.copy(alpha = 0.25f), 10.dp.toPx(), p)
                    drawCircle(surface, 6.dp.toPx(), p)
                    drawCircle(if (d.amount > 0) Coral else Mint, 4.dp.toPx(), p)

                    val l1 = textMeasurer.measure(d.fullDateLabel, TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = dim, fontSize = 9.sp))
                    val l2 = textMeasurer.measure(d.amount.rp(), TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = if (d.amount > 0) Coral else Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                    val padH = 8.dp.toPx(); val padV = 5.dp.toPx()
                    val bw = max(l1.size.width, l2.size.width) + padH * 2
                    val bh = l1.size.height + l2.size.height + padV * 2
                    val bx = (p.x - bw / 2f).coerceIn(0f, size.width - bw)
                    val by = (p.y - bh - 14.dp.toPx()).coerceAtLeast(0f)
                    drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(bx, by + 2.dp.toPx()), Size(bw, bh), CornerRadius(10.dp.toPx()))
                    drawRoundRect(surface, Offset(bx, by), Size(bw, bh), CornerRadius(10.dp.toPx()))
                    drawRoundRect(sky.copy(alpha = 0.4f), Offset(bx, by), Size(bw, bh), CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx()))
                    drawText(l1, topLeft = Offset(bx + padH, by + padV))
                    drawText(l2, topLeft = Offset(bx + padH, by + padV + l1.size.height))
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Label sumbu X
        Row(Modifier.fillMaxWidth().padding(end = 44.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(window.first().dayLabel, color = dim, fontSize = 10.sp)
            Text(window[window.size / 2].dayLabel, color = dim, fontSize = 10.sp)
            Text(tr("Hari Ini"), color = sky, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = if (activeItem != null) tr("Ketuk titik yang sama untuk menutup detail") else tr("Sentuh atau geser grafik untuk melihat detail per hari"),
            color = dim.copy(alpha = 0.8f),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun TrendStat(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Dim, fontSize = 10.sp, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, color = NavInk.legible(accent), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
