package com.example.moneymanager

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tema yang aslinya hanya terang punya varian gelap sendiri yang terbaca. */
class ThemeDarkVariantTest {
    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private val lightOnly = listOf("stroberi", "matcha", "boba", "kapas", "rainbow", "lgfull")

    @Test fun everyLightOnlyThemeHasReadableDarkVariant() {
        for (id in lightOnly) {
            val t = THEMES.first { it.id == id }
            val d = t.withMode(true)
            assertTrue("$id harus gelap", d.dark && d.bg.luminance() < 0.05f)
            assertTrue("$id: teks di kartu kurang kontras", contrast(d.ink, d.card) >= 7f)
            assertTrue("$id: teks redup kurang kontras", contrast(d.dim, d.card) >= 4.5f)
            assertTrue("$id: tombol utama kurang kontras", contrast(d.ctaInk, d.cta) >= 4.5f)
        }
    }

    @Test fun thumbelinaMalamIsReallyDark() {
        val d = THEMES.first { it.id == "thumbelinamalam" }
        assertTrue(d.card.luminance() < 0.05f)
        assertTrue(contrast(d.ink, d.card) >= 7f)
        assertTrue(contrast(d.dim, d.card) >= 4.5f)
    }

    @Test fun previewFollowsMode() {
        assertEquals("thumbelinamalam", themePreviewFor(THEMES.first { it.id == "thumbelina" }, true).let { if (it.dark) "thumbelinamalam" else "thumbelina" })
        assertTrue(themePreviewFor(THEMES.first { it.id == "stroberi" }, true).dark)
        assertTrue(!themePreviewFor(THEMES.first { it.id == MATRIX_THEME_ID }, false).dark)
    }
}
