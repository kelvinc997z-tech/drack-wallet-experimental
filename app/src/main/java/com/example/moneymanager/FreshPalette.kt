package com.example.moneymanager

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver

/*
 * Palet tema bawaan (mode terang dan gelap, tanpa tema kustom).
 *
 * Tampilan tema bawaan sengaja bersih: latar krem polos, kartu putih bertepi tipis, satu angka besar dan satu
 * tombol utama per kartu, tanpa hiasan. Warna aksen dipilih pengguna di Pengaturan > Tema > Warna
 * ([AppPrefs.palette]); semua warna ada di satu [FreshScheme] supaya mudah ditambah atau ditukar.
 *
 * Aturan untuk semua skema:
 * - Kartu saldo dan ubin memakai [FreshScheme.hero] / tile*, teksnya [FreshScheme.heroInk] / [FreshScheme.heroDim]
 *   untuk mode yang sama, jadi kontras selalu dihitung per mode.
 * - Tombol utama pil hitam (terang) / pil gading (gelap).
 * - Kaca cair tetap di navigasi bawah.
 * - Warna arti: hijau/merah untuk uang masuk/keluar, merah/oranye/kuning untuk penanda status kecil.
 * Kontras dijaga FreshPaletteContrastTest untuk setiap skema dan mode.
 */

/** Warna yang berbeda antara mode terang dan gelap. */
data class Duo(val light: Color, val dark: Color) {
    fun of(dark: Boolean) = if (dark) this.dark else light
}

data class FreshScheme(
    val id: String,
    val name: String,
    // Terang
    val lightBg: Color, val lightSurface: Color, val lightInk: Color, val lightDim: Color, val lightMuted: Color,
    val lightSubtle: Color, val lightControl: Color, val lightOutline: Color, val lightAccent: Color, val lightShadow: Color,
    // Gelap
    val darkBg: Color, val darkSurface: Color, val darkCard: Color, val darkInk: Color, val darkDim: Color, val darkAccent: Color,
    /** Kartu saldo: satu bidang warna datar, dengan teks dan teks redupnya. */
    val hero: Duo, val heroText: Duo, val heroTextDim: Duo,
    /** Ubin statistik dan blok kecil: A (pemasukan), B (netral), C (pengeluaran). */
    val tileA: Duo, val tileB: Duo, val tileC: Duo,
    /** Tepi tipis kartu saldo dan ubin. Transparan bila warna blok sudah cukup memisahkan. */
    val blockBorder: Duo,
    /** Teks di atas ubin. */
    val heroInk: Duo, val heroDim: Duo,
    // Pil terang dan permukaan kaca terang
    val ivory: Color, val mist: Color, val sand: Color,
    /** Warna lensa kaca di bilah navigasi bawah (dikalikan ke isi lensa). Transparan = kilau putih biasa. */
    val navLens: Duo,
    /** Latar kaca: tiga cahaya lembut yang dikaburkan di belakang kartu (rendah kontras). */
    val glowA: Duo = Duo(Color.Transparent, Color.Transparent),
    val glowB: Duo = Duo(Color.Transparent, Color.Transparent),
    val glowC: Duo = Duo(Color.Transparent, Color.Transparent),
)

object FreshSchemes {
    /** "Netral": krem dan putih, tinta hitam, abu-abu hangat. Bawaan. */
    val Netral = FreshScheme(
        id = "netral", name = "Netral",
        lightBg = Color(0xFFF4F2EE), lightSurface = Color(0xFFFFFFFF), lightInk = Color(0xFF151515), lightDim = Color(0xFF5C5B57),
        lightMuted = Color(0xFF8F8D88), lightSubtle = Color(0xFFEFEDE9), lightControl = Color(0xFFEAE7E2), lightOutline = Color(0xFFE2DFD9),
        lightAccent = Color(0xFF3A3936), lightShadow = Color(0xFF5E5A52),
        darkBg = Color(0xFF0F0F0F), darkSurface = Color(0xFF181818), darkCard = Color(0xFF1C1C1C), darkInk = Color(0xFFF3F2EF),
        darkDim = Color(0xFFA8A6A1), darkAccent = Color(0xFFE8E6E1),
        hero = Duo(Color(0xFF151515), Color(0xFFEDEBE6)),
        heroText = Duo(Color(0xFFFFFFFF), Color(0xFF151515)),
        heroTextDim = Duo(Color(0xFFB4B2AD), Color(0xFF55534F)),
        tileA = Duo(Color(0xFFF1EFEB), Color(0xFF242424)),
        tileB = Duo(Color(0xFFF1EFEB), Color(0xFF242424)),
        tileC = Duo(Color(0xFFF1EFEB), Color(0xFF242424)),
        blockBorder = Duo(Color(0xFFE6E3DD), Color(0xFF2A2A2A)),
        heroInk = Duo(Color(0xFF151515), Color(0xFFF3F2EF)),
        heroDim = Duo(Color(0xFF5C5B57), Color(0xFFA8A6A1)),
        ivory = Color(0xFFEDEBE6), mist = Color(0xFFF1EFEB), sand = Color(0xFFE9E5DD),
        navLens = Duo(Color(0xFFE4E1DB), Color.Transparent),
        // Netral: pasir hangat, kabut abu kebiruan, krem; gelap: kilau hangat dan dingin yang sangat redup
        glowA = Duo(Color(0xFFE3D6C2), Color(0xFF2C2722)),
        glowB = Duo(Color(0xFFD3DAE0), Color(0xFF1F252B)),
        glowC = Duo(Color(0xFFEDE3D3), Color(0xFF262321)),
    )

