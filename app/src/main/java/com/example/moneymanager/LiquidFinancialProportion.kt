package com.example.moneymanager

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.roundToInt
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class FinancialProportionItem(
    val categoryId: String,
    val categoryName: String,
    val icon: String,
    val color: Color,
    val amount: Long,
    /** Porsi terhadap total, skala 0..1. */
    val percentage: Float
)

/** Satu potongan donut. [fraction] skala 0..1. */
data class DonutSlice(val key: String, val color: Color, val fraction: Float)

/**
 * Donut proporsi dengan efek:
 * - Reveal: ring tergambar melingkar searah jarum jam saat muncul / data berubah.
 * - Tap-to-select: ketuk potongan untuk memilih; ketuk lubang tengah untuk melepas pilihan.
 * - Pop & glow: potongan terpilih bergeser keluar, menebal, dan bercahaya; lainnya meredup.
 * - Liquid core: cairan bergelombang di tengah yang naik setinggi [centerFill] (0..1).
 * Konten tambahan (teks tengah) bisa ditaruh lewat [content].
 */
@Composable
fun LiquidDonut(
    slices: List<DonutSlice>,
    selectedKey: String?,
    onTap: (String?) -> Unit,
    modifier: Modifier = Modifier,
    ringWidth: Dp = 26.dp,
    centerFill: Float = 0f,
    centerColor: Color = Sky,
    /** Tampilkan persentase di dalam tiap irisan (irisan < 6% dilewati agar tidak berdesakan). */
    showPercentLabels: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val reduceMotion = rememberReduceMotion()
    val textMeasurer = rememberTextMeasurer()
    val labelSize = (ringWidth.value * 0.40f).coerceIn(9f, 12f).sp
    val dataKey = slices.joinToString { "${it.key}:${(it.fraction * 1000).toInt()}" }
    val reveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(dataKey) {
        if (reduceMotion) reveal.snapTo(1f)
        else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
        }
    }

    // Animasi pop per potongan
    val pops = slices.map { s ->
        key(s.key) {
            animateFloatAsState(
                targetValue = if (s.key == selectedKey) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
                label = "donutPop"
            ).value
        }
    }
    val dim by animateFloatAsState(if (selectedKey != null) 1f else 0f, tween(220), label = "donutDim")
    val level by animateFloatAsState(
        targetValue = centerFill.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "donutLevel"
    )
    val coreColor by animateColorAsState(centerColor, tween(300), label = "donutCore")
    val phase = rememberSettlingPhase(cycles = 1.5f, millis = 2600)
    val latestSlices by rememberUpdatedState(slices)
    val latestOnTap by rememberUpdatedState(onTap)
    val track = Hairline.copy(alpha = 0.06f)

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val ring = ringWidth.toPx()
                        val outer = size.width.coerceAtMost(size.height) / 2f - 10.dp.toPx()
                        val r = hypot(pos.x - c.x, pos.y - c.y)
                        if (r < outer - ring - 6.dp.toPx() || r > outer + 12.dp.toPx()) {
                            latestOnTap(null)
                            return@detectTapGestures
                        }
                        // Sudut searah jarum jam mulai jam 12
                        var deg = Math.toDegrees(atan2((pos.y - c.y).toDouble(), (pos.x - c.x).toDouble())).toFloat() + 90f
                        if (deg < 0f) deg += 360f
                        var acc = 0f
                        val total = latestSlices.sumOf { it.fraction.toDouble() }.toFloat().coerceAtLeast(0.0001f)
                        for (s in latestSlices) {
                            val sweep = s.fraction / total * 360f
                            if (deg >= acc && deg < acc + sweep) { latestOnTap(s.key); return@detectTapGestures }
                            acc += sweep
                        }
                    }
                }
        ) {
            val ring = ringWidth.toPx()
            val outer = size.minDimension / 2f - 10.dp.toPx()
            val radius = outer - ring / 2f
            val c = Offset(size.width / 2f, size.height / 2f)

            drawCircle(track, radius = radius, center = c, style = Stroke(ring))

            val total = slices.sumOf { it.fraction.toDouble() }.toFloat().coerceAtLeast(0.0001f)
            val visibleEnd = 360f * reveal.value
            val gap = if (slices.size > 1) 2.6f else 0f
            var start = 0f
            slices.forEachIndexed { i, s ->
                val sweep = s.fraction / total * 360f
                val drawFrom = start
                val drawTo = (start + sweep).coerceAtMost(visibleEnd)
                if (drawTo > drawFrom) {
                    val p = pops.getOrElse(i) { 0f }
                    val mid = Math.toRadians((drawFrom + (start + sweep)) / 2.0 - 90.0)
                    val push = 6.dp.toPx() * p
                    val center = Offset(c.x + (cos(mid) * push).toFloat(), c.y + (sin(mid) * push).toFloat())
                    val w = ring * (1f + 0.28f * p)
                    val alpha = 1f - 0.65f * dim * (1f - p)
                    val sw = (drawTo - drawFrom - gap).coerceAtLeast(0.5f)
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2, radius * 2)
                    if (p > 0.01f) {
                        drawArc(
                            color = s.color.copy(alpha = 0.28f * p),
                            startAngle = drawFrom - 90f + gap / 2f, sweepAngle = sw, useCenter = false,
                            topLeft = topLeft, size = arcSize,
                            style = Stroke(w + 12.dp.toPx() * p, cap = StrokeCap.Round)
                        )
                    }
                    drawArc(
                        brush = Brush.sweepGradient(listOf(s.color.copy(alpha = alpha * 0.82f), s.color.copy(alpha = alpha)), center = center),
                        startAngle = drawFrom - 90f + gap / 2f, sweepAngle = sw, useCenter = false,
                        topLeft = topLeft, size = arcSize,
                        style = Stroke(w, cap = if (slices.size > 1) StrokeCap.Butt else StrokeCap.Round)
                    )
                }
                start += sweep
            }

            // Label persentase di dalam irisan
            if (showPercentLabels && reveal.value > 0.6f) {
                val labelAlpha = ((reveal.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                var a0 = 0f
                slices.forEachIndexed { i, s ->
                    val sweep = s.fraction / total * 360f
                    if (sweep >= 21.6f) {
                        val p = pops.getOrElse(i) { 0f }
                        val mid = Math.toRadians((a0 + sweep / 2f) - 90.0)
                        val r = radius + 6.dp.toPx() * p
                        val pos = Offset(c.x + (cos(mid) * r).toFloat(), c.y + (sin(mid) * r).toFloat())
                        val pct = (s.fraction / total * 100f).roundToInt()
                        val onLight = s.color.luminance() > 0.45f
                        val dimmed = 1f - 0.65f * dim * (1f - p)
                        val layout = textMeasurer.measure(
                            "$pct%",
                            TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, 
                                color = (if (onLight) Color(0xFF161A17) else Color.White).copy(alpha = labelAlpha * dimmed),
                                fontSize = labelSize,
                                fontWeight = FontWeight.ExtraBold
                            )
                        )
                        drawText(layout, topLeft = Offset(pos.x - layout.size.width / 2f, pos.y - layout.size.height / 2f))
                    }
                    a0 += sweep
                }
            }

            // Inti cairan
            val coreR = outer - ring - 8.dp.toPx()
            if (coreR > 4f) {
                val core = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, coreR)) }
                clipPath(core) {
                    drawCircle(coreColor.copy(alpha = 0.06f), radius = coreR, center = c)
                    if (level > 0.005f) {
                        val top = c.y + coreR - 2 * coreR * level
                        for (layer in 0..1) {
                            val amp = 4.dp.toPx() * (if (layer == 0) 1f else 0.7f)
                            val ph = phase + layer * 1.7f
                            val wave = Path().apply {
                                moveTo(c.x - coreR, c.y + coreR)
                                var x = c.x - coreR
                                while (x <= c.x + coreR) {
                                    lineTo(x, top + sin(((x - c.x) / coreR) * PI + ph).toFloat() * amp)
                                    x += 4f
                                }
                                lineTo(c.x + coreR, c.y + coreR)
                                close()
                            }
                            drawPath(wave, coreColor.copy(alpha = if (layer == 0) 0.22f else 0.14f))
                        }
                    }
                }
            }
        }
        content()
    }
}

