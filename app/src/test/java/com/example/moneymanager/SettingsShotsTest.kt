package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Halaman pengaturan (Tampilan, Beranda, Bahasa): pilihan tersimpan + tangkapan layar terang/gelap. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h1400dp-xxhdpi")
class SettingsShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private var route by androidx.compose.runtime.mutableStateOf(SettingsRoute.MODE)

    /** Menggambar halaman pengaturan [route] langsung (jendela dialog tidak ikut tertangkap kamera uji). */
    private fun render() {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        rule.setContent {
            val dark = ThemeState.isDark
            CompositionLocalProvider(LocalIsDark provides dark) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = BankBlue, background = BankBg, surface = BankSurface) else lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(if (dark) BankBg else Color(0xFFF1F5F9))) {
                        SettingsPage(route, open = { route = it }, back = {})
                    }
                }
            }
        }
    }
    private fun go(r: String) { route = r; rule.waitForIdle() }

    private fun save(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        val dir = File(System.getProperty("accounts.shots.dir") ?: "build/settings-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun choicesPersistAndShots() {
        try {
            render()
            go(SettingsRoute.MODE)
            rule.onNodeWithTag("theme_dark").performClick()
            assertEquals("dark", ThemeState.mode)
            save("pengaturan-gelap")
            rule.onNodeWithTag("theme_twotone").performClick()
            assertEquals("twotone", ThemeState.mode)
            assertEquals(true, ThemePreference(app).twoTone)
            // Tema kustom: tema karakter tersimpan dan mode mengikuti tema; mode bawaan melepasnya lagi
            // Tema kustom sekarang di Mode tampilan: baris di bawah mode standar membuka pop up
            assertEquals(0, rule.onAllNodesWithTag("custom_theme_sheet").fetchSemanticsNodes().size)
            rule.onNodeWithTag("pref_custom_theme").performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("custom_theme_sheet").assertExists()
            rule.onNodeWithTag("theme_stroberi").performScrollTo().performClick()
            assertEquals("custom", ThemeState.mode)
            assertEquals("stroberi", ThemePreference(app).custom)
            assertEquals(false, ThemeState.isDark)
            save("pengaturan-tema-stroberi")
            rule.onNodeWithTag("theme_rainbow").performScrollTo().performClick()
            assertEquals("rainbow", ThemeState.theme?.fx)
            save("pengaturan-tema-rainbow")
            rule.onNodeWithTag("theme_thumbelina").performScrollTo().performClick()
            assertEquals("flowers", ThemeState.theme?.fx)
            save("pengaturan-tema-thumbelina")
            go(SettingsRoute.ANIMASI)
            go(SettingsRoute.MODE)
            rule.onNodeWithTag("theme_twotone").performScrollTo().performClick()
            assertEquals("twotone", ThemeState.mode)
            assertEquals("", ThemePreference(app).custom)
            go(SettingsRoute.ANIMASI)
            rule.onNodeWithTag("anim_fast").performScrollTo().performClick()
            assertEquals("fast", AppPrefs.animation); assertEquals(0.5f, AppPrefs.animScale)
            go(SettingsRoute.SUARA)
            rule.onNodeWithTag("voice_en").performScrollTo().performClick()
            assertEquals("en", AppPrefs.voiceLang)
            go(SettingsRoute.BERANDA)
            rule.onNodeWithTag("ticker_motion_still").performScrollTo().performClick()
            assertEquals(false, AppPrefs.tickerMove)
            go(SettingsRoute.BERANDA)
            rule.onNodeWithTag("pref_ticker").performScrollTo().performClick()
            assertEquals(true, AppPrefs.tickerOn)
            rule.onNodeWithTag("pref_streak").performScrollTo().performClick()
            assertEquals(false, AppPrefs.showStreak)
            rule.onNodeWithTag("pref_streak").performClick()
            assertEquals(true, AppPrefs.showStreak)
            go(SettingsRoute.TAMPILAN)
            rule.onNodeWithTag("icon_style_color").performScrollTo().performClick()
            assertEquals("color", AppPrefs.iconStyle)
            rule.onNodeWithTag("icon_style_line").performScrollTo().performClick()
            assertEquals("line", AppPrefs.iconStyle)
            go(SettingsRoute.KACA)
            rule.onNodeWithTag("perf_on").performScrollTo().performClick()
            assertEquals("on", AppPrefs.perfMode); assertEquals(true, Perf.lite)
            rule.onNodeWithTag("perf_off").performScrollTo().performClick()
            assertEquals(false, Perf.lite)
            rule.onNodeWithTag("perf_auto").performScrollTo().performClick()
            assertEquals("auto", AppPrefs.perfMode)
            go(SettingsRoute.MODE)
            rule.onNodeWithTag("theme_light").performClick()
            save("pengaturan-terang")
        } finally {
            ThemeState.setMode(app, "dark"); AppPrefs.chooseAnimation("fast"); AppPrefs.chooseVoiceLang("id")
            AppPrefs.chooseTickerMove(true); AppPrefs.chooseNavGlass(true); AppPrefs.chooseTickerOn(false); ThemeState.isDark = true
            AppPrefs.chooseShowStreak(true); AppPrefs.chooseIconStyle("line"); AppPrefs.choosePerfMode("auto")
        }
    }
}
