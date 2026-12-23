package com.example.moneymanager

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Pemilih tanggal & jam bersama (dipakai Ubah Transaksi dan Utang & Piutang)
// ---------------------------------------------------------------------------------------------

private val ID_LOCALE: Locale get() = I18n.locale

/** "Sen, 3 Nov 2026" dari epoch ms (zona perangkat). */
fun Long.fmtDayDate(): String = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
    .format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", ID_LOCALE))

/** "14:05" dari epoch ms (zona perangkat). */
fun Long.fmtTime(): String = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalTime()
    .format(DateTimeFormatter.ofPattern("HH:mm", ID_LOCALE))

/** Mengganti tanggal pada [millis] dengan [date], jam & menit tetap. */
fun replaceDate(millis: Long, date: LocalDate): Long {
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
    return LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
}

/** Mengganti jam & menit pada [millis], tanggal tetap. */
fun replaceTime(millis: Long, hour: Int, minute: Int): Long {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    return LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
}

/**
 * DatePickerDialog Material 3 (gaya sama dengan layar Catat Transaksi).
 * DatePicker bekerja dalam UTC tengah malam, jadi tanggal dikonversi dua arah agar tidak bergeser sehari.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    initialMillis: Long,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = tr("Pilih Tanggal")
) {
    val initialUtc = remember(initialMillis) {
        Instant.ofEpochMilli(initialMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { utc ->
                    onPick(Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onDismiss()
            }) { Text(confirmLabel, color = Sky, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal"), color = Dim) } },
        colors = DatePickerDefaults.colors(containerColor = DialogSurface)
    ) {
        DatePicker(
            state = state,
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

/** Membuka pemilih jam bawaan Android (format 24 jam). */
fun showAppTimePicker(context: android.content.Context, millis: Long, onPick: (Int, Int) -> Unit) {
    val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
    android.app.TimePickerDialog(context, { _, h, m -> onPick(h, m) }, t.hour, t.minute, true).show()
}

/** Chip kecil berlabel (ikon + teks) untuk pemilih tanggal/jam. */
@Composable
fun PickerChip(icon: String, text: String, modifier: Modifier = Modifier, accent: Color = Sky, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .pressScale(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(icon, tint = accent, size = 16.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, color = appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Baris "Tanggal" + "Jam" yang mengubah satu nilai epoch ms. */
@Composable
fun DateTimePickerRow(millis: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var pickingDate by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PickerChip("📅", millis.fmtDayDate(), Modifier.weight(1.4f).testTag("picker_date")) { pickingDate = true }
        PickerChip("⏰", millis.fmtTime(), Modifier.weight(1f).testTag("picker_time")) {
            showAppTimePicker(context, millis) { h, m -> onChange(replaceTime(millis, h, m)) }
        }
    }
    if (pickingDate) {
        AppDatePickerDialog(
            initialMillis = millis,
            onPick = { d -> onChange(replaceDate(millis, d)) },
            onDismiss = { pickingDate = false }
        )
    }
}

/** Judul kecil di atas kolom formulir. */
@Composable
fun FormLabel(text: String) {
    Text(text, color = appTextDim(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

// ---------------------------------------------------------------------------------------------
// Ubah Transaksi (dibuka dengan geser kanan pada baris transaksi)
// ---------------------------------------------------------------------------------------------

private val SUB_TAG = Regex("\\[([^\\]]+)\\]")

/** Memisahkan penanda subkategori "[Nama]" dari catatan: (subkategori terpilih, sisa catatan). */
private fun splitSubNote(note: String, subs: List<SubcategoryEntity>): Pair<SubcategoryEntity?, String> {
    for (m in SUB_TAG.findAll(note)) {
        val sub = subs.firstOrNull { it.name == m.groupValues[1] } ?: continue
        return sub to note.replaceFirst(m.value, "").replace(Regex("\\s{2,}"), " ").trim()
    }
    return null to note.trim()
}

/** true bila transaksi tidak boleh diubah lewat editor ini (transfer / gerakan kantong). */
val TxEntity.isLockedForEdit: Boolean get() = isTransfer || transferId != null || pocketId != null

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionSheet(
    tx: TxEntity,
    s: UiState,
    vm: MainViewModel,
    onDismiss: () -> Unit
) {
    if (!tx.isLockedForEdit) {
        // Ubah transaksi memakai layar Catat transaksi yang baru (terisi data transaksi), layar penuh
        androidx.compose.ui.window.Dialog(
            onDismissRequest = onDismiss,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            GlassBackground {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    ManualAddTxScreen(s = s, vm = vm, onBack = onDismiss, onSuccessSaved = onDismiss, editTx = tx)
                }
            }
        }
        return
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetSurface
    ) {
        run {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(tr("Ubah Transaksi"), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    tr("Transfer/gerakan kantong tidak bisa diubah, hapus lalu catat ulang."),
                    color = appTextDim(), fontSize = 13.sp
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton)
                ) { Text(tr("Mengerti"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}
