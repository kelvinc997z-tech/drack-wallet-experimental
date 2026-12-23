package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Beranda tema bawaan: bersih dan lapang.
 * - Judul besar tebal (sapaan).
 * - Satu kartu saldo datar satu warna: label kecil di atas, angka besar di bawah, banyak ruang kosong di tengah.
 * - Satu baris tombol bulat (Catat, Pemasukan, Transfer, Analisis); hanya Catat yang terisi.
 * Tanpa hiasan, garis, atau gradasi. Warna dari skema aktif ([Fresh]).
 */

/** Blok datar tema bawaan: satu warna, sudut membulat, tepi tipis bila skema memakainya. */
@Composable
fun Modifier.freshBlock(shape: Shape, fill: Color, glassAlpha: Float = 0.62f, hero: Boolean = false): Modifier {
    // Efek kaca: blok warna jadi kaca berwarna (isi tembus pandang di atas latar yang dikaburkan).
    // Kartu saldo: kaca berwarna lebih tembus, blur lebih kuat, dengan kilau tipis (bukan blok pekat)
    if (Fresh.GlassOn && fill.alpha > 0f) return if (hero)
        luxGlass(shape, Fresh.heroGlass(fill), blur = 34.dp, sheen = true)
    // Blok warna terang di mode gelap (mis. ubin kuning Mint Mentega) dibuat lebih pekat supaya tidak jadi khaki kusam
    else luxGlass(shape, fill.copy(alpha = fill.alpha * if (ThemeState.isDark && fill.luminance() > 0.5f) 0.9f else glassAlpha))
    val edge = Fresh.BlockBorder
    return this
        .clip(shape)
        .background(fill)
        .then(if (edge.alpha > 0f) Modifier.border(1.dp, edge, shape) else Modifier)
}

/**
 * Blok tema bawaan dengan isi di dalamnya. Dengan efek kaca, kacanya digambar sebagai lapisan terpisah DI BELAKANG isi
 * (bukan membungkus isi): isi di dalam pembungkus kaca tidak ikut terekam untuk blur bilah navigasi bawah, sehingga
 * teks kartu terlihat tajam di balik bilah. Tanpa efek kaca sama dengan [freshBlock] biasa.
 */
@Composable
fun FreshBlockBox(modifier: Modifier, shape: Shape, fill: Color, glassAlpha: Float = 0.62f, hero: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    if (Fresh.GlassOn && fill.alpha > 0f) {
        Box(modifier, propagateMinConstraints = true) {
            Box(Modifier.matchParentSize().freshBlock(shape, fill, glassAlpha, hero))
            content()
        }
    } else Box(modifier.freshBlock(shape, fill, glassAlpha, hero), propagateMinConstraints = true, content = content)
}

/**
 * Kartu saldo Beranda (tema bawaan) dan baris tombol bulat di bawahnya.
 * [breakdown] tidak ditampilkan di kartu supaya kartu tetap lapang; dibacakan pembaca layar.
 */
@Composable
fun CleanBalanceCard(
    total: Long,
    breakdown: String,
    cashflow: Long,
    isSurplus: Boolean,
    hidden: Boolean,
    streak: Streak = Streak(0, 0, false),
    onToggleHide: () -> Unit,
    onExpense: () -> Unit,
    onAnalytics: () -> Unit,
    // Tema kustom hanya mengganti warna kartu; tata letak dan ukuran sama untuk semua tema
    fill: Color = Fresh.Hero,
    fg: Color = Fresh.HeroText,
    dim: Color = Fresh.HeroTextDim
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FreshBlockBox(Modifier.fillMaxWidth().semantics { contentDescription = breakdown }.testTag("okx_balance_hero"), RoundedCornerShape(26.dp), fill, hero = true) {
        // Kartu ringkas: label, angka besar, dan baris bulan ini rapat, tanpa ruang kosong di tengah
        Column(Modifier.padding(start = 22.dp, end = 10.dp, top = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Total nilai aset"), color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                StreakBadge(streak, tint = fg)
                Box(
                    Modifier.minimumInteractiveComponentSize().clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = if (hidden) tr("Tampilkan saldo") else tr("Sembunyikan saldo")) { onToggleHide() }
                        .semantics { contentDescription = if (hidden) tr("Tampilkan saldo") else tr("Sembunyikan saldo") },
                    contentAlignment = Alignment.Center
                ) { Icon(if (hidden) Ph.EyeSlash else Ph.Eye, null, tint = dim, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.height(2.dp))
            Column(Modifier.padding(end = 10.dp)) {
                AnimatedRp(value = total, hide = hidden, color = fg, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.2).sp, once = "home_total", fontFamily = displayFont())
                Spacer(Modifier.height(2.dp))
                AnimatedRp(value = cashflow, hide = false, color = dim, fontSize = 13.sp, fontWeight = FontWeight.Medium, prefix = if (isSurplus) "+ " else "- ", suffix = tr(" bulan ini"), once = "home_cashflow", fontFamily = displayFont())
            }
        }
    }
        // Dua aksi saja: Catat (pemasukan & transfer dipilih di dalamnya) dan Analisis, lebar sama
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillAction(Modifier.weight(1f), tr("Catat"), Ph.Plus, "okx_btn_send", filled = true, onClick = onExpense)
            PillAction(Modifier.weight(1f), tr("Analisis"), Ph.ChartPieSlice, "okx_btn_analytics", onClick = onAnalytics)
        }
    }
}

