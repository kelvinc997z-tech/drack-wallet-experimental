package com.example.moneymanager

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Isi layar tidak boleh dibuang lalu dibangun ulang saat ganti tema atau pindah ruang: itu sumber jeda di frame pertama. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class KeptContentTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun ready() { I18n.set(app, I18n.Lang.ID); AppPrefs.init(app); ThemeState.init(app); AccountGate.required = false; reset() }
    @After fun reset() { AppPrefs.chooseGlassFx(true); ThemeState.customId = ""; ThemeState.modeOverride = null; ThemeState.setMode(app, "dark") }

    /** Semua jenis permukaan kartu: bawaan, rata, bergambar, Liquid Glass, Alam, dan Efek kaca mati. */
    @Test fun cardContentSurvivesEveryThemeKind() {
        var built = 0
        rule.setContent {
            CompositionLocalProvider(LocalIsDark provides ThemeState.isDark) {
                GlassBackground { GlassCard { remember { built++ }; Text("isi") } }
            }
        }
        rule.waitForIdle(); assertEquals(1, built)
        for (glass in listOf(true, false)) {
            AppPrefs.chooseGlassFx(glass); rule.waitForIdle()
            for (id in listOf("stroberi", "lgfull", "thumbelina", NATURE_DAY_ID, "titik", "rainbow")) for (dark in listOf(true, false)) {
                ThemeState.setCustom(app, THEMES.first { it.id == id }); ThemeState.toggle(app, dark); rule.waitForIdle()
                assertEquals("$id gelap=$dark kaca=$glass: isi kartu dibangun ulang", 1, built)
            }
            ThemeState.customId = ""; ThemeState.modeOverride = null; ThemeState.setMode(app, "light"); rule.waitForIdle(); ThemeState.setMode(app, "dark"); rule.waitForIdle()
            assertEquals("tema bawaan kaca=$glass", 1, built)
        }
    }

    private fun nodes(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
    private fun tap(tag: String) {
        rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true)[nodes(tag).indexOfFirst { it.layoutInfo.isPlaced }].performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
    }

    /** Bilah bawah Pribadi dan Berdua dipakai lagi, dan hanya satu yang tampil. */
    @Test fun bottomBarsSurviveSwitchingSpaces() {
        val vm = MainViewModel(app); rule.setContent { DrackWalletApp(vm) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        val mine = nodes("nav_item_beranda").first().id
        tap("space_switch_couple")
        val ours = nodes("couple_bar_home").first()
        assertTrue(ours.layoutInfo.isPlaced); assertFalse("bilah Pribadi masih tampil", nodes("nav_item_beranda").first().layoutInfo.isPlaced)
        tap("space_switch_personal")
        assertEquals(mine, nodes("nav_item_beranda").first().id)
        assertFalse("bilah Berdua masih tampil", nodes("couple_bar_home").first().layoutInfo.isPlaced)
        tap("space_switch_couple")
        assertEquals("bilah Berdua dibangun ulang", ours.id, nodes("couple_bar_home").first().id)
    }
}
