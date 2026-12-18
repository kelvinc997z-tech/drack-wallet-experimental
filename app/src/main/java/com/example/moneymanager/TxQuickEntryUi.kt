package com.example.moneymanager

import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Komponen layar catat cepat: tab pil, tombol bulat di header, chip kategori, dan tombol angka sendiri
 * (tanpa keyboard sistem) supaya nominal bisa diisi dengan satu tangan.
 */

/** Teks/ikon di atas permukaan [Ink] (putih di mode gelap menjadi teks gelap, dan sebaliknya). */
fun inverseOnInk(): Color = if (Ink.luminance() > 0.5f) Fresh.LightInk else Fresh.DarkInk

/** Warna isian tonal tipis untuk kontrol di atas latar layar. */
@androidx.compose.runtime.Composable
internal fun quickFill(): Color =
    ThemeState.theme?.let { it.card.copy(alpha = 0.7f) } ?: Hairline.copy(alpha = 0.09f)

/** Tombol bulat 40dp di header (suara, kamera, tutup). [accent] memberi isian warna aksen. */
@Composable
fun QuickRoundButton(
    icon: ImageVector?, desc: String, tag: String, modifier: Modifier = Modifier,
    accent: Boolean = false, loading: Boolean = false, enabled: Boolean = true, emoji: String = "", onClick: () -> Unit
) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(if (accent) Sky else quickFill())
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = desc, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Ink)
        else if (icon != null) Icon(icon, contentDescription = desc, tint = if (accent) OnSky else Ink, modifier = Modifier.size(20.dp))
        else AppIcon(emoji, size = 20.dp)
    }
}

/** Tab jenis transaksi berbentuk pil; yang aktif berisi penuh. */
@Composable
fun QuickTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, tagPrefix: String, modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    val pos by androidx.compose.animation.core.animateFloatAsState(
        selected.toFloat(),
        if (reduce) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween((240 * AppPrefs.animScale).toInt().coerceAtLeast(1), easing = EaseOutEntrance),
        label = "tabPos"
    )
    val ink = Ink
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(quickFill())
            .padding(4.dp)
            .drawBehind {
                val gap = 4.dp.toPx()
                val w = (size.width - gap * (titles.size - 1)) / titles.size
                drawRoundRect(ink, Offset((w + gap) * pos, 0f), androidx.compose.ui.geometry.Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        titles.forEachIndexed { i, t ->
            val on = i == selected
            val near = (1f - kotlin.math.abs(pos - i)).coerceIn(0f, 1f)
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .clickable(role = Role.Tab) { onSelect(i) }.semantics { this.selected = on }.padding(vertical = 12.dp).testTag("$tagPrefix$i"),
                contentAlignment = Alignment.Center
            ) {
                Text(t, color = androidx.compose.ui.graphics.lerp(Dim, inverseOnInk(), near), fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/** Chip kategori: ikon + nama; terpilih berisi warna aksen. Tekan lama membuka pengelolaan kategori. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun QuickChip(
    text: String, selected: Boolean, modifier: Modifier = Modifier, icon: String = "", iconTint: Color = Ink,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit
) {
    Row(
        modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(if (selected) Sky else quickFill())
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon.isNotBlank()) AppIcon(icon, tint = if (selected) OnSky else iconTint, size = 16.dp)
        Text(text, color = if (selected) OnSky else Ink, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** Pil pilihan (rekening, tanggal): isian tonal, teks tebal. */
@Composable
fun QuickPill(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(quickFill()).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}

// Tema Titik Matriks: papan angka gelap dengan angka titik; tema lain tetap papan terang
private val dotPad get() = ThemeState.theme?.let { it.fx == "dotmatrix" && it.dark } == true
// Tema bawaan: tombol mengikuti palet aktif (abu hangat netral, ikut mode gelap)
private val luxPad get() = ThemeState.theme == null
private val KeyBg get() = when {
    dotPad -> Color(0xFF1C1C1C)
    luxPad -> if (ThemeState.isDark) Color.White.copy(alpha = 0.07f) else Fresh.LightBg
    else -> Color(0xFFEFEFF3)
}
private val KeyInk get() = when {
    dotPad -> Color(0xFFF2F2F2)
    luxPad -> if (ThemeState.isDark) Fresh.DarkInk else Fresh.LightInk
    else -> Color(0xFF161A17)
}
private val PadBg get() = when {
    dotPad -> Color(0xFF0B0B0B)
    luxPad -> if (ThemeState.isDark) Fresh.DarkSurface else Fresh.LightSurface
    else -> Color.White.copy(alpha = 0.97f)
}
private val KeyHeight = 54.dp
private val KeyGap = 8.dp

@Composable
private fun Key(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(KeyHeight).clip(RoundedCornerShape(14.dp)).background(KeyBg).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).testTag("key_$label"),
        contentAlignment = Alignment.Center
    ) { Text(label, color = KeyInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = displayFont()) }
}

/**
 * Tombol angka sendiri: tiga kolom angka, kolom kanan berisi hapus dan tombol Simpan tinggi.
 * Hapus lama mengosongkan nominal.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun QuickNumPad(
    onDigit: (String) -> Unit, onBackspace: () -> Unit, onClear: () -> Unit,
    canSave: Boolean, onSave: () -> Unit, modifier: Modifier = Modifier
) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(PadBg)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
            Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "000")).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                        row.forEach { k -> Key(k, Modifier.weight(1f)) { onDigit(k) } }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
                Box(
                    Modifier.fillMaxWidth().height(KeyHeight).clip(RoundedCornerShape(14.dp)).background(KeyBg)
                        .combinedClickable(onClick = onBackspace, onLongClick = onClear).testTag("key_backspace"),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Backspace, contentDescription = tr("Hapus digit"), tint = KeyInk, modifier = Modifier.size(22.dp)) }
                Key("C", Modifier.fillMaxWidth()) { onClear() }
                Box(
                    Modifier.fillMaxWidth().height(KeyHeight * 2 + KeyGap).clip(RoundedCornerShape(14.dp)).background(if (canSave) Sky else KeyBg)
                        .clickable(enabled = canSave, role = Role.Button, onClick = onSave).testTag("save_transaction_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("Simpan"), color = if (canSave) OnSky else KeyInk.copy(alpha = 0.35f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Label bagian huruf kapital kecil. */
@Composable
fun BankLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = Dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, modifier = modifier)
}

/** Garis pemisah tipis antarbaris. */
@Composable
fun BankDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Hairline.copy(alpha = 0.14f)))
}

/** Penanda pilihan baris: lingkaran kosong, atau lingkaran terisi saat terpilih. */
@Composable
fun BankRadio(selected: Boolean, accent: Color) {
    Box(Modifier.size(20.dp).clip(CircleShape).border(if (selected) 6.dp else 1.5.dp, if (selected) accent else Hairline.copy(alpha = 0.35f), CircleShape))
}
