package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SUGGEST = listOf("Kategori mana yang paling boros?", "Berapa aman dipakai per hari?", "Buatkan rencana hemat 3 langkah")

/** Tombol melayang "Tanya Klepon" + sheet obrolan (layar Analisis). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun KleponFab(vm: MainViewModel, monthName: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val fg = if (LocalIsDark.current) androidx.compose.ui.graphics.Color(0xFF14111F) else androidx.compose.ui.graphics.Color.White
    if (!open) Box(
        modifier.size(56.dp).shadow(6.dp, androidx.compose.foundation.shape.CircleShape).clip(androidx.compose.foundation.shape.CircleShape).background(Ink)
            .clickable(role = Role.Button, onClickLabel = tr("Tanya Klepon")) { open = true }.testTag("btn_klepon_fab"),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.AutoAwesome, contentDescription = tr("Tanya Klepon"), tint = fg, modifier = Modifier.size(26.dp))
    }
    if (open) AppBottomSheet(
        onDismissRequest = { open = false },
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = SheetSurface, properties = ImeFirstSheetProperties
    ) {
        ImeFirstBack { open = false }
        KleponChatCard(vm, monthName)
    }
}

/** Isi obrolan Klepon: obrolan lanjutan dengan data bulan terpilih, sama seperti di website. */
@Composable
fun KleponChatCard(vm: MainViewModel, monthName: String) {
    val msgs by vm.kleponMsgs.collectAsState()
    val thinking by vm.kleponThinking.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    val send = { text: String -> if (text.isNotBlank() && !thinking) { vm.askKlepon(text, monthName); q = "" } }
    Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 20.dp).testTag("klepon_chat")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Sky, modifier = Modifier.size(18.dp))
            Text(tr("Tanya Klepon"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (msgs.isNotEmpty()) Text(
                tr("Hapus"), color = Dim, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { vm.resetKleponChat() }.padding(8.dp).testTag("klepon_chat_clear")
            )
        }
        Spacer(Modifier.height(8.dp))
        if (msgs.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SUGGEST.forEach { s ->
                    Text(
                        tr(s), color = appTextPrimary(), fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hairline.copy(alpha = 0.10f))
                            .clickable(role = Role.Button) { send(tr(s)) }.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            val scroll = androidx.compose.foundation.rememberScrollState()
            LaunchedEffect(msgs.size, thinking) { scroll.animateScrollTo(scroll.maxValue) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(scroll)) {
                msgs.forEach { m ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                        Text(
                            m.text, color = if (m.mine) (if (LocalIsDark.current) androidx.compose.ui.graphics.Color(0xFF14111F) else androidx.compose.ui.graphics.Color.White) else appTextPrimary(),
                            fontSize = 14.sp, lineHeight = 20.sp,
                            modifier = Modifier.widthIn(max = 300.dp)
                                .clip(RoundedCornerShape(16.dp)).background(if (m.mine) Ink else Hairline.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 8.dp).testTag(if (m.mine) "klepon_msg_me" else "klepon_msg_ai")
                        )
                    }
                }
                if (thinking) Text(tr("Klepon sedang berpikir..."), color = Dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp).testTag("klepon_thinking"))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = q, onValueChange = { q = it.take(300) },
                placeholder = { Text(tr("Tanya Klepon tentang keuangan bulan ini…"), fontSize = 13.sp) },
                maxLines = 3, colors = appFieldColors(), shape = AppFieldShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { send(q) }),
                modifier = Modifier.weight(1f).testTag("input_klepon")
            )
            val ok = q.isNotBlank() && !thinking
            Box(
                Modifier.size(52.dp).clip(AppFieldShape).background(if (ok) Ink else Hairline.copy(alpha = 0.10f))
                    .clickable(enabled = ok, role = Role.Button, onClickLabel = tr("Kirim")) { send(q) }.testTag("btn_klepon_send"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Send, contentDescription = tr("Kirim"), tint = if (ok) (if (LocalIsDark.current) androidx.compose.ui.graphics.Color(0xFF14111F) else androidx.compose.ui.graphics.Color.White) else Dim)
            }
        }
        Text(tr("Jawaban Klepon bukan nasihat keuangan profesional."), color = Dim, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