    /** "Mint Mentega": krem hangat, kartu saldo mint, ubin kuning mentega. */
    val MintMentega = FreshScheme(
        id = "mint", name = "Mint Mentega",
        lightBg = Color(0xFFF7F4EE), lightSurface = Color(0xFFFFFFFF), lightInk = Color(0xFF161616), lightDim = Color(0xFF5A5954),
        lightMuted = Color(0xFF8F8D86), lightSubtle = Color(0xFFF0EDE6), lightControl = Color(0xFFEBE7DF), lightOutline = Color(0xFFE3DFD6),
        lightAccent = Color(0xFF2F5A33), lightShadow = Color(0xFF5E5A52),
        darkBg = Color(0xFF101110), darkSurface = Color(0xFF191A19), darkCard = Color(0xFF1D1E1D), darkInk = Color(0xFFF2F2EE),
        darkDim = Color(0xFFA7A9A3), darkAccent = Color(0xFFCDEBB8),
        hero = Duo(Color(0xFFD5EFC3), Color(0xFFD5EFC3)),
        heroText = Duo(Color(0xFF161616), Color(0xFF161616)),
        heroTextDim = Duo(Color(0xFF45463F), Color(0xFF45463F)),
        tileA = Duo(Color(0xFFFDE7A7), Color(0xFFFDE7A7)),
        tileB = Duo(Color(0xFFE7F5DD), Color(0xFFE7F5DD)),
        tileC = Duo(Color(0xFFFDE7A7), Color(0xFFFDE7A7)),
        blockBorder = Duo(Color.Transparent, Color.Transparent),
        heroInk = Duo(Color(0xFF161616), Color(0xFF161616)),
        heroDim = Duo(Color(0xFF45463F), Color(0xFF45463F)),
        ivory = Color(0xFFEEEBE4), mist = Color(0xFFF0EDE6), sand = Color(0xFFEAE5DA),
        navLens = Duo(Color(0xFFD5EFC3), Color.Transparent),
        glowA = Duo(Color(0xFFC9EBB3), Color(0xFF1E3322)),
        glowB = Duo(Color(0xFFFBE2A0), Color(0xFF332E1C)),
        glowC = Duo(Color(0xFFE2F3D6), Color(0xFF1C2A1F)),
    )

    val all = listOf(Netral, MintMentega)

    /** Id pilihan "Material You" (warna dari wallpaper, Android 12+). */
    const val YOU_ID = "you"

    /** Material You hanya ada di Android 12 (API 31) ke atas. */
    val youSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** Skema Material You dari wallpaper; null bila belum dimuat atau Android di bawah 12. */
    var you by mutableStateOf<FreshScheme?>(null); private set

    /** Baca ulang warna wallpaper. Dipanggil saat Activity dibuat (ganti wallpaper membuat Activity dibuat ulang). */
    fun loadDynamic(ctx: Context) {
        you = if (youSupported) fromMaterial(dynamicLightColorScheme(ctx), dynamicDarkColorScheme(ctx)) else null
    }

    /** Hanya untuk tes: pakai warna wallpaper tertentu. */
    internal fun setDynamicForTest(s: FreshScheme?) { you = s }

    /** Hanya untuk tes: lupakan warna wallpaper, seperti proses aplikasi yang baru dibuka. */
    internal fun forgetDynamicForTest() { you = null }

    /** Pilihan di Pengaturan > Tema > Warna: skema tetap, ditambah Material You bila didukung. */
    val choices: List<Pair<String, String>> get() = all.map { it.id to it.name } + (if (youSupported) listOf(YOU_ID to "Material You") else emptyList())

    /** Skema pilihan pengguna (Pengaturan > Tema > Warna). Material You di Android lama jatuh ke Netral. */
    val active: FreshScheme get() = if (AppPrefs.palette == YOU_ID) you ?: Netral else all.firstOrNull { it.id == AppPrefs.palette } ?: Netral

