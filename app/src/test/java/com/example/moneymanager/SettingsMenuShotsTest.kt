package com.example.moneymanager

import android.app.Application
import android.graphics.Bitmap
import android.view.Window
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/**
 * Profil akun sebagai daftar menu: setiap baris membuka halamannya sendiri lalu kembali.
 * Juga tangkapan layar menu utama + tiap halaman (terang/gelap), gaya ikon Garis/Berwarna,
 * dan Beranda dengan streak disembunyikan.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class SettingsMenuShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    private fun seed() = runBlocking {
        val dao = AppDb.build(app).dao()
        val now = System.currentTimeMillis()
        dao.insertAccounts(listOf(
            AccountEntity(id = 710_001L, name = "BCA", initialBalance = 8_450_000L),
            AccountEntity(id = 710_002L, name = "GoPay", initialBalance = 1_250_000L, type = "EWALLET")
        ))
        dao.insertTxs(listOf(
            TxEntity(id = 610_001L, accountId = 710_001L, categoryId = "sal", amount = 9_500_000L, type = TxType.IN, note = "Gaji", date = now - 86_400_000L * 2),
            TxEntity(id = 610_002L, accountId = 710_002L, categoryId = "food", amount = 48_000L, type = TxType.OUT, note = "Kopi", date = now - 3_600_000L)
        ))
    }

    private var restore: androidx.compose.ui.test.junit4.StateRestorationTester? = null

    private fun start(dark: Boolean) {
        I18n.set(app, I18n.Lang.ID)
        AppPrefs.init(app)
        ThemeState.init(app)
        ThemeState.setMode(app, if (dark) "dark" else "light")
        AccountGate.required = false
        seed()
        val vm = MainViewModel(app)
        restore = androidx.compose.ui.test.junit4.StateRestorationTester(rule).also { it.setContent { DrackWalletApp(vm) } }
        rule.waitForIdle()
    }

    private fun click(tag: String) {
        rule.onNodeWithTag(tag).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.waitForIdle()
    }

    private fun openProfile() {
        click("btn_top_profile")
        // Lihat catatan ThemeShotsTest: bangun ulang tanpa transisi supaya gambar sama dengan tampilan diam
        restore!!.emulateSavedInstanceStateRestore(); rule.waitForIdle()
    }

    /** Gulir Profil akun sampai menu pengaturan memenuhi layar (formulir masuk ada di atasnya saat belum masuk). */
    private fun scrollToMenu() {
        rule.onNode(hasScrollAction() and hasAnyDescendant(hasTestTag("pref_tentang")))
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 20_000f) }
        rule.waitForIdle()
    }

    private fun write(window: Window, file: String) {
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        val v = window.decorView
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        captureWindow(window, bmp)
        val dir = File(System.getProperty("theme.shots.dir") ?: "build/theme-shots").apply { mkdirs() }
        File(dir, "$file.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        assertTrue(File(dir, "$file.jpg").length() > 0)
    }

    private fun capture(file: String) = write(rule.activity.window, file)
    private fun captureDialog(file: String) = write(ShadowDialog.getLatestDialog().window!!, file)

    private fun back(pageTag: String) {
        rule.onNode(hasContentDescription("Kembali") and hasAnyAncestor(hasTestTag(pageTag))).performClick(); rule.waitForIdle()
        rule.onNodeWithTag(pageTag).assertDoesNotExist()
    }

    /** Menu utama lalu setiap halaman, dibuka dan ditutup lagi. */
    private fun menu(dark: Boolean, t: String) {
        start(dark)
        try {
            openProfile()
            scrollToMenu()
            capture("pengaturan-$t-0-menu")
            rule.onNodeWithTag("btn_sign_out").assertDoesNotExist() // belum masuk akun: tanpa baris Keluar
            val pages = listOf(
                "pref_tampilan" to "tampilan", "pref_beranda" to "beranda", "pref_bahasa" to "bahasa",
                "pref_catat" to "catat", "pref_keamanan" to "keamanan", "pref_data" to "data",
                "pref_pro" to "pro", "pref_tentang" to "tentang"
            )
            pages.forEachIndexed { i, (row, page) ->
                rule.onNodeWithTag(row).performScrollTo().performClick(); rule.waitForIdle()
                rule.onNodeWithTag("settings_page_$page").assertExists()
                captureDialog("pengaturan-$t-${i + 1}-$page")
                back("settings_page_$page")
            }
            // Halaman dalam: Tampilan > Warna
            rule.onNodeWithTag("pref_tampilan").performScrollTo().performClick(); rule.waitForIdle()
            rule.onNodeWithTag("pref_palette").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("settings_page_warna").assertExists()
            captureDialog("pengaturan-$t-9-warna")
            back("settings_page_warna")
            rule.onNodeWithTag("settings_page_tampilan").assertExists()
        } finally { ThemeState.setMode(app, "dark") }
    }

    @Test fun menuLight() = menu(false, "terang")
    @Test fun menuDark() = menu(true, "gelap")

    /** Material You dipilih lewat Tampilan > Warna tetap terpilih (tidak kembali ke Netral). */
    @Test fun materialYouStaysSelected() {
        start(false)
        try {
            openProfile()
            rule.onNodeWithTag("pref_tampilan").performScrollTo().performClick(); rule.waitForIdle()
            rule.onNodeWithTag("pref_palette").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("palette_you").performClick(); rule.waitForIdle()
            assertEquals(FreshSchemes.YOU_ID, FreshSchemes.active.id)
            assertEquals(FreshSchemes.YOU_ID, AppPrefs.palette)
            back("settings_page_warna")
            back("settings_page_tampilan")
            assertEquals(FreshSchemes.YOU_ID, FreshSchemes.active.id)
        } finally { AppPrefs.choosePalette("netral"); ThemeState.setMode(app, "dark") }
    }

    /** Gaya ikon: Garis (ikut warna tema) dan Berwarna, di beberapa warna. */
    private fun icons(style: String, palette: String, dark: Boolean, file: String, glass: Boolean = false) {
        AppPrefs.init(app)
        AppPrefs.chooseIconStyle(style)
        if (palette == FreshSchemes.YOU_ID) FreshSchemes.loadDynamic(app)
        AppPrefs.choosePalette(palette)
        start(dark)
        if (glass) { ThemeState.setCustom(app, THEMES.first { it.id == "lgfull" }); rule.waitForIdle() }
        try {
            openProfile()
            scrollToMenu()
            capture(file)
        } finally { AppPrefs.chooseIconStyle("line"); AppPrefs.choosePalette("netral"); ThemeState.setMode(app, "dark") }
    }

    @Test fun iconsColorLight() = icons("color", "netral", false, "ikon-berwarna-terang")
    @Test fun iconsLineMint() = icons("line", "mint", false, "ikon-garis-mint-terang")
    @Test fun iconsColorGlass() = icons("color", "netral", false, "ikon-berwarna-kaca", glass = true)
    @Test fun iconsLineGlass() = icons("line", "netral", true, "ikon-garis-kaca", glass = true)
    @Test fun iconsLineYouDark() = icons("line", FreshSchemes.YOU_ID, true, "ikon-garis-material-you-gelap")

    /** Streak disembunyikan dari Pengaturan > Beranda. */
    @Test fun berandaStreakHidden() {
        AppPrefs.init(app)
        AppPrefs.chooseShowStreak(false)
        try {
            start(false)
            rule.onNodeWithTag("streak_badge").assertDoesNotExist()
            capture("beranda-streak-sembunyi-terang")
        } finally { AppPrefs.chooseShowStreak(true); ThemeState.setMode(app, "dark") }
    }

    /** Mode tampilan: mode standar, lalu baris Tema kustom yang membuka pop up daftar tema. */
    private fun modeSheet(dark: Boolean, t: String) {
        start(dark)
        try {
            openProfile()
            rule.onNodeWithTag("pref_tampilan").performScrollTo().performClick(); rule.waitForIdle()
            rule.onNodeWithTag("pref_custom_theme").assertDoesNotExist() // tidak lagi di Tampilan
            rule.onNodeWithTag("pref_theme").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("settings_page_mode").assertExists()
            captureDialog("mode-$t-1-halaman")
            rule.onNodeWithTag("pref_custom_theme").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("custom_theme_sheet").assertExists()
            captureDialog("mode-$t-2-popup")
            rule.onNodeWithTag("theme_stroberi").performScrollTo().performClick(); rule.waitForIdle()
            assertEquals("stroberi", ThemeState.theme?.id)
        } finally { ThemeState.setMode(app, "dark") }
    }

    @Test fun modeSheetDark() = modeSheet(true, "gelap")
    @Test fun modeSheetLight() = modeSheet(false, "terang")
}
