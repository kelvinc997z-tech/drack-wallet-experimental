package com.example.moneymanager

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ManualAddTxScreen(
    s: UiState,
    vm: MainViewModel,
    onBack: (() -> Unit)? = null,
    onSuccessSaved: (() -> Unit)? = null,
    onManageCategories: (() -> Unit)? = null,
    /** Tipe awal: 0 = Pengeluaran, 1 = Pemasukan, 2 = Transfer. */
    initialType: Int = 0,
    /** Rekening asal yang langsung terpilih (dari kartu rekening). */
    initialAccountId: Long? = null,
    /** Nominal dan catatan awal (dari tawaran catat notifikasi); 0 / kosong = tidak ada. Tidak menyimpan apa pun. */
    prefillAmount: Long = 0L,
    prefillNote: String = "",
    /** Mode ubah: layar yang sama, terisi data transaksi ini. Tanpa transfer, suara, kamera, atau berulang. */
    editTx: TxEntity? = null
) {
    val isEdit = editTx != null
    // Rekening aktif; dalam mode ubah ditambah rekening lama transaksi bila sudah diarsipkan
    val accts = if (editTx != null) s.accounts + s.archivedAccounts.filter { it.first.id == editTx.accountId && s.accounts.none { a -> a.first.id == it.first.id } } else s.accounts
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    // 0: Pengeluaran (OUT), 1: Pemasukan (IN), 2: Transfer (Rekening ke Rekening)
    var txTypeIndex by rememberSaveable(initialType, editTx?.id) { mutableIntStateOf(if (editTx != null) (if (editTx.type == TxType.IN) 1 else 0) else initialType.coerceIn(0, 2)) }
    var amountString by rememberSaveable(editTx?.id) { mutableStateOf(if (editTx != null) editTx.amount.toString() else if (prefillAmount > 0L) prefillAmount.toString() else "") }
    // Pilihan rekening dipertahankan saat data rekening diperbarui (mis. sinkronisasi); hanya diisi ulang
    // bila rekening yang dipilih hilang/diarsipkan atau belum ada pilihan.
    var selectedFromAccountId by rememberSaveable(editTx?.id) { mutableStateOf((editTx?.accountId ?: initialAccountId)?.takeIf { id -> accts.any { it.first.id == id } } ?: accts.firstOrNull()?.first?.id) }
    var selectedToAccountId by rememberSaveable { mutableStateOf(s.accounts.getOrNull(1)?.first?.id ?: s.accounts.firstOrNull()?.first?.id) }
    LaunchedEffect(accts) {
        val ids = accts.map { it.first.id }
        if (selectedFromAccountId !in ids) selectedFromAccountId = ids.firstOrNull()
        if (selectedToAccountId !in ids) selectedToAccountId = ids.getOrNull(1) ?: ids.firstOrNull()
    }
    var selectedCategoryId by rememberSaveable(editTx?.id) { mutableStateOf<String?>(editTx?.categoryId) }
    var note by rememberSaveable(editTx?.id) { mutableStateOf(editTx?.note ?: prefillNote.take(100)) }

    // Date selection: default to today (current time in millis)
    var selectedDateMillis by rememberSaveable(editTx?.id) { mutableStateOf(editTx?.date ?: System.currentTimeMillis()) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }

    // Recurring Transaction & Spend Limit
    val spendLimit by vm.spendLimit.collectAsState()
    var isRecurring by remember { mutableStateOf(false) }
    var recurringFrequency by remember { mutableStateOf("MONTHLY") } // "DAILY", "WEEKLY", "MONTHLY"
    var isUnlimitedRecurring by remember { mutableStateOf(true) }

    // Feedback message
    var successNotice by remember { mutableStateOf<String?>(null) }
    var doneDetail by remember { mutableStateOf<String?>(null) }
    val reduceMo = rememberReduceMotion()
    var lastNotice by remember { mutableStateOf("") }

    val amountLong = amountString.toLongOrNull() ?: 0L

    val isValid = amountLong > 0 && selectedFromAccountId != null && if (txTypeIndex == 2) {
        selectedToAccountId != null && selectedFromAccountId != selectedToAccountId
    } else {
        selectedCategoryId != null
    }

    val typeColor = when (txTypeIndex) {
        0 -> Coral
        1 -> Mint
        else -> Sky
    }

    val typeLabel = when (txTypeIndex) {
        0 -> tr("Pengeluaran")
        1 -> tr("Pemasukan")
        else -> tr("Transfer Rekening")
    }

    // Dibaca langsung dari CategoryRegistry (state) agar kategori yang baru diketik langsung muncul
    // (mode ubah: kategori lama transaksi tetap tampil walau sudah diarsipkan)
    val availableCategories = CATEGORIES.filter { it.income == (txTypeIndex == 1) } +
        (if (editTx != null) listOf(categoryOf(editTx.categoryId)).filter { it.archived && it.income == (txTypeIndex == 1) && CATEGORIES.none { c -> c.id == it.id } } else emptyList())
    // Kategori yang diketik sendiri: menyaring daftar, atau membuat kategori baru bila belum ada
    var categoryQuery by remember(txTypeIndex) { mutableStateOf("") }
    // Tekan lama kategori → hapus (bila tidak terpakai) atau arsipkan
    var longPressedCategory by remember { mutableStateOf<Category?>(null) }
    val haptic = LocalHapticFeedback.current
    val typedName = categoryQuery.trim()
    val shownCategories = if (typedName.isEmpty()) availableCategories
        else availableCategories.filter { it.name.contains(typedName, ignoreCase = true) }
    val exactMatch = availableCategories.firstOrNull { it.name.equals(typedName, ignoreCase = true) }
    var showAllCategories by remember(txTypeIndex) { mutableStateOf(false) }
    val collapsedLimit = 6
    val visibleCategories = if (typedName.isNotEmpty() || showAllCategories || shownCategories.size <= collapsedLimit) shownCategories
    else (shownCategories.take(collapsedLimit).let { top ->
        val sel = shownCategories.firstOrNull { it.id == selectedCategoryId }
        if (sel != null && top.none { it.id == sel.id }) top.dropLast(1) + sel else top
    })
    fun useTypedCategory() {
        if (typedName.isEmpty()) return
        if (exactMatch != null) { selectedCategoryId = exactMatch.id; categoryQuery = ""; return }
        vm.categoryFromTyped(typedName, income = txTypeIndex == 1) { id -> selectedCategoryId = id; categoryQuery = "" }
    }

    // Auto-select first category if current is not in list
    LaunchedEffect(txTypeIndex) {
        if (txTypeIndex != 2) {
            if (selectedCategoryId == null || availableCategories.none { it.id == selectedCategoryId }) {
                selectedCategoryId = availableCategories.firstOrNull()?.id
            }
        } else {
            selectedCategoryId = null
        }
    }

    val currentLocalDate = remember(selectedDateMillis) {
        Instant.ofEpochMilli(selectedDateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val today = remember { LocalDate.now() }
    val displayDateText = when (currentLocalDate) {
        today -> tr("Hari ini")
        today.minusDays(1) -> tr("Kemarin")
        else -> selectedDateMillis.fmtDate()
    }
    var showDetail by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0

    var saveLock by remember { mutableStateOf(false) }
    LaunchedEffect(amountString, doneDetail) { saveLock = false }
    fun save(again: Boolean) {
        if (!isValid || saveLock) return
        saveLock = true
        if (editTx != null) {
            vm.updateTx(editTx.copy(
                accountId = selectedFromAccountId!!, categoryId = selectedCategoryId!!, amount = amountLong,
                type = if (txTypeIndex == 1) TxType.IN else TxType.OUT, note = note.trim(), date = selectedDateMillis
            ))
            onSuccessSaved?.invoke()
            return
        }
        if (txTypeIndex == 2) {
            vm.transfer(from = selectedFromAccountId!!, to = selectedToAccountId!!, amount = amountLong, date = selectedDateMillis, note = note)
        } else {
            val nextDateMillis = if (isRecurring) {
                val localDt = Instant.ofEpochMilli(selectedDateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                val nextDt = when (recurringFrequency) {
                    "DAILY" -> localDt.plusDays(1)
                    "WEEKLY" -> localDt.plusWeeks(1)
                    else -> localDt.plusMonths(1)
                }
                nextDt.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } else null
            vm.addTx(
                acc = selectedFromAccountId!!, cat = selectedCategoryId!!, amount = amountLong,
                type = if (txTypeIndex == 1) TxType.IN else TxType.OUT, note = note, date = selectedDateMillis,
                isRecurring = isRecurring, recurringFrequency = if (isRecurring) recurringFrequency else null,
                nextRecurringDate = nextDateMillis, isUnlimitedRecurring = if (isRecurring) isUnlimitedRecurring else true
            )
        }
        val catName = if (txTypeIndex == 2) tr("Transfer") else categoryOf(selectedCategoryId!!).name
        val recurringSuffix = if (isRecurring && txTypeIndex != 2) " (Berulang ${if (isUnlimitedRecurring) "♾️ " else ""}$recurringFrequency)" else ""
        successNotice = tr("Transaksi {0} {1}{2} berhasil disimpan!", catName, amountLong.rp(), recurringSuffix)
        amountString = ""; note = ""; isRecurring = false
        lastNotice = successNotice.orEmpty()
        if (again) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
        coroutineScope.launch { delay(2500); successNotice = null }
        if (!again) { if (reduceMo) onSuccessSaved?.invoke() else doneDetail = "$catName · ${amountLong.rp()}" }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) {
        // Header: tutup, judul, suara, kamera
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).themeScrim(4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onBack != null) QuickRoundButton(Icons.Default.Close, tr("Tutup"), "btn_close_add_tx") { onBack() } else Spacer(Modifier.size(40.dp))
            Text(if (isEdit) tr("Ubah Transaksi") else tr("Catat transaksi"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            if (!isEdit && txTypeIndex != 2) VoiceEntryButton(compact = true) { v ->
                txTypeIndex = if (v.income) 1 else 0
                if (v.amount > 0) amountString = v.amount.toString()
                selectedCategoryId = matchVoiceCategory(v.category, CATEGORIES.filter { it.income == v.income }) { it.name }?.id
                note = v.title.take(100)
            }
            if (!isEdit && txTypeIndex == 0) ScanReceiptButton(compact = true) { r ->
                amountString = r.total.toString()
                matchReceiptCategory(r.category, CATEGORIES.filter { !it.income }, { it.name }, (listOf(r.merchant) + r.items).joinToString(" "))?.let { selectedCategoryId = it.id }
                note = (listOf(r.merchant) + r.items.take(3)).filter { it.isNotBlank() }.joinToString(" · ").take(100)
                receiptDateMillis(r.date)?.let { selectedDateMillis = it }
            }
            if (isEdit) QuickRoundButton(Icons.Default.Delete, tr("Hapus"), "btn_delete_edit_tx") { vm.deleteTx(editTx!!); onSuccessSaved?.invoke() }
            else if (txTypeIndex == 2) Spacer(Modifier.size(40.dp))
        }

        Column(
            Modifier.weight(1f).verticalScroll(scrollState).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = successNotice != null,
                enter = if (reduceMo) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220, easing = EaseOutEntrance)) { -it / 2 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) + androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(220, easing = EaseOutEntrance)),
                exit = if (reduceMo) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) + androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(180, easing = EaseInOutMove))
            ) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Mint.copy(alpha = 0.14f)).padding(12.dp).testTag("success_notice"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = tr("Berhasil"), tint = appIncomeColor(), modifier = Modifier.size(22.dp))
                    Text(successNotice ?: lastNotice, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }

            QuickTabs(if (isEdit) listOf(tr("Pengeluaran"), tr("Pemasukan")) else listOf(tr("Pengeluaran"), tr("Pemasukan"), tr("Transfer")), txTypeIndex, { txTypeIndex = it }, "type_toggle_")

            // Nominal besar di tengah
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
              Column(Modifier.themeScrim(28.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Jumlah"), color = Dim, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                val amountTone by androidx.compose.animation.animateColorAsState(
                    if (amountLong > 0) (if (txTypeIndex == 1) appIncomeColor() else Ink) else Dim.copy(alpha = 0.55f),
                    androidx.compose.animation.core.tween(if (reduceMo) 0 else 200), label = "amountTone"
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Nominal panjang (mis. Rp500.000.000.000) mengecil supaya tetap satu baris di dalam kartu
                    androidx.compose.foundation.text.BasicText(
                        "Rp ${if (amountLong > 0) java.text.NumberFormat.getIntegerInstance(Locale("id", "ID")).format(amountLong) else "0"}",
                        style = androidx.compose.ui.text.TextStyle(color = amountTone, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, fontFamily = displayFont(), letterSpacing = (-1).sp),
                        maxLines = 1, softWrap = false,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 44.sp, stepSize = 2.sp),
                        modifier = Modifier.weight(1f, fill = false).testTag("amount_display")
                    )
                    // Tema bawaan: kursor tinta biasa, bukan warna jenis transaksi
                    Box(Modifier.padding(start = 4.dp).width(3.dp).height(38.dp).background(if (ThemeState.theme == null) Ink else typeColor))
                }
              }
            }

            // Nominal cepat: menambah ke jumlah yang sudah ada
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10L, 50L, 100L, 500L).forEach { k ->
                    val v = k * 1_000L
                    val label = tr("+{0}rb", k)
                    val desc = tr("Tambah {0} ribu rupiah", k)
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(appSubtleFill())
                            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = desc) { amountString = ((amountLong + v).coerceAtMost(999_999_999_999L)).toString() }
                            .semantics { contentDescription = desc }.testTag("quick_amount_$v"),
                        contentAlignment = Alignment.Center
                    ) { Text(label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }

            // Batas pengeluaran: satu baris ringkas
            val currentLimit = spendLimit
            if (!isEdit && txTypeIndex == 0 && currentLimit != null && currentLimit.monthlyLimit > 0) {
                val limit = currentLimit.monthlyLimit
                val projected = s.expense + amountLong
                val over = projected > limit
                val near = !over && projected >= limit * 0.85f
                val tint = if (over) Coral else if (near) Warn else Dim
                Text(
                    if (over) tr("Melewati batas bulanan {0} sebesar {1}", limit.rp(), (projected - limit).rp())
                    else tr("Sisa batas bulanan: {0}", (limit - projected).rp()),
                    color = tint, fontSize = 12.sp, fontWeight = if (over || near) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("spend_limit_warning_card")
                )
            }

            // Kategori: chip bergulir; Transfer memilih rekening tujuan
            if (txTypeIndex != 2) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chips = availableCategories.take(8).let { top ->
                        val sel = availableCategories.firstOrNull { it.id == selectedCategoryId }
                        if (sel != null && top.none { it.id == sel.id }) top.dropLast(1) + sel else top
                    }
                    chips.forEach { cat ->
                        QuickChip(cat.name, selectedCategoryId == cat.id, icon = cat.icon, iconTint = cat.color,
                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); longPressedCategory = cat },
                            onClick = { selectedCategoryId = cat.id }, modifier = Modifier.testTag("cat_${cat.id}"))
                    }
                    QuickChip(tr("Lainnya"), false, onClick = { showCategorySheet = true }, modifier = Modifier.testTag("btn_toggle_categories"))
                }
            }

            // Subkategori muncul tepat di bawah chip kategori yang dipilih
            val allSubs by vm.subcategories.collectAsState()
            val currentCategorySubs = remember(selectedCategoryId, allSubs) { allSubs.filter { it.parentCategoryId == selectedCategoryId } }
            AnimatedVisibility(visible = txTypeIndex != 2 && currentCategorySubs.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Subkategori"), color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.themeScrim(10.dp, 4.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        currentCategorySubs.forEach { sub ->
                            val picked = note.contains("[${sub.name}]")
                            QuickChip(sub.name, picked, icon = sub.displayIcon, iconTint = categoryOf(sub.parentCategoryId).color, onClick = {
                                if (picked) note = note.replace("[${sub.name}]", "").trim()
                                else {
                                    val clean = note.replace(Regex("\\[[^\\]]+\\]"), "").trim()
                                    note = if (clean.isNotBlank()) "[${sub.name}] $clean" else "[${sub.name}]"
                                }
                            }, modifier = Modifier.testTag("sub_${sub.name}"))
                        }
                    }
                }
            }

            // Rekening + tanggal
            if (txTypeIndex == 2) BankLabel(tr("Dari Rekening (Sumber)"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccountDropdown(
                    label = null, accounts = accts, selectedId = selectedFromAccountId, accent = if (txTypeIndex == 1) Mint else Sky,
                    onSelect = { selectedFromAccountId = it }, onAddAccount = { showAddAccountDialog = true },
                    tag = "dd_account_from", pill = true, modifier = Modifier.weight(1f)
                )
                QuickPill(Modifier.testTag("date_card"), onClick = { showDatePickerDialog = true }) {
                    Icon(Icons.Default.DateRange, contentDescription = tr("Pilih Tanggal Kalender"), tint = Dim, modifier = Modifier.size(18.dp))
                    Text(displayDateText, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            if (txTypeIndex == 2) {
                BankLabel(tr("Ke Rekening (Tujuan)"))
                AccountDropdown(
                    label = null, accounts = s.accounts, selectedId = selectedToAccountId, accent = Mint,
                    onSelect = { selectedToAccountId = it }, onAddAccount = { showAddAccountDialog = true },
                    tag = "dd_account_to", pill = true
                )
                if (selectedFromAccountId != null && selectedFromAccountId == selectedToAccountId) {
                    Text(tr("Rekening asal dan tujuan tidak boleh sama"), color = appExpenseColor(), fontSize = 11.sp)
                }
            }

            // Catatan
            Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(quickFill()).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
                androidx.compose.foundation.text.BasicTextField(
                    value = note, onValueChange = { note = it.take(100) }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 15.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink),
                    modifier = Modifier.weight(1f).testTag("note_input"),
                    decorationBox = { inner -> if (note.isEmpty()) Text(tr("Catatan (opsional)"), color = Dim, fontSize = 15.sp); inner() }
                )
            }

            // Detail lain + Simpan & lagi (tidak ada pada mode ubah)
            if (!isEdit) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { showDetail = !showDetail }.themeScrim(10.dp, 8.dp).testTag("btn_detail_lain"), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Detail lain"), color = Dim, fontSize = 13.sp)
                    Icon(if (showDetail) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (isValid) quickFill() else Color.Transparent)
                        .clickable(enabled = isValid) { save(again = true) }.padding(horizontal = 16.dp, vertical = 10.dp).testTag("btn_save_again"),
                    contentAlignment = Alignment.Center
                ) { Text(tr("Simpan & lagi"), color = if (isValid) Ink else Dim.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }

            AnimatedVisibility(visible = showDetail && !isEdit, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (txTypeIndex != 2) {
                        Row(Modifier.fillMaxWidth().testTag("recurring_tx_card"), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Berulang"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            AppSwitch(checked = isRecurring, onCheckedChange = { isRecurring = it }, modifier = Modifier.testTag("recurring_switch"), colors = appSwitchColors(Sky))
                        }
                        if (isRecurring) {
                            QuickTabs(listOf(tr("Harian"), tr("Mingguan"), tr("Bulanan")), listOf("DAILY", "WEEKLY", "MONTHLY").indexOf(recurringFrequency),
                                { recurringFrequency = listOf("DAILY", "WEEKLY", "MONTHLY")[it] }, "freq_i")
                            Row(Modifier.fillMaxWidth().clickable { isUnlimitedRecurring = !isUnlimitedRecurring }, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(tr("Berulang Selamanya (Unlimited)"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(tr("Otomatis ditambahkan setiap periode tanpa batas"), color = Dim, fontSize = 11.sp)
                                }
                                AppSwitch(checked = isUnlimitedRecurring, onCheckedChange = { isUnlimitedRecurring = it }, colors = appSwitchColors(Mint, OnBright))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (!imeVisible) SlideToConfirm(tr("Geser untuk simpan"), enabled = isValid, onConfirm = { save(again = false) }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("slide_to_save"))
        if (!imeVisible) QuickNumPad(
            onDigit = { d -> amountString = (amountString + d).trimStart('0').take(12) },
            onBackspace = { amountString = amountString.dropLast(1) },
            onClear = { amountString = "" },
            canSave = isValid, onSave = { save(again = false) },
            modifier = Modifier.navigationBarsPadding()
        )
    }
        doneDetail?.let { d -> SaveDoneOverlay(title = tr("Tersimpan"), detail = d) { doneDetail = null; onSuccessSaved?.invoke() } }
    }


    longPressedCategory?.let { c ->
        CategoryLongPressDialog(
            category = c, vm = vm, onDismiss = { longPressedCategory = null },
            onDeleted = { id -> if (selectedCategoryId == id) selectedCategoryId = CATEGORIES.firstOrNull { it.income == (txTypeIndex == 1) && it.id != id }?.id }
        )
    }

    // Semua kategori: cari, buat baru, pilih
    if (showCategorySheet) ModalBottomSheet(onDismissRequest = { showCategorySheet = false; categoryQuery = "" }, containerColor = SheetSurface) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            OutlinedTextField(
                colors = appFieldColors(), value = categoryQuery, onValueChange = { categoryQuery = it.take(60) }, singleLine = true,
                placeholder = { Text(tr("Cari atau ketik kategori baru"), color = Dim, fontSize = 13.sp) },
                leadingIcon = { AppIcon("🔍", tint = Dim, size = 16.dp) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { useTypedCategory(); showCategorySheet = false }),
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 14.sp), shape = AppFieldShape,
                modifier = Modifier.fillMaxWidth().testTag("input_category_typed")
            )
            if (typedName.isNotEmpty() && exactMatch == null) {
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, typeColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clickable { useTypedCategory(); showCategorySheet = false }.padding(12.dp).testTag("btn_create_typed_category"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("＋", color = typeColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(tr("Pakai kategori baru \"{0}\"", typedName), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                shownCategories.forEachIndexed { idx, cat ->
                    val sel = selectedCategoryId == cat.id
                    if (idx > 0) BankDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .combinedClickable(
                                onClick = { selectedCategoryId = cat.id; categoryQuery = ""; showCategorySheet = false },
                                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); longPressedCategory = cat }
                            ).padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(cat.color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            if (cat.icon.isNotBlank()) AppIcon(cat.icon, tint = cat.color, size = 18.dp) else Text(cat.name.take(1), color = cat.color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text(cat.name, color = Ink, fontSize = 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        BankRadio(sel, typeColor)
                    }
                }
            }
            onManageCategories?.let { m -> TextButton(onClick = { showCategorySheet = false; m() }) { Text(tr("Kelola kategori"), color = Sky) } }
        }
    }

    // Material 3 Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = if (isEdit) currentLocalDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() else selectedDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            // Mode ubah: ganti tanggalnya saja, jam & menit transaksi tetap
                            selectedDateMillis = if (isEdit) replaceDate(selectedDateMillis, Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()) else it
                        }
                        showDatePickerDialog = false
                    }
                ) {
                    Text(tr("Pilih Tanggal"), color = Sky, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text(tr("Batal"), color = Dim)
                }
            },
            colors = DatePickerDefaults.colors(
                containerColor = DialogSurface
            )
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = DialogSurface,
                    titleContentColor = Ink,
                    headlineContentColor = Ink,
                    weekdayContentColor = Dim,
                    subheadContentColor = Dim,
                    yearContentColor = Ink,
                    currentYearContentColor = Sky,
                    selectedYearContentColor = OnSky,
                    selectedYearContainerColor = Sky,
                    dayContentColor = Ink,
                    selectedDayContentColor = OnSky,
                    selectedDayContainerColor = Sky,
                    todayContentColor = Sky,
                    todayDateBorderColor = Sky
                )
            )
        }
    }

    // Quick Add Account Dialog
    if (showAddAccountDialog) {
        var newAccName by remember { mutableStateOf("") }
        var newAccInit by remember { mutableStateOf("0") }
        var newAccType by remember { mutableStateOf("BANK") }

        AlertDialog(
            onDismissRequest = { showAddAccountDialog = false },
            containerColor = DialogSurface,
            title = {
                Text(tr("Tambah Rekening Baru"), color = Ink, fontSize = AppType.dialogTitle, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(tr("Pilih Jenis Rekening:"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccountType.entries.forEach { at ->
                            val isSel = newAccType == at.name
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) Sky.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.08f))
                                    .border(1.dp, if (isSel) Sky else Hairline.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        newAccType = at.name
                                        if (newAccName.isBlank() || AccountType.entries.any { newAccName.contains(it.title, true) }) {
                                            newAccName = at.title
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    AppIcon(at.icon, tint = if (isSel) Sky else Dim, size = 14.dp)
                                    Text(at.title, color = if (isSel) Sky else Ink, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }

                    Text(tr("Preset Nama Cepat:"), color = Dim, fontSize = 11.sp)
                    val quickPresets = when (newAccType) {
                        "TUNAI" -> listOf(tr("Tunai / Kas"), tr("Dompet Fisik"), tr("Uang Saku"))
                        "EWALLET" -> listOf("GoPay", "OVO", "DANA", "ShopeePay")
                        "TABUNGAN" -> listOf(tr("Tabungan Utama"), tr("Celengan"), tr("Dana Darurat"))
                        "INVESTASI" -> listOf(tr("Bibit"), "Stockbit", tr("Logam Mulia"))
                        "KARTU_KREDIT" -> listOf(tr("Kartu Kredit BCA"), "PayLater")
                        else -> listOf(tr("Bank BCA"), tr("Bank Mandiri"), tr("Bank BRI"), tr("Bank BNI"), tr("Bank Jago"))
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPresets.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (newAccName.equals(preset, true)) Sky.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.08f))
                                    .clickable { newAccName = preset }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(preset, color = if (newAccName.equals(preset, true)) Sky else Ink, fontSize = 11.sp)
                            }
                        }
                    }
                    OutlinedTextField(
                        colors = appFieldColors(),
                        shape = AppFieldShape,
                        value = newAccName,
                        onValueChange = { newAccName = it },
                        label = { Text(tr("Nama Rekening")) },
                        placeholder = { Text(tr("Contoh: Bank BCA, Tunai, Gopay")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        colors = appFieldColors(),
                        shape = AppFieldShape,
                        value = newAccInit,
                        onValueChange = { newAccInit = it.filter(Char::isDigit).take(12) },
                        label = { Text(tr("Saldo Awal (Rp)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val initBal = newAccInit.toLongOrNull() ?: 0L
                        if (newAccName.isNotBlank()) {
                            vm.addAccount(newAccName.trim(), initBal, newAccType)
                            showAddAccountDialog = false
                        }
                    },
                    enabled = newAccName.isNotBlank()
                ) {
                    Text(tr("Simpan"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAccountDialog = false }) {
                    Text(tr("Batal"), color = Dim)
                }
            }
        )
    }
}


/** Pilih rekening: baris formulir dengan logo, nama, dan saldo tersedia; daftar lengkap dibuka saat diketuk. */
@Composable
internal fun AccountDropdown(
    label: String?,
    accounts: List<Pair<AccountEntity, Long>>,
    selectedId: Long?,
    accent: Color,
    onSelect: (Long) -> Unit,
    onAddAccount: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    /** Pil ringkas (titik warna + nama + panah) untuk layar catat cepat. */
    pill: Boolean = false
) {
    var open by remember { mutableStateOf(false) }
    val selected = accounts.firstOrNull { it.first.id == selectedId }
    Column(modifier.fillMaxWidth()) {
        if (label != null) { BankLabel(label); Spacer(Modifier.height(6.dp)) }
        Box {
            if (pill) Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(quickFill())
                    .clickable(role = androidx.compose.ui.semantics.Role.DropdownList, onClickLabel = label ?: tr("Rekening")) { open = true }
                    .padding(horizontal = 16.dp).testTag(tag),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                Text(selected?.first?.name ?: tr("+ Rekening Baru"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Dim, modifier = Modifier.size(20.dp))
            } else Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = androidx.compose.ui.semantics.Role.DropdownList, onClickLabel = label ?: tr("Rekening")) { open = true }
                    .testTag(tag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).border(1.dp, Hairline.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                    if (selected != null) AccountLogo(selected.first, size = 22.dp, tint = accent)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        selected?.first?.name ?: tr("+ Rekening Baru"),
                        color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (selected != null) Text(tr("Saldo tersedia {0}", selected.second.rp()), color = Dim, fontSize = 12.sp, maxLines = 1)
                }
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Dim)
            }
            val dark = LocalIsDark.current
            val menuBg = (ThemeState.theme?.card ?: if (dark) Color(0xFF16223C) else Color.White).copy(alpha = if (dark) 0.97f else 0.96f)
            DropdownMenu(
                expanded = open, onDismissRequest = { open = false },
                modifier = Modifier.widthIn(min = 280.dp),
                shape = RoundedCornerShape(12.dp),
                containerColor = menuBg,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, Hairline.copy(alpha = 0.16f))
            ) {
                accounts.forEach { (acc, bal) ->
                    val isSelected = acc.id == selectedId
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(acc.name, color = Ink, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal)
                                Text(bal.rp(), color = Dim, fontSize = 12.sp)
                            }
                        },
                        leadingIcon = { AccountLogo(acc, size = 20.dp, tint = if (isSelected) accent else Dim) },
                        trailingIcon = { if (isSelected) Icon(Icons.Default.Check, contentDescription = null, tint = accent) },
                        onClick = { onSelect(acc.id); open = false },
                        modifier = Modifier.heightIn(min = 52.dp)
                    )
                }
                Divider(color = Hairline.copy(alpha = 0.12f))
                DropdownMenuItem(
                    text = { Text(tr("+ Rekening Baru"), color = Sky, fontWeight = FontWeight.SemiBold) },
                    onClick = { open = false; onAddAccount() },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}
