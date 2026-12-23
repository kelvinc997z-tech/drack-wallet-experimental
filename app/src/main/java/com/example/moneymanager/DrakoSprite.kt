package com.example.moneymanager

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Animasi Drako hasil render 3D (Blender), disimpan sebagai urutan gambar di assets/drako/<nama>/.
 * Bila folder tidak ada, pemanggil memakai gambar vektor sebagai cadangan.
 */
object DrakoFrames {
    const val FPS = 24
    private val cache = HashMap<String, List<ImageBitmap>>()

    /** Bingkai pertama tiap animasi, tetap disimpan (satu gambar kecil) supaya Drako langsung tampak saat layarnya dibuka lagi. */
    private val stills = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

    fun still(anim: String, sample: Int = 1): ImageBitmap? = stills["$anim@$sample"]

    /** Decode bingkai pertama saja: jauh lebih cepat daripada menunggu semua bingkai. */
    fun loadStill(c: Context, anim: String, sample: Int = 1): ImageBitmap? = still(anim, sample) ?: runCatching {
        val name = c.assets.list("drako/$anim")?.minOrNull() ?: return null
        val opt = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
        c.assets.open("drako/$anim/$name").use { BitmapFactory.decodeStream(it, null, opt)?.asImageBitmap() }
    }.getOrNull()?.also { stills["$anim@$sample"] = it }

    private var crops: Map<String, IntArray>? = null

    /** Kotak potong per animasi (assets/drako/crop.json): area yang benar-benar terisi Drako di semua bingkainya. */
    @Synchronized
    fun crop(c: Context, anim: String): IntArray? {
        val m = crops ?: runCatching {
            val o = org.json.JSONObject(c.assets.open("drako/crop.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> IntArray(4) { a.getInt(it) } } }
        }.getOrDefault(emptyMap()).also { crops = it }
        return m[anim]
    }

    fun has(c: Context, anim: String): Boolean =
        runCatching { c.assets.list("drako/$anim")?.isNotEmpty() == true }.getOrDefault(false)

    /** [sample] > 1 mengecilkan bingkai saat di-decode (mis. 4 = seperempat sisi) untuk tampilan kecil seperti lencana. */
    @Synchronized
    fun load(c: Context, anim: String, sample: Int = 1): List<ImageBitmap> = cache.getOrPut("$anim@$sample") {
        val names = runCatching { c.assets.list("drako/$anim")?.sorted() }.getOrNull().orEmpty()
        val opt = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
        names.mapNotNull { n ->
            runCatching { c.assets.open("drako/$anim/$n").use { BitmapFactory.decodeStream(it, null, opt)?.asImageBitmap() } }.getOrNull()
        }
    }

    /** Lepas bingkai yang sudah di-decode (sekitar 260 KB per bingkai) saat layar yang memakainya ditutup. */
    @Synchronized
    fun release(anims: Collection<String>, sample: Int = 1) { anims.forEach { cache.remove("$it@$sample") } }
}

/**
 * Muat beberapa animasi sekaligus di latar belakang; null selama masih dimuat atau bila aset tidak ada.
 * Untuk satu animasi, bingkai pertamanya sudah diberikan lebih dulu (diam) selagi bingkai lain di-decode.
 */
@Composable
fun rememberDrakoFrames(vararg anims: String, sample: Int = 1): Map<String, List<ImageBitmap>>? {
    val c = LocalContext.current
    val key = anims.joinToString(",") + "@$sample"
    val st by produceState<Map<String, List<ImageBitmap>>?>(anims.singleOrNull()?.let { a -> DrakoFrames.still(a, sample)?.let { mapOf(a to listOf(it)) } }, key) {
        anims.singleOrNull()?.let { a -> withContext(Dispatchers.IO) { DrakoFrames.loadStill(c, a, sample) }?.let { value = mapOf(a to listOf(it)) } }
        value = withContext(Dispatchers.IO) {
            if (anims.any { !DrakoFrames.has(c, it) }) null else anims.associateWith { DrakoFrames.load(c, it, sample) }
        }
    }
    androidx.compose.runtime.DisposableEffect(key) { onDispose { DrakoFrames.release(anims.toList(), sample) } }
    return st
}

/** Potong hanya bagian atas kotak (kepala dan dada) sebanyak [frac] dari tingginya; untuk tampilan sangat kecil. */
internal fun bustCrop(crop: IntArray?, frac: Float): IntArray? =
    if (crop == null || frac >= 1f) crop else intArrayOf(crop[0], crop[1], crop[2], crop[1] + ((crop[3] - crop[1]) * frac).toInt())

/** Gambar satu bingkai pas di tengah kotak, mempertahankan rasio, opsional dicerminkan. */
internal fun DrawScope.drawDrakoFrame(img: ImageBitmap, flip: Boolean = false, alpha: Float = 1f, crop: IntArray? = null, sample: Int = 1) {
    // Kotak potong ditulis untuk bingkai ukuran penuh; ikut dikecilkan bila bingkai di-decode lebih kecil
    val sx = (crop?.get(0) ?: 0) / sample; val sy = (crop?.get(1) ?: 0) / sample
    val sw = (crop?.get(2)?.div(sample) ?: img.width).coerceAtMost(img.width) - sx
    val sh = (crop?.get(3)?.div(sample) ?: img.height).coerceAtMost(img.height) - sy
    val k = minOf(size.width / sw, size.height / sh)
    val w = (sw * k).toInt(); val h = (sh * k).toInt()
    val x = ((size.width - w) / 2f).toInt(); val y = (size.height - h).toInt()
    scale(if (flip) -1f else 1f, 1f, Offset(size.width / 2f, size.height / 2f)) {
        drawImage(img, srcOffset = IntOffset(sx, sy), srcSize = IntSize(sw, sh), dstOffset = IntOffset(x, y), dstSize = IntSize(w, h), alpha = alpha)
    }
}

/** Satu animasi berulang dari urutan bingkai. */
@Composable
fun DrakoLoop(frames: List<ImageBitmap>, modifier: Modifier = Modifier, flip: Boolean = false, crop: IntArray? = null, sample: Int = 1, still: Boolean = false) {
    if (frames.isEmpty()) return
    val calm = rememberReduceMotion() || still
    // Bingkai dibaca di fase gambar (bukan komposisi): tidak ada recomposition per frame, dan gambar hanya
    // dibuat ulang saat nomor bingkai berganti (24 per detik), bukan di setiap refresh layar.
    val idx: androidx.compose.runtime.State<Int> = if (calm) androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) } else {
        val inf = rememberInfiniteTransition(label = "drakoLoop")
        val v = inf.animateFloat(0f, frames.size.toFloat(), infiniteRepeatable(tween(frames.size * 1000 / DrakoFrames.FPS, easing = LinearEasing), RepeatMode.Restart), label = "f")
        androidx.compose.runtime.remember(frames.size) { androidx.compose.runtime.derivedStateOf { v.value.toInt() } }
    }
    Canvas(modifier.semantics { contentDescription = tr("Drako, maskot naga DRACK") }) { drawDrakoFrame(frames[idx.value.coerceIn(0, frames.size - 1)], flip, crop = crop, sample = sample) }
}

internal fun moodAnim(m: DrakoMood) = when (m) {
    DrakoMood.IDLE -> "idle"; DrakoMood.CHEER -> "cheer"; DrakoMood.SLEEPY -> "sleep"; DrakoMood.SHY -> "shy"
}
