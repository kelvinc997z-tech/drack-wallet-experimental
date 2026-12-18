package com.example.moneymanager

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun backupTime(ms: Long): String =
    if (ms <= 0) "-" else SimpleDateFormat("d MMM yyyy, HH:mm", I18n.locale).format(Date(ms))

private fun sizeLabel(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

/**
 * Profil → Data → Cadangan & Pulihkan.
 * Utama: Cadangan Cloud DRACK (database aplikasi, per akun email); pemulihan dikonfirmasi kata sandi akun.
 * Tambahan: simpan/buka file .json manual.
 */
@Composable
fun CloudBackupSection(
    isDark: Boolean,
    signedInEmail: String?,
    onNotify: (GooseyNotification) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var auto by remember { mutableStateOf(CloudBackup.autoEnabled(context)) }
    var lastAt by remember(signedInEmail) { mutableStateOf(CloudBackup.lastBackupAt(context)) }
    var backups by remember { mutableStateOf<List<CloudBackup.Backup>?>(null) }
    // Cadangan yang dipilih untuk dipulihkan, menunggu konfirmasi kata sandi akun
    var confirmFor by remember { mutableStateOf<CloudBackup.Backup?>(null) }
    var confirmPassword by remember { mutableStateOf("") }
    var confirmError by remember { mutableStateOf<String?>(null) }
    var pendingJsonData by remember { mutableStateOf<ByteArray?>(null) }
    var pendingEncrypted by remember { mutableStateOf(false) }
    // Dialog kata sandi untuk menyimpan file terenkripsi
    var showExport by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf("") }
    var exportPass2 by remember { mutableStateOf("") }
    var exportError by remember { mutableStateOf<String?>(null) }
    // File terenkripsi yang menunggu kata sandi untuk dibuka
    var pendingEnc by remember { mutableStateOf<ByteArray?>(null) }
    var openPass by remember { mutableStateOf("") }
    var openError by remember { mutableStateOf<String?>(null) }
    val signedIn = signedInEmail != null

    fun ok(title: String, msg: String, emoji: String = "☁️") =
        onNotify(GooseyNotification(title = title, message = msg, iconEmoji = emoji, accentColor = Mint))
    fun fail(title: String, e: Throwable?) =
        onNotify(GooseyNotification(title = title, message = e?.message ?: tr("Terjadi kesalahan."), iconEmoji = "⚠️", accentColor = Coral))

    fun runOp(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        scope.launch { try { block() } catch (e: Exception) { fail(tr("Cadangan Cloud"), e) } finally { busy = null } }
    }

    fun confirmRestore() {
        val target = confirmFor ?: return
        if (confirmPassword.isEmpty()) { confirmError = tr("Masukkan kata sandi akun."); return }
        runOp("restore") {
            try {
                CloudBackup.confirmPassword(confirmPassword)
            } catch (e: CloudBackup.BackupException) {
                confirmError = e.message
                return@runOp
            }
            confirmFor = null
            confirmPassword = ""
            CloudBackup.restore(context, target)
                .onSuccess { ok(tr("Restore Berhasil!"), tr("Dipulihkan: {0} transaksi, {1} rekening, {2} kantong.", it.txCount, it.accountCount, it.pocketCount), "🎉") }
                .onFailure { fail(tr("Gagal Memulihkan"), it) }
        }
    }

    // ---- file manual (.json) ----
    val createDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val data = pendingJsonData
        pendingJsonData = null
        if (uri == null || data == null) { busy = null; return@rememberLauncherForActivityResult }
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(data) }
                        ?: throw IllegalStateException(tr("Tidak dapat menulis file."))
                }
                ok(tr("File Tersimpan"), if (pendingEncrypted) tr("File cadangan terenkripsi (.drack) berhasil disimpan.") else tr("File cadangan .json berhasil disimpan."), "💾")
            } catch (e: Exception) { fail(tr("Gagal Menyimpan"), e) } finally { busy = null }
        }
    }
    val openDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runOp("file") {
            val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                ?: throw IllegalStateException(tr("Gagal membaca berkas."))
            if (BackupCrypto.isEncrypted(bytes)) {
                // File .drack: minta kata sandi dulu (dialog di bawah)
                openPass = ""; openError = null; pendingEnc = bytes
                return@runOp
            }
            GoogleDriveBackupManager.restoreFromInputStream(context, bytes.inputStream())
                .onSuccess { ok(tr("Restore Berhasil!"), tr("Dipulihkan: {0} transaksi, {1} rekening, {2} kantong.", it.txCount, it.accountCount, it.pocketCount), "🎉") }
                .onFailure { fail(tr("Gagal Memulihkan"), it) }
        }
    }

    fun startExport(password: CharArray) {
        busy = "file"
        scope.launch {
            try {
                val plain = GoogleDriveBackupManager.createBackupPayload(context).toByteArray(Charsets.UTF_8)
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                pendingJsonData = withContext(Dispatchers.Default) { BackupCrypto.encrypt(plain, password) }
                pendingEncrypted = true
                createDocLauncher.launch("drack_wallet_backup_$stamp.drack")
            } catch (e: Exception) { busy = null; fail(tr("Gagal Membuat Cadangan"), e) }
        }
    }

    fun confirmExport() {
        when {
            exportPass.length < BackupCrypto.MIN_PASSWORD -> exportError = tr("Kata sandi minimal {0} karakter.", BackupCrypto.MIN_PASSWORD)
            exportPass != exportPass2 -> exportError = tr("Konfirmasi kata sandi tidak sama.")
            else -> {
                val pw = exportPass.toCharArray()
                showExport = false; exportPass = ""; exportPass2 = ""
                startExport(pw)
            }
        }
    }

    fun confirmOpenEncrypted() {
        val data = pendingEnc ?: return
        if (openPass.isEmpty()) { openError = tr("Masukkan kata sandi file."); return }
        runOp("file") {
            val plain = try {
                withContext(Dispatchers.Default) { BackupCrypto.decrypt(data, openPass.toCharArray()) }
            } catch (_: BackupCrypto.WrongPasswordException) {
                openError = tr("Kata sandi salah. Coba lagi."); return@runOp
            } catch (e: BackupCrypto.UnsupportedFormatException) {
                pendingEnc = null; openPass = ""
                fail(tr("Gagal Memulihkan"), IllegalArgumentException(tr(e.message ?: "File rusak.")))
                return@runOp
            }
            pendingEnc = null; openPass = ""
            GoogleDriveBackupManager.restoreFromInputStream(context, plain.inputStream())
                .onSuccess { ok(tr("Restore Berhasil!"), tr("Dipulihkan: {0} transaksi, {1} rekening, {2} kantong.", it.txCount, it.accountCount, it.pocketCount), "🎉") }
                .onFailure { fail(tr("Gagal Memulihkan"), it) }
        }
    }

    GlassCard(modifier = modifier.fillMaxWidth().testTag("section_cloud_backup")) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .background(BankBlue.copy(alpha = 0.20f))
                        .border(1.dp, BankBlue.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { AppIcon("☁️", size = 21.dp) }
                Column(Modifier.weight(1f)) {
                    Text(tr("Cadangan Cloud DRACK"), color = appTextPrimary(), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (signedIn) tr("Cadangan terakhir di HP ini: {0}", backupTime(lastAt)) else tr("Masuk dengan email untuk memakai"),
                        color = if (signedIn) Mint else appTextDim(), fontSize = 11.sp
                    )
                }
                if (busy != null) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Sky)
            }

            Text(
                if (signedIn) tr("Salinan data disimpan di database DRACK, terhubung ke akun {0}. ", signedInEmail) +
                    tr("Memulihkan cadangan wajib memasukkan kata sandi akun kamu.")
                else tr("Masuk atau daftar dengan email di halaman ini. Setelah itu data kamu ") +
                    tr("otomatis tersimpan di database dan bisa dicadangkan serta dipulihkan."),
                color = appTextDim(), fontSize = 12.sp, lineHeight = 17.sp
            )

            if (signedIn) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            runOp("backup") {
                                val b = CloudBackup.backupNow(context)
                                lastAt = CloudBackup.lastBackupAt(context)
                                ok(tr("Backup Berhasil!"), tr("{0} transaksi tersimpan di Cadangan Cloud. {1} cadangan terbaru disimpan.", b.txCount, CloudBackup.KEEP), "💾")
                            }
                        },
                        enabled = busy == null,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_backup_cloud"),
                        shape = AppButtonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = BankBlue, contentColor = BankOnPrimary)
                    ) { Text(tr("Backup sekarang"), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    Button(
                        onClick = { runOp("list") { backups = CloudBackup.list(context) } },
                        enabled = busy == null,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_restore_cloud"),
                        shape = AppButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appControlFill(),
                            contentColor = Sky
                        )
                    ) { Text(tr("Pulihkan…"), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Backup otomatis tiap 4 jam"), color = appTextPrimary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(tr("Di latar belakang saat ada internet, hanya bila data berubah"), color = appTextDim(), fontSize = 11.sp)
                    }
                    AppSwitch(
                        checked = auto,
                        onCheckedChange = { auto = it; CloudBackup.setAutoEnabled(context, it) },
                        modifier = Modifier.testTag("switch_auto_cloud"),
                        colors = appSwitchColors(Mint, OnBright)
                    )
                }
            }

            // File manual
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline.copy(alpha = 0.12f)))
            Text(tr("File manual (.drack / .json)"), color = appTextDim(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(tr("Simpan ke file dikunci dengan kata sandi (AES-256). File .json lama tetap bisa dibuka."), color = appTextDim(), fontSize = 11.sp, lineHeight = 15.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    onClick = { exportPass = ""; exportPass2 = ""; exportError = null; showExport = true },
                    enabled = busy == null,
                    modifier = Modifier.weight(1f).testTag("btn_export_json")
                ) { Text(tr("Simpan ke file"), color = Sky, fontSize = 12.sp) }
                TextButton(
                    onClick = { openDocLauncher.launch(arrayOf("*/*")) },
                    enabled = busy == null,
                    modifier = Modifier.weight(1f).testTag("btn_import_json")
                ) { Text(tr("Buka file"), color = Sky, fontSize = 12.sp) }
            }
        }
    }

    // Kata sandi untuk menyimpan file terenkripsi
    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Kunci file cadangan")) },
            text = {
                ExportPasswordContent(
                    pass = exportPass, onPass = { exportPass = it; exportError = null },
                    pass2 = exportPass2, onPass2 = { exportPass2 = it; exportError = null },
                    error = exportError
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmExport() }, enabled = busy == null, modifier = Modifier.testTag("btn_export_encrypted")) {
                    Text(tr("Simpan terenkripsi"), color = appIncomeColor(), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showExport = false }) { Text(tr("Batal"), color = Dim) } }
        )
    }

    // Kata sandi untuk membuka file .drack
    if (pendingEnc != null) {
        AlertDialog(
            onDismissRequest = { if (busy == null) { pendingEnc = null; openPass = "" } },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Buka file terenkripsi")) },
            text = { OpenPasswordContent(pass = openPass, onPass = { openPass = it; openError = null }, error = openError) },
            confirmButton = {
                TextButton(onClick = { confirmOpenEncrypted() }, enabled = busy == null, modifier = Modifier.testTag("btn_confirm_open_encrypted")) {
                    Text(tr("Pulihkan"), color = appIncomeColor(), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { pendingEnc = null; openPass = "" }, enabled = busy == null) { Text(tr("Batal"), color = Dim) } }
        )
    }

    // Daftar cadangan
    backups?.let { list ->
        AlertDialog(
            onDismissRequest = { backups = null },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Pilih Cadangan")) },
            text = {
                if (list.isEmpty()) {
                    Text(tr("Belum ada cadangan untuk akun ini. Ketuk \"Backup sekarang\" dulu."), color = Dim, fontSize = 13.sp)
                } else {
                    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEachIndexed { i, b ->
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(Hairline.copy(alpha = 0.08f))
                                    .clickable(enabled = busy == null) { backups = null; confirmFor = b; confirmPassword = ""; confirmError = null }
                                    .padding(12.dp)
                                    .testTag("cloud_backup_$i")
                            ) {
                                Text(backupTime(b.createdAt) + if (i == 0) "  · terbaru" else "", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    listOf(tr("{0} transaksi", b.txCount), tr("{0} rekening", b.accountCount), sizeLabel(b.sizeBytes), b.device)
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    color = Dim, fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { backups = null }) { Text(tr("Tutup"), color = Sky) } }
        )
    }

    // Konfirmasi kata sandi akun sebelum memulihkan
    confirmFor?.let { b ->
        AlertDialog(
            onDismissRequest = { if (busy == null) confirmFor = null },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Pulihkan cadangan?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("Data dari cadangan {0} akan digabung ke data saat ini (data dengan ID sama ditimpa), ", backupTime(b.createdAt)) +
                            tr("lalu ikut tersinkron ke akun kamu. Masukkan kata sandi akun {0} untuk melanjutkan.", signedInEmail),
                        color = Dim, fontSize = 13.sp
                    )
                    OutlinedTextField(
                        colors = appFieldColors(),
                        shape = AppFieldShape,
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; confirmError = null },
                        singleLine = true,
                        label = { Text(tr("Kata sandi akun")) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 15.sp),
                        modifier = Modifier.fillMaxWidth().testTag("input_restore_password")
                    )
                    confirmError?.let { Text(it, color = appExpenseColor(), fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = { confirmRestore() }, enabled = busy == null, modifier = Modifier.testTag("btn_confirm_restore_cloud")) {
                    Text(tr("Pulihkan"), color = appIncomeColor(), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmFor = null; confirmPassword = "" }, enabled = busy == null) { Text(tr("Batal"), color = Dim) } }
        )
    }
}

