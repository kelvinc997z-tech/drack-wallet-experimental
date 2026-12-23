package com.example.moneymanager

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun AccChips(s: UiState, selected: Long?, onPick: (Long) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        s.accounts.forEach { (a, _) ->
            val at = AccountType.from(a.type)
            FilterChip(
                selected = selected == a.id,
                onClick = { onPick(a.id) },
                label = { Text(a.name) },
                leadingIcon = { AccountLogo(a, size = 16.dp, tint = if (selected == a.id) Sky else Dim) },
                colors = appFilterChipColors(),
                border = appFilterChipBorder(selected == a.id)
            )
        }
    }
}

@Composable
private fun AmountField(amount: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = amount, onValueChange = { onChange(it.filter(Char::isDigit).take(12)) },
    label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    supportingText = { Text((amount.toLongOrNull() ?: 0L).rp()) },
    colors = appFieldColors(),
    shape = AppFieldShape
)

@Composable
fun AddTxSheet(s: UiState, vm: MainViewModel, onDone: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var type by rememberSaveable { mutableIntStateOf(0) }            // 0 keluar, 1 masuk, 2 transfer
    var amount by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf(s.accounts.firstOrNull()?.first?.id) }
    var to by rememberSaveable { mutableStateOf(s.accounts.getOrNull(1)?.first?.id) }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var dateMillis by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }

    val amt = amount.toLongOrNull() ?: 0L
    val ok = amt > 0 && from != null && if (type == 2) (to != null && from != to) else cat != null

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(tr("Tambah Transaksi"), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(tr("Pengeluaran"), tr("Pemasukan"), tr("Transfer")).forEachIndexed { i, l ->
                FilterChip(selected = type == i, onClick = { type = i; cat = null }, label = { Text(l) }, colors = appFilterChipColors(), border = appFilterChipBorder(type == i))
            }
        }
        if (type != 2) VoiceEntryButton { v ->
            type = if (v.income) 1 else 0
            if (v.amount > 0) amount = v.amount.toString()
            cat = matchVoiceCategory(v.category, CATEGORIES.filter { it.income == v.income }) { it.name }?.id
            note = v.title.take(100)
        }
        if (type == 0) ScanReceiptButton { r ->
            amount = r.total.toString()
            matchReceiptCategory(r.category, CATEGORIES.filter { !it.income }, { it.name }, (listOf(r.merchant) + r.items).joinToString(" "))?.let { cat = it.id }
            note = (listOf(r.merchant) + r.items.take(3)).filter { it.isNotBlank() }.joinToString(" · ").take(100)
            receiptDateMillis(r.date)?.let { dateMillis = it }
        }
        AmountField(amount, tr("Nominal (Rp)")) { amount = it }
        Text(if (type == 2) tr("Dari akun") else tr("Akun"), color = Dim, fontSize = 12.sp)
        AccChips(s, from) { from = it }
        if (type == 2) {
            Text(tr("Ke akun"), color = Dim, fontSize = 12.sp)
            AccChips(s, to) { to = it }
            if (from == to) Text(tr("Akun asal dan tujuan harus berbeda"), color = appExpenseColor(), fontSize = 12.sp)
        } else {
            Text(tr("Kategori"), color = Dim, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CATEGORIES.filter { it.income == (type == 1) }) { c ->
                    FilterChip(selected = cat == c.id, onClick = { cat = c.id }, label = { Text(c.name) }, colors = appFilterChipColors(), border = appFilterChipBorder(cat == c.id))
                }
            }
            OutlinedTextField(note, { note = it }, label = { Text(tr("Catatan (opsional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = appFieldColors(), shape = AppFieldShape)
        }

        // Date selection
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val localDate = java.time.Instant.ofEpochMilli(dateMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            val formattedDate = localDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", I18n.locale))
            Text(tr("Tanggal: {0}", formattedDate), color = Ink, fontSize = 12.sp)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Sky.copy(alpha = 0.15f))
                    .clickable {
                        val c = java.util.Calendar.getInstance()
                        c.timeInMillis = dateMillis
                        android.app.DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val cal = java.util.Calendar.getInstance()
                                cal.set(y, m, d)
                                dateMillis = cal.timeInMillis
                            },
                            c.get(java.util.Calendar.YEAR),
                            c.get(java.util.Calendar.MONTH),
                            c.get(java.util.Calendar.DAY_OF_MONTH)
                        ).show()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Pilih Tanggal"), color = Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    AppIcon("📅", tint = Sky, size = 13.dp)
                }
            }
        }

        if (!ok) Text(
            when {
                amt <= 0 -> tr("Isi nominal dulu.")
                from == null -> tr("Pilih akun dulu.")
                type == 2 && to == null -> tr("Pilih akun tujuan dulu.")
                type == 2 -> tr("Akun asal dan tujuan harus berbeda")
                else -> tr("Pilih kategori dulu.")
            }, color = Dim, fontSize = 12.sp
        )
        Button(
            enabled = ok, modifier = Modifier.fillMaxWidth().height(AppButtonHeight),
            shape = AppButtonShape,
            colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton),
            onClick = {
                if (type == 2) {
                    vm.transfer(from!!, to!!, amt, dateMillis, note)
                } else {
                    val resolvedType = if (type == 1 || (cat != null && categoryOf(cat!!).income)) TxType.IN else TxType.OUT
                    vm.addTx(from!!, cat!!, amt, resolvedType, note, dateMillis)
                }
                onDone()
            }
        ) { Text(tr("Simpan Transaksi"), fontWeight = FontWeight.Bold) }
    }
}

