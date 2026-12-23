package com.example.moneymanager

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tema yang masih ditawarkan di aplikasi: grup "Lucu" dan Thumbelina, ditambah tema kustom buatan pengguna. */
val KEPT_THEME_IDS = setOf("stroberi", "matcha", "boba", "kapas", "rainbow", "thumbelina", "thumbelinamalam", NATURE_DAY_ID, NATURE_NIGHT_ID, "lgfull", "titik", "titikterang")
const val CUSTOM_THEME_ID = "custom"

/** Dua warna pilihan pengguna: warna utama (aksen) dan warna latar. Sisanya diturunkan otomatis. */
object CustomThemeState {
    var accent by mutableStateOf(Color(0xFF2E9BEA))
    var bg by mutableStateOf(Color(0xFFEFF5FF))

    fun init(ctx: Context) { val (a, b) = read(ctx); accent = a; bg = b }
    fun read(ctx: Context): Pair<Color, Color> {
        val p = ctx.getSharedPreferences("drackwallet_theme", Context.MODE_PRIVATE)
        return Color(p.getInt("custom_accent", 0xFF2E9BEA.toInt())) to Color(p.getInt("custom_bg", 0xFFEFF5FF.toInt()))
    }
    fun save(ctx: Context, a: Color, b: Color) {
        accent = a; bg = b
        ctx.getSharedPreferences("drackwallet_theme", Context.MODE_PRIVATE).edit().putInt("custom_accent", a.toArgb()).putInt("custom_bg", b.toArgb()).apply()
    }
}

/** Warna pilihan pengguna dimudakan jadi pastel (terang kira-kira sama untuk semua warna); warna yang sudah muda dibiarkan. */
internal fun pastelOf(c: Color): Color {
    var k = 0f
    while (k < 0.9f && androidx.compose.ui.graphics.lerp(c, Color.White, k).luminance() < 0.56f) k += 0.02f
    return androidx.compose.ui.graphics.lerp(c, Color.White, k)
}

/** Warna pilihan pengguna dituakan sampai teks putih di atasnya terbaca (≥ 4,5:1). */
internal fun deepOf(c: Color): Color {
    var k = 0f
    while (k < 0.9f && NavInk.contrast(Color.White, androidx.compose.ui.graphics.lerp(c, Color.Black, k)) < 4.6f) k += 0.02f
    return androidx.compose.ui.graphics.lerp(c, Color.Black, k)
}

/**
 * Terang: kartu saldo dan tombol pastel dengan teks tua sewarna. Gelap: keduanya tua dengan teks putih.
 * Aksen (teks, ikon, chip) digeser seperlunya supaya terbaca di atas kartu.
 */
fun buildCustomTheme(accent: Color, bg: Color): ThemeDef {
    val dark = bg.luminance() < 0.5f
    val ink = if (dark) Color(0xFFF2F4F8) else Color(0xFF14181F)
    val card = if (dark) androidx.compose.ui.graphics.lerp(bg, Color.White, 0.08f) else androidx.compose.ui.graphics.lerp(bg, Color.White, 0.75f)
    val fill = if (dark) deepOf(accent) else pastelOf(accent)
    val ctaInk = if (dark) Color.White else NavInk.readable(androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.7f), fill, 7f)
    return ThemeDef(CUSTOM_THEME_ID, "Kustom", "Kustom", dark, false, null, null, null,
        bg, card, ink, androidx.compose.ui.graphics.lerp(ink, bg, 0.45f), NavInk.readable(accent, card, 4.6f), fill, fill, ctaInk)
}

private fun Color.hex() = "#%06X".format(toArgb() and 0xFFFFFF)
private fun parseHex(s: String): Color? = runCatching { Color(android.graphics.Color.parseColor(if (s.startsWith("#")) s else "#$s")) }.getOrNull()?.takeIf { s.trimStart('#').length == 6 }

