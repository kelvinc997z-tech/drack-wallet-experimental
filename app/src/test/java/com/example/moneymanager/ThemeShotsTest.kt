package com.example.moneymanager

import androidx.compose.ui.test.performScrollToNode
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
 * Tangkapan layar aplikasi utuh (dengan bar kaca bawah) di ukuran HP, untuk meninjau tema bawaan.
 * Hasil: berkas JPEG di build/theme-shots (supaya kecil).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class ThemeShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    private fun seed() = runBlocking {
        val dao = AppDb.build(app).dao()
        val now = System.currentTimeMillis()
        dao.insertAccounts(listOf(
            AccountEntity(id = 700_001L, name = "BCA", initialBalance = 8_450_000L),
            AccountEntity(id = 700_002L, name = "GoPay", initialBalance = 1_250_000L, type = "EWALLET"),
            AccountEntity(id = 700_003L, name = "Tunai", initialBalance = 640_000L, type = "TUNAI")
        ))
        dao.insertTxs(listOf(
            TxEntity(id = 600_001L, accountId = 700_001L, categoryId = "sal", amount = 9_500_000L, type = TxType.IN, note = "Gaji Desember", date = now - 86_400_000L * 3),
            TxEntity(id = 600_002L, accountId = 700_002L, categoryId = "food", amount = 48_000L, type = TxType.OUT, note = "Kopi susu", date = now - 3_600_000L),
            TxEntity(id = 600_003L, accountId = 700_001L, categoryId = "shop", amount = 329_000L, type = TxType.OUT, note = "Sepatu lari", date = now - 86_400_000L),
            TxEntity(id = 600_004L, accountId = 700_003L, categoryId = "trans", amount = 35_000L, type = TxType.OUT, note = "Ojek", date = now - 86_400_000L * 2)
        ))
    }

    // Renderer uji (Robolectric) tidak menerapkan blur bilah bawah ke lapisan transisi tab, padahal di HP lapisan itu
    // ikut diblur. Jadi setelah pindah tab, tampilan dibangun ulang dari keadaan tersimpan (tab baru tanpa transisi),
    // supaya gambar uji sama dengan tampilan diam di HP.
    private var restore: androidx.compose.ui.test.junit4.StateRestorationTester? = null
    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        restore = androidx.compose.ui.test.junit4.StateRestorationTester(rule).also { it.setContent(content) }
    }
    private fun tab(tag: String) {
        rule.onNodeWithTag(tag).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.waitForIdle()
        restore!!.emulateSavedInstanceStateRestore(); rule.waitForIdle()
    }

    private fun capture(file: String) {
        rule.mainClock.advanceTimeBy(2500); rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        val dir = File(System.getProperty("theme.shots.dir") ?: "build/theme-shots").apply { mkdirs() }
        File(dir, "$file.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        assertTrue(File(dir, "$file.jpg").length() > 0)
    }

    private fun app(dark: Boolean, prefix: String, mode: String = if (dark) "dark" else "light") {
        // Foto dalam Bahasa Indonesia, bahasa utama aplikasi
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        ThemeState.setMode(app, mode)
        AccountGate.required = false
        seed()
        try {
            val vm = MainViewModel(app)
            show { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture("$prefix-1-beranda")
            run {
                tab("nav_item_mutasi"); capture("$prefix-2-mutasi")
                tab("nav_item_aset"); capture("$prefix-3-aset")
                rule.onNodeWithTag("nav_item_beranda").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.waitForIdle()
                rule.onNodeWithTag("okx_btn_send").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); capture("$prefix-4-catat")
            }
        } finally { ThemeState.setMode(app, "dark") }
    }

    /** Efek kaca dimatikan: Beranda kembali ke tampilan datar. */
    @Test fun lightNoGlass() {
        AppPrefs.init(app)
        AppPrefs.chooseGlassFx(false)
        try {
            I18n.set(app, I18n.Lang.ID)
            ThemeState.init(app)
            ThemeState.setMode(app, "light")
            AccountGate.required = false
            seed()
            val vm = MainViewModel(app)
            rule.setContent { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture("terang-kaca-mati-1-beranda")
        } finally { AppPrefs.chooseGlassFx(true); ThemeState.setMode(app, "dark") }
    }

    /** Material You: warna dari wallpaper emulator (Robolectric memakai nada sistem bawaan). */
    private fun materialYou(dark: Boolean, file: String) {
        AppPrefs.init(app)
        FreshSchemes.loadDynamic(app)
        AppPrefs.choosePalette(FreshSchemes.YOU_ID)
        try {
            I18n.set(app, I18n.Lang.ID)
            ThemeState.init(app)
            ThemeState.setMode(app, if (dark) "dark" else "light")
            AccountGate.required = false
            seed()
            val vm = MainViewModel(app)
            rule.setContent { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture(file)
        } finally { AppPrefs.choosePalette("netral"); ThemeState.setMode(app, "dark") }
    }

    @Test fun materialYouLight() = materialYou(false, "material-you-terang-1-beranda")
    @Test fun materialYouDark() = materialYou(true, "material-you-gelap-1-beranda")

    /** Palet pilihan lain (efek kaca nyala): Beranda dan Aset. */
    private fun palette(id: String, dark: Boolean, prefix: String) {
        AppPrefs.init(app)
        AppPrefs.choosePalette(id)
        try {
            I18n.set(app, I18n.Lang.ID)
            ThemeState.init(app)
            ThemeState.setMode(app, if (dark) "dark" else "light")
            AccountGate.required = false
            seed()
            val vm = MainViewModel(app)
            show { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture("$prefix-1-beranda")
            tab("nav_item_aset"); capture("$prefix-3-aset")
        } finally { AppPrefs.choosePalette("netral"); ThemeState.setMode(app, "dark") }
    }

    /** Isi yang lewat di bawah bilah navigasi kaca harus terlihat kabur di semua tab (cek Aset dan Mutasi). */
    @Test fun underNavDark() {
        AppPrefs.init(app)
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        // Tema kustom dari tes sebelumnya tidak boleh terbawa (setMode("dark") memetakan Thumbelina ke saudaranya)
        ThemeState.customId = ""; ThemeState.modeOverride = null
        ThemeState.setMode(app, "dark")
        AccountGate.required = false
        seed()
        runBlocking {
            AppDb.build(app).dao().insertAccounts((1..5).map { AccountEntity(id = 700_100L + it, name = "Uji $it", initialBalance = 100_000L * it) })
        }
        try {
            val vm = MainViewModel(app)
            show { DrackWalletApp(vm) }
            rule.waitForIdle()
            val out = System.getProperty("undernav.prefix") ?: "bawah-nav"
            // Beranda: gulir sampai baris transaksi terakhir tepat di bawah bilah navigasi
            // Data dari basis data datang tidak serentak: tunggu baris transaksi pertama muncul
            rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("btn_see_all_tx")).fetchSemanticsNodes().isNotEmpty() && vm.state.value.recent.isNotEmpty() }
            rule.waitForIdle()
            // Daftar malas: gulir dulu ke tombol "Lihat semua" supaya baris transaksi tersusun, apa pun keadaan tes sebelumnya
            rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction() and androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasTestTag("home_month_summary")))
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("btn_see_all_tx")); rule.waitForIdle()
            rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("baris transaksi") { n ->
                (if (n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.TestTag)) n.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag] else null)?.startsWith("tx_row_") == true
            }).let { rows -> rows[rows.fetchSemanticsNodes().size - 1].performScrollTo() }
            capture("$out-gelap-1-beranda")
            tab("nav_item_aset")
            rule.onNodeWithTag("account_card_700103").performScrollTo(); capture("$out-gelap-3-aset")
        } finally { ThemeState.setMode(app, "dark") }
    }

    /** Aset: daftar "Rekening kamu" dibuka lalu dilipat lewat judulnya; keadaan lipat diingat di preferensi. */
    @Test fun asetLipatDark() {
        AppPrefs.init(app)
        AppPrefs.setCollapsed("rekening", false)
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        ThemeState.setMode(app, "dark")
        AccountGate.required = false
        seed()
        try {
            val vm = MainViewModel(app)
            show { DrackWalletApp(vm) }
            rule.waitForIdle()
            tab("nav_item_aset")
            rule.onNodeWithTag("section_toggle_rekening").performScrollTo()
            rule.onNodeWithTag("account_stack").assertExists()
            capture("aset-rekening-terbuka-gelap")
            rule.onNodeWithTag("section_toggle_rekening").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            rule.waitForIdle()
            capture("aset-rekening-dilipat-gelap")
            rule.onNodeWithTag("account_stack").assertDoesNotExist()
            assertTrue("rekening" in AppPrefs.collapsed)
            // Diingat setelah aplikasi dibuka lagi
            AppPrefs.init(app)
            assertTrue("rekening" in AppPrefs.collapsed)
            rule.onNodeWithTag("section_toggle_rekening").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            rule.waitForIdle()
            rule.onNodeWithTag("account_stack").assertExists()
            assertTrue("rekening" !in AppPrefs.collapsed)
        } finally { AppPrefs.setCollapsed("rekening", false); ThemeState.setMode(app, "dark") }
    }

    @Test fun mintLight() = palette("mint", false, "tema-mint-mentega-terang")
    @Test fun mintDark() = palette("mint", true, "tema-mint-mentega-gelap")

    @Test fun light() = app(false, "terang")
    @Test fun dark() = app(true, "gelap")
    @Test fun duaNada() = app(false, "dua-nada", "twotone")

    /** Warna pilihan di tema kustom: Netral (warna bawaan tema), Hijau Mentega, Material You (wallpaper contoh mawar). */
    private fun themeColor(id: String, palette: String, file: String) {
        AppPrefs.init(app)
        try {
            I18n.set(app, I18n.Lang.ID)
            ThemeState.init(app)
            ThemeState.setCustom(app, THEMES.first { it.id == id })
            FreshSchemes.setDynamicForTest(ThemeColorTest.roseYou)
            AppPrefs.choosePalette(palette)
            AccountGate.required = false
            seed()
            val vm = MainViewModel(app)
            rule.setContent { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture(file)
        } finally { AppPrefs.choosePalette("netral"); FreshSchemes.forgetDynamicForTest(); ThemeState.setMode(app, "dark") }
    }

    @Test fun warnaStroberiNetral() = themeColor("stroberi", "netral", "warna-stroberi-1-netral")
    @Test fun warnaStroberiMint() = themeColor("stroberi", "mint", "warna-stroberi-2-mint")
    @Test fun warnaStroberiYou() = themeColor("stroberi", FreshSchemes.YOU_ID, "warna-stroberi-3-you")
    @Test fun warnaKacaNetral() = themeColor("lgfull", "netral", "warna-kaca-1-netral")
    @Test fun warnaKacaMint() = themeColor("lgfull", "mint", "warna-kaca-2-mint")
    @Test fun warnaKacaYou() = themeColor("lgfull", FreshSchemes.YOU_ID, "warna-kaca-3-you")
    @Test fun warnaTitikNetral() = themeColor("titik", "netral", "warna-titik-1-netral")
    @Test fun warnaTitikMint() = themeColor("titik", "mint", "warna-titik-2-mint")
    @Test fun warnaTitikYou() = themeColor("titik", FreshSchemes.YOU_ID, "warna-titik-3-you")

    /** Pil atas Beranda: tema bawaan gelap dengan efek kaca mati (seperti di HP Kelvin) dan nyala. */
    private fun pills(glass: Boolean, file: String) {
        AppPrefs.init(app)
        AppPrefs.chooseGlassFx(glass); AppPrefs.choosePalette("mint")
        try {
            I18n.set(app, I18n.Lang.ID)
            ThemeState.init(app)
            ThemeState.setMode(app, "dark")
            AccountGate.required = false
            seed()
            val vm = MainViewModel(app)
            rule.setContent { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture(file)
        } finally { AppPrefs.chooseGlassFx(true); AppPrefs.choosePalette("netral"); ThemeState.setMode(app, "dark") }
    }

    /** Kartu Total nilai aset di tema kustom: Beranda dan Aset (ukuran ringkas, sama dengan tema bawaan). */
    private fun heroCards(id: String, dark: Boolean, file: String) {
        AppPrefs.init(app)
        try {
            I18n.set(app, I18n.Lang.ID)
            ThemeState.init(app)
            ThemeState.setCustom(app, THEMES.first { it.id == id })
            if (dark) ThemeState.toggle(app, true)
            AccountGate.required = false
            seed()
            val vm = MainViewModel(app)
            show { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture("$file-1-beranda")
            tab("nav_item_aset"); capture("$file-2-aset")
        } finally { ThemeState.customId = ""; ThemeState.setMode(app, "dark") }
    }

    @Test fun kartuKacaTerang() = heroCards("lgfull", false, "kartu-kaca-terang")
    @Test fun kartuKacaGelap() = heroCards("lgfull", true, "kartu-kaca-gelap")
    @Test fun kartuStroberi() = heroCards("stroberi", false, "kartu-stroberi")
    @Test fun kartuThumbelinaSiang() = heroCards("thumbelina", false, "kartu-thumbelina-siang")
    @Test fun kartuThumbelinaMalam() = heroCards("thumbelina", true, "kartu-thumbelina-malam")

    @Test fun pilKacaMati() = pills(false, "pil-kaca-mati")
    @Test fun pilKacaNyala() = pills(true, "pil-kaca-nyala")

    /** Tema kustom dalam mode gelap (Beranda). */
    private fun customDark(id: String, file: String) {
        AppPrefs.init(app)
        try {
            I18n.set(app, I18n.Lang.ID)
            ThemeState.init(app)
            ThemeState.setCustom(app, THEMES.first { it.id == id })
            ThemeState.toggle(app, true)
            AccountGate.required = false
            seed()
            val vm = MainViewModel(app)
            rule.setContent { DrackWalletApp(vm) }
            rule.waitForIdle()
            capture(file)
        } finally { ThemeState.setMode(app, "dark") }
    }

    @Test fun gelapKaca() = customDark("lgfull", "gelap-kaca")
    @Test fun gelapKapas() = customDark("kapas", "gelap-kapas")
    @Test fun gelapStroberi() = customDark("stroberi", "gelap-stroberi")
}
