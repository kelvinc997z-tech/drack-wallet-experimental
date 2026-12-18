package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.robolectric.shadows.ShadowDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pita harga bisa diketuk → lembar detail harga (harga, 24 jam, tertinggi/terendah, grafik per rentang). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class PriceDetailTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val sample = mapOf(
        "c:BTC" to Quote(1_520_000_000.0, 1.84, "IDR", 93_000.0), "c:ETH" to Quote(52_300_000.0, -0.92, "IDR", 3_200.0),
        "s:SPY" to Quote(9_820_000.0, 0.45, "USD", 601.0)
    )

    /** Seri contoh: naik pelan dengan riak, berakhir di harga sekarang. */
    private fun fake(r: PriceHistory.Range): PriceHistory.Series {
        val end = 1_766_000_000_000L
        val n = 60
        return PriceHistory.Series((0 until n).map { i ->
            val f = i / (n - 1.0)
            PriceHistory.Point(end - ((1 - f) * r.spanMs).toLong(), 1_490_000_000.0 + f * 30_000_000.0 + kotlin.math.sin(i * 0.7) * 6_000_000.0)
        })
    }

    @After fun reset() { PriceHistory.override = null; PriceHistory.sparkOverride = null; AppPrefs.resetWatchlist() }

    /** Tombol + di kepala kolom: tambah ke daftar pantau (pencarian sama dengan "+ Aset"); tekan lama: hapus. */
    @Test fun watchlistAddAndRemove() {
        I18n.set(app, I18n.Lang.ID)
        AppPrefs.init(app)
        AppPrefs.resetWatchlist()
        ThemeState.init(app)
        PriceHistory.sparkOverride = { emptyMap() }
        val keysNow = { Holdings.assetTickerKeys(emptyList(), AppPrefs.watchlist) }
        assertEquals(Holdings.TICKER_DEFAULT, keysNow())
        rule.setContent {
            val keys = Holdings.assetTickerKeys(emptyList(), AppPrefs.watchlist)
            CompositionLocalProvider(LocalSamplePrices provides sample) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    HoldingsSection(emptyList(), LivePrices(sample, 1_766_000_000_000L, sample = true), keys, onAdd = {}, onEdit = {}, editWatch = true)
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("price_ticker").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("btn_watch_add").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("watch_add_sheet").assertExists()
        rule.onNodeWithTag("sym_BTC").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Aset ini sudah ada di daftar.").assertExists() // BTC sudah dipantau
        rule.onNodeWithTag("holding_search").performTextInput("DOGE"); rule.waitForIdle()
        rule.onNodeWithTag("sym_DOGE").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("btn_watch_save").performClick(); rule.waitForIdle()
        assertTrue("c:DOGE" in AppPrefs.watchlist!!)
        rule.onNodeWithTag("price_row_c:DOGE").assertExists()
        // Geser kiri → Hapus, lalu Urungkan mengembalikan ke posisi semula
        rule.onNodeWithTag("swipe_c:SOL").performTouchInput { swipeLeft() }; rule.waitForIdle()
        rule.onNodeWithTag("watch_delete_c:SOL").performClick(); rule.waitForIdle()
        assertTrue("c:SOL" !in AppPrefs.watchlist!!)
        rule.onNodeWithTag("price_row_c:SOL").assertDoesNotExist()
        rule.onNodeWithTag("watch_undo").performClick(); rule.waitForIdle()
        assertEquals(2, AppPrefs.watchlist!!.indexOf("c:SOL"))
        // Geser kiri → Ubah: XRP diganti ADA di posisi yang sama
        val xrpAt = AppPrefs.watchlist!!.indexOf("c:XRP")
        rule.onNodeWithTag("swipe_c:XRP").performTouchInput { swipeLeft() }; rule.waitForIdle()
        rule.onNodeWithTag("watch_edit_c:XRP").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("holding_search").performTextInput("ADA"); rule.waitForIdle()
        rule.onNodeWithTag("sym_ADA").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("btn_watch_save").performClick(); rule.waitForIdle()
        assertEquals(xrpAt, AppPrefs.watchlist!!.indexOf("c:ADA"))
        assertTrue("c:XRP" !in AppPrefs.watchlist!!)
        rule.onNodeWithTag("watch_delete_c:SOL").assertDoesNotExist()
        AppPrefs.saveWatchlist(AppPrefs.watchlist!! - "c:SOL"); rule.waitForIdle()
        assertEquals(Holdings.TICKER_DEFAULT.map { if (it == "c:XRP") "c:ADA" else it } - "c:SOL" + "c:DOGE", keysNow())
    }

    @Test fun parsersAndTargets() {
        val cg = PriceHistory.parseCoinGecko("""{"prices":[[1000,10.5],[2000,null],[3000,12.0]]}""")
        assertEquals(listOf(PriceHistory.Point(1000, 10.5), PriceHistory.Point(3000, 12.0)), cg)
        val y = PriceHistory.parseYahoo("""{"chart":{"result":[{"timestamp":[10,20,30],"indicators":{"quote":[{"close":[1.0,null,2.0]}]}}]}}""", 16_000.0)
        assertEquals(listOf(PriceHistory.Point(10_000, 16_000.0), PriceHistory.Point(30_000, 32_000.0)), y)
        assertTrue(PriceHistory.parseYahoo("bukan json", 1.0).isEmpty())
        // Rentang dihitung dari titik terakhir
        val pts = listOf(PriceHistory.Point(0, 1.0), PriceHistory.Point(3_000_000, 2.0), PriceHistory.Point(4_000_000, 3.0))
        assertEquals(2, PriceHistory.clip(pts, PriceHistory.Range.H1).size)
        // Kripto di peta → CoinGecko (IDR langsung); ETF → Yahoo × kurs dari kutipan; emas → GC=F per gram; kurs USD → IDR=X
        assertNull(PriceHistory.yahooTarget("c:BTC", sample["c:BTC"]))
        assertEquals("SPY", PriceHistory.yahooTarget("s:SPY", sample["s:SPY"])!!.first)
        assertEquals(9_820_000.0 / 601.0, PriceHistory.yahooTarget("s:SPY", sample["s:SPY"])!!.second, 1e-6)
        assertEquals("GC=F", PriceHistory.yahooTarget("g:XAU", Quote(2_000_000.0, 0.1, "USD", 120.0))!!.first)
        assertEquals("IDR=X", PriceHistory.yahooTarget("fx:USD", Quote(16_400.0, null, "IDR", 16_400.0))!!.first)
        // +2% dari harga lama: harga 102 → naik 2
        assertEquals(2.0, PriceHistory.changeAmount(102.0, 2.0)!!, 1e-9)
        val s = fake(PriceHistory.Range.H24)
        assertTrue(s.high!! > s.low!!)
    }

    /** Ketuk pita → layar daftar harga; ketuk baris → detail; Kembali → daftar lagi. */
    private fun flow(dark: Boolean, glass: Boolean, file: String?) {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        ThemeState.setMode(app, if (dark) "dark" else "light")
        if (glass) ThemeState.setCustom(app, THEMES.first { it.id == "lgfull" })
        PriceHistory.override = { _, r -> fake(r) }
        PriceHistory.sparkOverride = { keys -> keys.associateWith { k -> fake(PriceHistory.Range.D7).points.map { it.price * (if (k == "c:ETH") 2 - it.price / 1.5e9 else 1.0) } } }
        try {
            rule.setContent {
                CompositionLocalProvider(LocalSamplePrices provides sample, LocalIsDark provides ThemeState.isDark) {
                    GlassBackground {
                        Box(Modifier.fillMaxSize().padding(16.dp)) {
                            HoldingsSection(emptyList(), LivePrices(sample, 1_766_000_000_000L, sample = true), sample.keys.toList(), onAdd = {}, onEdit = {}, editWatch = true)
                        }
                    }
                }
            }
            rule.waitForIdle()
            rule.onNodeWithTag("price_ticker").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("price_list").assertExists()
            rule.onNodeWithTag("price_row_c:BTC").assertExists()
            rule.onNodeWithTag("price_row_s:SPY").assertExists()
            if (file != null) {
                val w = ShadowDialog.getLatestDialog().window!!
                val v = w.decorView
                val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                captureWindow(w, bmp)
                val dir = File("build/price-shots").apply { mkdirs() }
                File(dir, "$file.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                // Baris digeser ke kiri: blok Ubah + Hapus
                rule.onNodeWithTag("swipe_c:ETH").performTouchInput { swipeLeft() }; rule.waitForIdle()
                rule.onNodeWithTag("watch_delete_c:ETH").assertExists()
                captureWindow(w, bmp)
                File(dir, "$file-geser.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                rule.onNodeWithTag("price_row_c:ETH").performClick(); rule.waitForIdle() // ketuk menutup geser dulu
                rule.onNodeWithTag("watch_delete_c:ETH").assertDoesNotExist()
            }
            rule.onNodeWithTag("price_row_c:ETH").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("price_detail").assertExists()
            rule.onNodeWithTag("price_chart").assertExists()
            rule.onNodeWithTag("price_range_D7").performClick(); rule.waitForIdle()
            rule.onNodeWithText("Selama 7 hari", substring = true).assertExists()
            (ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed(); rule.waitForIdle()
            rule.onNodeWithTag("price_detail").assertDoesNotExist()
            rule.onNodeWithTag("price_list").assertExists()
        } finally { ThemeState.setMode(app, "dark"); PriceHistory.sparkOverride = null }
    }

    @Test fun tickerOpensListThenDetail() = flow(dark = false, glass = false, file = "daftar-harga-terang")
    @Test fun listGlass() = flow(dark = true, glass = true, file = "daftar-harga-kaca")

    private fun shot(dark: Boolean, glass: Boolean, file: String) {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        ThemeState.setMode(app, if (dark) "dark" else "light")
        if (glass) ThemeState.setCustom(app, THEMES.first { it.id == "lgfull" })
        PriceHistory.override = { _, r -> fake(r) }
        try {
            rule.setContent {
                CompositionLocalProvider(LocalIsDark provides ThemeState.isDark) {
                    Box(Modifier.fillMaxSize().background(SheetSurface).padding(top = 24.dp)) {
                        PriceDetailContent("c:BTC", sample.getValue("c:BTC"), 1_766_000_000_000L)
                    }
                }
            }
            rule.waitForIdle()
            val v = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            captureWindow(rule.activity.window, bmp)
            val dir = File("build/price-shots").apply { mkdirs() }
            File(dir, "$file.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        } finally { ThemeState.setMode(app, "dark") }
    }

    @Test fun shotLight() = shot(dark = false, glass = false, file = "detail-harga-terang")
    @Test fun shotGlass() = shot(dark = true, glass = true, file = "detail-harga-kaca")
}
