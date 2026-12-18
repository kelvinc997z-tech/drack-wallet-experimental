package com.example.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.data.model.CoupleSpace
import com.example.data.model.FamilyGoal
import com.example.data.model.GroceryItem
import com.example.data.model.SharedTransaction
import androidx.compose.ui.draw.drawBehind
import com.example.moneymanager.AppFieldShape
import com.example.moneymanager.AppPanelShape
import com.example.moneymanager.AppSpace
import com.example.moneymanager.AppType
import com.example.moneymanager.ThemeState
import com.example.moneymanager.Amber
import com.example.moneymanager.Coral
import com.example.moneymanager.Hairline
import com.example.moneymanager.AppTapChip
import com.example.moneymanager.Dim
import com.example.moneymanager.EmptyState
import com.example.moneymanager.GlassCard
import com.example.moneymanager.Ink
import com.example.moneymanager.LocalIsDark
import com.example.moneymanager.SectionTitle
import com.example.moneymanager.Sky
import com.example.moneymanager.StatusBadge
import com.example.moneymanager.Warn
import com.example.moneymanager.appCardBorder
import com.example.moneymanager.appExpenseColor
import com.example.moneymanager.appIncomeColor
import com.example.moneymanager.appSubtleFill
import com.example.moneymanager.appTextDim
import com.example.moneymanager.appTextPrimary
import com.example.moneymanager.appTrackColor
import com.example.moneymanager.pressScale
import com.example.moneymanager.rp
import com.example.moneymanager.tr

// ---------------------------------------------------------------------------------------------
// Identitas dua anggota: inisial + warna tetap
// ---------------------------------------------------------------------------------------------

/**
 * Siapa pemilik uid di ruang ini. Slot 1 = pembuat ruang, slot 2 = pasangan, 0 = tidak dikenal.
 * Warna dan inisial selalu sama di transaksi, reaksi, dan target.
 */
@Stable
internal class CoupleIdentities(val space: CoupleSpace, val myUid: String) {
    fun slot(uid: String): Int = when {
        uid.isBlank() -> 0
        uid == space.partner1Uid -> 1
        uid == space.partner2Uid -> 2
        else -> 0
    }

    fun name(uid: String, fallback: String = ""): String =
        when (slot(uid)) {
            1 -> space.partner1Name
            2 -> space.partner2Name.orEmpty()
            else -> ""
        }.ifBlank { fallback }

    /** Slot menurut nama (daftar belanja hanya menyimpan nama penambah). */
    fun slotOfName(name: String): Int = when {
        name.isBlank() -> 0
        name == space.partner1Name -> 1
        name == space.partner2Name -> 2
        else -> 0
    }

    fun isMe(uid: String) = uid.isNotBlank() && uid == myUid

    val mySlot: Int get() = slot(myUid)
    val partnerSlot: Int get() = if (mySlot == 1) 2 else 1
}

/** Inisial 1-2 huruf dari nama ("Kelvin Tan" jadi "KT"); "?" bila kosong. */
internal fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "?"
    val letters = words.take(2).mapNotNull { w -> w.firstOrNull { it.isLetterOrDigit() } }
    return if (letters.isEmpty()) "?" else letters.joinToString("").uppercase()
}

private val Partner1Dark = Color(0xFF7DB4FF)
private val Partner1Light = Color(0xFF1D4ED8)
private val Partner2Dark = Color(0xFFFFB38A)
private val Partner2Light = Color(0xFFC2410C)
private val UnknownDark = Color(0xFF94A3B8)
private val UnknownLight = Color(0xFF64748B)

/** Warna aksen anggota: biru untuk slot 1, jingga untuk slot 2, abu-abu bila tidak dikenal. */
internal fun partnerAccent(slot: Int, dark: Boolean): Color = when (slot) {
    1 -> if (dark) Partner1Dark else Partner1Light
    2 -> if (dark) Partner2Dark else Partner2Light
    else -> if (dark) UnknownDark else UnknownLight
}

/** Warna huruf di atas lingkaran aksen (kontras minimal 4,5:1 di mode gelap maupun terang). */
internal fun onPartnerAccent(dark: Boolean): Color = if (dark) Color(0xFF14111F) else Color.White

