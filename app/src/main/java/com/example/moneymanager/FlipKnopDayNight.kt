package com.example.moneymanager

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val LocalIsDark = compositionLocalOf { true }

class ThemePreference(context: Context) {
    private val prefs = context.getSharedPreferences("drackwallet_theme", Context.MODE_PRIVATE)
    var isDark: Boolean
        get() = prefs.getBoolean("is_dark", true)
        set(value) = prefs.edit().putBoolean("is_dark", value).apply()
    /** Dua nada: latar terang, kartu utama (hero) gelap. Hanya berlaku saat isDark = false. */
    var twoTone: Boolean
        get() = prefs.getBoolean("two_tone", false)
        set(value) = prefs.edit().putBoolean("two_tone", value).apply()
    /** Tema kustom (ThemesGen.kt); "" = Terang/Dua nada/Gelap bawaan. */
    var custom: String
        get() = prefs.getString("custom_theme", "").orEmpty()
        set(value) = prefs.edit().putString("custom_theme", value).apply()

    fun saveTheme(id: String, dark: Boolean, twoTone: Boolean) {
        prefs.edit().putString("custom_theme", id).putBoolean("is_dark", dark)
            .putBoolean("two_tone", twoTone).apply()
    }
}

/**
 * Global reactive Theme State holding Dark/Light mode state.
 * Any component reading ThemeState.isDark will automatically and instantly
 * recompose upon toggle.
 */
/**
 * Varian gelap yang dirancang per tema (tema ini aslinya hanya punya versi terang). Warna tetap dari keluarga
 * tema yang sama, aksen dibuat lebih terang supaya tetap kontras di latar gelap.
 * Kartu saldo dan tombol utama sewarna dengan teks putih; aksen terang dipakai untuk teks dan ikon.
 * Urutan: bg, card, ink, dim, accent, hero, cta, ctaInk.
 */
private val DARK_VARIANTS: Map<String, List<Long>> = mapOf(
    "stroberi" to listOf(0xFF1C1016, 0xFF2A1820, 0xFFFBE9EF, 0xFFC79AAB, 0xFFF0709E, 0xFFB8336A, 0xFFB8336A, 0xFFFFFFFF),
    "matcha" to listOf(0xFF121A10, 0xFF1C2718, 0xFFEAF2E2, 0xFFA3B396, 0xFF8CC063, 0xFF3F6A2A, 0xFF3F6A2A, 0xFFFFFFFF),
    "boba" to listOf(0xFF1A130E, 0xFF271D16, 0xFFF6ECE0, 0xFFBFA690, 0xFFD39A6A, 0xFF7A4C2E, 0xFF7A4C2E, 0xFFFFFFFF),
    "kapas" to listOf(0xFF10132A, 0xFF1A1E3D, 0xFFECEEFF, 0xFFA4A9D6, 0xFF8E95F2, 0xFF4A50B8, 0xFF4A50B8, 0xFFFFFFFF),
    "rainbow" to listOf(0xFF140F1E, 0xFF201A2E, 0xFFF4EEFF, 0xFFB2A7C8, 0xFFA77BF3, 0xFF6F35D9, 0xFF6F35D9, 0xFFFFFFFF),
    // Liquid Glass gelap: arang netral dan aksen putih kaca, tanpa biru (permintaan Kelvin)
    "lgfull" to listOf(0xFF0E0E10, 0xFF1A1A1D, 0xFFF2F2F4, 0xFFA6A6AD, 0xFFE6E6EA, 0xFF2A2A2E, 0xFFF2F2F4, 0xFF111114),
)

