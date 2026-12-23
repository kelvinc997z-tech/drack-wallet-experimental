package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Baris preferensi: ikon bulat di kiri, judul + subjudul, isi di kanan atau di bawah. */
@Composable
private fun PrefRow(icon: String, accent: Color, title: String, subtitle: String?, tag: String, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, below: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick).semantics { role = Role.Button } else Modifier)
            .padding(vertical = 10.dp).testTag(tag)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIconTile(icon, accent, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) Text(subtitle, color = Dim, fontSize = 11.sp, lineHeight = 15.sp)
            }
            trailing?.invoke()
        }
        if (below != null) { Spacer(Modifier.height(10.dp)); below() }
    }
}

/** Pilihan bersegmen kecil (Indonesia/English, Bergeser/Diam, …). */
@Composable
fun PrefSegmented(options: List<Pair<String, String>>, selected: String, tag: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().glassSurface(RoundedCornerShape(50)).padding(4.dp).testTag(tag), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (v, label) ->
            val on = v == selected
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(50)).background(if (on) Ink else Color.Transparent)
                    .clickable { onSelect(v) }.semantics { role = Role.RadioButton; this.selected = on }.testTag("${tag}_$v"),
                contentAlignment = Alignment.Center
            ) { Text(label, color = if (on) (inverseOnInk()) else Dim, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium) }
        }
    }
}

/** Kartu pratinjau mini tema: latar + kartu hero + dua baris. */
@Composable
private fun ThemeCard(mode: String, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (bg, hero, line) = when (mode) {
        "light" -> Triple(FreshSchemes.active.lightBg, Fresh.LightSurface, Fresh.LightInk)
        "twotone" -> Triple(Color(0xFFF7F7F8), Color(0xFF17161A), Color(0xFFB9B9BF))
        else -> Triple(Fresh.DarkBg, Fresh.DarkCard, Fresh.DarkInk)
    }
    Column(modifier.semantics { role = Role.RadioButton; this.selected = selected }.testTag("theme_$mode"), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(14.dp)).background(bg)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) Sky else Hairline.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
                .clickable(onClick = onClick).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(8.dp)).background(hero).border(0.5.dp, line, RoundedCornerShape(8.dp)))
            Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(CircleShape).background(line))
            Box(Modifier.fillMaxWidth(0.55f).height(6.dp).clip(CircleShape).background(line))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (selected) Ink else Ink.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium)
    }
}

/** Tampilan tema dalam mode [dark]: pasangan siang/malamnya sendiri bila ada, selain itu turunan [withMode]. */
internal fun themePreviewFor(t: ThemeDef, dark: Boolean): ThemeDef {
    val pair = when (t.id) {
        "thumbelina" -> if (dark) "thumbelinamalam" else null
        NATURE_DAY_ID -> if (dark) NATURE_NIGHT_ID else null
        MATRIX_THEME_ID -> if (dark) null else MATRIX_LIGHT_THEME_ID
        else -> null
    }
    if (t.id == "thumbelina" || t.id == NATURE_DAY_ID || t.id == MATRIX_THEME_ID)
        return pair?.let { id -> THEMES.firstOrNull { it.id == id } }?.copy(id = t.id, name = t.name) ?: t
    return if (t.dark == dark) t else t.withMode(dark)
}

/** Pratinjau tema kustom: latar, kartu utama, baris kartu, maskot (tema karakter), label Pro bila terkunci. */
@Composable
private fun CustomThemeCard(t: ThemeDef, selected: Boolean, locked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.semantics { role = Role.RadioButton; this.selected = selected }.testTag("theme_${t.id}")) {
        Box(
            Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(12.dp)).background(if (t.fx == "flowers" && !t.dark) Color(0xFFF6DCE1) else t.bg)
                .then(if (t.fx == "dotmatrix") Modifier.drawBehind { drawDotGrid(t.dark) } else Modifier)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) Ink else Hairline.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            Box(Modifier.padding(6.dp).fillMaxWidth().height(16.dp).clip(RoundedCornerShape(6.dp)).then(
                when (t.fx) { "rainbow" -> Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(RAINBOW)); "glass" -> Modifier.background(Color.White.copy(alpha = 0.6f)); "liquid" -> Modifier.background(Color.White.copy(alpha = 0.12f)); "frost" -> Modifier.background(t.hero.copy(alpha = 0.85f)); "gradient" -> Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(t.grad!!)); "dotmatrix" -> Modifier.background(t.accent); else -> Modifier.background(t.hero) }))
            Row(Modifier.align(Alignment.BottomStart).padding(6.dp).fillMaxWidth(0.7f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(t.card).padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(t.accent))
                Box(Modifier.weight(2f).height(4.dp).clip(CircleShape).background(t.dim.copy(alpha = 0.5f)))
            }
            t.mascot?.let { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(it), null, Modifier.align(Alignment.BottomEnd).size(34.dp)) }
            if (locked) Text("Pro", color = Color(0xFF1A0E00), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).clip(CircleShape).background(Color(0xFFFFB547)).padding(horizontal = 5.dp, vertical = 1.dp))
        }
        Spacer(Modifier.height(4.dp))
        // Nama tema yang tidak dipilih tetap tebal sedang dan gelap, supaya terbaca juga dengan huruf titik (Titik Matriks)
        Text(tr(t.name), color = if (selected) Ink else Ink.copy(alpha = 0.78f), fontSize = 11.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 2, lineHeight = 13.sp)
    }
}