/** Lingkaran inisial. Dekoratif: nama selalu ditulis di dekatnya, jadi tidak dibacakan dua kali. */
@Composable
internal fun PartnerAvatar(name: String, slot: Int, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    val dark = LocalIsDark.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(partnerAccent(slot, dark))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Text(
            initialsOf(name), color = onPartnerAccent(dark), fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.38f).sp, maxLines = 1
        )
    }
}

/** Angka berlebar tetap supaya kolom nominal rapat kanan terlihat lurus. */
internal val TabularNumber get() = TextStyle(fontFeatureSettings = "tnum", fontFamily = com.example.moneymanager.dotTextFamily())

// ---------------------------------------------------------------------------------------------
// Gerak: ikuti pengaturan animasi sistem
// ---------------------------------------------------------------------------------------------

/** False bila pengguna mematikan animasi di pengaturan perangkat (skala durasi animator 0). */
@Composable
internal fun rememberAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f
    }
}

/** Kedipan halus untuk penanda "menunggu"/"memuat"; diam bila animasi dimatikan. */
@Composable
internal fun rememberPulse(): Float {
    if (!rememberAnimationsEnabled()) return 1f
    val t = rememberInfiniteTransition(label = "pulse")
    val v by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulseValue")
    return v
}

/** Sama dengan [rememberPulse], sebagai State supaya bisa dibaca di fase gambar. */
@Composable
internal fun rememberPulseState(): androidx.compose.runtime.State<Float> {
    if (!rememberAnimationsEnabled()) return androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val t = rememberInfiniteTransition(label = "pulse")
    return t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulseValue")
}

/** Kotak kerangka untuk tampilan memuat. */
@Composable
internal fun SkeletonBlock(modifier: Modifier = Modifier, height: Dp = 16.dp) {
    // Kedipan dibaca di fase gambar: kerangka berkedip tanpa recomposition per frame
    val pulse = rememberPulseState()
    Box(modifier.height(height).graphicsLayer { alpha = pulse.value }.clip(RoundedCornerShape(8.dp)).background(appTrackColor()))
}

/** Kerangka tampilan Ruang Pasangan saat data dimuat (pengganti spinner kosong). */
@Composable
internal fun CoupleSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(horizontal = AppSpace.screen, vertical = 4.dp).testTag("couple_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(3) {
            GlassCard(Modifier.fillMaxWidth()) {
                SkeletonBlock(Modifier.width(120.dp), 12.dp)
                Spacer(Modifier.height(10.dp))
                SkeletonBlock(Modifier.fillMaxWidth(0.6f), 24.dp)
                Spacer(Modifier.height(10.dp))
                SkeletonBlock(Modifier.fillMaxWidth(), 12.dp)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Urungkan: hapus ditahan sebentar di layar sebelum benar-benar dikirim
// ---------------------------------------------------------------------------------------------

internal class PendingDelete(val keys: List<String>, val message: String, val commit: () -> Unit, val token: Int)

/**
 * Menahan penghapusan: baris langsung disembunyikan, tombol Urungkan tampil [UNDO_MILLIS], lalu [commit] dipanggil.
 * Satu penghapusan tertunda pada satu waktu: penghapusan baru lebih dulu menuntaskan yang lama.
 * Meninggalkan layar memanggil [flush], jadi penghapusan tidak pernah hilang atau tertahan diam-diam.
 */
@Stable
internal class UndoHost {
    var pending by mutableStateOf<PendingDelete?>(null)
        private set
    val hidden = mutableStateListOf<String>()
    private var counter = 0

    fun isHidden(key: String) = key in hidden

    fun delete(keys: List<String>, message: String, commit: () -> Unit) {
        flush()
        hidden.addAll(keys)
        pending = PendingDelete(keys, message, commit, ++counter)
    }

    fun delete(key: String, message: String, commit: () -> Unit) = delete(listOf(key), message, commit)

    fun undo() {
        pending?.let { hidden.removeAll(it.keys.toSet()) }
        pending = null
    }

    /** Menjalankan penghapusan yang tertunda sekarang (waktu habis, penghapusan lain, atau layar ditinggalkan). */
    fun flush() {
        val p = pending ?: return
        pending = null
        p.commit()
    }
}

internal const val UNDO_MILLIS = 5000L

@Composable
internal fun rememberUndoHost(): UndoHost {
    val host = remember { UndoHost() }
    DisposableEffect(host) { onDispose { host.flush() } }
    return host
}

/** Batang Urungkan; dipasang di bagian bawah area yang memuat daftar. */
@Composable
internal fun UndoBar(host: UndoHost, modifier: Modifier = Modifier) {
    val p = host.pending ?: return
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(p.token) {
        kotlinx.coroutines.delay(UNDO_MILLIS)
        host.flush()
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(AppFieldShape)
            .background(com.example.moneymanager.DialogSurface)
            .border(1.dp, appCardBorder(), AppFieldShape)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("undo_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(p.message, color = appTextPrimary(), fontSize = AppType.body, modifier = Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        TextButton(
            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); host.undo() },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp, minWidth = 48.dp).testTag("btn_undo")
        ) { Text(tr("Urungkan"), color = Sky, fontWeight = FontWeight.Bold) }
    }
}