/** mode: "new", "in" (setor), "out" (tarik) */
@Composable
fun PocketSheet(s: UiState, vm: MainViewModel, mode: String, pocket: PocketUi?, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var acc by remember { mutableStateOf(s.accounts.firstOrNull()?.first?.id) }
    val amt = amount.toLongOrNull() ?: 0L
    val tooMuch = mode == "out" && pocket != null && amt > pocket.available
    val ok = when (mode) {
        "new" -> name.isNotBlank()
        else -> amt > 0 && acc != null && !tooMuch
    }
    val title = when (mode) { "new" -> tr("Kantong Baru"); "in" -> tr("Setor ke {0}", pocket?.p?.name); else -> tr("Tarik dari {0}", pocket?.p?.name) }

    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (mode == "new") OutlinedTextField(name, { name = it }, label = { Text(tr("Nama kantong")) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = appFieldColors(), shape = AppFieldShape)
        if (mode == "new") IconChoiceRow(icon = icon, fallbackIcon = "🐖", tint = Mint, onChange = { icon = it })
        AmountField(amount, if (mode == "new") tr("Target (Rp, opsional)") else tr("Nominal (Rp)")) { amount = it }
        if (mode != "new") {
            Text(if (mode == "in") tr("Dari rekening") else tr("Ke rekening"), color = Dim, fontSize = 12.sp)
            AccChips(s, acc) { acc = it }
        }
        if (tooMuch) Text(tr("Saldo kantong tidak cukup (tersedia {0})", pocket!!.available.rp()), color = appExpenseColor(), fontSize = 12.sp)
        Button(
            enabled = ok, modifier = Modifier.fillMaxWidth().height(AppButtonHeight),
            shape = AppButtonShape,
            colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton),
            onClick = {
                if (mode == "new") vm.addPocket(name, amt, icon) else vm.movePocket(pocket!!.p, acc!!, amt, mode == "in")
                onDone()
            }
        ) { Text(tr("Simpan"), fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun AccountDetailSheet(
    account: AccountEntity,
    balance: Long,
    s: UiState,
    vm: MainViewModel,
    onEditAccount: () -> Unit = {},
    onDone: () -> Unit
) {
    // Selalu tampilkan data terbaru rekening ini (mis. setelah diubah lewat tombol Ubah Rekening di bawah)
    val live = (s.accounts + s.archivedAccounts).firstOrNull { it.first.id == account.id }
    @Suppress("NAME_SHADOWING") val account = live?.first ?: account
    @Suppress("NAME_SHADOWING") val balance = live?.second ?: balance
    // Ubah Rekening langsung membuka formulir rekening INI di atas lembar detail (bukan daftar Kelola Rekening);
    // setelah disimpan, lembar detail tetap terbuka dengan data baru. Diarsipkan atau dihapus: lembar ditutup.
    var editingAccount by remember { mutableStateOf(false) }
    val creditCards by vm.creditCards.collectAsState()
    if (editingAccount) AccountDialog(
        existing = account,
        otherNames = (s.accounts + s.archivedAccounts).map { it.first.name }.filter { !it.equals(account.name, true) },
        onDismiss = { editingAccount = false },
        onSave = { name, init, type, icon, cr -> vm.updateAccount(account.id, name, init, type, icon, cr); editingAccount = false },
        existingCard = creditCards.firstOrNull { it.accountId == account.id },
        onArchiveToggle = { vm.setAccountArchived(account.id, !account.isArchived); editingAccount = false; onDone() },
        onDelete = { vm.deleteAccount(account.id); editingAccount = false; onDone() }
    )
    val allDbTxs by vm.allTransactions.collectAsState()
    var viewAllTime by remember { mutableStateOf(false) } // false: bulan terpilih, true: semua di database
    var editingTx by remember { mutableStateOf<TxEntity?>(null) }
    editingTx?.let { et -> EditTransactionSheet(tx = et, s = s, vm = vm, onDismiss = { editingTx = null }) }

    val accountTxs = remember(viewAllTime, s.monthTx, allDbTxs, account.id) {
        val baseList = if (viewAllTime) allDbTxs else s.monthTx
        baseList.filter { it.accountId == account.id }
    }
    val totalIn = remember(accountTxs) {
        accountTxs.filter { it.type == TxType.IN }.sumOf { it.amount }
    }
    val totalOut = remember(accountTxs) {
        accountTxs.filter { it.type == TxType.OUT }.sumOf { it.amount }
    }
    val accType = AccountType.from(account.type)

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountLogo(account, size = 22.dp)
                    Text(account.name, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Sky.copy(alpha = 0.2f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(tr("Jenis: {0}", accType.title), color = NavInk.legible(Sky, 0.2f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Hairline.copy(alpha = 0.08f))
                    .border(1.dp, Hairline.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                    .clickable { editingAccount = true }
                    .testTag("account_detail_edit")
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(tr("Ubah Rekening"), color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Summary Card
        GlassCard(Modifier.fillMaxWidth()) {
            Text(tr("Saldo Saat Ini"), color = Dim, fontSize = 11.sp)
            Text(balance.rp(), color = if (balance >= 0) appIncomeColor() else appExpenseColor(), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(tr("Saldo Awal"), color = Dim, fontSize = 10.sp)
                    Text(account.initialBalance.rp(), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(tr("Tercatat di Database"), color = Dim, fontSize = 10.sp)
                    val allCount = allDbTxs.count { it.accountId == account.id }
                    Text(tr("{0} transaksi total", allCount), color = Sky, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(dotShort(tr("Total Masuk: + {0}", totalIn.rp())), color = appIncomeColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text(dotShort(tr("Total Keluar: - {0}", totalOut.rp())), color = appExpenseColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Judul riwayat dengan jarak lega dari kartu saldo; rentang dipilih lewat satu tombol bermenu di kanan
        HistoryHeader(tr("Riwayat Transaksi"), allTime = viewAllTime) { viewAllTime = it }

        if (accountTxs.isEmpty()) {
            EmptyState(
                icon = "🧾",
                title = if (viewAllTime) tr("Belum ada transaksi tersimpan untuk rekening ini di database")
                        else tr("Belum ada transaksi di bulan ini. Pilih 'Semua waktu' di kanan atas untuk melihat riwayat lengkap.")
            )
        } else {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                accountTxs.take(30).forEach { t ->
                    TxRow(t = t, accountName = account.name, onEdit = { editingTx = t }) {
                        vm.deleteTx(t)
                    }
                }
            }
        }

        AppPrimaryButton(text = tr("Tutup"), onClick = onDone, modifier = Modifier.fillMaxWidth())
    }
}


/**
 * Judul riwayat di rincian rekening: jarak lega dari kartu di atasnya, judul di kiri, dan satu tombol rentang
 * ("Bulan ini" / "Semua waktu") dengan panah menu di kanan. Judul memendek sendiri bila layar sempit,
 * jadi keduanya tidak pernah bertabrakan.
 */
@Composable
fun HistoryHeader(title: String, allTime: Boolean, onChange: (Boolean) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 12.dp)) { SectionTitle(title, scrim = false) }
        Box {
            Row(
                Modifier.chipSurface(true, Sky)
                    .pressScale(onClick = { menu = true })
                    .semantics { role = androidx.compose.ui.semantics.Role.DropdownList; contentDescription = tr("Rentang riwayat: {0}", if (allTime) tr("Semua waktu") else tr("Bulan Ini")) }
                    .testTag("history_range")
                    .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(if (allTime) tr("Semua waktu") else tr("Bulan Ini"), color = chipLabel(true, Sky), fontSize = AppType.label, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = chipLabel(true, Sky), modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = DialogSurface) {
                DropdownMenuItem(text = { Text(tr("Bulan Ini"), fontWeight = if (!allTime) FontWeight.Bold else FontWeight.Normal) }, modifier = Modifier.testTag("history_range_month"), onClick = { menu = false; onChange(false) })
                DropdownMenuItem(text = { Text(tr("Semua waktu"), fontWeight = if (allTime) FontWeight.Bold else FontWeight.Normal) }, modifier = Modifier.testTag("history_range_all"), onClick = { menu = false; onChange(true) })
            }
        }
    }
}
