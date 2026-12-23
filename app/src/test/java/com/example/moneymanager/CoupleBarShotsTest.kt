package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CoupleSpace
import com.example.data.model.FamilyGoal
import com.example.data.model.GroceryItem
import com.example.data.model.SerumaConstants
import com.example.data.model.SharedTransaction
import com.example.data.model.CoupleWallet
import com.example.ui.screens.CoupleCollaborationScreen
import com.example.ui.screens.CoupleDest
import com.example.ui.screens.CoupleNavState
import com.example.ui.screens.coupleMenuItems
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.navigationBarsPadding
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Tangkapan Ruang Pasangan dengan bilah bawah aplikasi (tab Akun dan Menu). Hanya gambar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w390dp-h860dp-xxhdpi")
class CoupleBarShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val space = CoupleSpace(
        id = "c1", inviteCode = "DW-AB12CD34", partner1Uid = "u1", partner1Name = "Kelvin Tan", partner1Role = "Suami",
        partner2Uid = "u2", partner2Name = "Nadia", partner2Role = "Istri", memberUids = listOf("u1", "u2"),
        partner1Income = 12_000_000.0, partner2Income = 8_000_000.0
    )
    private val now = System.currentTimeMillis()
    private val day = 86_400_000L
    private val txs = listOf(
        SharedTransaction("t1", "Gaji masuk kas", 6_000_000.0, "INCOME", "Gaji", wallet = "Kantong Bersama", paidByUid = "u1", paidByName = "Kelvin Tan", dateMillis = now),
        SharedTransaction("t2", "Belanja bulanan", 1_250_000.0, "EXPENSE", "Kebutuhan Rumah Tangga", wallet = "Dapur", paidByUid = "u2", paidByName = "Nadia", dateMillis = now - day, splitType = "50_50"),
        SharedTransaction("t3", "Listrik & air", 650_000.0, "EXPENSE", "Tagihan", paidByUid = "u1", paidByName = "Kelvin Tan", dateMillis = now - 2 * day, splitType = "FAIR_SHARE"),
    )
    private val goals = listOf(
        FamilyGoal("g1", "Liburan Bali", 15_000_000.0, 6_500_000.0, targetDateMillis = now + 90 * day),
        FamilyGoal("g2", "Dana darurat", 30_000_000.0, 30_000_000.0),
    )
    private val groceries = listOf(GroceryItem("i1", "Beras 5 kg", addedByName = "Nadia"), GroceryItem("i3", "Sabun cuci", addedByName = "Kelvin Tan"))

    private val wallets = listOf(
        CoupleWallet("w1", "Kantong Bersama", "bk:bca", 0, initialBalance = 4_000_000, type = "BANK"),
        CoupleWallet("w2", "Dapur", "ew:gopay", 1, initialBalance = 500_000, type = "EWALLET"),
        CoupleWallet("w3", "Tabungan Liburan", "", 2, initialBalance = 2_000_000, type = "TABUNGAN"),
    )

    @Test fun akun() = run(false, "couple-akun-terang", CoupleDest.ACCOUNT, false)
    @Test fun akunGelap() = run(true, "couple-akun-gelap", CoupleDest.ACCOUNT, false)
    @Test fun menu() = run(false, "couple-menu-terang", CoupleDest.HOME, true)
    @Test fun berandaThumb() = run(false, "couple-beranda-thumbelina", CoupleDest.HOME, false, thumb = true)

    /** Efek kaca mati: kartu dan tombol cepat Berdua padat, gambar latar tidak tembus. */
    @Test fun berandaThumbPolos() {
        run(false, "couple-beranda-thumbelina-polos", CoupleDest.HOME, false, thumb = true, glass = false) { bmp ->
            val card = ThemeState.theme!!.card.toArgb()
            for (tag in listOf("card_paired", "home_balance", "home_qa_add")) {
                val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
                val y = b.center.y.toInt()
                // Beberapa titik di tepi kiri kartu (di luar isi) harus persis warna kartu
                assertTrue("$tag masih tembus pandang", listOf(0.02f, 0.03f).all { f -> bmp.getPixel((b.left + b.width * f + 6).toInt(), y) == card })
            }
        }
    }

    private fun run(dark: Boolean, file: String, dest: CoupleDest, menuOpen: Boolean, thumb: Boolean = false, glass: Boolean = true, check: (Bitmap) -> Unit = {}) {
        AppPrefs.init(app); AppPrefs.chooseGlassFx(glass)
        ThemeState.init(app)
        ThemeState.setMode(app, if (dark) "dark" else "light")
        if (thumb) ThemeState.setCustom(app, THEMES.first { it.id == "thumbelina" })
        I18n.set(app, I18n.Lang.ID)
        val nav = com.example.ui.screens.CoupleNav.also { it.dest = dest }
        try {
            rule.setContent {
                CompositionLocalProvider(LocalIsDark provides dark) {
                    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                        GlassBackground {
                            Box(Modifier.fillMaxSize()) {
                                CoupleCollaborationScreen(
                                    coupleSpace = space, myUid = "u1", sharedTransactions = txs, familyGoals = goals, groceries = groceries,
                                    financialHealth = SerumaConstants.calculateFinancialHealth(txs, goals),
                                    onAddSharedTransaction = { _, _, _, _, _, _, _ -> }, onDeleteSharedTransaction = {}, onAddReaction = { _, _ -> },
                                    onAddGoal = { _, _, _, _ -> }, onDepositGoal = { _, _ -> },
                                    onAddGrocery = { _, _, _, _ -> }, onToggleGrocery = { _, _ -> }, onDeleteGrocery = {},
                                    onInvitePartnerClick = {}, wallets = wallets, nav = nav, externalNav = true
                                )
                                CardDealMenu(visible = menuOpen, currentTab = -1, onDismiss = {}, onSelect = {}, items = coupleMenuItems())
                                com.example.moneymanager.CoupleGlassNav(menuOpen = menuOpen, onMenuClick = {}, onTabPicked = {}, solid = !glass, backdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop(), modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
                            }
                        }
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
            check(bmp)
        } finally { AppPrefs.chooseGlassFx(true); ThemeState.setMode(app, "dark") }
    }
}
