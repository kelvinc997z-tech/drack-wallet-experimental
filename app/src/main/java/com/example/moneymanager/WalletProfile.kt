package com.example.moneymanager

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Profil dompet yang bisa diatur sendiri oleh pengguna (mis. nama dompet di Beranda).
 * Disimpan di SharedPreferences dan bersifat reaktif: semua tampilan yang membaca
 * [WalletProfile.name] langsung berubah setelah disimpan.
 */
object WalletProfile {
    const val DEFAULT_NAME = "Dompet DRACK"
    const val MAX_LENGTH = 24
    private const val PREFS = "drackwallet_profile"
    private const val KEY_NAME = "wallet_name"

    var name by mutableStateOf(DEFAULT_NAME)
        private set

    private var loaded = false

    /** Muat nama tersimpan (aman dipanggil berkali-kali). */
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_NAME
    }

    /** Simpan nama baru. Nama kosong dikembalikan ke [DEFAULT_NAME]. Mengembalikan nama yang dipakai. */
    fun rename(context: Context, newName: String): String {
        val clean = sanitize(newName).ifEmpty { DEFAULT_NAME }
        name = clean
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_NAME, clean).apply()
        // Sebarkan ke akun cloud (website & perangkat lain) bila sinkronisasi aktif
        CloudSync.active?.pushWalletName(clean)
        return clean
    }

    /** Terapkan nama dari cloud tanpa mengunggahnya balik. */
    fun applyRemoteName(context: Context, remote: String) {
        val clean = sanitize(remote).ifEmpty { DEFAULT_NAME }
        if (clean == name) return
        name = clean
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_NAME, clean).apply()
    }

    fun sanitize(input: String): String =
        input.replace(Regex("\\s+"), " ").trim().take(MAX_LENGTH)
}

/** Dialog untuk mengganti nama dompet. */
@Composable
fun EditWalletNameDialog(onDismiss: () -> Unit, withAvatar: Boolean = false) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(WalletProfile.name) }
    val clean = WalletProfile.sanitize(text)

    fun save() {
        val saved = WalletProfile.rename(context, text)
        GooseyCenter.show(
            GooseyNotification(
                title = tr("Nama Dompet Diperbarui"),
                message = tr("Sekarang bernama \"{0}\"", saved),
                iconEmoji = "✏️",
                accentColor = Mint
            )
        )
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogSurface,
        shape = RoundedCornerShape(24.dp),
        title = { Text(tr(if (withAvatar) "Ubah profil" else "Ubah Nama Dompet"), color = Ink, fontWeight = FontWeight.Bold, fontSize = AppType.dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (withAvatar) {
                    LaunchedEffect(Unit) { AvatarStore.load(context) }
                    AvatarChooser((clean.firstOrNull { it.isLetterOrDigit() } ?: 'D').uppercaseChar().toString())
                }
                Text(tr("Nama ini tampil di Beranda dan hanya tersimpan di perangkat ini."), color = Dim, fontSize = 12.sp)
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= WalletProfile.MAX_LENGTH + 4) text = it },
                    singleLine = true,
                    placeholder = { Text(WalletProfile.DEFAULT_NAME, color = Dim) },
                    supportingText = {
                        Text("${clean.length}/${WalletProfile.MAX_LENGTH}", color = Dim, fontSize = 11.sp)
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    shape = AppFieldShape,
                    colors = appFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("input_wallet_name")
                )
                TextButton(
                    onClick = { text = WalletProfile.DEFAULT_NAME },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(tr("Kembalikan ke \"{0}\"", WalletProfile.DEFAULT_NAME), color = Sky, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { save() },
                shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = BankBlue, contentColor = BankOnPrimary),
                modifier = Modifier.testTag("btn_save_wallet_name")
            ) { Text(tr("Simpan"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Batal"), color = Dim) }
        }
    )
}