/**
 * Kartu "Proporsi Keuangan" (Beranda): donut cair + legenda, bar segmen, dan rincian kategori.
 * Memilih kategori di donut, bar, atau daftar akan menyorot kategori yang sama di ketiganya.
 */
@Composable
fun LiquidFinancialProportionCard(
    items: List<FinancialProportionItem>,
    totalExpense: Long,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val top = items.take(5)
    val selected = top.firstOrNull { it.categoryId == selectedId }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_liquid_proportion")
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Sky.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) { AppIcon("📊", tint = Sky, size = 18.dp) }
                    Column {
                        Text(tr("Proporsi Pengeluaran"), color = appTextPrimary(), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(tr("Ketuk kategori untuk melihat porsinya"), color = appTextDim(), fontSize = 11.sp)
                    }
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Coral.copy(alpha = if (isDark) 0.14f else 0.10f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(totalExpense.rp(), color = appExpenseColor(), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (items.isEmpty() || totalExpense <= 0) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppIcon("📊", tint = appTextDim(), size = 28.dp)
                    Text(tr("Belum ada catatan pengeluaran di periode ini."), color = appTextDim(), fontSize = 12.sp)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LiquidDonut(
                        slices = top.map { DonutSlice(it.categoryId, it.color, it.percentage) },
                        selectedKey = selectedId,
                        onTap = { k -> selectedId = if (k == null || k == selectedId) null else k },
                        modifier = Modifier.size(140.dp).testTag("home_liquid_donut"),
                        ringWidth = 16.dp,
                        centerFill = selected?.percentage ?: 0f,
                        centerColor = selected?.color ?: Sky
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (selected != null) {
                                Text("${(selected.percentage * 100).toInt()}%", color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                Text(selected.categoryName, color = selected.color, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 72.dp))
                            } else {
                                Text("${top.size}", color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                Text("kategori", color = appTextDim(), fontSize = 10.sp)
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        top.take(4).forEach { item ->
                            val isSel = item.categoryId == selectedId
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedId = if (isSel) null else item.categoryId }
                                    .graphicsLayer { alpha = if (selectedId == null || isSel) 1f else 0.45f }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(item.color))
                                Spacer(Modifier.width(8.dp))
                                Text(item.categoryName, color = appTextPrimary(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${(item.percentage * 100).toInt()}%", color = appTextDim(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                MultiSegmentLiquidBar(
                    items = top,
                    isDark = isDark,
                    onItemClick = { selectedId = if (selectedId == it.categoryId) null else it.categoryId },
                    selectedId = selectedId
                )

                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    top.forEachIndexed { index, item ->
                        val isSelected = selectedId == item.categoryId
                        Box(Modifier.entrance(index)) {
                            LiquidCategoryProportionRow(
                                item = item,
                                isSelected = isSelected,
                                isDark = isDark,
                                onClick = { selectedId = if (isSelected) null else item.categoryId },
                                dimmed = selectedId != null && !isSelected
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bar proporsi bersegmen: segmen tumbuh berurutan saat muncul, permukaan bergelombang halus,
 * celah antar-segmen, bisa diketuk, dan menyorot segmen terpilih ([selectedId]).
 * [FinancialProportionItem.percentage] diharapkan berskala 0..1.
 */
@Composable
fun MultiSegmentLiquidBar(
    items: List<FinancialProportionItem>,
    isDark: Boolean,
    onItemClick: (FinancialProportionItem) -> Unit,
    modifier: Modifier = Modifier,
    selectedId: String? = null
) {
    val reduceMotion = rememberReduceMotion()
    val dataKey = items.joinToString { "${it.categoryId}:${(it.percentage * 1000).toInt()}" }
    val grow = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(dataKey) {
        if (!reduceMotion) {
            grow.snapTo(0f)
            grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    val phase = rememberSettlingPhase(cycles = 1.5f, millis = 3200)
    val dim by animateFloatAsState(if (selectedId != null) 1f else 0f, tween(220), label = "barDim")
    val latestItems by rememberUpdatedState(items)
    val latestClick by rememberUpdatedState(onItemClick)

    Box(
        modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFE1E6DF))
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val list = latestItems
                    val total = list.sumOf { it.percentage.toDouble() }.toFloat().coerceAtLeast(0.0001f)
                    var acc = 0f
                    for (it in list) {
                        val w = size.width * it.percentage / total
                        if (pos.x >= acc && pos.x < acc + w) { latestClick(it); break }
                        acc += w
                    }
                }
            }
            .testTag("proportion_segment_bar")
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val total = items.sumOf { it.percentage.toDouble() }.toFloat().coerceAtLeast(0.0001f)
            val gap = 2.dp.toPx()
            var startX = 0f
            items.forEachIndexed { i, item ->
                val full = w * item.percentage / total
                // Pertumbuhan berurutan: tiap segmen mulai sedikit setelah segmen sebelumnya
                val local = ((grow.value * (1f + 0.15f * items.size)) - 0.15f * i).coerceIn(0f, 1f)
                val segW = (full * local - if (i < items.size - 1) gap else 0f).coerceAtLeast(0f)
                if (segW > 0.5f) {
                    val isSel = item.categoryId == selectedId
                    val a = 1f - 0.6f * dim * (if (isSel) 0f else 1f)
                    val endX = startX + segW
                    val path = Path().apply {
                        moveTo(startX, h)
                        var x = startX
                        while (x <= endX) {
                            val y = h * 0.18f + sin((x / w * 4f * PI + phase).toDouble()).toFloat() * 1.6.dp.toPx()
                            lineTo(x, y)
                            x += 3f
                        }
                        lineTo(endX, h * 0.18f)
                        lineTo(endX, h)
                        close()
                    }
                    drawPath(path, Brush.verticalGradient(listOf(item.color.copy(alpha = a), item.color.copy(alpha = a * 0.7f))))
                }
                startX += full
            }
        }
    }
}

/**
 * Baris rincian kategori: ikon, nama, nominal, lencana persen, dan bar cair yang tumbuh dari 0.
 */
@Composable
fun LiquidCategoryProportionRow(
    item: FinancialProportionItem,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    dimmed: Boolean = false
) {
    val reduceMotion = rememberReduceMotion()
    val fill = remember { Animatable(if (reduceMotion) item.percentage.coerceIn(0f, 1f) else 0f) }
    LaunchedEffect(item.percentage) {
        fill.animateTo(item.percentage.coerceIn(0f, 1f), spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))
    }
    val phase = rememberSettlingPhase(cycles = 1.5f, millis = 2600)
    val bg by animateColorAsState(
        if (isSelected) item.color.copy(alpha = if (isDark) 0.12f else 0.08f) else Color.Transparent,
        tween(220), label = "rowBg"
    )

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable { onClick() }
            .graphicsLayer { alpha = if (dimmed) 0.5f else 1f }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(item.color.copy(alpha = if (isDark) 0.16f else 0.12f)),
                contentAlignment = Alignment.Center
            ) { AppIcon(item.icon, tint = item.color, size = 17.dp) }
            Spacer(Modifier.width(10.dp))
            Text(
                item.categoryName, color = appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Text(item.amount.rp(), color = appTextPrimary(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(item.color.copy(alpha = if (isDark) 0.18f else 0.14f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    "${(item.percentage * 100).toInt()}%",
                    color = if (isDark) item.color else Color(0xFF161A17),
                    fontSize = 11.sp, fontWeight = FontWeight.ExtraBold
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFE1E6DF))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val fw = size.width * fill.value
                if (fw <= 0.5f) return@Canvas
                val h = size.height
                val path = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    while (x <= fw) {
                        lineTo(x, h * 0.25f + sin((x / size.width * 6f * PI + phase).toDouble()).toFloat() * 1.dp.toPx())
                        x += 3f
                    }
                    lineTo(fw, h)
                    close()
                }
                drawPath(path, Brush.horizontalGradient(listOf(item.color.copy(alpha = 0.7f), item.color), startX = 0f, endX = fw))
            }
        }
    }
}
