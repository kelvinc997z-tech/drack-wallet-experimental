package com.example.moneymanager

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSchedulerScreen(
    s: UiState,
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val reminders by vm.reminders.collectAsState()
    val suggestedRecurring by vm.suggestedRecurring.collectAsState()

    var showCreateSheet by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf<SuggestedRecurringExpense?>(null) }
    var showTxPickerSheet by remember { mutableStateOf(false) }

    // Check notification permission state (Android 13+)
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasNotificationPermission = isGranted
        if (isGranted) {
            vm.testReminderNotification(context)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reminder_scheduler_screen"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Navigation Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .themeScrim()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppBackButton(onClick = onBack)
                    ScreenTitle(
                        title = tr("Pengingat Pembayaran"),
                        subtitle = tr("Jadwal harian & mingguan dari transaksi")
                    )
                }

                // Quick Test Notification Button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Sky.copy(alpha = 0.15f))
                        .border(1.dp, Sky.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .clickable {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                vm.testReminderNotification(context)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("btn_test_notification"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppIcon("🔔", size = 14.dp)
                        Text(
                            text = tr("Uji Coba"),
                            color = NavInk.legible(Sky, 0.15f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Notification Permission Warning Banner (if permission not yet granted on Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .cardBase(RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(Warn.copy(alpha = 0.12f))
                        .border(1.dp, Warn.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIcon("⚠️", size = 28.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Izin Notifikasi Belum Aktif"),
                                color = NavInk.legible(Warn),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = tr("Izinkan notifikasi agar sistem dapat mengirimkan alarm jadwal pembayaran tepat waktu."),
                                color = Ink.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                        }
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(containerColor = Warn),
                            shape = AppButtonShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(tr("Izinkan"), color = OnBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Section 1: Suggestions from Stored Transactions (Leveraging Transaction Data)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().themeScrim(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppIcon("✨", size = 16.dp)
                        SectionTitle(tr("Rekomendasi dari Riwayat Transaksi"), scrim = false)
                    }
                }
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(
                        text = tr("Dideteksi otomatis dari pengeluaran yang sering Anda bayar:"),
                        color = Dim,
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {
            if (suggestedRecurring.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(
                        text = tr("Belum ada transaksi pengeluaran. Catat transaksi terlebih dahulu untuk mendeteksi pengeluaran rutin otomatis."),
                        color = Dim,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    suggestedRecurring.forEach { sug ->
                        val cat = categoryOf(sug.categoryId)
                        Box(
                            modifier = Modifier
                                .width(220.dp)
                                .cardBase(RoundedCornerShape(18.dp))
                                .clip(RoundedCornerShape(18.dp))
                                .background(Hairline.copy(alpha = 0.08f))
                                .border(1.dp, Hairline.copy(alpha = 0.15f), RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(cat.color.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = cat.name.take(1),
                                            color = NavInk.legible(cat.color, 0.2f),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Sky.copy(alpha = 0.15f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${sug.occurrenceCount}x tercatat",
                                            color = NavInk.legible(Sky, 0.2f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Text(
                                    text = sug.title,
                                    color = Ink,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Text(
                                    text = sug.estimatedAmount.rp(),
                                    color = appExpenseColor(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )

                                Spacer(Modifier.height(4.dp))

                                Button(
                                    onClick = {
                                        selectedPreset = sug
                                        showCreateSheet = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Sky.copy(alpha = 0.2f),
                                        contentColor = NavInk.legible(Sky, 0.2f)
                                    ),
                                    shape = AppChipShape,
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(tr("+ Jadwalkan"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Active Scheduled Reminders
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .themeScrim(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionTitle(tr("Daftar Pengingat Aktif ({0})", reminders.size), modifier = Modifier.weight(1f), scrim = false)
                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ButtonFill)
                        .clickable {
                            selectedPreset = null
                            showCreateSheet = true
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("btn_create_reminder"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tr("+ Buat Baru"), color = OnButton, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }

        if (reminders.isEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth().height(180.dp)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        AppIcon("⏰", size = 41.dp)
                        Text(
                            text = tr("Belum Ada Pengingat Pembayaran"),
                            color = Ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = tr("Atur pengingat harian atau mingguan untuk tagihan rutin seperti listrik, wifi, atau sewa."),
                            color = Dim,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(reminders, key = { it.id }) { reminder ->
                ReminderItemCard(
                    reminder = reminder,
                    onToggle = { vm.toggleReminder(context, reminder) },
                    onDelete = { vm.deleteReminder(context, reminder) },
                    onTest = { vm.testReminderNotification(context, reminder) }
                )
            }
        }
    }

    // Modal Bottom Sheet: Create or Configure Reminder
    if (showCreateSheet) {
        AppBottomSheet(
            onDismissRequest = {
                showCreateSheet = false
                selectedPreset = null
            },
            containerColor = SheetSurface
        ) {
            ReminderFormSheet(
                preset = selectedPreset,
                storedTransactions = s.monthTx,
                onSave = { newReminder ->
                    vm.addReminder(context, newReminder)
                    showCreateSheet = false
                    selectedPreset = null
                },
                onPickFromTx = {
                    showTxPickerSheet = true
                },
                onDismiss = {
                    showCreateSheet = false
                    selectedPreset = null
                }
            )
        }
    }

    // Transaction Picker Sheet (Select any stored transaction from history)
    if (showTxPickerSheet) {
        AppBottomSheet(
            onDismissRequest = { showTxPickerSheet = false },
            containerColor = SheetSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = tr("Pilih dari Riwayat Transaksi"),
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tr("Ketuk transaksi untuk mengisi judul dan nominal otomatis:"),
                    color = Dim,
                    fontSize = 12.sp
                )

                val expenses = remember(s.monthTx) {
                    s.monthTx.filter { it.type == TxType.OUT && !it.isTransfer }
                }

                if (expenses.isEmpty()) {
                    EmptyState(icon = "🧾", title = tr("Belum ada transaksi pengeluaran di bulan ini."))
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(expenses, key = { it.id }) { tx ->
                            val cat = categoryOf(tx.categoryId)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Hairline.copy(alpha = 0.07f))
                                    .clickable {
                                        selectedPreset = SuggestedRecurringExpense(
                                            title = tx.note.ifBlank { cat.name },
                                            estimatedAmount = tx.amount,
                                            categoryId = tx.categoryId,
                                            occurrenceCount = 1,
                                            sourceTxId = tx.id
                                        )
                                        showTxPickerSheet = false
                                    }
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(cat.color.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(cat.name.take(1), color = NavInk.legible(cat.color, 0.2f), fontWeight = FontWeight.Bold)
                                        }
                                        Column {
                                            Text(
                                                text = tx.note.ifBlank { cat.name },
                                                color = Ink,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = cat.name + " · " + tx.date.fmtDate(),
                                                color = Dim,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Text(
                                        text = tx.amount.rp(),
                                        color = appExpenseColor(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Card for an individual active payment reminder
 */
@Composable
fun ReminderItemCard(
    reminder: PaymentReminderEntity,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val cat = categoryOf(reminder.categoryId)

    val frequencyText = when (reminder.frequency.uppercase()) {
        "DAILY" -> tr("Setiap Hari pukul {0}", String.format("%02d:%02d", reminder.timeHour, reminder.timeMinute))
        "WEEKLY" -> {
            val dayName = when (reminder.dayOfWeek) {
                1 -> tr("Senin")
                2 -> tr("Selasa")
                3 -> tr("Rabu")
                4 -> tr("Kamis")
                5 -> tr("Jumat")
                6 -> tr("Sabtu")
                7 -> tr("Minggu")
                else -> tr("Senin")
            }
            tr("Setiap {0} pukul {1}", dayName, String.format("%02d:%02d", reminder.timeHour, reminder.timeMinute))
        }
        "MONTHLY" -> tr("Tgl {0} tiap bulan pukul {1}", reminder.dayOfMonth, String.format("%02d:%02d", reminder.timeHour, reminder.timeMinute))
        else -> tr("Pengingat Rutin")
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .cardBase(shape)
            .clip(shape)
            .background(if (reminder.isEnabled) Hairline.copy(alpha = 0.08f) else Hairline.copy(alpha = 0.03f))
            .border(
                1.dp,
                if (reminder.isEnabled) Sky.copy(alpha = 0.35f) else Hairline.copy(alpha = 0.08f),
                shape
            )
            .padding(14.dp)
            .testTag("reminder_item_${reminder.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Category Icon
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(cat.color.copy(alpha = if (reminder.isEnabled) 0.25f else 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cat.name.take(1),
                        color = if (reminder.isEnabled) NavInk.legible(cat.color, 0.25f) else Dim,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reminder.title,
                        color = if (reminder.isEnabled) Ink else Dim,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = reminder.amount.rp(),
                        color = if (reminder.isEnabled) appExpenseColor() else Dim,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                // Switch Toggle
                AppSwitch(
                    checked = reminder.isEnabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnSky,
                        checkedTrackColor = Sky,
                        uncheckedThumbColor = Dim,
                        uncheckedTrackColor = Hairline.copy(alpha = 0.1f)
                    )
                )
            }

            // Frequency and schedule details
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Hairline.copy(alpha = 0.04f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppIcon("⏰", size = 14.dp)
                    Text(
                        text = frequencyText,
                        color = if (reminder.isEnabled) NavInk.legible(Sky, 0.1f) else Dim,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Tes",
                        color = NavInk.legible(Sky, 0.1f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onTest() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Text(
                        text = tr("Hapus"),
                        color = NavInk.legible(Coral),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onDelete() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * Creation Form Bottom Sheet
 */
@Composable
fun ReminderFormSheet(
    preset: SuggestedRecurringExpense?,
    storedTransactions: List<TxEntity>,
    onSave: (PaymentReminderEntity) -> Unit,
    onPickFromTx: () -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(preset) { mutableStateOf(preset?.title ?: "") }
    var amountText by remember(preset) { mutableStateOf(preset?.estimatedAmount?.toString() ?: "") }
    var selectedCategory by remember(preset) { mutableStateOf(preset?.categoryId ?: "bill") }
    // Frequency: "MONTHLY", "WEEKLY", "DAILY"
    var frequency by remember { mutableStateOf("MONTHLY") }
    // 1..31: Tanggal jatuh tempo tagihan tiap bulan
    var selectedDayOfMonth by remember { mutableIntStateOf(10) }
    // 1: Senin .. 7: Minggu
    var selectedDayOfWeek by remember { mutableIntStateOf(1) }
    var selectedHour by remember { mutableIntStateOf(9) }
    var selectedMinute by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tr("Jadwalkan Pengingat Pembayaran"),
                color = Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tr("Tutup"),
                color = Dim,
                fontSize = 13.sp,
                modifier = Modifier.clickable { onDismiss() }
            )
        }

        // Button to pick directly from stored transactions
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Sky.copy(alpha = 0.12f))
                .border(1.dp, Sky.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .clickable { onPickFromTx() }
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppIcon("📋", size = 18.dp)
                Column {
                    Text(
                        text = tr("Pilih dari Riwayat Transaksi Tersimpan"),
                        color = Sky,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = tr("Isi judul & nominal langsung dari catatan transaksi Anda"),
                        color = Dim,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Title Input
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(tr("Nama Pengeluaran / Tagihan")) },
            placeholder = { Text(tr("Contoh: Listrik PLN, WiFi Indihome, Sewa Kost")) },
            modifier = Modifier.fillMaxWidth().testTag("input_reminder_title"),
            colors = appFieldColors(),
            shape = AppFieldShape
        )

        // Amount Input
        OutlinedTextField(
            value = amountText,
            onValueChange = { input ->
                amountText = input.filter { it.isDigit() }
            },
            label = { Text(tr("Estimasi Nominal (Rp)")) },
            placeholder = { Text(tr("Contoh: 350000")) },
            modifier = Modifier.fillMaxWidth().testTag("input_reminder_amount"),
            colors = appFieldColors(),
            shape = AppFieldShape
        )

        // Frequency Selector (MONTHLY vs WEEKLY vs DAILY)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Frekuensi Pengingat"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "MONTHLY" to tr("Bulanan (Tgl Tagihan)"),
                    "WEEKLY" to "Mingguan",
                    "DAILY" to "Harian"
                ).forEach { (freqKey, freqLabel) ->
                    val isSelected = frequency == freqKey
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Sky.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.06f))
                            .border(
                                1.dp,
                                if (isSelected) Sky else Hairline.copy(alpha = 0.12f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { frequency = freqKey }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = freqLabel,
                            color = if (isSelected) Sky else Dim,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // If Monthly, Day of Month Picker
        val context = androidx.compose.ui.platform.LocalContext.current
        var selectedSpecificDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

        AnimatedVisibility(visible = frequency == "MONTHLY") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(tr("Pilih Tanggal Tagihan (Tiap Bulan)"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("Tanggal {0}", selectedDayOfMonth), color = Sky, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                // Direct Calendar Date Picker Trigger
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Sky.copy(alpha = 0.15f))
                        .border(1.dp, Sky.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .clickable {
                            val c = java.util.Calendar.getInstance()
                            c.timeInMillis = selectedSpecificDateMillis
                            android.app.DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    selectedDayOfMonth = d
                                    val cal = java.util.Calendar.getInstance()
                                    cal.set(y, m, d)
                                    selectedSpecificDateMillis = cal.timeInMillis
                                },
                                c.get(java.util.Calendar.YEAR),
                                c.get(java.util.Calendar.MONTH),
                                c.get(java.util.Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppIcon("📅", size = 18.dp)
                            Column {
                                val localDt = java.time.Instant.ofEpochMilli(selectedSpecificDateMillis)
                                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                                val formatted = localDt.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", I18n.locale))
                                Text(tr("Pilih Tanggal dari Kalender"), color = Sky, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(tr("Jatuh tempo: {0} (Tiap tgl {1})", formatted, selectedDayOfMonth), color = Ink, fontSize = 11.sp)
                            }
                        }
                        Text(tr("Ubah ›"), color = Sky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Quick presets
                Text(tr("Preset Tanggal Populer:"), color = Dim, fontSize = 11.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        1 to tr("Tgl 1 (Awal Bln)"),
                        5 to tr("Tgl 5"),
                        10 to tr("Tgl 10 (Gaji/PLN)"),
                        15 to tr("Tgl 15"),
                        20 to tr("Tgl 20 (BPJS/WiFi)"),
                        25 to tr("Tgl 25 (Payroll)"),
                        28 to tr("Tgl 28"),
                        30 to tr("Tgl 30 (Akhir Bln)")
                    ).forEach { (day, label) ->
                        val isDaySelected = selectedDayOfMonth == day
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isDaySelected) Sky.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.08f))
                                .border(1.dp, if (isDaySelected) Sky else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { selectedDayOfMonth = day }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isDaySelected) Sky else Ink,
                                fontSize = 11.sp,
                                fontWeight = if (isDaySelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Horizontal scrollable days 1 to 31
                Text(tr("Semua Tanggal (1 s/d 31):"), color = Dim, fontSize = 11.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..31).forEach { day ->
                        val isDaySelected = selectedDayOfMonth == day
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (isDaySelected) ButtonFill else Hairline.copy(alpha = 0.08f))
                                .clickable { selectedDayOfMonth = day },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$day",
                                color = if (isDaySelected) OnButton else Ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // If Weekly, Day of Week Picker
        AnimatedVisibility(visible = frequency == "WEEKLY") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Pilih Hari Pengingat"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                val days = listOf(
                    1 to "Sen", 2 to "Sel", 3 to "Rab", 4 to "Kam",
                    5 to "Jum", 6 to "Sab", 7 to "Min"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    days.forEach { (dInt, dName) ->
                        val isDaySelected = selectedDayOfWeek == dInt
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isDaySelected) ButtonFill else Hairline.copy(alpha = 0.08f))
                                .clickable { selectedDayOfWeek = dInt },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dName,
                                color = if (isDaySelected) OnButton else Ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // Time Picker (Hour presets)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = tr("Waktu Alarm: {0}", String.format("%02d:%02d", selectedHour, selectedMinute)),
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            val timePresets = listOf(
                Pair(8, 0), Pair(9, 0), Pair(12, 0), Pair(18, 0), Pair(20, 0)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                timePresets.forEach { (h, m) ->
                    val isTimeSelected = selectedHour == h && selectedMinute == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isTimeSelected) Sky.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.06f))
                            .border(1.dp, if (isTimeSelected) Sky else Hairline.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .clickable {
                                selectedHour = h
                                selectedMinute = m
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = String.format("%02d:%02d", h, m),
                            color = if (isTimeSelected) Sky else Ink,
                            fontWeight = if (isTimeSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Category Chips
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Kategori Pengeluaran"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CATEGORIES.filter { !it.income }.forEach { cat ->
                    val isCatSelected = selectedCategory == cat.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCatSelected) cat.color.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.06f))
                            .border(1.dp, if (isCatSelected) cat.color else Hairline.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .clickable { selectedCategory = cat.id }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = cat.name,
                            color = if (isCatSelected) cat.color else Dim,
                            fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Save Button
        val isValid = title.isNotBlank() && (amountText.toLongOrNull() ?: 0L) > 0L
        Button(
            onClick = {
                val amt = amountText.toLongOrNull() ?: 0L
                onSave(
                    PaymentReminderEntity(
                        title = title.trim(),
                        amount = amt,
                        categoryId = selectedCategory,
                        frequency = frequency,
                        dayOfWeek = selectedDayOfWeek,
                        dayOfMonth = selectedDayOfMonth,
                        timeHour = selectedHour,
                        timeMinute = selectedMinute,
                        isEnabled = true,
                        linkedTxId = preset?.sourceTxId
                    )
                )
            },
            enabled = isValid,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_save_reminder"),
            colors = ButtonDefaults.buttonColors(
                containerColor = ButtonFill,
                contentColor = OnButton,
                disabledContainerColor = Hairline.copy(alpha = 0.08f),
                disabledContentColor = Dim
            ),
            shape = AppButtonShape
        ) {
            Text(
                text = tr("Simpan Jadwal Pengingat"),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}
