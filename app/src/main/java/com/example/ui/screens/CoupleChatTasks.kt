package com.example.ui.screens

import com.example.moneymanager.AppBottomSheet
import com.example.moneymanager.appExpenseColor
import com.example.moneymanager.appIncomeColor
import com.example.moneymanager.themeScrim
import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.filled.Send
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.ChatMessage
import com.example.moneymanager.STICKERS
import com.example.data.model.CoupleTask
import com.example.moneymanager.AppChip
import com.example.moneymanager.AppFieldShape
import com.example.moneymanager.AppPrimaryButton
import com.example.moneymanager.AppSpace
import com.example.moneymanager.AppType
import com.example.moneymanager.Coral
import com.example.moneymanager.DialogSurface
import com.example.moneymanager.SheetSurface
import com.example.moneymanager.DialogTitle
import com.example.moneymanager.Dim
import com.example.moneymanager.EmptyState
import com.example.moneymanager.FormLabel
import com.example.moneymanager.Hairline
import com.example.moneymanager.ImeFirstBack
import com.example.moneymanager.ImeFirstSheetProperties
import com.example.moneymanager.Ink
import com.example.moneymanager.OnSky
import com.example.moneymanager.Sky
import com.example.moneymanager.appFieldColors
import com.example.moneymanager.appTextPrimary
import com.example.moneymanager.tr
import com.example.moneymanager.rp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Tinggi bilah navigasi utama (64dp + jarak bawah 8dp) plus tonjolan tombol Menu. */
private val MainBarClearance = 96.dp
private val ChatPadding = PaddingValues(start = AppSpace.screen, top = 8.dp, end = AppSpace.screen, bottom = 8.dp)
private val TaskPadding = PaddingValues(start = AppSpace.screen, top = 4.dp, end = AppSpace.screen, bottom = AppSpace.bottomBar)

/** Minta izin notifikasi (Android 13+) sekali per pemanggilan; di versi lama tidak melakukan apa-apa. */
@Composable
private fun rememberNotificationPermissionRequest(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private fun sameDay(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a }
    val y = Calendar.getInstance().apply { timeInMillis = b }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
}

private fun dayLabel(ms: Long, now: Long): String = when {
    sameDay(ms, now) -> tr("Hari ini")
    sameDay(ms, now - 86_400_000L) -> tr("Kemarin")
    else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))
}

