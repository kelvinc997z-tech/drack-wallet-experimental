package com.example.moneymanager

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Latar Thumbelina (Kolam Senja), aplikasi utuh di ukuran HP. Hasil: build/theme-shots/thumbel-*.jpg
 * Hasil: berkas JPEG di build/theme-shots (supaya kecil).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class ThumbelinaArtShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    private fun seed() = runBlocking {
        val dao = AppDb.build(app).dao()
        val now = System.currentTimeMillis()
        dao.insertAccounts(listOf(
            AccountEntity(id = 700_001L, name = "BCA", initialBalance = 8_450_000L),
            AccountEntity(id = 700_002L, name = "GoPay", initialBalance = 1_250_000L, type = "EWALLET")
        ))
        dao.insertTxs(listOf(
            TxEntity(id = 600_001L, accountId = 700_001L, categoryId = "sal", amount = 9_500_000L, type = TxType.IN, note = "Gaji Desember", date = now - 86_400_000L * 3),
            TxEntity(id = 600_002L, accountId = 700_002L, categoryId = "food", amount = 48_000L, type = TxType.OUT, note = "Kopi susu", date = now - 3_600_000L)
        ))
    }

    private fun shot(id: String, file: String) {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        ThemeState.setCustom(app, THEMES.first { it.id == id })
        AccountGate.required = false
        seed()
        try {
            val vm = MainViewModel(app)
            rule.setContent { DrackWalletApp(vm) }
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(2500); rule.waitForIdle()
            val v = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            captureWindow(rule.activity.window, bmp)
            val dir = File(System.getProperty("theme.shots.dir") ?: "build/theme-shots").apply { mkdirs() }
            File(dir, "$file.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
            assertTrue(File(dir, "$file.jpg").length() > 0)
        } finally { ThemeState.customId = ""; ThemeState.setMode(app, "dark") }  // lepas Thumbelina dulu, setMode("dark") saja akan pindah ke Thumbelina Malam
    }

    @Test fun siang() = shot("thumbelina", "thumbel-siang")
    @Test fun malam() = shot("thumbelinamalam", "thumbel-malam")
}
