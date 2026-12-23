package com.example.moneymanager

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId

/**
 * Wadah semua layar aplikasi dengan perpindahan yang ringan:
 * - Layar utama ([KEPT]: Beranda, Mutasi, Analisis, Aset, Utang, Ruang Pasangan) tetap hidup setelah dibuka,
 *   jadi pindah tab tidak lagi membangun layar dari nol pada frame pertama animasi (sumber jeda dan patah).
 * - Layar lain (Catat, Akun, Pengingat, dst.) dibuang setelah ditinggalkan, seperti sebelumnya.
 * - Transisi hanya memudarkan lapisan (tahap gambar): tanpa komposisi ulang dan tanpa tata letak ulang tiap frame,
 *   dan durasinya waktu nyata yang sama di 60, 90 dan 120 Hz.
 * - Setelah aplikasi diam sebentar, tab utama yang belum dibuka disiapkan satu per satu ([prewarm]).
 */
object TabHost {
    val KEPT = setOf(0, 1, 2, 3, 7, 10)
    /** Disiapkan di belakang setelah aplikasi terbuka (Ruang Pasangan tidak, karena memulai sinkron akun). */
    val PREWARM = listOf(1, 3, 10, 2)
    /** Layar baru muncul dalam 180 ms, layar lama hilang dalam 90 ms pertama. */
    const val ENTER_MS = 180
    const val EXIT_MS = 90

    fun kept(t: Int) = t in KEPT

    /** Transparansi layar baru dan layar lama untuk kemajuan [p] (0..1) transisi. */
    fun enterAlpha(p: Float) = p.coerceIn(0f, 1f)
    fun exitAlpha(p: Float) = (1f - p * ENTER_MS / EXIT_MS.toFloat()).coerceIn(0f, 1f)

    /**
     * Layar yang dirangkai: layar utama yang pernah dibuka atau disiapkan, layar sekarang,
     * dan layar lama selama transisi masih berjalan. Urutan tetap supaya rangkaian tidak dibangun ulang.
     */
    fun composed(visited: Collection<Int>, current: Int, leaving: Int?): List<Int> {
        val out = LinkedHashSet<Int>()
        visited.filterTo(out) { kept(it) }
        out += current
        if (leaving != null) out += leaving
        return out.toList()
    }
}

private class TabSwitch(val from: Int?, val progress: Animatable<Float, *>) {
    var done by mutableStateOf(from == null)
}

@Composable
fun TabHostContent(
    current: Int,
    reduceMotion: Boolean,
    prewarm: Boolean,
    modifier: Modifier = Modifier,
    screen: @Composable (Int) -> Unit
) {
    // Layar yang pernah dibuka pengguna (bukan state: hanya berubah ketika [current] berubah)
    val visited = remember { LinkedHashSet<Int>() }
    // Layar yang hanya disiapkan di belakang dan belum pernah dibuka, untuk tema sekarang. Ganti tema membuangnya
    // alih-alih menyusun ulang semuanya di frame yang sama; isinya belum disentuh, jadi tidak ada yang hilang.
    val look = Triple(ThemeState.customId, ThemeState.isDark, ThemeState.modeOverride)
    var warm by remember(look) { mutableStateOf(emptySet<Int>()) }
    val last = remember { IntArray(1) { current } }
    val switch = remember(current) {
        val from = last[0].takeIf { it != current }
        last[0] = current
        val animate = from != null && !reduceMotion && AppPrefs.animScale > 0f
        TabSwitch(if (animate) from else null, Animatable(if (animate) 0f else 1f))
    }
    LaunchedEffect(switch) {
        if (!switch.done) {
            val ms = (TabHost.ENTER_MS * AppPrefs.animScale).toInt().coerceAtLeast(1)
            switch.progress.animateTo(1f, tween(ms, easing = EaseOutEntrance))
            switch.done = true
        }
    }
    val opening = remember { booleanArrayOf(true) }
    if (prewarm) LaunchedEffect(look) {
        // Setelah ganti tema ditunggu lebih lama supaya tidak mengganggu animasi dan ketukan berikutnya
        kotlinx.coroutines.delay(if (opening[0]) 1200 else 3000); opening[0] = false
        for (t in TabHost.PREWARM) {
            if (t !in visited) { warm = warm + t; kotlinx.coroutines.delay(350) }
        }
    }
    if (TabHost.kept(current)) visited += current
    val leaving = switch.from.takeIf { !switch.done }
    val ids = TabHost.composed(visited + warm, current, leaving)
    // Layar tersembunyi tidak boleh menangkap tombol Back (mis. Ruang Pasangan yang tetap hidup di belakang Beranda):
    // mereka mendapat penerus Back sendiri yang tidak tersambung; saat tampil lagi, BackHandler-nya terdaftar ulang.
    val realBack = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val idleBack = remember(lifecycleOwner) {
        object : androidx.activity.OnBackPressedDispatcherOwner {
            override val onBackPressedDispatcher = androidx.activity.OnBackPressedDispatcher()
            override val lifecycle get() = lifecycleOwner.lifecycle
        }
    }

    Layout(
        modifier = modifier,
        content = {
            for (t in ids) key(t) {
                androidx.compose.foundation.layout.Box(
                    Modifier.layoutId(t).graphicsLayer {
                        val p = switch.progress.value
                        alpha = when (t) {
                            current -> if (switch.from == null) 1f else TabHost.enterAlpha(p)
                            switch.from -> TabHost.exitAlpha(p)
                            else -> 1f
                        }
                    }
                ) {
                    val owner = if (t == current || realBack == null) realBack else idleBack
                    if (owner != null) androidx.compose.runtime.CompositionLocalProvider(
                        androidx.activity.compose.LocalOnBackPressedDispatcherOwner provides owner
                    ) { screen(t) } else screen(t)
                }
            }
        }
    ) { measurables, constraints ->
        // Semua layar diukur (layar tersembunyi tetap siap, dan hanya diukur ulang bila isinya berubah),
        // tapi hanya layar sekarang dan layar lama yang sedang memudar yang ditempatkan dan digambar.
        val placeables = measurables.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            measurables.forEachIndexed { i, m ->
                when (m.layoutId) {
                    leaving -> placeables[i].place(0, 0, zIndex = 0f)
                    current -> placeables[i].place(0, 0, zIndex = 1f)
                }
            }
        }
    }
}

/** Tetap disusun dan diukur, tapi hanya ditempatkan (digambar, bisa disentuh, dibaca TalkBack) bila [shown]. */
internal fun Modifier.placedWhen(shown: Boolean): Modifier = this.then(Modifier.layout { m, c ->
    val p = m.measure(c)
    layout(p.width, p.height) { if (shown) p.place(0, 0) }
})
