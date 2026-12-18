package com.example.moneymanager

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Gulir Beranda, Mutasi, dan Aset frame demi frame dengan jam 60 Hz (16 ms per frame), per tema.
 * Tiap frame: gulir 40 px (sekitar 2.400 px/detik, gulir jari biasa), lalu satu frame.
 * Mencatat waktu kerja utas utama tiap frame ke build/scroll-frames.txt. Angka JVM, bukan HP:
 * dipakai untuk membandingkan tema dan sebelum/sesudah.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class ScrollFrameTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun reset() { NatureWeather.debugHour = null; ThemeState.setMode(app, "dark") }

    private fun seed() = runBlocking {
        val dao = AppDb.build(app).dao()
        val now = System.currentTimeMillis()
        dao.insertAccounts(listOf(
            AccountEntity(id = 720_001L, name = "BCA", initialBalance = 8_450_000L),
            AccountEntity(id = 720_002L, name = "GoPay", initialBalance = 1_250_000L, type = "EWALLET"),
            AccountEntity(id = 720_003L, name = "Tunai", initialBalance = 640_000L, type = "TUNAI")
        ))
        dao.insertTxs((0 until 300).map { i ->
            TxEntity(id = 620_000L + i, accountId = 720_001L + (i % 3), categoryId = if (i % 5 == 0) "sal" else "food",
                amount = 12_000L + i * 731L, type = if (i % 5 == 0) TxType.IN else TxType.OUT, note = "Transaksi $i", date = now - i * 3_600_000L)
        })
    }

    private val vertical = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    /** Gulir daftar utama yang terlihat dengan jari, 40 frame ke bawah; tiap frame: kerja utas utama + gambar ulang layar (ms). */
    private fun scroll(): List<Pair<Double, Double>> {
        val nodes = rule.onAllNodes(hasScrollAction() and vertical).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.boundsInRoot.height > 400f && it.boundsInRoot.top < 600f }
        val node = nodes.maxByOrNull { it.boundsInRoot.height } ?: return emptyList()
        val b = node.boundsInRoot
        val v = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        val root = rule.onAllNodes(androidx.compose.ui.test.isRoot())[0]
        val x = b.center.x; var y = b.bottom - 60f
        root.performTouchInput { down(androidx.compose.ui.geometry.Offset(x, y)) }
        val out = ArrayList<Pair<Double, Double>>()
        repeat(40) {
            val t0 = System.nanoTime()
            y -= 40f
            if (y < b.top + 60f) { root.performTouchInput { up() }; y = b.bottom - 60f; root.performTouchInput { down(androidx.compose.ui.geometry.Offset(x, y)) } }
            else root.performTouchInput { moveTo(androidx.compose.ui.geometry.Offset(x, y)) }
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            val t1 = System.nanoTime()
            captureWindow(rule.activity.window, bmp)
            val t2 = System.nanoTime()
            out += ((t1 - t0) / 1e6) to ((t2 - t1) / 1e6)
        }
        root.performTouchInput { up() }
        return out
    }

    private fun run(theme: String?, label: String) {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        AccountGate.required = false
        NatureWeather.debugHour = 11f
        if (theme == null) { ThemeState.setMode(app, "light"); AppPrefs.chooseGlassFx(true) }
        else ThemeState.setCustom(app, THEMES.first { it.id == theme })
        seed()
        val vm = MainViewModel(app)
        rule.setContent { DrackWalletApp(vm) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        val sb = StringBuilder()
        for (tab in listOf("beranda", "mutasi", "aset")) {
            rule.onNodeWithTag("nav_item_$tab").performClick()
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
            rule.mainClock.autoAdvance = false
            // Putaran 1 pemanasan (JIT), putaran 2 dicatat
            scroll()
            rule.mainClock.autoAdvance = true
            rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
            rule.onNodeWithTag("nav_item_$tab").performClick() // kembali ke atas bila didukung
            rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
            rule.mainClock.autoAdvance = false
            NatureMotion.draws = 0; NatureMotion.drawNs = 0
            val r = scroll()
            val nd = NatureMotion.draws; val nms = NatureMotion.drawNs / 1e6
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
            if (r.isEmpty()) { sb.append("$label $tab: tidak ada daftar gulir\n"); continue }
            val f = r.map { it.first + it.second }.sorted(); val d = r.map { it.second }.sorted()
            val p50 = f[f.size / 2]; val p90 = f[(f.size * 9) / 10]
            sb.append("$label $tab: median ${"%.1f".format(p50)} ms, p90 ${"%.1f".format(p90)} ms, terberat ${"%.1f".format(f.last())} ms, gambar median ${"%.1f".format(d[d.size / 2])} ms, frame >16 ms: ${f.count { it > 16.0 }}/${f.size}, adegan digambar ${nd}x (${"%.1f".format(nms)} ms)\n")
        }
        File("build").mkdirs()
        File("build/scroll-frames.txt").appendText(sb.toString())
        println(sb)
    }

    @Test fun alam() = run(NATURE_DAY_ID, "alam")

    /** Biaya satu kali menggambar adegan Alam (lebar 288 piksel) di utas pemanggil, median 20 kali setelah pemanasan. */
    @Test fun alamAdegan() {
        NatureWeather.debugHour = 11f
        rule.setContent { NatureBackdrop(androidx.compose.ui.Modifier.fillMaxSize()) }
        rule.waitForIdle()
        val ms = ArrayList<Double>()
        repeat(30) { i ->
            NatureMotion.draws = 0; NatureMotion.drawNs = 0
            NatureWeather.debugHour = 10f + i * 0.05f; NatureWeather.bumpForTest()
            rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            if (i >= 10 && NatureMotion.draws > 0) ms += NatureMotion.drawNs / 1e6 / NatureMotion.draws
        }
        ms.sort()
        val line = "alam adegan: satu gambar median ${"%.1f".format(ms[ms.size / 2])} ms, terberat ${"%.1f".format(ms.last())} ms (${ms.size} sampel)\n"
        File("build").mkdirs(); File("build/scroll-frames.txt").appendText(line); println(line)
    }

    @Test fun liquidGlass() = run("lgfull", "lgfull")
}
