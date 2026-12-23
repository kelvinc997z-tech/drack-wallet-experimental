package com.example.moneymanager

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tab aktif di bilah bawah (kaca, dan polos saat Efek kaca mati) harus terbaca di atas penandanya,
 * dan teks sekunder di kartu kaca tema kaca penuh harus terbaca di atas wallpaper paling buruk, untuk semua palet, tema, terang/gelap.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavContrastTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun check(label: String, out: MutableList<String>) {
        for (glassOn in listOf(true, false)) {
            AppPrefs.chooseGlassFx(glassOn)
            val d = ThemeState.isDark
            val s = NavInk.solid(d)
            val c1 = NavInk.contrast(s.container, s.inactive)
            val c2 = NavInk.contrast(s.pill, s.selected)
            val g = NavInk.glass(d)
            val c3 = NavInk.contrast(g.lens, g.selected)
            val tag = "$label ${if (d) "gelap" else "terang"} kaca=$glassOn"
            if (c1 < 4.5f) out += "$tag tab lain di bilah polos $c1"
            if (c2 < 4.5f) out += "$tag pil polos $c2"
            // Pil harus tampak beda dari bilahnya, dan bilah polos tidak boleh tembus pandang
            if (NavInk.contrast(s.container, s.pill) < 1.15f) out += "$tag pil polos hampir tidak terlihat ${NavInk.contrast(s.container, s.pill)}"
            if (s.container.alpha < 1f || s.pill.alpha < 1f) out += "$tag bilah polos tembus pandang"
            if (c3 < 3f) out += "$tag lensa $c3"
            val t = ThemeState.theme
            if (NavInk.contrast(Dim, NavInk.card()) < 4.5f) out += "$tag teks sekunder di kartu ${NavInk.contrast(Dim, NavInk.card())}"
            if (t != null && isFullGlassTheme()) {
                // wallpaper terburuk: hitam di tema terang, putih di tema gelap
                val worst = if (d) Color.White else Color.Black
                val bg = GlassFrost.fill(d).compositeOver(worst)
                val c = NavInk.contrast(Dim, bg)
                if (c < 4.5f) out += "$tag teks sekunder di kaca $c"
            }
        }
    }

    @Test fun selectedTabAndGlassTextReadableEverywhere() {
        AppPrefs.init(app)
        ThemeState.init(app)
        FreshSchemes.loadDynamic(app)
        val bad = mutableListOf<String>()
        try {
            for (p in listOf("netral", "mint", FreshSchemes.YOU_ID)) {
                AppPrefs.choosePalette(p)
                for (mode in listOf("light", "dark")) { ThemeState.setMode(app, mode); check("palet $p", bad) }
            }
            AppPrefs.choosePalette("netral")
            for (t in THEMES.filter { it.id in KEPT_THEME_IDS }) {
                ThemeState.setCustom(app, t)
                check("tema ${t.id}", bad)
                ThemeState.toggle(app, !t.dark)
                check("tema ${t.id} dibalik", bad)
            }
        } finally {
            AppPrefs.chooseGlassFx(true); AppPrefs.choosePalette("netral"); ThemeState.setMode(app, "dark")
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
}
