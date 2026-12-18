package com.example.moneymanager

import android.app.Application
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pindah tab di tema Liquid Glass Penuh, frame demi frame dengan jam 60 Hz (16 ms per frame).
 * Mencatat waktu kerja utas utama (komposisi + tata letak) tiap frame ke build/tab-frames.txt.
 * Angka JVM bukan angka HP, tapi cukup untuk membandingkan sebelum dan sesudah.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class TabSwitchFrameTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun reset() { ThemeState.setMode(app, "dark") }

    private fun seed() = runBlocking {
        val dao = AppDb.build(app).dao()
        val now = System.currentTimeMillis()
        dao.insertAccounts(listOf(AccountEntity(id = 710_001L, name = "BCA", initialBalance = 8_450_000L), AccountEntity(id = 710_002L, name = "GoPay", initialBalance = 1_250_000L, type = "EWALLET")))
        dao.insertTxs((0 until 300).map { i ->
            TxEntity(id = 610_000L + i, accountId = if (i % 3 == 0) 710_002L else 710_001L, categoryId = if (i % 5 == 0) "sal" else "food",
                amount = 12_000L + i * 731L, type = if (i % 5 == 0) TxType.IN else TxType.OUT, note = "Transaksi $i", date = now - i * 3_600_000L * 5)
        })
    }

    /** Ketuk satu tab, lalu jalankan 24 frame (384 ms) dan kembalikan lama kerja tiap frame dalam ms. */
    private fun switchTo(tag: String): List<Double> {
        val frames = ArrayList<Double>()
        var t0 = System.nanoTime()
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
        frames += (System.nanoTime() - t0) / 1e6
        repeat(24) {
            t0 = System.nanoTime()
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            frames += (System.nanoTime() - t0) / 1e6
        }
        return frames
    }

    @Test fun liquidGlassTabSwitch() {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        AccountGate.required = false
        ThemeState.setCustom(app, THEMES.first { it.id == "lgfull" })
        seed()
        val vm = MainViewModel(app)
        rule.setContent { DrackWalletApp(vm) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val order = listOf("nav_item_mutasi", "nav_item_aset", "nav_item_utang", "nav_item_beranda")
        val out = StringBuilder()
        // Putaran 1: tiap tab pertama kali dibuka. Putaran 2 dan 3: tab yang sudah pernah dibuka.
        for (round in 1..3) for (tag in order) {
            val f = switchTo(tag)
            rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
            out.append("putaran $round ${tag.removePrefix("nav_item_")}: frame ketuk ${"%.1f".format(f[0])} ms, frame berikut ${"%.1f".format(f[1])} ms, terberat ${"%.1f".format(f.max())} ms, total ${"%.0f".format(f.sum())} ms, frame >16 ms: ${f.count { it > 16.0 }}\n")
        }
        File("build").mkdirs()
        File("build/tab-frames.txt").writeText(out.toString())
        println(out)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertTrue(rule.onNodeWithTag("liquid_glass_nav").fetchSemanticsNode().layoutInfo.isPlaced)
    }
}
