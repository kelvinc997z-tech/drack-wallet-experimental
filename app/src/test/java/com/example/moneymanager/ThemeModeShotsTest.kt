package com.example.moneymanager

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** Beranda tiap tema kustom dalam mode terang dan gelap (lewat tombol terang/gelap). Untuk dicek mata. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class ThemeModeShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun reset() { ThemeState.setMode(app, "dark") }

    private fun seed() = runBlocking {
        val dao = AppDb.build(app).dao()
        val now = System.currentTimeMillis()
        dao.insertAccounts(listOf(AccountEntity(id = 700_001L, name = "BCA", initialBalance = 8_450_000L), AccountEntity(id = 700_002L, name = "GoPay", initialBalance = 1_250_000L, type = "EWALLET")))
        dao.insertTxs(listOf(
            TxEntity(id = 600_001L, accountId = 700_001L, categoryId = "sal", amount = 9_500_000L, type = TxType.IN, note = "Gaji Desember", date = now - 86_400_000L * 3),
            TxEntity(id = 600_002L, accountId = 700_002L, categoryId = "food", amount = 48_000L, type = TxType.OUT, note = "Kopi susu", date = now - 3_600_000L)
        ))
    }

    private fun shot(id: String, dark: Boolean) {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        AccountGate.required = false
        ThemeState.setCustom(app, THEMES.first { it.id == id })
        ThemeState.toggle(app, dark)
        seed()
        val vm = MainViewModel(app)
        rule.setContent { DrackWalletApp(vm) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(2500); rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        val dir = File("build/mode-shots").apply { mkdirs() }
        File(dir, "$id-${if (dark) "gelap" else "terang"}.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test fun stroberiT() = shot("stroberi", false)
    @Test fun stroberiG() = shot("stroberi", true)
    @Test fun matchaT() = shot("matcha", false)
    @Test fun matchaG() = shot("matcha", true)
    @Test fun bobaT() = shot("boba", false)
    @Test fun bobaG() = shot("boba", true)
    @Test fun kapasT() = shot("kapas", false)
    @Test fun kapasG() = shot("kapas", true)
    @Test fun rainbowT() = shot("rainbow", false)
    @Test fun rainbowG() = shot("rainbow", true)
    @Test fun lgfullT() = shot("lgfull", false)
    @Test fun lgfullG() = shot("lgfull", true)
    @Test fun thumbelinaT() = shot("thumbelina", false)
    @Test fun thumbelinaG() = shot("thumbelina", true)
    @Test fun alamT() = shot(NATURE_DAY_ID, false)
    @Test fun alamG() = shot(NATURE_DAY_ID, true)
    @Test fun titikT() = shot("titik", false)
    @Test fun titikG() = shot("titik", true)
}