private fun timeOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM HH:mm", I18n.locale))

/**
 * Pengaturan → "DRACK Pro": status + kode akun (RPC my_pro, migrasi 0010).
 * Sengaja tanpa tombol / tautan pembelian: aplikasi Play Store tidak boleh mengarahkan ke pembayaran di luar Play.
 */
@Composable
fun ProSection(title: String = tr("DRACK Pro")) {
    val ctx = LocalContext.current
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val user = Supa.currentUser()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { if (tick > 0) Pro.load(ctx, user?.uid) }
    if (user == null) {
        // Status Pro ikut akun: tanpa akun tidak ada yang dimuat
        SettingsSection(title, Modifier.testTag("pro_section")) {
            PrefRow("⭐", Color(0xFFFFB547), tr("Masuk akun untuk melihat status Pro"), tr("Pro tersimpan di akun DRACK kamu"), "pro_signed_out")
        }
        return
    }
    val state = if (Pro.loaded) Triple(Pro.isPro, Pro.source, Pro.code) else null
    val failed = false
    ProRows(state, failed, onRetry = { tick++ }, onCopy = { clip.setText(androidx.compose.ui.text.AnnotatedString(it)) }, title = title)
}

/** Isi kartu Pro tanpa jaringan: state = (pro, sumber, kode akun) atau null saat memuat. */
@Composable
fun ProRows(st: Triple<Boolean, String?, String>?, failed: Boolean, onRetry: () -> Unit, onCopy: (String) -> Unit, title: String = tr("DRACK Pro")) {
    SettingsSection(title, Modifier.testTag("pro_section")) {
        when {
            failed -> PrefRow("⭐", Color(0xFFFFB547), tr("Status Pro belum bisa dimuat"), null, "pro_retry", onClick = onRetry, trailing = { Text(tr("Cek status"), color = Sky, fontSize = 13.sp, fontWeight = FontWeight.Bold) })
            st == null -> PrefRow("⭐", Color(0xFFFFB547), tr("DRACK Pro"), "…", "pro_loading")
            st.first -> PrefRow("⭐", Color(0xFF5BE6A8), if (st.second == "early") tr("Pro aktif · early adopter") else tr("Pro aktif"), tr("Sekali bayar, semua fitur selamanya"), "pro_active")
            else -> PrefRow("⭐", Color(0xFFFFB547), tr("Belum Pro"), tr("Kode akun") + ": " + st.third, "pro_code",
                onClick = { onCopy(st.third) },
                trailing = { Text(tr("Salin"), color = Sky, fontSize = 13.sp, fontWeight = FontWeight.Bold) })
        }
    }
}

/** Rute halaman pengaturan (Profil akun > Tampilan & preferensi). */
object SettingsRoute {
    const val TAMPILAN = "tampilan"
    const val MODE = "tampilan/mode"
    const val WARNA = "tampilan/warna"
    const val KUSTOM = "tampilan/kustom"
    const val KACA = "tampilan/kaca"
    const val NAV = "tampilan/nav"
    const val ANIMASI = "tampilan/animasi"
    const val REFRESH = "tampilan/refresh"
    const val BERANDA = "beranda"
    const val BAHASA = "bahasa"
    const val SUARA = "bahasa/suara"
    val ALL = setOf(TAMPILAN, MODE, WARNA, KUSTOM, KACA, NAV, ANIMASI, REFRESH, BERANDA, BAHASA, SUARA)
    // Halaman Profil akun (digambar oleh EmailAuthScreen)
    const val CATAT = "catat"
    const val KEUANGAN = "keuangan"
    const val KEAMANAN = "keamanan"
    const val DATA = "data"
    const val PRO = "pro"
    const val TENTANG = "tentang"
}