// ---------------------------------------------------------------------------------------------
// Navigasi: 4 tujuan tetap + sub-pilihan
// ---------------------------------------------------------------------------------------------

enum class CoupleDest(val icon: ImageVector) {
    HOME(Icons.Rounded.Home),
    MONEY(Icons.Rounded.AccountBalanceWallet),
    PLAN(Icons.Rounded.Flag),
    TALK(Icons.Rounded.ChatBubbleOutline),
    ACCOUNT(Icons.Rounded.AccountBalance);

    fun label(): String = when (this) {
        HOME -> tr("Beranda")
        MONEY -> tr("Uang")
        PLAN -> tr("Rencana")
        TALK -> tr("Obrolan")
        ACCOUNT -> tr("Akun")
    }
}

/** Isi bagian Uang dan Rencana (urutan = indeks sub-pilihan). */
internal fun moneySubs(): List<String> = listOf(tr("Kas Bersama"), tr("Kesehatan"))
internal fun planSubs(): List<String> = listOf(tr("Impian"), tr("Belanja"), tr("Tugas"))

/** Satu item pil navigasi (ikon + label); dipakai bilah dalam layar dan bilah bawah aplikasi. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.NavPillItem(icon: ImageVector, label: String, on: Boolean, badge: Int, tag: String, fill: Boolean = true, onColor: Color? = null, onClick: () -> Unit) {
    val fs = LocalDensity.current.fontScale
    val labelSize = (11f * minOf(fs, 1.15f) / fs).sp
    val onInk = onColor ?: com.example.moneymanager.inverseOnInk()
    // Tanpa isi sendiri (bilah bawah): pil penanda meluncur di belakang, warna ikon ikut berganti pelan
    val ink by androidx.compose.animation.animateColorAsState(if (on) onInk else Dim, label = "navInk")
    Column(
        Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on && fill) Ink else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = on }
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            if (badge > 0) Box(
                Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-2).dp).size(10.dp).clip(CircleShape).background(Coral)
                    .semantics { contentDescription = tr("{0} pesan baru", badge) }.testTag("couple_nav_badge")
            )
        }
        Text(
            label, color = ink, fontSize = labelSize,
            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
}

/** Bilah tujuan utama di dalam layar (dipakai bila layar tidak dipasangi bilah bawah aplikasi); empat tujuan muat di 360dp. */
@Composable
internal fun CoupleNavBar(selected: CoupleDest, onSelect: (CoupleDest) -> Unit, modifier: Modifier = Modifier, badges: Map<CoupleDest, Int> = emptyMap()) {
    Row(
        modifier
            .padding(horizontal = AppSpace.screen, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(appSubtleFill())
            .padding(4.dp)
            .semantics { },
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(CoupleDest.HOME, CoupleDest.MONEY, CoupleDest.PLAN, CoupleDest.TALK).forEach { d ->
            NavPillItem(d.icon, d.label(), d == selected, badges[d] ?: 0, "couple_nav_${d.name.lowercase()}") { onSelect(d) }
        }
    }
}

/** Posisi navigasi Ruang Pasangan yang dipegang di luar layar, supaya bilah bawah aplikasi bisa mengubahnya. */
@Stable
class CoupleNavState {
    var dest by mutableStateOf(CoupleDest.HOME)
    var moneySub by mutableIntStateOf(0)
    var planSub by mutableIntStateOf(0)
    var unread by mutableIntStateOf(0)
    /** Kode menu (lihat [coupleMenuItems]) -> pindah ke tujuan. */
    fun openMenu(code: Int) {
        when (code) {
            11 -> { dest = CoupleDest.MONEY; moneySub = 1 }
            20, 21, 22 -> { dest = CoupleDest.PLAN; planSub = code - 20 }
            30 -> dest = CoupleDest.TALK
        }
    }
    // Riwayat posisi di dalam Ruang Pasangan: Back kembali ke layar sebelumnya, bukan langsung keluar ke ruang pribadi
    private val trail = ArrayList<Triple<CoupleDest, Int, Int>>()
    private var lastPos = Triple(CoupleDest.HOME, 0, 0)
    /** Catat posisi sekarang; bila berbeda dari yang terakhir, posisi lama masuk riwayat. */
    fun record() {
        val pos = Triple(dest, moneySub, planSub)
        if (pos == lastPos) return
        trail.add(lastPos)
        if (trail.size > 20) trail.removeAt(0)
        lastPos = pos
    }
    /** True bila ada layar sebelumnya di dalam Ruang Pasangan (jadi Back tidak boleh keluar ruang). */
    fun canGoBack(): Boolean = trail.isNotEmpty() || Triple(dest, moneySub, planSub) != Triple(CoupleDest.HOME, 0, 0)
    /** Kembali satu layar di dalam Ruang Pasangan; riwayat habis tapi bukan di Beranda -> Beranda. False bila sudah di Beranda. */
    fun back(): Boolean {
        record()
        val pos = if (trail.isNotEmpty()) trail.removeAt(trail.size - 1)
        else if (Triple(dest, moneySub, planSub) != Triple(CoupleDest.HOME, 0, 0)) Triple(CoupleDest.HOME, 0, 0)
        else return false
        dest = pos.first; moneySub = pos.second; planSub = pos.third
        lastPos = pos
        return true
    }
    fun menuCode(): Int = when (dest) {
        CoupleDest.TALK -> 30
        CoupleDest.PLAN -> 20 + planSub
        CoupleDest.MONEY -> if (moneySub == 1) 11 else -1
        else -> -1
    }
}

/** Satu-satunya keadaan navigasi pasangan di aplikasi (bertahan selama proses hidup). */
val CoupleNav = CoupleNavState()

/** Isi menu "Menu" saat di Ruang Pasangan: fitur selain Beranda, Uang, Akun, dan Obrolan (yang ada di bilah). */
fun coupleMenuItems(): List<com.example.moneymanager.DealMenuItem> = listOf(
    com.example.moneymanager.DealMenuItem(tr("Target impian"), tr("Tabungan bersama"), "🎯", Coral, 20),
    com.example.moneymanager.DealMenuItem(tr("Daftar belanja"), tr("Belanja bareng"), "🛒", Amber, 21),
    com.example.moneymanager.DealMenuItem(tr("Tugas"), tr("Bagi tugas & skor"), "✅", Color(0xFFA78BFA), 22),
    com.example.moneymanager.DealMenuItem(tr("Kesehatan"), tr("Kesehatan keuangan"), "📈", Color(0xFF34D399), 11),
)

/** Bilah bawah aplikasi saat di Ruang Pasangan: Beranda, Uang, Akun, Obrolan, dan Menu. */
@Composable
fun CoupleBottomBar(menuOpen: Boolean, onMenuClick: () -> Unit, onTabPicked: () -> Unit, modifier: Modifier = Modifier) {
    val nav = CoupleNav
    val inMenuDest = nav.dest == CoupleDest.PLAN || (nav.dest == CoupleDest.MONEY && nav.moneySub == 1)
    val sel = when {
        menuOpen || inMenuDest -> 4
        nav.dest == CoupleDest.MONEY -> 1
        nav.dest == CoupleDest.ACCOUNT -> 2
        nav.dest == CoupleDest.TALK -> 3
        else -> 0
    }
    // Pil penanda meluncur dengan pegas ke tab yang dipilih; dibaca saat menggambar saja, jadi bilah tidak disusun ulang tiap frame
    val pos = remember { androidx.compose.animation.core.Animatable(sel.toFloat()) }
    val reduceMotion = com.example.moneymanager.rememberReduceMotion()
    LaunchedEffect(sel) {
        if (reduceMotion) pos.snapTo(sel.toFloat())
        else pos.animateTo(sel.toFloat(), androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
    }
    val pill = com.example.moneymanager.NavInk.pill()
    val pillInk = com.example.moneymanager.NavInk.pillInk()
    val gap = 2.dp
    Row(
        modifier
            .padding(horizontal = AppSpace.screen, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(com.example.moneymanager.DialogSurface.copy(alpha = 0.94f))
            .border(1.dp, Hairline.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(4.dp)
            .drawBehind {
                val g = gap.toPx()
                val w = (size.width - g * 4) / 5
                drawRoundRect(
                    color = pill,
                    topLeft = androidx.compose.ui.geometry.Offset((w + g) * pos.value, 0f),
                    size = androidx.compose.ui.geometry.Size(w, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                )
            }
            .testTag("couple_flat_nav")
            .semantics { },
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        NavPillItem(CoupleDest.HOME.icon, CoupleDest.HOME.label(), sel == 0, 0, "couple_bar_home", fill = false, onColor = pillInk) { nav.dest = CoupleDest.HOME; onTabPicked() }
        NavPillItem(CoupleDest.MONEY.icon, CoupleDest.MONEY.label(), sel == 1, 0, "couple_bar_money", fill = false, onColor = pillInk) { nav.dest = CoupleDest.MONEY; nav.moneySub = 0; onTabPicked() }
        NavPillItem(CoupleDest.ACCOUNT.icon, CoupleDest.ACCOUNT.label(), sel == 2, 0, "couple_bar_account", fill = false, onColor = pillInk) { nav.dest = CoupleDest.ACCOUNT; onTabPicked() }
        NavPillItem(CoupleDest.TALK.icon, CoupleDest.TALK.label(), sel == 3, nav.unread, "couple_bar_talk", fill = false, onColor = pillInk) { nav.dest = CoupleDest.TALK; onTabPicked() }
        NavPillItem(Icons.Rounded.Menu, tr("Menu"), sel == 4, 0, "couple_bar_menu", fill = false, onColor = pillInk) { onMenuClick() }
    }
}

/** Baris sub-pilihan di bawah bilah utama (Uang dan Rencana). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoupleSubNav(options: List<String>, selected: Int, onSelect: (Int) -> Unit, tag: String) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = AppSpace.screen).testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEachIndexed { i, label ->
            val on = selected == i
            val onInk = com.example.moneymanager.inverseOnInk()
            Box(
                Modifier.defaultMinSize(minHeight = 48.dp)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, color = if (on) onInk else Dim, fontSize = AppType.label,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .then(if (on) Modifier else ThemeState.theme?.let { Modifier.background(it.card.copy(alpha = 0.85f)) } ?: Modifier)
                        .background(if (on) Ink else appSubtleFill())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Beranda
// ---------------------------------------------------------------------------------------------

/** Target yang paling perlu perhatian: tenggat terdekat yang belum tercapai, kalau tidak ada yang paling mendekati selesai. */
internal fun nearestGoal(goals: List<FamilyGoal>): FamilyGoal? {
    val open = goals.filter { it.targetAmount <= 0 || it.currentAmount < it.targetAmount }
    if (open.isEmpty()) return null
    return open.filter { (it.targetDateMillis ?: 0) > 0 }.minByOrNull { it.targetDateMillis!! }
        ?: open.maxByOrNull { if (it.targetAmount > 0) it.currentAmount / it.targetAmount else 0.0 }
}

internal fun goalProgress(g: FamilyGoal): Float =
    if (g.targetAmount > 0) (g.currentAmount / g.targetAmount).toFloat().coerceIn(0f, 1f) else 0f

internal fun Double.idr(): String = kotlin.math.round(this).toLong().rp()

@Composable
private fun QuickAction(icon: ImageVector, label: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(50))
            // Tema bergambar: lapisan kartu agar tombol terbaca di atas wallpaper saat digulir
            .background(ThemeState.theme?.let { it.card.copy(alpha = if (it.dark) 0.7f else 0.78f) } ?: appSubtleFill())
            .then(if (ThemeState.theme != null) Modifier.border(1.dp, Color.White.copy(alpha = if (ThemeState.isDark) 0.18f else 0.7f), RoundedCornerShape(50)) else Modifier)
            .pressScale(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Ink, fontSize = AppType.label, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Ringkasan satu layar: saldo, status pasangan, target terdekat, belanja yang belum dibeli, transaksi terbaru. */
@Composable
internal fun CoupleHome(
    space: CoupleSpace,
    ids: CoupleIdentities,
    transactions: List<SharedTransaction>,
    goals: List<FamilyGoal>,
    groceries: List<GroceryItem>,
    onAddTx: () -> Unit,
    onDepositGoal: (FamilyGoal) -> Unit,
    onOpen: (CoupleDest, Int) -> Unit,
    onInvite: () -> Unit,
    onJoinWithCode: () -> Unit,
    onRename: (String) -> Unit = {},
    wallets: List<com.example.data.model.CoupleWallet> = emptyList(),
    holdings: List<com.example.data.model.CoupleHolding> = emptyList()
) {
    var renaming by remember { mutableStateOf(false) }
    if (renaming) RenameCoupleDialog(space.coupleName, onDismiss = { renaming = false }) { onRename(it); renaming = false }
    val income = transactions.filter { it.type == "INCOME" }.sumOf { it.amount }
    val expense = transactions.filter { it.type == "EXPENSE" }.sumOf { it.amount }
    val balance = income - expense
    // Seperti Beranda pribadi: bila ada rekening atau investasi bersama, kartu menampilkan total nilai aset
    // Saldo rekening = arus kas bersama + saldo awal tiap rekening aktif (transaksi tanpa rekening tetap terhitung)
    val accountsTotal = balance.toLong() + wallets.filter { !it.archived }.sumOf { it.initialBalance }
    val holdingEntities = remember(holdings) { holdings.map { com.example.moneymanager.HoldingEntity(walletKey(it.id), it.kind, it.symbol, it.name, it.qty, it.avgCost) } }
    val livePrices = com.example.moneymanager.rememberLivePrices(
        if (holdingEntities.isEmpty()) com.example.moneymanager.Holdings.TICKER_DEFAULT else holdingEntities.map { com.example.moneymanager.Holdings.priceKey(it) }
    )
    val investTotal = com.example.moneymanager.Holdings.total(holdingEntities, livePrices.quotes).toLong()
    val hasAssets = wallets.any { !it.archived && it.initialBalance != 0L } || holdings.isNotEmpty()
    val goal = remember(goals) { nearestGoal(goals) }
    val open = remember(groceries) { groceries.filter { !it.isDone } }
    val recent = remember(transactions) { transactions.sortedByDescending { it.dateMillis }.take(3) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("couple_tab_home"),
        contentPadding = PaddingValues(start = AppSpace.screen, top = 4.dp, end = AppSpace.screen, bottom = AppSpace.bottomBar),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            if (space.isPaired) PairedHeader(space, ids, onRename = { renaming = true })
            else InvitePartnerCard(space, onShare = onInvite, onJoinWithCodeClick = onJoinWithCode, onRenameClick = { renaming = true })
        }
        item {
            GlassCard(Modifier.fillMaxWidth().testTag("home_balance")) {
                val shown = if (hasAssets) accountsTotal + investTotal else balance.toLong()
                Text(if (hasAssets) tr("Total nilai aset bersama") else tr("Saldo kas bersama"), color = appTextDim(), fontSize = AppType.label)
                Text(
                    (if (shown < 0) "- " else "") + kotlin.math.abs(shown).toDouble().idr(),
                    color = if (shown < 0) appExpenseColor() else appTextPrimary(),
                    fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = com.example.moneymanager.displayFont(), style = TabularNumber, maxLines = 1
                )
                if (hasAssets) Text(
                    tr("Rekening: {0}", accountsTotal.toDouble().idr()) + if (investTotal > 0) " · " + tr("Investasi: {0}", investTotal.toDouble().idr()) else "",
                    color = appTextDim(), fontSize = AppType.label, style = TabularNumber, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))
                IncomeExpenseRow(income, expense)
            }
        }
        item {
            val bigText = LocalDensity.current.fontScale > 1.3f
            val actions = listOf<Triple<ImageVector, String, String>>(
                Triple(Icons.Rounded.Add, tr("Catat transaksi"), "home_qa_add"),
                Triple(Icons.Rounded.Savings, if (goal != null) tr("Setor ke target") else tr("Buat target"), "home_qa_goal"),
                Triple(Icons.Rounded.ShoppingCart, tr("Tambah belanja"), "home_qa_shop"),
                Triple(Icons.Rounded.ChatBubbleOutline, tr("Obrolan"), "home_qa_talk")
            )
            val run = { tag: String ->
                when (tag) {
                    "home_qa_add" -> onAddTx()
                    "home_qa_goal" -> if (goal != null) onDepositGoal(goal) else onOpen(CoupleDest.PLAN, 0)
                    "home_qa_shop" -> onOpen(CoupleDest.PLAN, 1)
                    else -> onOpen(CoupleDest.TALK, 0)
                }
            }
            // Huruf sangat besar: satu tombol per baris supaya teks tidak terpotong
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.chunked(if (bigText) 1 else 2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (ic, label, tag) -> QuickAction(ic, label, tag, Modifier.weight(1f)) { run(tag) } }
                    }
                }
            }
        }
        item {
            SectionTitle(tr("Target terdekat"))
            Spacer(Modifier.height(8.dp))
            if (goal == null) {
                GlassCard(Modifier.fillMaxWidth().testTag("home_goal_empty")) {
                    EmptyState(
                        icon = "🎯", title = tr("Belum ada target impian"),
                        subtitle = tr("Contoh: dana darurat, DP rumah, atau liburan berdua."),
                        actionLabel = tr("Buat target"), onAction = { onOpen(CoupleDest.PLAN, 0) }
                    )
                }
            } else {
                GoalSummaryCard(goal, Modifier.testTag("home_goal")) { onOpen(CoupleDest.PLAN, 0) }
            }
        }
        item {
            SectionTitle(tr("Belanja")) {
                TextButton(onClick = { onOpen(CoupleDest.PLAN, 1) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text(tr("Buka daftar"), color = Sky, fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard(Modifier.fillMaxWidth().testTag("home_groceries"), onClick = { onOpen(CoupleDest.PLAN, 1) }) {
                if (open.isEmpty()) {
                    Text(
                        if (groceries.isEmpty()) tr("Daftar belanja masih kosong") else tr("Semua barang sudah dibeli"),
                        color = appTextDim(), fontSize = AppType.body
                    )
                } else {
                    Text(tr("{0} barang belum dibeli", open.size), color = Ink, fontSize = AppType.body, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        open.take(3).joinToString(", ") { it.item } + if (open.size > 3) "…" else "",
                        color = appTextDim(), fontSize = AppType.label, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        item {
            SectionTitle(tr("Transaksi terbaru")) {
                if (recent.isNotEmpty()) TextButton(onClick = { onOpen(CoupleDest.MONEY, 0) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text(tr("Lihat semua"), color = Sky, fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (recent.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth().testTag("home_tx_empty")) {
                    EmptyState(
                        icon = "👛", title = tr("Belum ada transaksi bersama"),
                        subtitle = tr("Catat belanja atau tagihan rumah agar kalian berdua bisa melihatnya."),
                        actionLabel = tr("Catat transaksi"), onAction = onAddTx
                    )
                }
            } else {
                GlassCard(Modifier.fillMaxWidth().testTag("home_recent")) {
                    recent.forEachIndexed { i, tx ->
                        if (i > 0) Spacer(Modifier.height(10.dp))
                        MiniTxRow(tx, ids)
                    }
                }
            }
        }
    }
}

/** Pemasukan kiri, pengeluaran kanan; ditumpuk bila huruf sangat besar supaya angka tidak terpotong. */
@Composable
internal fun IncomeExpenseRow(income: Double, expense: Double) {
    val big = LocalDensity.current.fontScale > 1.3f
    @Composable fun Cell(label: String, value: Double, color: Color, end: Boolean, modifier: Modifier) {
        Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
            Text(label, color = appTextDim(), fontSize = AppType.caption)
            Text(value.idr(), color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold, style = TabularNumber, maxLines = 1)
        }
    }
    if (big) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Cell(tr("Pemasukan"), income, appIncomeColor(), false, Modifier.fillMaxWidth())
        Cell(tr("Pengeluaran"), expense, appExpenseColor(), false, Modifier.fillMaxWidth())
    } else Row(Modifier.fillMaxWidth()) {
        Cell(tr("Pemasukan"), income, appIncomeColor(), false, Modifier.weight(1f))
        Cell(tr("Pengeluaran"), expense, appExpenseColor(), true, Modifier.weight(1f))
    }
}

@Composable
private fun MiniTxRow(tx: SharedTransaction, ids: CoupleIdentities) {
    val isExpense = tx.type == "EXPENSE"
    val who = ids.name(tx.paidByUid, tx.paidByName)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PartnerAvatar(who, ids.slot(tx.paidByUid), 32.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(tx.title, color = Ink, fontSize = AppType.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (ids.isMe(tx.paidByUid)) tr("Oleh kamu") else tr("Oleh {0}", who.ifBlank { tr("Pasangan") }),
                color = Dim, fontSize = AppType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            (if (isExpense) "- " else "+ ") + tx.amount.idr(),
            color = if (isExpense) appExpenseColor() else appIncomeColor(),
            fontSize = AppType.body, fontWeight = FontWeight.Bold, style = TabularNumber, maxLines = 1, textAlign = TextAlign.End
        )
    }
}

/** Dua anggota ruang: avatar bertumpuk, nama, peran, dan status. */
@Composable
internal fun PairedHeader(space: CoupleSpace, ids: CoupleIdentities, onRename: (() -> Unit)? = null) {
    val big = LocalDensity.current.fontScale > 1.5f
    GlassCard(Modifier.fillMaxWidth().testTag("card_paired")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(50.dp).height(32.dp)) {
                PartnerAvatar(space.partner1Name, 1, 32.dp)
                PartnerAvatar(space.partner2Name.orEmpty(), 2, 32.dp, Modifier.offset(x = 20.dp).border(2.dp, com.example.moneymanager.DialogSurface, CircleShape))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(space.coupleName, color = Ink, fontSize = AppType.sectionTitle, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val p2 = space.partner2Name.orEmpty()
                val meSlot = ids.mySlot
                Text(
                    (if (meSlot == 1) tr("{0} (kamu)", space.partner1Name) else space.partner1Name) + " · " +
                        (if (meSlot == 2) tr("{0} (kamu)", p2) else p2),
                    color = Dim, fontSize = AppType.label, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            onRename?.let { IconButton(onClick = it, modifier = Modifier.size(48.dp).testTag("btn_rename_couple")) { Icon(Icons.Default.Edit, contentDescription = tr("Ubah nama ruang"), tint = appTextDim(), modifier = Modifier.size(18.dp)) } }
            if (!big) StatusBadge(tr("Terhubung"), appIncomeColor())
        }
        if (big) StatusBadge(tr("Terhubung"), appIncomeColor(), Modifier.padding(top = 8.dp))
    }
}

/** Ringkasan satu target dengan progres beranimasi; warna progres: hijau tercapai, kuning lewat tenggat, aksen sisanya. */
@Composable
internal fun GoalSummaryCard(goal: FamilyGoal, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val progress = goalProgress(goal)
    val animated by animateFloatAsState(progress, tween(600), label = "goalProgress")
    val done = progress >= 1f && goal.targetAmount > 0
    val daysLeft = goalDaysLeft(goal.targetDateMillis, System.currentTimeMillis())
    val overdue = !done && daysLeft != null && daysLeft < 0
    val color = when { done -> appIncomeColor(); overdue -> Warn; else -> Sky }
    GlassCard(modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(goal.title, color = Ink, fontSize = AppType.sectionTitle, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            StatusBadge(if (done) tr("Tercapai") else "${(progress * 100).toInt()}%", color)
        }
        Spacer(Modifier.height(10.dp))
        val pct = (progress * 100).toInt()
        LinearProgressIndicator(
            progress = { animated },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                .semantics { contentDescription = tr("Progres {0} persen", pct) },
            color = if (color == Sky) Ink else color, trackColor = appTrackColor(), drawStopIndicator = {}
        )
        Spacer(Modifier.height(8.dp))
        Text(
            tr("{0} dari {1}", goal.currentAmount.idr(), goal.targetAmount.idr()),
            color = appTextDim(), fontSize = AppType.label, style = TabularNumber
        )
    }
}

/** Ubah nama ruang pasangan (maks. 60 karakter, tidak boleh kosong). */
@Composable
internal fun RenameCoupleDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    val clean = name.replace(Regex("\\s+"), " ").trim()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.example.moneymanager.DialogSurface,
        title = { Text(tr("Ubah nama ruang"), color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                label = { Text(tr("Nama ruang")) }, colors = com.example.moneymanager.appFieldColors(), shape = com.example.moneymanager.AppFieldShape,
                modifier = Modifier.fillMaxWidth().testTag("input_couple_name")
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onSave(clean) }, enabled = clean.isNotEmpty() && clean != current, modifier = Modifier.testTag("btn_save_couple_name")) { Text(tr("Simpan")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("Batal")) } }
    )
}
