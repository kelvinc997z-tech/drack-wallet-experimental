package com.example.moneymanager

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/*
 * DRACK Wallet — sistem desain bersama.
 *
 * Satu sumber untuk jarak, radius, ukuran teks, warna adaptif Day/Night, dan komponen kecil
 * (header layar, judul bagian, tombol, chip, lencana, keadaan kosong) supaya semua layar seragam.
 * Dibangun di atas token yang sudah ada di Glass.kt (Sky, Ink, Dim, Hairline, Mint, Coral, Amber,
 * OnSky, DialogSurface) — tidak ada merek/warna baru.
 */

// ---------------------------------------------------------------------------------------------
// Token ukuran
// ---------------------------------------------------------------------------------------------

/** Jarak baku. */
object AppSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    /** Padding kiri/kanan konten layar. */
    val screen = 16.dp
    /** Ruang kosong di bawah daftar agar tidak tertutup tab bar. */
    val bottomBar = 120.dp
}

/** Radius sudut baku. */
object AppRadius {
    val badge = 10.dp
    val chip = 14.dp
    val tile = 16.dp
    val field = 18.dp
    val button = 14.dp
    val panel = 22.dp
    val card = 28.dp
    val dialog = 32.dp
}

/** Ukuran teks baku. */
object AppType {
    val screenTitle = 28.sp
    val screenSubtitle = 13.sp
    val sectionTitle = 18.sp
    val body = 14.sp
    val label = 12.sp
    val caption = 11.sp
    val badge = 10.sp
    val button = 14.sp
    val dialogTitle = 17.sp
}

/** Bentuk baku (pakai ini, jangan RoundedCornerShape(…) lepas, untuk tombol/kolom isian/chip). */
// Embun: tombol dan chip berbentuk pil penuh (sesuai DESIGN.md: pil hanya untuk tombol, chip, tab bar)
val AppButtonShape = RoundedCornerShape(percent = 50)
val AppFieldShape = RoundedCornerShape(18.dp)
val AppChipShape = RoundedCornerShape(percent = 50)
val AppBadgeShape = RoundedCornerShape(10.dp)
val AppTileShape = RoundedCornerShape(16.dp)
val AppPanelShape = RoundedCornerShape(22.dp)

/** Tinggi tombol utama/sekunder. */
val AppButtonHeight = 48.dp

// ---------------------------------------------------------------------------------------------
// Warna adaptif Day/Night (membaca ThemeState seperti Sky/Ink/Hairline, aman dipanggil di mana saja)
// ---------------------------------------------------------------------------------------------

/** Peringatan: kuning di malam, jingga tua di siang agar terbaca di atas putih. */
val Warn: Color get() = if (ThemeState.isDark) Amber else Color(0xFFD97706)

/** Teks/ikon di atas latar aksen terang (Mint, Amber, Coral, warna kategori). */
val OnBright = Color(0xFF04213B)

/** Isian halus untuk chip tak terpilih, kotak info, baris bertumpuk. */
fun appSubtleFill(): Color = ThemeState.theme?.ink?.copy(alpha = 0.06f) ?: if (ThemeState.isDark) Color.White.copy(alpha = 0.08f) else Fresh.LightSubtle

/** Isian kontrol bulat (tombol ikon, avatar, pil). */
fun appControlFill(): Color = ThemeState.theme?.ink?.copy(alpha = 0.08f) ?: if (ThemeState.isDark) Color.White.copy(alpha = 0.10f) else Fresh.LightControl

/** Garis tepi kartu/baris. */
fun appCardBorder(): Color = ThemeState.theme?.ink?.copy(alpha = 0.1f) ?: if (ThemeState.isDark) Color.White.copy(alpha = 0.12f) else Fresh.LightControl

/** Garis tepi kontrol (kolom isian, tombol garis, chip tak terpilih). */
fun appOutline(): Color = ThemeState.theme?.ink?.copy(alpha = 0.2f) ?: if (ThemeState.isDark) Color.White.copy(alpha = 0.20f) else Fresh.LightOutline

/** Lintasan progress bar / slider. */
fun appTrackColor(): Color = ThemeState.theme?.ink?.copy(alpha = 0.1f) ?: if (ThemeState.isDark) Color.White.copy(alpha = 0.10f) else Fresh.LightControl

/** Pemisah tipis. */
fun appDivider(): Color = ThemeState.theme?.ink?.copy(alpha = 0.08f) ?: if (ThemeState.isDark) Color.White.copy(alpha = 0.08f) else Fresh.LightControl

