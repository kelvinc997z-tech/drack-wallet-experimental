package com.example.moneymanager

import android.content.res.Resources
import com.example.R
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Wallpaper statis yang sudah diburamkan sekali (bukan tiap frame).
 *
 * Di tema Liquid Glass Penuh latar di balik kartu hanya wallpaper diam, jadi hasil blur-nya selalu sama.
 * Dulu setiap kartu dan chip kaca menjalankan blur GPU sendiri setiap frame (terasa saat menggulir dan
 * pindah tab). Sekarang wallpaper buram dibuat satu kali di latar belakang dan kartu cukup membiaskan
 * (lensa) gambar yang sudah buram itu. Tampilannya sama karena blur dan lensa bisa ditukar urutannya.
 */
internal object WallpaperBlur {
    /** Faktor perkecilan: blur dihitung di 1/4 resolusi lalu diperbesar halus (hasil buram tidak butuh detail). */
    const val DOWNSCALE = 4

    /** Sigma piksel layar yang setara dengan blur(radius) RenderEffect (konversi Skia radius → sigma). */
    fun sigmaForRadius(radiusPx: Float): Float = radiusPx * 0.57735f + 0.5f

    /** Ukuran tiga kotak blur yang mendekati Gaussian dengan [sigma]. */
    fun boxSizes(sigma: Float, n: Int = 3): IntArray {
        if (sigma <= 0f) return IntArray(n) { 1 }
        val wIdeal = sqrt(12f * sigma * sigma / n + 1f)
        var wl = floor(wIdeal).toInt(); if (wl % 2 == 0) wl--
        val wu = wl + 2
        val mIdeal = (12f * sigma * sigma - n * wl * wl - 4f * n * wl - 3f * n) / (-4f * wl - 4f)
        val m = mIdeal.roundToInt()
        return IntArray(n) { if (it < m) wl else wu }
    }

    /** Blur Gaussian (3 kali blur kotak, tepi dijepit) atas piksel ARGB. Tidak mengubah [src]. */
    fun blur(src: IntArray, w: Int, h: Int, sigma: Float): IntArray {
        var a = src.copyOf()
        var b = IntArray(a.size)
        for (size in boxSizes(sigma)) {
            val r = (size - 1) / 2
            if (r <= 0) continue
            boxH(a, b, w, h, r); boxV(b, a, w, h, r)
        }
        return a
    }

    private fun boxH(s: IntArray, d: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) { val p = s[row + k.coerceIn(0, w - 1)]; sa += p ushr 24; sr += (p shr 16) and 255; sg += (p shr 8) and 255; sb += p and 255 }
            for (x in 0 until w) {
                d[row + x] = ((sa / div) shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val out = s[row + (x - r).coerceIn(0, w - 1)]; val inn = s[row + (x + r + 1).coerceIn(0, w - 1)]
                sa += (inn ushr 24) - (out ushr 24); sr += ((inn shr 16) and 255) - ((out shr 16) and 255)
                sg += ((inn shr 8) and 255) - ((out shr 8) and 255); sb += (inn and 255) - (out and 255)
            }
        }
    }

    private fun boxV(s: IntArray, d: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) { val p = s[k.coerceIn(0, h - 1) * w + x]; sa += p ushr 24; sr += (p shr 16) and 255; sg += (p shr 8) and 255; sb += p and 255 }
            for (y in 0 until h) {
                d[y * w + x] = ((sa / div) shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val out = s[(y - r).coerceIn(0, h - 1) * w + x]; val inn = s[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sa += (inn ushr 24) - (out ushr 24); sr += ((inn shr 16) and 255) - ((out shr 16) and 255)
                sg += ((inn shr 8) and 255) - ((out shr 8) and 255); sb += (inn and 255) - (out and 255)
            }
        }
    }
}

/** true bila latar kaca sudah buram dari awal, sehingga kartu kaca tidak perlu blur sendiri. */
val LocalBackdropPreBlurred = staticCompositionLocalOf { false }

/**
 * Wallpaper buram yang sudah jadi, disimpan supaya tema bergambar langsung lengkap di frame pertama saat dipilih
 * (dulu lembar sempat putih polos sampai blurnya selesai dihitung).
 */
internal object PreBlurred {
    private data class Key(val res: Int, val size: IntSize, val radius: Float)
    private val made = object : LinkedHashMap<Key, ImageBitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Key, ImageBitmap>?) = size > 3
    }
    /** Ukuran latar aplikasi yang terakhir dipakai. */
    @Volatile var screen: IntSize = IntSize.Zero

    fun ready(resId: Int, size: IntSize, radiusPx: Float): ImageBitmap? = synchronized(made) { made[Key(resId, size, radiusPx)] }

    suspend fun make(res: Resources, resId: Int, size: IntSize, radiusPx: Float): ImageBitmap? {
        if (size.width <= 0 || size.height <= 0) return null
        ready(resId, size, radiusPx)?.let { return it }
        return withContext(Dispatchers.Default) { render(res, resId, size, radiusPx) }?.also { synchronized(made) { made[Key(resId, size, radiusPx)] = it } }
    }

    /** Siapkan kedua tema berwallpaper sebelum pengguna memilihnya (dipanggil saat daftar tema terbuka). */
    suspend fun warm(res: Resources) {
        val d = res.displayMetrics.density
        make(res, R.drawable.thumbelina_bg, screen, FLOWERS_DP * d)
        make(res, R.drawable.lg_wallpaper, screen, GLASS_DP * d)
    }

    const val FLOWERS_DP = 18f
    const val GLASS_DP = 10f

    private fun render(res: Resources, resId: Int, size: IntSize, radiusPx: Float): ImageBitmap? = runCatching {
        val k = WallpaperBlur.DOWNSCALE
        val w = (size.width / k).coerceAtLeast(1); val h = (size.height / k).coerceAtLeast(1)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(res, resId, bounds)
        val sample = generateSequence(1) { it * 2 }.takeWhile { bounds.outWidth / (it * 2) >= w && bounds.outHeight / (it * 2) >= h }.lastOrNull() ?: 1
        val img = BitmapFactory.decodeResource(res, resId, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
        // Potong tengah seperti ContentScale.Crop
        val scale = maxOf(w.toFloat() / img.width, h.toFloat() / img.height)
        val sw = (w / scale).roundToInt().coerceIn(1, img.width); val sh = (h / scale).roundToInt().coerceIn(1, img.height)
        val sl = (img.width - sw) / 2; val st = (img.height - sh) / 2
        val small = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(small).drawBitmap(img, Rect(sl, st, sl + sw, st + sh), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        img.recycle()
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        val out = WallpaperBlur.blur(px, w, h, WallpaperBlur.sigmaForRadius(radiusPx) / k)
        small.setPixels(out, 0, w, 0, 0, w, h)
        small.asImageBitmap()
    }.getOrNull()
}

/**
 * Wallpaper [resId] dipotong seperti ContentScale.Crop ke [size], diburamkan dengan blur setara [radiusPx],
 * dalam 1/[WallpaperBlur.DOWNSCALE] resolusi. Null selama dihitung (dan bila gagal); pemanggil memakai blur langsung.
 */
@Composable
fun rememberPreBlurredWallpaper(resId: Int, size: IntSize, radiusPx: Float): State<ImageBitmap?> {
    val res = LocalContext.current.resources
    val out = remember(resId, size, radiusPx) { mutableStateOf(PreBlurred.ready(resId, size, radiusPx)) }
    LaunchedEffect(out) { if (out.value == null) out.value = PreBlurred.make(res, resId, size, radiusPx) }
    return out
}
