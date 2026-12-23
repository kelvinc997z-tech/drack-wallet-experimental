package com.example.moneymanager

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import java.io.File
import kotlin.math.abs

/** Bilah atas dan latar ruang Berdua sama persis dengan Pribadi: ukuran, letak, bentuk tombol, dan latar sampai ke atas layar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class SpaceTopBarTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val parts = listOf("top_bar_left", "top_bar_right", "space_switch", "theme_toggle", "btn_top_reminders", "btn_top_profile")

    @After fun reset() { AppPrefs.chooseGlassFx(true); ThemeState.customId = ""; ThemeState.modeOverride = null; ThemeState.setMode(app, "dark") }

    private fun shown(tag: String): SemanticsNode = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().first { it.layoutInfo.isPlaced && it.boundsInWindow.width > 0 }
    private fun shot(): Bitmap = rule.activity.window.let { w -> Bitmap.createBitmap(w.decorView.width, w.decorView.height, Bitmap.Config.ARGB_8888).also { captureWindow(w, it) } }
    private fun go(tag: String) { val all = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true); all[all.fetchSemanticsNodes().indexOfFirst { it.layoutInfo.isPlaced && it.boundsInWindow.width > 0 }].performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    private fun far(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))

    @Test fun bothSpacesMatch() {
        I18n.set(app, I18n.Lang.ID); AppPrefs.init(app); ThemeState.init(app); AccountGate.required = false
        val vm = MainViewModel(app)
        rule.setContent { DrackWalletApp(vm) }
        rule.waitForIdle()
        val out = File("build/bilah").apply { mkdirs() }
        for (id in listOf("", "stroberi", "thumbelina", "lgfull", "titik")) for (dark in listOf(false, true)) for (glass in listOf(true, false)) {
            AppPrefs.chooseGlassFx(glass); ThemeState.customId = ""; ThemeState.modeOverride = null
            if (id.isEmpty()) ThemeState.setMode(app, if (dark) "dark" else "light") else { ThemeState.setCustom(app, THEMES.first { it.id == id }); ThemeState.toggle(app, dark) }
            rule.waitForIdle(); repeat(8) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) }
            val name = "${id.ifEmpty { "netral" }}-${if (dark) "gelap" else "terang"}-${if (glass) "kaca" else "polos"}"
            val mine = parts.associateWith { shown(it).boundsInWindow }; val a = shot()
            assertTrue("$name: mulai dari Pribadi", shown("space_switch_personal").config[SemanticsProperties.Selected])
            go("space_switch_couple")
            assertTrue("$name: pindah ke Berdua", shown("space_switch_couple").config[SemanticsProperties.Selected])
            val ours = parts.associateWith { shown(it).boundsInWindow }; val b = shot()
            go("space_switch_personal")
            assertEquals(name, mine, ours)
            assertEquals("$name: tinggi kedua panel", mine["top_bar_left"]!!.height, mine["top_bar_right"]!!.height, 0.01f)
            // Kolom paling kiri: tidak berisi apa pun selain latar, dari tepi atas layar sampai di bawah bilah atas
            for (y in 0 until 260 step 4) for (x in listOf(3, a.width - 4)) assertTrue("$name: latar berbeda di $x,$y", far(a.getPixel(x, y), b.getPixel(x, y)) <= 3)
            // Tombol di panel kanan bergambar sama
            val r = mine["top_bar_right"]!!
            var worst = 0; var y = r.top.toInt(); while (y < r.bottom) { var x = r.left.toInt(); while (x < r.right) { worst = maxOf(worst, far(a.getPixel(x, y), b.getPixel(x, y))); x += 2 }; y += 2 }
            assertTrue("$name: panel kanan berbeda $worst", worst <= 20)
            val c = Bitmap.createBitmap(a.width, 400, Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(c)
            k.drawBitmap(Bitmap.createBitmap(a, 0, 0, a.width, 196), 0f, 0f, null); k.drawBitmap(Bitmap.createBitmap(b, 0, 0, b.width, 196), 0f, 204f, null)
            File(out, "$name.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
