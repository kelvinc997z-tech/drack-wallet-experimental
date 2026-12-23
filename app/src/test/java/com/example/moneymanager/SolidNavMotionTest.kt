package com.example.moneymanager

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Bilah bawah saat Efek kaca mati: pil meluncur antar tab dan bisa diseret, sama seperti versi kaca. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class SolidNavMotionTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private var tab by mutableIntStateOf(0)

    @After fun reset() { AppPrefs.chooseGlassFx(true); AppPrefs.chooseAnimation("auto"); ThemeState.setMode(app, "dark") }

    private fun show(anim: String = "fast") {
        AppPrefs.init(app); AppPrefs.chooseAnimation(anim); AppPrefs.chooseGlassFx(false)
        ThemeState.init(app); ThemeState.setMode(app, "light")
        rule.setContent {
            CompositionLocalProvider(LocalIsDark provides false) {
                Box(Modifier.fillMaxWidth().background(Color.White).testTag("wadah")) {
                    LiquidGlassNav(currentTab = tab, onTabSelected = { tab = it }, menuOpen = false, onMenuClick = {}, backdrop = rememberLayerBackdrop())
                }
            }
        }
        rule.waitForIdle()
    }

    /** Titik tengah pil abu-abu, dalam piksel, dibaca di garis dekat tepi atas pil (tidak kena ikon). */
    private fun pillX(): Float {
        // Digambar langsung dari view: captureToImage menunggu frame, padahal jam di sini dijalankan satu per satu
        val view = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val top = rule.onNodeWithTag("wadah").fetchSemanticsNode().boundsInRoot.top.toInt()
        val pill = NavInk.solid(false).pill.toArgb()
        val y = top + 16 // 8dp dari atas kapsul
        fun near(c: Int) = listOf(0, 8, 16).all { kotlin.math.abs((c shr it and 255) - (pill shr it and 255)) <= 3 }
        val xs = (0 until bmp.width).filter { near(bmp.getPixel(it, y)) }
        bmp.recycle()
        assertTrue("pil tidak ditemukan", xs.isNotEmpty())
        return (xs.first() + xs.last()) / 2f
    }

    @Test fun tapSlidesThePill() {
        show()
        val from = pillX()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("nav_item_aset").performClick()
        val path = (1..30).map { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); pillX() }
        rule.mainClock.autoAdvance = true; rule.waitForIdle()
        val to = pillX()
        assertEquals(3, tab)
        assertTrue("pil harus pindah dua tab: $from ke $to", to - from > 300f)
        val between = path.count { it > from + 20f && it < to - 20f }
        assertTrue("pil harus meluncur, bukan melompat: $path", between >= 4)
    }

    @Test fun dragMovesThePillAndPicksTheTab() {
        show()
        rule.onNodeWithTag("wadah").performTouchInput {
            down(Offset(width * 0.16f, height * 0.4f))
            repeat(12) { moveBy(Offset(width * 0.23f / 12, 0f), delayMillis = 16) }
            up()
        }
        rule.waitForIdle()
        assertEquals("seret satu tab ke kanan membuka Mutasi", 1, tab)
    }

    @Test fun animationOffJumps() {
        show(anim = "off")
        val from = pillX()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("nav_item_utang").performClick()
        val path = (1..12).map { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); pillX() }
        val to = path.last()
        assertTrue(to - from > 450f)
        assertTrue("tanpa animasi pil tidak boleh berhenti di tengah: $path", path.none { it > from + 20f && it < to - 20f })
    }
}
