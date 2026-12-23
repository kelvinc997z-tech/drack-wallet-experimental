package com.example.ui.screens

import com.example.moneymanager.NavInk
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoupleSpace
import com.example.data.repository.CoupleRepository
import com.example.moneymanager.AppChipShape
import com.example.moneymanager.AppFieldShape
import com.example.moneymanager.AppPrimaryButton
import com.example.moneymanager.AppSpace
import com.example.moneymanager.AppType
import com.example.moneymanager.Coral
import com.example.moneymanager.DialogSurface
import com.example.moneymanager.DialogTitle
import com.example.moneymanager.Dim
import com.example.moneymanager.FormLabel
import com.example.moneymanager.GlassCard
import com.example.moneymanager.GooseyCenter
import com.example.moneymanager.Hairline
import com.example.moneymanager.Ink
import com.example.moneymanager.appIncomeColor
import com.example.moneymanager.OnSky
import com.example.moneymanager.Sky
import com.example.moneymanager.appFieldColors
import com.example.moneymanager.appSubtleFill
import com.example.moneymanager.appTextDim
import com.example.moneymanager.pressScale
import com.example.moneymanager.tr

/** Peran yang bisa dipilih (disimpan apa adanya, ditampilkan lewat tr()). */
internal val COUPLE_ROLES = listOf("Suami", "Istri", "Pasangan")

// ---------------------------------------------------------------------------------------------
// Bagikan & salin
// ---------------------------------------------------------------------------------------------

/** Buka lembar bagikan Android berisi tautan dan kode undangan. */
fun shareCoupleInvite(context: Context, space: CoupleSpace) {
    val text = tr(
        "Yuk kelola uang bersama di DRACK Wallet. Buka tautan ini: {0}\nAtau buka Ruang Pasangan, pilih Punya kode, lalu masukkan: {1}",
        space.inviteLink, space.inviteCode
    )
    val send = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    runCatching { context.startActivity(Intent.createChooser(send, tr("Bagikan undangan"))) }
        .onFailure { copyCoupleText(context, space.inviteLink, tr("Tautan undangan disalin")) }
}

/** Salin [text] ke papan klip lalu tampilkan [toast]. */
fun copyCoupleText(context: Context, text: String, toast: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("DRACK Wallet", text))
    GooseyCenter.toast(toast)
}

// ---------------------------------------------------------------------------------------------
// Belum masuk akun
// ---------------------------------------------------------------------------------------------

/**
 * Ruang Pasangan memakai akun email DRACK yang sama dengan aplikasi, lalu terhubung lewat kode undangan.
 * Tombol membuka layar Masuk aplikasi.
 */