/** Turunan terang/gelap dari tema yang sama: varian gelap rancangan sendiri bila ada, selain itu aksen dipertahankan dan latar/kartu/teks disesuaikan. */
internal fun ThemeDef.withMode(dark: Boolean): ThemeDef {
    if (dark) DARK_VARIANTS[id]?.let { c ->
        val k = c.map { Color(it) }
        return copy(dark = true, bg = k[0], card = k[1], ink = k[2], dim = k[3], accent = k[4], hero = k[5], cta = k[6], ctaInk = k[7])
    }
    // Kustom dari pengguna: warna dihitung ulang supaya aksen dan tombol tetap terbaca di mode kebalikannya
    if (id == CUSTOM_THEME_ID) return buildCustomTheme(accent, if (dark) androidx.compose.ui.graphics.lerp(Color(0xFF0E0E10), accent, 0.03f) else androidx.compose.ui.graphics.lerp(Color.White, accent, 0.07f))
    val bg2 = if (dark) androidx.compose.ui.graphics.lerp(Color(0xFF0E0E10), accent, 0.03f) else androidx.compose.ui.graphics.lerp(Color.White, accent, 0.07f)
    val card2 = if (dark) androidx.compose.ui.graphics.lerp(bg2, Color.White, 0.08f) else Color.White
    val ink2 = if (dark) Color(0xFFF2F4F8) else Color(0xFF14181F)
    return copy(dark = dark, bg = bg2, card = card2, ink = ink2, dim = androidx.compose.ui.graphics.lerp(ink2, bg2, 0.3f), hero = if (dark) androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.25f) else hero)
}

internal const val MATRIX_THEME_ID = "titik"
internal const val MATRIX_LIGHT_THEME_ID = "titikterang"

internal fun matrixThemeId(dark: Boolean) = if (dark) MATRIX_THEME_ID else MATRIX_LIGHT_THEME_ID

object ThemeState {
    var isDark by mutableStateOf(true)
    var twoTone by mutableStateOf(false)
    var customId by mutableStateOf("")

    /** Hasil terakhir beserta masukannya. Dibaca ratusan kali per frame, jadi temanya hanya disusun ulang bila masukannya berubah. */
    private class Memo(val id: String, val pro: Boolean, val want: Boolean?, val accent: Color, val bg: Color, val scheme: FreshScheme, val theme: ThemeDef?)
    @Volatile private var memo: Memo? = null

    /** Tema kustom yang berlaku: tema gratis, atau semua tema untuk akun Pro (sama dengan activeTheme di web). */
    val theme: ThemeDef? get() {
        val chosen = customId
        if (chosen.isEmpty()) return null
        val id = natureResolve(if (chosen == MATRIX_THEME_ID || chosen == MATRIX_LIGHT_THEME_ID) matrixThemeId(isDark) else chosen)
        val pro = Pro.isPro; val want = modeOverride; val accent = CustomThemeState.accent; val bg = CustomThemeState.bg; val scheme = FreshSchemes.active
        memo?.let { if (it.id == id && it.pro == pro && it.want == want && it.accent == accent && it.bg == bg && it.scheme === scheme) return it.theme }
        val base = if (id == CUSTOM_THEME_ID) (if (pro) buildCustomTheme(accent, bg) else null)
        else THEMES.firstOrNull { it.id == id && it.id in KEPT_THEME_IDS && (it.free || pro) }
        val moded = if (base != null && want != null && base.dark != want) base.withMode(want) else base
        // Warna pilihan (Netral / Material You / lainnya) berlaku di semua tema
        return moded?.let { ThemeColorOverride.apply(it) }.also { memo = Memo(id, pro, want, accent, bg, scheme, it) }
    }

    /** Pilihan terang/gelap dari tombol siang/malam untuk tema yang tidak punya pasangan siang/malam sendiri; null = bawaan tema. */
    var modeOverride by mutableStateOf<Boolean?>(null)

    /** Alam Live memilih versi siang/malam dari jam dan cuaca. */
    private fun natureResolve(id: String) = if (id == NATURE_DAY_ID || id == NATURE_NIGHT_ID) (if (NatureWeather.night) NATURE_NIGHT_ID else NATURE_DAY_ID) else id