/** Ringkasan pilihan untuk nilai abu-abu di kanan baris. */
private fun modeLabel(): String = when (ThemeState.mode) { "custom" -> tr("Ikut tema {n}").replace("{n}", tr(ThemeState.theme?.name.orEmpty())); "light" -> tr("Terang"); "twotone" -> tr("Dua nada"); else -> tr("Gelap") }
private fun paletteLabel(): String = tr(FreshSchemes.choices.firstOrNull { it.first == FreshSchemes.active.id }?.second ?: "Netral")
private fun glassLabel(): String = (if (AppPrefs.glassFx) tr("Nyala") else tr("Mati")) + if (Perf.lite) " · " + tr("ringan") else ""
private fun refreshLabel(): String = when (AppPrefs.refreshRate) { RefreshRate.ADAPTIVE -> tr("Adaptif"); RefreshRate.STANDARD -> tr("Standar 60 Hz"); else -> tr("Maksimum") }
/** Keterangan di bawah grup pengaturan. Di tema kustom diberi alas seperti label bagian, supaya terbaca di atas wallpaper. */
@Composable
private fun Modifier.settingsNote(): Modifier = if (isPictureTheme()) this.themeScrim(12.dp, 4.dp) else this.padding(horizontal = 6.dp)
private fun settingsNoteColor(): Color = if (ThemeState.theme != null) Ink.copy(alpha = 0.82f) else Dim
private fun animLabel(): String = when (AppPrefs.animChoice) { "off" -> tr("Cepat"); "fast" -> tr("Penuh"); else -> tr("Otomatis") }

/** Baris menu: ubin ikon, judul, nilai sekarang (abu-abu), panah. Mengetuknya membuka halaman pengaturannya. */
@Composable
fun SettingsNavRow(icon: String, title: String, value: String?, tag: String, enabled: Boolean = true, accent: Color = Sky, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick).semantics { role = Role.Button }
            .padding(horizontal = 4.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(icon, accent, 42.dp, enabled)
        Spacer(Modifier.width(14.dp))
        if (ThemeState.theme?.fx == "dotmatrix") FitLine(title, color = Ink.copy(alpha = if (enabled) 1f else 0.45f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        else Text(title, color = Ink.copy(alpha = if (enabled) 1f else 0.45f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 19.sp, modifier = Modifier.weight(1f))
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(value, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 124.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text("›", color = Dim, fontSize = 22.sp)
    }
}

/** Satu pilihan dalam daftar (radio): judul, keterangan, centang di kanan bila terpilih. */
@Composable
internal fun OptionRow(title: String, subtitle: String?, selected: Boolean, tag: String, enabled: Boolean = true, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick).semantics { role = Role.RadioButton; this.selected = selected }
            .padding(horizontal = 4.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink.copy(alpha = if (enabled) 1f else 0.45f), fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = Dim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(24.dp).clip(CircleShape).then(if (selected) Modifier.background(Ink) else Modifier.border(1.5.dp, Dim.copy(alpha = 0.5f), CircleShape)),
            contentAlignment = Alignment.Center
        ) { if (selected) AppIcon("✓", tint = inverseOnInk(), size = 14.dp) }
    }
}

/** Baris dengan saklar: judul + keterangan di kiri, saklar di kanan (keterangan tidak pernah tertimpa saklar). */
@Composable
internal fun SwitchRow(icon: String?, title: String, subtitle: String?, checked: Boolean, tag: String, accent: Color = Sky, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp))
            .clickable { onChange(!checked) }.semantics { role = Role.Switch }
            .padding(horizontal = 4.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            SettingsIconTile(icon, accent, 42.dp)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = Dim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(16.dp))
        AppSwitch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag("${tag}_switch"))
    }
}

/** Kelompok baris dalam satu kartu kaca bersudut bulat, dengan garis tipis di antara baris. */
@Composable
internal fun SettingsGroup(title: String? = null, rows: List<@Composable () -> Unit>) {
    Column(Modifier.fillMaxWidth()) {
        if (title != null) SectionLabel(title, Modifier.padding(start = 6.dp, bottom = 6.dp))
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            rows.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = Hairline.copy(alpha = 0.08f), modifier = Modifier.padding(start = 4.dp + settingsIconSlot() + 14.dp, end = 4.dp))
                r()
            }
        }
    }
}

