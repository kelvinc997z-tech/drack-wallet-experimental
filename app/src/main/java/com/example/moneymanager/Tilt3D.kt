package com.example.moneymanager

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Kemiringan HP dari sensor gravitasi (atau akselerometer bila tidak ada), dinormalisasi ke
 * rentang -1..1 relatif terhadap posisi awal saat layar dibuka. Sensor hanya terdaftar selama
 * layar dalam keadaan RESUMED (hemat baterai) dan tidak dipakai bila [enabled] false.
 */
@Composable
fun rememberDeviceTilt(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tilt = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(enabled, lifecycleOwner) {
        if (!enabled) {
            tilt.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || sensor == null) return@DisposableEffect onDispose { }

        val filter = TiltFilter()
        fun safeRegister(l: SensorEventListener) {
            try { sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI) } catch (_: Throwable) { }
        }
        fun safeUnregister(l: SensorEventListener) {
            try { sm.unregisterListener(l) } catch (_: Throwable) { }
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (e.values.size < 2) return
                // Hanya perubahan yang terlihat yang diteruskan: saat HP diam, state tidak berubah,
                // animasi pegas selesai, dan kartu (termasuk blur kaca) tidak digambar ulang.
                filter.update(e.values[0] / SensorManager.GRAVITY_EARTH, e.values[1] / SensorManager.GRAVITY_EARTH)
                    ?.let { tilt.value = it }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    filter.rebase()
                    safeRegister(listener)
                }
                Lifecycle.Event.ON_PAUSE -> safeUnregister(listener)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            safeRegister(listener)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            safeUnregister(listener)
        }
    }
    return tilt
}

/**
 * Penyaring kemiringan (murni, bisa diuji): patokan perlahan mengikuti posisi pegangan, low-pass agar
 * halus, lalu hanya mengembalikan nilai baru bila bergeser lebih dari [deadband] dari nilai terakhir
 * yang dikirim. Nilai yang mengecil ke nol tetap dikirim persis nol, supaya kartu kembali datar.
 */
internal class TiltFilter(private val deadband: Float = 0.01f) {
    private var baseX = Float.NaN
    private var baseY = Float.NaN
    private var fx = 0f
    private var fy = 0f
    private var sent = Offset.Zero

    fun rebase() { baseX = Float.NaN }

    /** [gx], [gy] dalam satuan gravitasi. Null = tidak ada perubahan yang terlihat. */
    fun update(gx: Float, gy: Float): Offset? {
        if (baseX.isNaN()) { baseX = gx; baseY = gy }
        // Patokan perlahan mengikuti posisi pegangan baru (kartu kembali datar bila HP diam lama)
        baseX += (gx - baseX) * 0.004f
        baseY += (gy - baseY) * 0.004f
        // Low-pass agar gerakan halus, lalu batasi
        fx += ((-(gx - baseX) / 0.35f).coerceIn(-1f, 1f) - fx) * 0.18f
        fy += (((gy - baseY) / 0.35f).coerceIn(-1f, 1f) - fy) * 0.18f
        var next = Offset(fx, fy)
        if (abs(next.x) < deadband && abs(next.y) < deadband) next = Offset.Zero
        if (abs(next.x - sent.x) < deadband && abs(next.y - sent.y) < deadband && !(next == Offset.Zero && sent != Offset.Zero)) return null
        sent = next
        return next
    }
}