/** Dialog tema kustom: pilih warna utama dan latar dengan pemilih warna (HEX, kotak saturasi, pita hue, RGB). */
@Composable
fun CustomThemeDialog(onDismiss: () -> Unit, onApply: (Color, Color) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var accent by remember { mutableStateOf(CustomThemeState.accent) }
    var bg by remember { mutableStateOf(CustomThemeState.bg) }
    val preview = buildCustomTheme(accent, bg)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogSurface,
        title = { DialogTitle(tr("Tema kustom")) },
        text = {
            Column(Modifier.testTag("custom_theme_dialog"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Pratinjau kecil
                Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(preview.bg).border(1.dp, Hairline.copy(alpha = 0.2f), RoundedCornerShape(14.dp)).padding(8.dp)) {
                    Box(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(8.dp)).background(preview.hero))
                    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.7f).height(20.dp).clip(RoundedCornerShape(8.dp)).background(preview.card).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(preview.accent))
                        Box(Modifier.weight(2f).height(5.dp).clip(CircleShape).background(preview.dim.copy(alpha = 0.5f)))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(tr("Warna utama") to accent, tr("Latar") to bg).forEachIndexed { i, (l, c) ->
                        Row(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (tab == i) Ink.copy(alpha = 0.1f) else Color.Transparent)
                                .border(1.dp, if (tab == i) Ink else Hairline.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                .clickable { tab = i }.padding(10.dp).testTag("custom_tab_$i"),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(c).border(1.dp, Hairline.copy(alpha = 0.3f), CircleShape))
                            Text(l, color = Ink, fontSize = 13.sp, fontWeight = if (tab == i) FontWeight.ExtraBold else FontWeight.Normal)
                        }
                    }
                }
                ColorPicker(if (tab == 0) accent else bg) { if (tab == 0) accent = it else bg = it }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(accent, bg) }, modifier = Modifier.testTag("custom_apply")) { Text(tr("Terapkan")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal")) } }
    )
}

/** Pemilih warna: HEX, kotak saturasi/kecerahan, pita hue, dan kolom R/G/B. */
@Composable
fun ColorPicker(color: Color, onChange: (Color) -> Unit) {
    val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) } }
    // Pertahankan hue saat warna kelabu/hitam (hue tak terdefinisi) agar pita tidak melompat.
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    var hexText by remember { mutableStateOf(color.hex()) }
    fun push() { val c = Color.hsv(hue, sat, value); hexText = c.hex(); onChange(c) }
    // Sinkron bila warna diganti dari luar (ganti tab)
    LaunchedEffect(color) { if (color.hex() != Color.hsv(hue, sat, value).hex()) { hue = hsv[0]; sat = hsv[1]; value = hsv[2]; hexText = color.hex() } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = hexText, onValueChange = { t -> hexText = t; parseHex(t)?.let { c -> val h = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgb(), h); hue = h[0]; sat = h[1]; value = h[2]; onChange(c) } },
            label = { Text("HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("custom_hex"),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Ink, unfocusedTextColor = Ink)
        )
        // Kotak saturasi (x) dan kecerahan (y)
        Canvas(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)).testTag("custom_sv")
                .pointerInput(Unit) {
                    detectTapGestures { o -> sat = (o.x / size.width).coerceIn(0f, 1f); value = 1f - (o.y / size.height).coerceIn(0f, 1f); push() }
                }
                .pointerInput(Unit) {
                    detectDragGestures { ch, _ -> sat = (ch.position.x / size.width).coerceIn(0f, 1f); value = 1f - (ch.position.y / size.height).coerceIn(0f, 1f); push() }
                }
        ) {
            drawRect(Color.hsv(hue, 1f, 1f))
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val c = Offset(sat * size.width, (1f - value) * size.height)
            drawCircle(Color.White, 9.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            drawCircle(Color.hsv(hue, sat, value), 6.dp.toPx(), c)
        }
        // Pita hue
        Canvas(
            Modifier.fillMaxWidth().height(22.dp).clip(CircleShape).testTag("custom_hue")
                .pointerInput(Unit) { detectTapGestures { o -> hue = (o.x / size.width).coerceIn(0f, 1f) * 360f; push() } }
                .pointerInput(Unit) { detectDragGestures { ch, _ -> hue = (ch.position.x / size.width).coerceIn(0f, 1f) * 360f; push() } }
        ) {
            drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f, 1f, 1f) }))
            val x = hue / 360f * size.width
            drawCircle(Color.White, size.height / 2f, Offset(x, size.height / 2f))
            drawCircle(Color.hsv(hue, 1f, 1f), size.height / 2f - 3.dp.toPx(), Offset(x, size.height / 2f))
        }
        // Kolom RGB
        val cur = Color.hsv(hue, sat, value).toArgb()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("R" to (cur shr 16 and 255), "G" to (cur shr 8 and 255), "B" to (cur and 255)).forEachIndexed { i, (l, v) ->
                OutlinedTextField(
                    value = v.toString(), label = { Text(l) }, singleLine = true, modifier = Modifier.weight(1f).testTag("custom_rgb_$l"),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Ink, unfocusedTextColor = Ink),
                    onValueChange = { t ->
                        val n = t.filter { it.isDigit() }.take(3).toIntOrNull()?.coerceIn(0, 255) ?: 0
                        val rgb = intArrayOf(cur shr 16 and 255, cur shr 8 and 255, cur and 255).also { it[i] = n }
                        val c = Color(rgb[0], rgb[1], rgb[2]); val h = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgb(), h)
                        hue = h[0]; sat = h[1]; value = h[2]; hexText = c.hex(); onChange(c)
                    }
                )
            }
        }
    }
}
