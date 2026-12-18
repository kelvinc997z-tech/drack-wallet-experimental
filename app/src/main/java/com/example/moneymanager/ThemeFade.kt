package com.example.moneymanager

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import kotlin.math.hypot

/**
 * Pergantian terang/gelap yang mulus: layar lama dipotret, tema langsung diganti di bawahnya,
 * lalu potretnya terbuka sebagai lingkaran yang membesar dari tombol. Semua warna (kartu, teks, ikon)
 * berpindah bersamaan, tidak ada yang melompat.
 */
object ThemeFade {
    const val MILLIS = 650
    var shot by mutableStateOf<ImageBitmap?>(null)
        private set
    var origin by mutableStateOf(Offset.Zero)
        private set
    /** Bertambah setiap kali transisi baru dimulai, supaya animasinya diulang dari awal. */
    var serial by mutableStateOf(0)
        private set
    val active: Boolean get() = shot != null

    private fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

    /**
     * Potret jendela lalu jalankan [change]. Bila potret gagal (HP lama atau jendela belum siap),
     * [change] tetap dijalankan tanpa efek.
     */
    fun run(view: View, originInWindow: Offset, change: () -> Unit) {
        val act = view.context.activity()
        val root = view.rootView
        if (act == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O || root.width <= 0 || root.height <= 0) { change(); return }
        val bmp = runCatching { Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888) }.getOrNull()
        if (bmp == null) { change(); return }
        runCatching {
            PixelCopy.request(act.window, bmp, { res ->
                if (res == PixelCopy.SUCCESS) {
                    shot = bmp.asImageBitmap(); origin = originInWindow; serial++
                } else bmp.recycle()
                change()
            }, Handler(Looper.getMainLooper()))
        }.onFailure { bmp.recycle(); change() }
    }

    internal fun finish() { shot = null }
}

/** Lapisan teratas di akar aplikasi: membuka potret tema lama sebagai lingkaran yang membesar. */
@Composable
fun ThemeFadeOverlay() {
    val img = ThemeFade.shot ?: return
    val r = remember(ThemeFade.serial) { Animatable(0f) }
    var here by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(ThemeFade.serial) {
        r.snapTo(0f)
        r.animateTo(1f, tween((ThemeFade.MILLIS * AppPrefs.animScale).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
        ThemeFade.finish()
    }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { here = it.positionInWindow() }) {
        val o = ThemeFade.origin - here
        val far = maxOf(hypot(o.x, o.y), hypot(size.width - o.x, o.y), hypot(o.x, size.height - o.y), hypot(size.width - o.x, size.height - o.y))
        val hole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(o, far * r.value)) }
        clipPath(hole, ClipOp.Difference) {
            drawImage(img, dstOffset = IntOffset(-here.x.toInt(), -here.y.toInt()))
        }
    }
}
