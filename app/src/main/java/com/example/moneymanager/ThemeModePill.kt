package com.example.moneymanager

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/* Saklar terang/gelap yang ikut tema. Posisi animasi dibaca di fase gambar, jadi pergantian tidak membangun ulang layar. */

/** Pakai gaya kaca: tema kaca penuh, atau tema bawaan dengan Efek kaca nyala. */
internal fun toggleUsesGlass(): Boolean = isFullGlassTheme() || (ThemeState.theme == null && AppPrefs.glassFx)

private fun toggleAccent(dark: Boolean): Color = ThemeState.theme?.accent ?: if (dark) Fresh.DarkAccent else Fresh.LightAccent

private fun onColor(c: Color): Color = if (c.luminance() > 0.55f) Color(0xFF14181F) else Color.White

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

@Composable
private fun rememberModeProgress(isDark: Boolean): State<Float> {
    val reduce = rememberReduceMotion()
    return animateFloatAsState(
        if (isDark) 1f else 0f,
        if (reduce) spring(stiffness = Spring.StiffnessHigh, dampingRatio = 1f) else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "mode"
    )
}

/** Ganti terang/gelap dengan getar kecil dan buka melingkar dari saklar (sama untuk ketuk dan geser). */
private class ModeToggler(val center: androidx.compose.runtime.MutableState<Offset>, val run: () -> Unit)

@Composable
private fun rememberModeToggler(onToggle: (Boolean) -> Unit): ModeToggler {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val latest by rememberUpdatedState(onToggle)
    val view = androidx.compose.ui.platform.LocalView.current
    val reduce = rememberReduceMotion()
    val center = remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    return remember(context, view, reduce) {
        ModeToggler(center) {
            val target = !ThemeState.isDark
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            // Layar lama dipotret lalu tema baru terbuka melingkar dari saklar (sama dengan saklar sebelumnya)
            if (reduce) { ThemeState.toggle(context, target); latest(target) }
            else ThemeFade.run(view, center.value) { ThemeState.toggle(context, target); latest(target) }
        }
    }
}

private fun Modifier.modeToggleClick(isDark: Boolean, toggler: ModeToggler): Modifier = this
    .onGloballyPositioned { c -> toggler.center.value = c.positionInWindow() + Offset(c.size.width / 2f, c.size.height / 2f) }
    .clickable(MutableInteractionSource(), indication = null) { toggler.run() }
    .semantics {
        role = Role.Switch
        contentDescription = if (isDark) tr("Ganti ke mode terang") else tr("Ganti ke mode gelap")
        stateDescription = if (isDark) tr("Mode gelap") else tr("Mode terang")
    }
    .testTag("theme_toggle")

/** Matahari garis: lingkaran dan 8 sinar pendek. [t] 0..1 memendekkan sinar (untuk peralihan). */
internal fun DrawScope.lineSun(c: Offset, r: Float, color: Color, stroke: Float, rays: Float = 1f) {
    drawCircle(color, r, c, style = Stroke(stroke))
    if (rays <= 0f) return
    for (i in 0 until 8) {
        val a = (i * PI / 4).toFloat(); val d = Offset(cos(a), sin(a))
        drawLine(color.copy(alpha = color.alpha * rays), c + d * (r * 1.6f), c + d * (r * (1.6f + 0.55f * rays)), stroke, StrokeCap.Round)
    }
}

/** Bulan sabit garis. */
internal fun DrawScope.lineMoon(c: Offset, r: Float, color: Color, stroke: Float, fill: Boolean = false) {
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c + Offset(r * 0.55f, -r * 0.42f), r * 0.86f)) }
    val moon = Path().apply { op(disc, cut, PathOperation.Difference) }
    if (fill) drawPath(moon, color) else drawPath(moon, color, style = Stroke(stroke, join = StrokeJoin.Round))
}