@Composable
fun CoupleSignInRequired(onLogin: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = AppSpace.xl)
            .padding(bottom = AppSpace.bottomBar),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        HeartBadge()
        Spacer(Modifier.height(18.dp))
        Text(
            tr("Masuk untuk memakai Ruang Pasangan"),
            color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            tr("Kamu dan pasangan masing-masing masuk dengan akun email DRACK sendiri, lalu terhubung lewat kode undangan."),
            color = Dim, fontSize = AppType.body, textAlign = TextAlign.Center, lineHeight = 20.sp
        )
        Spacer(Modifier.height(24.dp))
        AppPrimaryButton(
            text = tr("Masuk ke akun DRACK"),
            onClick = onLogin,
            modifier = Modifier.fillMaxWidth().testTag("btn_couple_login")
        )

        Spacer(Modifier.height(16.dp))
        Text(
            tr("Belum punya akun? Daftar dari layar Masuk."),
            color = Dim, fontSize = AppType.label, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun HeartBadge() {
    Box(
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(Sky.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Favorite, contentDescription = null, tint = Sky, modifier = Modifier.size(34.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Buat ruang / gabung dengan kode
// ---------------------------------------------------------------------------------------------

/**
 * Sudah masuk, belum punya ruang. [onCreateSpace] dan [onJoinSpace] menerima callback galat agar pesan
 * tampil di bawah tombol (bukan hanya notifikasi yang cepat hilang).
 */
@Composable
fun CouplePairingScreen(
    accountLabel: String,
    defaultName: String,
    initialInviteCode: String?,
    busy: Boolean,
    onCreateSpace: (partnerName: String, partnerRole: String, coupleName: String, onError: (String) -> Unit) -> Unit,
    onJoinSpace: (inviteInput: String, partnerName: String, partnerRole: String, onError: (String) -> Unit) -> Unit
) {
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableIntStateOf(if (initialInviteCode != null) 1 else 0) } // 0 = buat, 1 = punya kode
    var coupleName by rememberSaveable { mutableStateOf(tr("Rumah Tangga Kita")) }
    var myName by rememberSaveable { mutableStateOf(defaultName) }
    var createRole by rememberSaveable { mutableStateOf("Suami") }
    var joinRole by rememberSaveable { mutableStateOf("Istri") }
    var inviteInput by rememberSaveable(initialInviteCode) { mutableStateOf(initialInviteCode.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppSpace.screen)
            .padding(top = 4.dp, bottom = AppSpace.bottomBar),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeartBadgeSmall()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Satu ruang untuk berdua"), color = Ink, fontSize = AppType.sectionTitle, fontWeight = FontWeight.SemiBold)
                    Text(
                        tr("Catat kas bersama, target impian, dan daftar belanja dengan pasangan."),
                        color = Dim, fontSize = AppType.label, lineHeight = 17.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // Langkah yang sedang Anda kerjakan ditandai penuh
            StepLine("1", tr("Salah satu membuat ruang."), active = mode == 0)
            StepLine("2", tr("Kirim kode undangan ke pasangan."))
            StepLine("3", tr("Pasangan pilih Punya kode, lalu masukkan kodenya."), active = mode == 1)
            if (accountLabel.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(tr("Masuk sebagai {0}", accountLabel), color = Dim, fontSize = AppType.caption)
            }
        }

        CoupleSegmented(
            options = listOf(tr("Buat ruang"), tr("Punya kode")),
            selected = mode,
            onSelect = { mode = it; error = null },
            modifier = Modifier.fillMaxWidth()
        )

        GlassCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (mode == 0) {
                    OutlinedTextField(
                        value = coupleName,
                        onValueChange = { coupleName = it.take(60); error = null },
                        label = { Text(tr("Nama ruang")) },
                        placeholder = { Text(tr("Rumah Tangga Kita")) },
                        singleLine = true,
                        colors = appFieldColors(),
                        shape = AppFieldShape,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("input_couple_name")
                    )
                    NicknameField(myName, { myName = it; error = null }, onDone = { focus.clearFocus() })
                    FormLabel(tr("Peran kamu"))
                    RoleChips(selected = createRole, onSelect = { createRole = it })
                } else {
                    InviteCodeField(value = inviteInput, onValueChange = { inviteInput = it; error = null })
                    NicknameField(myName, { myName = it; error = null }, onDone = { focus.clearFocus() })
                    FormLabel(tr("Peran kamu"))
                    RoleChips(selected = joinRole, onSelect = { joinRole = it })
                }

                error?.let { InlineError(it) }

                AppPrimaryButton(
                    text = if (mode == 0) tr("Buat ruang") else tr("Gabung"),
                    loading = busy,
                    onClick = {
                        focus.clearFocus()
                        error = null
                        if (myName.isBlank()) {
                            error = tr("Isi nama panggilan kamu.")
                        } else if (mode == 0) {
                            onCreateSpace(myName, createRole, coupleName.ifBlank { tr("Rumah Tangga Kita") }) { error = it }
                        } else if (CoupleRepository.parseInviteCode(inviteInput) == null) {
                            error = tr("Kode tidak valid. Bentuknya DW- lalu 8 huruf/angka, contoh DW-AB12CD34.")
                        } else {
                            onJoinSpace(inviteInput, myName, joinRole) { error = it }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(if (mode == 0) "btn_create_couple_space" else "btn_join_couple_space")
                )
            }
        }

        Text(
            tr("Satu ruang hanya untuk 2 akun: kamu dan pasangan."),
            color = Dim, fontSize = AppType.label, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Dialog bergabung dengan kode, dibuka dari ruang yang masih menunggu pasangan atau dari tautan undangan. */
@Composable
fun JoinWithCodeDialog(
    initialCode: String,
    defaultName: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onJoin: (inviteInput: String, partnerName: String, partnerRole: String, onError: (String) -> Unit) -> Unit
) {
    var inviteInput by rememberSaveable { mutableStateOf(initialCode) }
    var myName by rememberSaveable { mutableStateOf(defaultName) }
    var role by rememberSaveable { mutableStateOf("Istri") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = DialogSurface,
        title = { DialogTitle(tr("Gabung ke ruang pasangan")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    tr("Ruang kamu yang sekarang belum punya pasangan dan akan dihapus beserta catatannya."),
                    color = appTextDim(), fontSize = 13.sp, lineHeight = 18.sp
                )
                InviteCodeField(value = inviteInput, onValueChange = { inviteInput = it; error = null })
                NicknameField(myName, { myName = it; error = null }, onDone = {})
                RoleChips(selected = role, onSelect = { role = it })
                error?.let { InlineError(it) }
            }
        },
        confirmButton = {
            AppPrimaryButton(
                text = tr("Gabung"),
                loading = busy,
                onClick = {
                    error = when {
                        myName.isBlank() -> tr("Isi nama panggilan kamu.")
                        CoupleRepository.parseInviteCode(inviteInput) == null -> tr("Kode tidak valid. Bentuknya DW- lalu 8 huruf/angka, contoh DW-AB12CD34.")
                        else -> null
                    }
                    if (error == null) onJoin(inviteInput, myName, role) { error = it }
                },
                modifier = Modifier.testTag("btn_join_dialog_confirm")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(tr("Batal"), color = Dim) }
        }
    )
}

// ---------------------------------------------------------------------------------------------
// Komponen kecil
// ---------------------------------------------------------------------------------------------

/** Kolom kode/tautan undangan dengan tombol tempel dan keterangan kode yang terbaca. */
@Composable
internal fun InviteCodeField(value: String, onValueChange: (String) -> Unit) {
    val context = LocalContext.current
    val parsed = remember(value) { CoupleRepository.parseInviteCode(value) }
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(200)) },
        label = { Text(tr("Kode atau tautan undangan")) },
        placeholder = { Text("DW-AB12CD34") },
        singleLine = true,
        colors = appFieldColors(),
        shape = AppFieldShape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
        trailingIcon = {
            IconButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                if (text.isNotBlank()) onValueChange(text.trim().take(200))
                else GooseyCenter.toast(tr("Papan klip kosong"))
            }) {
                Icon(Icons.Default.ContentPaste, contentDescription = tr("Tempel"), tint = Sky)
            }
        },
        supportingText = when {
            value.isBlank() -> ({ Text(tr("Tempel tautan dari pasangan, atau ketik kodenya."), color = Dim) })
            parsed != null -> ({ Text(tr("Kode terbaca: {0}", parsed), color = appIncomeColor()) })
            else -> ({ Text(tr("Kode belum lengkap"), color = Dim) })
        },
        modifier = Modifier.fillMaxWidth().testTag("input_invite_code")
    )
}

@Composable
private fun NicknameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(40)) },
        label = { Text(tr("Nama panggilan kamu")) },
        singleLine = true,
        colors = appFieldColors(),
        shape = AppFieldShape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().testTag("input_couple_nickname")
    )
}

