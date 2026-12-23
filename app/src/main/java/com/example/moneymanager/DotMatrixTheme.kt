package com.example.moneymanager

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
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
    // Satu tingkat lebih tebal dari nama bobotnya: titik tetap terpisah, tapi teks kecil tidak pucat
    doto(FontWeight.Normal, 650), doto(FontWeight.Medium, 720), doto(FontWeight.SemiBold, 780),
    doto(FontWeight.Bold, 840), doto(FontWeight.ExtraBold, 900), doto(FontWeight.Black, 900),
)

/** Doto selebar mesin tik (0,6 em per huruf); dirapatkan sedikit supaya kalimat tidak lebih panjang dari huruf biasa. */
val DOT_TRACKING = (-0.05).em

/** Font judul dan angka besar bila tema Titik Matriks aktif; null = font bawaan. */
fun dotFont(): FontFamily? = if (ThemeState.theme?.fx == "dotmatrix") DotoFamily else null

/**
 * Baris keterangan satu baris (mis. "Makan · GoPay · 23 Des"). Huruf Doto selebar mesin tik (semua huruf 0,6 em), jadi di
 * tema Titik Matriks jaraknya dirapatkan dan ukurannya mengecil seperlunya supaya tidak terpotong. Tema lain: teks biasa.
 */
@androidx.compose.runtime.Composable
fun DetailLine(text: String, color: Color, size: Float, weight: FontWeight? = null, maxLines: Int = 1, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val family = dotFont()
    if (family == null) {
        androidx.compose.material3.Text(text, color = color, fontSize = size.sp, fontWeight = weight, maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    androidx.compose.foundation.text.BasicText(
        text.replace(Regex("\\s*·\\s*"), "·"), modifier = modifier,
        style = androidx.compose.material3.LocalTextStyle.current.copy(color = color, fontSize = size.sp, fontWeight = weight, fontFamily = family, letterSpacing = DOT_TRACKING),
        maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size.sp, stepSize = 0.5.sp)
    )
}

/** Font teks bawaan saat tema Titik Matriks aktif; null untuk tema lain. */
fun dotTextFamily(): FontFamily? = dotFont()
