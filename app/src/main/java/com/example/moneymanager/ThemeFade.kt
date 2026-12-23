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
import android.view.ViewParent
import android.view.Window
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.hypot

/**
 * Pergantian terang/gelap yang mulus: layar lama dipotret, tema langsung diganti di bawahnya,
 * lalu potretnya terbuka sebagai lingkaran yang membesar dari tombol. Semua warna (kartu, teks, ikon)
 * berpindah bersamaan, tidak ada yang melompat.
 *
 * Halaman pengaturan dan lembar bawah adalah jendela sendiri di atas layar utama, jadi tiap jendela yang memasang
 * [ThemeFadeOverlay] dipotret dan digambar sendiri dengan satu lingkaran yang sama di koordinat layar.
 */
object ThemeFade {
    const val MILLIS = 650
    /** Jendela yang memasang lapisan ini, dari bawah ke atas; [covers] = menutup penuh jendela di bawahnya. */
    internal class Host(val view: View, val covers: Boolean)
    internal val hosts = ArrayList<Host>()

    /** Potret tiap jendela, dikenali dari tampilan akarnya. */
    internal class Shot(val root: View, val image: ImageBitmap)
    internal var shots by mutableStateOf<List<Shot>>(emptyList())
        private set
    /** Saklar yang diketuk, di koordinat layar: titik tengah lingkaran, dan tidak pernah tertutup potret supaya geserannya terlihat sejak awal. */
    internal var toggle by mutableStateOf(Rect.Zero)
        private set
    /** Kemajuan 0..1 bersama untuk semua jendela. */
    internal var progress by mutableFloatStateOf(0f)
    /** Bertambah setiap kali transisi baru dimulai, supaya animasinya diulang dari awal. */
    var serial by mutableIntStateOf(0)
        private set
    val active: Boolean get() = shots.isNotEmpty()

    internal fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

    /** Jendela lembar atau dialog tempat [view] berada; null bila di layar utama. */
    internal fun dialogWindow(view: View): Window? {
        var p: ViewParent? = view.parent
        while (p != null) { if (p is DialogWindowProvider) return p.window; p = p.parent }
        return (view as? DialogWindowProvider)?.window
    }

    internal fun onScreen(root: View): Offset = IntArray(2).let { root.getLocationOnScreen(it); Offset(it[0].toFloat(), it[1].toFloat()) }

    /**
     * Potret jendela lalu jalankan [change]. Bila potret gagal (HP lama atau jendela belum siap),
     * [change] tetap dijalankan tanpa efek. [bounds] = kotak saklar di dalam jendelanya.
     */
    fun run(view: View, bounds: Rect, change: () -> Unit) {
        val act = view.context.activity()
        if (act == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) { change(); return }
        // Yang tertutup halaman penuh tidak terlihat, jadi tidak perlu dipotret
        val open = hosts.filter { it.view.isAttachedToWindow }
        val windows = open.drop(open.indexOfLast { it.covers }.coerceAtLeast(0)).map { dialogWindow(it.view) ?: act.window }.distinct()
        if (windows.isEmpty()) { change(); return }
        val at = bounds.translate(onScreen(view.rootView))
        val got = arrayOfNulls<Shot>(windows.size)
        var left = windows.size
        fun arrived() {
            if (--left > 0) return
            val ok = got.filterNotNull()
            if (ok.size == windows.size) { toggle = at; progress = 0f; serial++; shots = ok }
            change()
        }
        val main = Handler(Looper.getMainLooper())
        windows.forEachIndexed { i, w ->
            val root = w.decorView
            runCatching {
                val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                PixelCopy.request(w, bmp, { res ->
                    if (res == PixelCopy.SUCCESS) {
                        bmp.prepareToDraw() // diunggah ke GPU lebih dulu, bukan di frame saat tema berganti
                        got[i] = Shot(root, bmp.asImageBitmap())
                    } else bmp.recycle()
                    arrived()
                }, main)
            }.onFailure { arrived() }
        }
    }

    internal fun finish() { shots = emptyList() }
}

/** Menjalankan lingkaran [ThemeFade]; cukup satu, di akar aplikasi. */
@Composable
fun ThemeFadeDriver() {
    if (!ThemeFade.active) return
    LaunchedEffect(ThemeFade.serial) {
        // Frame saat tema berganti adalah yang terberat: lingkaran baru dihitung setelahnya, jadi tidak ada langkah yang terlompat
        withFrameNanos { }
        animate(0f, 1f, animationSpec = tween((ThemeFade.MILLIS * AppPrefs.animScale).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)) { v, _ -> ThemeFade.progress = v }
        ThemeFade.finish()
    }
}

/**
 * Lapisan teratas sebuah jendela: membuka potret tema lama jendela itu sebagai lingkaran yang membesar.
 * Gambarnya boleh keluar dari batas lapisan ini, jadi pegangan lembar di atas isi pun ikut tertutup.
 */
@Composable
fun ThemeFadeOverlay(modifier: Modifier = Modifier.fillMaxSize(), covers: Boolean = false) {
    val view = LocalView.current
    DisposableEffect(view) {
        val host = ThemeFade.Host(view, covers)
        ThemeFade.hosts += host
        onDispose { ThemeFade.hosts -= host }
    }
    val shot = ThemeFade.shots.firstOrNull { it.root === view.rootView } ?: return
    var here by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier.testTag("theme_fade").onGloballyPositioned { here = it.positionInWindow() }) {
        val w = shot.image.width.toFloat(); val h = shot.image.height.toFloat()
        val pill = ThemeFade.toggle.translate(-ThemeFade.onScreen(shot.root))
        val o = pill.center
        val far = maxOf(hypot(o.x, o.y), hypot(w - o.x, o.y), hypot(o.x, h - o.y), hypot(w - o.x, h - o.y))
        val hole = Path().apply {
            addRoundRect(RoundRect(pill, CornerRadius(pill.height / 2)))
            val circle = Path().apply { addOval(Rect(o, far * ThemeFade.progress)) }
            op(this, circle, PathOperation.Union)
        }
        translate(-here.x, -here.y) {
            clipPath(hole, ClipOp.Difference) { drawImage(shot.image) }
        }
    }
}