/** Penghemat baterai sistem sedang aktif (diperbarui saat berubah). */
@Composable
fun rememberPowerSave(): Boolean {
    val context = LocalContext.current
    val pm = remember { context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager }
    var on by remember { mutableStateOf(runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)) }
    DisposableEffect(pm) {
        if (pm == null) return@DisposableEffect onDispose { }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, i: android.content.Intent?) { on = runCatching { pm.isPowerSaveMode }.getOrDefault(false) }
        }
        runCatching { context.registerReceiver(receiver, android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return on
}

/** Kemiringan kartu Tilt & Parallax terdekat (-1..1), dipakai oleh [parallax]. */
val LocalTilt = staticCompositionLocalOf<State<Offset>> { mutableStateOf(Offset.Zero) }

/**
 * Menggeser elemen sesuai kemiringan kartu induknya. [depth] positif = terasa lebih dekat ke mata
 * (bergerak searah kemiringan), negatif = lebih jauh. Dibaca di fase gambar → tanpa recomposition.
 */
fun Modifier.parallax(depth: Dp): Modifier = composed {
    val tilt = LocalTilt.current
    graphicsLayer {
        val px = depth.toPx()
        translationX = tilt.value.x * px
        translationY = tilt.value.y * px
    }
}

/**
 * Kartu 3D "Tilt & Parallax":
 * - Miring mengikuti kemiringan HP ([gyro]) dan titik sentuh jari.
 * - Kilau cahaya bergerak berlawanan arah kemiringan, seperti pantulan pada kartu fisik.
 * - Isi kartu bisa diberi kedalaman dengan [parallax].
 * Sentuhan hanya diamati (tidak dikonsumsi), jadi tombol di dalam kartu tetap bisa diketuk.
 */
@Composable
fun TiltParallaxCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    background: Brush,
    glowColor: Color = BankBlue,
    maxTiltDegrees: Float = 10f,
    gyro: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val reduceMotion = rememberReduceMotion() || SafeMode.enabled
    // Mode ringan dan penghemat baterai sistem: kartu tetap miring saat disentuh, sensor tidak dipakai
    val deviceState = rememberDeviceTilt(enabled = gyro && !reduceMotion && !Perf.lite && !rememberPowerSave())
    var touch by remember { mutableStateOf<Offset?>(null) }
    val anim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            anim.snapTo(Offset.Zero)
            return@LaunchedEffect
        }
        // Satu coroutine yang mengikuti target terbaru (sentuhan > kemiringan HP)
        snapshotFlow { touch ?: deviceState.value }.collectLatest { target ->
            anim.animateTo(target, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val tiltState = remember { derivedStateOf { anim.value } }

    CompositionLocalProvider(LocalTilt provides tiltState) {
        Box(
            modifier = modifier
                .graphicsLayer {
                    val t = tiltState.value
                    rotationY = t.x * maxTiltDegrees
                    rotationX = -t.y * maxTiltDegrees
                    cameraDistance = 14f * density
                }
                .then(
                    // Tema kaca penuh (Liquid Glass Penuh, Alam Live): kartu hero ikut jadi kaca cair
                    if (isFullGlassTheme()) Modifier.glassSurface(shape, rimAlpha = 0.7f).clip(shape)
                    else Modifier.shadow(18.dp, shape, ambientColor = glowColor.copy(alpha = 0.35f), spotColor = glowColor.copy(alpha = 0.55f)).clip(shape).background(background)
                )
                // Liquid Glass & Thumbelina: tepi berkilau, terang di kiri atas dan redup di kanan bawah
                .then(if (ThemeState.theme?.fx == "liquid" || ThemeState.theme?.fx == "flowers") Modifier.border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.28f))), shape) else Modifier)
                .pointerInput(reduceMotion) {
                    if (reduceMotion) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val change = event.changes.firstOrNull() ?: continue
                            touch = if (change.pressed) {
                                Offset(
                                    ((change.position.x / size.width) - 0.5f) * 2f,
                                    ((change.position.y / size.height) - 0.5f) * 2f
                                ).let { Offset(it.x.coerceIn(-1f, 1f), it.y.coerceIn(-1f, 1f)) }
                            } else null
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    // RadialGradient dengan jari-jari 0 membuat Android crash — lewati bila belum berukuran
                    if (size.minDimension < 1f) return@drawWithContent
                    // Kilau cahaya yang bergerak
                    val t = tiltState.value
                    val center = Offset(size.width * (0.5f - t.x * 0.45f), size.height * (0.3f - t.y * 0.45f))
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                            center = center,
                            radius = size.maxDimension * 0.55f
                        )
                    )
                }
                .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                .testTag("tilt_parallax_card"),
            content = content
        )
    }
}

/** Tombol aksi bergaya kaca untuk dipakai di atas kartu bergradien. */
@Composable
fun GlassActionButton(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "",
    ink: Color = Color.White
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .pressScale(targetScale = 0.92f) { onClick() }
            .testTag(testTag)
    ) {
        Box(
            Modifier
                .size(50.dp)
                .heroActionSurface(RoundedCornerShape(16.dp), ink),
            contentAlignment = Alignment.Center
        ) {
            AppIcon(icon, tint = ink, size = 22.dp)
        }
        Text(label, color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Lingkaran dekoratif seperti koin mengilap, untuk lapisan belakang kartu. */
@Composable
fun BoxScope.TiltCoinDecoration() {
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .offset(x = 24.dp, y = (-30).dp)
            .parallax((-10).dp)
            .size(130.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.04f))
                )
            )
    )
}
