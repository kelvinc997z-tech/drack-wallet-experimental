package com.example.moneymanager

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Penjaga kontras tema bawaan: teks dan ikon di atas latar, kartu kaca, blok warna, dan pil harus >= 4,5:1, untuk setiap skema. */
class FreshPaletteContrastTest {
    private fun cr(a: Color, b: Color): Float {
        val (hi, lo) = if (a.luminance() > b.luminance()) a to b else b to a
        return (hi.luminance() + 0.05f) / (lo.luminance() + 0.05f)
    }

    private fun check(s: FreshScheme): List<String> {
        val bad = mutableListOf<String>()
        fun chk(name: String, fg: Color, bg: Color) { val c = cr(fg, bg); if (c < 4.5f) bad += "${s.name} $name %.2f".format(c) }
        with(s) {
            chk("ink/lightBg", lightInk, lightBg)
            chk("dim/lightBg", lightDim, lightBg)
            chk("dim/lightSurface", lightDim, lightSurface)
            chk("accent/lightBg", lightAccent, lightBg)
            chk("accent/lightSurface", lightAccent, lightSurface)
            chk("ink/darkBg", darkInk, darkBg)
            chk("dim/darkBg", darkDim, darkBg)
            chk("dim/darkCard", darkDim, darkCard)
            chk("accent/darkCard", darkAccent, darkCard)
            chk("dim/mist (kartu kaca terang)", lightDim, mist)
            chk("dim/sand (kartu kaca terang)", lightDim, sand)
            chk("dim/darkSurface", darkDim, darkSurface)
            // Efek kaca: teks redup tetap terbaca bila kartu kaca berada tepat di atas cahaya latar
            listOf(glowA, glowB, glowC).forEachIndexed { i, g ->
                if (g.light.alpha > 0f) chk("dim/glow$i terang", lightDim, g.light)
                if (g.dark.alpha > 0f) chk("dim/glow$i gelap", darkDim, g.dark)
            }
            chk("accent/darkBg", darkAccent, darkBg)
            chk("ink/ivory (chip, tombol gelap)", lightInk, ivory)
            chk("ink/white (chip terang)", lightInk, Color.White)
            chk("white/ink (tombol terang)", Color.White, lightInk)
            // Kartu saldo dan ubin, per mode
            for (dk in listOf(false, true)) {
                val m = if (dk) "gelap" else "terang"
                chk("heroText/hero $m", heroText.of(dk), hero.of(dk))
                chk("heroTextDim/hero $m", heroTextDim.of(dk), hero.of(dk))
                for ((n, c) in listOf("tileA" to tileA, "tileB" to tileB, "tileC" to tileC)) {
                    chk("heroInk/$n $m", heroInk.of(dk), c.of(dk))
                    chk("heroDim/$n $m", heroDim.of(dk), c.of(dk))
                }
            }
        }
        return bad
    }

    /**
     * Efek kaca: kartu saldo tembus pandang. Angka besar dan teks redupnya harus tetap terbaca di atas warna
     * kartu yang bercampur dengan latar atau cahaya latar paling terang/gelap di belakangnya.
     */
    private fun checkGlassHero(s: FreshScheme): List<String> {
        val bad = mutableListOf<String>()
        for (dk in listOf(false, true)) {
            val m = if (dk) "gelap" else "terang"
            val behind = listOf(if (dk) s.darkBg else s.lightBg) + listOf(s.glowA, s.glowB, s.glowC).map { it.of(dk) }.filter { it.alpha > 0f }
            for (b in behind) {
                val card = Fresh.heroGlass(s.hero.of(dk)).compositeOver(b)
                val fg = s.heroText.of(dk)
                val dim = fg.copy(alpha = Fresh.HERO_GLASS_DIM).compositeOver(card)
                cr(fg, card).let { if (it < 4.5f) bad += "${s.name} kaca heroText $m %.2f".format(it) }
                cr(dim, card).let { if (it < 4.5f) bad += "${s.name} kaca heroDim $m %.2f".format(it) }
            }
        }
        return bad
    }

    @Test fun glassHeroReadable() {
        val schemes = FreshSchemes.all + FreshSchemes.fromMaterial(androidx.compose.material3.lightColorScheme(), androidx.compose.material3.darkColorScheme())
        val bad = schemes.flatMap { checkGlassHero(it) }
        assertTrue("kontras kurang: $bad", bad.isEmpty())
    }

    @Test fun allSchemesReadable() {
        val bad = FreshSchemes.all.flatMap { check(it) }
        assertTrue("kontras kurang: $bad", bad.isEmpty())
    }

    /** Material You: pemetaan dari skema Material 3 (di sini skema dasar) tetap terbaca. */
    @Test fun materialYouReadable() {
        val bad = check(FreshSchemes.fromMaterial(androidx.compose.material3.lightColorScheme(), androidx.compose.material3.darkColorScheme()))
        assertTrue("kontras kurang: $bad", bad.isEmpty())
    }
}