/** Tombol pil lebar 52dp: ikon + label dalam satu baris. [filled] = aksi utama (tinta penuh). */
@Composable
private fun PillAction(modifier: Modifier, label: String, icon: ImageVector, tag: String, filled: Boolean = false, onClick: () -> Unit) {
    val dark = ThemeState.isDark
    val theme = ThemeState.theme
    val ink = theme?.ink ?: if (dark) Fresh.DarkInk else Fresh.LightInk
    val surface = theme?.card ?: if (dark) Fresh.DarkCard else Fresh.LightSurface
    val bg = if (filled) theme?.cta ?: ink else surface
    val fg = if (filled) theme?.ctaInk ?: (if (dark) Fresh.LightInk else Color.White) else ink
    val edge = theme?.ink?.copy(alpha = 0.12f) ?: if (dark) Color.White.copy(alpha = 0.08f) else Fresh.LightOutline
    val shape = RoundedCornerShape(50)
    Row(
        modifier.height(52.dp).clip(shape).background(bg)
            .then(if (filled) Modifier else Modifier.border(1.dp, edge, shape))
            .pressScale(targetScale = 0.96f, onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * Ubin statistik bulan ini (tema bawaan): blok datar berisi angka dan label kecil dengan ikon.
 * Dipakai berpasangan di ringkasan bulan (Pemasukan, Pengeluaran).
 */
@Composable
fun FreshStatTile(modifier: Modifier, label: String, fill: Color, icon: ImageVector, dim: Color = Fresh.HeroDim, content: @Composable () -> Unit) {
        FreshBlockBox(modifier, RoundedCornerShape(18.dp), fill) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        content()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = dim, modifier = Modifier.size(14.dp))
            Text(label, color = dim, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
    }
}

@Composable
internal fun CleanActionTile(
    modifier: Modifier,
    label: String,
    tag: String,
    filled: Boolean = false,
    onClick: () -> Unit,
    ink: Color = appTextPrimary(),
    icon: @Composable (Color) -> Unit
) {
    val onInk = if (ink.luminance() > 0.5f) Color(0xFF14111F) else Color.White
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(50))
            .background(if (filled) ink else if (ThemeState.theme == null) Hairline.copy(alpha = 0.07f) else ink.copy(alpha = 0.2f))
            .then(if (ThemeState.theme != null && !filled) Modifier.border(1.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(50)) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { icon(if (filled) onInk else ink) }
        Text(label, color = if (filled) onInk else ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Tombol ikon bulat: lingkaran 44dp di area sentuh 48dp, terisi tinta bila [filled]. */
@Composable
fun FreshRoundButton(icon: ImageVector, desc: String, tag: String, filled: Boolean = false, onClick: () -> Unit) {
    val dark = ThemeState.isDark
    val theme = ThemeState.theme
    val ink = theme?.ink ?: if (dark) Fresh.DarkInk else Fresh.LightInk
    val bg = if (filled) theme?.cta ?: ink else theme?.card ?: if (dark) Color.White.copy(alpha = 0.08f) else Fresh.LightSurface
    val fg = if (filled) theme?.ctaInk ?: if (dark) Fresh.LightInk else Color.White else ink
    val border = theme?.ink?.copy(alpha = 0.1f) ?: if (dark) Color.White.copy(alpha = 0.10f) else Fresh.LightOutline
    Box(
        Modifier.minimumInteractiveComponentSize().size(44.dp).clip(CircleShape).background(bg)
            .then(if (filled) Modifier else Modifier.border(1.dp, border, CircleShape))
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc; role = Role.Button }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp)) }
}

/** Judul bagian tebal dengan tombol bulat di kanan. */
@Composable
fun FreshSectionHeader(
    title: String, modifier: Modifier = Modifier,
    /** Bila diisi, judul jadi tombol lipat dengan panah yang berputar; null = judul biasa. */
    expanded: Boolean? = null, onToggle: () -> Unit = {}, toggleTag: String? = null,
    actions: @Composable () -> Unit = {}
) {
    val ink = ThemeState.theme?.ink ?: if (ThemeState.isDark) Fresh.DarkInk else Fresh.LightInk
    Row(modifier.fillMaxWidth().then(if (isPictureTheme()) Modifier.padding(top = 6.dp).themeScrim(v = 0.dp) else Modifier.padding(start = 4.dp, top = 6.dp)), verticalAlignment = Alignment.CenterVertically) {
        if (expanded == null) Text(
            title, color = ink, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
            fontFamily = displayFont(), letterSpacing = (-0.5).sp, modifier = Modifier.weight(1f)
        ) else {
            val turn by androidx.compose.animation.core.animateFloatAsState(if (expanded) 0f else -90f, label = "chevron")
            val state = if (expanded) tr("Terbuka") else tr("Tertutup")
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(onClickLabel = if (expanded) tr("Sembunyikan") else tr("Tampilkan"), onClick = onToggle)
                    .semantics { stateDescription = state }
                    .then(if (toggleTag != null) Modifier.testTag(toggleTag) else Modifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = ink, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont(), letterSpacing = (-0.5).sp)
                Spacer(Modifier.width(6.dp))
                Icon(
                    Ph.CaretDown, contentDescription = null, tint = ink,
                    modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

/** Kartu saldo datar untuk layar Aset: label, angka besar, satu baris rincian redup. */
@Composable
fun FreshHeroCard(
    label: String, amount: String, detail: String?, modifier: Modifier = Modifier, amountTag: String? = null,
    fill: Color = Fresh.Hero, ink: Color = Fresh.HeroText, dim: Color = Fresh.HeroTextDim
) {
    // Ukuran sama dengan kartu saldo Beranda (CleanBalanceCard): sudut 26dp, baris label 48dp, angka langsung di bawahnya
    FreshBlockBox(modifier.fillMaxWidth(), RoundedCornerShape(26.dp), fill, hero = true) {
        Column(Modifier.padding(start = 22.dp, end = 20.dp, top = 4.dp, bottom = 16.dp)) {
            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                Text(label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                amount, color = ink, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont(),
                letterSpacing = (-1.2).sp, maxLines = 1, modifier = if (amountTag != null) Modifier.testTag(amountTag) else Modifier
            )
            if (detail != null) {
                Spacer(Modifier.height(2.dp))
                DetailLine(detail, color = dim, size = 13f, weight = FontWeight.Medium, maxLines = 2)
            }
        }
    }
}

/**
 * Daftar rekening dalam satu wadah membulat: logo kiri, nama + jenis redup, saldo kanan.
 * Tanpa garis pemisah; ketuk baris untuk membuka detail rekening (catat & transfer ada di sana).
 */
@Composable
fun FreshAccountList(accounts: List<Pair<AccountEntity, Long>>, onOpen: (AccountEntity, Long) -> Unit, modifier: Modifier = Modifier) {
    if (accounts.isEmpty()) return
    val dark = ThemeState.isDark
    val theme = ThemeState.theme
    val ink = theme?.ink ?: if (dark) Fresh.DarkInk else Fresh.LightInk
    val dim = theme?.dim ?: if (dark) Fresh.DarkDim else Fresh.LightDim
    val surface = theme?.card ?: if (dark) Fresh.DarkSurface else Fresh.LightSurface
    val iconFill = theme?.ink?.copy(alpha = 0.08f) ?: if (dark) Color.White.copy(alpha = 0.08f) else Fresh.LightControl
    val edge = theme?.ink?.copy(alpha = 0.1f) ?: if (dark) Color.White.copy(alpha = 0.06f) else Fresh.LightOutline
    val shape = RoundedCornerShape(28.dp)
    FreshBlockBox(
        modifier.fillMaxWidth()
            .then(if (Fresh.BlockBorder.alpha > 0f || Fresh.GlassOn) Modifier else Modifier.border(1.dp, edge, shape))
            .testTag("account_stack"),
        shape, surface, glassAlpha = if (dark) 0.55f else 0.58f
    ) {
      Column(Modifier.padding(vertical = 8.dp)) {
        accounts.forEach { (acc, bal) ->
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = tr("Detail rekening")) { onOpen(acc, bal) }
                    .padding(horizontal = 18.dp, vertical = 12.dp).testTag("account_card_${acc.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val brand = BrandLogos.find(acc.icon) != null
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(iconFill),
                    contentAlignment = Alignment.Center
                ) { AccountLogo(acc, size = if (brand) 44.dp else 20.dp, tint = ink) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(acc.name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(tr(AccountType.from(acc.type).title), color = dim, fontSize = 13.sp, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Text(bal.rp(), color = if (bal < 0) appExpenseColor() else ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    }
}
