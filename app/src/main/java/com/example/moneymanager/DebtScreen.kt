package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Label dibaca saat tampil (bukan saat kelas dimuat), agar ikut berganti bila bahasa diubah
private enum class DebtFilter(private val key: String) {
    ALL("Semua"), DEBT("Utang"), LEND("Piutang"), SETTLED("Lunas");
    val label: String get() = tr(key)
}

private val DebtViolet = Color(0xFFA78BFA)

/**
 * Utang & Piutang: daftar pinjaman ke/dari orang lain dengan nama, rekening, tanggal & jam.
 * Geser baris untuk memunculkan tombol Ubah dan Hapus, ketuk tombol status untuk menandai lunas.
 */
@Composable
fun DebtScreen(s: UiState, vm: MainViewModel, onBack: () -> Unit) {
    val debts by vm.debts.collectAsState()
    val entries by vm.debtEntries.collectAsState()
    var entryFor by remember { mutableStateOf<Pair<DebtEntity, String>?>(null) } // catatan + jenis entri (PAY/ADD)
    var filter by remember { mutableStateOf(DebtFilter.ALL) }
    var editing by remember { mutableStateOf<DebtEntity?>(null) }
    var creatingType by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<DebtEntity?>(null) }

    val active = debts.filter { !it.isSettled }
    val totalDebt = active.filter { it.isDebt }.sumOf { it.remainingOf(entries) }
    val totalLend = active.filter { !it.isDebt }.sumOf { it.remainingOf(entries) }
    val shown = when (filter) {
        DebtFilter.ALL -> debts.sortedWith(compareBy<DebtEntity> { it.isSettled }.thenByDescending { it.date })
        DebtFilter.DEBT -> active.filter { it.isDebt }
        DebtFilter.LEND -> active.filter { !it.isDebt }
        DebtFilter.SETTLED -> debts.filter { it.isSettled }.sortedByDescending { it.settledAt ?: it.date }
    }
    val accountNames = remember(s.accounts, s.archivedAccounts) {
        (s.accounts + s.archivedAccounts).associate { it.first.id to it.first.name }
    }
    val accountBalances = remember(s.accounts, s.archivedAccounts) {
        (s.accounts + s.archivedAccounts).associate { it.first.id to it.second }
    }
    val now = System.currentTimeMillis()

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("debt_screen"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ScreenHeader(
                title = tr("Utang & Piutang"),
                subtitle = tr("Catat pinjaman lengkap dengan rekening, tanggal & jam"),
                onBack = onBack
            )
        }

        // Ringkasan
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DebtSummaryCard(
                    title = tr("Utang Aktif"), subtitle = tr("Saya harus bayar"), amount = totalDebt,
                    count = active.count { it.isDebt }, accent = appIncomeColor(), icon = "↙",
                    modifier = Modifier.weight(1f).testTag("debt_summary_debt"),
                    onClick = { filter = DebtFilter.DEBT }
                )
                DebtSummaryCard(
                    title = tr("Piutang Aktif"), subtitle = tr("Orang lain harus bayar"), amount = totalLend,
                    count = active.count { !it.isDebt }, accent = appExpenseColor(), icon = "↗",
                    modifier = Modifier.weight(1f).testTag("debt_summary_lend"),
                    onClick = { filter = DebtFilter.LEND }
                )
            }
        }
        item {
            // Warna tombol mengikuti arus uang ke rekening: utang = masuk (hijau), piutang = keluar (merah)
            val net = totalLend - totalDebt
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Posisi bersih"), color = appTextDim(), fontSize = 11.sp)
                        Text(
                            (if (net >= 0) "+ " else "- ") + kotlin.math.abs(net).rp(),
                            color = when { net > 0 -> appExpenseColor(); net < 0 -> appIncomeColor(); else -> appTextDim() }, // ikut warna Lend (merah) / Debt (hijau)
                            fontSize = 18.sp, fontWeight = FontWeight.Bold
                        )
                        FitLine(
                            if (net >= 0) tr("Piutang lebih besar dari utang") else tr("Utang lebih besar dari piutang"),
                            color = appTextDim(), fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DebtAddButton(tr("+ Utang"), appIncomeColor(), Modifier.testTag("btn_add_debt")) { creatingType = DEBT_TYPE_DEBT }
                        DebtAddButton(tr("+ Piutang"), appExpenseColor(), Modifier.testTag("btn_add_lend")) { creatingType = DEBT_TYPE_LEND }
                    }
                }
            }
        }

        // Filter
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DebtFilter.entries.forEach { f ->
                    val count = when (f) {
                        DebtFilter.ALL -> debts.size
                        DebtFilter.DEBT -> active.count { it.isDebt }
                        DebtFilter.LEND -> active.count { !it.isDebt }
                        DebtFilter.SETTLED -> debts.count { it.isSettled }
                    }
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text("${f.label} ($count)") },
                        colors = appFilterChipColors(),
                        border = appFilterChipBorder(filter == f),
                        modifier = Modifier.testTag("debt_filter_${f.name.lowercase()}")
                    )
                }
            }
        }

        if (shown.isEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(DebtViolet.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) { AppIcon("🤝", tint = DebtViolet, size = 26.dp) }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            when (filter) {
                                DebtFilter.SETTLED -> tr("Belum ada yang lunas")
                                DebtFilter.DEBT -> tr("Tidak ada utang aktif")
                                DebtFilter.LEND -> tr("Tidak ada piutang aktif")
                                DebtFilter.ALL -> tr("Belum ada catatan utang & piutang")
                            },
                            color = appTextPrimary(), fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            tr("Ketuk \"+ Utang\" saat meminjam uang, atau \"+ Piutang\" saat meminjamkan uang."),
                            color = appTextDim(), fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            item {
                Text(tr("Geser baris ke kiri atau kanan untuk Ubah dan Hapus"), color = appTextDim(), fontSize = 11.sp, modifier = Modifier.themeScrim(10.dp, 4.dp))
            }
            items(shown, key = { it.id }) { d ->
                SwipeToDeleteRow(
                    onDeleteRequest = { confirmDelete = d },
                    onEditRequest = { editing = d },
                    modifier = Modifier.testTag("debt_row_${d.id}")
                ) {
                    DebtRow(
                        d = d,
                        total = d.totalOf(entries),
                        paid = d.paidOf(entries),
                        remaining = d.remainingOf(entries),
                        onPay = { entryFor = d to DEBT_ENTRY_PAY },
                        onIncrease = { entryFor = d to DEBT_ENTRY_ADD },
                        accountName = d.accountId?.let { accountNames[it] },
                        accountBalance = d.accountId?.let { accountBalances[it] },
                        overdue = !d.isSettled && d.dueDate != null && d.dueDate < now,
                        onClick = { editing = d },
                        onToggleSettled = { vm.setDebtSettled(d.id, !d.isSettled) }
                    )
                }
            }
        }
    }

    creatingType?.let { t ->
        DebtEditorSheet(existing = null, initialType = t, s = s, vm = vm, entries = emptyList(), accountNames = accountNames, onDismiss = { creatingType = null })
    }
    editing?.let { d ->
        // Ambil versi terbaru (status lunas bisa berubah setelah pembayaran)
        val live = debts.firstOrNull { it.id == d.id } ?: d
        DebtEditorSheet(
            existing = live, initialType = live.type, s = s, vm = vm,
            entries = entries.filter { it.debtId == live.id }.sortedByDescending { it.date },
            accountNames = accountNames,
            onDismiss = { editing = null }
        )
    }
    entryFor?.let { (d, kind) ->
        val live = debts.firstOrNull { it.id == d.id } ?: d
        DebtEntrySheet(
            debt = live, kind = kind, remaining = live.remainingOf(entries),
            s = s, vm = vm, onDismiss = { entryFor = null }
        )
    }
    confirmDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Hapus {0}?", if (d.isDebt) "utang" else "piutang")) },
            text = {
                Text(
                    "${d.personName} · ${d.totalOf(entries).rp()}" +
                        if (d.linkedTxId != null || d.settleTxId != null || entries.any { it.debtId == d.id && it.txId != null }) tr("\n\nTransaksi saldo rekening yang dibuat untuk catatan ini juga ikut dihapus.") else "",
                    color = appTextDim(), fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.deleteDebt(d.id); confirmDelete = null }) {
                    Text(tr("Hapus"), color = appExpenseColor(), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(tr("Batal"), color = Dim) } }
        )
    }
}

