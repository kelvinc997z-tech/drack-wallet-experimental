package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pita harga berjalan: di Beranda (bila Pita harga pasar nyala) dan di tab Investasi halaman Aset. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class PitaShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val sample = mapOf(
        "c:BTC" to Quote(1_520_000_000.0, 1.84, "IDR", 93_000.0), "c:ETH" to Quote(52_300_000.0, -0.92, "IDR", 3_200.0),
        "c:SOL" to Quote(3_100_000.0, 2.4, "IDR", 190.0), "g:XAU" to Quote(1_910_000.0, 0.3, "IDR", null),
        "fx:USD" to Quote(16_400.0, 0.1, "IDR", 16_400.0), "s:SPY" to Quote(9_820_000.0, 0.45, "USD", 601.0)
    )

    private fun capture(file: String) {
        rule.mainClock.advanceTimeBy(2500); rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        val dir = File("build/theme-shots").apply { mkdirs() }
        File(dir, "$file.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test fun pita() {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        ThemeState.setMode(app, "light")
        AccountGate.required = false
        AppPrefs.chooseTickerOn(true)
        try {
            val vm = MainViewModel(app)
            rule.setContent { CompositionLocalProvider(LocalSamplePrices provides sample) { DrackWalletApp(vm) } }
            rule.waitForIdle()
            rule.onNodeWithTag("home_ticker").assertExists()
            capture("pita-1-beranda")
            rule.onNodeWithTag("nav_item_aset").performClick(); rule.waitForIdle()
            rule.onNodeWithText("Investasi", substring = true).performClick(); rule.waitForIdle()
            capture("pita-2-aset-investasi")
        } finally { AppPrefs.chooseTickerOn(false); ThemeState.setMode(app, "dark") }
    }
}
