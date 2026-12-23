package com.example.moneymanager

import android.app.Application
import android.graphics.Bitmap
import android.view.Window
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.junit.After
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
import kotlin.math.abs

/**
 * Lembar Tema kustom, grup demi grup: garis tepinya utuh dan rata, warnanya berganti di frame yang sama dengan tema,
 * dan saklar terang/gelapnya bergerak di frame pertama dengan bukaan melingkar di atas lembar.
 * Gambar tiap grup disimpan di build/grup.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h1300dp-xhdpi")
class CustomThemeSheetTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val out = File("build/grup").apply { mkdirs() }
    private val groups = listOf("mode", "Lucu", "Karakter", "Alam", "Kaca", "Minimal")
    private val themes = listOf("stroberi", "matcha", "boba", "kapas", "rainbow", "thumbelina", NATURE_DAY_ID, "lgfull", "titik", CUSTOM_THEME_ID)

    @After fun reset() { AppPrefs.chooseGlassFx(true); ThemeState.customId = ""; ThemeState.modeOverride = null; ThemeState.setMode(app, "dark"); NatureWeather.manualNight = null }

    private fun click(tag: String) {
        val n = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true)[0]
        runCatching { n.performScrollTo() }
        n.performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }
    private val sheet: Window get() = ShadowDialog.getLatestDialog()!!.window!!
    private fun inSheet(tag: String): SemanticsNodeInteraction {
        val all = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true)
        val i = all.fetchSemanticsNodes().indexOfFirst { (it.root as? ViewRootForTest)?.view?.rootView === sheet.decorView }
        assertTrue("$tag tidak ada di lembar", i >= 0)
        return all[i]
    }
    private fun box(tag: String): Rect = inSheet(tag).fetchSemanticsNode().boundsInWindow
    private fun shot(w: Window = sheet): Bitmap = Bitmap.createBitmap(w.decorView.width, w.decorView.height, Bitmap.Config.ARGB_8888).also { captureWindow(w, it) }
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun far(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))
    private fun mix(p: Int) = "#%08X".format(p)

    private fun open(theme: String = "stroberi", dark: Boolean = false, glass: Boolean = true) {
        I18n.set(app, I18n.Lang.ID); AppPrefs.init(app); AppPrefs.chooseGlassFx(glass); ThemeState.init(app); AccountGate.required = false
        use(theme, dark)
        val vm = MainViewModel(app)
        rule.setContent { DrackWalletApp(vm) }
        rule.waitForIdle()
        listOf("btn_top_profile", "pref_tampilan", "pref_theme", "pref_custom_theme").forEach { click(it) }
        rule.mainClock.autoAdvance = false
    }
    private fun use(theme: String, dark: Boolean) { ThemeState.customId = ""; ThemeState.modeOverride = null; ThemeState.setCustom(app, if (theme == CUSTOM_THEME_ID) buildCustomTheme(CustomThemeState.accent, CustomThemeState.bg) else THEMES.first { it.id == theme }); ThemeState.toggle(app, dark) }
    private fun settle() { repeat(12) { rule.mainClock.advanceTimeBy(150); rule.waitForIdle(); Thread.sleep(15) } }

    /** Warna penanda grup [g]: isi kartu, garis tepi, dan lembar di luar kartu, di pojok-pojok yang tidak berisi teks. */
    private fun marks(b: Bitmap, g: String): List<Int> {
        val r = box("theme_group_$g"); val x = r.center.x.toInt(); val out = ArrayList<Int>()
        for (y in listOf(r.top.toInt(), r.bottom.toInt() - 1, r.top.toInt() + 8, r.bottom.toInt() - 9, r.top.toInt() - 6, r.bottom.toInt() + 5)) out += b.getPixel(x, y)
        val m = r.center.y.toInt(); for (dx in listOf(0, 8, -6)) { out += b.getPixel(r.left.toInt() + dx, m); out += b.getPixel(r.right.toInt() - 1 - dx, m) }
        return out
    }

    /** Beda warna terbesar di dalam kotak [r] antara dua gambar. */
    private fun worst(a: Bitmap, b: Bitmap, r: Rect): Int {
        var m = 0
        var y = r.top.toInt(); while (y < r.bottom.toInt()) { var x = r.left.toInt(); while (x < r.right.toInt()) { m = maxOf(m, far(a.getPixel(x, y), b.getPixel(x, y))); x += 2 }; y += 2 }
        return m
    }
    private fun crop(a: Bitmap, b: Bitmap, name: String) {
        val top = box("theme_group_mode").top.toInt() - 40; val bot = box("theme_group_Minimal").bottom.toInt() + 40
        val c = Bitmap.createBitmap(a.width * 2 + 20, bot - top, Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(c)
        k.drawColor(-0x7f7f80); k.drawBitmap(a, 0f, -top.toFloat(), null); k.drawBitmap(b, a.width + 20f, -top.toFloat(), null); save(c, name)
    }

    /** Garis tepi grup: diambil di 3 titik tiap sisi, harus sama terang di semua sisi dan berbeda dari isi maupun luar kartu. */
    private fun outlineReport(b: Bitmap, g: String): Pair<Int, Int> {
        val r = box("theme_group_$g"); val l = r.left.toInt(); val t = r.top.toInt(); val rr = r.right.toInt(); val bo = r.bottom.toInt()
        val inner = 8
        val pts = ArrayList<Pair<Int, Int>>() // garis, isi di dekatnya
        for (f in listOf(0.2f, 0.5f, 0.8f)) {
            val x = l + ((rr - l) * f).toInt()
            pts += b.getPixel(x, t) to b.getPixel(x, t + inner); pts += b.getPixel(x, bo - 1) to b.getPixel(x, bo - 1 - inner)
        }
        val y = (t + bo) / 2
        pts += b.getPixel(l, y) to b.getPixel(l + inner, y); pts += b.getPixel(rr - 1, y) to b.getPixel(rr - 1 - inner, y)
        val lines = pts.map { it.first }
        return lines.maxOf { a -> lines.maxOf { far(a, it) } } to pts.minOf { far(it.first, it.second) }
    }

    @Test fun outlinesAreEvenAndVisible() {
        open()
        val bad = ArrayList<String>()
        for (id in themes) for (dark in listOf(false, true)) {
            use(id, dark); settle(); val b = shot()
            for (g in groups) {
                val (spread, contrast) = outlineReport(b, g)
                println("AUDIT garis $id ${if (dark) "gelap" else "terang"} $g: beda antar sisi $spread, beda dengan isi $contrast")
                                if (contrast < 8 || spread > 14) bad += "$id dark=$dark $g spread=$spread contrast=$contrast"
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun groupsChangeInTheSameFrame() {
        open()
        val bad = ArrayList<String>()
        fun step(name: String, change: () -> Unit) {
            change(); rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            val first = shot(); val early = groups.map { marks(first, it) }; settle(); val last = shot()
            groups.forEachIndexed { i, g -> val w = early[i].zip(marks(last, g)).maxOf { (x, y) -> far(x, y) }; println("AUDIT frame $name $g: beda $w"); if (w > 3) bad += "$name $g beda $w" }
            crop(first, last, name)
        }
        for (id in themes) {
            step("$id-terang-dari-tema-lain") { use(id, false) }
            step("$id-gelap") { ThemeState.toggle(app, true) }
            step("$id-terang") { ThemeState.toggle(app, false) }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** Pindah antara tema polos dan tema bergambar tidak boleh membangun ulang lembarnya: jendela dan gulirannya tetap. */
    @Test @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi") fun sheetSurvivesAnyThemeChange() {
        open()
        val w = sheet
        rule.mainClock.autoAdvance = true; inSheet("theme_group_Minimal").performScrollTo(); rule.mainClock.autoAdvance = false; settle()
        val y = box("theme_group_Minimal").top
        for (id in listOf("lgfull", "titik", "thumbelina", "stroberi", NATURE_DAY_ID, "matcha")) {
            use(id, false); settle()
            assertTrue("$id: lembar dibangun ulang", w === sheet && w.decorView.isAttachedToWindow)
            assertTrue("$id: guliran berubah ${box("theme_group_Minimal").top} dari $y", abs(box("theme_group_Minimal").top - y) <= 10f)
        }
    }

    /** Ketuk saklar di lembar: sorotan bergerak di frame pertama, dan bukaan melingkar menutup lembar, bukan hanya layar di belakangnya. */
    @Test fun toggleRevealCoversTheSheet() {
        for (id in listOf("stroberi")) {
            open(id, dark = false)
            val before = shot(); val pill = box("theme_toggle"); val far = box("theme_group_Minimal")
            inSheet("theme_toggle").performSemanticsAction(SemanticsActions.OnClick)
            rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            val f1 = shot()
            assertTrue("sorotan belum bergerak di frame pertama", worst(before, f1, pill) > 60)
            repeat(5) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            assertTrue(ThemeState.isDark)
            val mid = shot(); save(mid, "$id-bukaan")
            // Halaman Mode di belakang lembar (terlihat di atas tepi lembar) ikut tertutup potretnya sendiri
            assertEquals("halaman dan lembar", 2, ThemeFade.shots.size)
            assertTrue("lembar jauh dari saklar sudah berganti sebelum lingkarannya sampai", worst(before, mid, far) <= 2)
            settle()
            val end = shot()
            assertTrue(worst(before, end, far) > 60)
            assertEquals(false, ThemeFade.active)
            rule.onAllNodes(hasTestTag("theme_fade")).fetchSemanticsNodes().let { assertEquals(0, it.size) }
        }
    }
}