    /**
     * Petakan skema warna Material 3 (dari wallpaper) ke susunan Bersih: tata letak dan huruf sama,
     * hanya aksen dan permukaan yang ikut nada wallpaper. Kartu tetap terang di mode terang dan gelap di mode gelap;
     * kartu saldo memakai wadah primer, ubin memakai wadah sekunder, cahaya latar memakai ketiga wadah.
     */
    fun fromMaterial(l: ColorScheme, d: ColorScheme): FreshScheme {
        fun dim(on: Color, bg: Color) = on.copy(alpha = 0.74f).compositeOver(bg)
        fun glowDark(c: Color) = c.copy(alpha = 0.42f).compositeOver(d.surface)
        return FreshScheme(
            id = YOU_ID, name = "Material You",
            lightBg = l.surfaceContainerLow, lightSurface = l.surfaceContainerLowest, lightInk = l.onSurface, lightDim = l.onSurfaceVariant,
            lightMuted = l.outline, lightSubtle = l.surfaceContainer, lightControl = l.surfaceContainerHigh, lightOutline = l.outlineVariant,
            lightAccent = l.primary, lightShadow = Netral.lightShadow,
            darkBg = d.surface, darkSurface = d.surfaceContainerLow, darkCard = d.surfaceContainer, darkInk = d.onSurface,
            darkDim = d.onSurfaceVariant, darkAccent = d.primary,
            hero = Duo(l.primaryContainer, d.primaryContainer),
            heroText = Duo(l.onPrimaryContainer, d.onPrimaryContainer),
            heroTextDim = Duo(dim(l.onPrimaryContainer, l.primaryContainer), dim(d.onPrimaryContainer, d.primaryContainer)),
            tileA = Duo(l.secondaryContainer, d.secondaryContainer),
            tileB = Duo(l.secondaryContainer, d.secondaryContainer),
            tileC = Duo(l.secondaryContainer, d.secondaryContainer),
            blockBorder = Duo(Color.Transparent, Color.Transparent),
            heroInk = Duo(l.onSecondaryContainer, d.onSecondaryContainer),
            heroDim = Duo(dim(l.onSecondaryContainer, l.secondaryContainer), dim(d.onSecondaryContainer, d.secondaryContainer)),
            ivory = l.primaryContainer, mist = l.surfaceContainer, sand = l.surfaceContainerHigh,
            navLens = Duo(l.primaryContainer, Color.Transparent),
            glowA = Duo(l.primaryContainer, glowDark(d.primaryContainer)),
            glowB = Duo(l.tertiaryContainer, glowDark(d.tertiaryContainer)),
            glowC = Duo(l.secondaryContainer, glowDark(d.secondaryContainer)),
        )
    }
}

/**
 * Warna pilihan (Pengaturan > Tampilan > Warna) berlaku di semua tema, bukan hanya tema bawaan.
 * Netral = warna bawaan tema itu sendiri (tanpa perubahan). Hijau Mentega dan Material You mengganti aksen,
 * tombol utama, dan kartu saldo. Latar, kartu, teks, dan gaya tema (kaca, bunga, titik) tetap,
 * dan aksen dijaga terbaca (≥ 4,5:1) di atas kartu tema dalam mode terang maupun gelap.
 */
object ThemeColorOverride {
    private var cache: Triple<ThemeDef, FreshScheme, ThemeDef>? = null

    fun apply(t: ThemeDef): ThemeDef {
        val s = FreshSchemes.active
        if (s.id == FreshSchemes.Netral.id) return t
        cache?.let { if (it.first == t && it.second === s) return it.third }
        val raw = if (t.dark) s.darkAccent else s.lightAccent
        // Bidang kaca penuh: ukur di atas kaca buram dengan latar terburuk, sama seperti teks redup
        // (alfa kaca = nilai terkecil GlassFrost.fill; tidak dipanggil langsung karena GlassFrost membaca tema aktif)
        val cardBg = if (t.fx == "lgfull" || t.fx == "nature") t.card.copy(alpha = if (t.dark) 0.76f else 0.7f).compositeOver(if (t.dark) Color.White else Color.Black) else t.card
        val accent = NavInk.readable(raw, cardBg)
        val ctaInk = if (NavInk.contrast(Color(0xFF0A0A0A), accent) > NavInk.contrast(Color.White, accent)) Color(0xFF0A0A0A) else Color.White
        // Kartu saldo ikut warna pilihan, kecuali tema yang kartunya bagian dari gayanya (titik matriks, gradasi)
        val keepHero = t.fx == "dotmatrix" || t.fx == "gradient"
        val h = s.hero.of(t.dark)
        // Tema gelap butuh kartu gelap (teksnya putih); kartu skema yang terang digelapkan
        val hero = if (t.dark && h.luminance() > 0.3f) androidx.compose.ui.graphics.lerp(h, Color.Black, 0.72f) else h
        val out = t.copy(accent = accent, cta = accent, ctaInk = ctaInk, hero = if (keepHero) t.hero else hero)
        cache = Triple(t, s, out)
        return out
    }
}