/** Lapisan kaca kecil (sama dengan tombol lonceng di sebelahnya) atau isian polos warna tema. */
@Composable
private fun Modifier.toggleSurface(shape: androidx.compose.ui.graphics.Shape, glass: Boolean, dark: Boolean): Modifier =
    if (glass) glassSurface(shape)
    else this.clip(shape).background(appSurfaceColor()).border(1.dp, appCardBorder(), shape)

/**
 * Saklar terang/gelap: pil berisi matahari dan bulan, sorotan bulat bergeser ke ikon yang aktif (pilihan Kelvin).
 * Kaca di tema Liquid Glass dan tema bawaan dengan Efek kaca; polos dengan warna aksen tema di tema lain.
 */
@Composable
fun ThemeModePill(
    isDark: Boolean = LocalIsDark.current,
    onToggle: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    glass: Boolean = toggleUsesGlass(),
    height: Dp = 36.dp
) {
    val anim = rememberModeProgress(isDark)
    val toggler = rememberModeToggler(onToggle)
    // Geser sorotan dengan jari: lepas lewat tengah = ganti mode, selain itu kembali ke tempatnya
    var dragging by remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    var from by remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    val back = remember { androidx.compose.animation.core.Animatable(0f) }
    var backing by remember { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val latestDark by rememberUpdatedState(isDark)
    val p = remember(anim) {
        object : State<Float> {
            override val value: Float get() {
                dragging?.let { return it }
                if (backing) return back.value
                val f = from ?: return anim.value
                val v = anim.value
                return if (latestDark) f + (1f - f) * v else f * v
            }
        }
    }
    val ink = appTextPrimary()
    val muted = appTextMuted()
    val accent = toggleAccent(isDark)
    val shape = RoundedCornerShape(50)
    val pad = 3.dp
    val knob = height - pad * 2
    val travel = with(androidx.compose.ui.platform.LocalDensity.current) { (height * 1.9f - pad * 2 - knob).toPx() }
    Box(
        modifier.size(height * 1.9f, height).toggleSurface(shape, glass, isDark).modeToggleClick(isDark, toggler)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { from = null; backing = false; dragging = if (latestDark) 1f else 0f },
                    onDragEnd = {
                        val d = dragging ?: return@detectHorizontalDragGestures
                        dragging = null
                        if ((d > 0.5f) != latestDark) {
                            from = d; toggler.run()
                            scope.launch { kotlinx.coroutines.delay(700); if (from == d) from = null }
                        } else {
                            backing = true
                            scope.launch { back.snapTo(d); back.animateTo(if (latestDark) 1f else 0f, androidx.compose.animation.core.tween(160)); backing = false }
                        }
                    },
                    onDragCancel = { dragging = null }
                ) { change, dx -> change.consume(); dragging = ((dragging ?: return@detectHorizontalDragGestures) + dx / travel).coerceIn(0f, 1f) }
            }
    ) {
        // Sorotan: kaca lebih terang di tema kaca, warna aksen tema di tema polos
        Box(
            Modifier
                .padding(pad)
                .offset { IntOffset(((height * 1.9f - pad * 2 - knob).toPx() * p.value).roundToInt(), 0) }
                .size(knob)
                .then(
                    if (glass) Modifier.shadow(3.dp, CircleShape, clip = false).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (isDark) 0.32f else 0.86f), Color.White.copy(alpha = if (isDark) 0.16f else 0.62f))))
                        .border(1.dp, Color.White.copy(alpha = if (isDark) 0.35f else 0.9f), CircleShape)
                    else Modifier.clip(CircleShape).background(accent)
                )
        )
        Canvas(Modifier.size(height * 1.9f, height)) {
            val t = p.value
            val r = size.height * 0.15f
            val sw = size.height * 0.055f
            val sunC = Offset(size.height / 2f, size.height / 2f)
            val moonC = Offset(size.width - size.height / 2f, size.height / 2f)
            val on = if (glass) ink else onColor(accent)
            lineSun(sunC, r * 0.85f, lerp(on, muted, t), sw)
            lineMoon(moonC, r * 1.25f, lerp(muted, on, t), sw)
        }
    }
}
