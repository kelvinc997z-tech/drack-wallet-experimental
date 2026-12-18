package com.example.moneymanager

import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.report.PdfReportGenerator
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun Title(t: String) = Text(
    t, color = appTextPrimary(), fontSize = 17.sp, fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(start = 4.dp, top = 8.dp)
)

@Composable
fun MonthNav(s: UiState, vm: MainViewModel, compact: Boolean = false) {
    val label = s.month.month.getDisplayName(TextStyle.FULL, I18n.locale)
        .replaceFirstChar { it.uppercase() } + " " + s.month.year
    val isFuture = s.offset > 0
    val isPast = s.offset < 0

    Row(
        Modifier.fillMaxWidth().themeScrim(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (compact) MonthArrow("‹", tr("Bulan sebelumnya")) { vm.shift(-1) } else GlassIconButton("‹", desc = tr("Bulan sebelumnya")) { vm.shift(-1) }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clickable { if (s.offset != 0) vm.resetToCurrentMonth() }
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val calm = rememberReduceMotion()
                androidx.compose.animation.AnimatedContent(
                    targetState = label to s.offset,
                    transitionSpec = {
                        val dir = if (targetState.second >= initialState.second) 1 else -1
                        val k = AppPrefs.animScale
                        if (calm) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                        else (androidx.compose.animation.slideInHorizontally(tween((220 * k).toInt(), easing = EaseOutEntrance)) { it / 3 * dir } + androidx.compose.animation.fadeIn(tween((180 * k).toInt())))
                            .togetherWith(androidx.compose.animation.slideOutHorizontally(tween((140 * k).toInt(), easing = EaseInOutMove)) { -it / 3 * dir } + androidx.compose.animation.fadeOut(tween((100 * k).toInt())))
                    },
                    label = "monthLabel"
                ) { (text, _) ->
                    Text(text, color = appTextPrimary(), fontWeight = FontWeight.SemiBold, fontSize = if (compact) 14.sp else 16.sp)
                }
                if (isFuture) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Sky.copy(alpha = 0.25f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(tr("Mendatang"), color = Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (isPast) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(appControlFill())
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(tr("Riwayat"), color = appTextDim(), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (s.offset != 0) {
                Text(tr("Ketuk untuk kembali ke bulan ini"), color = Sky, fontSize = 11.sp)
            }
        }
        if (compact) MonthArrow("›", tr("Bulan berikutnya")) { vm.shift(1) } else GlassIconButton("›", desc = tr("Bulan berikutnya")) { vm.shift(1) }
    }
}

@Composable
private fun MonthArrow(glyph: String, desc: String, onClick: () -> Unit) {
    // Ringkas: lingkaran 28dp di dalam area sentuh 48dp
    Box(Modifier.size(48.dp).clickable(onClick = onClick).semantics { contentDescription = desc; role = Role.Button }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(26.dp).glassSurface(CircleShape), contentAlignment = Alignment.Center) { Text(glyph, color = appTextPrimary(), fontSize = 16.sp) }
    }
}

@Composable
fun TxRow(t: TxEntity, accountName: String? = null, route: Pair<String, String>? = null, onEdit: (() -> Unit)? = null, showDate: Boolean = true, onDelete: () -> Unit) {
    // key(t.id): state animasi Liquid Delete melekat pada transaksi, bukan pada posisi baris.
    // Tanpa ini, setelah satu baris terhapus, baris berikutnya mewarisi state "terhapus" dan ikut hilang.
    key(t.id) {
        TxRowContent(t = t, accountName = accountName, route = route, onEdit = onEdit, showDate = showDate, onDelete = onDelete)
    }
}

@Composable
private fun TxRowContent(t: TxEntity, accountName: String?, route: Pair<String, String>?, onEdit: (() -> Unit)?, showDate: Boolean, onDelete: () -> Unit) {
    var isDeleting by remember { mutableStateOf(false) }
    val c = categoryOf(t.categoryId)
    val out = t.type == TxType.OUT
    val isDark = LocalIsDark.current
    val lux = true // satu tata letak baris transaksi untuk semua tema

    LiquidDeleteContainer(
        isDeleting = isDeleting,
        onDeleted = onDelete
    ) {
      // Geser ke kiri untuk menghapus → efek Liquid Delete; geser ke kanan untuk mengubah
      SwipeToDeleteRow(
          onDeleteRequest = { isDeleting = true },
          enabled = !isDeleting,
          label = tr("Hapus"),
          onEditRequest = onEdit,
          modifier = Modifier.testTag("tx_row_${t.id}")
      ) {
        if (route != null) {
            // Transfer antar rekening: Transfer / asal → tujuan di kiri, jumlah / jam di kanan
            val title = t.note.takeIf { it.isNotBlank() && it != tr("Transfer keluar") && it != tr("Transfer masuk") } ?: tr("Transfer")
            val time = java.time.Instant.ofEpochMilli(t.date).atZone(java.time.ZoneId.systemDefault()).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(appControlFill()), contentAlignment = Alignment.Center) {
                    TxGlyph(TxKind.TRANSFER, appTextPrimary(), 18.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = appTextPrimary(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(route.first + " → " + route.second, color = appTextDim(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(t.amount.rp(), color = appTextPrimary(), fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(time, color = appTextDim(), fontSize = 12.sp)
                }
            }
        } else Row(Modifier.fillMaxWidth().padding(vertical = if (lux) 10.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (lux) 44.dp else 38.dp).clip(CircleShape).background(if (lux) appControlFill() else c.color.copy(alpha = if (isDark) .22f else .15f)), contentAlignment = Alignment.Center) {
                if (c.icon.isNotBlank()) {
                    AppIcon(c.icon, tint = c.color, size = 20.dp)
                } else {
                    Text(c.name.take(1), color = c.color, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.note.ifBlank { c.name }, color = appTextPrimary(), fontSize = if (lux) 16.sp else androidx.compose.ui.unit.TextUnit.Unspecified, fontWeight = if (lux) FontWeight.SemiBold else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (t.isRecurring) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Sky.copy(alpha = 0.2f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            val freqText = when (t.recurringFrequency?.uppercase()) {
                                "DAILY" -> tr("Harian")
                                "WEEKLY" -> tr("Mingguan")
                                "MONTHLY" -> tr("Bulanan")
                                else -> tr("Rutin")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                AppIcon("🔄", tint = Sky, size = 11.dp)
                                Text(freqText, color = Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                if (t.isUnlimitedRecurring) AppIcon("♾", tint = Sky, size = 12.dp)
                            }
                        }
                    }
                }
                val accLabel = if (!accountName.isNullOrBlank()) (if (lux) " · $accountName" else " · 💳 $accountName") else ""
                Text(if (!showDate) "${c.name}$accLabel" else "${c.name}$accLabel · ${t.date.fmtDateShort()}", color = appTextDim(), fontSize = if (lux) 13.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text((if (out) "- " else "+ ") + t.amount.rp(), color = if (out) appExpenseColor() else appIncomeColor(), fontSize = if (lux) 15.sp else androidx.compose.ui.unit.TextUnit.Unspecified, fontWeight = FontWeight.SemiBold)
        }
      }
    }
}

/** Sisi masuk transfer disembunyikan bila sisi keluarnya sudah tampil di daftar yang sama (satu baris per transfer). */
fun mergeTransferRows(list: List<TxEntity>): List<TxEntity> =
    list.filterNot { t -> t.isTransfer && t.transferId != null && t.type == TxType.IN && list.any { o -> o.transferId == t.transferId && o.type == TxType.OUT } }

/** Rute transfer (asal, tujuan) dari kedua sisi di [pool]; null bila transaksi bukan transfer berpasangan atau pasangannya tidak ada. */
fun transferRoute(t: TxEntity, pool: List<TxEntity>, accountName: (Long) -> String?): Pair<String, String>? {
    val id = t.transferId ?: return null
    if (!t.isTransfer) return null
    val other = pool.firstOrNull { it.transferId == id && it.id != t.id } ?: return null
    val (src, dst) = if (t.type == TxType.OUT) t to other else other to t
    return (accountName(src.accountId) ?: "?") to (accountName(dst.accountId) ?: "?")
}

/** Petunjuk kecil di atas daftar transaksi. */
@Composable
fun SwipeDeleteHint(modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon("↙", tint = appTextDim(), size = 12.dp, modifier = Modifier.graphicsLayer { rotationZ = 45f })
        Spacer(Modifier.width(4.dp))
        Text(tr("Geser baris ke kiri atau kanan untuk Ubah dan Hapus"), color = appTextDim(), fontSize = 11.sp)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    s: UiState,
    vm: MainViewModel,
    onNavigateToAuth: () -> Unit = {},
    onNavigateToAddTx: () -> Unit = {},
    /** Buka Catat Transaksi dengan tipe tertentu (0 = Pengeluaran, 1 = Pemasukan). */
    onNavigateToAddTxType: (Int) -> Unit = { onNavigateToAddTx() },
    onNavigateToAnalytics: () -> Unit = {},
    onNavigateToReminders: () -> Unit = {},
    onNavigateToCoupleSpace: () -> Unit = {},
    spacePosition: androidx.compose.runtime.State<Float>? = null,
    /** Buka tab Mutasi (daftar transaksi lengkap). */
    onNavigateToMutasi: () -> Unit = {},
    /** Buka menu Rekening & Kantong. */
    onNavigateToAssets: () -> Unit = {},
    /** Buka layar Utang & Piutang. */
    onNavigateToDebts: () -> Unit = {},
    onOpenManageAccounts: () -> Unit = {},
    onOpenManageCategories: () -> Unit = {},
    onOpenAccountDetail: (AccountEntity, Long) -> Unit = { _, _ -> },
    onManageAccounts: () -> Unit = onOpenManageAccounts,
    onLockApp: () -> Unit = {},
    isDarkMode: Boolean = LocalIsDark.current,
    onToggleTheme: (Boolean) -> Unit = {}
) {
    var hide by remember { mutableStateOf(false) }
    val h: (Long) -> String = { if (hide) "Rp ••••••" else it.rp() }
    val user by vm.user.collectAsState()
    val reminderList by vm.reminders.collectAsState()
    val spendLimit by vm.spendLimit.collectAsState()
    // Aset investasi (Crypto & ETF, harga live) ikut Total Nilai Aset
    val holdings by vm.holdings.collectAsState()
    val market = Holdings.total(holdings, rememberLivePrices(holdings.map { Holdings.priceKey(it) }).quotes)
    var showSetLimitDialog by remember { mutableStateOf(false) }
    val walletCtx = LocalContext.current
    remember { WalletProfile.init(walletCtx); true }
    var showCategoryLimitDialog by remember { mutableStateOf(false) }
    var selectedCategoryForEdit by remember { mutableStateOf<Category?>(null) }
    var selectedSubForEdit by remember { mutableStateOf<String?>(null) }
    var editingTx by remember { mutableStateOf<TxEntity?>(null) }
    val budgetSubs by vm.subcategories.collectAsState()

    editingTx?.let { et -> EditTransactionSheet(tx = et, s = s, vm = vm, onDismiss = { editingTx = null }) }


    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            // Baris atas: Pribadi | Pasangan di kiri; terang/gelap, pengingat, profil di kanan.
            // Nama dompet pindah ke bawah (di atas sapaan) supaya baris ini lega.
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Pribadi | Pasangan: satu ketukan pindah ruang, tanpa baris sendiri
                Box(Modifier.topBarGroup()) {
                    SpaceSwitch(couple = false, onPersonal = {}, onCouple = onNavigateToCoupleSpace, compact = true, transitionPosition = spacePosition)
                }

                Row(
                    Modifier.topBarGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Saklar terang/gelap: ketuk atau geser knobnya (selaras dengan Pengaturan > Tampilan > Mode)
                    FlipKnopDayNight(
                        isDark = isDarkMode,
                        onToggle = onToggleTheme
                    )

                    // Payment Reminder Button
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .glassSurface(CircleShape)
                            .clickable { onNavigateToReminders() }
                            .testTag("btn_top_reminders"),
                        contentAlignment = Alignment.Center
                    ) {
                        AppIcon("🔔", tint = appTextPrimary(), size = 18.dp)
                        // Lencana: jumlah pengingat aktif
                        val activeReminders = reminderList.count { it.isEnabled }
                        if (activeReminders > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(x = (-3).dp, y = 3.dp)
                                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                    .clip(CircleShape).background(Coral).padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(activeReminders.coerceAtMost(9).toString() + if (activeReminders > 9) "+" else "", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                        }
                    }

                    val activeUser = user
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .glassSurface(CircleShape)
                            .then(if (activeUser != null) Modifier.border(1.dp, Mint, CircleShape) else Modifier)
                            // Ketuk: profil. Tekan lama: dompet & rekening (sama dengan nama dompet di bawah)
                            .combinedClickable(onClick = { onNavigateToAuth() }, onLongClick = { onOpenManageAccounts() })
                            .semantics { contentDescription = tr("Profil. Tekan lama untuk dompet & rekening") }
                            .testTag("btn_top_profile"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeUser != null) {
                            Text(
                                text = (activeUser.email?.take(1) ?: "U").uppercase(),
                                color = Mint,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        } else {
                            AppIcon("👤", size = 15.dp)
                        }
                    }
                }
            }
        }
        // Label dompet dan judul besar dihapus: kartu saldo langsung di bawah bilah atas.
        // Ganti dompet: ketuk/tekan lama avatar. Ubah nama dompet: pensil di Profil akun.
        item {
            // Kartu saldo: satu tata letak untuk semua tema (sama dengan Netral). Tema kustom hanya mengganti warna,
            // sama persis dengan kartu Total nilai aset di layar Aset.
            val isSurplus = s.income >= s.expense
            val cashflowDiff = s.income - s.expense
            val custom = ThemeState.theme
            val heroFill = custom?.hero ?: Fresh.Hero
            val heroInk = if (custom == null) Fresh.HeroText else if (heroFill.luminance() > 0.179f) Color.Black else Color.White
            val heroDim = if (custom == null) Fresh.HeroTextDim else heroInk.copy(alpha = 0.9f)
            CleanBalanceCard(
                total = s.wealth + market,
                breakdown = if (market > 0) tr("Rekening: {0}  ·  Kantong: {1}  ·  Investasi: {2}", h(s.accountTotal), h(s.pocketAllTime), h(market))
                            else tr("Rekening: {0}  ·  Kantong: {1}", h(s.accountTotal), h(s.pocketAllTime)),
                cashflow = kotlin.math.abs(cashflowDiff),
                isSurplus = isSurplus,
                hidden = hide,
                streak = vm.streak.collectAsState().value,
                onToggleHide = { hide = !hide },
                onExpense = { onNavigateToAddTxType(0) },
                onAnalytics = { onNavigateToAnalytics() },
                fill = heroFill, fg = heroInk, dim = heroDim
            )
        }
        // Pintasan Pengingat, Analisis, Pasangan, dan Utang & Piutang dihapus: semuanya ada di menu kartu tab bawah
        // Pengaturan → Pita harga pasar
        if (AppPrefs.tickerOn) item(key = "home_ticker") { HomeMarketTicker(vm) }
        item {
            // Ringkasan bulan: navigasi bulan + pemasukan & pengeluaran dalam satu kartu
            GlassCard(Modifier.fillMaxWidth().testTag("home_month_summary"), contentPadding = 6.dp) {
                MonthNav(s, vm, compact = true)
                // Dua ubin statistik (pemasukan, pengeluaran) di semua tema; tema kustom hanya mengganti warna ubin
                val ct = ThemeState.theme
                val tileInk = ct?.ink ?: Fresh.HeroInk
                val tileDim = ct?.ink?.copy(alpha = 0.7f) ?: Fresh.HeroDim
                Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 0.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FreshStatTile(Modifier.weight(1f), tr("Pemasukan"), ct?.ink?.copy(alpha = 0.10f) ?: Fresh.TileA, Ph.ArrowDownLeft, dim = tileDim) {
                        AnimatedRp(s.income, hide, tileInk, 15.sp, FontWeight.Medium, prefix = "+ ", once = "home_income")
                    }
                    FreshStatTile(Modifier.weight(1f), tr("Pengeluaran"), ct?.ink?.copy(alpha = 0.10f) ?: Fresh.TileC, Ph.ArrowUpRight, dim = tileDim) {
                        AnimatedRp(s.expense, hide, tileInk, 15.sp, FontWeight.Medium, prefix = "- ", once = "home_expense", upIsGood = false)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(tr("Transaksi Terbaru"), modifier = Modifier.weight(1f), scrim = false)
                // Tautan teks dengan target sentuh 48dp (semua tema)
                Text(tr("Rekening"), color = appTextDim(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onNavigateToAssets() }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 14.dp).testTag("btn_home_to_assets"))
            }
        }
        item {
                // Transaksi terbaru (Liquid Delete); daftar lengkap ada di tab Mutasi
                GlassCard(Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (s.recent.isEmpty()) {
                        EmptyState(icon = "🧾", title = tr("Belum ada transaksi di bulan ini"))
                    }
                    val txPool = s.recent + s.monthTx
                    val nameOf: (Long) -> String? = { id -> s.accounts.firstOrNull { it.first.id == id }?.first?.name ?: s.archivedAccounts.firstOrNull { it.first.id == id }?.first?.name }
                    mergeTransferRows(s.recent).forEachIndexed { i, t ->
                        val accName = nameOf(t.accountId)
                        key(t.id) {
                            Box(Modifier.entrance(i)) {
                                TxRow(t = t, accountName = accName, route = transferRoute(t, txPool, nameOf), onEdit = { editingTx = t }) { vm.deleteTx(t) }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Hairline.copy(alpha = 0.05f))
                            .clickable { onNavigateToMutasi() }
                            .padding(vertical = 12.dp)
                            .testTag("btn_see_all_tx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr("Lihat semua di Mutasi ›"), color = appTextPrimary(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                }
        }
        item {
            // Spend Limit Card (Batas Pengeluaran Bulanan)
            val currentLimit = spendLimit
            val hasLimit = currentLimit != null && currentLimit.monthlyLimit > 0
            val limitAmount = currentLimit?.monthlyLimit ?: 0L
            val isOverLimit = hasLimit && s.expense > limitAmount
            val isNearLimit = hasLimit && !isOverLimit && (s.expense >= limitAmount * 0.85f)
            val percentUsed = if (hasLimit) ((s.expense.toFloat() / limitAmount) * 100).toInt() else 0
            val progress = if (hasLimit) (s.expense.toFloat() / limitAmount).coerceIn(0f, 1f) else 0f
            val remainingBudget = if (hasLimit) (limitAmount - s.expense).coerceAtLeast(0) else 0L

            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isOverLimit) Coral.copy(alpha = 0.7f)
                        else if (isNearLimit) Warn.copy(alpha = 0.6f)
                        else if (hasLimit) Sky.copy(alpha = 0.35f)
                        else appCardBorder(),
                        RoundedCornerShape(20.dp)
                    )
                    .testTag("spend_limit_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isOverLimit) Coral.copy(alpha = 0.2f)
                                    else if (isNearLimit) Warn.copy(alpha = 0.2f)
                                    else Sky.copy(alpha = 0.2f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIcon(if (isOverLimit) "⚠" else if (isNearLimit) "⚡" else "🛡", tint = if (isOverLimit) Coral else if (isNearLimit) Warn else Sky, size = 18.dp)
                        }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(tr("Batas Pengeluaran"), color = appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                if (hasLimit) {
                                    val badgeColor = if (isOverLimit) Coral else if (isNearLimit) Warn else Mint
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(badgeColor.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text("$percentUsed% terpakai", color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Text(
                                text = if (hasLimit) {
                                    if (isOverLimit) tr("Pengeluaran melampaui batas anggaran!")
                                    else if (isNearLimit) tr("Mendekati batas anggaran bulanan")
                                    else tr("Batas bulanan: {0}", limitAmount.rp())
                                } else tr("Kendalikan pengeluaran dengan limit bulanan"),
                                color = if (isOverLimit) Coral else appTextDim(),
                                fontSize = 11.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Sky.copy(alpha = 0.15f))
                            .border(1.dp, Sky.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable { showSetLimitDialog = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("btn_set_spend_limit"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (hasLimit) tr("Ubah ›") else tr("+ Atur Limit"), color = Sky, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (hasLimit) {
                    Spacer(Modifier.height(12.dp))
                    val reduceMo = rememberReduceMotion()
                    var armed by remember { mutableStateOf(reduceMo) }
                    LaunchedEffect(Unit) { armed = true }
                    val shownProgress by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (armed) progress else 0f,
                        animationSpec = androidx.compose.animation.core.tween((600 * AppPrefs.animScale).toInt(), easing = EaseOutEntrance),
                        label = "limitProgress"
                    )
                    LinearProgressIndicator(
                        progress = { shownProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(3.5.dp)),
                        color = if (isOverLimit) Coral else if (isNearLimit) Warn else appTextPrimary(),
                        trackColor = appTrackColor()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(tr("Pengeluaran Bulan Ini"), color = appTextDim(), fontSize = 11.sp)
                            Text(h(s.expense), color = if (isOverLimit) Coral else appTextPrimary(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (isOverLimit) tr("Melebihi Limit") else tr("Sisa Anggaran"), color = appTextDim(), fontSize = 11.sp)
                            Text(
                                text = if (isOverLimit) "+ ${(s.expense - limitAmount).rp()}" else h(remainingBudget),
                                color = if (isOverLimit) Coral else Mint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Visual Progress Bars per Category in the Budget Section
                val allLimits by vm.allSpendLimits.collectAsState()
                val categoryBreakdown = remember(s.monthTx, limitAmount, allLimits, budgetSubs) {
                    vm.getCategoryBudgetBreakdown(s.monthTx, limitAmount, allLimits, budgetSubs)
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = appDivider(), thickness = 1.dp)
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("Pengeluaran per Kategori"),
                            color = appTextPrimary(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (categoryBreakdown.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Sky.copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = tr("{0} kategori", categoryBreakdown.count { it.subcategory == null }),
                                    color = Sky,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = tr("+ Atur Kategori"),
                        color = Sky,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable { showCategoryLimitDialog = true }
                            .padding(vertical = 2.dp)
                            .testTag("btn_add_category_limit")
                    )
                }

                if (categoryBreakdown.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (hasLimit) tr("Belum ada pengeluaran di bulan ini. Ketuk '+ Atur Kategori' untuk membatasi anggaran tiap kategori.")
                               else tr("Belum ada pengeluaran tercatat di bulan ini."),
                        color = appTextDim(),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categoryBreakdown.forEach { item ->
                            CategoryBudgetProgressRow(
                                item = item,
                                hideBalance = hide,
                                onEditLimit = {
                                    selectedCategoryForEdit = item.category
                                    selectedSubForEdit = item.subcategory?.id
                                    showCategoryLimitDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }

        // Langganan & Tagihan Rutin Otomatis (Room Database)
        item {
            val recurringList by vm.recurringTransactions.collectAsState()
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recurring_transactions_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Sky.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIcon("🔄", size = 18.dp)
                        }
                        Column {
                            Text(tr("Tagihan Rutin Otomatis"), color = appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .padding(vertical = 3.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                                    .background(if (recurringList.isNotEmpty()) Mint.copy(alpha = 0.2f) else appControlFill())
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${recurringList.size} aktif",
                                    color = if (recurringList.isNotEmpty()) appIncomeColor() else Dim,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                text = tr("Otomatis mencatat pengeluaran berkala (Harian, Mingguan, Bulanan) saat jatuh tempo"),
                                color = appTextDim(),
                                fontSize = 11.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .background(Sky.copy(alpha = 0.15f))
                            .border(1.dp, Sky.copy(alpha = 0.4f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .clickable { vm.triggerRecurringCheck() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("btn_process_recurring_now"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AppIcon("🔄", tint = Sky, size = 14.dp)
                            Text(tr("Proses"), color = Sky, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                if (recurringList.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = tr("Belum ada tagihan rutin. Anda dapat mengaktifkan pengulangan saat menambahkan transaksi."),
                        color = appTextDim(),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recurringList.forEach { item ->
                            val c = categoryOf(item.categoryId)
                            val freqText = when (item.recurringFrequency?.uppercase()) {
                                "DAILY" -> tr("Harian")
                                "WEEKLY" -> tr("Mingguan")
                                "MONTHLY" -> tr("Bulanan")
                                else -> tr("Rutin")
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    .background(Hairline.copy(alpha = 0.04f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(c.color.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(c.name.take(1), color = c.color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(item.note.ifBlank { c.name }, color = appTextPrimary(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Box(
                                            modifier = Modifier
                                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                                .background(Sky.copy(alpha = 0.2f))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(freqText, color = Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    val nextDateStr = item.nextRecurringDate?.fmtDate() ?: "-"
                                    Text(tr("Jatuh tempo berikutnya: {0}", nextDateStr), color = appTextDim(), fontSize = 11.sp)
                                }
                                Text("- " + item.amount.rp(), color = appExpenseColor(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Berhenti",
                                    color = appTextDim(),
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clickable { vm.stopRecurring(item) }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

    }

    if (showSetLimitDialog) {
        val currentLimit = spendLimit?.monthlyLimit ?: 0L
        var limitInput by remember { mutableStateOf(if (currentLimit > 0) currentLimit.toString() else "") }
        val limitParsed = limitInput.toLongOrNull() ?: 0L

        AlertDialog(
            onDismissRequest = { showSetLimitDialog = false },
            containerColor = DialogSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppIcon("🛡️", size = 21.dp)
                    Text(tr("Atur Batas Pengeluaran"), color = appTextPrimary(), fontSize = AppType.dialogTitle, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("Tentukan batas maksimal total pengeluaran per bulan. Anda akan diperingatkan saat input transaksi mendekati atau melebihi limit."),
                        color = appTextDim(),
                        fontSize = 12.sp
                    )

                    Text(
                        text = limitParsed.rp(),
                        color = if (limitParsed > 0) Sky else (appTextMuted()),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = limitInput,
                        onValueChange = { input -> limitInput = input.filter { it.isDigit() }.take(12) },
                        placeholder = { Text(tr("Contoh: 3000000"), color = appTextDim()) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("spend_limit_input"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        leadingIcon = {
                            Text("Rp", color = Sky, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                        },
                        colors = appFieldColors(),
                        shape = AppFieldShape
                    )

                    // Quick buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val presets = listOf(1_000_000L to "1 Jt", 3_000_000L to "3 Jt", 5_000_000L to "5 Jt", 10_000_000L to "10 Jt")
                        presets.forEach { (amt, label) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(appSubtleFill())
                                    .clickable { limitInput = amt.toString() }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.setSpendLimit(limitParsed)
                        showSetLimitDialog = false
                    },
                    enabled = limitParsed > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = Sky, contentColor = OnSky),
                    shape = AppButtonShape,
                    modifier = Modifier.testTag("btn_save_spend_limit")
                ) {
                    Text(tr("Simpan Limit"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (currentLimit > 0) {
                        TextButton(
                            onClick = {
                                vm.removeSpendLimit()
                                showSetLimitDialog = false
                            }
                        ) {
                            Text(tr("Hapus Limit"), color = appExpenseColor())
                        }
                    }
                    TextButton(onClick = { showSetLimitDialog = false }) {
                        Text(tr("Batal"), color = appTextDim())
                    }
                }
            }
        )
    }

    if (showCategoryLimitDialog) {
        var selectedCat by remember {
            mutableStateOf(selectedCategoryForEdit ?: CATEGORIES.firstOrNull { it.income.not() } ?: CATEGORIES.first())
        }
        // null = batas untuk seluruh kategori; selain itu ID subkategori (disimpan di SpendLimitEntity.categoryId)
        var selectedSubId by remember { mutableStateOf(selectedSubForEdit) }
        val catSubs = budgetSubs.filter { it.parentCategoryId == selectedCat.id }
        val selectedSub = catSubs.firstOrNull { it.id == selectedSubId }
        val targetId = selectedSub?.id ?: selectedCat.id
        val targetName = selectedSub?.let { "${selectedCat.name} › ${it.name}" } ?: selectedCat.name
        val allLimits by vm.allSpendLimits.collectAsState()
        val existingLimit = remember(targetId, allLimits) {
            allLimits.firstOrNull { it.categoryId == targetId }?.monthlyLimit ?: 0L
        }
        val closeLimitDialog = {
            showCategoryLimitDialog = false
            selectedCategoryForEdit = null
            selectedSubForEdit = null
        }
        var limitInput by remember(targetId, existingLimit) {
            mutableStateOf(if (existingLimit > 0) existingLimit.toString() else "")
        }
        val limitParsed = limitInput.toLongOrNull() ?: 0L

        AlertDialog(
            onDismissRequest = closeLimitDialog,
            containerColor = DialogSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppIcon("📊", size = 21.dp)
                    Text(tr("Batas Anggaran Kategori"), color = appTextPrimary(), fontSize = AppType.dialogTitle, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("Pilih kategori (atau salah satu subkategorinya) lalu tentukan batas maksimal pengeluaran bulanannya."),
                        color = appTextDim(),
                        fontSize = 12.sp
                    )

                    val expenseCategories = remember { CATEGORIES.filter { !it.income } }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        expenseCategories.forEach { c ->
                            val isSel = c.id == selectedCat.id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) c.color.copy(alpha = 0.25f) else (appSubtleFill()))
                                    .border(
                                        1.dp,
                                        if (isSel) c.color else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { if (c.id != selectedCat.id) { selectedCat = c; selectedSubId = null } }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = c.name,
                                    color = if (isSel) (if (isDarkMode) Color.White else c.color) else appTextDim(),
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    if (catSubs.isNotEmpty()) {
                        Text(tr("Berlaku untuk"), color = appTextDim(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("category_limit_sub_chips"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val chipBg = appSubtleFill()
                            val allSel = selectedSubId == null
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (allSel) selectedCat.color.copy(alpha = 0.25f) else chipBg)
                                    .border(1.dp, if (allSel) selectedCat.color else Color.Transparent, RoundedCornerShape(8.dp))
                                    .clickable { selectedSubId = null }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectedCat.icon.isNotBlank()) {
                                    AppIcon(selectedCat.icon, tint = selectedCat.color, size = 13.dp)
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    tr("Semua {0}", selectedCat.name),
                                    color = if (allSel) appTextPrimary() else appTextDim(),
                                    fontSize = 11.sp,
                                    fontWeight = if (allSel) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                            catSubs.forEach { sub ->
                                val isSel = sub.id == selectedSubId
                                val hasLimit = allLimits.any { it.categoryId == sub.id && it.monthlyLimit > 0 }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) selectedCat.color.copy(alpha = 0.25f) else chipBg)
                                        .border(1.dp, if (isSel) selectedCat.color else Color.Transparent, RoundedCornerShape(8.dp))
                                        .clickable { selectedSubId = sub.id }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIcon(sub.displayIcon, tint = selectedCat.color, size = 13.dp)
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        sub.name + if (hasLimit) " •" else "",
                                        color = if (isSel) appTextPrimary() else appTextDim(),
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                        if (selectedSub != null) {
                            Text(
                                tr("Dihitung dari transaksi {0} yang memakai subkategori {1}.", selectedCat.name, selectedSub.name),
                                color = appTextDim(), fontSize = 11.sp
                            )
                        }
                    }

                    Text(
                        text = limitParsed.rp(),
                        color = if (limitParsed > 0) selectedCat.color else (appTextMuted()),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = limitInput,
                        onValueChange = { input -> limitInput = input.filter { it.isDigit() }.take(12) },
                        placeholder = { Text(tr("Contoh: 1500000"), color = appTextDim()) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("category_limit_input"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        leadingIcon = {
                            Text("Rp", color = selectedCat.color, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                        },
                        colors = appFieldColors(selectedCat.color),
                        shape = AppFieldShape
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val presets = listOf(300_000L to tr("{0}rb", 300), 500_000L to tr("{0}rb", 500), 1_000_000L to tr("{0} Jt", 1), 2_000_000L to tr("{0} Jt", 2))
                        presets.forEach { (amt, label) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(appSubtleFill())
                                    .clickable { limitInput = amt.toString() }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.setCategorySpendLimit(targetId, limitParsed)
                        closeLimitDialog()
                    },
                    enabled = limitParsed > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = selectedCat.color, contentColor = OnBright),
                    shape = AppButtonShape,
                    modifier = Modifier.testTag("btn_save_category_limit")
                ) {
                    Text(tr("Simpan Limit {0}", selectedSub?.name ?: selectedCat.name), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (existingLimit > 0) {
                        TextButton(
                            onClick = {
                                vm.removeCategorySpendLimit(targetId)
                                closeLimitDialog()
                            }
                        ) {
                            Text(tr("Hapus"), color = appExpenseColor())
                        }
                    }
                    TextButton(onClick = closeLimitDialog) {
                        Text(tr("Batal"), color = appTextDim())
                    }
                }
            }
        )
    }
}

@Composable
fun CategoryBudgetProgressRow(
    item: MainViewModel.CategoryBudgetProgressItem,
    hideBalance: Boolean,
    onEditLimit: () -> Unit
) {
    val cat = item.category
    val barColor = when {
        item.isOverLimit -> Coral
        item.isNearLimit -> Warn
        else -> cat.color
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Hairline.copy(alpha = 0.04f))
            .border(
                1.dp,
                if (item.isOverLimit) Coral.copy(alpha = 0.5f) else Hairline.copy(alpha = 0.08f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onEditLimit)
            .padding(start = if (item.subcategory != null) 22.dp else 10.dp, top = 10.dp, end = 10.dp, bottom = 10.dp)
            .testTag("budget_category_${item.limitTargetId}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(cat.color.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    val rowIcon = item.displayIcon
                    if (rowIcon.isNotBlank()) {
                        AppIcon(rowIcon, tint = cat.color, size = 15.dp)
                    } else {
                        Text(
                            text = cat.name.take(1),
                            color = cat.color,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = item.displayName,
                            color = appTextPrimary(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.customLimit != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Sky.copy(alpha = 0.18f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(if (item.subcategory != null) tr("Subkategori") else tr("Limit Khusus"), color = Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(
                        text = if (hideBalance) "Rp ••••••"
                        else if (item.customLimit != null) "${item.spent.rp()} / ${item.customLimit.rp()}"
                        else "${item.spent.rp()} (${item.percentFormatted})",
                        color = appTextDim(),
                        fontSize = 11.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(barColor.copy(alpha = 0.18f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (item.isOverLimit) "⚠️ ${item.percentFormatted}"
                           else if (item.isNearLimit) "⚡ ${item.percentFormatted}"
                           else item.percentFormatted,
                    color = barColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(appTrackColor())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = item.progress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(barColor.copy(alpha = 0.8f), barColor)
                        )
                    )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (item.remaining != null) {
                    if (item.isOverLimit) tr("Melebihi limit: + {0}", (item.spent - item.customLimit!!).rp())
                    else tr("Sisa {0}: {1}", if (item.subcategory != null) "subkategori" else "kategori", item.remaining.rp())
                } else {
                    tr("{0} transaksi", item.txCount)
                },
                color = if (item.isOverLimit) Coral else appTextDim(),
                fontSize = 11.sp,
                fontWeight = if (item.isOverLimit) FontWeight.SemiBold else FontWeight.Normal
            )

            Text(
                text = if (item.customLimit != null) tr("Ubah limit ›") else tr("+ Atur limit ›"),
                color = Sky,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun MutasiScreen(s: UiState, vm: MainViewModel) {
    val allDbTxs by vm.allTransactions.collectAsState()
    var editingTx by remember { mutableStateOf<TxEntity?>(null) }
    editingTx?.let { et -> EditTransactionSheet(tx = et, s = s, vm = vm, onDismiss = { editingTx = null }) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var showAllTimeHistory by remember { mutableStateOf(false) }

    val activeTxSource = if (showAllTimeHistory) allDbTxs else s.monthTx
    val filteredTxs = remember(activeTxSource, selectedAccountId) {
        if (selectedAccountId == null) activeTxSource
        else activeTxSource.filter { it.accountId == selectedAccountId }
    }
    val selAcc = s.accounts.firstOrNull { it.first.id == selectedAccountId }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                title = tr("Mutasi Rekening"),
                subtitle = null
            )
        }
        // Chip di bawah judul (bukan di sampingnya) agar judul dan subjudul tidak turun beberapa baris
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppChip(text = tr("Bulan Ini"), selected = !showAllTimeHistory) { showAllTimeHistory = false }
                AppChip(text = tr("Semua Database"), selected = showAllTimeHistory) { showAllTimeHistory = true }
            }
        }
        if (!showAllTimeHistory) {
            item { MonthNav(s, vm) }
        }

        // Account Filter Chips
        item {
            Row(
                Modifier.fillMaxWidth().themeScrim(8.dp, 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val totalCount = activeTxSource.size
                FilterChip(
                    selected = selectedAccountId == null,
                    onClick = { selectedAccountId = null },
                    label = { Text(tr("Semua Rekening ({0})", totalCount)) },
                    colors = appFilterChipColors(),
                    border = appFilterChipBorder(selectedAccountId == null)
                )
                s.accounts.forEach { (a, _) ->
                    val accType = AccountType.from(a.type)
                    val count = activeTxSource.count { it.accountId == a.id }
                    FilterChip(
                        selected = selectedAccountId == a.id,
                        onClick = { selectedAccountId = a.id },
                        label = { Text("${a.name} ($count)") },
                        leadingIcon = { AccountLogo(a, size = 16.dp, tint = if (selectedAccountId == a.id) Sky else Dim) },
                        colors = appFilterChipColors(),
                        border = appFilterChipBorder(selectedAccountId == a.id)
                    )
                }
            }
        }

        // Summary Card for filtered or total
        item {
            // Transfer antar rekening/kantong hanya memindahkan uang: tidak dihitung (sama dengan web ledger.income/expense)
            val totalIn = filteredTxs.filter { it.type == TxType.IN && !it.isTransfer }.sumOf { it.amount }
            val totalOut = filteredTxs.filter { it.type == TxType.OUT && !it.isTransfer }.sumOf { it.amount }

            if (selAcc != null) {
                val accType = AccountType.from(selAcc.first.type)
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AccountLogo(selAcc.first, size = 18.dp)
                                Text(tr("Database: {0}", selAcc.first.name), color = Sky, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(tr("Saldo: {0}", selAcc.second.rp()), color = if (selAcc.second >= 0) Mint else Coral, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(tr("Saldo Awal: {0}", selAcc.first.initialBalance.rp()), color = appTextDim(), fontSize = 11.sp)
                            val totalRecorded = allDbTxs.count { it.accountId == selAcc.first.id }
                            Text(tr("{0} total di DB", totalRecorded), color = Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr("Total Masuk: + {0}", totalIn.rp()), color = appIncomeColor(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(tr("Total Keluar: - {0}", totalOut.rp()), color = appExpenseColor(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassCard(Modifier.weight(1f)) {
                        Text(tr("Total masuk"), color = appTextDim(), fontSize = 12.sp)
                        Text("+ " + totalIn.rp(), color = appIncomeColor(), fontWeight = FontWeight.Bold)
                    }
                    GlassCard(Modifier.weight(1f)) {
                        Text(tr("Total keluar"), color = appTextDim(), fontSize = 12.sp)
                        Text("- " + totalOut.rp(), color = appExpenseColor(), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (filteredTxs.isEmpty()) {
            item {
                EmptyState(
                    icon = "🧾",
                    title = if (selAcc != null) tr("Belum ada transaksi tercatat untuk rekening {0} pada cakupan ini.", selAcc.first.name)
                            else tr("Belum ada transaksi pada cakupan ini.")
                )
            }
        } else {
            item { SwipeDeleteHint() }
        }
        filteredTxs.groupBy { it.date.fmtDate() }.forEach { (date, list) ->
            item { Title(date) }
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    val nameOf: (Long) -> String? = { id -> s.accounts.firstOrNull { it.first.id == id }?.first?.name ?: s.archivedAccounts.firstOrNull { it.first.id == id }?.first?.name }
                    mergeTransferRows(list).forEach { t ->
                        val accName = nameOf(t.accountId)
                        TxRow(t = t, accountName = accName, route = transferRoute(t, s.monthTx + s.recent, nameOf), onEdit = { editingTx = t }, showDate = false) { vm.deleteTx(t) }
                    }
                }
            }
        }
    }
}

/** Kartu pintasan kecil di Beranda. */
@Composable
fun HomeShortcut(
    icon: String,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Hairline.copy(alpha = 0.05f))
            .border(1.dp, Hairline.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
            .pressScale(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) { AppIcon(icon, tint = accent, size = 17.dp) }
        Spacer(Modifier.height(10.dp))
        Text(title, color = appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(subtitle, color = appTextDim(), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
