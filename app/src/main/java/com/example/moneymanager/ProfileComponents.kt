package com.example.moneymanager

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Kartu identitas di halaman Profil: avatar inisial bercincin gradien, nama dompet,
 * email, status verifikasi, dan ringkasan statistik.
 */
@Composable
fun ProfileHeaderCard(
    displayName: String,
    email: String?,
    isVerified: Boolean?,
    stats: List<Pair<String, String>>,
    onEditName: () -> Unit,
    modifier: Modifier = Modifier,
    /** Bila diisi dan email belum terverifikasi, label status bisa diketuk untuk verifikasi OTP. */
    onVerifyEmail: (() -> Unit)? = null,
) {
    val initial = (displayName.firstOrNull { it.isLetterOrDigit() } ?: 'D').uppercaseChar().toString()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { AvatarStore.load(ctx) }
    var picker by remember { mutableStateOf(false) }
    if (picker) AvatarPickerDialog(initial) { picker = false }
    GlassCard(modifier.fillMaxWidth().testTag("profile_header_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(64.dp)
                    .pressScale(onClick = { picker = true })
                    .testTag("btn_profile_avatar")
                    .clip(CircleShape)
                    .background(Brush.linearGradient(if (ThemeState.theme == null) listOf(Fresh.Hero, Fresh.TileB, Fresh.Hero) else listOf(Color(0xFF3B2A8C), Color(0xFF6D4AE8), Color(0xFF8B6CF6))))
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(DialogSurface),
                contentAlignment = Alignment.Center
            ) {
                AvatarContent(initial, 59.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displayName, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Hairline.copy(alpha = 0.08f))
                            .pressScale(onClick = onEditName)
                            .testTag("btn_profile_edit_name"),
                        contentAlignment = Alignment.Center
                    ) { AppIcon("✎", tint = Dim, size = 14.dp, contentDescription = tr("Ubah nama dompet")) }
                }
                Text(
                    email ?: tr("Mode offline · data hanya di perangkat ini"),
                    color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (isVerified != null) {
                    Spacer(Modifier.height(6.dp))
                    val c = if (isVerified) Mint else Amber
                    val canVerify = !isVerified && onVerifyEmail != null
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.copy(alpha = 0.2f))
                            .then(if (canVerify) Modifier.pressScale(onClick = { onVerifyEmail?.invoke() }).testTag("btn_profile_verify_email") else Modifier)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val chipInk = NavInk.readable(c, c.copy(alpha = 0.2f).compositeOver(NavInk.card()))
                        AppIcon(if (isVerified) "✅" else "⚠", tint = chipInk, size = 12.dp)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isVerified) tr("Email terverifikasi") else if (canVerify) tr("Email belum terverifikasi · Verifikasi sekarang ›") else tr("Email belum terverifikasi"),
                            color = chipInk, fontSize = 10.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        if (stats.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Hairline.copy(alpha = 0.04f))
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                stats.forEachIndexed { i, (label, value) ->
                    if (i > 0) Box(Modifier.width(1.dp).height(26.dp).background(Hairline.copy(alpha = 0.08f)))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(label, color = Dim, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

/**
 * Ikon baris pengaturan, tanpa kotak di belakangnya. Ikon berdiri sendiri di slot selebar tetap, jadi teks
 * semua baris tetap sejajar. Gaya "Garis" (bawaan): ikon ikut warna tema. Gaya "Berwarna": ikonnya sendiri
 * diberi warna aksen baris (dijaga tetap terbaca di atas kartu). Pilihan di Tampilan > Gaya ikon.
 * [size] adalah ukuran ubin lama; slot dan ikon diturunkan dari situ supaya pemanggil lama tetap rapi.
 */
@Composable
fun SettingsIconTile(icon: String, accent: Color, size: androidx.compose.ui.unit.Dp = 42.dp, enabled: Boolean = true) {
    val tint = if (AppPrefs.iconStyle == "color") NavInk.readable(accent, NavInk.card(), 3f) else settingsIconInk()
    Box(Modifier.size(settingsIconSlot(size)).testTag("settings_icon"), contentAlignment = Alignment.Center) {
        AppIcon(icon, tint = tint.copy(alpha = if (enabled) 1f else 0.4f), size = size * 0.55f)
    }
}

/** Lebar slot ikon pengaturan untuk ukuran ubin lama [size] (42dp -> 26dp). */
fun settingsIconSlot(size: androidx.compose.ui.unit.Dp = 42.dp) = size * 0.62f

/**
 * Warna ikon garis: ikut warna tema. Netral = tinta netral, Mint Mentega = hijau aksennya, Material You = warna primer
 * wallpaper, tema kustom = aksennya. Bila aksen terlalu dekat dengan warna kartu, didorong ke arah tinta supaya tetap terbaca.
 */
fun settingsIconInk(): Color {
    val t = ThemeState.theme
    val accent = t?.accent ?: if (ThemeState.isDark) Fresh.DarkAccent else Fresh.LightAccent
    val card = t?.card ?: if (ThemeState.isDark) Fresh.DarkCard else Fresh.LightSurface
    val ink = t?.ink ?: if (ThemeState.isDark) Fresh.DarkInk else Fresh.LightInk
    var c = accent
    var k = 0
    while (contrastRatio(c, card) < 4.5 && k < 8) { c = androidx.compose.ui.graphics.lerp(c, ink, 0.25f); k++ }
    return c
}

private fun contrastRatio(a: Color, b: Color): Double {
    val la = a.luminance() + 0.05; val lb = b.luminance() + 0.05
    return if (la > lb) la / lb else lb / la
}

/** Judul kelompok + kartu kaca berisi baris-baris pengaturan. */
@Composable
fun SettingsSection(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (title.isNotEmpty()) SectionLabel(title, Modifier.padding(start = 6.dp, bottom = 6.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 0.dp), content = content)
        }
    }
}

/** Pemisah tipis di antara baris pengaturan. */
@Composable
fun SettingsDivider() {
    HorizontalDivider(color = Hairline.copy(alpha = 0.08f), modifier = Modifier.padding(start = settingsIconSlot() + 14.dp, top = 2.dp, bottom = 2.dp))
}

/**
 * Satu baris pengaturan: ikon berwarna, judul, keterangan, dan elemen di kanan
 * (switch, chevron, atau nilai). Bila [onClick] diisi, seluruh baris bisa diketuk.
 */
@Composable
fun SettingsRow(
    icon: String,
    accent: Color,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    titleColor: Color = Ink,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.pressScale(targetScale = 0.98f, onClick = onClick).semantics { role = Role.Button } else Modifier)
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Ukuran sama dengan baris menu (SettingsNavRow) supaya semua halaman pengaturan seragam
        SettingsIconTile(icon, accent, 42.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = Dim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

/** Baris pengaturan yang bisa dibuka-tutup untuk menampilkan konten tambahan. */
@Composable
fun ExpandableSettingsRow(
    icon: String,
    accent: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val rotation by animateFloatAsState(if (expanded) 90f else 0f, label = "chevron")
    Column(modifier.fillMaxWidth()) {
        SettingsRow(
            icon = icon, accent = accent, title = title, subtitle = subtitle,
            onClick = { expanded = !expanded },
            trailing = {
                Text("›", color = Dim, fontSize = 22.sp, modifier = Modifier.graphicsLayer { rotationZ = rotation })
            }
        )
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp)) { content() }
        }
    }
}

/** Label nilai kecil di kanan baris (mis. "Aktif"). */
@Composable
fun SettingsValueChip(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) { Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}
