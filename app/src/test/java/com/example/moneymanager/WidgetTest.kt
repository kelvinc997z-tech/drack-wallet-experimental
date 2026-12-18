package com.example.moneymanager

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.example.R
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Widget layar utama: hitungan Total Aset, baris Investasi, dan tangkapan layar semua widget (terang/gelap). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "xhdpi")
class WidgetTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** Harga contoh (bukan harga sungguhan): tes tidak memanggil jaringan. */
    private val quotes = mapOf(
        "c:BTC" to Quote(1_520_000_000.0, 1.84, "IDR", 93_000.0), "c:ETH" to Quote(52_300_000.0, -0.92, "IDR", 3_200.0),
        "s:BBCA.JK" to Quote(9_875.0, -0.5, "IDR", 9_875.0), Holdings.GOLD_KEY to Quote(43_100_000.0, 0.31, "IDR", 2_650.0),
        "c:SOL" to Quote(2_950_000.0, 3.2, "IDR", 180.0)
    )
    private val holdings = listOf(
        HoldingEntity(id = 1, kind = "CRYPTO", symbol = "BTC", qty = "0.0025"),           // 3.800.000
        HoldingEntity(id = 2, kind = "STOCK", symbol = "BBCA.JK", qty = "1000"),          // 9.875.000
        HoldingEntity(id = 3, kind = "CRYPTO", symbol = "ETH", qty = "0.05"),             // 2.615.000
        HoldingEntity(id = 4, kind = "ETF", symbol = "SPY", qty = "1")                    // tanpa harga
    )

    @Test fun totalsMatchHomeCard() {
        val acc = AccountEntity(id = 10, name = "BCA", initialBalance = 5_000_000)
        val pocket = PocketEntity(id = 20, name = "Liburan", goal = 0, color = 0xFF5B3DD6)
        val txs = listOf(
            TxEntity(id = 1, accountId = 10, categoryId = "food", amount = 200_000, type = TxType.OUT, date = 1),
            TxEntity(id = 2, accountId = 10, categoryId = "pocket", amount = 1_000_000, type = TxType.OUT, date = 2, pocketId = 20, isTransfer = true)
        )
        val t = DrackWidget.assetTotals(listOf(acc), listOf(pocket), txs, holdings, quotes)
        assertEquals(3_800_000L, t.accounts)
        assertEquals(1_000_000L, t.pockets)
        assertEquals(3_800_000L + 9_875_000L + 2_615_000L, t.investments)
        assertEquals(t.accounts + t.pockets + t.investments, t.total)
    }

    @Test fun marketRowsTopHoldingsOrFallback() {
        I18n.set(app, I18n.Lang.ID)
        val rows = DrackWidget.marketRows(holdings, quotes, hide = false)
        assertEquals(listOf("s:BBCA.JK", "c:BTC", "c:ETH", "s:SPY"), rows.map { it.key })
        assertEquals(null, rows.last().quote)
        assertEquals(listOf("s:BBCA.JK", "c:BTC"), DrackWidget.marketRows(holdings, quotes, hide = false, max = 2).map { it.key })
        // Tanpa aset atau saldo disembunyikan: hanya harga pasar umum, daftar aset pengguna tidak terlihat
        val fallback = DrackWidget.marketRows(emptyList(), quotes, hide = false)
        assertEquals(DrackWidget.MARKET_DEFAULT, fallback.map { it.key })
        assertEquals("Bitcoin", fallback.first().name)
        assertEquals(DrackWidget.MARKET_DEFAULT, DrackWidget.marketRows(holdings, quotes, hide = true).map { it.key })
    }

    private fun seed() = runBlocking {
        I18n.set(app, I18n.Lang.ID)
        val dao = AppDb.build(app).dao()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        dao.insertAccounts(listOf(AccountEntity(id = 10, name = "BCA", initialBalance = 8_250_000), AccountEntity(id = 11, name = "GoPay", initialBalance = 650_000)))
        dao.insertPockets(listOf(PocketEntity(id = 20, name = "Liburan", goal = 5_000_000, color = 0xFF5B3DD6)))
        dao.insertTxs(listOf(
            TxEntity(id = 1, accountId = 10, categoryId = "salary", amount = 9_500_000, type = TxType.IN, date = now - 3 * day, note = "Gaji"),
            TxEntity(id = 2, accountId = 10, categoryId = "pocket", amount = 1_500_000, type = TxType.OUT, date = now - 2 * day, pocketId = 20, isTransfer = true),
            TxEntity(id = 3, accountId = 11, categoryId = "food", amount = 48_000, type = TxType.OUT, date = now - day, note = "Makan siang"),
            TxEntity(id = 4, accountId = 10, categoryId = "trans", amount = 25_000, type = TxType.OUT, date = now, note = "Ojek")
        ))
        dao.insertHoldings(holdings)
        dao.upsertSpendLimit(SpendLimitEntity(id = 1, monthlyLimit = 4_000_000))
        dao.insertReminders(listOf(PaymentReminderEntity(id = 1, title = "Listrik PLN", amount = 350_000, frequency = "MONTHLY", dayOfMonth = 28)))
        val body = JSONObject().put("prices", JSONObject().apply {
            quotes.forEach { (k, q) -> put(k, JSONObject().put("price", q.price).put("change24h", q.change24h).put("currency", q.currency)) }
        }).put("updatedAt", now)
        app.getSharedPreferences("drack_prices", android.content.Context.MODE_PRIVATE).edit().putString("body", body.toString()).putLong("at", now).commit()
    }

    /** Ukuran contoh (dp) per widget, kira-kira sel launcher 4 kolom. */
    private val sizes = listOf(
        DrackWidget.Kind.BALANCE to (330 to 170), DrackWidget.Kind.TOTAL to (330 to 170), DrackWidget.Kind.QUICK to (330 to 90),
        DrackWidget.Kind.MARKET to (330 to 250), DrackWidget.Kind.RECENT to (330 to 250), DrackWidget.Kind.BUDGET to (250 to 170),
        DrackWidget.Kind.REMINDER to (330 to 90)
    )

    private fun renderAll(): Map<DrackWidget.Kind, View> {
        val views = runBlocking { DrackWidget.build(app, DrackWidget.Kind.values().toSet()) }
        val ctx = RuntimeEnvironment.getApplication()
        val d = ctx.resources.displayMetrics.density
        return sizes.associate { (kind, wh) ->
            val v = views.getValue(kind).apply(ctx, FrameLayout(ctx))
            val w = (wh.first * d).toInt(); val h = (wh.second * d).toInt()
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, w, h)
            kind to v
        }
    }

    private fun bitmapOf(v: View) = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    private fun sheet(views: Map<DrackWidget.Kind, View>, dark: Boolean): Bitmap {
        val d = app.resources.displayMetrics.density
        val pad = (16 * d).toInt()
        val w = views.values.maxOf { it.width } + pad * 2
        val h = views.values.sumOf { it.height + pad } + pad
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        // Wallpaper contoh agar sudut membulat & kontras terlihat
        val wall = if (dark) intArrayOf(0xFF0B1020.toInt(), 0xFF27304D.toInt()) else intArrayOf(0xFFDCE6F5.toInt(), 0xFFF7E8DA.toInt())
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), wall[0], wall[1], Shader.TileMode.CLAMP) })
        var y = pad
        sizes.forEach { (kind, _) -> val v = views.getValue(kind); c.drawBitmap(bitmapOf(v), pad.toFloat(), y.toFloat(), null); y += v.height + pad }
        return bmp
    }

    private fun save(bmp: Bitmap, dir: File, name: String) {
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun rendersAllWidgetsLightAndDark() {
        seed()
        val dir = File(System.getProperty("widget.shots.dir") ?: "build/widget-shots")
        ThemePreference(app).saveTheme("", dark = false, twoTone = false)
        val light = renderAll()
        // Nilai dari data contoh: total = rekening + kantong + investasi (harga cache)
        // AppDb tunggal bisa berisi data tes lain saat seluruh suite berjalan: hitung harapan dari isi DB
        val expected = runBlocking { AppDb.build(app).dao().let { d -> DrackWidget.assetTotals(d.accountsOnce(), d.pocketsOnce(), d.txsOnce(), d.holdingsOnce(), quotes) } }
        assertTrue(expected.investments >= 16_290_000L)
        assertEquals(expected.total.rp().replace('\u00A0', ' '), (light.getValue(DrackWidget.Kind.TOTAL).findViewById<TextView>(R.id.widget_t_total)).text.toString().replace(' ', ' '))
        assertEquals("Investasi", light.getValue(DrackWidget.Kind.MARKET).findViewById<TextView>(R.id.widget_m_title).text.toString())
        // Ringkasan total nilai + untung/rugi di atas daftar
        assertEquals(View.VISIBLE, light.getValue(DrackWidget.Kind.MARKET).findViewById<View>(R.id.widget_m_summary).visibility)
        assertTrue(light.getValue(DrackWidget.Kind.MARKET).findViewById<TextView>(R.id.widget_m_total).text.toString().isNotBlank())
        // Daftar aset (collection) berisi semua aset, urut nilai terbesar
        val rows = DrackWidget.marketItems(app).map { it.apply(app, android.widget.FrameLayout(app)) }
        assertTrue(rows.isNotEmpty())
        assertEquals("Bank Central Asia", rows.first().findViewById<TextView>(R.id.widget_mi_name).text.toString())
        save(sheet(light, dark = false), dir, "widgets-terang")
        sizes.forEach { (kind, _) -> save(bitmapOf(light.getValue(kind)), File(dir, "preview"), kind.name.lowercase()) }

        ThemePreference(app).saveTheme("", dark = true, twoTone = false)
        val dark = renderAll()
        val chg = DrackWidget.marketItems(app).map { it.apply(app, android.widget.FrameLayout(app)) }[1].findViewById<TextView>(R.id.widget_mi_chg)
        assertEquals(0xFF5BE6A8.toInt(), chg.currentTextColor) // Tema aplikasi gelap, terlepas dari tema sistem
        save(sheet(dark, dark = true), dir, "widgets-gelap")
        assertTrue(File(dir, "widgets-gelap.png").length() > 0)
    }

    @Test fun matrixWidgetFollowsTheSavedToggle() {
        val prefs = ThemePreference(app)
        try {
            prefs.saveTheme(MATRIX_LIGHT_THEME_ID, dark = false, twoTone = false)
            ThemeState.init(app)
            assertEquals(MATRIX_THEME_ID, prefs.custom)
            assertEquals(MATRIX_LIGHT_THEME_ID, ThemeState.theme?.id)

            fun balance() = runBlocking {
                DrackWidget.build(app, setOf(DrackWidget.Kind.BALANCE))
                    .getValue(DrackWidget.Kind.BALANCE)
                    .apply(app, FrameLayout(app))
            }

            val light = balance()
            assertEquals(0xFF000000.toInt(), light.findViewById<TextView>(R.id.widget_balance).currentTextColor)
            assertEquals(ThemeState.theme?.hero?.toArgb(), light.backgroundTintList?.defaultColor)

            ThemeState.toggle(app, true)
            ThemeState.init(app)
            assertEquals(MATRIX_THEME_ID, prefs.custom)
            assertTrue(prefs.isDark)
            assertEquals(MATRIX_THEME_ID, ThemeState.theme?.id)
            val dark = balance()
            assertEquals(0xFFFFFFFF.toInt(), dark.findViewById<TextView>(R.id.widget_balance).currentTextColor)
            assertEquals(ThemeState.theme?.hero?.toArgb(), dark.backgroundTintList?.defaultColor)

            ThemeState.toggle(app, false)
            assertEquals(MATRIX_LIGHT_THEME_ID, ThemeState.theme?.id)
            assertEquals(false, prefs.isDark)
        } finally {
            prefs.saveTheme("", dark = true, twoTone = false)
            ThemeState.init(app)
        }
    }
}
