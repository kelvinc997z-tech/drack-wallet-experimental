package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * Blur di belakang teks dan lembar pada tema berlatar gambar (Thumbelina, Alam Live, Liquid Glass Penuh).
 *
 * Gambar latar diburamkan SEKALI di utas latar menjadi bitmap kecil. Tiap alas cukup menempel potongan bitmap itu
 * tepat di posisinya sendiri di layar, jadi tampak seperti kaca buram tanpa efek blur GPU per frame saat digulir.
 * Jalan di semua versi Android, termasuk mode ringan.
 */

/** Latar bergambar yang sudah buram, beserta posisi dan ukurannya di layar. */
class SceneryBlur internal constructor(private val source: State<ImageBitmap?>, internal val filter: ColorFilter?) {
    internal val image: ImageBitmap? get() = source.value
    internal var origin by mutableStateOf(Offset.Zero)
    internal var size by mutableStateOf(IntSize.Zero)
}

/** Null bila tema tidak berlatar gambar atau Efek kaca dimatikan. */
val LocalSceneryBlur = staticCompositionLocalOf<SceneryBlur?> { null }

/** true bila isi berdiri langsung di atas latar layar; false di dalam kartu, lembar, atau dialog (sudah punya alas). */
val LocalOnScenery = staticCompositionLocalOf { false }

/** Tema yang latarnya gambar ramai. */
fun isPictureTheme(): Boolean = ThemeState.theme?.fx.let { it == "flowers" || it == "nature" || it == "lgfull" }

/** Tema kustom dengan Efek kaca dimatikan: semua permukaan polos dan padat. */
fun solidTheme(): Boolean = ThemeState.theme != null && !AppPrefs.glassFx

/** Lapisan di atas gambar buram supaya teks terbaca: putih di mode terang, gelap di mode gelap. */
internal fun sceneryVeil(dark: Boolean): Color = if (dark) Color(0xFF0E0E12).copy(alpha = 0.58f) else Color.White.copy(alpha = 0.66f)

/** Tanda bahwa isi berada di dalam kartu atau lembar: judul di dalamnya tidak perlu alas sendiri. */
@Composable
fun OffScenery(content: @Composable () -> Unit) = CompositionLocalProvider(LocalOnScenery provides false, content = content)

/**
 * Alas blur membulat. [veil] menutupi gambar buram, [growV] melebarkan gambar alas ke atas dan bawah tanpa mengubah
 * ukuran tata letak. [cover] untuk isi yang masuk sambil bergerak: potongan gambarnya digeser supaya selalu menutup penuh. Posisi dibaca saat menggambar saja, jadi menggulir tidak menyusun ulang isi.
 */
@Composable
fun Modifier.sceneryPlate(radius: Dp, veil: Color = sceneryVeil(ThemeState.isDark), growV: Dp = 0.dp, topOnly: Boolean = false, rim: Boolean = true, cover: Boolean = false): Modifier {
    val t = ThemeState.theme ?: return this
    val scenery = LocalSceneryBlur.current
    val solid = if (solidTheme()) t.card else veil.compositeOver(t.card)
    var at by remember { mutableStateOf(Offset.Zero) }
    val line = if (t.dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.75f)
    return this
        .then(if (scenery == null) Modifier else Modifier.onGloballyPositioned { c -> if (c.isAttached) at = c.positionOnScreen() })
        .drawWithCache {
            val g = growV.toPx()
            val r = CornerRadius(radius.toPx().coerceAtMost(size.height / 2 + g))
            val none = CornerRadius.Zero
            val box = RoundRect(0f, -g, size.width, size.height + g, r, r, if (topOnly) none else r, if (topOnly) none else r)
            val path = Path().apply { addRoundRect(box) }
            onDrawBehind {
                val img = scenery?.image
                if (scenery == null || img == null || scenery.size.width <= 0) drawPath(path, solid)
                else clipPath(path) {
                    val o = (scenery.origin - at).let {
                        if (!cover) it else Offset(
                            it.x.coerceIn((size.width - scenery.size.width).coerceAtMost(0f), 0f),
                            it.y.coerceIn((size.height - scenery.size.height).coerceAtMost(0f), 0f)
                        )
                    }
                    drawImage(
                        img, dstOffset = IntOffset(o.x.roundToInt(), o.y.roundToInt()), dstSize = scenery.size,
                        colorFilter = scenery.filter, filterQuality = FilterQuality.Low
                    )
                    drawRect(veil, Offset(0f, -g), androidx.compose.ui.geometry.Size(size.width, size.height + g * 2))
                }
                if (rim && !solidTheme()) drawPath(path, line, style = Stroke(1.dp.toPx()))
            }
        }
}

/** Alas untuk teks lepas (judul, keterangan) di atas latar bergambar. Tema lain dan isi kartu: tidak berubah. */
@Composable
fun Modifier.textPlate(h: Dp = 12.dp, v: Dp = 4.dp, radius: Dp = 16.dp): Modifier =
    if (!isPictureTheme() || !LocalOnScenery.current) this
    else sceneryPlate(radius, growV = v).padding(horizontal = h)

/** Alas kontrol kecil (chip, kolom, tombol cepat) dengan [fill] biasa; di latar bergambar diganti blur supaya isinya terbaca. */
@Composable
fun Modifier.controlBase(shape: androidx.compose.ui.graphics.Shape, fill: Color): Modifier =
    if (isPictureTheme() && LocalOnScenery.current && LocalSceneryBlur.current != null) clip(shape).sceneryPlate(0.dp, rim = false)
    else clip(shape).background(fill)

/** Isian kartu kecil yang dibuat sendiri oleh layar (bukan GlassCard): di latar bergambar diberi alas kartu supaya isinya terbaca. */
@Composable
fun Modifier.cardBase(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val t = ThemeState.theme ?: return this
    if (!LocalOnScenery.current || (!isPictureTheme() && !solidTheme())) return this
    return clip(shape).background(t.card.copy(alpha = if (solidTheme()) 1f else 0.9f))
}