@Composable
private fun DebtSummaryCard(
    title: String,
    subtitle: String,
    amount: Long,
    count: Int,
    accent: Color,
    icon: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    GlassCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) { AppIcon(icon, tint = accent, size = 15.dp) }
            Spacer(Modifier.width(8.dp))
            Text(title, color = appTextDim(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Text(amount.rp(), color = accent, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(tr("{0} catatan · {1}", count, subtitle), color = appTextDim(), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DebtAddButton(label: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .pressScale(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = NavInk.legible(accent, 0.14f), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun DebtRow(
    d: DebtEntity,
    total: Long,
    paid: Long,
    remaining: Long,
    onPay: () -> Unit,
    onIncrease: () -> Unit,
    accountName: String?,
    accountBalance: Long?,
    overdue: Boolean,
    onClick: () -> Unit,
    onToggleSettled: () -> Unit
) {
    val accent = if (d.isDebt) appIncomeColor() else appExpenseColor()
    val faded = d.isSettled
    val progress = if (total > 0) ((if (d.isSettled) total else paid).toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(
        Modifier
            .fillMaxWidth()
            .cardBase(RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(if (LocalIsDark.current) Color(0xFF1A2130).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.75f))
            .border(1.dp, if (overdue) Coral.copy(alpha = 0.55f) else Hairline.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.30f), DebtViolet.copy(alpha = 0.20f)))),
            contentAlignment = Alignment.Center
        ) {
            Text(d.personName.trim().take(1).uppercase().ifBlank { "?" }, color = accent, fontWeight = FontWeight.Black, fontSize = 17.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.personName, color = appTextPrimary().copy(alpha = if (faded) 0.6f else 1f),
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(6.dp))
                DebtBadge(if (d.isDebt) tr("Utang") else tr("Piutang"), accent)
            }
            val acc = accountName?.let { n -> " · $n" + (accountBalance?.let { b -> " (${b.rp()})" } ?: "") } ?: ""
            Text(
                "${d.date.fmtDate()} ${d.date.fmtTime()}$acc",
                color = appTextDim(), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            when {
                d.isSettled -> Text(tr("Lunas {0}", d.settledAt?.fmtDate() ?: "").trim(), color = appIncomeColor(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                d.dueDate != null -> Text(
                    (if (overdue) tr("Lewat jatuh tempo · ") else tr("Jatuh tempo ")) + d.dueDate.fmtDate(),
                    color = NavInk.legible(if (overdue) Coral else Warn), fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                )
                d.note.isNotBlank() -> Text(d.note, color = appTextDim(), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (d.isSettled) total else remaining).rp(), color = accent.copy(alpha = if (faded) 0.55f else 1f),
                fontWeight = FontWeight.Bold, fontSize = 14.sp
            )
            Text(
                if (d.isSettled) tr("lunas") else if (paid > 0 || total != d.amount) tr("sisa dari {0}", total.rp()) else tr("belum dibayar"),
                color = appTextDim(), fontSize = 11.sp
            )
        }
    }
    // Progres pembayaran
    Spacer(Modifier.height(10.dp))
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        color = if (d.isSettled) appIncomeColor() else accent,
        trackColor = Hairline.copy(alpha = 0.10f)
    )
    Spacer(Modifier.height(4.dp))
    Text(
        tr("Dibayar {0} dari {1}", (if (d.isSettled) total else paid).rp(), total.rp()),
        color = appTextDim(), fontSize = 11.sp
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!d.isSettled) {
            DebtActionChip(if (d.isDebt) tr("Bayar") else tr("Terima"), Sky, Modifier.weight(1f).testTag("btn_pay_${d.id}"), onPay)
            DebtActionChip(tr("+ Tambah"), Warn, Modifier.weight(1f).testTag("btn_increase_${d.id}"), onIncrease)
            DebtActionChip(tr("✓ Lunas"), appIncomeColor(), Modifier.weight(1f).testTag("btn_toggle_settled_${d.id}"), onToggleSettled)
            DebtActionChip(tr("Ubah"), DebtViolet, Modifier.weight(1f).testTag("btn_edit_${d.id}"), onClick)
        } else {
            DebtActionChip(tr("+ Tambah"), Warn, Modifier.weight(1f).testTag("btn_increase_${d.id}"), onIncrease)
            DebtActionChip(tr("Batalkan lunas"), appTextDim(), Modifier.weight(1f).testTag("btn_toggle_settled_${d.id}"), onToggleSettled)
            DebtActionChip(tr("Ubah"), DebtViolet, Modifier.weight(1f).testTag("btn_edit_${d.id}"), onClick)
        }
    }
    }
}

@Composable
private fun DebtActionChip(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = NavInk.legible(color, 0.14f), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** Pemilih rekening dengan saldo saat ini di bawah nama. */
@Composable
private fun AccountBalanceChips(
    accounts: List<Pair<AccountEntity, Long>>,
    selectedId: Long?,
    onSelect: (AccountEntity) -> Unit
) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        accounts.forEach { (a, balance) ->
            val sel = a.id == selectedId
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) Sky.copy(alpha = 0.18f) else Hairline.copy(alpha = 0.06f))
                    .border(1.dp, if (sel) Sky else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { onSelect(a) }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("account_chip_${a.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccountLogo(a, size = 16.dp, tint = if (sel) Sky else appTextDim())
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(a.name, color = if (sel) appTextPrimary() else appTextDim(), fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                    Text(balance.rp(), color = if (balance < 0) Coral else appTextDim(), fontSize = 11.sp)
                }
            }
        }
    }
}