/**
 * Pengaturan → "Tampilan & preferensi": hanya tiga baris menu (Tampilan, Beranda, Bahasa & wilayah).
 * Mengetuk baris membuka halamannya sendiri (layar penuh, geser masuk, tombol kembali / gestur kembali bekerja).
 * Isi halaman baru dibangun saat dibuka, jadi layar Profil akun tetap ringan.
 */
@Composable
fun PreferencesSection(onPickLanguage: () -> Unit) {
    SettingsHost(onPickLanguage = onPickLanguage) { open -> SettingsGroup(tr("Tampilan & preferensi"), preferenceRows(open)) }
}

/** Tiga baris menu preferensi (Tampilan, Beranda, Bahasa & wilayah). */
fun preferenceRows(open: (String) -> Unit): List<@Composable () -> Unit> = listOf(
    { SettingsNavRow("🎨", tr("Tampilan"), modeLabel() + " · " + paletteLabel(), "pref_tampilan", accent = Sky) { open(SettingsRoute.TAMPILAN) } },
    { SettingsNavRow("🏠", tr("Beranda"), if (AppPrefs.showStreak) tr("Streak tampil") else tr("Streak disembunyikan"), "pref_beranda", accent = Mint) { open(SettingsRoute.BERANDA) } },
    { SettingsNavRow("🌐", tr("Bahasa & wilayah"), I18n.lang.label.removePrefix("Bahasa ") + " · " + AppPrefs.currency, "pref_bahasa", accent = Color(0xFFF472B6)) { open(SettingsRoute.BAHASA) } },
)

/**
 * Wadah menu pengaturan: [root] menggambar daftar menu; mengetuk baris membuka halamannya
 * (layar penuh, geser masuk, kembali satu langkah dengan tombol atau gestur kembali).
 * Rute yang bukan milik Tampilan/Beranda/Bahasa digambar oleh [extraPage].
 */
