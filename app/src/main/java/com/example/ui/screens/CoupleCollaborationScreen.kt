package com.example.ui.screens

import com.example.moneymanager.NavInk
import com.example.moneymanager.AppBottomSheet
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.example.moneymanager.AppTapChip
import com.example.moneymanager.appCardBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage
import com.example.data.model.CoupleTask
import com.example.data.model.CoupleSpace
import com.example.data.model.CoupleWallet
import com.example.data.model.walletNameProblem
import com.example.data.model.FamilyGoal
import com.example.data.model.FinancialHealthReport
import com.example.data.model.GroceryItem
import com.example.data.model.SerumaConstants
import com.example.data.model.SharedTransaction
import com.example.moneymanager.AppBadgeShape
import com.example.moneymanager.SwipeToDeleteRow
import com.example.moneymanager.IconChoiceRow
import com.example.moneymanager.AppIcon
import com.example.moneymanager.BankBlueDeep
import com.example.moneymanager.BankBlueMid
import com.example.moneymanager.AppChip
import com.example.moneymanager.AppFieldShape
import com.example.moneymanager.AppPrimaryButton
import com.example.moneymanager.AppSpace
import com.example.moneymanager.AppTonalButton
import com.example.moneymanager.AppType
import com.example.moneymanager.Coral
import com.example.moneymanager.DialogSurface
import com.example.moneymanager.SheetSurface
import com.example.moneymanager.DialogTitle
import com.example.moneymanager.Dim
import com.example.moneymanager.EmptyState
import com.example.moneymanager.FormLabel
import com.example.moneymanager.GlassCard
import com.example.moneymanager.themeScrim
import com.example.moneymanager.GooseyCenter
import com.example.moneymanager.I18n
import com.example.moneymanager.ImeFirstBack
import com.example.moneymanager.ImeFirstSheetProperties
import com.example.moneymanager.Hairline
import com.example.moneymanager.Ink
import com.example.moneymanager.OnSky
import com.example.moneymanager.SectionTitle
import com.example.moneymanager.Sky
import com.example.moneymanager.StatusBadge
import com.example.moneymanager.Warn
import com.example.moneymanager.appExpenseColor
import com.example.moneymanager.appFieldColors
import com.example.moneymanager.appIncomeColor
import com.example.moneymanager.appTextDim
import com.example.moneymanager.appTextPrimary
import com.example.moneymanager.appTrackColor
import com.example.moneymanager.rp
import com.example.moneymanager.fmtDate
import com.example.moneymanager.LocalIsDark
import com.example.moneymanager.tr

/** Ruang bawah daftar agar isi terakhir tidak tertutup tab bar. */
private val ListPadding = PaddingValues(start = AppSpace.screen, top = 4.dp, end = AppSpace.screen, bottom = AppSpace.bottomBar)

/** Kategori cepat transaksi bersama (disimpan apa adanya, ditampilkan lewat tr()). */
private val EXPENSE_CATEGORIES = listOf("Makanan & Minuman", "Kebutuhan Rumah Tangga", "Tagihan", "Transportasi", "Kesehatan", "Hiburan", "Lainnya")
private val INCOME_CATEGORIES = listOf("Gaji", "Bonus", "Usaha", "Lainnya")

/** Kode patungan lama ("50_50" dst.) ke label yang terbaca; label dari form dipakai apa adanya. */
private fun splitLabel(code: String): String = when (code) {
    "50_50" -> tr("Patungan 50:50")
    "100_PAID_BY_ME", "100_PAID_BY_PARTNER" -> tr("Dibayar penuh satu orang")
    "FAIR_SHARE" -> tr("Proporsional gaji")
    else -> tr(code)
}

/** Saring daftar transaksi: 0 semua, 1 pengeluaran, 2 pemasukan. */
internal fun filterTransactions(txs: List<SharedTransaction>, filter: Int): List<SharedTransaction> = when (filter) {
    1 -> txs.filter { it.type == "EXPENSE" }
    2 -> txs.filter { it.type == "INCOME" }
    else -> txs
}

/** Kelompokkan per bulan (urutan masuk dipertahankan, jadi bulan terbaru dulu bila daftar sudah terurut). */
internal fun groupByMonth(txs: List<SharedTransaction>, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<Pair<java.time.YearMonth, List<SharedTransaction>>> =
    txs.groupBy { java.time.YearMonth.from(java.time.Instant.ofEpochMilli(it.dateMillis).atZone(zone)) }.toList()

private fun monthLabel(ym: java.time.YearMonth): String =
    ym.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.forLanguageTag(I18n.lang.code)))

/** Sisa hari ke tenggat (negatif bila lewat); null bila tanpa tenggat. */
internal fun goalDaysLeft(targetDateMillis: Long?, nowMillis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Int? {
    if (targetDateMillis == null || targetDateMillis <= 0) return null
    val to = java.time.Instant.ofEpochMilli(targetDateMillis).atZone(zone).toLocalDate()
    val from = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return java.time.temporal.ChronoUnit.DAYS.between(from, to).toInt()
}

/** Setoran per bulan agar target tercapai sebelum tenggat (paling sedikit 1 bulan). */
internal fun goalMonthlyNeed(goal: FamilyGoal, daysLeft: Int): Double {
    val months = kotlin.math.ceil(daysLeft / 30.0).toInt().coerceAtLeast(1)
    return (goal.targetAmount - goal.currentAmount).coerceAtLeast(0.0) / months
}

/** Titik ribuan saat mengetik angka ("1250000" tampil "1.250.000"); nilai yang disimpan tetap digit saja. */
internal object ThousandsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val d = text.text
        val n = d.length
        val sb = StringBuilder()
        d.forEachIndexed { i, c -> if (i > 0 && (n - i) % 3 == 0) sb.append('.'); sb.append(c) }
        val tm = IntArray(n + 1) { o -> o + (1 until o).count { (n - it) % 3 == 0 } }
        return TransformedText(AnnotatedString(sb.toString()), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = tm[offset.coerceIn(0, n)]
            override fun transformedToOriginal(offset: Int) = tm.indexOfLast { it <= offset }.coerceAtLeast(0)
        })
    }
}

private fun Double.rupiah(): String = kotlin.math.round(this).toLong().rp()