/** Formulir bayar sebagian (nominal bebas) atau tambah utang/piutang. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtEntrySheet(
    debt: DebtEntity,
    kind: String,
    remaining: Long,
    s: UiState,
    vm: MainViewModel,
    onDismiss: () -> Unit
) {
    val pay = kind != DEBT_ENTRY_ADD
    var amountText by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(debt.accountId?.takeIf { id -> s.accounts.any { it.first.id == id } } ?: s.accounts.firstOrNull()?.first?.id) }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var note by remember { mutableStateOf("") }
    val amount = amountText.toLongOrNull() ?: 0L
    val accent = if (pay) Sky else Warn
    val tooMuch = pay && amount > remaining
    val valid = amount in 1..Ledger.MAX_AMOUNT && !tooMuch
    val title = when {
        pay && debt.isDebt -> tr("Bayar Utang")
        pay -> tr("Terima Pembayaran Piutang")
        debt.isDebt -> tr("Tambah Utang")
        else -> tr("Tambah Piutang")
    }
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetSurface,
        properties = ImeFirstSheetProperties
    ) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "${debt.personName} · sisa ${remaining.rp()}",
                color = appTextDim(), fontSize = 12.sp
            )

            FormLabel(tr("Jumlah"))
            Text(amount.rp(), color = if (tooMuch) Coral else accent, fontSize = 24.sp, fontWeight = FontWeight.Black)
            OutlinedTextField(
                colors = appFieldColors(),
                value = amountText,
                onValueChange = { v -> amountText = v.filter { it.isDigit() }.take(15).trimStart('0') },
                singleLine = true,
                placeholder = { Text("0") },
                leadingIcon = { Text("Rp", color = accent, fontWeight = FontWeight.Bold) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = tooMuch,
                supportingText = if (tooMuch) ({ Text(tr("Melebihi sisa {0}", remaining.rp()), color = appExpenseColor()) }) else null,
                modifier = Modifier.fillMaxWidth().testTag("debt_entry_amount_input"),
                shape = AppFieldShape
            )
            if (pay && remaining > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(remaining / 4 to "25%", remaining / 2 to "50%", remaining to tr("Semua sisa")).filter { it.first > 0 }.forEach { (amt, label) ->
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Hairline.copy(alpha = 0.08f))
                                .clickable { amountText = amt.toString() }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(label, color = Sky, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }

            FormLabel(tr("Rekening"))
            AccountBalanceChips(s.accounts, accountId) { a -> accountId = if (a.id == accountId) null else a.id }
            if (accountId == null) Text(tr("Tanpa rekening: hanya dicatat, saldo rekening tidak berubah."), color = appTextDim(), fontSize = 11.sp)
            else {
                val moneyIn = if (pay) !debt.isDebt else debt.isDebt
                Text(
                    if (moneyIn) tr("Saldo rekening terpilih bertambah {0}", amount.rp()) else tr("Saldo rekening terpilih berkurang {0}", amount.rp()),
                    color = appTextDim(), fontSize = 11.sp
                )
            }

            FormLabel(tr("Tanggal & Jam"))
            DateTimePickerRow(millis = dateMillis, onChange = { dateMillis = it })

            OutlinedTextField(
                colors = appFieldColors(),
                value = note,
                onValueChange = { note = it.take(500) },
                label = { Text(tr("Catatan")) },
                modifier = Modifier.fillMaxWidth().testTag("debt_entry_note_input"),
                shape = AppFieldShape
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(AppButtonHeight), shape = AppButtonShape) {
                    Text(tr("Batal"), color = appTextDim())
                }
                Button(
                    onClick = {
                        vm.addDebtEntry(
                            debtId = debt.id, kind = if (pay) DEBT_ENTRY_PAY else DEBT_ENTRY_ADD, amount = amount,
                            accountId = accountId, date = dateMillis, note = note, onSaved = onDismiss
                        )
                    },
                    enabled = valid,
                    modifier = Modifier.weight(1.4f).height(48.dp).testTag("btn_save_debt_entry"),
                    shape = AppButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton)
                ) { Text(tr("Simpan"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun DebtBadge(text: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 1.dp)
    ) { Text(text, color = NavInk.legible(color, 0.16f), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

/** Formulir tambah / ubah utang-piutang. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtEditorSheet(
    existing: DebtEntity?,
    initialType: String,
    s: UiState,
    vm: MainViewModel,
    entries: List<DebtEntryEntity>,
    accountNames: Map<Long, String>,
    onDismiss: () -> Unit
) {
    val key = existing?.id ?: -1L
    var isDebt by remember(key) { mutableStateOf(!initialType.equals(DEBT_TYPE_LEND, ignoreCase = true)) }
    var name by remember(key) { mutableStateOf(existing?.personName ?: "") }
    var amountText by remember(key) { mutableStateOf(existing?.amount?.toString() ?: "") }
    var accountId by remember(key) { mutableStateOf(existing?.accountId ?: s.accounts.firstOrNull()?.first?.id) }
    var dateMillis by remember(key) { mutableLongStateOf(existing?.date ?: System.currentTimeMillis()) }
    var dueDate by remember(key) { mutableStateOf(existing?.dueDate) }
    var note by remember(key) { mutableStateOf(existing?.note ?: "") }
    var pickingDue by remember { mutableStateOf(false) }

    val amount = amountText.toLongOrNull() ?: 0L
    val accountChoices = remember(s.accounts, s.archivedAccounts, existing?.accountId) {
        s.accounts + s.archivedAccounts.filter { it.first.id == existing?.accountId }
    }
    val accent = if (isDebt) appIncomeColor() else appExpenseColor()
    val valid = name.isNotBlank() && amount in 1..Ledger.MAX_AMOUNT
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetSurface,
        properties = ImeFirstSheetProperties
    ) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (existing == null) (if (isDebt) tr("Catat Utang") else tr("Catat Piutang")) else tr("Ubah {0}", if (isDebt) tr("Utang") else tr("Piutang")),
                color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold
            )

            // Jenis
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true to tr("Utang · saya meminjam"), false to tr("Piutang · saya meminjamkan")).forEach { (debt, label) ->
                    val sel = isDebt == debt
                    val c = if (debt) appIncomeColor() else appExpenseColor()
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) c.copy(alpha = 0.18f) else Hairline.copy(alpha = 0.06f))
                            .border(1.dp, if (sel) c else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable { isDebt = debt }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) c else appTextDim(), fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            OutlinedTextField(
                colors = appFieldColors(),
                value = name,
                onValueChange = { name = it.take(100) },
                label = { Text(if (isDebt) tr("Nama pemberi pinjaman") else tr("Nama peminjam")) },
                placeholder = { Text(tr("Contoh: Budi")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().testTag("debt_name_input"),
                shape = AppFieldShape
            )
            ContactPicker(name = name, vm = vm, accent = accent, onPick = { name = it })

            FormLabel(tr("Jumlah"))
            Text(amount.rp(), color = accent, fontSize = 24.sp, fontWeight = FontWeight.Black)
            OutlinedTextField(
                colors = appFieldColors(),
                value = amountText,
                onValueChange = { v -> amountText = v.filter { it.isDigit() }.take(15).trimStart('0') },
                singleLine = true,
                placeholder = { Text("0") },
                leadingIcon = { Text("Rp", color = accent, fontWeight = FontWeight.Bold) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("debt_amount_input"),
                shape = AppFieldShape
            )

            FormLabel(tr("Rekening"))
            // Memilih rekening = saldo ikut berubah; ketuk lagi untuk mengosongkan (hanya dicatat)
            AccountBalanceChips(accountChoices, accountId) { a -> accountId = if (a.id == accountId) null else a.id }
            Text(
                when {
                    accountId == null -> tr("Tanpa rekening: hanya dicatat, saldo rekening tidak berubah.")
                    isDebt -> tr("Saldo rekening ini bertambah sekarang dan berkurang saat lunas.")
                    else -> tr("Saldo rekening ini berkurang sekarang dan bertambah saat lunas.")
                },
                color = appTextDim(), fontSize = 11.sp
            )

            FormLabel(tr("Tanggal & Jam"))
            DateTimePickerRow(millis = dateMillis, onChange = { dateMillis = it })

            FormLabel(tr("Jatuh tempo (opsional)"))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerChip("📅", dueDate?.fmtDayDate() ?: tr("Tanpa jatuh tempo"), accent = Warn) { pickingDue = true }
                if (dueDate != null) {
                    TextButton(onClick = { dueDate = null }) { Text(tr("Hapus"), color = Dim, fontSize = 12.sp) }
                }
            }

            OutlinedTextField(
                colors = appFieldColors(),
                value = note,
                onValueChange = { note = it.take(500) },
                label = { Text(tr("Catatan")) },
                placeholder = { Text(tr("Contoh: Patungan tiket konser")) },
                modifier = Modifier.fillMaxWidth().testTag("debt_note_input"),
                shape = AppFieldShape
            )

            if (existing != null && entries.isNotEmpty()) {
                FormLabel(tr("Riwayat pembayaran & penambahan"))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    entries.forEach { e ->
                        // Warna mengikuti arus uang: bayar utang & tambah piutang = keluar (merah), sebaliknya masuk (hijau)
                        val c = if (e.isPayment != existing.isDebt) appIncomeColor() else appExpenseColor()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Hairline.copy(alpha = 0.05f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (if (e.isPayment) tr("Pembayaran") else tr("Penambahan")) + " · " + e.amount.rp(),
                                    color = c, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                                )
                                val acc = e.accountId?.let { accountNames[it] }?.let { " · $it" } ?: ""
                                Text(
                                    "${e.date.fmtDate()} ${e.date.fmtTime()}$acc" + (if (e.note.isNotBlank()) " · ${e.note}" else ""),
                                    color = appTextDim(), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { vm.deleteDebtEntry(e.id) }, modifier = Modifier.testTag("btn_delete_entry_${e.id}")) {
                                Text(tr("Hapus"), color = appExpenseColor(), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (existing != null) {
                OutlinedButton(
                    onClick = { vm.setDebtSettled(existing.id, !existing.isSettled); onDismiss() },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = AppButtonShape
                ) {
                    Text(
                        if (existing.isSettled) tr("Tandai belum lunas") else tr("✓ Tandai lunas"),
                        color = if (existing.isSettled) appTextDim() else appIncomeColor(),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(AppButtonHeight), shape = AppButtonShape) {
                    Text(tr("Batal"), color = appTextDim())
                }
                Button(
                    onClick = {
                        vm.saveDebt(
                            existingId = existing?.id,
                            type = if (isDebt) DEBT_TYPE_DEBT else DEBT_TYPE_LEND,
                            personName = name,
                            amount = amount,
                            accountId = accountId,
                            date = dateMillis,
                            dueDate = dueDate,
                            note = note,
                            recordToBalance = accountId != null,
                            onSaved = onDismiss
                        )
                    },
                    enabled = valid,
                    modifier = Modifier.weight(1.4f).height(48.dp).testTag("btn_save_debt"),
                    shape = AppButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton)
                ) { Text(tr("Simpan"), fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (pickingDue) {
        AppDatePickerDialog(
            initialMillis = dueDate ?: dateMillis,
            onPick = { d ->
                // Jatuh tempo disimpan sebagai akhir hari (23:59) agar baru "lewat" setelah hari itu berakhir
                dueDate = replaceTime(d.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), 23, 59)
            },
            onDismiss = { pickingDue = false },
            confirmLabel = tr("Pilih Jatuh Tempo")
        )
    }
}