/** Teks petunjuk/nonaktif. */
fun appTextMuted(): Color = ThemeState.theme?.ink?.copy(alpha = 0.45f) ?: if (ThemeState.isDark) Color.White.copy(alpha = 0.40f) else Fresh.LightMuted

/** Warna kolom isian baku. [accent] = warna garis saat fokus. */
@Composable
fun appFieldColors(accent: Color = Sky) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = appOutline(),
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedLabelColor = accent,
    unfocusedLabelColor = Dim,
    cursorColor = accent
)

/** Warna saklar baku. [track] = warna lintasan saat aktif, [thumb] = warna tombol geser saat aktif. */
@Composable
fun appSwitchColors(track: Color = Sky, thumb: Color = OnSky) = SwitchDefaults.colors(
    checkedThumbColor = thumb,
    checkedTrackColor = track,
    uncheckedThumbColor = Dim,
    uncheckedTrackColor = Hairline.copy(alpha = 0.1f)
)

/** Warna FilterChip baku (Material) agar semua chip filter tampak sama. Tema kustom: terpilih = pil warna penuh. */
@Composable
fun appFilterChipColors(accent: Color = Sky) = FilterChipDefaults.filterChipColors(
    containerColor = ThemeState.theme?.let { it.card.copy(alpha = if (solidTheme()) 1f else 0.7f) } ?: Color.Transparent,
    selectedContainerColor = if (ThemeState.theme != null) ButtonFill else accent.copy(alpha = 0.22f),
    selectedLabelColor = if (ThemeState.theme != null) OnButton else accent,
    labelColor = Ink
)

/** Garis tepi FilterChip baku. */
@Composable
fun appFilterChipBorder(selected: Boolean, accent: Color = Sky) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = if (selected) accent else Hairline.copy(alpha = 0.15f),
    selectedBorderColor = Color.Transparent
)

// ---------------------------------------------------------------------------------------------
// Header layar
// ---------------------------------------------------------------------------------------------

/** Tombol kembali bulat 40dp — sama di semua layar. */
@Composable
fun AppBackButton(onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String = "Kembali") {
    // Layout tetap 40dp (posisi visual tak bergeser). Area sentuh efektif 48dp: Compose memperluas hit-test
    // setiap node pointer-input kecil hingga ViewConfiguration.minimumTouchTargetSize (48dp).
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Hairline.copy(alpha = 0.10f))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = contentDescription,
            tint = Ink
        )
    }
}

/** Judul layar + keterangan (20sp tebal / 12sp redup). */
@Composable
fun ScreenTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, subtitleOneLine: Boolean = false) {
    Column(modifier) {
        // Tema bawaan: judul besar tebal satu warna, tanpa campuran tebal-tipis
        Text(title, color = Ink, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont(), letterSpacing = (-0.9).sp, lineHeight = 34.sp)
        if (subtitle != null) {
            if (subtitleOneLine) FitLine(subtitle, color = Dim, fontSize = AppType.screenSubtitle)
            else Text(subtitle, color = Dim, fontSize = AppType.screenSubtitle)
        }
    }
}

/**
 * Teks yang di tema bawaan muat satu baris: di tema dengan huruf atau alas lebih lebar (Titik Matriks, latar bergambar)
 * ukurannya mengecil seperlunya supaya tetap satu baris dan tidak terpotong. Tema lain: teks biasa.
 */
@Composable
fun FitLine(
    text: String, modifier: Modifier = Modifier, color: Color = Ink, fontSize: TextUnit, fontWeight: FontWeight? = null,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null, letterSpacing: TextUnit = TextUnit.Unspecified
) {
    if (ThemeState.theme?.fx != "dotmatrix" && !isPictureTheme()) {
        Text(text, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing)
        return
    }
    val style = androidx.compose.material3.LocalTextStyle.current.merge(
        androidx.compose.ui.text.TextStyle(color = color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing)
    )
    androidx.compose.foundation.text.BasicText(
        text, modifier = modifier, style = style, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = fontSize * 0.75f, maxFontSize = fontSize, stepSize = 0.5.sp)
    )
}

/** Titik Matriks: hurufnya selebar mesin tik, jadi "Total Masuk/Keluar" dipendekkan supaya dua nilai tetap muat satu baris. */
internal fun dotShort(s: String): String = if (ThemeState.theme?.fx == "dotmatrix") s.removePrefix("Total ").replaceFirstChar { it.uppercase() } else s

/**
 * Tema berlatar gambar (Thumbelina, Alam Live, Liquid Glass Penuh): alas blur di belakang teks lepas agar terbaca.
 * Tinggi tata letak tidak berubah: alas melebar [v] ke atas dan bawah hanya saat digambar. Tema lain dan isi kartu tidak berubah.
 */
