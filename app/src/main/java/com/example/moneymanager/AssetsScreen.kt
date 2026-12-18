package com.example.moneymanager

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.TextStyle
import java.util.Locale

/**
 * Menu gabungan "Rekening & Kantong".
 * Satu tempat untuk seluruh aset, dengan pemisah di dalamnya:
 * - Rekening: daftar rekening + saldo, rekening diarsipkan, tambah/kelola rekening.
 * - Kantong: tabungan bertarget, setor/tarik, kantong baru (seluruh fungsi layar Kantong lama).
 */
@Composable
fun AssetsScreen(
    s: UiState,
    vm: MainViewModel,
    onMove: (PocketUi, Boolean) -> Unit,
    onNew: () -> Unit,
    onOpenAccountDetail: (AccountEntity, Long) -> Unit,
    onOpenManageAccounts: () -> Unit,
    /** Buka layar catat: (0 = pengeluaran, 2 = transfer, rekening asal). */
    onAddTx: (Int, Long?) -> Unit = { _, _ -> },
    /** Buka DeFi Wallet (dompet kripto non-kustodian). */
    onOpenDefi: () -> Unit = {}
) {
    var segment by rememberSaveable { mutableIntStateOf(0) }
    // Kantong yang ikonnya sedang diganti (ketuk ikon di kartu kantong)
    var iconFor by remember { mutableStateOf<PocketUi?>(null) }
    iconFor?.let { pk ->
        CategoryIconPickerSheet(
            selectedIcon = pk.p.displayIcon,
            onSelectIcon = { vm.setPocketIcon(pk.p.id, it); iconFor = null },
            onDismiss = { iconFor = null }
        )
    }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    // Jenis awal dialog tambah rekening (null = tertutup): BANK dari tab Rekening, INVESTASI dari tab Investasi
    var addType by remember { mutableStateOf<String?>(null) }
    addType?.let { t ->
        AccountDialog(
            existing = null, otherNames = (s.accounts + s.archivedAccounts).map { it.first.name },
            onDismiss = { addType = null },
            onSave = { name, init, type, icon, cr -> vm.addAccount(name, init, type, icon, cr); addType = null },
            onArchiveToggle = {}, onDelete = {}, initialType = t
        )
    }
    // Kartu kredit: ringkasan liabilitas, sisa limit, cicilan bulanan
    val creditCards by vm.creditCards.collectAsState()
    val installments by vm.installments.collectAsState()
    var creditSheet by remember { mutableStateOf<Long?>(null) }
    var creditEdit by remember { mutableStateOf<AccountEntity?>(null) }
    val zone = remember { java.time.ZoneId.systemDefault() }
    val today = remember { java.time.LocalDate.now(zone) }
    val cardUis = s.accounts.filter { AccountType.from(it.first.type) == AccountType.KARTU_KREDIT }
        .map { (a, bal) -> CreditCardUi(a, bal, creditCards.firstOrNull { it.accountId == a.id }) }
    creditSheet?.let { id -> cardUis.firstOrNull { it.account.id == id }?.let { c ->
        CreditCardSheet(
            card = c, installments = installments, today = today, zone = zone,
            onDismiss = { creditSheet = null }, onEdit = { creditEdit = c.account; creditSheet = null },
            onSaveInstallment = { n, m, mo, st -> vm.saveInstallment(c.account.id, n, m, mo, st) },
            onDeleteInstallment = { vm.deleteInstallment(it) }
        )
    } }
    creditEdit?.let { acc ->
        AccountDialog(
            existing = acc, otherNames = (s.accounts + s.archivedAccounts).map { it.first.name }.filter { !it.equals(acc.name, true) },
            onDismiss = { creditEdit = null },
            onSave = { name, init, type, icon, cr -> vm.updateAccount(acc.id, name, init, type, icon, cr); creditEdit = null },
            onArchiveToggle = { vm.setAccountArchived(acc.id, !acc.isArchived); creditEdit = null },
            onDelete = { vm.deleteAccount(acc.id); creditEdit = null },
            existingCard = creditCards.firstOrNull { it.accountId == acc.id }
        )
    }
    // Crypto & ETF: harga live dipakai di header (total aset) dan tab Investasi
    val holdings by vm.holdings.collectAsState()
    val priceKeys = Holdings.assetTickerKeys(holdings, AppPrefs.watchlist)
    val prices = rememberLivePrices(priceKeys)
    val market = Holdings.total(holdings, prices.quotes)
    var holdingSheet by remember { mutableStateOf<HoldingEntity?>(null) }
    var holdingNew by remember { mutableStateOf(false) }
    if (holdingNew || holdingSheet != null) {
        val ex = holdingSheet
        val close = { holdingNew = false; holdingSheet = null }
        HoldingSheet(
            existing = ex, onDismiss = close,
            onSave = { k, sym, n, q, avg -> vm.saveHolding(ex?.id, k, sym, n, q, avg); close() },
            onDelete = { ex?.let { vm.deleteHolding(it.id) }; close() }
        )
    }
    // Rekening jenis Investasi tampil di tab Investasi, sisanya di tab Rekening (total aset tetap sama).
    fun isInvest(a: AccountEntity) = AccountType.from(a.type) == AccountType.INVESTASI
    val (invest, regular) = s.accounts.partition { isInvest(it.first) }
    val (investArc, regularArc) = s.archivedAccounts.partition { isInvest(it.first) }
    val month = s.month.month.getDisplayName(TextStyle.FULL, I18n.locale).replaceFirstChar { it.uppercase() }
    fun sg(v: Long) = (if (v >= 0) "+ " else "- ") + kotlin.math.abs(v).rp()

    val customTheme = ThemeState.theme
    val heroFill = customTheme?.hero ?: Fresh.Hero
    val heroInk = if (customTheme == null) Fresh.HeroText else if (heroFill.luminance() > 0.179f) Color.Black else Color.White
    val heroDim = if (customTheme == null) Fresh.HeroTextDim else heroInk.copy(alpha = 0.9f)

    LazyColumn(
        Modifier.fillMaxSize().testTag("assets_screen"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenHeader(title = tr("Rekening & Kantong")) }

        item {
            val parts = buildList {
                add(tr("Rekening {0}", s.accountTotal.rp()))
                add(tr("Kantong {0}", s.pocketAllTime.rp()))
                if (market > 0) add(tr("Pasar {0}", market.rp()))
            }
            FreshHeroCard(
                tr("Total nilai aset"), (s.wealth + market).rp(), parts.joinToString("  ·  "),
                Modifier.testTag("assets_summary_card"), amountTag = "stack_total",
                fill = heroFill, ink = heroInk, dim = heroDim
            )
        }

        item {
            // Dompet kripto tinggal di sini bersama aset lain; ketuk untuk membuka DeFi Wallet
            val acct by vm.user.collectAsState()
            com.example.moneymanager.defi.DefiAssetCard(uid = acct?.uid, onOpen = onOpenDefi)
        }

        item {
            OkxSegmentedTabs(
                selectedTab = segment,
                onTabSelected = { segment = it },
                tabs = listOf(tr("Rekening ({0})", regular.size), tr("Kantong ({0})", s.pockets.size), tr("Investasi ({0})", invest.size)),
                modifier = Modifier.testTag("assets_segment_tabs")
            )
        }

        if (segment != 1) {
            // ---------------- REKENING / INVESTASI ----------------
            val inv = segment == 2
            // Kartu kredit tampil sebagai kartunya sendiri (dengan limit & cicilan), bukan di tumpukan rekening biasa
            val list = if (inv) invest else regular.filter { AccountType.from(it.first.type) != AccountType.KARTU_KREDIT }
            val arc = if (inv) investArc else regularArc
            val section = if (inv) "investasi" else "rekening"
            val open = section !in AppPrefs.collapsed
            if (inv) {
                item { AssetSubtotal(tr("Total investasi"), list.sumOf { it.second } + market, "📈", tr("Akun investasi {0} + nilai pasar {1}", list.sumOf { it.second }.rp(), market.rp()), Holdings.totalPnl(holdings, prices.quotes)) }
                item(key = "holdings") { HoldingsSection(holdings, prices, priceKeys, onAdd = { if (Pro.allow("Investasi")) holdingNew = true }, onEdit = { holdingSheet = it }, editWatch = true) }
            }
            item {
                FreshSectionHeader(
                    if (inv) tr("Akun investasi") else tr("Rekening kamu"),
                    expanded = open, onToggle = { AppPrefs.setCollapsed(section, open) },
                    toggleTag = "section_toggle_$section"
                ) {
                    if (!inv) {
                        FreshRoundButton(Ph.Package, if (showArchived) tr("Sembunyikan arsip") else tr("Arsip"), "btn_stack_filter", filled = showArchived) { showArchived = !showArchived }
                        FreshRoundButton(Ph.Plus, tr("Tambah rekening"), "btn_stack_add") { addType = "BANK" }
                    }
                }
            }
            if (!inv && cardUis.isNotEmpty()) item(key = "credit_summary") {
              Folding(open) {
                CreditSummarySection(
                    cardUis, installments, today, zone, onOpen = { creditSheet = it.account.id },
                    onRecord = { onAddTx(0, it.account.id) }, onDetail = { onOpenAccountDetail(it.account, it.balance) },
                    onEdit = { creditEdit = it.account }
                )
              }
            }
            if (list.isEmpty() && (inv || cardUis.isEmpty())) {
                item {
                    if (inv) AssetEmptyState("📈", tr("Belum ada akun investasi"), tr("Catat saldo reksa dana, saham, emas, atau kripto Anda."))
                    else AssetEmptyState("🏦", tr("Belum ada rekening aktif"), tr("Tambahkan rekening bank, e-wallet, atau tunai."))
                }
            }
            item(key = "list_$segment") {
                Folding(open) { FreshAccountList(list, onOpenAccountDetail) }
            }
            if (arc.isNotEmpty()) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .themeScrim()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showArchived = !showArchived }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon("📦", tint = appTextDim(), size = 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Diarsipkan ({0})", arc.size), color = appTextDim(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(if (showArchived) tr("Sembunyikan") else tr("Tampilkan"), color = Sky, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (showArchived) {
                    items(arc, key = { "arc_${it.first.id}" }) { (acc, bal) ->
                        Box(Modifier.graphicsLayer { alpha = 0.6f }) {
                            OkxTokenAssetRow(
                                account = acc, balance = bal, totalWealth = s.wealth, index = 0,
                                h = { it.rp() }, onClick = { onOpenAccountDetail(acc, bal) }
                            )
                        }
                    }
                }
            }
            item {
                if (inv) AssetActionButton(text = tr("Tambah Investasi"), icon = "📈", onClick = { addType = "INVESTASI" }, testTag = "btn_add_invest")
                else AssetActionButton(text = tr("Tambah / Kelola Rekening"), icon = "🏦", onClick = onOpenManageAccounts, testTag = "btn_manage_accounts")
            }
        } else {
            // ---------------- KANTONG ----------------
            item { MonthNav(s, vm) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppChip(text = tr("Sampai akhir {0}", month), selected = !s.allTime) { vm.setAllTime(false) }
                    AppChip(text = tr("Total keseluruhan"), selected = s.allTime) { vm.setAllTime(true) }
                }
            }
            item {
                FreshBlockBox(
                    Modifier.fillMaxWidth().testTag("pocket_total_card"), RoundedCornerShape(28.dp), heroFill, hero = true
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(tr("Total semua kantong"), color = heroInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(36.dp))
                        Text(s.pocketTotal.rp(), color = heroInk, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont(), letterSpacing = (-1).sp)
                        Spacer(Modifier.height(2.dp))
                        Text(tr("Gerakan {0}: {1}", month, sg(s.pocketMonthMove)), color = heroDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (s.pockets.isEmpty()) {
                item { AssetEmptyState("🐖", tr("Belum ada kantong"), tr("Buat kantong untuk menabung dengan target, mis. Dana Darurat atau Liburan.")) }
            }
            items(s.pockets, key = { "pk_${it.p.id}" }) { p -> PocketCard(p = p, month = month, sg = ::sg, onMove = onMove, onIcon = { iconFor = it }) }
            item { AssetActionButton(text = tr("Kantong Baru"), icon = "🐖", onClick = onNew, testTag = "btn_new_pocket") }
        }
    }
}

