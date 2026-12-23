package com.example.moneymanager

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
 * Komponen layar catat cepat: tab pil, tombol bulat di header, chip kategori, dan nominal besar yang diisi
 * dengan keyboard angka bawaan HP.
 */

/** Teks/ikon di atas permukaan [Ink] (putih di mode gelap menjadi teks gelap, dan sebaliknya). */
fun inverseOnInk(): Color = if (Ink.luminance() > 0.5f) Fresh.LightInk else Fresh.DarkInk

/** Warna isian tonal tipis untuk kontrol di atas latar layar. */
@androidx.compose.runtime.Composable
internal fun quickFill(): Color =
    ThemeState.theme?.let { it.card.copy(alpha = if (solidTheme()) 1f else 0.7f) } ?: Hairline.copy(alpha = 0.09f)

/** Tombol bulat 40dp di header (suara, kamera, tutup). [accent] memberi isian warna aksen. */
@Composable
fun QuickRoundButton(
    icon: ImageVector?, desc: String, tag: String, modifier: Modifier = Modifier,
    accent: Boolean = false, loading: Boolean = false, enabled: Boolean = true, emoji: String = "", onClick: () -> Unit
) {
    Box(
        modifier.size(40.dp).then(if (accent) Modifier.clip(CircleShape).background(ButtonFill) else Modifier.controlBase(CircleShape, quickFill()))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = desc, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Ink)
        else if (icon != null) Icon(icon, contentDescription = desc, tint = if (accent) OnButton else Ink, modifier = Modifier.size(20.dp))
        else AppIcon(emoji, tint = if (accent) OnButton else Color.Unspecified, size = 20.dp)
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
        modifier.fillMaxWidth().controlBase(RoundedCornerShape(50), quickFill())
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
        modifier.height(40.dp).then(if (selected) Modifier.clip(RoundedCornerShape(50)).background(ButtonFill) else Modifier.controlBase(RoundedCornerShape(50), quickFill()))
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon.isNotBlank()) AppIcon(icon, tint = if (selected) OnButton else iconTint, size = 16.dp)
        Text(text, color = if (selected) OnButton else Ink, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** Pil pilihan (rekening, tanggal): isian tonal, teks tebal. */
@Composable
fun QuickPill(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(48.dp).controlBase(RoundedCornerShape(24.dp), quickFill()).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}

/** Nominal maksimal 12 digit, tanpa nol di depan; huruf dan tanda baca dari keyboard dibuang. */
internal fun amountDigits(raw: String): String = raw.filter { it in '0'..'9' }.trimStart('0').take(12)

/**
 * Nominal besar di tengah yang diisi dengan keyboard angka bawaan HP. Yang tampil sudah diformat ("Rp 50.000") dan mengecil
 * sendiri bila panjang; ketuk angkanya untuk membuka keyboard lagi.
 */
@Composable
fun AmountField(digits: String, display: String, onDigits: (String) -> Unit, color: Color, focus: androidx.compose.ui.focus.FocusRequester, modifier: Modifier = Modifier) {
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val manager = androidx.compose.ui.platform.LocalFocusManager.current
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val label = tr("Jumlah")
    androidx.compose.foundation.text.BasicTextField(
        // Kursor selalu di akhir: mengetik menambah digit, hapus membuang digit terakhir
        value = androidx.compose.ui.text.input.TextFieldValue(digits, androidx.compose.ui.text.TextRange(digits.length)),
        onValueChange = { onDigits(amountDigits(it.text)) },
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { manager.clearFocus(); keyboard?.hide() }),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.Transparent),
        modifier = modifier.focusRequester(focus).onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label }.testTag("amount_input"),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.Center) {
                // Isian aslinya tidak terlihat; yang terlihat hanya angka berformat
                Box(Modifier.size(1.dp).alpha(0f)) { inner() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.text.BasicText(
                        display,
                        style = androidx.compose.ui.text.TextStyle(color = color, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont(), letterSpacing = (-1).sp),
                        maxLines = 1, softWrap = false,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 44.sp, stepSize = 2.sp),
                        modifier = Modifier.weight(1f, fill = false).testTag("amount_display")
                    )
                    Box(Modifier.padding(start = 4.dp).width(3.dp).height(38.dp).background(if (focused) Ink else Color.Transparent))
                }
            }
        }
    )
}

/** Label bagian huruf kapital kecil. */
@Composable
fun BankLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = Dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, modifier = modifier.themeScrim(10.dp, 2.dp))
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
