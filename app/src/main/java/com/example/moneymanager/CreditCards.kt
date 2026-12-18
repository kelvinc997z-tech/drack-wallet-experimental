@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Isian kartu kredit dari dialog rekening: limit, tanggal jatuh tempo (0 = tidak diatur). */
data class CreditInput(val limit: Long, val dueDay: Int)

/** Pemakaian limit satu kartu. [used] = utang kartu (liabilitas), [available] bisa negatif bila melewati limit. */
data class CreditUsage(val limit: Long, val used: Long, val available: Long) {
    val over: Boolean get() = limit > 0 && used > limit
    /** 0..1 untuk bilah; tanpa limit = 0. */
    val fraction: Float get() = if (limit <= 0) 0f else (used.toFloat() / limit).coerceIn(0f, 1f)
}

/** Logika murni kartu kredit & cicilan (dites tanpa UI). */
object CreditCards {
    const val MAX_MONTHS = 60
    const val MAX_LIMIT = 100_000_000_000L

    /** Saldo kartu negatif = terpakai. Saldo positif (kelebihan bayar) tidak mengurangi liabilitas. */
    fun usage(limit: Long, balance: Long): CreditUsage {
        val used = (-balance).coerceAtLeast(0L)
        return CreditUsage(limit, used, limit - used)
    }

    /** Tanggal jatuh tempo berikutnya (hari ini dihitung); tanggal 31 di bulan pendek jatuh ke akhir bulan. */
    fun nextDue(dueDay: Int, today: LocalDate): LocalDate? {
        if (dueDay !in 1..31) return null
        fun at(ym: YearMonth) = ym.atDay(dueDay.coerceAtMost(ym.lengthOfMonth()))
        val thisMonth = at(YearMonth.from(today))
        return if (!thisMonth.isBefore(today)) thisMonth else at(YearMonth.from(today).plusMonths(1))
    }

    /** Seluruh tanggal tagihan cicilan: awal + i bulan. */
    fun dueDates(i: InstallmentEntity, zone: ZoneId): List<LocalDate> {
        val start = Instant.ofEpochMilli(i.startDate).atZone(zone).toLocalDate()
        return (0 until i.months.coerceAtLeast(0)).map { start.plusMonths(it.toLong()) }
    }

    /** Jumlah tagihan yang sudah jatuh tempo sampai hari ini (maks. [InstallmentEntity.months]). */
    fun billed(i: InstallmentEntity, today: LocalDate, zone: ZoneId): Int = dueDates(i, zone).count { !it.isAfter(today) }

    fun remainingMonths(i: InstallmentEntity, today: LocalDate, zone: ZoneId): Int = (i.months - billed(i, today, zone)).coerceAtLeast(0)

    fun remainingAmount(i: InstallmentEntity, today: LocalDate, zone: ZoneId): Long = remainingMonths(i, today, zone) * i.monthlyAmount

    fun isActive(i: InstallmentEntity, today: LocalDate, zone: ZoneId): Boolean = remainingMonths(i, today, zone) > 0

    /** Tagihan cicilan yang jatuh pada bulan [ym] (tiap cicilan paling banyak sekali per bulan). */
    fun monthlyDue(list: List<InstallmentEntity>, ym: YearMonth, zone: ZoneId): Long =
        list.filter { i -> dueDates(i, zone).any { YearMonth.from(it) == ym } }.sumOf { it.monthlyAmount }

    fun remainingTotal(list: List<InstallmentEntity>, today: LocalDate, zone: ZoneId): Long = list.sumOf { remainingAmount(it, today, zone) }

    /** Satu tampilan ringkas: "ke-3 dari 12 · sisa 9 bulan"; "Lunas" bila selesai. */
    fun progressLabel(i: InstallmentEntity, today: LocalDate, zone: ZoneId): String {
        val b = billed(i, today, zone)
        return if (b >= i.months) tr("Lunas") else tr("Tagihan ke-{0} dari {1}", (b + 1).toString(), i.months.toString())
    }

    fun checkLimit(limit: Long): Check = when {
        limit <= 0 || limit > MAX_LIMIT -> Check.Error(tr("Limit kartu tidak valid"))
        else -> Check.Ok
    }

    fun checkInstallment(name: String, monthly: Long, months: Int): Check = when {
        name.isBlank() -> Check.Error(tr("Nama cicilan wajib diisi"))
        monthly <= 0 || monthly > Ledger.MAX_AMOUNT -> Check.Error(tr("Nominal cicilan tidak valid"))
        months !in 1..MAX_MONTHS -> Check.Error(tr("Tenor harus 1-{0} bulan", MAX_MONTHS.toString()))
        else -> Check.Ok
    }
}

/** Satu kartu kredit untuk tampilan: rekening, saldo, pengaturan (null = belum diisi limit). */
data class CreditCardUi(val account: AccountEntity, val balance: Long, val card: CreditCardEntity?)