/** Kartu satu kantong: saldo, progres target, gerakan bulan ini, tombol Setor/Tarik. */
@Composable
private fun PocketCard(p: PocketUi, month: String, sg: (Long) -> String, onMove: (PocketUi, Boolean) -> Unit, onIcon: (PocketUi) -> Unit = {}) {
    val color = Color(p.p.color)
    val pct = if (p.p.goal > 0) (p.balance.toFloat() / p.p.goal).coerceIn(0f, 1f) else 0f
    val fill = remember { Animatable(0f) }
    LaunchedEffect(pct) { fill.animateTo(pct, tween(900, easing = FastOutSlowInEasing)) }

    GlassCard(Modifier.fillMaxWidth().testTag("pocket_card_${p.p.id}")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f))
                    .clickable { onIcon(p) }.testTag("pocket_icon_${p.p.id}"),
                contentAlignment = Alignment.Center
            ) {
                AppIcon(p.p.displayIcon, tint = color, size = 20.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.p.name, color = appTextPrimary(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (p.p.goal > 0) tr("Target {0}", p.p.goal.rp()) else tr("Tanpa target"), color = appTextDim(), fontSize = 11.sp)
            }
            if (p.p.goal > 0) {
                Text("${(pct * 100).toInt()}%", color = appTextPrimary(), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(p.balance.rp(), color = appTextPrimary(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (p.p.goal > 0) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Hairline.copy(alpha = 0.08f))) {
                Box(Modifier.fillMaxWidth(fill.value).fillMaxHeight().clip(CircleShape).background(appTextPrimary()))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("$month: ${sg(p.monthMove)}", color = appTextDim(), fontSize = 12.sp)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssetPillButton(tr("Setor"), "↙", Mint, Modifier.weight(1f)) { onMove(p, true) }
            AssetPillButton(tr("Tarik"), "↗", Coral, Modifier.weight(1f)) { onMove(p, false) }
        }
    }
}

@Composable
private fun AssetPillButton(text: String, icon: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(Hairline.copy(alpha = 0.07f))
            .pressScale(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(icon, tint = color, size = 16.dp)
        Spacer(Modifier.width(6.dp))
        Text(text, color = appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AssetActionButton(text: String, icon: String, onClick: () -> Unit, testTag: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(AppButtonHeight)
            .clip(RoundedCornerShape(50))
            .background(appTextPrimary())
            .pressScale(onClick = onClick)
            .testTag(testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val onInk = inverseOnInk()
        AppIcon(icon, tint = onInk, size = 16.dp)
        Spacer(Modifier.width(8.dp))
        Text("+ $text", color = onInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AssetSubtotal(label: String, value: Long, icon: String, detail: String? = null, pnl: Pnl? = null) {
    // Nilai di baris judul, rincian dan untung/rugi di bawahnya selebar kartu (dulu terjepit di kolom sempit dan membungkus tiga baris)
    Column(Modifier.fillMaxWidth().themeScrim().padding(horizontal = 4.dp).testTag("assets_subtotal"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(icon, tint = appTextDim(), size = 16.dp)
            Spacer(Modifier.width(8.dp))
            Text(label, color = appTextDim(), fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(value.rp(), color = appTextPrimary(), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
        if (detail != null) Text(detail, color = appTextDim(), fontSize = 11.sp, modifier = Modifier.padding(start = 24.dp))
        if (pnl != null) PnlLine(tr("Untung/rugi berjalan"), pnl, Modifier.padding(start = 24.dp, top = 2.dp))
    }
}

@Composable
fun AssetEmptyState(icon: String, title: String, subtitle: String) {
    EmptyState(icon = icon, title = title, subtitle = subtitle)
}


/** Isi bagian yang bisa dilipat: membuka/menutup dengan animasi tinggi + pudar. */
@Composable
private fun Folding(open: Boolean, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = open,
        enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
    ) { content() }
}
