package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import org.robolectric.shadows.ShadowDialog
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.assertIsDisplayed
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Tab Rekening · Kantong · Investasi dengan lencana logo, plus tangkapan layar gelap/terang. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class AccountsShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val accs = listOf(
        AccountEntity(id = 1, name = "BCA", initialBalance = 0, type = "BANK", icon = "bk:bca") to 8_450_000L,
        AccountEntity(id = 2, name = "GoPay", initialBalance = 0, type = "EWALLET", icon = "ew:gopay") to 320_000L,
        AccountEntity(id = 3, name = "Dompet", initialBalance = 0, type = "TUNAI") to 150_000L,
        AccountEntity(id = 4, name = "Bibit", initialBalance = 0, type = "INVESTASI", icon = "iv:bibit") to 12_000_000L,
        AccountEntity(id = 5, name = "Emas Antam", initialBalance = 0, type = "INVESTASI", icon = "🪙") to 5_200_000L,
        AccountEntity(id = 6, name = "Lama", initialBalance = 0, type = "BANK", icon = "bk:hilang") to 10_000L,
    )

    private fun out(): File = File(System.getProperty("accounts.shots.dir") ?: "build/accounts-shots").apply { mkdirs() }
    private fun save(v: android.view.View, name: String) {
        rule.waitForIdle()
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        File(out(), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Harga contoh (bukan harga sungguhan): tes tidak memanggil jaringan. */
    private val sample = mapOf(
        "c:BTC" to Quote(1_520_000_000.0, 1.84, "IDR", 93_000.0), "c:ETH" to Quote(52_300_000.0, -0.92, "IDR", 3_200.0),
        "s:SPY" to Quote(9_820_000.0, 0.45, "USD", 601.0), "s:BBCA.JK" to Quote(9_875.0, -0.5, "IDR", 9_875.0)
    )

    private fun render(
        dark: Boolean,
        list: List<Pair<AccountEntity, Long>> = accs,
        holdings: List<HoldingEntity> = emptyList(),
        pockets: List<PocketUi> = emptyList()
    ) {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.isDark = dark
        val dao = AppDb.build(app).dao()
        kotlinx.coroutines.runBlocking { dao.clearHoldings(); dao.insertHoldings(holdings) }
        val vm = MainViewModel(app)
        val total = list.sumOf { it.second }
        val pocketTotal = pockets.sumOf { it.balance }
        val s = UiState(
            accounts = list, accountTotal = total, wealth = total + pocketTotal,
            pockets = pockets, pocketTotal = pocketTotal, pocketAllTime = pocketTotal,
            pocketMonthMove = pockets.sumOf { it.monthMove }
        )
        rule.setContent {
            CompositionLocalProvider(LocalIsDark provides dark, LocalSamplePrices provides sample) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = BankBlue, background = BankBg, surface = BankSurface) else lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(if (dark) BankBg else Color(0xFFF1F5F9))) {
                        AssetsScreen(s, vm, onMove = { _, _ -> }, onNew = {}, onOpenAccountDetail = { _, _ -> }, onOpenManageAccounts = {})
                    }
                }
            }
        }
    }

    private fun tabs(dark: Boolean) {
        val v = if (dark) "gelap" else "terang"
        try {
            render(dark, holdings = listOf(
                HoldingEntity(id = 1, kind = "CRYPTO", symbol = "BTC", qty = "0.0025", avgCost = 1_350_000_000),
                HoldingEntity(id = 2, kind = "ETF", symbol = "SPY", qty = "0.5", avgCost = 10_000_000)
            ))
            repeat(20) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }
            rule.waitForIdle()
            rule.onNodeWithText("Rekening (4)").assertExists()
            rule.onAllNodesWithContentDescription("BCA").assertCountEquals(1)
            rule.onAllNodesWithText("Bibit").assertCountEquals(0) // investasi tidak di tab Rekening
            save(rule.activity.window.decorView, "rekening-$v")
            rule.onNodeWithText("Investasi (2)").performClick()
            rule.onAllNodesWithText("GoPay").assertCountEquals(0)
            // subtotal investasi = akun investasi 17,2 jt + nilai pasar (BTC 3,8 jt + SPY 4,91 jt)
            rule.onNodeWithText("Rp 25.910.000").assertExists()
            rule.onNodeWithTag("holdings_total").assertExists()
            rule.onNodeWithTag("holding_BTC").assertExists()
            save(rule.activity.window.decorView, "investasi-$v")
            rule.onNodeWithTag("btn_add_holding").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("sym_ETH").performClick()
            rule.onNodeWithTag("holding_qty").performTextInput("0,5")
            rule.waitForIdle()
            rule.onNodeWithText("Nilai sekarang: Rp 26.150.000").assertExists() // 0,5 × 52,3 jt
            save((ShadowDialog.getLatestDialog() as android.app.Dialog).window!!.decorView, "aset-baru-$v")
            (ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed()
            rule.waitForIdle()
            rule.onNodeWithTag("assets_screen").performScrollToNode(hasText("Bibit"))
            rule.onAllNodesWithText("Bibit").assertCountEquals(1)
            save(rule.activity.window.decorView, "investasi-akun-$v")
            // Dialog tambah rekening tidak difoto: OutlinedTextField berlabel di AlertDialog tak pernah idle di Robolectric.
        } finally { ThemeState.isDark = true }
    }

    private fun pocketShots(dark: Boolean, customTheme: String = "") {
        val variant = if (customTheme.isNotEmpty()) customTheme else if (dark) "gelap" else "terang"
        val pockets = listOf(
            PocketUi(PocketEntity(id = 101, name = "Dana Darurat", goal = 10_000_000, color = 0xFF23956C), 6_500_000, 750_000, 6_500_000),
            PocketUi(PocketEntity(id = 102, name = "Liburan", goal = 5_000_000, color = 0xFF7158BC), 2_250_000, 500_000, 2_250_000)
        )
        try {
            ThemeState.customId = customTheme
            render(dark, pockets = pockets)
            if (customTheme.isNotEmpty()) {
                check(ThemeState.theme?.id == customTheme)
                rule.onNodeWithTag("section_toggle_rekening").assertIsDisplayed()
                rule.onNodeWithTag("account_card_1").assertIsDisplayed()
                save(rule.activity.window.decorView, "rekening-$variant")
                rule.onNodeWithTag("section_toggle_rekening").performClick()
                rule.onNodeWithTag("account_card_1").assertDoesNotExist()
                rule.onNodeWithText("Investasi (2)").performClick()
                rule.onNodeWithTag("assets_screen").performScrollToNode(hasTestTag("section_toggle_investasi"))
                rule.onNodeWithTag("section_toggle_investasi").assertExists()
                rule.onNodeWithTag("assets_screen").performScrollToIndex(0)
            }
            rule.onNodeWithText("Kantong (2)").performClick()
            rule.onNodeWithTag("pocket_total_card").assertIsDisplayed()
            save(rule.activity.window.decorView, "kantong-$variant")
            rule.onNodeWithTag("assets_screen").performScrollToIndex(7)
            rule.onNodeWithTag("pocket_card_102").assertIsDisplayed()
            save(rule.activity.window.decorView, "kantong-rincian-$variant")
        } finally {
            AppPrefs.setCollapsed("rekening", false)
            ThemeState.customId = ""
            ThemeState.isDark = true
        }
    }

    @Test fun pocketLight() = pocketShots(false)
    @Test fun pocketDark() = pocketShots(true)
    @Test fun assetsLayoutWithCustomTheme() = pocketShots(true, customTheme = "titik")

    @Test fun tabsDark() = tabs(true)
    @Test fun tabsLight() = tabs(false)

    /** Setelah memilih kartu, geser ke atas di atas kartu tetap menggulir halaman (tumpukan tidak menelan gesture). */
    @Test fun stackDoesNotBlockScroll() {
        try {
            render(true)
            rule.onNodeWithTag("account_card_1").performClick() // BCA naik ke depan
            rule.waitForIdle()
            val before = rule.onNodeWithTag("account_stack").fetchSemanticsNode().boundsInRoot.top
            rule.onNodeWithTag("account_card_1").performTouchInput { swipeUp() }
            rule.waitForIdle()
            val after = rule.onNodeWithTag("account_stack").fetchSemanticsNode().boundsInRoot.top
            assertTrue("halaman harus tergulir: $before → $after", after < before - 100)
            rule.onNodeWithTag("btn_manage_accounts").assertIsDisplayed()
        } finally { ThemeState.isDark = true }
    }

    @Test fun emptyInvestment() {
        try {
            render(false, accs.filter { AccountType.from(it.first.type) != AccountType.INVESTASI })
            rule.onNodeWithText("Investasi (0)").performClick()
            rule.onNodeWithTag("price_ticker").assertExists() // pita harga populer saat belum punya aset
            save(rule.activity.window.decorView, "investasi-kosong-terang")
            rule.onNodeWithTag("assets_screen").performScrollToNode(hasText("Belum ada akun investasi"))
            rule.onNodeWithText("Belum ada akun investasi").assertExists()
        } finally { ThemeState.isDark = true }
    }
}
