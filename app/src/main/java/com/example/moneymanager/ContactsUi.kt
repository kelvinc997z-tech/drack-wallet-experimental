package com.example.moneymanager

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pilihan cepat nama dari daftar kontak, di bawah kolom nama Utang & Piutang.
 * Menyaring kontak sesuai yang diketik; bila nama belum ada di kontak, tampil tombol simpan.
 */
@Composable
fun ContactPicker(name: String, vm: MainViewModel, accent: Color, onPick: (String) -> Unit) {
    val contacts by vm.contacts.collectAsState()
    var managing by remember { mutableStateOf(false) }
    val q = name.trim()
    val shown = remember(contacts, q) {
        if (q.isEmpty()) contacts else contacts.filter { it.name.contains(q, ignoreCase = true) && !it.name.equals(q, ignoreCase = true) }
    }.take(12)
    val known = contacts.any { it.name.equals(q, ignoreCase = true) }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("contact_picker"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        shown.forEach { c ->
            Pill(c.name, appTextPrimary(), Hairline.copy(alpha = 0.08f)) { onPick(c.name) }
        }
        if (q.isNotEmpty() && !known) {
            Pill(tr("+ Simpan ke kontak"), accent, accent.copy(alpha = 0.14f), Modifier.testTag("btn_save_contact")) { vm.saveContact(q) }
        }
        Pill(if (contacts.isEmpty()) tr("Kontak") else tr("Kelola kontak"), Sky, Color.Transparent, Modifier.testTag("btn_manage_contacts")) { managing = true }
    }
    if (managing) ContactsManagerSheet(vm, onDismiss = { managing = false }, onPick = { onPick(it); managing = false })
}

@Composable
private fun Pill(text: String, color: Color, bg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Lembar kelola kontak: tambah, ubah nama, hapus. Tersinkron ke akun (HP & web). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsManagerSheet(vm: MainViewModel, onDismiss: () -> Unit, onPick: ((String) -> Unit)? = null) {
    val contacts by vm.contacts.collectAsState()
    val debts by vm.debts.collectAsState()
    var newName by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ContactEntity?>(null) }
    var editName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<ContactEntity?>(null) }

    AppBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetSurface, properties = ImeFirstSheetProperties) {
        ImeFirstBack(onDismiss)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(tr("Kontak"), color = appTextPrimary(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(tr("Simpan nama orang yang sering pinjam-meminjam dengan Anda, lalu pilih cepat saat mencatat."), color = appTextDim(), fontSize = 13.sp)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    colors = appFieldColors(),
                    value = newName,
                    onValueChange = { newName = it.take(100) },
                    placeholder = { Text(tr("Nama baru, mis. Budi")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.weight(1f).testTag("contact_new_input"),
                    shape = AppFieldShape
                )
                Button(
                    onClick = { vm.saveContact(newName) { newName = "" } },
                    enabled = newName.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("btn_add_contact")
                ) { Text(tr("Tambah")) }
            }

            if (contacts.isEmpty()) {
                Text(tr("Belum ada kontak."), color = appTextDim(), fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
            contacts.forEach { c ->
                val count = debts.count { it.personName.equals(c.name, ignoreCase = true) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hairline.copy(alpha = 0.05f))
                        .clickable(enabled = onPick != null) { onPick?.invoke(c.name) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Sky.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Text(c.name.take(1).uppercase(), color = Sky, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(c.name, color = appTextPrimary(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (count > 0) tr("{0} catatan utang/piutang", count) else tr("Belum ada catatan"), color = appTextDim(), fontSize = 12.sp)
                    }
                    TextButton(onClick = { editing = c; editName = c.name }) { Text(tr("Ubah"), color = Sky) }
                    TextButton(onClick = { confirmDelete = c }) { Text(tr("Hapus"), color = appExpenseColor()) }
                }
            }
        }
    }

    editing?.let { c ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(tr("Ubah nama kontak")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(colors = appFieldColors(), value = editName, onValueChange = { editName = it.take(100) }, singleLine = true, shape = AppFieldShape,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                    Text(tr("Catatan utang/piutang lama tetap memakai nama sebelumnya."), color = appTextDim(), fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { vm.saveContact(editName, c.note, c.id) { editing = null } }, enabled = editName.isNotBlank()) { Text(tr("Simpan")) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr("Batal")) } }
        )
    }
    confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(tr("Hapus kontak \"{0}\"?", c.name)) },
            text = { Text(tr("Catatan utang/piutang dengan nama ini tidak ikut terhapus.")) },
            confirmButton = { TextButton(onClick = { vm.deleteContact(c.id); confirmDelete = null }) { Text(tr("Hapus"), color = appExpenseColor()) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(tr("Batal")) } }
        )
    }
}