@Composable
fun Modifier.themeScrim(h: androidx.compose.ui.unit.Dp = 12.dp, v: androidx.compose.ui.unit.Dp = 4.dp): Modifier = textPlate(h, minOf(v, 4.dp))

/**
 * Wadah kelompok tombol di bilah atas Beranda (pil ruang, saklar mode, lonceng, profil): kapsul yang sama dengan tema
 * kaca di semua tema. Tema bawaan memakai isian polos tipis (tanpa kaca).
 */
@Composable
fun Modifier.topBarGroup(): Modifier {
    ThemeState.theme?.let { t ->
        return this.clip(RoundedCornerShape(20.dp)).background(t.card.copy(alpha = if (solidTheme()) 1f else if (t.fx == "flowers") 0.62f else if (t.fx != null || t.grad != null) 0.72f else 0.5f)).padding(horizontal = 8.dp, vertical = 4.dp)
    }
    val dark = LocalIsDark.current
    return this.clip(RoundedCornerShape(20.dp))
        .background(if (dark) Color.White.copy(alpha = 0.06f) else Fresh.LightControl.copy(alpha = 0.7f))
        .padding(horizontal = 8.dp, vertical = 4.dp)
}

/** Header layar lengkap: [tombol kembali] judul + keterangan [aksi di kanan]. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier
            .fillMaxWidth()
            .themeScrim()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            AppBackButton(onClick = onBack)
            Spacer(Modifier.width(12.dp))
        }
        ScreenTitle(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Aksi kecil di kanan header (mis. "PDF", "Uji Coba"): pil bernuansa aksen. */
@Composable
fun HeaderActionChip(text: String, icon: String, modifier: Modifier = Modifier, accent: Color = Sky, onClick: () -> Unit) {
    Row(
        modifier
            .glassSurface(AppTileShape, tint = accent, tintAlpha = 0.22f)
            .border(1.dp, accent.copy(alpha = 0.4f), AppTileShape)
            .pressScale(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AppIcon(icon, size = 14.dp)
        Text(text, color = accent, fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------------------------------------
// Judul bagian
// ---------------------------------------------------------------------------------------------

/** Judul dialog baku (17sp tebal). */
@Composable
fun DialogTitle(text: String, color: Color = Ink) {
    Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = AppType.dialogTitle)
}

/** Judul bagian di dalam layar/kartu (15sp semi-tebal), dengan aksi opsional di kanan. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, scrim: Boolean = true, color: Color = Ink, action: (@Composable () -> Unit)? = null) {
    val m = if (scrim) modifier.themeScrim(10.dp, 4.dp) else modifier
    if (action == null) {
        SectionTitleText(text, m, color)
    } else {
        Row(m.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionTitleText(text, Modifier.weight(1f), color)
            action()
        }
    }
}

/**
 * Warna teks yang berdiri langsung di atas latar bergambar (tanpa kartu di belakangnya): hampir hitam di mode terang,
 * putih di mode gelap. Tema berlatar polos: tinta tema biasa.
 */
fun onSceneryInk(): Color {
    val t = ThemeState.theme ?: return Ink
    return if (t.fx == "flowers" || t.fx == "nature" || t.fx == "lgfull") (if (t.dark) Color.White else Color(0xFF0A0A0C)) else t.ink
}

/** Teks judul bagian: tebal satu warna di semua tema. */
@Composable
private fun SectionTitleText(text: String, modifier: Modifier, color: Color = Ink) {
    FitLine(text, color = color, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, fontFamily = displayFont(), letterSpacing = if (ThemeState.theme?.fx == "dotmatrix") TextUnit.Unspecified else (-0.3).sp, modifier = modifier)
}

/** Label kelompok huruf besar kecil (dipakai di atas kartu pengaturan). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = Dim, fontSize = AppType.caption, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
        modifier = modifier.themeScrim(10.dp, 3.dp)
    )
}

// ---------------------------------------------------------------------------------------------
// Tombol
// ---------------------------------------------------------------------------------------------

/** Tombol utama: pil warna tinta (hitam di terang, gading di gelap; tema kustom: warna tombol tema), tinggi 48dp. */
@Composable
fun AppPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    containerColor: Color = BankBlue,
    contentColor: Color = BankOnPrimary
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(AppButtonHeight),
        shape = AppButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = Hairline.copy(alpha = 0.12f),
            disabledContentColor = Dim
        )
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Dim, strokeWidth = 2.dp)
        } else {
            Text(text, fontWeight = FontWeight.Bold, fontSize = AppType.button, maxLines = 1)
        }
    }
}

