package com.example.moneymanager

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R

/** Pola titik halus di latar: jarak 14dp, titik 1dp; putih 8% di latar gelap, hitam 10% di latar terang. */
internal fun DrawScope.drawDotGrid(dark: Boolean = ThemeState.theme?.dark != false) {
    val step = 14 * density
    val r = 1f * density
    val c = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.10f)
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) { drawCircle(c, r, Offset(x, y)); x += step }
        y += step
    }
}

/**
 * Huruf Doto (Google Fonts, SIL OFL 1.1, lisensi di assets/licenses/LICENSE-Doto.txt), font titik bulat,
 * dipakai hanya oleh tema Titik Matriks. Tema lain memakai Plus Jakarta Sans.
 * Doto berupa font variabel (sumbu bobot); di Android di bawah 8 bobotnya tetap bawaan font.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun doto(w: FontWeight, axis: Int) = Font(
    R.font.doto, w, variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(axis))
)

val DotoFamily = FontFamily(
    doto(FontWeight.Normal, 500), doto(FontWeight.Medium, 600), doto(FontWeight.SemiBold, 700),
    doto(FontWeight.Bold, 800), doto(FontWeight.ExtraBold, 900), doto(FontWeight.Black, 900),
)

/** Font judul dan angka besar bila tema Titik Matriks aktif; null = font bawaan. */
fun dotFont(): FontFamily? = if (ThemeState.theme?.fx == "dotmatrix") DotoFamily else null

/** Font teks bawaan saat tema Titik Matriks aktif; null untuk tema lain. */
fun dotTextFamily(): FontFamily? = dotFont()
