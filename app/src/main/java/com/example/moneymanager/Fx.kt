package com.example.moneymanager

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

/**
 * Standard Motion Easing based on the 20 Interaction Rules:
 * Rule 1: Ease-out for entrances
 * Rule 2: Dropdowns/Popovers at 150-250ms
 * Rule 9: Ease-in-out for moves
 * Rule 15: Make exits 20% shorter
 */
val EaseOutEntrance = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
val EaseInOutMove = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)

/** Hormati pengaturan sistem tr("Hapus animasi") (skala animasi = 0). */
@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    val system = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    // Pengaturan → Animasi "Mati" juga dihitung sebagai kurangi gerakan
    return system || AppPrefs.animation == "off"
}

/**
 * Rule 4: Scale to 0.97 on press.
 * Rule 13: No bounce on everyday UI (crisp, zero-slop tactile feedback).
 * Rule 14: Don't tween while held.
 */
fun Modifier.pressScale(
    targetScale: Float = 0.97f,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1.0f,
        animationSpec = if (pressed) {
            // Rule 14: Don't tween while held - immediate responsive press
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            // Rule 13: No bounce on everyday UI - crisp ease release
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "pressScale"
    )
    val haptic = LocalHapticFeedback.current
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = source, indication = null, enabled = enabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/**
 * Rule 1: Ease-out for entrances.
 * Rule 3: Stagger list rows by 30ms.
 */
fun Modifier.entrance(index: Int): Modifier = composed {
    val reduce = rememberReduceMotion()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) {
            // Stagger rows by exactly 30ms
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (240 * AppPrefs.animScale).toInt(),
                    delayMillis = ((index * 30).coerceAtMost(300) * AppPrefs.animScale).toInt(),
                    easing = EaseOutEntrance
                )
            )
        }
    }
    this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 28f
    }
}

/**
 * Rule 8: Pulse to confirm success
 */
fun Modifier.successPulse(trigger: Boolean): Modifier = composed {
    val scale = remember { Animatable(1.0f) }
    LaunchedEffect(trigger) {
        if (trigger) {
            scale.animateTo(1.06f, tween(110, easing = EaseOutEntrance))
            scale.animateTo(1.0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
        }
    }
    this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Rule 10: Start popovers / sheets at 0.95 scale
 */
fun Modifier.popoverEntrance(): Modifier = composed {
    val reduce = rememberReduceMotion()
    val scale = remember { Animatable(if (reduce) 1.0f else 0.95f) }
    val alpha = remember { Animatable(if (reduce) 1.0f else 0.0f) }
    LaunchedEffect(Unit) {
        if (!reduce) {
            alpha.animateTo(1.0f, tween(180, easing = EaseOutEntrance))
            scale.animateTo(1.0f, tween(200, easing = EaseOutEntrance))
        }
    }
    this.graphicsLayer {
        this.scaleX = scale.value
        this.scaleY = scale.value
        this.alpha = alpha.value
    }
}

/** Kunci animasi yang sudah diputar sekali di proses ini, supaya hitung-naik tidak berulang tiap pindah tab. */
private val playedOnce = mutableSetOf<String>()

/**
 * Angka rupiah yang menghitung naik/turun ke nilai baru. Selesai tepat di nilai akhir.
 * [once]: bila diisi, hitung dari nol hanya pada tampilan pertama; selanjutnya langsung di nilai
 * dan hanya menganimasikan perubahan nilai. Sembunyi/tampil saldo bertukar dengan memudar singkat.
 */
/**
 * Kilat warna arah saat nilai berubah setelah tampil: naik yang baik hijau, turun yang buruk merah,
 * lalu kembali ke [base] perlahan. [upIsGood] false untuk angka pengeluaran (naik = buruk).
 * Tidak berkedip pada pemuatan awal (dari 0) dan diam bila "kurangi gerakan".
 */
@Composable
fun rememberFlashColor(value: Long, base: Color, upIsGood: Boolean = true): Color {
    val reduce = rememberReduceMotion()
    val a = remember { Animatable(0f) }
    var prev by remember { mutableLongStateOf(value) }
    var tone by remember { mutableStateOf(base) }
    val good = appIncomeColor()
    val bad = appExpenseColor()
    LaunchedEffect(value) {
        if (!reduce && prev != 0L && value != prev) {
            tone = if ((value > prev) == upIsGood) good else bad
            prev = value
            a.snapTo(1f)
            a.animateTo(0f, tween((1100 * AppPrefs.animScale).toInt().coerceAtLeast(1), easing = EaseInOutMove))
        } else prev = value
    }
    return androidx.compose.ui.graphics.lerp(base, tone, a.value)
}

/** Nilai yang menghitung ke [value]. Lihat [AnimatedRp] untuk arti [once]. */
@Composable
fun rememberCountUp(value: Long, once: String? = null): Long {
    val reduce = rememberReduceMotion()
    val first = remember { once == null || playedOnce.add(once) }
    var shown by remember { mutableLongStateOf(if (reduce || !first) value else 0L) }
    LaunchedEffect(value) {
        val from = shown
        if (reduce || from == value) {
            shown = value
        } else {
            Animatable(0f).animateTo(1f, tween((560 * AppPrefs.animScale).toInt().coerceAtLeast(1), easing = EaseOutEntrance)) {
                shown = from + ((value - from).toDouble() * this.value).toLong()
            }
            shown = value
        }
    }
    return shown
}

@Composable
fun AnimatedRp(
    value: Long,
    hide: Boolean,
    color: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    once: String? = null,
    prefix: String = "",
    suffix: String = "",
    upIsGood: Boolean = true,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = displayFont()
) {
    val reduce = rememberReduceMotion()
    val shown = rememberCountUp(value, once)
    val tint = rememberFlashColor(value, color, upIsGood)
    androidx.compose.animation.Crossfade(
        targetState = hide,
        animationSpec = tween(if (reduce) 0 else 140),
        label = "rpHide",
        modifier = modifier
    ) { hidden ->
        Text(
            text = prefix + (if (hidden) "Rp ••••••" else shown.rp()) + suffix,
            color = tint,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            letterSpacing = letterSpacing,
            maxLines = 1
        )
    }
}

/**
 * Fase gelombang yang berputar beberapa kali lalu melambat dan berhenti, bukan terus-menerus.
 * Diam (nol) bila "kurangi gerakan". [restartKey] berubah = ulangi sekali.
 */
@Composable
fun rememberSettlingPhase(cycles: Float = 1.5f, millis: Int = 2400, restartKey: Any? = Unit): Float {
    val reduce = rememberReduceMotion()
    val a = remember { Animatable(0f) }
    LaunchedEffect(restartKey) {
        if (!reduce) {
            a.snapTo(0f)
            a.animateTo((2 * Math.PI * cycles).toFloat(), tween((millis * AppPrefs.animScale).toInt().coerceAtLeast(1), easing = androidx.compose.animation.core.LinearOutSlowInEasing))
        }
    }
    return a.value
}

/** Satu kali 0 → 1 (mis. riak tunggal), bukan berulang. Langsung 1 bila "kurangi gerakan". */
@Composable
fun rememberOneShot(restartKey: Any? = Unit, millis: Int = 1400, delayMs: Int = 0): Float {
    val reduce = rememberReduceMotion()
    val a = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(restartKey) {
        if (!reduce) {
            a.snapTo(0f)
            kotlinx.coroutines.delay(delayMs.toLong())
            a.animateTo(1f, tween((millis * AppPrefs.animScale).toInt().coerceAtLeast(1), easing = EaseOutEntrance))
        }
    }
    return a.value
}
