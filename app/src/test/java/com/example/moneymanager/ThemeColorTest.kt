package com.example.moneymanager

import android.app.Application
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Warna pilihan (Netral / Material You / Mint Mentega) berlaku di semua tema dan tetap terbaca. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeColorTest {
    companion object {
        /** Wallpaper contoh bernuansa mawar. */
        val roseYou: FreshScheme = FreshSchemes.fromMaterial(
            lightColorScheme(primary = Color(0xFF8E4957), onPrimary = Color.White, primaryContainer = Color(0xFFFFD9DF), onPrimaryContainer = Color(0xFF3A0716),
                secondaryContainer = Color(0xFFFFD9DF), onSecondaryContainer = Color(0xFF2C151A), tertiaryContainer = Color(0xFFF8DFC5)),
            darkColorScheme(primary = Color(0xFFFFB1BF), onPrimary = Color(0xFF561D2A), primaryContainer = Color(0xFF72333F), onPrimaryContainer = Color(0xFFFFD9DF),
                secondaryContainer = Color(0xFF5B3F44), onSecondaryContainer = Color(0xFFFFD9DF), tertiaryContainer = Color(0xFF5B4127))
        )
        private val limeYou = FreshSchemes.fromMaterial(
            lightColorScheme(primary = Color(0xFFC8E86A), primaryContainer = Color(0xFFE5FF9A)),
            darkColorScheme(primary = Color(0xFF3B4D00), primaryContainer = Color(0xFF2A3700))
        )
    }

    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun reset() { AppPrefs.choosePalette("netral"); FreshSchemes.forgetDynamicForTest() }

    private fun allThemes() = THEMES.flatMap { listOf(it, it.withMode(!it.dark)) }

    @Test fun netralKeepsThemeOwnColors() {
        AppPrefs.init(app); AppPrefs.choosePalette("netral")
        allThemes().forEach { assertSame(it, ThemeColorOverride.apply(it)) }
    }

    @Test fun materialYouAppliesToEveryThemeAndStaysReadable() {
        AppPrefs.init(app)
        for (you in listOf(roseYou, limeYou)) {
            FreshSchemes.setDynamicForTest(you)
            for (palette in listOf(FreshSchemes.YOU_ID, "mint")) {
                AppPrefs.choosePalette(palette)
                allThemes().forEach { t ->
                    val o = ThemeColorOverride.apply(t)
                    // Latar, kartu, teks, dan gaya tema tetap
                    assertEquals(t.bg, o.bg); assertEquals(t.card, o.card); assertEquals(t.ink, o.ink); assertEquals(t.fx, o.fx)
                    val cardBg = if (t.fx == "lgfull" || t.fx == "nature") t.card.copy(alpha = if (t.dark) 0.76f else 0.7f).compositeOver(if (t.dark) Color.White else Color.Black) else t.card
                    assertTrue("${t.id} dark=${t.dark} $palette aksen", NavInk.contrast(o.accent, cardBg) >= 4.4f)
                    assertTrue("${t.id} dark=${t.dark} $palette tombol", NavInk.contrast(o.ctaInk, o.cta) >= 4.5f)
                    // Teks kartu saldo: putih di kartu gelap, tinta tema di kartu terang (logika kartu saldo di Beranda)
                    val heroInk = if (o.hero.luminance() > 0.5f) o.ink else Color.White
                    if (t.fx != "lgfull" && t.fx != "nature") assertTrue("${t.id} dark=${t.dark} $palette kartu", NavInk.contrast(heroInk, o.hero) >= 3f)
                }
            }
        }
    }

    @Test fun activeThemeFollowsChoice() {
        AppPrefs.init(app)
        ThemeState.init(app)
        FreshSchemes.setDynamicForTest(roseYou)
        try {
            ThemeState.setCustom(app, THEMES.first { it.id == "stroberi" })
            val netral = ThemeState.theme!!.accent
            AppPrefs.choosePalette(FreshSchemes.YOU_ID)
            assertNotEquals(netral, ThemeState.theme!!.accent)
            assertEquals("stroberi", ThemeState.theme!!.id) // tema tidak berganti
            assertEquals(roseYou.hero.of(false), ThemeState.theme!!.hero)
        } finally { ThemeState.setMode(app, "dark") }
    }
}