private fun timeLabel(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

// ---------------------------------------------------------------------------------------------
// Obrolan
// ---------------------------------------------------------------------------------------------

/** Obrolan dua orang. Layar ini terlihat = pesan dianggap terbaca ([onVisible]). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoupleChatView(
    messages: List<ChatMessage>,
    myUid: String,
    paired: Boolean,
    onSend: (String) -> Unit,
    onDelete: (String) -> Unit,
    onVisible: (Boolean) -> Unit = {},
    hasKey: Boolean = true,
    keyCode: String? = null,
    onCreateKey: () -> String? = { null },
    onSetKey: (String) -> Boolean = { false },
    onSendSticker: (String) -> Unit = {},
    transactions: List<com.example.data.model.SharedTransaction> = emptyList(),
    onSendTx: (com.example.data.model.SharedTransaction) -> Unit = {}
) {
    var text by rememberSaveable { mutableStateOf("") }
    var showStickers by remember { mutableStateOf(false) }
    var showTxPicker by remember { mutableStateOf(false) }
    var showCode by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ChatMessage?>(null) }
    val listState = rememberLazyListState()
    val askNotif = rememberNotificationPermissionRequest()
    val now = System.currentTimeMillis()

    DisposableEffect(Unit) {
        onVisible(true)
        onDispose { onVisible(false) }
    }
    LaunchedEffect(Unit) { askNotif() }
    // Pesan baru: gulir ke yang terbaru
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex) }

    deleting?.let { m ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Hapus pesan ini?")) },
            text = { Text(tr("Pesan juga hilang dari layar pasangan."), color = Dim, fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { onDelete(m.id); deleting = null }) { Text(tr("Hapus"), color = appExpenseColor(), fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("Batal"), color = Dim) } }
        )
    }

    if (showCode && keyCode != null) ChatCodeDialog(keyCode, onSetKey) { showCode = false }
    if (paired && !hasKey) {
        ChatKeyGate(onCreateKey, onSetKey)
        return
    }

    // Bilah navigasi utama melayang di atas layar ini: sisakan ruang agar kolom ketik tidak tertutup.
    // Saat keyboard terbuka, bilah itu sudah di belakang keyboard, jadi ruang tambahan menyusut sampai nol.
    val density = LocalDensity.current
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val imeBottom = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val barClearance = (MainBarClearance + navBottom - imeBottom).coerceAtLeast(0.dp)
    Column(Modifier.fillMaxSize().imePadding().padding(bottom = barClearance).testTag("couple_tab_chat")) {
        if (keyCode != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text(
            tr("Terenkripsi ujung-ke-ujung · Kode keamanan"), color = Dim, fontSize = AppType.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.clickable { showCode = true }.themeScrim(10.dp, 3.dp).testTag("chat_lock")
        ) }
        // Lapisan di belakang percakapan: pada tema bergambar, wallpaper tidak mengganggu bacaan
        val themed = com.example.moneymanager.ThemeState.theme
        val layer = themed?.card?.copy(alpha = if (com.example.moneymanager.solidTheme()) 1f else if (themed.dark) 0.62f else 0.66f)
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
                .then(if (layer != null) Modifier.clip(RoundedCornerShape(20.dp)).background(layer) else Modifier)
        ) {
            if (messages.isEmpty()) {
                EmptyState(
                    icon = "💬", title = tr("Belum ada pesan"),
                    subtitle = if (paired) tr("Mulai obrolan dengan pasangan.") else tr("Pesan akan terbaca setelah pasangan bergabung.")
                )
            } else {
                LazyColumn(state = listState, contentPadding = ChatPadding, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxSize()) {
                    items(messages.size, key = { messages[it].id }) { i ->
                        val m = messages[i]
                        val prev = messages.getOrNull(i - 1)
                        val mine = m.senderUid == myUid
                        if (prev == null || !sameDay(prev.createdAt, m.createdAt)) {
                            Text(
                                dayLabel(m.createdAt, now), color = Dim, fontSize = AppType.label, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                        if (m.isLocked) {
                            Text(
                                tr("Pesan terenkripsi, kode obrolan berbeda") + " · ${timeLabel(m.createdAt)}", color = Dim, fontSize = AppType.label,
                                modifier = Modifier.fillMaxWidth().clickable { showCode = true }.padding(vertical = 4.dp, horizontal = 12.dp).testTag("chat_locked"),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            return@items
                        }
                        if (m.isLog) {
                            Text(
                                "${m.senderName.ifBlank { tr("Pasangan") }} ${m.text} · ${timeLabel(m.createdAt)}", color = Dim, fontSize = AppType.label,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 12.dp).testTag("chat_log"),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            return@items
                        }
                        val newGroup = prev == null || prev.senderUid != m.senderUid || !sameDay(prev.createdAt, m.createdAt)
                        Column(Modifier.fillMaxWidth().padding(top = if (newGroup) 6.dp else 0.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                            if (newGroup && !mine) Text(m.senderName.ifBlank { tr("Pasangan") }, color = Dim, fontSize = AppType.label, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp))
                            if (m.isSticker) {
                                val st = STICKERS.firstOrNull { it.id == m.body }
                                Column(
                                    Modifier.then(if (mine) Modifier.combinedClickable(onClick = {}, onLongClick = { deleting = m }) else Modifier).testTag("chat_sticker"),
                                    horizontalAlignment = if (mine) Alignment.End else Alignment.Start
                                ) {
                                    if (st != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(st.res), contentDescription = st.label, modifier = Modifier.size(112.dp))
                                    else Text(tr("Stiker tidak dikenal"), color = Dim, fontSize = AppType.label)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(timeLabel(m.createdAt), color = Dim.copy(alpha = 0.7f), fontSize = 11.sp)
                                        if (mine) DeliveryTick(m.delivery, Dim)
                                    }
                                }
                                return@Column
                            }
                            if (m.kind == "tx") {
                                ChatTxCard(m, mine, themed?.let { partnerBubble(it) }, onLongClick = if (mine) ({ deleting = m }) else null)
                                return@Column
                            }
                            Column(
                                Modifier
                                    .widthIn(max = 300.dp)
                                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp))
                                    .background(if (mine) Ink else (themed?.let { partnerBubble(it) } ?: Hairline.copy(alpha = 0.14f)))
                                    .then(if (mine) Modifier.combinedClickable(onClick = {}, onLongClick = { deleting = m }) else Modifier)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("chat_msg")
                            ) {
                                Text(m.body, color = if (mine) onInkColor() else appTextPrimary(), fontSize = 15.sp, lineHeight = 21.sp)
                                Row(Modifier.align(Alignment.End).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(timeLabel(m.createdAt), color = (if (mine) onInkColor() else Dim).copy(alpha = 0.7f), fontSize = 11.sp)
                                    if (mine) DeliveryTick(m.delivery, onInkColor())
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showTxPicker) ChatTxPicker(transactions, onPick = { onSendTx(it); showTxPicker = false }, onDismiss = { showTxPicker = false })
        val canSend = text.isNotBlank()
        val send = {
            if (text.isNotBlank()) { onSend(text.trim()); text = "" }
        }
        if (showStickers) {
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).padding(horizontal = AppSpace.screen).testTag("sticker_picker"),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(STICKERS.size) { i ->
                    val st = STICKERS[i]
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(st.res), contentDescription = st.label,
                        modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).clickable { onSendSticker(st.id); showStickers = false }.testTag("sticker_${st.id}")
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AppSpace.screen, vertical = 8.dp).themeScrim(6.dp, 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(56.dp).clip(AppFieldShape).background(if (showStickers) Sky.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.10f))
                    .clickable(role = Role.Button, onClickLabel = tr("Stiker")) { showStickers = !showStickers }.testTag("btn_stickers"),
                contentAlignment = Alignment.Center
            ) { com.example.moneymanager.AppIcon("😊", tint = Sky, size = 24.dp) }
            Box(
                Modifier.size(56.dp).clip(AppFieldShape).background(Hairline.copy(alpha = 0.10f))
                    .clickable(role = Role.Button, onClickLabel = tr("Bagikan transaksi")) { showTxPicker = true }.testTag("btn_chat_tx"),
                contentAlignment = Alignment.Center
            ) { Text("Rp", color = Sky, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(1000) },
                placeholder = { Text(tr("Tulis pesan")) },
                maxLines = 4,
                colors = appFieldColors(),
                shape = AppFieldShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
                modifier = Modifier.weight(1f).testTag("input_chat")
            )
            Box(
                Modifier
                    .size(56.dp)
                    .clip(AppFieldShape)
                    .background(if (canSend) Ink else Hairline.copy(alpha = 0.10f))
                    .clickable(enabled = canSend, role = Role.Button) { send() }
                    .testTag("btn_send_chat"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Send, contentDescription = tr("Kirim"), tint = if (canSend) onInkColor() else Dim)
            }
        }
    }
}

/** Kode keamanan (dibandingkan dengan HP pasangan) dan kode cadangan untuk perangkat baru. */
@Composable
private fun ChatCodeDialog(code: String, onSet: (String) -> Boolean, onDismiss: () -> Unit) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var entered by rememberSaveable { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogSurface,
        title = { DialogTitle(tr("Kode keamanan")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(com.example.security.ChatKeyExchange.safetyCode(code), color = appTextPrimary(), fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("chat_safety"))
                Text(tr("Bandingkan dengan HP pasangan (tatap muka atau telepon). Kalau sama, obrolan benar-benar hanya terbaca kalian berdua. Kalau beda, jangan kirim hal rahasia."), color = Dim, fontSize = 13.sp)
                Text(tr("Kode cadangan (untuk perangkat baru bila pasangan tidak online)"), color = Dim, fontSize = 12.sp)
                Text(code, color = appTextPrimary(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("chat_code"))
                Text(tr("Pesan pasangan terkunci? Tempel kode cadangan dari HP pasangan di sini."), color = Dim, fontSize = 12.sp)
                OutlinedTextField(
                    value = entered, onValueChange = { entered = it.take(32); bad = false },
                    label = { Text(tr("Kode dari pasangan")) }, singleLine = true, isError = bad, colors = appFieldColors(), shape = AppFieldShape,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                    supportingText = { if (bad) Text(tr("Kode tidak valid. Cek lagi (20 huruf/angka).")) },
                    modifier = Modifier.fillMaxWidth().testTag("input_chat_key_replace")
                )
                TextButton(
                    onClick = { if (onSet(entered)) onDismiss() else bad = true },
                    enabled = entered.isNotBlank(), modifier = Modifier.testTag("btn_replace_chat_key")
                ) { Text(tr("Pakai kode ini"), color = Sky, fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = { TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(code)) }) { Text(tr("Salin kode cadangan"), color = Sky, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Tutup"), color = Dim) } }
    )
}

/** Kunci obrolan belum ada di HP ini: biasanya terisi otomatis begitu perangkat pasangan online; kode manual tetap tersedia. */
@Composable
private fun ChatKeyGate(onCreate: () -> String?, onSet: (String) -> Boolean) {
    var entered by rememberSaveable { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    var manual by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(AppSpace.screen).verticalScroll(rememberScrollState()).testTag("chat_key_gate"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Menyiapkan enkripsi obrolan…"), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(tr("Kunci obrolan dibagikan otomatis antar HP kalian. Obrolan terbuka begitu HP pasangan online dan aplikasinya dibuka. Pesan, stiker, dan catatan keuangan dienkripsi di HP; server tidak bisa membacanya."), color = Dim, fontSize = 13.sp)
        TextButton(onClick = { manual = !manual }, modifier = Modifier.testTag("btn_chat_manual")) {
            Text(if (manual) tr("Sembunyikan kode manual") else tr("Pakai kode manual"), color = Sky)
        }
        if (manual) {
            AppPrimaryButton(text = tr("Buat kode baru"), onClick = { onCreate() }, modifier = Modifier.fillMaxWidth().testTag("btn_create_chat_key"))
            Text(tr("atau, bila pasangan sudah punya kode:"), color = Dim, fontSize = 13.sp)
            OutlinedTextField(
                value = entered, onValueChange = { entered = it.take(32); bad = false },
                label = { Text(tr("Kode dari pasangan")) }, singleLine = true, isError = bad, colors = appFieldColors(), shape = AppFieldShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                supportingText = { if (bad) Text(tr("Kode tidak valid. Cek lagi (20 huruf/angka).")) },
                modifier = Modifier.fillMaxWidth().testTag("input_chat_key")
            )
            AppPrimaryButton(text = tr("Pakai kode ini"), onClick = { if (!onSet(entered)) bad = true }, modifier = Modifier.fillMaxWidth().testTag("btn_set_chat_key"))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Tugas
// ---------------------------------------------------------------------------------------------

private val REMIND_OPTIONS = listOf(null, 0, 15, 60, 1440)

private fun remindLabel(min: Int?): String = when (min) {
    null -> tr("Tanpa pengingat")
    0 -> tr("Tepat waktu")
    15 -> tr("15 menit sebelum")
    60 -> tr("1 jam sebelum")
    1440 -> tr("1 hari sebelum")
    else -> tr("{0} menit sebelum", min)
}

@Composable
internal fun CoupleTasksView(
    tasks: List<CoupleTask>,
    ids: CoupleIdentities,
    onSave: (id: String?, title: String, notes: String, assigneeUid: String, dueAt: Long?, remindBeforeMin: Int?) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    var form by remember { mutableStateOf<CoupleTask?>(null) }
    var adding by remember { mutableStateOf(false) }
    val askNotif = rememberNotificationPermissionRequest()
    val now = System.currentTimeMillis()
    val open = tasks.count { !it.done }

    if (adding || form != null) {
        TaskSheet(
            initial = form, ids = ids,
            onDismiss = { adding = false; form = null },
            onSave = { title, notes, who, due, remind ->
                if (remind != null) askNotif()
                onSave(form?.id, title, notes, who, due, remind)
                adding = false; form = null
            },
            onDelete = form?.let { t -> { onDelete(t.id); form = null } }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("couple_tab_tasks"),
        contentPadding = TaskPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (tasks.isEmpty()) tr("Belum ada tugas") else tr("{0} tugas belum selesai", open),
                    color = Dim, fontSize = AppType.label, modifier = Modifier.weight(1f)
                )
                AppPrimaryButton(text = tr("Tambah tugas"), onClick = { adding = true }, modifier = Modifier.testTag("btn_add_task"))
            }
        }
        if (tasks.isEmpty()) {
            item { EmptyState(icon = "✅", title = tr("Bagi tugas berdua"), subtitle = tr("Tambah tugas, atur siapa yang mengerjakan, dan pasang pengingat.")) }
        }
        items(tasks, key = { it.id }) { t ->
            val overdue = !t.done && t.dueAt != null && t.dueAt < now
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Hairline.copy(alpha = 0.08f))
                    .clickable(role = Role.Button) { form = t }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("task_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = t.done, onCheckedChange = { onToggle(t.id, it) },
                    colors = CheckboxDefaults.colors(checkedColor = Sky, checkmarkColor = OnSky),
                    modifier = Modifier.testTag("task_check")
                )
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(
                        t.title, color = if (t.done) Dim else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        textDecoration = if (t.done) TextDecoration.LineThrough else null
                    )
                    val who = if (t.assigneeUid.isBlank()) tr("Berdua") else ids.name(t.assigneeUid, tr("Pasangan"))
                    val parts = buildList {
                        add(who)
                        t.dueAt?.let { add(SimpleDateFormat("EEE, d MMM HH:mm", Locale.getDefault()).format(Date(it))) }
                        if (t.remindAt != null && !t.done) add("🔔")
                        if (t.done && t.doneByName.isNotBlank()) add(tr("selesai oleh {0}", t.doneByName))
                    }
                    Text(parts.joinToString(" · "), color = if (overdue) Coral else Dim, fontSize = AppType.label)
                    if (t.notes.isNotBlank()) Text(t.notes, color = Dim, fontSize = AppType.label, maxLines = 2)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TaskSheet(
    initial: CoupleTask?,
    ids: CoupleIdentities,
    onDismiss: () -> Unit,
    onSave: (title: String, notes: String, assigneeUid: String, dueAt: Long?, remindBeforeMin: Int?) -> Unit,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(initial?.notes.orEmpty()) }
    var who by rememberSaveable { mutableStateOf(initial?.assigneeUid.orEmpty()) }
    var due by rememberSaveable { mutableStateOf(initial?.dueAt) }
    var remind by rememberSaveable { mutableStateOf(initial?.remindBeforeMin) }
    var tried by remember { mutableStateOf(false) }

    val pickDue = {
        val c = Calendar.getInstance().apply { timeInMillis = due ?: (System.currentTimeMillis() + 3_600_000L) }
        DatePickerDialog(context, { _, y, m, d ->
            TimePickerDialog(context, { _, h, min ->
                due = Calendar.getInstance().apply { set(y, m, d, h, min, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ImeFirstSheetProperties,
        containerColor = SheetSurface
    ) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (initial == null) tr("Tugas baru") else tr("Ubah tugas"), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = title, onValueChange = { title = it.take(200) },
                label = { Text(tr("Tugas")) }, placeholder = { Text(tr("Contoh: bayar listrik")) },
                singleLine = true, isError = tried && title.isBlank(),
                colors = appFieldColors(), shape = AppFieldShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().testTag("input_task_title")
            )
            OutlinedTextField(
                value = notes, onValueChange = { notes = it.take(1000) },
                label = { Text(tr("Catatan (opsional)")) }, maxLines = 3,
                colors = appFieldColors(), shape = AppFieldShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().testTag("input_task_notes")
            )
            FormLabel(tr("Siapa yang mengerjakan"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppChip(text = tr("Berdua"), selected = who.isBlank(), onClick = { who = "" })
                listOf(ids.space.partner1Uid, ids.space.partner2Uid.orEmpty()).filter { it.isNotBlank() }.forEach { uid ->
                    val label = ids.name(uid, tr("Pasangan")).let { if (ids.isMe(uid)) tr("{0} (saya)", it) else it }
                    AppChip(text = label, selected = who == uid, onClick = { who = uid })
                }
            }
            FormLabel(tr("Jatuh tempo (opsional)"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppChip(
                    text = due?.let { SimpleDateFormat("EEE, d MMM HH:mm", Locale.getDefault()).format(Date(it)) } ?: tr("Atur tanggal dan jam"),
                    selected = due != null, onClick = { pickDue() }, modifier = Modifier.testTag("btn_task_due")
                )
                if (due != null) AppChip(text = tr("Hapus jatuh tempo"), selected = false, onClick = { due = null; remind = null })
            }
            if (due != null) {
                FormLabel(tr("Pengingat"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    REMIND_OPTIONS.forEach { m -> AppChip(text = remindLabel(m), selected = remind == m, onClick = { remind = m }) }
                }
            }
            if (tried && title.isBlank()) Text(tr("Isi nama tugas."), color = appExpenseColor(), fontSize = AppType.label)
            AppPrimaryButton(
                text = if (initial == null) tr("Simpan") else tr("Simpan perubahan"),
                onClick = { tried = true; if (title.isNotBlank()) onSave(title.trim(), notes, who, due, if (due != null) remind else null) },
                modifier = Modifier.fillMaxWidth().testTag("btn_save_task")
            )
            if (onDelete != null) {
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("btn_delete_task")) {
                    Text(tr("Hapus tugas"), color = appExpenseColor(), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun onInkColor(): androidx.compose.ui.graphics.Color =
    if (com.example.moneymanager.LocalIsDark.current) androidx.compose.ui.graphics.Color(0xFF14111F) else androidx.compose.ui.graphics.Color.White

/** Status pesan saya: jam = belum sampai server, satu centang = terkirim, dua centang hijau = dibaca pasangan. */
@androidx.compose.runtime.Composable
private fun DeliveryTick(delivery: String, tint: androidx.compose.ui.graphics.Color) {
    val (icon, color, desc) = when (delivery) {
        "pending" -> Triple(androidx.compose.material.icons.Icons.Rounded.Schedule, tint.copy(alpha = 0.7f), tr("Mengirim"))
        "read" -> Triple(androidx.compose.material.icons.Icons.Rounded.DoneAll, com.example.moneymanager.appIncomeColor(), tr("Dibaca"))
        "sent" -> Triple(androidx.compose.material.icons.Icons.Rounded.Done, tint.copy(alpha = 0.7f), tr("Terkirim"))
        else -> return
    }
    Icon(
        icon, contentDescription = desc, tint = color,
        modifier = Modifier.padding(start = 4.dp).size(14.dp).testTag("chat_tick_$delivery")
    )
}


private data class ChatTx(val title: String, val amount: Long, val type: String, val wallet: String, val category: String, val dateMillis: Long)

private fun parseChatTx(body: String): ChatTx? = runCatching {
    val o = org.json.JSONObject(body)
    ChatTx(o.optString("t"), o.optLong("a"), o.optString("y", "EXPENSE"), o.optString("w"), o.optString("c"), o.optLong("d"))
}.getOrNull()

/** Kartu transaksi yang dibagikan di obrolan. */
/** Gelembung pesan pasangan. Efek kaca mati: lapisan obrolan sudah sepadat kartu, jadi gelembungnya sedikit lebih gelap supaya tampak. */
private fun partnerBubble(t: com.example.moneymanager.ThemeDef): androidx.compose.ui.graphics.Color =
    if (com.example.moneymanager.solidTheme()) t.ink.copy(alpha = if (t.dark) 0.14f else 0.08f).compositeOver(t.card) else t.card.copy(alpha = 0.95f)

@OptIn(ExperimentalFoundationApi::class)
@androidx.compose.runtime.Composable
private fun ChatTxCard(m: ChatMessage, mine: Boolean, cardTint: androidx.compose.ui.graphics.Color?, onLongClick: (() -> Unit)?) {
    val tx = parseChatTx(m.body)
    val shape = RoundedCornerShape(16.dp)
    val income = tx?.type == "INCOME"
    Column(
        Modifier.widthIn(max = 280.dp).clip(shape)
            .background(cardTint ?: Hairline.copy(alpha = 0.14f))
            .border(1.dp, (if (income) com.example.moneymanager.appIncomeColor() else Coral).copy(alpha = 0.5f), shape)
            .then(if (onLongClick != null) Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick) else Modifier)
            .padding(12.dp).testTag("chat_tx")
    ) {
        if (tx == null) { Text(tr("Transaksi tidak dapat dibaca"), color = Dim, fontSize = AppType.label); return@Column }
        Text(tr(if (income) "Pemasukan dibagikan" else "Pengeluaran dibagikan"), color = Dim, fontSize = AppType.label)
        Text(tx.title.ifBlank { tx.category }, color = appTextPrimary(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        Text(
            (if (income) "+" else "−") + tx.amount.rp(),
            color = if (income) com.example.moneymanager.appIncomeColor() else appExpenseColor(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
        )
        Text(listOf(tx.category, tx.wallet).filter { it.isNotBlank() }.joinToString(" · ") + " · " + dayLabel(tx.dateMillis, System.currentTimeMillis()), color = Dim, fontSize = AppType.label)
        Row(Modifier.align(Alignment.End).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(timeLabel(m.createdAt), color = Dim.copy(alpha = 0.7f), fontSize = 11.sp)
            if (mine) DeliveryTick(m.delivery, Dim)
        }
    }
}

/** Pilih transaksi bersama untuk dibagikan ke obrolan. */
@OptIn(ExperimentalMaterial3Api::class)
@androidx.compose.runtime.Composable
private fun ChatTxPicker(transactions: List<com.example.data.model.SharedTransaction>, onPick: (com.example.data.model.SharedTransaction) -> Unit, onDismiss: () -> Unit) {
    AppBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ImeFirstSheetProperties, containerColor = SheetSurface
    ) {
        ImeFirstBack(onDismiss)
        Column(Modifier.fillMaxWidth().padding(horizontal = AppSpace.screen).padding(bottom = 24.dp).testTag("chat_tx_picker")) {
            Text(tr("Bagikan transaksi"), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val list = transactions.sortedByDescending { it.dateMillis }.take(40)
            if (list.isEmpty()) EmptyState(icon = "🧾", title = tr("Belum ada transaksi bersama"), subtitle = "")
            else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(list.size, key = { list[it].id }) { i ->
                    val t = list[i]
                    val income = t.type == "INCOME"
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Hairline.copy(alpha = 0.10f))
                            .clickable { onPick(t) }.padding(12.dp).testTag("chat_tx_pick_${t.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.title.ifBlank { t.category }, color = appTextPrimary(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                            Text(t.category + " · " + dayLabel(t.dateMillis, System.currentTimeMillis()), color = Dim, fontSize = AppType.label, maxLines = 1)
                        }
                        Text((if (income) "+" else "−") + t.amount.toLong().rp(), color = if (income) com.example.moneymanager.appIncomeColor() else appExpenseColor(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
