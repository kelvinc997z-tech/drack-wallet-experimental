package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CoupleSpace
import com.example.data.model.CoupleWallet
import com.example.data.model.FamilyGoal
import com.example.data.model.SerumaConstants
import com.example.data.model.SharedTransaction
import com.example.ui.screens.CoupleBottomBar
import com.example.ui.screens.CoupleCollaborationScreen
import com.example.ui.screens.CoupleDest
import com.example.ui.screens.CouplePairingScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Mode Berdua (bilah kaca / datar, tanpa chip dompet), bilah Pribadi datar di mode gelap, dan Profil akun
 * di atas wallpaper ramai (tema Liquid Glass). Hasil: JPEG di build/theme-shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class GlassReadShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val space = CoupleSpace(
        id = "c1", inviteCode = "DW-AB12CD34", partner1Uid = "u1", partner1Name = "Kelvin", partner1Role = "Suami",
        partner2Uid = "u2", partner2Name = "Nadia", partner2Role = "Istri", memberUids = listOf("u1", "u2"),
        partner1Income = 12_000_000.0, partner2Income = 8_000_000.0
    )
    private val now = System.currentTimeMillis()
    private val day = 86_400_000L
    private val txs = listOf(
        SharedTransaction("t1", "Gaji masuk kas", 6_000_000.0, "INCOME", "Gaji", wallet = "Kantong Bersama", paidByUid = "u1", paidByName = "Kelvin", dateMillis = now),
        SharedTransaction("t2", "Belanja bulanan", 1_250_000.0, "EXPENSE", "Kebutuhan Rumah Tangga", wallet = "Dapur", paidByUid = "u2", paidByName = "Nadia", dateMillis = now - day, splitType = "50_50"),
        SharedTransaction("t3", "Listrik & air", 650_000.0, "EXPENSE", "Tagihan", paidByUid = "u1", paidByName = "Kelvin", dateMillis = now - 2 * day, splitType = "FAIR_SHARE"),
    )
    private val goals = listOf(FamilyGoal("g1", "Liburan Bali", 15_000_000.0, 6_500_000.0, targetDateMillis = now + 90 * day))
    private val wallets = listOf(
        CoupleWallet("w1", "Kantong Bersama", "bk:bca", 0, initialBalance = 4_000_000, type = "BANK"),
        CoupleWallet("w2", "Dapur", "ew:gopay", 1, initialBalance = 500_000, type = "EWALLET"),
    )

    private fun capture(file: String) {
        rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        val dir = File(System.getProperty("theme.shots.dir") ?: "build/theme-shots").apply { mkdirs() }
        File(dir, "$file.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        assertTrue(File(dir, "$file.jpg").length() > 0)
    }

    private fun shell(dark: Boolean, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalIsDark provides dark) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) { content() }
            }
        }
        rule.waitForIdle()
    }

    private fun prep(dark: Boolean, glass: Boolean) {
        I18n.set(app, I18n.Lang.ID)
        AppPrefs.init(app)
        AppPrefs.chooseGlassFx(glass)
        ThemeState.init(app)
        ThemeState.setMode(app, if (dark) "dark" else "light")
    }

    private fun couple(dark: Boolean, glass: Boolean, file: String) {
        prep(dark, glass)
        val nav = com.example.ui.screens.CoupleNav.also { it.dest = CoupleDest.HOME }
        try {
            shell(dark) {
                GlassBackground {
                    val bd = rememberLayerBackdrop()
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
                            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                                CoupleTopBar(email = "pointz7777@gmail.com", onBack = {}, onToggleTheme = {}, onOpenReminders = {}, onOpenProfile = {})
                                CoupleCollaborationScreen(
                                    coupleSpace = space, myUid = "u1", sharedTransactions = txs, familyGoals = goals, groceries = emptyList(),
                                    financialHealth = SerumaConstants.calculateFinancialHealth(txs, goals),
                                    onAddSharedTransaction = { _, _, _, _, _, _, _ -> }, onDeleteSharedTransaction = {}, onAddReaction = { _, _ -> },
                                    onAddGoal = { _, _, _, _ -> }, onDepositGoal = { _, _ -> },
                                    onAddGrocery = { _, _, _, _ -> }, onToggleGrocery = { _, _ -> }, onDeleteGrocery = {},
                                    onInvitePartnerClick = {}, wallets = wallets, nav = nav, externalNav = true
                                )
                            }
                        }
                        val m = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                        if (glass) CoupleGlassNav(menuOpen = false, onMenuClick = {}, onTabPicked = {}, backdrop = bd, modifier = m)
                        else CoupleBottomBar(menuOpen = false, onMenuClick = {}, onTabPicked = {}, modifier = m)
                    }
                }
            }
            capture(file)
        } finally { AppPrefs.chooseGlassFx(true); ThemeState.setMode(app, "dark") }
    }

    @Test fun coupleGlassLight() = couple(false, true, "berdua-kaca-terang")
    @Test fun coupleGlassDark() = couple(true, true, "berdua-kaca-gelap")
    @Test fun coupleFlatLight() = couple(false, false, "berdua-datar-terang")
    @Test fun coupleFlatDark() = couple(true, false, "berdua-datar-gelap")

    @Test fun pairingDark() {
        prep(true, true)
        try {
            shell(true) {
                GlassBackground {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        CouplePairingScreen(accountLabel = "pointz7777@gmail.com", defaultName = "Kelvin", initialInviteCode = null, busy = false,
                            onCreateSpace = { _, _, _, _ -> }, onJoinSpace = { _, _, _, _ -> })
                    }
                }
            }
            capture("berdua-buat-ruang-gelap")
        } finally { ThemeState.setMode(app, "dark") }
    }

    /** Bilah Pribadi tanpa kaca, mode gelap: ikon tab aktif harus terlihat di atas gelembung krem. */
    @Test fun personalFlatNavDark() {
        prep(true, false)
        try {
            shell(true) {
                GlassBackground {
                    LiquidBulgeBottomBar(currentTab = 0, onTabSelected = {}, onFabClick = {}, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
                }
            }
            capture("nav-pribadi-datar-gelap")
        } finally { AppPrefs.chooseGlassFx(true); ThemeState.setMode(app, "dark") }
    }

    /** Profil akun di tema Liquid Glass (wallpaper berwarna), terang dan gelap. */
    private fun profile(dark: Boolean, file: String) {
        prep(dark, true)
        ThemeState.setCustom(app, THEMES.first { it.id == "lgfull" })
        if (dark) ThemeState.toggle(app, true)
        try {
            shell(dark) {
                GlassBackground {
                    Column(
                        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ProfileHeaderCard(
                            displayName = "Kelvin", email = "pointz7777@gmail.com", isVerified = true,
                            stats = listOf("Transaksi" to "128", "Rekening" to "4", "Hari" to "36"), onEditName = {}
                        )
                        SettingsGroup(tr("Tampilan & preferensi"), preferenceRows {})
                    }
                }
            }
            capture(file)
        } finally { ThemeState.setMode(app, "dark") }
    }

    @Test fun profileLiquidGlassLight() = profile(false, "profil-liquid-glass-terang")
    @Test fun profileLiquidGlassDark() = profile(true, "profil-liquid-glass-gelap")
}