@Composable
private fun RoleChips(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        COUPLE_ROLES.forEach { role ->
            val isSelected = role == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(AppChipShape)
                    .background(if (isSelected) Sky.copy(alpha = 0.18f) else appSubtleFill())
                    .border(1.dp, if (isSelected) Sky else Color.Transparent, AppChipShape)
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onSelect(role) }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tr(role), color = if (isSelected) Sky else Ink, fontSize = AppType.label,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

/** Kontrol segmen dua/tiga pilihan, radius kontrol 14. */
@Composable
internal fun CoupleSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentFor: @Composable (Int) -> Color = { Sky },
    onAccentFor: @Composable (Int) -> Color = { OnSky }
) {
    Row(
        modifier
            .clip(AppFieldShape)
            .background(Hairline.copy(alpha = 0.07f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { i, label ->
            val isSelected = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(com.example.moneymanager.AppTileShape)
                    .background(if (isSelected) accentFor(i) else Color.Transparent)
                    .defaultMinSize(minHeight = 48.dp)
                    .pressScale(onClick = { onSelect(i) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (isSelected) onAccentFor(i) else Dim,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun InlineError(text: String) {
    Text(
        text, color = NavInk.legible(Coral), fontSize = AppType.label, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(com.example.moneymanager.AppTileShape)
            .background(Coral.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("couple_inline_error")
    )
}

@Composable
private fun StepLine(number: String, text: String, active: Boolean = false) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (active) Sky else Sky.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) { Text(number, color = if (active) OnSky else Sky, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ink, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
internal fun HeartBadgeSmall() {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Sky.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Favorite, contentDescription = null, tint = Sky, modifier = Modifier.size(20.dp))
    }
}