@Composable
fun CoupleCollaborationScreen(
    coupleSpace: CoupleSpace,
    myUid: String,
    sharedTransactions: List<SharedTransaction>,
    familyGoals: List<FamilyGoal>,
    groceries: List<GroceryItem>,
    financialHealth: FinancialHealthReport,
    onAddSharedTransaction: (title: String, amount: Double, type: String, category: String, wallet: String, splitType: String, notes: String) -> Unit,
    onDeleteSharedTransaction: (String) -> Unit,
    onEditSharedTransaction: (txId: String, title: String, amount: Double, type: String, category: String, wallet: String, splitType: String, notes: String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onAddReaction: (txId: String, emoji: String) -> Unit,
    onRenameCouple: (String) -> Unit = {},
    onAddGoal: (title: String, targetAmount: Double, category: String, targetDateMillis: Long?) -> Unit,
    onEditGoal: (goalId: String, title: String, targetAmount: Double, targetDateMillis: Long?) -> Unit = { _, _, _, _ -> },
    onDeleteGoal: (String) -> Unit = {},
    onDepositGoal: (goalId: String, amount: Double) -> Unit,
    onAddGrocery: (String, Double, String, String) -> Unit,
    onToggleGrocery: (String, Boolean) -> Unit,
    onEditGrocery: (String, Double, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteGrocery: (String) -> Unit,
    onClearBoughtGroceries: (List<String>) -> Unit = {},
    onInvitePartnerClick: () -> Unit,
    onJoinWithCodeClick: () -> Unit = {},
    wallets: List<CoupleWallet> = SerumaConstants.DEFAULT_WALLETS.mapIndexed { i, (n, ic) -> CoupleWallet("w_default_$i", n, ic, i) },
    onSaveWallet: (id: String?, name: String, icon: String, note: String) -> Unit = { _, _, _, _ -> },
    onDeleteWallet: (String) -> Unit = {},
    messages: List<ChatMessage> = emptyList(),
    onSendMessage: (String) -> Unit = {},
    onDeleteMessage: (String) -> Unit = {},
    onChatVisible: (Boolean) -> Unit = {},
    chatKeyCode: String? = "",
    onCreateChatKey: () -> String? = { null },
    onSetChatKey: (String) -> Boolean = { false },
    onSendSticker: (String) -> Unit = {},
    onSendTx: (SharedTransaction) -> Unit = {},
    unreadChat: Int = 0,
    tasks: List<CoupleTask> = emptyList(),
    onSaveTask: (id: String?, title: String, notes: String, assigneeUid: String, dueAt: Long?, remindBeforeMin: Int?) -> Unit = { _, _, _, _, _, _ -> },
    onSetTaskDone: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteTask: (String) -> Unit = {},
    /** Posisi navigasi; layar menampilkan bilah atas sendiri kecuali dipasangi bilah bawah aplikasi ([externalNav]). */
    nav: CoupleNavState = remember { CoupleNavState() },
    externalNav: Boolean = false,
    onSaveAccount: (id: String?, name: String, initialBalance: Long, type: String, icon: String, archived: Boolean) -> Unit = { _, _, _, _, _, _ -> },
    holdings: List<com.example.data.model.CoupleHolding> = emptyList(),
    onSaveHolding: (id: String?, kind: String, symbol: String, name: String, qty: String, avgCost: Long) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteHolding: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showWallets by remember { mutableStateOf(false) }
    val destOrdinal = nav.dest.ordinal
    val moneySub = nav.moneySub
    val planSub = nav.planSub
    SideEffect { nav.unread = unreadChat }
    var showAddTxSheet by remember { mutableStateOf(false) }
    var addTxWallet by remember { mutableStateOf<String?>(null) }
    var showAddGoalSheet by remember { mutableStateOf(false) }
    var depositGoalTarget by remember { mutableStateOf<FamilyGoal?>(null) }
    var editTx by remember { mutableStateOf<SharedTransaction?>(null) }
    var editGoal by remember { mutableStateOf<FamilyGoal?>(null) }
    val dest = nav.dest
    val ids = remember(coupleSpace, myUid) { CoupleIdentities(coupleSpace, myUid) }

    // Hapus ditahan sebentar dengan tombol Urungkan; meninggalkan layar menuntaskannya
    val undo = rememberUndoHost()
    val txs = sharedTransactions.filter { !undo.isHidden("tx:${it.id}") }
    val goals = familyGoals.filter { !undo.isHidden("goal:${it.id}") }
    val items = groceries.filter { !undo.isHidden("gr:${it.id}") }

    // Kantong dan pembagian terakhir dipakai jadi isian awal transaksi baru
    val prefs = remember { context.getSharedPreferences("couple_ui", android.content.Context.MODE_PRIVATE) }
    var lastWallet by remember { mutableStateOf(prefs.getString("last_wallet", null)) }
    var lastSplit by remember { mutableStateOf(prefs.getString("last_split", null)) }
    val rememberChoices = { wallet: String, split: String ->
        lastWallet = wallet
        if (split.isNotBlank()) lastSplit = split
        prefs.edit().putString("last_wallet", wallet).apply { if (split.isNotBlank()) putString("last_split", split) }.apply()
    }
    val deleteTx = { tx: SharedTransaction ->
        undo.delete("tx:${tx.id}", tr("Transaksi \"{0}\" dihapus", tx.title)) { onDeleteSharedTransaction(tx.id) }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val deleteGoal = { goal: FamilyGoal ->
        undo.delete("goal:${goal.id}", tr("Target \"{0}\" dihapus", goal.title)) { onDeleteGoal(goal.id) }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val open = { d: CoupleDest, sub: Int ->
        nav.dest = d
        if (d == CoupleDest.MONEY) nav.moneySub = sub
        if (d == CoupleDest.PLAN) nav.planSub = sub
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!externalNav) CoupleNavBar(selected = dest, onSelect = { nav.dest = it }, badges = mapOf(CoupleDest.TALK to unreadChat), modifier = Modifier.testTag("couple_tabs"))
            when (dest) {
                CoupleDest.MONEY -> CoupleSubNav(moneySubs(), moneySub, { nav.moneySub = it }, "couple_subtabs_money")
                CoupleDest.PLAN -> CoupleSubNav(planSubs(), planSub, { nav.planSub = it }, "couple_subtabs_plan")
                else -> {}
            }

            // Pindah tujuan: pudar silang singkat (ikut pengaturan animasi sistem)
            val contentKey = when (dest) {
                CoupleDest.MONEY -> 10 + moneySub
                CoupleDest.PLAN -> 20 + planSub
                else -> dest.ordinal * 100
            }
            Crossfade(targetState = contentKey, animationSpec = tween(180), modifier = Modifier.weight(1f).fillMaxWidth(), label = "coupleDest") { key ->
                when (key) {
                    0 -> CoupleHome(
                        space = coupleSpace, ids = ids, transactions = txs, goals = goals, groceries = items,
                        onAddTx = { showAddTxSheet = true },
                        onDepositGoal = { depositGoalTarget = it },
                        onOpen = open,
                        onInvite = onInvitePartnerClick,
                        onJoinWithCode = onJoinWithCodeClick,
                        onRename = onRenameCouple,
                        wallets = wallets, holdings = holdings
                    )
                    10 -> SharedTransactionsView(
                        ids = ids,
                        sharedTransactions = txs,
                        onAddTxClick = { showAddTxSheet = true },
                        onManageWallets = { showWallets = true },
                        onEditTx = { editTx = it },
                        onDeleteTx = deleteTx,
                        onAddReaction = onAddReaction
                    )
                    11 -> FinancialHealthView(health = financialHealth)
                    20 -> FamilyGoalsView(
                        goals = goals,
                        onAddGoalClick = { showAddGoalSheet = true },
                        onDepositClick = { depositGoalTarget = it },
                        onEditClick = { editGoal = it },
                        onDeleteClick = deleteGoal
                    )
                    21 -> GroceriesContent(
                        groceries = items,
                        ids = ids,
                        onAddGrocery = onAddGrocery,
                        onToggle = onToggleGrocery,
                        onEdit = onEditGrocery,
                        onDelete = onDeleteGrocery,
                        onClearBought = onClearBoughtGroceries,
                        undo = undo
                    )
                    400 -> CoupleAccountsView(
                        wallets = wallets, transactions = txs,
                        onRecord = { addTxWallet = it; showAddTxSheet = true },
                        onSave = onSaveAccount,
                        onDelete = onDeleteWallet,
                        holdings = holdings, onSaveHolding = onSaveHolding, onDeleteHolding = onDeleteHolding
                    )
                    22 -> CoupleTasksView(tasks = tasks, ids = ids, onSave = onSaveTask, onToggle = onSetTaskDone, onDelete = onDeleteTask)
                    300 -> CoupleChatView(
                        messages = messages, myUid = myUid, paired = coupleSpace.isPaired,
                        onSend = onSendMessage, onDelete = onDeleteMessage, onVisible = onChatVisible,
                        hasKey = chatKeyCode != null, keyCode = chatKeyCode?.takeIf { it.isNotEmpty() },
                        onCreateKey = onCreateChatKey, onSetKey = onSetChatKey, onSendSticker = onSendSticker,
                        transactions = txs, onSendTx = onSendTx
                    )
                }
            }
        }
        UndoBar(undo, Modifier.align(Alignment.BottomCenter).padding(horizontal = AppSpace.screen, vertical = 16.dp).navigationBarsPadding())
    }

    if (showAddTxSheet) {
        AddSharedTransactionSheet(
            wallets = wallets,
            defaultWallet = (addTxWallet ?: lastWallet)?.takeIf { w -> wallets.any { it.name == w } },
            defaultSplit = lastSplit?.takeIf { it in SerumaConstants.SPLIT_OPTIONS },
            onDismiss = { showAddTxSheet = false; addTxWallet = null },
            onSave = { title, amount, type, category, wallet, split, notes ->
                onAddSharedTransaction(title, amount, type, category, wallet, split, notes)
                rememberChoices(wallet, split)
                showAddTxSheet = false; addTxWallet = null
                GooseyCenter.toast(tr("Transaksi disimpan"))
            }
        )
    }

    if (showWallets) WalletManagerSheet(wallets = wallets, onSave = onSaveWallet, onDelete = onDeleteWallet, onDismiss = { showWallets = false })

    editTx?.let { tx ->
        AddSharedTransactionSheet(
            wallets = wallets,
            initial = tx,
            onDismiss = { editTx = null },
            onSave = { title, amount, type, category, wallet, split, notes ->
                onEditSharedTransaction(tx.id, title, amount, type, category, wallet, split, notes)
                editTx = null
                GooseyCenter.toast(tr("Perubahan disimpan"))
            },
            onDelete = { editTx = null; deleteTx(tx) }
        )
    }

    if (showAddGoalSheet) {
        GoalSheet(
            initial = null,
            onDismiss = { showAddGoalSheet = false },
            onSave = { title, target, date ->
                onAddGoal(title, target, "Tabungan Bersama", date)
                showAddGoalSheet = false
                GooseyCenter.toast(tr("Target disimpan"))
            }
        )
    }

    editGoal?.let { goal ->
        GoalSheet(
            initial = goal,
            onDismiss = { editGoal = null },
            onSave = { title, target, date ->
                onEditGoal(goal.id, title, target, date)
                editGoal = null
                GooseyCenter.toast(tr("Perubahan disimpan"))
            },
            onDelete = { editGoal = null; deleteGoal(goal) }
        )
    }

    depositGoalTarget?.let { goal ->
        DepositGoalDialog(
            goal = goal,
            onDismiss = { depositGoalTarget = null },
            onDeposit = { amount ->
                onDepositGoal(goal.id, amount)
                depositGoalTarget = null
                val reached = goal.targetAmount > 0 && goal.currentAmount < goal.targetAmount && goal.currentAmount + amount >= goal.targetAmount
                GooseyCenter.toast(if (reached) tr("Selamat, {0} tercapai!", goal.title) else tr("{0} masuk ke {1}", amount.rupiah(), goal.title))
            }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Status pasangan
// ---------------------------------------------------------------------------------------------

/** Kartu undangan untuk pembuat ruang selama pasangan belum bergabung. */
@Composable
fun InvitePartnerCard(
    coupleSpace: CoupleSpace,
    onShare: () -> Unit,
    onJoinWithCodeClick: () -> Unit,
    onRenameClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val pulse = rememberPulse()
    val stacked = LocalDensity.current.fontScale > 1.3f
    GlassCard(Modifier.fillMaxWidth().testTag("card_invite_partner")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Titik berkedip: ruang ini sedang menunggu
            Box(Modifier.size(10.dp).alpha(pulse).clip(CircleShape).background(Warn).testTag("waiting_dot"))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Menunggu pasangan bergabung"), color = Ink, fontSize = AppType.sectionTitle, fontWeight = FontWeight.SemiBold)
                Text(coupleSpace.coupleName, color = Dim, fontSize = AppType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            onRenameClick?.let { IconButton(onClick = it, modifier = Modifier.testTag("btn_rename_couple")) { Icon(Icons.Default.Edit, contentDescription = tr("Ubah nama ruang"), tint = Dim, modifier = Modifier.size(20.dp)) } }
            Spacer(Modifier.width(8.dp))
            StatusBadge(tr("Menunggu"), Warn)
        }
        Spacer(Modifier.height(14.dp))
        Text(tr("Kode undangan"), color = Dim, fontSize = AppType.caption, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(AppFieldShape)
                .background(Sky.copy(alpha = 0.10f))
                .border(1.dp, Sky.copy(alpha = 0.35f), AppFieldShape)
                .clickable(role = Role.Button, onClickLabel = tr("Salin kode")) { copyCoupleText(context, coupleSpace.inviteCode, tr("Kode undangan disalin")) }
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                coupleSpace.inviteCode,
                color = Sky, fontSize = if (stacked) (22f / LocalDensity.current.fontScale).sp else 26.sp, fontWeight = FontWeight.Black, letterSpacing = if (stacked) 1.sp else 3.sp, maxLines = 1,
                modifier = Modifier.testTag("text_invite_code")
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Dim, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Ketuk untuk menyalin"), color = Dim, fontSize = AppType.caption)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(tr("Setelah ini"), color = Ink, fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        NextStep("1", tr("Kirim kode atau tautan ke pasangan."))
        NextStep("2", tr("Pasangan membuka tautan, atau memilih Punya kode lalu memasukkannya."))
        NextStep("3", tr("Begitu terhubung, nama pasangan muncul di sini."))
        Spacer(Modifier.height(6.dp))
        Text(tr("Sambil menunggu, kamu sudah bisa mencatat di sini."), color = Dim, fontSize = AppType.label, lineHeight = 17.sp)
        Spacer(Modifier.height(12.dp))
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppPrimaryButton(text = tr("Bagikan"), onClick = onShare, modifier = Modifier.fillMaxWidth().testTag("btn_share_invite"))
                AppTonalButton(
                    text = tr("Salin tautan"),
                    onClick = { copyCoupleText(context, coupleSpace.inviteLink, tr("Tautan undangan disalin")) },
                    modifier = Modifier.fillMaxWidth().testTag("btn_copy_invite")
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppPrimaryButton(text = tr("Bagikan"), onClick = onShare, modifier = Modifier.weight(1f).testTag("btn_share_invite"))
                AppTonalButton(
                    text = tr("Salin tautan"),
                    onClick = { copyCoupleText(context, coupleSpace.inviteLink, tr("Tautan undangan disalin")) },
                    modifier = Modifier.weight(1f).testTag("btn_copy_invite")
                )
            }
        }
        TextButton(onClick = onJoinWithCodeClick, modifier = Modifier.align(Alignment.CenterHorizontally).defaultMinSize(minHeight = 48.dp)) {
            Text(tr("Punya kode dari pasangan? Gabung"), color = Sky, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NextStep(number: String, text: String) {
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        val fs = LocalDensity.current.fontScale
        Box(Modifier.size(22.dp).clip(CircleShape).background(Sky.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Text(number, color = Sky, fontSize = (11f * minOf(fs, 1.3f) / fs).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ink, fontSize = AppType.label, lineHeight = 17.sp)
    }
}

// ---------------------------------------------------------------------------------------------
// Uang: kas bersama
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SharedTransactionsView(
    ids: CoupleIdentities,
    sharedTransactions: List<SharedTransaction>,
    onAddTxClick: () -> Unit,
    onManageWallets: () -> Unit = {},
    onEditTx: (SharedTransaction) -> Unit,
    onDeleteTx: (SharedTransaction) -> Unit = {},
    onAddReaction: (txId: String, emoji: String) -> Unit
) {
    val totalExpense = sharedTransactions.filter { it.type == "EXPENSE" }.sumOf { it.amount }
    val totalIncome = sharedTransactions.filter { it.type == "INCOME" }.sumOf { it.amount }
    val balance = totalIncome - totalExpense
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val groups = remember(sharedTransactions, filter) { groupByMonth(filterTransactions(sharedTransactions, filter)) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("couple_tab_cash"),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(tr("Saldo kas bersama"), color = appTextDim(), fontSize = AppType.label)
                Text(
                    (if (balance < 0) "- " else "") + kotlin.math.abs(balance).rupiah(),
                    color = if (balance < 0) appExpenseColor() else appTextPrimary(),
                    fontSize = 28.sp, fontWeight = FontWeight.Bold, style = TabularNumber, maxLines = 1
                )
                Spacer(Modifier.height(12.dp))
                IncomeExpenseRow(totalIncome, totalExpense)
            }
        }

        item {
            // Aksi utama jelas: Catat besar, Kantong sekunder
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppPrimaryButton(
                    text = tr("Catat"),
                    onClick = onAddTxClick,
                    modifier = Modifier.weight(1.4f).testTag("btn_add_shared_tx")
                )
                AppTonalButton(
                    text = tr("Kantong"),
                    onClick = onManageWallets,
                    modifier = Modifier.weight(1f).testTag("btn_manage_wallets")
                )
            }
        }

        item { SectionTitle(tr("Transaksi bersama")) }

        if (sharedTransactions.isEmpty()) {
            item {
                EmptyState(
                    icon = "👛",
                    title = tr("Belum ada transaksi bersama"),
                    subtitle = tr("Catat belanja atau tagihan rumah agar kalian berdua bisa melihatnya."),
                    actionLabel = tr("Catat transaksi pertama"),
                    onAction = onAddTxClick,
                    modifier = Modifier.testTag("tx_empty")
                )
            }
        } else {
            item {
                FlowRow(Modifier.testTag("tx_filter"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(tr("Semua"), tr("Pengeluaran"), tr("Pemasukan")).forEachIndexed { i, label ->
                        AppTapChip(text = label, selected = filter == i, onClick = { filter = i })
                    }
                }
            }
            if (groups.isEmpty()) {
                item { EmptyState(icon = "🔍", title = tr("Tidak ada transaksi di pilihan ini")) }
            }
            groups.forEach { (month, list) ->
                item(key = "month_$month") {
                    val out = list.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                    if (LocalDensity.current.fontScale > 1.3f) Column(Modifier.fillMaxWidth().padding(top = 4.dp).themeScrim(12.dp, 4.dp)) {
                        Text(monthLabel(month), color = Ink, fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
                        if (out > 0) Text(tr("Keluar {0}", out.rupiah()), color = Dim, fontSize = AppType.caption, style = TabularNumber)
                    } else Row(Modifier.fillMaxWidth().padding(top = 4.dp).themeScrim(12.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(monthLabel(month), color = Ink, fontSize = AppType.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (out > 0) Text(tr("Keluar {0}", out.rupiah()), color = Dim, fontSize = AppType.caption, style = TabularNumber)
                    }
                }
                items(list, key = { it.id }) { tx ->
                    SwipeToDeleteRow(
                        onDeleteRequest = { onDeleteTx(tx) },
                        onEditRequest = { onEditTx(tx) },
                        modifier = Modifier.animateItem()
                    ) {
                        SharedTransactionCard(
                            tx = tx,
                            myUid = ids.myUid,
                            ids = ids,
                            onClick = { onEditTx(tx) },
                            onAddReaction = { emoji -> onAddReaction(tx.id, emoji) },
                            onDelete = { onDeleteTx(tx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SharedTransactionCard(
    tx: SharedTransaction,
    myUid: String,
    onClick: () -> Unit,
    onAddReaction: (String) -> Unit,
    ids: CoupleIdentities? = null,
    onDelete: (() -> Unit)? = null
) {
    val isExpense = tx.type == "EXPENSE"
    val big = LocalDensity.current.fontScale > 1.3f
    val slot = ids?.slot(tx.paidByUid) ?: 0
    val who = ids?.name(tx.paidByUid, tx.paidByName) ?: tx.paidByName
    val amountText = (if (isExpense) "- " else "+ ") + tx.amount.rupiah()
    val amountColor = if (isExpense) appExpenseColor() else appIncomeColor()
    val byLine = (if (ids?.isMe(tx.paidByUid) == true) tr("Oleh kamu") else tr("Oleh {0}", who.ifBlank { tr("Pasangan") })) +
        " · " + tr(tx.wallet) + if (tx.dateMillis > 0) " · " + tx.dateMillis.fmtDate() else ""
    GlassCard(Modifier.fillMaxWidth().testTag("tx_card"), onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            PartnerAvatar(who.ifBlank { tr("Pasangan") }, slot, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tx.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(byLine, color = Dim, fontSize = AppType.caption, maxLines = 2)
                if (big) Text(amountText, color = amountColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, style = TabularNumber)
            }
            if (!big) {
                Spacer(Modifier.width(8.dp))
                Text(amountText, color = amountColor, fontSize = 15.sp, fontWeight = FontWeight.Bold, style = TabularNumber, maxLines = 1, textAlign = TextAlign.End)
            }
        }
        if (tx.notes.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(tx.notes, color = Dim, fontSize = AppType.label, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (isExpense && tx.splitType.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                splitLabel(tx.splitType), color = Dim, fontSize = AppType.badge, fontWeight = FontWeight.SemiBold, maxLines = 2,
                modifier = Modifier
                    .clip(AppBadgeShape)
                    .background(Hairline.copy(alpha = 0.07f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf("❤️", "👍", "👏").forEach { emoji ->
                val mine = tx.reactions[myUid] == emoji
                val reactors = tx.reactions.filterValues { it == emoji }.keys
                // Area ketuk 48dp, tampilan lingkaran tetap ringkas
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(role = Role.Button) { onAddReaction(emoji) }
                        .semantics { selected = mine; contentDescription = tr("Reaksi {0}, {1} orang", emoji, reactors.size) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(if (mine) Sky.copy(alpha = 0.18f) else Hairline.copy(alpha = 0.06f))
                            .border(1.dp, if (mine) Sky else Color.Transparent, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(emoji, fontSize = 13.sp, color = Ink)
                        reactors.forEach { uid ->
                            Spacer(Modifier.width(3.dp))
                            PartnerAvatar(ids?.name(uid).orEmpty(), ids?.slot(uid) ?: 0, 16.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClick, modifier = Modifier.testTag("btn_edit_tx")) {
                Icon(Icons.Default.Edit, contentDescription = tr("Ubah transaksi"), tint = Dim, modifier = Modifier.size(20.dp))
            }
            if (onDelete != null) IconButton(onClick = onDelete, modifier = Modifier.testTag("btn_delete_tx")) {
                Icon(Icons.Default.Delete, contentDescription = tr("Hapus transaksi"), tint = Dim, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Tab 1: kesehatan keuangan
// ---------------------------------------------------------------------------------------------

@Composable
fun FinancialHealthView(health: FinancialHealthReport) {
    val good = health.score >= 70
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("couple_tab_health"),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        val animScore by animateFloatAsState(health.score / 100f, tween(700), label = "healthScore")
                        CircularProgressIndicator(
                            progress = { animScore },
                            modifier = Modifier.size(92.dp),
                            color = if (good) Ink else Warn,
                            strokeWidth = 7.dp,
                            trackColor = appTrackColor()
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${health.score}", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
                            Text("/100", color = Dim, fontSize = AppType.caption)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("Skor keuangan berdua"), color = Dim, fontSize = AppType.label)
                        Text(tr(health.status), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tr("Dihitung dari transaksi dan target impian di ruang ini."),
                            color = Dim, fontSize = AppType.caption, lineHeight = 15.sp
                        )
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(tr("Pemasukan"), health.incomeTotal.rupiah(), appIncomeColor(), Modifier.weight(1f))
                StatTile(tr("Pengeluaran"), health.expensesTotal.rupiah(), appExpenseColor(), Modifier.weight(1f))
            }
        }
        item {
            StatTile(tr("Bagian yang ditabung"), "${health.savingsRatio.toInt()}%", Sky, Modifier.fillMaxWidth())
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle(tr("Saran"))
                Spacer(Modifier.height(8.dp))
                health.adviceList.forEach { tip ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.padding(top = 6.dp).size(6.dp).clip(CircleShape).background(Sky)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(tr(tip), color = Ink, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    GlassCard(modifier) {
        Text(label, color = appTextDim(), fontSize = AppType.caption)
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Tab 2: bagi adil sesuai penghasilan
// ---------------------------------------------------------------------------------------------

// ---------------------------------------------------------------------------------------------
// Tab 3: target impian
// ---------------------------------------------------------------------------------------------

@Composable
fun FamilyGoalsView(
    goals: List<FamilyGoal>,
    onAddGoalClick: () -> Unit,
    onDepositClick: (FamilyGoal) -> Unit,
    onEditClick: (FamilyGoal) -> Unit = {},
    onDeleteClick: (FamilyGoal) -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("couple_tab_goals"),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionTitle(tr("Target impian bersama")) {
                AppTonalButton(
                    text = tr("Target baru"),
                    onClick = onAddGoalClick,
                    modifier = Modifier.padding(start = 8.dp).testTag("btn_add_goal")
                )
            }
        }
        if (goals.isEmpty()) {
            item {
                EmptyState(
                    icon = "🎯",
                    title = tr("Belum ada target impian"),
                    subtitle = tr("Contoh: dana darurat, DP rumah, atau liburan berdua."),
                    actionLabel = tr("Buat target pertama"),
                    onAction = onAddGoalClick,
                    modifier = Modifier.testTag("goals_empty")
                )
            }
        }
        items(goals, key = { it.id }) { goal ->
            SwipeToDeleteRow(
                onDeleteRequest = { onDeleteClick(goal) },
                onEditRequest = { onEditClick(goal) },
                modifier = Modifier.animateItem().testTag("goal_row")
            ) {
                GoalCard(goal, onDepositClick = { onDepositClick(goal) }, onEditClick = { onEditClick(goal) }, onDeleteClick = { onDeleteClick(goal) })
            }
        }
    }
}

@Composable
private fun GoalCard(goal: FamilyGoal, onDepositClick: () -> Unit, onEditClick: () -> Unit, onDeleteClick: () -> Unit) {
    val progress = goalProgress(goal)
    val animated by animateFloatAsState(progress, tween(600), label = "goalProgress")
    val done = progress >= 1f && goal.targetAmount > 0
    val daysLeft = goalDaysLeft(goal.targetDateMillis, System.currentTimeMillis())
    val overdue = !done && daysLeft != null && daysLeft < 0
    // Arti warna: hijau tercapai, kuning lewat tenggat, aksen selebihnya
    val barColor = when { done -> appIncomeColor(); overdue -> Warn; else -> Sky }
    val pct = (progress * 100).toInt()
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(goal.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            StatusBadge(if (done) tr("Tercapai") else "$pct%", barColor)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { animated },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                .semantics { contentDescription = tr("Progres {0} persen", pct) },
            color = if (barColor == Sky) Ink else barColor,
            trackColor = appTrackColor(),
            drawStopIndicator = {}
        )
        Spacer(Modifier.height(10.dp))
        Text(tr("Terkumpul"), color = appTextDim(), fontSize = AppType.caption)
        Text(
            tr("{0} dari {1}", goal.currentAmount.rupiah(), goal.targetAmount.rupiah()),
            color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = TabularNumber
        )
        if (done) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AppIcon("🎉", tint = appIncomeColor(), size = 14.dp)
                Text(tr("Impian tercapai, selamat berdua!"), color = appIncomeColor(), fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
            }
        } else if (daysLeft != null) {
            Spacer(Modifier.height(6.dp))
            val date = goal.targetDateMillis!!.fmtDate()
            if (daysLeft < 0) {
                Text(tr("Tenggat {0} sudah lewat. Ubah tenggat bila perlu.", date), color = NavInk.legible(Warn), fontSize = AppType.label)
            } else {
                Text(tr("Tenggat {0}, {1} hari lagi", date, daysLeft), color = Dim, fontSize = AppType.label)
                Text(tr("Perlu menyetor sekitar {0} per bulan", goalMonthlyNeed(goal, daysLeft).rupiah()), color = Dim, fontSize = AppType.label)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onEditClick, modifier = Modifier.testTag("btn_edit_goal")) {
                Icon(Icons.Default.Edit, contentDescription = tr("Ubah target"), tint = Dim, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onDeleteClick, modifier = Modifier.testTag("btn_delete_goal_row")) {
                Icon(Icons.Default.Delete, contentDescription = tr("Hapus target"), tint = Dim, modifier = Modifier.size(20.dp))
            }
            AppTonalButton(
                text = tr("Setor"),
                onClick = onDepositClick,
                modifier = Modifier.padding(start = 4.dp).testTag("btn_deposit_goal")
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Tab 4: daftar belanja
// ---------------------------------------------------------------------------------------------

@Composable
fun GroceriesView(
    groceries: List<GroceryItem>,
    onAddGrocery: (String, Double, String, String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onClearBought: (List<String>) -> Unit = {}
) {
    GroceriesContent(groceries, null, onAddGrocery, onToggle, onDelete, onClearBought)
}

/** Daftar belanja. Hapus (satuan, geser, atau "Hapus yang sudah dibeli") lewat [undo] bila tersedia; tanpa [undo] langsung. */
@Composable
internal fun GroceriesContent(
    groceries: List<GroceryItem>,
    ids: CoupleIdentities?,
    onAddGrocery: (String, Double, String, String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onClearBought: (List<String>) -> Unit = {},
    undo: UndoHost? = null,
    onEdit: (String, Double, String, String) -> Unit = { _, _, _, _ -> }
) {
    var text by rememberSaveable { mutableStateOf("") }
    var priceText by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf(GROCERY_SUBS.keys.first()) }
    var sub by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<GroceryItem?>(null) }
    editing?.let { g ->
        GroceryEditDialog(g, onDismiss = { editing = null }) { price, c, s -> onEdit(g.id, price, c, s); editing = null }
    }
    val submit = {
        val item = text.trim()
        if (item.isNotEmpty()) {
            onAddGrocery(item, priceText.toDoubleOrNull() ?: 0.0, cat, sub)
            text = ""; priceText = ""; sub = ""
        }
    }
    val doneCount = groceries.count { it.isDone }
    // Yang belum dibeli di atas; urutan tambah dipertahankan di tiap kelompok
    val sorted = remember(groceries) { groceries.sortedBy { it.isDone } }
    val deleteOne = { item: GroceryItem ->
        if (undo != null) undo.delete("gr:${item.id}", tr("\"{0}\" dihapus", item.item)) { onDelete(item.id) } else onDelete(item.id)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding().testTag("couple_tab_groceries"),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it.take(120)
                        if (text.isNotBlank()) { val g = guessGrocery(text); cat = g.first; sub = g.second }
                    },
                    placeholder = { Text(tr("Tambah barang, contoh: beras 5 kg")) },
                    singleLine = true,
                    colors = appFieldColors(),
                    shape = AppFieldShape,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.weight(1f).testTag("input_grocery")
                )
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(AppFieldShape)
                        .background(if (text.isBlank()) Hairline.copy(alpha = 0.10f) else Sky)
                        .clickable(enabled = text.isNotBlank(), role = Role.Button) { submit() }
                        .testTag("btn_add_grocery"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = tr("Tambah"), tint = if (text.isBlank()) Dim else OnSky)
                }
            }
        }
        if (text.isNotBlank()) {
            item { GroceryFields(priceText, { priceText = it }, cat, { cat = it }, sub, { sub = it }) }
        }
        if (groceries.isNotEmpty()) {
            item {
                val share by animateFloatAsState(doneCount / groceries.size.toFloat(), tween(400), label = "boughtShare")
                Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("{0} dari {1} sudah dibeli", doneCount, groceries.size), color = Dim, fontSize = AppType.label, modifier = Modifier.weight(1f))
                        if (doneCount > 0) {
                            TextButton(
                                onClick = {
                                    val done = groceries.filter { it.isDone }
                                    val doneIds = done.map { it.id }
                                    if (undo != null) undo.delete(done.map { "gr:${it.id}" }, tr("{0} barang dihapus", done.size)) { onClearBought(doneIds) }
                                    else onClearBought(doneIds)
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("btn_clear_bought")
                            ) {
                                Text(tr("Hapus yang sudah dibeli"), color = appExpenseColor(), fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { share },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            .semantics { contentDescription = tr("{0} dari {1} sudah dibeli", doneCount, groceries.size) },
                        color = appIncomeColor(), trackColor = appTrackColor(), drawStopIndicator = {}
                    )
                }
            }
        }
        if (groceries.isEmpty()) {
            item {
                EmptyState(
                    icon = "🛒",
                    title = tr("Daftar belanja masih kosong"),
                    subtitle = tr("Ketik nama barang di kolom atas. Barang yang ditambahkan langsung terlihat oleh pasangan."),
                    modifier = Modifier.testTag("groceries_empty")
                )
            }
        }
        items(sorted, key = { it.id }) { item ->
            SwipeToDeleteRow(onDeleteRequest = { deleteOne(item) }, modifier = Modifier.animateItem().testTag("grocery_row")) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(AppFieldShape)
                        .background(DialogSurface)
                        .border(1.dp, appCardBorder(), AppFieldShape)
                        .clickable(role = Role.Checkbox) { onToggle(item.id, !item.isDone) }
                        .padding(start = 4.dp, end = 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = item.isDone,
                        onCheckedChange = { onToggle(item.id, it) },
                        colors = CheckboxDefaults.colors(checkedColor = Sky, checkmarkColor = OnSky, uncheckedColor = Dim)
                    )
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(
                            item.item,
                            color = if (item.isDone) Dim else Ink,
                            fontSize = 14.sp,
                            fontWeight = if (item.isDone) FontWeight.Normal else FontWeight.SemiBold,
                            textDecoration = if (item.isDone) TextDecoration.LineThrough else null
                        )
                        val meta = listOf(item.category, item.subCategory).filter { it.isNotBlank() }.joinToString(" › ") { tr(it) }
                        val detail = listOfNotNull(meta.ifBlank { null }, if (item.price > 0.0) item.price.rupiah() else null).joinToString(" · ")
                        if (detail.isNotBlank()) Text(detail, color = Dim, fontSize = AppType.caption)
                        if (item.price <= 0.0 && !item.isDone) Text(tr("Isi harga agar masuk ke pengeluaran saat dicentang"), color = Dim, fontSize = AppType.caption)
                        if (item.isDone && item.txId.isNotBlank()) Text(tr("Sudah masuk ke Kas Bersama"), color = Dim, fontSize = AppType.caption)
                        if (item.addedByName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val slot = ids?.slotOfName(item.addedByName) ?: 0
                                PartnerAvatar(item.addedByName, slot, 16.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(tr("Ditambahkan {0}", item.addedByName), color = Dim, fontSize = AppType.caption)
                            }
                        }
                    }
                    TextButton(onClick = { editing = item }, modifier = Modifier.testTag("btn_edit_grocery")) {
                        Text(tr("Atur"), color = Sky, fontSize = AppType.label)
                    }
                    IconButton(onClick = { deleteOne(item) }) {
                        Icon(Icons.Default.Close, contentDescription = tr("Hapus {0}", item.item), tint = Dim, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/** Subkategori belanja per kategori pengeluaran bersama (sama dengan web). */
internal val GROCERY_SUBS: Map<String, List<String>> = linkedMapOf(
    "Makanan & Minuman" to listOf("Sembako", "Sayur & Buah", "Daging & Ikan", "Telur & Susu", "Bumbu & Minyak", "Camilan & Minuman"),
    "Kebutuhan Rumah Tangga" to listOf("Kebersihan", "Perlengkapan Mandi", "Dapur", "Peralatan Rumah"),
    "Tagihan" to emptyList(),
    "Transportasi" to emptyList(),
    "Kesehatan" to listOf("Obat", "Vitamin"),
    "Hiburan" to emptyList(),
    "Lainnya" to emptyList(),
)

private val GROCERY_GUESS: List<Triple<Regex, String, String>> = listOf(
    Triple(Regex("beras|gula|tepung|mie|mi instan|sembako", RegexOption.IGNORE_CASE), "Makanan & Minuman", "Sembako"),
    Triple(Regex("sayur|bayam|wortel|tomat|cabai|cabe|bawang|kentang|buah|apel|jeruk|pisang", RegexOption.IGNORE_CASE), "Makanan & Minuman", "Sayur & Buah"),
    Triple(Regex("ayam|daging|sapi|ikan|udang|sosis|bakso", RegexOption.IGNORE_CASE), "Makanan & Minuman", "Daging & Ikan"),
    Triple(Regex("telur|susu|keju|yogurt", RegexOption.IGNORE_CASE), "Makanan & Minuman", "Telur & Susu"),
    Triple(Regex("minyak|garam|kecap|saus|bumbu|santan", RegexOption.IGNORE_CASE), "Makanan & Minuman", "Bumbu & Minyak"),
    Triple(Regex("snack|camilan|kopi|teh|air mineral|minuman|biskuit", RegexOption.IGNORE_CASE), "Makanan & Minuman", "Camilan & Minuman"),
    Triple(Regex("sabun|detergen|pewangi|pel|pembersih|tisu|tisue|plastik", RegexOption.IGNORE_CASE), "Kebutuhan Rumah Tangga", "Kebersihan"),
    Triple(Regex("sampo|shampoo|pasta gigi|sikat gigi|odol", RegexOption.IGNORE_CASE), "Kebutuhan Rumah Tangga", "Perlengkapan Mandi"),
    Triple(Regex("obat|paracetamol|plester", RegexOption.IGNORE_CASE), "Kesehatan", "Obat"),
    Triple(Regex("vitamin", RegexOption.IGNORE_CASE), "Kesehatan", "Vitamin"),
)

/** Tebakan kategori dan subkategori dari nama barang; pengguna tetap bisa mengubahnya. */
internal fun guessGrocery(item: String): Pair<String, String> =
    GROCERY_GUESS.firstOrNull { it.first.containsMatchIn(item) }?.let { it.second to it.third } ?: ("Makanan & Minuman" to "")

/** Harga + kategori + subkategori satu barang belanja. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroceryFields(
    price: String, onPrice: (String) -> Unit,
    cat: String, onCat: (String) -> Unit,
    sub: String, onSub: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = price,
            onValueChange = { onPrice(it.filter { c -> c.isDigit() }.take(12)) },
            placeholder = { Text(tr("Harga (Rp)")) },
            singleLine = true,
            colors = appFieldColors(),
            shape = AppFieldShape,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("input_grocery_price")
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GROCERY_SUBS.keys.forEach { c ->
                FilterChip(selected = c == cat, onClick = { onCat(c); onSub("") }, label = { Text(tr(c)) })
            }
        }
        OutlinedTextField(
            value = sub,
            onValueChange = { onSub(it.take(60)) },
            placeholder = { Text(tr("Subkategori (ketik sendiri atau pilih)")) },
            singleLine = true,
            colors = appFieldColors(),
            shape = AppFieldShape,
            modifier = Modifier.fillMaxWidth().testTag("input_grocery_sub")
        )
        val subs = GROCERY_SUBS[cat].orEmpty()
        if (subs.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                subs.forEach { s ->
                    FilterChip(selected = s == sub, onClick = { onSub(if (s == sub) "" else s) }, label = { Text(tr(s)) })
                }
            }
        }
    }
}

@Composable
private fun GroceryEditDialog(item: GroceryItem, onDismiss: () -> Unit, onSave: (Double, String, String) -> Unit) {
    var price by remember { mutableStateOf(if (item.price > 0.0) kotlin.math.round(item.price).toLong().toString() else "") }
    var cat by remember { mutableStateOf(item.category.ifBlank { guessGrocery(item.item).first }) }
    var sub by remember { mutableStateOf(item.subCategory) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.item) },
        text = { GroceryFields(price, { price = it }, cat, { cat = it }, sub, { sub = it }) },
        confirmButton = { TextButton(onClick = { onSave(price.toDoubleOrNull() ?: 0.0, cat, sub) }) { Text(tr("Simpan")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal")) } }
    )
}

// ---------------------------------------------------------------------------------------------
// Lembar & dialog
// ---------------------------------------------------------------------------------------------

/** Kode patungan lama ke label pilihan di form (label baru dipakai apa adanya). */
private fun splitOptionOf(code: String): String = when (code) {
    "50_50" -> SerumaConstants.SPLIT_OPTIONS[0]
    "100_PAID_BY_ME" -> SerumaConstants.SPLIT_OPTIONS[1]
    "100_PAID_BY_PARTNER" -> SerumaConstants.SPLIT_OPTIONS[2]
    "FAIR_SHARE" -> SerumaConstants.SPLIT_OPTIONS[3]
    "" -> SerumaConstants.SPLIT_OPTIONS[0]
    else -> code
}

/** Lembar catat transaksi; dengan [initial] jadi lembar ubah, lengkap dengan tombol hapus. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddSharedTransactionSheet(
    wallets: List<CoupleWallet>,
    onDismiss: () -> Unit,
    onSave: (title: String, amount: Double, type: String, category: String, wallet: String, splitType: String, notes: String) -> Unit,
    initial: SharedTransaction? = null,
    onDelete: (() -> Unit)? = null,
    defaultWallet: String? = null,
    defaultSplit: String? = null
) {
    var type by rememberSaveable { mutableStateOf(initial?.type ?: "EXPENSE") }
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var amountText by rememberSaveable { mutableStateOf(initial?.amount?.let { kotlin.math.round(it).toLong().toString() }.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(initial?.category ?: EXPENSE_CATEGORIES.first()) }
    // Transaksi baru memakai kantong dan pembagian yang terakhir dipakai
    var wallet by rememberSaveable { mutableStateOf(initial?.wallet ?: defaultWallet ?: wallets.firstOrNull()?.name ?: SerumaConstants.WALLETS.first()) }
    var split by rememberSaveable { mutableStateOf(initial?.let { splitOptionOf(it.splitType) } ?: defaultSplit ?: SerumaConstants.SPLIT_OPTIONS.first()) }
    var notes by rememberSaveable { mutableStateOf(initial?.notes.orEmpty()) }
    // Kantong, pembagian dan catatan jarang diubah: tersembunyi saat mencatat baru supaya lembar singkat
    var showMore by rememberSaveable { mutableStateOf(initial != null) }
    var tried by remember { mutableStateOf(false) }
    val amount = amountText.toDoubleOrNull() ?: 0.0
    val isExpense = type == "EXPENSE"

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ImeFirstSheetProperties,
        containerColor = SheetSurface
    ) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (initial == null) tr("Catat transaksi bersama") else tr("Ubah transaksi"),
                color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold
            )

            CoupleSegmented(
                options = listOf(tr("Pengeluaran"), tr("Pemasukan")),
                selected = if (isExpense) 0 else 1,
                onSelect = {
                    type = if (it == 0) "EXPENSE" else "INCOME"
                    category = if (it == 0) EXPENSE_CATEGORIES.first() else INCOME_CATEGORIES.first()
                },
                modifier = Modifier.fillMaxWidth(),
                accentFor = { if (it == 0) appExpenseColor() else appIncomeColor() },
                onAccentFor = { com.example.moneymanager.inverseOnInk() }
            )

            if (initial == null) com.example.moneymanager.VoiceEntryButton { v ->
                type = if (v.income) "INCOME" else "EXPENSE"
                val cats = if (v.income) INCOME_CATEGORIES else EXPENSE_CATEGORIES
                category = com.example.moneymanager.matchVoiceCategory(v.category, cats) { it } ?: cats.first()
                if (v.amount > 0) amountText = v.amount.toString()
                title = v.title.take(100)
            }

            if (isExpense && initial == null) com.example.moneymanager.ScanReceiptButton { r ->
                amountText = r.total.toString()
                title = (r.merchant.ifBlank { r.items.firstOrNull().orEmpty() }.ifBlank { title }).take(100)
                if (r.category in EXPENSE_CATEGORIES) category = r.category
                if (r.items.isNotEmpty()) notes = r.items.joinToString(", ").take(160)
            }

            // Jumlah dulu, besar dan terbaca
            MoneyField(amountText, { amountText = it }, tr("Jumlah"), "input_shared_tx_amount", ImeAction.Next, isError = tried && amount <= 0, large = true)

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(100) },
                label = { Text(tr("Keterangan")) },
                placeholder = { Text(if (isExpense) tr("Contoh: belanja mingguan") else tr("Contoh: gaji bulan ini")) },
                singleLine = true,
                isError = tried && title.isBlank(),
                colors = appFieldColors(),
                shape = AppFieldShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag("input_shared_tx_title")
            )

            FormLabel(tr("Kategori"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (isExpense) EXPENSE_CATEGORIES else INCOME_CATEGORIES).forEach { c ->
                    AppTapChip(text = tr(c), selected = category == c, onClick = { category = c })
                }
            }

            // Ringkasan kantong dan pembagian; ketuk "Ubah" untuk membuka pilihannya
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(AppFieldShape)
                    .clickable(role = Role.Button) { showMore = !showMore }
                    .testTag("btn_tx_more"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Opsi lainnya"), color = Sky, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (!showMore) Text(
                        tr(wallet) + if (isExpense) " · " + splitLabel(split) else "",
                        color = Dim, fontSize = AppType.caption, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                Text(if (showMore) tr("Tutup") else tr("Ubah"), color = Dim, fontSize = AppType.label, fontWeight = FontWeight.SemiBold)
            }

            if (showMore) {
                FormLabel(tr("Kantong"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Kantong yang sudah dihapus tetap tampil bila transaksi ini masih memakainya
                    val choices = wallets.map { it.name to it.icon } + (if (wallets.none { it.name == wallet }) listOf(wallet to "") else emptyList())
                    choices.forEach { (name, icon) ->
                        AppTapChip(text = (if (icon.isNotBlank()) "$icon " else "") + tr(name), selected = wallet == name, onClick = { wallet = name })
                    }
                }

                if (isExpense) {
                    FormLabel(tr("Siapa yang menanggung"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SerumaConstants.SPLIT_OPTIONS.forEach { o ->
                            AppTapChip(text = tr(o), selected = split == o, onClick = { split = o })
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text(tr("Catatan (opsional)")) },
                    colors = appFieldColors(),
                    shape = AppFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (tried && (title.isBlank() || amount <= 0)) InlineError(tr("Isi keterangan dan jumlah."))

            AppPrimaryButton(
                text = if (initial == null) tr("Simpan") else tr("Simpan perubahan"),
                onClick = {
                    tried = true
                    if (title.isNotBlank() && amount > 0) {
                        onSave(title.trim(), amount, type, category, wallet, if (isExpense) split else "", notes.trim())
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("btn_save_shared_tx")
            )
            if (onDelete != null) {
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("btn_delete_shared_tx")) {
                    Text(tr("Hapus transaksi"), color = appExpenseColor(), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Lembar target impian baru; dengan [initial] jadi lembar ubah (nama, target dana, tenggat) dengan tombol hapus. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GoalSheet(
    initial: FamilyGoal?,
    onDismiss: () -> Unit,
    onSave: (title: String, target: Double, targetDateMillis: Long?) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val existingDate = initial?.targetDateMillis?.takeIf { it > 0 }
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var targetText by rememberSaveable { mutableStateOf(initial?.targetAmount?.let { kotlin.math.round(it).toLong().toString() }.orEmpty()) }
    var due by rememberSaveable { mutableStateOf(existingDate) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val pickDate = {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = due ?: System.currentTimeMillis() }
        android.app.DatePickerDialog(context, { _, y, m, d ->
            due = java.time.LocalDate.of(y, m + 1, d).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000
        }.show()
    }
    var tried by remember { mutableStateOf(false) }
    val target = targetText.toDoubleOrNull() ?: 0.0

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ImeFirstSheetProperties,
        containerColor = SheetSurface
    ) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (initial == null) tr("Target impian baru") else tr("Ubah target impian"),
                color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text(tr("Nama target")) },
                placeholder = { Text(tr("Contoh: DP rumah")) },
                singleLine = true,
                isError = tried && title.isBlank(),
                colors = appFieldColors(),
                shape = AppFieldShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().testTag("input_goal_title")
            )
            MoneyField(targetText, { targetText = it }, tr("Target dana"), "input_goal_target", ImeAction.Done, isError = tried && target <= 0)
            FormLabel(tr("Tenggat (opsional)"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppChip(text = tr("Tanpa tenggat"), selected = due == null, onClick = { due = null })
                AppChip(text = due?.fmtDate() ?: tr("Pilih tanggal"), selected = due != null, onClick = { pickDate() })
            }
            if (tried && (title.isBlank() || target <= 0)) InlineError(tr("Isi nama dan target dana."))
            AppPrimaryButton(
                text = if (initial == null) tr("Simpan") else tr("Simpan perubahan"),
                onClick = {
                    tried = true
                    if (title.isNotBlank() && target > 0) {
                        onSave(title.trim(), target, due)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("btn_save_goal")
            )
            if (onDelete != null) {
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("btn_delete_goal")) {
                    Text(tr("Hapus target"), color = appExpenseColor(), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DepositGoalDialog(goal: FamilyGoal, onDismiss: () -> Unit, onDeposit: (Double) -> Unit) {
    var amountText by rememberSaveable { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull() ?: 0.0
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogSurface,
        title = { DialogTitle(tr("Setor ke {0}", goal.title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("Terkumpul {0} dari {1}", goal.currentAmount.rupiah(), goal.targetAmount.rupiah()),
                    color = appTextDim(), fontSize = 13.sp
                )
                MoneyField(amountText, { amountText = it }, tr("Jumlah setoran"), "input_goal_deposit", ImeAction.Done)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (amount > 0) onDeposit(amount) }, enabled = amount > 0) {
                Text(tr("Setor"), color = if (amount > 0) Sky else Dim, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal"), color = Dim) } }
    )
}

@Composable
private fun MoneyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    imeAction: ImeAction = ImeAction.Next,
    isError: Boolean = false,
    large: Boolean = false,
    onDone: () -> Unit = {}
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter { it.isDigit() }.take(13).trimStart('0')) },
        label = { Text(label) },
        leadingIcon = { Text("Rp", color = Sky, fontWeight = FontWeight.Bold, fontSize = if (large) 18.sp else 16.sp) },
        visualTransformation = ThousandsTransformation,
        singleLine = true,
        isError = isError,
        textStyle = if (large) TabularNumber.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = appTextPrimary())
        else TabularNumber.copy(color = appTextPrimary()),
        colors = appFieldColors(),
        shape = AppFieldShape,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}


// ---------------------------------------------------------------------------------------------
// Kelola kantong: tambah, ubah nama/ikon, hapus (geser)
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletManagerSheet(
    wallets: List<CoupleWallet>,
    onSave: (id: String?, name: String, icon: String, note: String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // null = tertutup; kantong kosong (id "") = kantong baru
    var editing by remember { mutableStateOf<CoupleWallet?>(null) }
    // Hapus ditahan 5 detik dengan tombol Urungkan di dalam lembar (tanpa dialog bertumpuk)
    val undo = rememberUndoHost()
    val visible = wallets.filter { !undo.isHidden("w:${it.id}") }
    val requestDelete = { w: CoupleWallet ->
        if (visible.size <= 1) GooseyCenter.toast(tr("Minimal harus ada satu kantong"))
        else undo.delete("w:${w.id}", tr("Kantong \"{0}\" dihapus", tr(w.name))) { onDelete(w.id) }
    }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetSurface,
        properties = ImeFirstSheetProperties
    ) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding().testTag("wallet_manager"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(tr("Kantong bersama"), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(tr("Atur jenis kantong untuk mencatat uang berdua. Geser baris untuk Ubah dan Hapus."), color = appTextDim(), fontSize = 13.sp)
            editing?.let { w ->
                WalletEditor(
                    wallet = w, others = wallets,
                    onSave = { name, icon, note -> onSave(w.id.ifEmpty { null }, name, icon, note); editing = null },
                    onCancel = { editing = null }
                )
            }
            visible.forEach { w ->
                SwipeToDeleteRow(
                    onDeleteRequest = { requestDelete(w) },
                    onEditRequest = { editing = w },
                    modifier = Modifier.testTag("wallet_row_${w.id}")
                ) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DialogSurface)
                            .border(1.dp, Hairline.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .defaultMinSize(minHeight = 56.dp).padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(Sky.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            AppIcon(w.icon.ifBlank { "👛" }, tint = Sky, size = 20.dp)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(tr(w.name), color = appTextPrimary(), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (w.note.isNotBlank()) Text(w.note, color = appTextDim(), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("wallet_note_${w.id}"))
                        }
                        IconButton(onClick = { editing = w }, modifier = Modifier.testTag("btn_edit_wallet_${w.id}")) {
                            Icon(Icons.Default.Edit, contentDescription = tr("Ubah kantong"), tint = Dim, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { requestDelete(w) }, modifier = Modifier.testTag("btn_delete_wallet_${w.id}")) {
                            Icon(Icons.Default.Delete, contentDescription = tr("Hapus kantong"), tint = Dim, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            AppPrimaryButton(text = tr("+ Kantong baru"), onClick = { editing = CoupleWallet(id = "", name = "", icon = "") }, modifier = Modifier.fillMaxWidth().testTag("btn_new_wallet"))
            UndoBar(undo)
        }
    }
}

/** Isian kantong di dalam lembar (bukan dialog bertumpuk): nama, ikon, simpan/batal. */
@Composable
private fun WalletEditor(wallet: CoupleWallet, others: List<CoupleWallet>, onSave: (name: String, icon: String, note: String) -> Unit, onCancel: () -> Unit) {
    val isNew = wallet.id.isEmpty()
    var name by remember(wallet.id) { mutableStateOf(if (isNew) "" else wallet.name) }
    var icon by remember(wallet.id) { mutableStateOf(wallet.icon) }
    var note by remember(wallet.id) { mutableStateOf(wallet.note) }
    val problem = if (name.isBlank()) null else walletNameProblem(name, others, wallet.id.ifEmpty { null })
    GlassCard(Modifier.fillMaxWidth().testTag("wallet_editor")) {
        Text(if (isNew) tr("Kantong baru") else tr("Ubah kantong"), color = appTextPrimary(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(40) }, singleLine = true,
            label = { Text(tr("Nama kantong")) }, placeholder = { Text(tr("Contoh: Dana Liburan")) },
            isError = problem != null, colors = appFieldColors(), shape = AppFieldShape,
            modifier = Modifier.fillMaxWidth().testTag("wallet_name_input")
        )
        problem?.let { Text(tr(it), color = appExpenseColor(), fontSize = AppType.caption, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(10.dp))
        IconChoiceRow(icon = icon, fallbackIcon = "👛", tint = Sky, onChange = { icon = it })
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = note, onValueChange = { note = it.take(120) }, maxLines = 3,
            label = { Text(tr("Keterangan (opsional)")) }, placeholder = { Text(tr("Contoh: untuk belanja dapur & tagihan rumah")) },
            supportingText = { Text("${note.length}/120") },
            colors = appFieldColors(), shape = AppFieldShape,
            modifier = Modifier.fillMaxWidth().testTag("wallet_note_input")
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)) { Text(tr("Batal"), color = Dim) }
            AppPrimaryButton(text = tr("Simpan"), onClick = { onSave(name, icon, note) }, enabled = name.isNotBlank() && problem == null, modifier = Modifier.weight(1.4f).testTag("btn_save_wallet"))
        }
    }
}


// ---------------------------------------------------------------------------------------------
// Tab Akun: sama dengan Rekening pribadi (tumpukan kartu bank, saldo awal, jenis, arsip), isinya dompet bersama
// ---------------------------------------------------------------------------------------------

/** Id Long stabil untuk kartu (komponen rekening pribadi memakai id Long). */
internal fun walletKey(id: String): Long = (id.hashCode().toLong() and 0x7fffffffL) + 1

@Composable
private fun CoupleAccountsView(
    wallets: List<CoupleWallet>, transactions: List<SharedTransaction>,
    onRecord: (walletName: String) -> Unit,
    onSave: (id: String?, name: String, initialBalance: Long, type: String, icon: String, archived: Boolean) -> Unit,
    onDelete: (String) -> Unit,
    holdings: List<com.example.data.model.CoupleHolding>,
    onSaveHolding: (id: String?, kind: String, symbol: String, name: String, qty: String, avgCost: Long) -> Unit,
    onDeleteHolding: (String) -> Unit
) {
    var segment by rememberSaveable { mutableIntStateOf(0) }
    // Aset investasi bersama memakai komponen aset pribadi (id Long stabil dari id dokumen)
    val holdingEntities = holdings.map { com.example.moneymanager.HoldingEntity(walletKey(it.id), it.kind, it.symbol, it.name, it.qty, it.avgCost) }
    val priceKeys = if (holdingEntities.isEmpty()) com.example.moneymanager.Holdings.TICKER_DEFAULT else holdingEntities.map { com.example.moneymanager.Holdings.priceKey(it) }
    val prices = com.example.moneymanager.rememberLivePrices(priceKeys)
    val market = com.example.moneymanager.Holdings.total(holdingEntities, prices.quotes)
    var holdingNew by remember { mutableStateOf(false) }
    var holdingSheet by remember { mutableStateOf<com.example.moneymanager.HoldingEntity?>(null) }
    if (holdingNew || holdingSheet != null) {
        val ex = holdingSheet
        val close = { holdingNew = false; holdingSheet = null }
        com.example.moneymanager.HoldingSheet(
            existing = ex, onDismiss = close,
            onSave = { k, sym, n, q, avg -> onSaveHolding(ex?.let { e -> holdings.firstOrNull { walletKey(it.id) == e.id }?.id }, k, sym, n, q, avg); close() },
            onDelete = { ex?.let { e -> holdings.firstOrNull { walletKey(it.id) == e.id }?.let { h -> onDeleteHolding(h.id) } }; close() }
        )
    }
    fun signed(t: SharedTransaction) = if (t.type == "INCOME") t.amount.toLong() else -t.amount.toLong()
    val day = 86_400_000L
    val now = System.currentTimeMillis()
    val byName = transactions.groupBy { it.wallet }
    fun balanceOf(w: CoupleWallet) = w.initialBalance + byName[w.name].orEmpty().sumOf { signed(it) }
    fun entity(w: CoupleWallet) = com.example.moneymanager.AccountEntity(walletKey(w.id), w.name, w.initialBalance, w.archived, w.type, w.icon)
    var showArchived by rememberSaveable { mutableStateOf(false) }
    // null = tertutup; id kosong = dompet baru; selain itu ubah dompet itu
    var dialogFor by remember { mutableStateOf<String?>(null) }
    // Rincian rekening (saldo, saldo awal, riwayat) seperti di ruang pribadi
    var detailFor by remember { mutableStateOf<String?>(null) }
    // Ubah Rekening di rincian: formulir dompet ini terbuka di atas rincian, rincian tetap terbuka setelah disimpan
    detailFor?.let { id ->
        wallets.firstOrNull { it.id == id }?.let { w ->
            CoupleWalletDetailSheet(w, transactions, onEdit = { dialogFor = id }, onDismiss = { detailFor = null })
        }
    }
    val shown = wallets.filter { it.archived == showArchived }
    val cards = shown.map { entity(it) to balanceOf(it) }
    val stats = shown.associate { w ->
        val list = byName[w.name].orEmpty()
        val weekOut = list.filter { it.type != "INCOME" && it.dateMillis >= now - 7 * day }.sumOf { it.amount.toLong() }
        // saldo akhir tiap hari selama 30 hari terakhir
        val before = w.initialBalance + list.filter { it.dateMillis < now - 29 * day }.sumOf { signed(it) }
        var run = before
        val spark = (29 downTo 0).map { d ->
            val from = now - (d + 1) * day; val to = now - d * day
            run += list.filter { it.dateMillis in from until to || (d == 0 && it.dateMillis > to) }.sumOf { signed(it) }
            run
        }
        walletKey(w.id) to com.example.moneymanager.CardStats(weekOut, spark)
    }
    val activeTotal = wallets.filter { !it.archived }.sumOf { balanceOf(it) }

    dialogFor?.let { id ->
        val existing = wallets.firstOrNull { it.id == id }
        com.example.moneymanager.AccountDialog(
            existing = existing?.let { entity(it) },
            otherNames = wallets.filter { it.id != id }.map { it.name },
            onDismiss = { dialogFor = null },
            onSave = { name, init, type, icon, _ -> onSave(existing?.id, name, init, type, icon, existing?.archived ?: false); dialogFor = null },
            creditEnabled = false,
            onArchiveToggle = { existing?.let { onSave(it.id, it.name, it.initialBalance, it.type, it.icon, !it.archived) }; dialogFor = null; detailFor = null },
            onDelete = { existing?.let { onDelete(it.id) }; dialogFor = null; detailFor = null }
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("couple_tab_accounts"),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            com.example.moneymanager.ScreenHeader(title = tr("Rekening bersama"), subtitle = tr("Kartu dan saldo dompet berdua"))
        }
        item {
            com.example.moneymanager.OkxSegmentedTabs(
                selectedTab = segment, onTabSelected = { segment = it },
                tabs = listOf(tr("Rekening ({0})", wallets.count { !it.archived }), tr("Investasi ({0})", holdings.size)),
                modifier = Modifier.testTag("couple_account_segments")
            )
        }
        if (segment == 1) {
            item {
                com.example.moneymanager.AssetSubtotal(tr("Total investasi"), market, "📈", null, com.example.moneymanager.Holdings.totalPnl(holdingEntities, prices.quotes))
            }
            item(key = "couple_holdings") {
                com.example.moneymanager.HoldingsSection(holdingEntities, prices, priceKeys, onAdd = { holdingNew = true }, onEdit = { holdingSheet = it })
            }
            return@LazyColumn
        }
        item {
            com.example.moneymanager.AccountStackHeader(
                count = wallets.count { !it.archived }, total = activeTotal, filterOn = showArchived,
                onFilter = { showArchived = !showArchived }, onAdd = { dialogFor = "" },
                filterLabel = if (showArchived) tr("Arsip ✓") else tr("Arsip")
            )
        }
        item {
            if (cards.isEmpty()) Text(
                if (showArchived) tr("Belum ada dompet diarsipkan") else tr("Belum ada dompet. Ketuk Tambah."),
                color = appTextDim(), fontSize = 13.sp
            ) else com.example.moneymanager.AccountCardStack(
                accounts = cards, stats = stats,
                onRecord = { onRecord(it.name) },
                onTransfer = {},
                onOpen = { acc, _ -> detailFor = wallets.firstOrNull { walletKey(it.id) == acc.id }?.id },
                showTransfer = false
            )
        }
    }
}