@Composable
fun SettingsHost(
    onPickLanguage: () -> Unit,
    extraPage: @Composable (route: String, open: (String) -> Unit, back: () -> Unit) -> Unit = { _, _, _ -> },
    root: @Composable (open: (String) -> Unit) -> Unit,
) {
    val ctx = LocalContext.current
    // Tumpukan halaman yang terbuka, disimpan sebagai teks supaya bertahan saat layar diputar
    var stackText by rememberSaveable { mutableStateOf("") }
    val stack = stackText.split('|').filter { it.isNotEmpty() }
    fun setStack(v: List<String>) { stackText = v.joinToString("|") }
    var pickCurrency by remember { mutableStateOf(false) }
    var pickCustom by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    root { setStack(listOf(it)) }
    val reduce = rememberReduceMotion()
    if (stack.isNotEmpty()) {
        val pop = { setStack(stack.dropLast(1)) }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = pop,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            GlassBackground {
                androidx.compose.animation.AnimatedContent(
                    targetState = stack,
                    transitionSpec = {
                        val forward = targetState.size >= initialState.size
                        val d = if (reduce) 0 else (260 * AppPrefs.animScale).toInt()
                        (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(d)) { if (forward) it / 3 else -it / 3 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(d))) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(d)) { if (forward) -it / 4 else it / 4 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(d / 2)))
                    },
                    contentKey = { it.lastOrNull() },
                    label = "settingsPage"
                ) { st ->
                    val route = st.lastOrNull() ?: return@AnimatedContent
                    if (route in SettingsRoute.ALL) SettingsPage(route, open = { setStack(stack + it) }, back = pop, onPickLanguage = onPickLanguage, onPickCurrency = { pickCurrency = true }, onPickCustomColor = { pickCustom = true })
                    else extraPage(route, { setStack(stack + it) }, pop)
                }
                ThemeFadeOverlay(covers = true)
                WindowRefreshRate()
            }
        }
    }
    if (pickCustom) CustomThemeDialog(
        onDismiss = { pickCustom = false },
        onApply = { a, b -> CustomThemeState.save(ctx, a, b); ThemeState.setCustom(ctx, buildCustomTheme(a, b)); pickCustom = false }
    )
    if (pickCurrency) {
        AlertDialog(
            onDismissRequest = { pickCurrency = false },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Mata uang tampilan")) },
            text = {
                Column {
                    Money.CURRENCIES.forEach { c ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                pickCurrency = false
                                AppPrefs.chooseCurrency(c)
                                if (c != "IDR") scope.launch { runCatching { Holdings.fetch(ctx, listOf("fx:$c")) }.onSuccess { (q, at) -> AppPrefs.saveFx(q, at) } }
                            }.padding(vertical = 10.dp, horizontal = 8.dp).testTag("cur_$c"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = c == AppPrefs.currency, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Text("$c · ${Money.symbol(c)}", color = Ink, fontSize = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(tr("Hanya tampilan yang dikonversi. Data dan input nominal tetap dalam rupiah."), color = Dim, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { pickCurrency = false }) { Text(tr("Tutup")) } }
        )
    }
}


/** Judul halaman: tombol kembali + judul besar, lalu isi yang bisa digulir. */
@Composable
internal fun SettingsPageFrame(title: String, tag: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        ScreenHeader(title, onBack = back)
        content()
    }
}

/** Halaman pengaturan untuk [route]; [open] membuka halaman lebih dalam, [back] kembali satu langkah. */
@Composable
fun SettingsPage(route: String, open: (String) -> Unit, back: () -> Unit, onPickLanguage: () -> Unit = {}, onPickCurrency: () -> Unit = {}, onPickCustomColor: () -> Unit = {}) {
    val ctx = LocalContext.current
    val custom = ThemeState.theme
    when (route) {
        SettingsRoute.TAMPILAN -> SettingsPageFrame(tr("Tampilan"), "settings_page_tampilan", back) {
            SettingsGroup(null, listOf(
                { SettingsNavRow("🌙", tr("Mode tampilan"), modeLabel(), "pref_theme", accent = Sky) { open(SettingsRoute.MODE) } },
                { SettingsNavRow("💧", tr("Warna"), paletteLabel(), "pref_palette", accent = Mint) { open(SettingsRoute.WARNA) } },
            ))
            SettingsGroup(null, listOf(
                { SettingsNavRow("💎", tr("Efek kaca"), glassLabel(), "pref_glass", accent = Sky) { open(SettingsRoute.KACA) } },
                { SettingsNavRow("✨", tr("Animasi"), animLabel(), "pref_anim", accent = Coral) { open(SettingsRoute.ANIMASI) } },
                { SettingsNavRow("⚡", tr("Kecepatan layar"), refreshLabel(), "pref_refresh", accent = Mint) { open(SettingsRoute.REFRESH) } },
            ))
            SettingsGroup(tr("Gaya ikon"), listOf(
                { OptionRow(tr("Garis"), tr("Ikon garis mengikuti warna tema"), AppPrefs.iconStyle == "line", "icon_style_line") { AppPrefs.chooseIconStyle("line") } },
                { OptionRow(tr("Berwarna"), tr("Ikon berwarna di lingkaran"), AppPrefs.iconStyle == "color", "icon_style_color") { AppPrefs.chooseIconStyle("color") } },
            ))
        }
        SettingsRoute.MODE -> SettingsPageFrame(tr("Mode tampilan"), "settings_page_mode", back) {
            val mode = ThemeState.mode
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("light" to tr("Terang"), "twotone" to tr("Dua nada"), "dark" to tr("Gelap")).forEach { (m, l) ->
                        ThemeCard(m, l, mode == m, Modifier.weight(1f)) { ThemeState.setMode(ctx, m) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when (mode) { "custom" -> tr("Tema {n} sedang dipakai. Memilih mode di atas kembali ke tema bawaan.").replace("{n}", tr(custom?.name.orEmpty())); "light" -> tr("Terang, bersih untuk siang hari"); "twotone" -> tr("Latar terang dengan kartu utama gelap"); else -> tr("Serba gelap, nyaman di malam hari") },
                    color = Dim, fontSize = 12.sp, lineHeight = 16.sp
                )
            }
            Text(tr("Bisa juga diganti cepat lewat saklar matahari/bulan di Beranda."), color = settingsNoteColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.settingsNote())
            // Tema kustom: satu baris di bawah mode standar, pilihannya di pop up
            var themeSheet by rememberSaveable { mutableStateOf(false) }
            SettingsGroup(null, listOf(
                { SettingsNavRow("🧩", tr("Tema kustom"), custom?.let { tr(it.name) } ?: tr("Tidak dipakai"), "pref_custom_theme", accent = Coral) { themeSheet = true } },
            ))
            if (themeSheet) CustomThemeSheet(onDismiss = { themeSheet = false }, onPickCustomColor = { themeSheet = false; onPickCustomColor() })
        }
        SettingsRoute.WARNA -> SettingsPageFrame(tr("Warna"), "settings_page_warna", back) {
            SettingsGroup(null, FreshSchemes.choices.map { (id, name) ->
                @Composable {
                    val swatch = (if (id == FreshSchemes.YOU_ID) FreshSchemes.you else FreshSchemes.all.firstOrNull { it.id == id })
                    OptionRow(tr(name), when (id) { FreshSchemes.YOU_ID -> tr("Warna wallpaper kamu, di semua tema"); "mint" -> tr("Hijau mint dan kuning mentega"); else -> tr("Mengikuti warna bawaan tema") },
                        FreshSchemes.active.id == id, "palette_$id",
                        leading = { PaletteSwatch(swatch) }
                    ) {
                        // Warna berlaku di tema apa pun yang aktif; tema tidak diganti
                        AppPrefs.choosePalette(id)
                        DrackWidget.updateAll(ctx)
                    }
                }
            })
            // Keterangan hanya saat Material You tidak tersedia (baris Material You sudah menjelaskan dirinya)
            if (!FreshSchemes.youSupported) Text(
                tr("Material You butuh Android 12 ke atas"),
                color = settingsNoteColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.settingsNote().testTag("palette_note")
            )
        }
        SettingsRoute.KUSTOM -> SettingsPageFrame(tr("Tema kustom"), "settings_page_kustom", back) {
            CustomThemePicker(onPickCustomColor)
        }
        SettingsRoute.KACA -> SettingsPageFrame(tr("Efek kaca"), "settings_page_kaca", back) {
            SettingsGroup(null, listOf(
                { SwitchRow(null, tr("Efek kaca"), tr("Latar blur, kartu kaca, dan bilah bawah kaca"), AppPrefs.glassFx, "pref_glass") { AppPrefs.chooseGlassFx(it) } },
            ))
            SettingsGroup(tr("Mode ringan"), listOf(
                { OptionRow(tr("Otomatis"), if (Perf.weakDevice) tr("HP ini memakai mode ringan") else tr("HP ini memakai efek penuh"), AppPrefs.perfMode == "auto", "perf_auto") { AppPrefs.choosePerfMode("auto") } },
                { OptionRow(tr("Selalu ringan"), tr("Tanpa blur, paling hemat baterai"), AppPrefs.perfMode == "on", "perf_on") { AppPrefs.choosePerfMode("on") } },
                { OptionRow(tr("Selalu efek penuh"), tr("Blur di semua HP, bisa terasa berat di HP lama"), AppPrefs.perfMode == "off", "perf_off") { AppPrefs.choosePerfMode("off") } },
            ))
            Text(tr("Mode ringan mematikan blur di balik bilah navigasi dan kartu. Warna dan tata letak tetap sama."), color = settingsNoteColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.settingsNote())
        }
        SettingsRoute.NAV -> SettingsPageFrame(tr("Bilah navigasi"), "settings_page_nav", back) {
            SettingsGroup(null, listOf(
                { OptionRow(tr("Kaca"), tr("Kaca tembus pandang dengan kilau"), AppPrefs.navGlass, "nav_style_glass") { AppPrefs.chooseNavGlass(true) } },
                { OptionRow(tr("Bawaan"), tr("Solid, kontras paling jelas"), !AppPrefs.navGlass, "nav_style_default") { AppPrefs.chooseNavGlass(false) } },
            ))
        }
        SettingsRoute.REFRESH -> SettingsPageFrame(tr("Kecepatan layar"), "settings_page_refresh", back) {
            val maxHz = remember { (ctx as? android.app.Activity)?.let { RefreshRate.maxHz(it) } ?: 60 }
            SettingsGroup(null, listOf(
                { OptionRow(tr("Maksimum"), if (maxHz > 60) tr("Selalu {0} Hz, paling mulus", maxHz.toString()) else tr("Secepat yang layar HP kamu bisa"), AppPrefs.refreshRate == RefreshRate.MAX, "refresh_max") { AppPrefs.chooseRefreshRate(RefreshRate.MAX) } },
                { OptionRow(tr("Adaptif"), tr("Ikut HP, naik turun sendiri sesuai kebutuhan"), AppPrefs.refreshRate == RefreshRate.ADAPTIVE, "refresh_adaptive") { AppPrefs.chooseRefreshRate(RefreshRate.ADAPTIVE) } },
                { OptionRow(tr("Standar 60 Hz"), tr("Paling hemat baterai"), AppPrefs.refreshRate == RefreshRate.STANDARD, "refresh_60") { AppPrefs.chooseRefreshRate(RefreshRate.STANDARD) } },
            ))
            Text(tr("Maksimum bikin geser layar dan animasi lebih mulus di HP 90/120 Hz, tapi baterai sedikit lebih boros."), color = settingsNoteColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.settingsNote())
        }
        SettingsRoute.ANIMASI -> SettingsPageFrame(tr("Animasi"), "settings_page_animasi", back) {
            SettingsGroup(null, listOf(
                // Otomatis memilih Penuh atau Cepat sendiri; Penuh = animasi singkat, Cepat = tanpa animasi
                { OptionRow(tr("Otomatis"), if (AppPrefs.animChoice == "auto") (if (AppPrefs.animation == "off") tr("Sekarang Cepat: HP ringan atau hemat baterai") else tr("Sekarang Penuh, ikut kemampuan HP")) else tr("Ikut kemampuan HP dan hemat baterai"), AppPrefs.animChoice == "auto", "anim_auto") { AppPrefs.chooseAnimation("auto") } },
                { OptionRow(tr("Penuh"), tr("Animasi halus dan singkat"), AppPrefs.animChoice == "fast", "anim_fast") { AppPrefs.chooseAnimation("fast") } },
                { OptionRow(tr("Cepat"), tr("Tanpa animasi, langsung pindah"), AppPrefs.animChoice == "off", "anim_off") { AppPrefs.chooseAnimation("off") } },
            ))
            if (rememberReduceMotion() && AppPrefs.animation != "off") Text(tr("Pengaturan sistem kamu sedang mengurangi gerakan, jadi animasi ikut dikurangi."), color = settingsNoteColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.settingsNote())
        }
        SettingsRoute.BERANDA -> SettingsPageFrame(tr("Beranda"), "settings_page_beranda", back) {
            SettingsGroup(null, listOf(
                { SwitchRow("🥚", tr("Tampilkan streak"), tr("Drako di kartu saldo, tumbuh dari telur"), AppPrefs.showStreak, "pref_streak", accent = Coral) { AppPrefs.chooseShowStreak(it) } },
                { val c = androidx.compose.ui.platform.LocalContext.current
                  SwitchRow("🔔", tr("Pengingat streak"), tr("Notifikasi pukul 19.30 bila hari ini belum mencatat"), StreakReminder.enabled, "pref_streak_remind", accent = Coral) { StreakReminder.setEnabled(c, it) } },
                { SwitchRow("📈", tr("Pita harga pasar"), tr("Kripto, emas, kurs, dan aset kamu"), AppPrefs.tickerOn, "pref_ticker", accent = Amber) { AppPrefs.chooseTickerOn(it) } },
            ))
            SettingsGroup(tr("Gerak pita"), listOf(
                { OptionRow(tr("Bergeser"), tr("Pita harga bergeser perlahan"), AppPrefs.tickerMove, "ticker_motion_move") { AppPrefs.chooseTickerMove(true) } },
                { OptionRow(tr("Diam"), tr("Pita harga diam, bisa digeser manual"), !AppPrefs.tickerMove, "ticker_motion_still") { AppPrefs.chooseTickerMove(false) } },
            ))
        }
        SettingsRoute.BAHASA -> SettingsPageFrame(tr("Bahasa & wilayah"), "settings_page_bahasa", back) {
            SettingsGroup(null, listOf(
                { SettingsNavRow("🌐", tr("Bahasa"), I18n.lang.label, "btn_settings_language", accent = Sky) { onPickLanguage() } },
                { SettingsNavRow("🎤", tr("Bahasa suara"), if (AppPrefs.voiceLang == "en") "English" else "Indonesia", "pref_voice", accent = Color(0xFFF472B6)) { open(SettingsRoute.SUARA) } },
                { SettingsNavRow("💵", tr("Mata uang"), AppPrefs.currency, "pref_currency", accent = Mint) { onPickCurrency() } },
            ))
            val cur = AppPrefs.currency
            Text(
                if (cur == "IDR") tr("Rupiah · data disimpan dalam rupiah")
                else if (AppPrefs.fxAt > 0 && AppPrefs.fxRates[cur] != null) tr("Kurs terakhir diperbarui {0}", timeOf(AppPrefs.fxAt))
                else tr("Kurs belum tersedia · tampil dalam rupiah"),
                color = settingsNoteColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.settingsNote()
            )
        }
        SettingsRoute.SUARA -> SettingsPageFrame(tr("Bahasa suara"), "settings_page_suara", back) {
            SettingsGroup(null, listOf(
                { OptionRow("Indonesia", null, AppPrefs.voiceLang == "id", "voice_id") { AppPrefs.chooseVoiceLang("id") } },
                { OptionRow("English", null, AppPrefs.voiceLang == "en", "voice_en") { AppPrefs.chooseVoiceLang("en") } },
            ))
            Text(tr("Untuk mencatat transaksi dengan suara"), color = settingsNoteColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.settingsNote())
        }
    }
}

/** Contoh warna kecil untuk pilihan Warna: lingkaran latar dengan titik warna kartu saldo dan ubin. */
@Composable
private fun PaletteSwatch(s: FreshScheme?) {
    val dark = ThemeState.isDark
    val bg = s?.let { if (dark) it.darkBg else it.lightBg } ?: Dim.copy(alpha = 0.2f)
    Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(bg).border(1.dp, Hairline.copy(alpha = 0.12f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        if (s != null) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(s.hero.of(dark)))
            Box(Modifier.size(12.dp).clip(CircleShape).background(s.tileA.of(dark)))
        }
    }
}

