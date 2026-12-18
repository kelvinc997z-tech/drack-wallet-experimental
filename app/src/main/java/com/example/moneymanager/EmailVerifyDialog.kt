package com.example.moneymanager

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Verifikasi email dengan OTP (Resend, lewat Worker) untuk akun yang sudah ada tetapi belum terverifikasi.
 * Kode dikirim otomatis saat dialog dibuka; [onVerified] dipanggil setelah server menandai email terverifikasi.
 */
@Composable
fun EmailVerifyDialog(email: String, onDismiss: () -> Unit, onVerified: () -> Unit) {
    val context = LocalContext.current
    val service = remember { EmailOtpService(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }

    fun send() {
        if (sending) return
        sending = true; error = null
        scope.launch {
            service.sendOtp(email, "")
                .onSuccess { d ->
                    when (d) {
                        is EmailOtpService.Delivery.LinkSent -> { onVerified(); return@onSuccess } // sudah terverifikasi
                        else -> { info = tr("Kode 6 digit telah dikirim ke {0}. Periksa juga folder Spam.", email); cooldown = EmailOtpService.RESEND_COOLDOWN_S }
                    }
                }
                .onFailure { e ->
                    val m = e.message.orEmpty()
                    val wait = Regex("Tunggu (\\d+) detik").find(m)?.groupValues?.get(1)?.toIntOrNull()
                    if (wait != null) { cooldown = wait; info = tr("Kode sudah dikirim ke {0}.", email) } else error = m.ifBlank { tr("Gagal mengirim kode.") }
                }
            sending = false
        }
    }

    fun verify() {
        if (code.length != EmailOtpService.OTP_LENGTH || verifying) return
        verifying = true; error = null
        scope.launch {
            when (val r = service.verify(code)) {
                EmailOtpService.VerifyResult.Success -> onVerified()
                is EmailOtpService.VerifyResult.Wrong -> { error = tr("Kode salah. Sisa {0} percobaan.", r.attemptsLeft); code = "" }
                EmailOtpService.VerifyResult.Expired -> { error = tr("Kode kedaluwarsa atau sudah dipakai. Minta kode baru."); code = "" }
                EmailOtpService.VerifyResult.TooManyAttempts -> { error = tr("Terlalu banyak percobaan salah. Minta kode baru."); code = "" }
                is EmailOtpService.VerifyResult.Error -> error = r.message
            }
            verifying = false
        }
    }

    LaunchedEffect(Unit) { send() }
    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown -= 1 } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogSurface,
        title = { DialogTitle(tr("Verifikasi email")) },
        text = {
            Column {
                Text(tr("Masukkan 6 digit kode yang kami kirim ke {0}. Kode berlaku 10 menit.", email), color = Dim, fontSize = 13.sp)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { v ->
                        code = v.filter { it.isDigit() }.take(EmailOtpService.OTP_LENGTH)
                        if (code.length == EmailOtpService.OTP_LENGTH) verify()
                    },
                    singleLine = true,
                    placeholder = { Text("••••••", color = Dim, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    textStyle = TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 10.sp, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Sky, unfocusedBorderColor = Dim.copy(alpha = 0.4f), cursorColor = Sky),
                    modifier = Modifier.fillMaxWidth().testTag("input_verify_otp"),
                )
                Spacer(Modifier.height(10.dp))
                when {
                    error != null -> Text(error!!, color = appExpenseColor(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    info != null -> Text(info!!, color = appIncomeColor(), fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
                if (sending) CircularProgressIndicator(color = Sky, strokeWidth = 2.dp, modifier = Modifier.height(18.dp))
                else TextButton(onClick = { send() }, enabled = cooldown == 0) {
                    Text(if (cooldown > 0) tr("Kirim ulang dalam {0} dtk", cooldown) else tr("Kirim ulang kode"), color = if (cooldown > 0) Dim else Sky, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { verify() }, enabled = code.length == EmailOtpService.OTP_LENGTH && !verifying, modifier = Modifier.testTag("btn_verify_otp")) {
                Text(if (verifying) tr("Memeriksa…") else tr("Verifikasi"), color = Sky, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Nanti saja"), color = Dim) } },
    )
}
