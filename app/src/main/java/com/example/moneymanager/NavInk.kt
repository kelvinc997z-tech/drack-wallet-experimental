package com.example.moneymanager

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * Warna tab aktif di bilah bawah. Ikon dan label di atas penanda (gelembung, pil, atau lensa kaca)
 * selalu diambil dari warna penanda itu sendiri, supaya tidak hilang (mis. ikon putih di atas gelembung krem).
 */
object NavInk {
    /** Rasio kontras WCAG antara dua warna (1..21). */
    fun contrast(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f
        val lb = b.luminance() + 0.05f
        return max(la, lb) / min(la, lb)
    }

    private val darkInk = Color(0xFF151515)

    /** Tinta gelap atau putih, mana yang lebih kontras di atas [bg]. */
    fun on(bg: Color): Color {
        val solid = bg.copy(alpha = 1f)
        return if (contrast(solid, darkInk) >= contrast(solid, Color.White)) darkInk else Color.White
    }

    /** Geser [fg] ke arah tinta gelap/putih sampai kontrasnya di atas [bg] paling tidak [min]. */
    fun readable(fg: Color, bg: Color, min: Float = 4.5f): Color {
        val solidBg = bg.copy(alpha = 1f)
        val target = on(solidBg)
        var c = fg.copy(alpha = 1f)
        var k = 0
        while (contrast(c, solidBg) < min && k < 10) { c = androidx.compose.ui.graphics.lerp(c, target, 0.2f); k++ }
        return c
    }

    /** [c] sebagai teks di atas isian [tint] warna itu sendiri pada kartu tema: digeser seperlunya sampai kontrasnya cukup. */
    fun legible(c: Color, tint: Float = 0f): Color = readable(c, c.copy(alpha = tint).compositeOver(card()))

    /** Warna kartu (buram) yang dipakai tema aktif; dasar perhitungan teks sekunder. */
    fun card(): Color = ThemeState.theme?.card ?: if (ThemeState.isDark) Fresh.DarkCard else Color.White

    /** Warna bilah saat Efek kaca mati: kapsul padat, pil tab aktif, tinta tab aktif, tinta tab lain, garis tepi. */
    data class Solid(val container: Color, val pill: Color, val selected: Color, val inactive: Color, val edge: Color)

    fun solid(isDark: Boolean): Solid {
        val t = ThemeState.theme
        val container = t?.card ?: if (isDark) Fresh.DarkCard else Fresh.LightSurface
        val ink = t?.ink ?: if (isDark) Fresh.DarkInk else Fresh.LightInk
        // Pil abu-abu yang sama dengan lensa Liquid Glass: abu hangat di terang, abu terang tipis di gelap
        val pill = if (isDark) ink.copy(alpha = 0.16f).compositeOver(container)
            else Fresh.navLens(false).let { Color(container.red * it.red, container.green * it.green, container.blue * it.blue) }
        val dim = readable(if (t == null) (if (isDark) Fresh.DarkDim else Fresh.LightDim) else t.dim, container)
        return Solid(container, pill, if (contrast(ink, pill) >= 4.5f) ink else on(pill), dim, ink.copy(alpha = if (isDark) 0.12f else 0.10f))
    }

    /** Warna bilah kaca: isi kapsul, warna lensa, tinta tab aktif (di bawah lensa), tinta tab lain. */
    data class Glass(val container: Color, val lensTint: Color, val lens: Color, val selected: Color, val inactive: Color)

    fun glass(isDark: Boolean): Glass {
        val lux = ThemeState.theme == null
        val strongGlass = lux && AppPrefs.glassFx
        val navAlpha = if (Perf.lite || (strongGlass && android.os.Build.VERSION.SDK_INT < 31)) 0.94f else if (strongGlass) 0.80f else 0.72f
        val container = if (lux) (if (isDark) Fresh.DarkCard.copy(alpha = navAlpha) else Color.White.copy(alpha = navAlpha))
            else if (isDark) Color(0xFF1C1C1F).copy(alpha = 0.60f) else Color.White.copy(alpha = 0.62f)
        // Mode terang: pil abu-abu yang sama dengan Netral di semua tema, supaya tab aktif terlihat jelas
        val lensTint = if (lux || !isDark) Fresh.navLens(isDark) else Color.Transparent
        // Tema kustom gelap: tab aktif putih netral, atau aksen pilihan Warna (Hijau Mentega / Material You); tidak emas, tidak biru
        val darkSel = if (FreshSchemes.active.id == FreshSchemes.Netral.id) Color.White else (ThemeState.theme?.accent ?: Color.White)
        val base = if (lux) (if (isDark) Fresh.DarkInk else Fresh.LightInk) else if (isDark) darkSel else Color(0xFF151515)
        val inactive = if (lux) (if (isDark) Fresh.DarkDim else Fresh.LightDim) else if (isDark) Color(0xFFD8DEE9) else Color(0xFF1E293B)
        // Perkiraan warna lensa: isi kapsul di atas latar, dikali warna lensa, lalu kilau putih tipis
        val bg = if (isDark) Color(0xFF101010) else Color(0xFFF4F2EE)
        var lens = container.compositeOver(bg)
        if (lensTint.alpha > 0f) lens = Color(lens.red * lensTint.red, lens.green * lensTint.green, lens.blue * lensTint.blue)
        lens = Color.White.copy(alpha = 0.16f).compositeOver(lens)
        val selected = if (contrast(base, lens) >= 4.5f) base else on(lens)
        return Glass(container, lensTint, lens, selected, inactive)
    }
}