private tailrec fun android.content.Context.findActivityOrNull(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}


/** Pop up Tema kustom dari halaman Mode tampilan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomThemeSheet(onDismiss: () -> Unit, onPickCustomColor: () -> Unit) {
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetSurface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).testTag("custom_theme_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(tr("Tema kustom"), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp))
            CustomThemePicker(onPickCustomColor)
        }
    }
}

/** Daftar tema kustom per grup, dengan saklar terang/gelap untuk tema yang dipilih. */
@Composable
internal fun CustomThemePicker(onPickCustomColor: () -> Unit) {
    val ctx = LocalContext.current
    val custom = ThemeState.theme
    LaunchedEffect(Unit) { PreBlurred.warm(ctx.resources) }
    // Terang/gelap langsung di sini, saklar yang sama dengan Beranda. Pratinjau tema ikut mode.
    Box(Modifier.testTag("theme_group_mode")) { SettingsGroup(null, listOf({
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 8.dp).testTag("kustom_mode_row"), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Terang atau gelap"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(if (ThemeState.isDark) tr("Sekarang gelap") else tr("Sekarang terang"), color = Dim, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(12.dp))
            FlipKnopDayNight(isDark = ThemeState.isDark)
        }
    })) }
    // Satu tema gratis per grup, sisanya DRACK Pro
    listOf("Lucu", "Karakter", "Alam", "Kaca", "Minimal").forEach { g ->
        Column {
            SectionLabel(tr(g), Modifier.padding(start = 6.dp, bottom = 6.dp))
            GlassCard(Modifier.fillMaxWidth().testTag("theme_group_$g"), contentPadding = 12.dp) {
                // Varian terang/gelap tersedia lewat saklar di Beranda.
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    THEMES.filter { it.group == g && it.id in KEPT_THEME_IDS && it.id !in setOf("thumbelinamalam", NATURE_NIGHT_ID, MATRIX_LIGHT_THEME_ID) }.forEach { t ->
                        val isSel = custom?.id == t.id || (t.id == "thumbelina" && custom?.id == "thumbelinamalam") || (t.id == NATURE_DAY_ID && custom?.id == NATURE_NIGHT_ID) || (t.id == MATRIX_THEME_ID && custom?.id == MATRIX_LIGHT_THEME_ID)
                        CustomThemeCard(themePreviewFor(t, ThemeState.isDark), isSel, !t.free && !Pro.isPro, Modifier.width(84.dp)) { if (t.free || Pro.allow("Tema kustom")) { ThemeState.setCustom(ctx, t); if (t.id == NATURE_DAY_ID) (ctx.findActivityOrNull())?.let { a -> if (a.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) a.requestPermissions(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION), 7711) } } }
                    }
                    // Tema kustom (pemilih warna sendiri) di sebelah Thumbelina
                    if (g == "Karakter") {
                        val cust = remember(CustomThemeState.accent, CustomThemeState.bg) { buildCustomTheme(CustomThemeState.accent, CustomThemeState.bg) }
                        CustomThemeCard(themePreviewFor(cust, ThemeState.isDark), custom?.id == CUSTOM_THEME_ID, !Pro.isPro, Modifier.width(84.dp)) { if (Pro.allow("Tema kustom")) onPickCustomColor() }
                    }
                }
            }
        }
    }
}
