package com.example.moneymanager

import androidx.compose.material3.Typography
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.example.R

/*
 * Huruf aplikasi: Plus Jakarta Sans (SIL OFL 1.1, lisensi di assets/licenses/), satu keluarga untuk semuanya.
 *
 * Sans yang agak membulat, bersih dan mudah dibaca. Gayanya:
 * - Judul ExtraBold/Bold dengan jarak huruf sedikit rapat.
 * - Angka besar (saldo) Bold.
 * - Teks Regular/Medium dengan jarak baris lega.
 *
 * Fitur "tnum" (angka tabular) dinyalakan di semua gaya, supaya nominal dalam daftar sejajar
 * dan angka saldo tidak bergeser saat animasi hitung naik.
 */
val JakartaFamily = FontFamily(
    Font(R.font.plusjakarta_regular, FontWeight.Normal),
    Font(R.font.plusjakarta_medium, FontWeight.Medium),
    Font(R.font.plusjakarta_semibold, FontWeight.SemiBold),
    Font(R.font.plusjakarta_bold, FontWeight.Bold),
    Font(R.font.plusjakarta_extrabold, FontWeight.ExtraBold),
)

val DisplayFamily = JakartaFamily
val TextFamily = JakartaFamily

/** Huruf judul: Doto untuk tema Dot Matrix, selain itu Plus Jakarta Sans. */
fun displayFont(): FontFamily = dotFont() ?: DisplayFamily

/**
 * Judul bergaya "kata terakhir tebal": semua kata berat biasa, kata terakhir tebal.
 * Satu kata saja → seluruhnya semi-tebal. Dipakai tema bawaan untuk judul layar, judul bagian dan kartu saldo.
 */
fun emphasis(text: String): AnnotatedString = buildAnnotatedString {
    val cut = text.trimEnd().lastIndexOf(' ')
    if (cut <= 0) {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(text) }
    } else {
        withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(text.substring(0, cut + 1)) }
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(cut + 1)) }
    }
}

private fun TextStyle.fresh(family: FontFamily, tracking: Float? = null, weight: FontWeight? = null) = copy(
    fontFamily = family,
    fontWeight = weight ?: fontWeight,
    fontFeatureSettings = "tnum",
    letterSpacing = tracking?.sp ?: letterSpacing
)

/** Skala Material 3 bawaan: Plus Jakarta Sans di semua gaya, judul tebal, angka tabular di semua gaya. */
val FreshTypography: Typography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.fresh(DisplayFamily, -1.2f, FontWeight.Bold),
        displayMedium = t.displayMedium.fresh(DisplayFamily, -1f, FontWeight.Bold),
        displaySmall = t.displaySmall.fresh(DisplayFamily, -0.8f, FontWeight.Bold),
        headlineLarge = t.headlineLarge.fresh(DisplayFamily, -0.8f, FontWeight.ExtraBold),
        headlineMedium = t.headlineMedium.fresh(DisplayFamily, -0.6f, FontWeight.ExtraBold),
        headlineSmall = t.headlineSmall.fresh(DisplayFamily, -0.4f, FontWeight.Bold),
        titleLarge = t.titleLarge.fresh(DisplayFamily, -0.3f, FontWeight.Bold),
        titleMedium = t.titleMedium.fresh(TextFamily),
        titleSmall = t.titleSmall.fresh(TextFamily),
        bodyLarge = t.bodyLarge.fresh(TextFamily, 0f),
        bodyMedium = t.bodyMedium.fresh(TextFamily, 0f),
        bodySmall = t.bodySmall.fresh(TextFamily),
        labelLarge = t.labelLarge.fresh(TextFamily, 0.1f),
        labelMedium = t.labelMedium.fresh(TextFamily),
        labelSmall = t.labelSmall.fresh(TextFamily),
    )
}

/** Skala huruf tema Titik Matriks: semua gaya Material (tombol, chip, dialog, lembar) memakai Doto, jaraknya dirapatkan supaya selebar huruf biasa. */
val DotTypography: Typography = FreshTypography.let { t ->
    fun TextStyle.dot() = copy(fontFamily = DotoFamily, letterSpacing = DOT_TRACKING)
    t.copy(
        t.displayLarge.dot(), t.displayMedium.dot(), t.displaySmall.dot(), t.headlineLarge.dot(), t.headlineMedium.dot(), t.headlineSmall.dot(),
        t.titleLarge.dot(), t.titleMedium.dot(), t.titleSmall.dot(), t.bodyLarge.dot(), t.bodyMedium.dot(), t.bodySmall.dot(),
        t.labelLarge.dot(), t.labelMedium.dot(), t.labelSmall.dot(),
    )
}

/** Skala huruf untuk tema aktif. */
fun appTypography(): Typography = if (dotFont() != null) DotTypography else FreshTypography