/** Tombol sekunder: garis tepi tipis, tinggi & radius sama dengan tombol utama. */
@Composable
fun AppSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = Ink
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(AppButtonHeight),
        shape = AppButtonShape,
        border = BorderStroke(1.dp, appOutline())
    ) {
        Text(text, color = if (enabled) contentColor else Dim, fontWeight = FontWeight.SemiBold, fontSize = AppType.button, maxLines = 1)
    }
}

/** Tombol teks untuk aksi berbahaya (hapus, keluar). */
@Composable
fun AppDangerTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Text(text, color = if (enabled) Coral else Dim, fontWeight = FontWeight.Bold)
    }
}

/** Tombol teks netral (Batal, Tutup). */
@Composable
fun AppTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Dim) {
    TextButton(onClick = onClick, modifier = modifier) {
        Text(text, color = color, fontWeight = FontWeight.SemiBold)
    }
}

/** Tombol bernuansa (tonal): latar aksen tipis + garis aksen, untuk aksi sekunder berikon. */
@Composable
fun AppTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    accent: Color = Sky,
    height: androidx.compose.ui.unit.Dp = AppButtonHeight
) {
    Row(
        modifier
            .height(height)
            .clip(AppButtonShape)
            .then(ThemeState.theme?.let { Modifier.background(it.card.copy(alpha = if (solidTheme()) 1f else 0.85f)) } ?: Modifier) // tema bermotif: alas agar terbaca
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.30f), AppButtonShape)
            .pressScale(onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            AppIcon(icon, tint = accent, size = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Chip, lencana, keadaan kosong
// ---------------------------------------------------------------------------------------------

/**
 * Permukaan chip. Tema bawaan (Embun Segar): terpilih = pil hitam berteks putih (terang) / pil gading berteks tinta (gelap), tidak terpilih = pil kaca.
 * Tema kustom: terpilih = pil penuh warna tombol tema dengan teks kontras, tidak terpilih = kaca (Efek kaca mati: polos).
 */
@Composable
internal fun Modifier.chipSurface(selected: Boolean, accent: Color): Modifier =
    if (accent == Sky) {
        if (selected) this.clip(AppChipShape).background(BankBlue)
        else this.glassSurface(AppChipShape)
    } else this
        .glassSurface(AppChipShape, tint = if (selected) accent else null, tintAlpha = 0.24f)
        .border(1.dp, if (selected) accent else Color.Transparent, AppChipShape)

/** Warna label chip, pasangan [chipSurface]. */
internal fun chipLabel(selected: Boolean, accent: Color): Color =
    if (accent == Sky) (if (selected) BankOnPrimary else Dim)
    else if (selected) accent else Dim

/** Chip pilihan (filter/segmen kecil): terpilih = pil tombol utama (tema bawaan) atau aksen (tema kustom), tidak terpilih = kaca. */
@Composable
fun AppChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = Sky,
    onClick: () -> Unit
) {
    Box(
        modifier
            .chipSurface(selected, accent)
            .pressScale(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = chipLabel(selected, accent), fontSize = AppType.label,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, maxLines = 1
        )
    }
}

/**
 * Chip dengan area ketuk minimal 48dp (tampilan sama dengan [AppChip]); [role] memberi tahu pembaca layar
 * apakah ini tab, pilihan tunggal, atau kotak centang.
 */
@Composable
fun AppTapChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = Sky,
    role: androidx.compose.ui.semantics.Role = androidx.compose.ui.semantics.Role.RadioButton,
    onClick: () -> Unit
) {
    Box(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(role = role, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .chipSurface(selected, accent)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text, color = chipLabel(selected, accent), fontSize = AppType.label,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, maxLines = 1
            )
        }
    }
}

/** Lencana status kecil (Lunas, Jatuh tempo, Aktif…). */
@Composable
fun StatusBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(AppBadgeShape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.25f), AppBadgeShape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) { Text(text, color = color, fontSize = AppType.badge, fontWeight = FontWeight.Bold) }
}

/** Keadaan kosong: ikon, judul, keterangan — rata tengah. */
@Composable
fun EmptyState(
    icon: String,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier
            .fillMaxWidth()
            .themeScrim()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppIcon(icon, tint = Dim, size = 30.dp)
        Text(title, color = Ink, fontSize = AppType.body, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (subtitle != null) Text(subtitle, color = Dim, fontSize = AppType.label, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(6.dp))
            AppTonalButton(text = actionLabel, onClick = onAction)
        }
    }
}