    fun init(context: Context) {
        val p = ThemePreference(context)
        val storedTheme = p.custom
        isDark = if (storedTheme == MATRIX_LIGHT_THEME_ID) false else p.isDark
        twoTone = p.twoTone && !isDark
        customId = if (storedTheme == MATRIX_LIGHT_THEME_ID) MATRIX_THEME_ID else storedTheme
        modeOverride = isDark.takeIf { customId.isNotEmpty() && customId != NATURE_DAY_ID && customId != NATURE_NIGHT_ID }
        if (storedTheme == MATRIX_LIGHT_THEME_ID) {
            p.saveTheme(MATRIX_THEME_ID, dark = false, twoTone = false)
        }
        CustomThemeState.init(context)
        AppPrefs.init(context)
        // Warna wallpaper untuk Material You. Harus di sini (bukan di satu Activity saja): Activity peluncur yang
        // sebenarnya adalah com.example.MainActivity, dan tanpa ini pilihan Material You selalu jatuh ke Netral.
        FreshSchemes.loadDynamic(context)
    }

    /** "light" | "twotone" | "dark" */
    val mode: String get() = if (theme != null) "custom" else if (isDark) "dark" else if (twoTone) "twotone" else "light"

    /** Thumbelina (siang) dan Thumbelina Malam adalah satu tema: terang/gelap menukar keduanya. Null bila bukan tema ini. */
    private fun thumbelinaSibling(dark: Boolean): ThemeDef? =
        if (theme?.id == "thumbelina" || theme?.id == "thumbelinamalam") THEMES.firstOrNull { it.id == if (dark) "thumbelinamalam" else "thumbelina" } else null

    fun setMode(context: Context, mode: String) {
        if (mode == "dark" || mode == "light") thumbelinaSibling(mode == "dark")?.let { return setCustom(context, it) }
        modeOverride = null
        val p = ThemePreference(context)
        isDark = mode == "dark"; twoTone = mode == "twotone"; customId = ""
        p.saveTheme("", isDark, twoTone)
        DrackWidget.updateAfterTheme(context)
    }

    /** Pasang tema kustom; mode gelap/terang mengikuti tema. */
    fun setCustom(context: Context, t: ThemeDef) {
        if (t.id == NATURE_DAY_ID || t.id == NATURE_NIGHT_ID) NatureWeather.manualNight = null
        modeOverride = null
        val dark = if (t.id == MATRIX_THEME_ID) isDark else t.dark
        customId = if (t.id == MATRIX_LIGHT_THEME_ID) MATRIX_THEME_ID else t.id
        isDark = dark
        twoTone = false
        ThemePreference(context).saveTheme(customId, dark, twoTone = false)
        DrackWidget.updateAfterTheme(context) // widget ikut warna tema
    }

    fun toggle(context: Context, newMode: Boolean? = null) {
        val target = newMode ?: !isDark
        // Alam Live: tombol siang/malam tetap di tema ini, hanya menukar pemandangan siang/malam
        if (theme?.id == NATURE_DAY_ID || theme?.id == NATURE_NIGHT_ID) {
            NatureWeather.manualNight = target
            isDark = target
            ThemePreference(context).isDark = target
            DrackWidget.updateAfterTheme(context)
            return
        }
        thumbelinaSibling(target)?.let { return setCustom(context, it) }
        val active = theme
        if (active != null) {
            modeOverride = target
            isDark = target
            ThemePreference(context).isDark = target
            DrackWidget.updateAfterTheme(context)
            return
        }
        isDark = target
        twoTone = false
        customId = ""
        ThemePreference(context).saveTheme("", target, twoTone = false)
        DrackWidget.updateAfterTheme(context)
    }
}

/**
 * Saklar terang/gelap di semua layar. Nama lama dipertahankan agar pemanggil tetap bekerja;
 * sekarang menampilkan [ThemeModePill] (pil matahari/bulan yang ikut tema).
 */
@Composable
fun FlipKnopDayNight(
    isDark: Boolean = LocalIsDark.current,
    onToggle: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    ThemeModePill(isDark = isDark, onToggle = onToggle, modifier = modifier)
}
