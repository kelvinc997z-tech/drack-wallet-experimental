package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Kartu bulan ramping, form catat transaksi (kategori ringkas, tanggal + berulang dua kolom). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w390dp-h2200dp-xhdpi")
class SlimShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun monthCardDark() = shot(true, "month-card-gelap") { s, vm ->
        GlassCard(Modifier.fillMaxWidth()) {
            MonthNav(s, vm, compact = true)
        }
    }
    @Test fun iconSheet() = shot(false, "ikon-kategori-terang") { _, _ ->
        GlassCard(Modifier.fillMaxWidth()) {
            DEFAULT_CATEGORIES.chunked(3).forEach { row ->
                androidx.compose.foundation.layout.Row(Modifier.padding(8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp)) {
                    row.forEach { c -> AppIcon(c.icon, tint = c.color, size = 48.dp) }
                }
            }
        }
    }
    @Test fun homeLight() = shot(false, "beranda-terang") { s, vm -> HomeScreen(s = s, vm = vm, isDarkMode = false) }
    @Test fun homeDark() = shot(true, "beranda-gelap") { s, vm -> HomeScreen(s = s, vm = vm, isDarkMode = true) }
    @Test fun assetsLight() = shot(false, "aset-terang") { s, vm -> AssetsScreen(s = s, vm = vm, onMove = { _, _ -> }, onNew = {}, onOpenAccountDetail = { _, _ -> }, onOpenManageAccounts = {}) }
    @Test fun mutasiLight() = shot(false, "mutasi-terang") { s, vm -> MutasiScreen(s = s, vm = vm) }
    @Test fun analyticsLight() = shot(false, "analisis-terang") { s, vm -> ExpenseAnalyticsScreen(s = s, vm = vm) }
    @Test fun themesLight() = shot(false, "tema-terang") { _, _ -> PreferencesSection(onPickLanguage = {}) }
    @Test fun addFormDark() = shot(true, "form-catat-gelap") { s, vm -> ManualAddTxScreen(s = s, vm = vm, initialType = 0) }
    @Test fun addFormLight() = shot(false, "form-catat-terang") { s, vm -> ManualAddTxScreen(s = s, vm = vm, initialType = 0) }

    private fun shot(dark: Boolean, file: String, body: @androidx.compose.runtime.Composable (UiState, MainViewModel) -> Unit) {
        ThemeState.init(app)
        ThemeState.setMode(app, if (dark) "dark" else "light")
        try {
            val vm = MainViewModel(app)
            rule.setContent {
                val s by vm.state.collectAsState()
                CompositionLocalProvider(LocalIsDark provides dark) {
                    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme(), typography = FreshTypography) {
                        GlassBackground { Column(Modifier.fillMaxWidth().padding(16.dp)) { body(s, vm) } }
                    }
                }
            }
            rule.waitForIdle()
            val v = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            captureWindow(rule.activity.window, bmp)
            val dir = File(System.getProperty("slim.shots.dir") ?: "build/slim-shots").apply { mkdirs() }
            File(dir, "$file.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue(File(dir, "$file.png").length() > 0)
        } finally { ThemeState.setMode(app, "dark") }
    }
}