@Composable
internal fun ExportPasswordContent(
    pass: String, onPass: (String) -> Unit, pass2: String, onPass2: (String) -> Unit,
    error: String?
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            tr("File disimpan terenkripsi (.drack). Tanpa kata sandi ini file tidak bisa dibuka, dan kata sandi tidak bisa dipulihkan. Catat di tempat aman."),
            color = Dim, fontSize = 13.sp
        )
        PasswordField(tr("Kata sandi file"), pass, onPass, "input_export_password")
        PasswordField(tr("Ulangi kata sandi"), pass2, onPass2, "input_export_password2")
        error?.let { Text(it, color = appExpenseColor(), fontSize = 12.sp) }
    }
}

@Composable
internal fun OpenPasswordContent(pass: String, onPass: (String) -> Unit, error: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("File ini dikunci dengan kata sandi. Masukkan kata sandi yang dipakai saat menyimpan."), color = Dim, fontSize = 13.sp)
        PasswordField(tr("Kata sandi file"), pass, onPass, "input_open_password")
        error?.let { Text(it, color = appExpenseColor(), fontSize = 12.sp) }
    }
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit, tag: String) {
    OutlinedTextField(
        colors = appFieldColors(), shape = AppFieldShape,
        value = value, onValueChange = onChange,
        singleLine = true, label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 15.sp),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}