/** Pintasan ke skema aktif; nama lama dipertahankan supaya pemakai tidak perlu tahu skema mana yang aktif. */
object Fresh {
    private val s get() = FreshSchemes.active
    private val dark get() = ThemeState.isDark
    /** Dua nada: latar putih bersih dengan blok arang (kartu saldo dan ubin), teks putih. Hanya tema bawaan mode terang. */
    private val tt get() = ThemeState.twoTone && !ThemeState.isDark && ThemeState.theme == null
    private val TT_BG = Color(0xFFF7F7F8)
    private val TT_HERO = Color(0xFF17161A)
    private val TT_TILE = Color(0xFF222225)
    private val TT_INK = Color(0xFFFFFFFF)
    private val TT_DIM = Color(0xFFB9B9BF)
    // Terang
    val LightBg get() = if (tt) TT_BG else s.lightBg
    val LightSurface get() = s.lightSurface
    val LightInk get() = s.lightInk
    val LightDim get() = s.lightDim
    val LightMuted get() = s.lightMuted
    val LightSubtle get() = s.lightSubtle
    val LightControl get() = s.lightControl
    val LightOutline get() = s.lightOutline
    val LightAccent get() = s.lightAccent
    val LightShadow get() = s.lightShadow

    // Gelap
    val DarkBg get() = s.darkBg
    val DarkSurface get() = s.darkSurface
    val DarkCard get() = s.darkCard
    val DarkInk get() = s.darkInk
    val DarkDim get() = s.darkDim
    val DarkAccent get() = s.darkAccent

    // Blok (mengikuti mode)
    val Hero get() = if (tt) TT_HERO else s.hero.of(dark)
    val HeroText get() = if (tt) TT_INK else s.heroText.of(dark)
    /** Teks redup kartu saldo. Dengan efek kaca kartunya tembus pandang, jadi dipakai teks utama yang sedikit diredupkan. */
    val HeroTextDim get() = if (tt) TT_DIM else if (GlassOn) s.heroText.of(dark).copy(alpha = HERO_GLASS_DIM) else s.heroTextDim.of(dark)
    /** Ketebalan warna kaca kartu saldo saat efek kaca nyala (sisanya latar kabur yang tembus). */
    const val HeroGlassAlpha = 0.72f

    /**
     * Warna kaca kartu saldo (efek kaca nyala). Kartu terang jadi kaca putih susu (dicampur putih, lebih pekat),
     * kartu gelap jadi kaca hitam berasap (digelapkan, lebih pekat), supaya tidak tampak abu-abu kusam di atas latar.
     */
    fun heroGlass(fill: Color): Color {
        val light = fill.luminance() > 0.5f
        val base = if (light) androidx.compose.ui.graphics.lerp(fill, Color.White, 0.65f) else androidx.compose.ui.graphics.lerp(fill, Color.Black, 0.45f)
        return base.copy(alpha = fill.alpha * if (light) 0.92f else 0.88f)
    }
    const val HERO_GLASS_DIM = 0.82f
    val TileA get() = if (tt) TT_TILE else s.tileA.of(dark)
    val TileB get() = if (tt) TT_TILE else s.tileB.of(dark)
    val TileC get() = if (tt) TT_TILE else s.tileC.of(dark)
    val BlockBorder get() = if (tt) Color(0xFF34343A) else s.blockBorder.of(dark)

    // Pil terang
    val Ivory get() = s.ivory
    val Mist get() = s.mist
    val Sand get() = s.sand

    // Penanda status kecil (titik, garis tipis). Bukan untuk bidang besar.
    val StatusRed = Color(0xFFE5484D)
    val StatusOrange = Color(0xFFF08C3A)
    val StatusYellow = Color(0xFFE6C229)

    // Teks di atas kartu saldo dan ubin
    val HeroInk get() = if (tt) TT_INK else s.heroInk.of(dark)
    val HeroDim get() = if (tt) TT_DIM else s.heroDim.of(dark)
    fun heroInk(dark: Boolean) = s.heroInk.of(dark)
    fun heroDim(dark: Boolean) = s.heroDim.of(dark)

    fun navLens(dark: Boolean) = s.navLens.of(dark)
    /** Cahaya latar kaca (A, B, C) untuk mode aktif. */
    val Glows get() = if (tt) listOf(Color(0xFFE4E6EA), Color(0xFFEDEEF1), Color(0xFFE1E3E8)) else listOf(s.glowA.of(dark), s.glowB.of(dark), s.glowC.of(dark))
    /** Efek kaca tema bawaan aktif: tidak ada tema kustom dan pengguna tidak mematikannya. */
    val GlassOn get() = ThemeState.theme == null && AppPrefs.glassFx
}