private fun creditLine(c: CreditCardUi) = CreditCards.usage(c.card?.creditLimit ?: 0L, c.balance)

/** Ringkasan semua kartu kredit di tab Rekening: total liabilitas, lalu satu kartu bergaya kartu aset per rekening. */
@Composable
fun CreditSummarySection(
    cards: List<CreditCardUi>, installments: List<InstallmentEntity>,
    today: LocalDate, zone: ZoneId,
    onOpen: (CreditCardUi) -> Unit,
    onRecord: (CreditCardUi) -> Unit = {},
    onDetail: (CreditCardUi) -> Unit = {},
    onEdit: (CreditCardUi) -> Unit = {},
    initialSelected: Long? = null
) {
    val usages = cards.map { creditLine(it) }
    val totalLimit = usages.sumOf { it.limit }
    val totalUsed = usages.sumOf { it.used }
    val withLimit = usages.filter { it.limit > 0 }
    val avail = withLimit.sumOf { it.available }
    val ids = cards.map { it.account.id }.toSet()
    val mine = installments.filter { it.accountId in ids }
    val monthDue = CreditCards.monthlyDue(mine, YearMonth.from(today), zone)
    val remain = CreditCards.remainingTotal(mine, today, zone)

    Column(Modifier.fillMaxWidth().testTag("credit_summary"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().themeScrim(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("{0} kartu kredit · total liabilitas", cards.size), color = appTextPrimary().copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            RpSplit(totalUsed, appTextPrimary(), 28.sp, Modifier.testTag("credit_total_used"))
            Row(Modifier.fillMaxWidth()) {
                CreditStat(tr("Total limit"), if (totalLimit > 0) totalLimit.rp() else "-", Modifier.weight(1f))
                CreditStat(tr("Sisa limit"), if (withLimit.isNotEmpty()) avail.rp() else "-", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth()) {
                CreditStat(tr("Cicilan bulan ini"), monthDue.rp(), Modifier.weight(1f))
                CreditStat(tr("Sisa cicilan"), remain.rp(), Modifier.weight(1f))
            }
        }
        val reduce = rememberReduceMotion()
        var selectedId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialSelected ?: cards.last().account.id) }
        val selected = cards.firstOrNull { it.account.id == selectedId }?.account?.id ?: cards.last().account.id
        val others = cards.filter { it.account.id != selected }
        Box(Modifier.fillMaxWidth().height(CREDIT_STRIP * others.size + CREDIT_CARD).testTag("credit_stack")) {
            cards.forEach { c ->
                val isSel = c.account.id == selected
                val slot = if (isSel) others.size else others.indexOfFirst { it.account.id == c.account.id }
                val y by androidx.compose.animation.core.animateDpAsState(
                    CREDIT_STRIP * slot,
                    if (reduce) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
                    label = "creditY"
                )
                val due = c.card?.let { CreditCards.nextDue(it.dueDay, today) }
                val monthly = CreditCards.monthlyDue(installments.filter { it.accountId == c.account.id }, YearMonth.from(today), zone)
                CreditCardFace(
                    c, monthly, due, open = isSel,
                    modifier = Modifier.offset(y = y).zIndex(if (isSel) 100f else slot.toFloat()),
                    onSelect = { selectedId = c.account.id },
                    onInstallments = { onOpen(c) }, onRecord = { onRecord(c) }, onDetail = { onDetail(c) }, onEdit = { onEdit(c) }
                )
            }
        }
    }
}

private val CREDIT_STRIP = 58.dp
private val CREDIT_CARD = 300.dp

/** Satu kartu kredit dengan tampilan yang sama dengan kartu aset (gradien/motif bank, teks kontras, tombol pil). */
@Composable
fun CreditCardFace(
    c: CreditCardUi, monthlyDue: Long, due: LocalDate?, open: Boolean = true, modifier: Modifier = Modifier, onSelect: () -> Unit = {},
    onInstallments: () -> Unit, onRecord: () -> Unit, onDetail: () -> Unit, onEdit: () -> Unit = {}
) {
    val acc = c.account
    val u = creditLine(c)
    val brand = BrandLogos.find(acc.icon)
    val variant = BankSkins.variantsOf(brand?.key).firstOrNull { it.id == AppPrefs.cardTemplates[acc.id] }
    val skin = BankSkins.of(brand, variant?.id)
    val cardColor = if (skin != null) skin.colors[1].toArgb().toLong() and 0xFFFFFFFFL else AppPrefs.cardColors[acc.id]
    val (top0, bottom) = AccountCards.gradient(acc.type, open, cardColor)
    val top = skin?.colors?.get(1)?.let { it.toArgb().toLong() and 0xFFFFFFFFL } ?: top0
    val fg = Color(AccountCards.textOn(top))
    val bg = Color(if (cardColor != null) top else AccountCards.CARD_BASE)
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().height(CREDIT_CARD).shadow(if (open) 14.dp else 4.dp, shape).clip(shape)
            .background(if (skin != null) Brush.linearGradient(skin.colors) else Brush.verticalGradient(listOf(Color(top), Color(bottom))))
            .then(if (skin != null) Modifier.drawBehind { drawBankPattern(skin) } else Modifier)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .then(if (open) Modifier else Modifier.clickable(onClickLabel = tr("Buka kartu"), onClick = onSelect))
            .padding(horizontal = 18.dp, vertical = 14.dp).testTag("credit_card_${acc.id}")
    ) {
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(fg.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                AccountLogo(acc, size = if (brand != null) 28.dp else 16.dp, tint = fg)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(acc.name, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (open) Text(variant?.name ?: tr("Kartu Kredit"), color = fg, fontSize = 11.sp, maxLines = 1)
            }
            if (!open) Text(u.used.rp(), color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            else {
                Box(
                    Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).border(1.dp, fg.copy(alpha = 0.7f), RoundedCornerShape(15.dp))
                        .clickable(onClickLabel = tr("Ubah kartu"), onClick = onEdit).padding(horizontal = 12.dp).testTag("credit_edit_${acc.id}"),
                    contentAlignment = Alignment.Center
                ) { Text(tr("Ubah"), color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                if (skin != null) { Spacer(Modifier.width(8.dp)); ContactlessMark(fg) }
            }
        }
        if (!open) return@Column
        Spacer(Modifier.height(14.dp))
        Text(tr("Terpakai (liabilitas)"), color = fg, fontSize = 11.sp)
        RpSplit(u.used, fg, 28.sp, once = "credit_${acc.id}")
        if (skin != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            CardChip()
            Spacer(Modifier.width(10.dp))
            Text("•••• •••• •••• " + BankSkins.last4(acc.id), color = fg.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
        }
        Spacer(Modifier.height(10.dp))
        if (u.limit > 0) {
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(fg.copy(alpha = 0.22f))) {
                Box(Modifier.fillMaxWidth(u.fraction).fillMaxHeight().clip(CircleShape).background(fg))
            }
            Spacer(Modifier.height(6.dp))
            Row {
                Text(tr("Limit {0}", u.limit.rp()), color = fg, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text(if (u.over) tr("Lewat {0}", (-u.available).rp()) else tr("Sisa {0}", u.available.rp()), color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        } else Text(tr("Limit belum diisi"), color = fg, fontSize = 12.sp)
        val extra = buildList {
            if (monthlyDue > 0) add(tr("Cicilan bulan ini {0}", monthlyDue.rp()))
            if (due != null) add(tr("Jatuh tempo {0}", due.dayOfMonth.toString() + " " + due.month.getDisplayName(java.time.format.TextStyle.SHORT, I18n.locale)))
        }
        if (extra.isNotEmpty()) Text(extra.joinToString(" · "), color = fg, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CreditPill("+ " + tr("Catat"), fg, bg, filled = true, onClick = onRecord, tag = "credit_record_${acc.id}")
            CreditPill(tr("Cicilan"), fg, bg, filled = false, onClick = onInstallments, tag = "credit_installments_${acc.id}")
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(fg).clickable(onClickLabel = tr("Detail rekening"), onClick = onDetail).testTag("credit_open_${acc.id}"),
                contentAlignment = Alignment.Center
            ) { androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = tr("Detail rekening"), tint = bg, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun CreditPill(text: String, fg: Color, bg: Color, filled: Boolean, onClick: () -> Unit, tag: String) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.height(40.dp).clip(shape).background(if (filled) fg else Color.Transparent).border(1.5.dp, fg, shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp).testTag(tag),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (filled) bg else fg, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

@Composable
private fun CreditStat(label: String, value: String, modifier: Modifier = Modifier, color: Color = appTextPrimary()) {
    Column(modifier) {
        Text(label, color = appTextDim(), fontSize = 11.sp)
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CreditBar(fraction: Float, over: Boolean) {
    val c = when { over || fraction >= 0.9f -> appExpenseColor(); fraction >= 0.7f -> Warn; else -> Mint }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Hairline.copy(alpha = 0.10f))) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(c))
    }
}

/** Lembar detail satu kartu: ringkasan limit + daftar cicilan + tambah cicilan. */
@Composable
fun CreditCardSheet(
    card: CreditCardUi, installments: List<InstallmentEntity>, today: LocalDate, zone: ZoneId,
    onDismiss: () -> Unit, onEdit: () -> Unit,
    onSaveInstallment: (name: String, monthly: Long, months: Int, startDate: Long) -> Unit,
    onDeleteInstallment: (Long) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetSurface) {
        CreditCardSheetBody(card, installments, today, zone, onEdit, onSaveInstallment, onDeleteInstallment)
    }
}

/** Isi lembar kartu (dipisah dari ModalBottomSheet supaya bisa ditangkap di tes tampilan). */
@Composable
fun CreditCardSheetBody(
    card: CreditCardUi, installments: List<InstallmentEntity>, today: LocalDate, zone: ZoneId,
    onEdit: () -> Unit,
    onSaveInstallment: (name: String, monthly: Long, months: Int, startDate: Long) -> Unit,
    onDeleteInstallment: (Long) -> Unit,
    startAdding: Boolean = false
) {
    val u = creditLine(card)
    val mine = installments.filter { it.accountId == card.account.id }
    var adding by remember { mutableStateOf(startAdding) }
    var name by remember { mutableStateOf("") }
    var monthly by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("") }
    val m = monthly.toLongOrNull() ?: 0L
    val n = months.toIntOrNull() ?: 0
    val err = (CreditCards.checkInstallment(name.trim(), m, n) as? Check.Error)?.message
    run {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(card.account.name, color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(tr("Ubah kartu"), color = Sky, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onEdit() }.padding(6.dp))
            }
            Text(u.used.rp(), color = appExpenseColor(), fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = displayFont(), modifier = Modifier.testTag("credit_sheet_used"))
            Text(tr("Utang kartu saat ini"), color = appTextDim(), fontSize = 12.sp)
            if (u.limit > 0) {
                CreditBar(u.fraction, u.over)
                Row(Modifier.fillMaxWidth()) {
                    CreditStat(tr("Limit"), u.limit.rp(), Modifier.weight(1f))
                    CreditStat(if (u.over) tr("Lewat limit") else tr("Sisa limit"), (if (u.over) -u.available else u.available).rp(), Modifier.weight(1f), if (u.over) appExpenseColor() else Mint)
                }
            } else {
                Text(tr("Limit belum diisi. Ketuk Ubah kartu untuk mengisinya."), color = appTextDim(), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Cicilan"), color = appTextPrimary(), fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(if (adding) tr("Batal") else tr("+ Tambah"), color = Sky, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { adding = !adding }.padding(6.dp).testTag("btn_add_installment"))
            }
            if (adding) {
                OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                    placeholder = { Text(tr("Nama cicilan, mis. iPhone")) }, modifier = Modifier.fillMaxWidth().testTag("inst_name"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = monthly, onValueChange = { monthly = it.filter(Char::isDigit).take(12) }, singleLine = true,
                        placeholder = { Text(tr("Per bulan (Rp)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f).testTag("inst_monthly"))
                    OutlinedTextField(colors = appFieldColors(), shape = AppFieldShape, value = months, onValueChange = { months = it.filter(Char::isDigit).take(2) }, singleLine = true,
                        placeholder = { Text(tr("Tenor (bulan)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f).testTag("inst_months"))
                }
                if (err != null && (name.isNotBlank() || monthly.isNotBlank() || months.isNotBlank())) Text(err, color = appExpenseColor(), fontSize = 12.sp)
                Text(tr("Tagihan pertama hari ini, lalu tiap bulan. Pembelian pokoknya tetap dicatat sebagai pengeluaran di kartu."), color = appTextDim(), fontSize = 11.sp)
                Row(
                    Modifier.fillMaxWidth().height(AppButtonHeight).clip(RoundedCornerShape(50)).background(if (err == null) appTextPrimary() else Hairline.copy(alpha = 0.12f))
                        .clickable(enabled = err == null) {
                            val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
                            onSaveInstallment(name.trim(), m, n, start); name = ""; monthly = ""; months = ""; adding = false
                        }.testTag("btn_save_installment"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) { Text(tr("Simpan cicilan"), color = if (err == null) inverseOnInk() else appTextDim(), fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
            if (mine.isEmpty() && !adding) Text(tr("Belum ada cicilan di kartu ini."), color = appTextDim(), fontSize = 12.sp)
            mine.forEach { i ->
                val rem = CreditCards.remainingMonths(i, today, zone)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hairline.copy(alpha = 0.06f)).padding(12.dp).testTag("inst_row_${i.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(i.name, color = appTextPrimary(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(i.monthlyAmount.rp() + " " + tr("/ bulan") + " · " + CreditCards.progressLabel(i, today, zone), color = appTextDim(), fontSize = 12.sp)
                        if (rem > 0) Text(tr("Sisa {0} ({1} bulan)", CreditCards.remainingAmount(i, today, zone).rp(), rem.toString()), color = appTextDim(), fontSize = 11.sp)
                    }
                    Text(tr("Hapus"), color = appExpenseColor(), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onDeleteInstallment(i.id) }.padding(6.dp))
                }
            }
        }
    }
}
