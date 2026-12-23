package com.example.moneymanager

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private enum class ButtonPhase { Idle, Loading, Success }

/**
 * Full Sign Up Screen — alur 3 langkah dengan 7 efek:
 * 1. Floating Label  : label input melayang naik & mengecil saat fokus/terisi.
 * 2. Zigzag          : indikator langkah berupa jalur zigzag yang "tergambar" mengikuti progres.
 * 3. Flow Fill       : tombol utama terisi cairan bergelombang seiring kelengkapan form.
 * 4. Load & Success  : tombol menyusut jadi lingkaran pemuat, lalu berubah hijau dengan centang.
 * 5. Push Slide      : langkah baru mendorong langkah lama keluar secara horizontal.
 * 6. Box Bounce      : setiap kotak OTP memantul saat digit diisi (dan bergetar bila salah).
 * 7. Check Draw      : lingkaran & centang tergambar sebagai tanda verifikasi berhasil.
 *
 * Verifikasi memakai OTP 6 digit yang dikirim ke email yang didaftarkan (lihat [EmailOtpService]).
 */
@Composable
fun SignUpFlowScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onSuccessSignUp: () -> Unit,
    onGooseyNotify: (GooseyNotification) -> Unit,
    isDark: Boolean = true,
    onToggleTheme: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val otpService = remember { EmailOtpService(context.applicationContext) }

    val authError by vm.authError.collectAsState()
    val currentUser by vm.user.collectAsState()

    // 1 = Data diri, 2 = Verifikasi OTP, 3 = Selesai
    var step by rememberSaveable { mutableIntStateOf(1) }

    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var submitAttempted by remember { mutableStateOf(false) }

    var infoPhase by remember { mutableStateOf(ButtonPhase.Idle) }
    var verifyPhase by remember { mutableStateOf(ButtonPhase.Idle) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }

    var otp by rememberSaveable { mutableStateOf("") }
    var otpError by remember { mutableStateOf<String?>(null) }
    var otpErrorTick by remember { mutableIntStateOf(0) }
    var resendCooldown by remember { mutableIntStateOf(0) }
    var demoMode by remember { mutableStateOf(false) }
    var sentTo by rememberSaveable { mutableStateOf("") }
    // Mode tautan (tidak dipakai lagi: Supabase mengirim kode OTP di email pendaftaran)
    var linkMode by remember { mutableStateOf(false) }
    var linkBusy by remember { mutableStateOf(false) }
    var deliveryWatch by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val nameValid = fullName.trim().length >= 2
    val emailValid = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val passwordValid = password.length >= 6
    val formProgress = listOf(nameValid, emailValid, passwordValid).count { it } / 3f
    val text = if (isDark) Color.White else Color(0xFF161A17)
    val sub = if (isDark) Dim else Color(0xFF4E5650)

    BackHandler(enabled = step == 2) { step = 1 }

    LaunchedEffect(step, resendCooldown) {
        if (step == 2 && resendCooldown > 0) {
            delay(1000)
            resendCooldown--
        }
    }

    fun completeViaLink() {
        if (step != 2 || verifyPhase != ButtonPhase.Idle) return
        scope.launch {
            verifyPhase = ButtonPhase.Success
            delay(600)
            step = 3
            verifyPhase = ButtonPhase.Idle
        }
    }

    fun switchToLink(reason: String?) {
        if (linkBusy) return
        linkBusy = true
        scope.launch {
            otpService.sendVerificationLink()
                .onSuccess { to ->
                    if (to.isNotBlank()) sentTo = to
                    resendCooldown = EmailOtpService.RESEND_COOLDOWN_S
                    onGooseyNotify(
                        GooseyNotification(
                            title = tr("Kode Baru Dikirim"),
                            message = (reason?.let { "$it " } ?: "") + tr("Cek kotak masuk {0} (juga folder Spam).", to),
                            iconEmoji = "📬",
                            accentColor = Sky,
                            durationMillis = 7000L
                        )
                    )
                }
                .onFailure { e ->
                    onGooseyNotify(GooseyNotification(title = tr("Gagal Mengirim Tautan"), message = e.localizedMessage ?: tr("Periksa koneksi internet."), iconEmoji = "⚠️", accentColor = Coral))
                }
            linkBusy = false
        }
    }

    fun deliverOtp(onDone: (Boolean) -> Unit) {
        deliveryWatch?.cancel()
        scope.launch {
            val res = otpService.sendOtp(email.trim(), fullName.trim())
            res.onSuccess { delivery ->
                otp = ""
                otpError = null
                resendCooldown = EmailOtpService.RESEND_COOLDOWN_S
                when (delivery) {
                    is EmailOtpService.Delivery.Sent -> {
                        demoMode = false
                        sentTo = delivery.email
                        onGooseyNotify(
                            GooseyNotification(
                                title = tr("Mengirim Kode OTP"),
                                message = tr("Cek kotak masuk {0} (juga folder Spam).", delivery.email),
                                iconEmoji = "✉️",
                                accentColor = Mint
                            )
                        )
                    }
                    is EmailOtpService.Delivery.LinkSent -> {
                        // Email sudah terverifikasi: langsung selesai
                        demoMode = false
                        sentTo = delivery.email
                        completeViaLink()
                    }
                    is EmailOtpService.Delivery.Demo -> {
                        demoMode = true
                        sentTo = email.trim()
                        onGooseyNotify(
                            GooseyNotification(
                                title = tr("Mode Demo · Layanan email belum terhubung"),
                                message = tr("Kode OTP Anda: {0}", delivery.code),
                                iconEmoji = "🧪",
                                accentColor = Amber,
                                actionLabel = "Isi",
                                onAction = { otp = delivery.code },
                                durationMillis = 9000L
                            )
                        )
                    }
                }
                onDone(true)
            }.onFailure { e ->
                val msg = tr("Gagal mengirim OTP: {0}", e.localizedMessage ?: "periksa koneksi internet")
                formError = msg
                onGooseyNotify(GooseyNotification(title = tr("Pengiriman Gagal"), message = msg, iconEmoji = "⚠️", accentColor = Coral))
                onDone(false)
            }
        }
    }

    // Deteksi otomatis: setelah pengguna mengklik tautan di email lalu kembali ke aplikasi
    LaunchedEffect(step, linkMode) {
        while (step == 2 && linkMode) {
            delay(4000)
            if (otpService.isEmailVerified()) {
                completeViaLink()
                break
            }
        }
    }

    fun submitInfo() {
        submitAttempted = true
        if (!(nameValid && emailValid && passwordValid) || infoPhase != ButtonPhase.Idle) return
        focusManager.clearFocus()
        keyboard?.hide()
        formError = null
        infoPhase = ButtonPhase.Loading

        val finishToOtp: () -> Unit = {
            deliverOtp { ok ->
                if (ok) {
                    scope.launch {
                        infoPhase = ButtonPhase.Success
                        delay(550)
                        step = 2
                        infoPhase = ButtonPhase.Idle
                    }
                } else {
                    infoPhase = ButtonPhase.Idle
                }
            }
        }

        // Verifikasi email ditunda: akun dibuat, disimpan di database, lalu langsung ke langkah Selesai
        if (!EmailOtpService.EMAIL_VERIFICATION_ENABLED) {
            val finishDone: () -> Unit = {
                scope.launch {
                    infoPhase = ButtonPhase.Success
                    delay(550)
                    step = 3
                    infoPhase = ButtonPhase.Idle
                }
            }
            if (currentUser?.email?.equals(email.trim(), ignoreCase = true) == true) finishDone()
            else { vm.clearAuthError(); vm.signUpWithEmail(email.trim(), password, fullName.trim()) { finishDone() } }
            return
        }

        val signedInSameEmail = currentUser?.email?.equals(email.trim(), ignoreCase = true) == true
        when {
            // Kembali dari langkah OTP: akun sudah dibuat, cukup kirim ulang kode.
            signedInSameEmail || EmailOtpService.pendingEmail.equals(email.trim(), ignoreCase = true) -> finishToOtp()
            else -> {
                vm.clearAuthError()
                vm.signUpWithEmail(email.trim(), password, fullName.trim()) { finishToOtp() }
            }
        }
    }

    // Tampilkan error pendaftaran dari ViewModel (mis. email sudah terdaftar)
    LaunchedEffect(authError) {
        val err = authError ?: return@LaunchedEffect
        if (step == 1 && infoPhase == ButtonPhase.Loading) {
            infoPhase = ButtonPhase.Idle
            formError = err
            onGooseyNotify(GooseyNotification(title = tr("Pendaftaran Gagal"), message = err, iconEmoji = "⚠️", accentColor = Coral))
        }
    }

    fun submitOtp() {
        if (otp.length < EmailOtpService.OTP_LENGTH || verifyPhase != ButtonPhase.Idle) return
        keyboard?.hide()
        verifyPhase = ButtonPhase.Loading
        scope.launch {
            when (val r = otpService.verify(otp)) {
                EmailOtpService.VerifyResult.Success -> {
                    verifyPhase = ButtonPhase.Success
                    delay(600)
                    step = 3
                    verifyPhase = ButtonPhase.Idle
                }
                is EmailOtpService.VerifyResult.Wrong -> {
                    verifyPhase = ButtonPhase.Idle
                    otpError = tr("Kode salah. Sisa percobaan: {0}", r.attemptsLeft)
                    otpErrorTick++
                }
                EmailOtpService.VerifyResult.Expired -> {
                    verifyPhase = ButtonPhase.Idle
                    otpError = tr("Kode sudah kedaluwarsa. Silakan kirim ulang.")
                    otpErrorTick++
                    resendCooldown = 0
                }
                EmailOtpService.VerifyResult.TooManyAttempts -> {
                    verifyPhase = ButtonPhase.Idle
                    otpError = tr("Terlalu banyak percobaan. Kirim ulang kode baru.")
                    otpErrorTick++
                    resendCooldown = 0
                }
                is EmailOtpService.VerifyResult.Error -> {
                    verifyPhase = ButtonPhase.Idle
                    otpError = r.message
                    otpErrorTick++
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 32.dp)
    ) {
        // Top bar
        val backLabel = tr("Kembali")
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp) // layout tetap; Compose memperluas area sentuh efektif ke 48dp
                    .clip(CircleShape)
                    .background(Hairline.copy(alpha = 0.08f))
                    .pressScale { if (step == 2) step = 1 else onBack() }
                    .semantics { contentDescription = backLabel; role = Role.Button }
                    .testTag("btn_signup_back"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = text, modifier = Modifier.size(20.dp))
            }
            if (onToggleTheme != null) {
                FlipKnopDayNight(isDark = isDark, onToggle = onToggleTheme)
            }
        }

        Spacer(Modifier.height(14.dp))

        // 2. ZIGZAG
        ZigzagStepIndicator(
            currentStep = step,
            modifier = Modifier.fillMaxWidth(),
            steps = if (EmailOtpService.EMAIL_VERIFICATION_ENABLED) listOf(tr("Data Diri"), tr("Verifikasi"), tr("Selesai")) else listOf(tr("Data Diri"), tr("Akun"), tr("Selesai"))
        )

        Spacer(Modifier.height(22.dp))

        // 5. PUSH SLIDE
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState > initialState
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(380, easing = EaseOutEntrance)) { full -> dir * full } + fadeIn(tween(220)))
                    .togetherWith(
                        slideOutHorizontally(tween(320, easing = EaseInOutMove)) { full -> -dir * full / 3 } +
                            fadeOut(tween(200)) + scaleOut(tween(320), targetScale = 0.92f)
                    )
                    .using(SizeTransform(clip = false))
            },
            label = "signupPushSlide"
        ) { s ->
            when (s) {
                1 -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(tr("Buat Akun"), color = text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (EmailOtpService.EMAIL_VERIFICATION_ENABLED) tr("Kami akan mengirim 6 digit kode OTP ke email yang Anda daftarkan.")
                        else tr("Akun dan data Anda tersimpan aman di database, bisa dibuka lagi kapan saja dengan email ini."),
                        color = sub, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))

                    // 1. FLOATING LABEL
                    FloatingLabelInput(
                        label = tr("Nama Lengkap"),
                        value = fullName,
                        onValueChange = { fullName = it; formError = null },
                        icon = "👤",
                        isDark = isDark,
                        isValid = nameValid,
                        errorText = if (submitAttempted && !nameValid) tr("Minimal 2 karakter") else null,
                        imeAction = ImeAction.Next,
                        onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                        testTag = "input_signup_fullname"
                    )
                    FloatingLabelInput(
                        label = tr("Alamat Email"),
                        value = email,
                        onValueChange = { email = it.trim(); formError = null },
                        icon = "✉️",
                        keyboardType = KeyboardType.Email,
                        isDark = isDark,
                        isValid = emailValid,
                        errorText = if (submitAttempted && !emailValid) tr("Format email tidak valid") else null,
                        imeAction = ImeAction.Next,
                        onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                        testTag = "input_signup_email"
                    )
                    FloatingLabelInput(
                        label = tr("Kata Sandi"),
                        value = password,
                        onValueChange = { password = it; formError = null },
                        icon = "🔒",
                        isPassword = true,
                        passwordVisible = passwordVisible,
                        onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                        isDark = isDark,
                        isValid = passwordValid,
                        errorText = if (submitAttempted && !passwordValid) tr("Minimal 6 karakter") else null,
                        imeAction = ImeAction.Done,
                        onImeAction = { submitInfo() },
                        testTag = "input_signup_password"
                    )

                    AnimatedVisibility(visible = formError != null) {
                        Text(
                            formError.orEmpty(),
                            color = NavInk.legible(Coral),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    // 3. FLOW FILL + 4. LOAD & SUCCESS
                    LoadAndSuccessButton(
                        text = if (EmailOtpService.EMAIL_VERIFICATION_ENABLED) tr("Daftar & Kirim OTP") else tr("Daftar"),
                        enabled = true,
                        isLoading = infoPhase == ButtonPhase.Loading,
                        isSuccess = infoPhase == ButtonPhase.Success,
                        fillProgress = formProgress,
                        onClick = { submitInfo() },
                        modifier = Modifier.fillMaxWidth().testTag("btn_signup_submit")
                    )

                    Text(
                        tr("Dengan mendaftar, Anda menyetujui Ketentuan & Kebijakan Privasi DRACK Wallet."),
                        color = sub, fontSize = 11.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                }

                2 -> Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(tr("Verifikasi Email"), color = text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        buildString {
                            append(tr("Masukkan 6 digit kode yang kami kirim ke "))
                            append(sentTo.ifBlank { email.trim() })
                            append(tr(". Kode berlaku {0} menit.", EmailOtpService.OTP_TTL_MS / 60_000))
                        },
                        color = sub, fontSize = 13.sp
                    )
                    AnimatedVisibility(visible = linkMode) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Sky.copy(alpha = 0.10f))
                                .padding(14.dp)
                                .testTag("card_verify_link"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppIcon("📬", tint = Sky, size = 20.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(tr("Verifikasi lewat tautan email"), color = text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                tr("Kami mengirim email verifikasi ke {0}. Buka email itu (cek juga folder Spam), lalu kembali ke sini.", sentTo.ifBlank { email.trim() }),
                                color = sub, fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            if (otpService.isEmailVerified()) completeViaLink()
                                            else onGooseyNotify(GooseyNotification(title = tr("Belum Terverifikasi"), message = tr("Tautan di email belum diklik. Coba lagi setelah membukanya."), iconEmoji = "⚠️", accentColor = Amber))
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = BankBlue, contentColor = BankOnPrimary),
                                    modifier = Modifier.testTag("btn_check_link")
                                ) { Text(tr("Saya sudah klik"), fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                                TextButton(onClick = { switchToLink(null) }, enabled = !linkBusy) {
                                    Text(tr("Kirim ulang tautan"), color = Sky, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    if (demoMode) {
                        Text(
                            tr("Mode demo: layanan email belum terhubung di perangkat ini, kode ditampilkan di notifikasi."),
                            color = NavInk.legible(Amber), fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // 6. BOX BOUNCE
                    BoxBounceOtpGroup(
                        digits = List(EmailOtpService.OTP_LENGTH) { i -> otp.getOrNull(i)?.toString() ?: "" },
                        onDigitsChange = { list ->
                            otp = list.joinToString("")
                            otpError = null
                            if (otp.length == EmailOtpService.OTP_LENGTH) submitOtp()
                        },
                        isError = otpError != null,
                        isDark = isDark,
                        errorTick = otpErrorTick,
                        verified = verifyPhase == ButtonPhase.Success
                    )

                    AnimatedVisibility(visible = otpError != null) {
                        Text(otpError.orEmpty(), color = appExpenseColor(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (resendCooldown > 0) {
                            Text(tr("Kirim ulang kode dalam {0}d", resendCooldown), color = sub, fontSize = 12.sp)
                        } else {
                            Text(tr("Tidak menerima kode? "), color = sub, fontSize = 12.sp)
                            Text(
                                tr("Kirim Ulang"),
                                color = Sky,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { deliverOtp { } }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("btn_resend_otp")
                            )
                        }
                    }
                    if (!linkMode && !demoMode) {
                        Text(
                            tr("Kode tidak kunjung datang? Verifikasi lewat tautan email"),
                            color = Sky,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !linkBusy) { switchToLink(null) }
                                .padding(vertical = 2.dp)
                                .testTag("btn_use_link")
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    LoadAndSuccessButton(
                        text = "Verifikasi",
                        enabled = otp.length == EmailOtpService.OTP_LENGTH,
                        isLoading = verifyPhase == ButtonPhase.Loading,
                        isSuccess = verifyPhase == ButtonPhase.Success,
                        fillProgress = otp.length / EmailOtpService.OTP_LENGTH.toFloat(),
                        onClick = { submitOtp() },
                        modifier = Modifier.fillMaxWidth().testTag("btn_verify_otp")
                    )
                }

                else -> CheckDrawCelebrationCard(
                    fullName = fullName,
                    email = sentTo.ifBlank { email.trim() },
                    isDark = isDark,
                    onFinish = {
                        onGooseyNotify(
                            GooseyNotification(
                                title = tr("Akun Berhasil Dibuat"),
                                message = tr("Selamat datang di DRACK Wallet, {0}!", fullName.trim().ifBlank { "Pengguna" }),
                                iconEmoji = "🎉",
                                accentColor = Mint
                            )
                        )
                        onSuccessSignUp()
                    }
                )
            }
        }
    }
}

/**
 * 1. EFFECT: Floating Label Input.
 * Label bergerak lewat graphicsLayer (tanpa relayout) sehingga tidak ada lompatan tata letak.
 */
@Composable
fun FloatingLabelInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    icon: String,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    isDark: Boolean = true,
    testTag: String = "",
    isValid: Boolean = false,
    errorText: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {}
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val floating = focused || value.isNotEmpty()
    val focusRequester = remember { FocusRequester() }

    val t by animateFloatAsState(
        targetValue = if (floating) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "floatLabel"
    )
    val accent = if (isDark) Fresh.DarkAccent else Fresh.LightAccent
    val idleBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF161A17).copy(alpha = 0.12f)
    val borderColor by animateColorAsState(
        targetValue = when {
            errorText != null -> Coral
            focused -> accent
            else -> idleBorder
        },
        label = "floatBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            errorText != null -> Coral
            focused -> accent
            else -> if (isDark) Dim else Color(0xFF4E5650)
        },
        label = "floatLabelColor"
    )
    val textColor = if (isDark) Color.White else Color(0xFF161A17)

    // Isian ditolak: getar horizontal singkat sekali (kecuali "kurangi gerakan")
    val reduceMo = rememberReduceMotion()
    val nudge = remember { Animatable(0f) }
    val hasError = errorText != null
    LaunchedEffect(hasError) {
        if (hasError && !reduceMo) for (x in listOf(-6f, 6f, -4f, 3f, 0f)) nudge.animateTo(x, tween(50))
    }

    Column {
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = nudge.value.dp.toPx() }
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFF6F7F3))
                .border(if (focused) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    focusRequester.requestFocus()
                }
                .padding(horizontal = 16.dp)
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(icon, tint = if (focused) accent else (if (isDark) Dim else Color(0xFF4E5650)), size = 18.dp)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Text(
                        text = label,
                        color = labelColor,
                        fontSize = 14.sp,
                        fontWeight = if (floating) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .graphicsLayer {
                                val s = 1f - 0.22f * t
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                translationY = -11.dp.toPx() * t
                            }
                    )
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        interactionSource = interaction,
                        textStyle = TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = textColor),
                        cursorBrush = SolidColor(accent),
                        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else keyboardType, imeAction = imeAction),
                        keyboardActions = KeyboardActions(onNext = { onImeAction() }, onDone = { onImeAction() }),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .focusRequester(focusRequester)
                            .graphicsLayer { alpha = if (floating) 1f else 0f }
                            .testTag(testTag)
                    )
                }
                if (isPassword && onTogglePasswordVisibility != null) {
                    IconButton(onClick = onTogglePasswordVisibility, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (passwordVisible) tr("Sembunyikan kata sandi") else tr("Tampilkan kata sandi"),
                            tint = if (isDark) Dim else Color(0xFF4E5650),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    AnimatedVisibility(visible = isValid, enter = scaleIn() + fadeIn(), exit = fadeOut()) {
                        AppIcon("✓", tint = Mint, size = 18.dp)
                    }
                }
            }
        }
        AnimatedVisibility(visible = errorText != null) {
            Text(
                errorText.orEmpty(),
                color = NavInk.legible(Coral),
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/**
 * 2. EFFECT: Zigzag Step Indicator.
 * Jalur zigzag "tergambar" (PathMeasure) sampai langkah aktif, dengan titik cahaya yang berjalan.
 */
@Composable
fun ZigzagStepIndicator(
    currentStep: Int,
    modifier: Modifier = Modifier,
    steps: List<String> = listOf(tr("Data Diri"), tr("Verifikasi"), tr("Selesai"))
) {
    val isDark = LocalIsDark.current
    val target = ((currentStep - 1).coerceIn(0, 2)) / 2f
    val drawn by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(700, easing = EaseInOutMove),
        label = "zigzagDrawn"
    )
    val pulse = rememberOneShot(restartKey = currentStep, millis = 1400, delayMs = 700)
    val track = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF161A17).copy(alpha = 0.10f)
    val textColor = if (isDark) Color.White else Color(0xFF161A17)
    val sub = if (isDark) Dim else Color(0xFF4E5650)

    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(36.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val startX = size.width / 6f
                val endX = size.width * 5f / 6f
                val midY = size.height / 2f
                val amp = 7.dp.toPx()
                val segments = 14
                val stepX = (endX - startX) / segments
                val path = Path().apply {
                    moveTo(startX, midY)
                    for (i in 1..segments) {
                        lineTo(startX + i * stepX, if (i == segments) midY else if (i % 2 == 1) midY - amp else midY + amp)
                    }
                }
                drawPath(path, track, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

                val measure = PathMeasure().apply { setPath(path, false) }
                val len = measure.length
                if (drawn > 0f) {
                    val active = Path()
                    measure.getSegment(0f, len * drawn, active, true)
                    drawPath(
                        active,
                        brush = Brush.horizontalGradient(listOf(BankBlue, Mint), startX = startX, endX = endX),
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                // Titik cahaya berjalan di depan progres (menuju langkah berikutnya)
                if (drawn < 1f) {
                    val nextEnd = (drawn + 0.5f).coerceAtMost(1f)
                    val d = len * (drawn + (nextEnd - drawn) * pulse)
                    val pos = measure.getPosition(d)
                    drawCircle(Mint.copy(alpha = 0.35f * (1f - pulse)), radius = 7.dp.toPx(), center = pos)
                    drawCircle(Mint.copy(alpha = 0.9f * (1f - pulse)), radius = 2.5.dp.toPx(), center = pos)
                }
            }
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                steps.forEachIndexed { i, _ ->
                    val n = i + 1
                    val passed = currentStep > n
                    val current = currentStep == n
                    val scale by animateFloatAsState(
                        targetValue = if (current) 1.15f else 1f,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                        label = "zigNode$i"
                    )
                    val bg by animateColorAsState(
                        targetValue = when {
                            passed -> Mint
                            current -> BankBlue
                            else -> if (isDark) Color(0xFF1E2320) else Color(0xFFE1E6DF)
                        },
                        label = "zigNodeBg$i"
                    )
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            if (passed) AppIcon("✓", tint = Color(0xFF041B36), size = 15.dp)
                            else Text("$n", color = if (current) Color.White else sub, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            steps.forEachIndexed { i, title ->
                Text(
                    title,
                    color = if (currentStep == i + 1) textColor else sub,
                    fontSize = 11.sp,
                    fontWeight = if (currentStep == i + 1) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 3. EFFECT: Flow Fill — cairan bergelombang yang naik sesuai [fillProgress] (0..1).
 */
@Composable
fun FlowFillWaveCanvas(
    fillProgress: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(BankBlue, if (isDark) BankBlueMid else Color(0xFF5B3DD6))
) {
    val fill by animateFloatAsState(
        targetValue = fillProgress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "flowFill"
    )
    val phase = rememberSettlingPhase(cycles = 1f, millis = 2200)
    Canvas(modifier) {
        if (fill <= 0.001f) return@Canvas
        val w = size.width
        val h = size.height
        // Cairan mengalir dari kiri ke kanan; tepi depannya bergelombang vertikal.
        val front = w * fill
        val amp = if (fill >= 0.999f) 0f else 6.dp.toPx()
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(front, 0f)
            var y = 0f
            while (y <= h) {
                val x = front + sin((y / h) * 2 * PI + phase).toFloat() * amp
                lineTo(x.coerceIn(0f, w), y)
                y += 4f
            }
            lineTo(front, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path, Brush.horizontalGradient(colors, startX = 0f, endX = w))
    }
}

/**
 * 4. EFFECT: Load & Success Button (dengan 3. Flow Fill sebagai latar).
 * Idle → (ketuk) menyusut menjadi lingkaran pemuat → hijau dengan centang tergambar.
 */
@Composable
fun LoadAndSuccessButton(
    text: String,
    enabled: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSuccess: Boolean = false,
    fillProgress: Float = 1f
) {
    val isDark = LocalIsDark.current
    val compact = isLoading || isSuccess
    val height = 54.dp
    val infinite = rememberInfiniteTransition(label = "loadSpin")
    val spin by infinite.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing)),
        label = "spinAngle"
    )
    val check = remember { Animatable(0f) }
    LaunchedEffect(isSuccess) {
        if (isSuccess) check.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) else check.snapTo(0f)
    }
    val successBg by animateColorAsState(
        targetValue = if (isSuccess) Mint else Color.Transparent,
        animationSpec = tween(220),
        label = "successBg"
    )
    val ready = fillProgress >= 0.999f && enabled

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val targetW = if (compact) height else maxWidth
        val w by animateDpAsState(
            targetValue = targetW,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            label = "loadMorphW"
        )
        val corner by animateDpAsState(if (compact) height / 2 else 18.dp, label = "loadMorphCorner")
        val shape = RoundedCornerShape(corner)

        Box(
            modifier = Modifier
                .width(w)
                .height(height)
                .clip(shape)
                .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE1E6DF))
                .pressScale(enabled = enabled && !compact) { onClick() }
                .semantics { contentDescription = text },
            contentAlignment = Alignment.Center
        ) {
            FlowFillWaveCanvas(
                fillProgress = if (compact) 1f else fillProgress,
                isDark = isDark,
                modifier = Modifier.matchParentSize()
            )
            Box(Modifier.matchParentSize().background(successBg))

            when {
                isSuccess -> Canvas(Modifier.size(22.dp)) {
                    val p = check.value
                    val path = Path().apply {
                        val a = Offset(size.width * 0.1f, size.height * 0.55f)
                        val b = Offset(size.width * 0.4f, size.height * 0.82f)
                        val c = Offset(size.width * 0.92f, size.height * 0.2f)
                        moveTo(a.x, a.y)
                        if (p < 0.4f) {
                            val t = p / 0.4f
                            lineTo(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                        } else {
                            lineTo(b.x, b.y)
                            val t = (p - 0.4f) / 0.6f
                            lineTo(b.x + (c.x - b.x) * t, b.y + (c.y - b.y) * t)
                        }
                    }
                    drawPath(path, Color(0xFF041B36), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                isLoading -> Canvas(Modifier.size(22.dp)) {
                    drawArc(
                        color = Color.White,
                        startAngle = spin,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                else -> Text(
                    text = text,
                    color = if (fillProgress > 0.55f) Color.White else (if (isDark) Color.White.copy(alpha = 0.75f) else Color(0xFF334155)),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1
                )
            }
            if (!ready && !compact) {
                // Lapisan redup halus bila belum siap — tetap bisa diketuk agar validasi muncul
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = if (isDark) 0.08f else 0.02f)))
            }
        }
    }
}

/**
 * 6. EFFECT: Box Bounce OTP.
 * Satu input tersembunyi menangani ketikan, hapus, dan tempel (paste) 6 digit sekaligus;
 * enam kotak di atasnya memantul saat terisi dan bergetar bila kode salah.
 */
@Composable
fun BoxBounceOtpGroup(
    digits: List<String>,
    onDigitsChange: (List<String>) -> Unit,
    isError: Boolean,
    isDark: Boolean,
    errorTick: Int = 0,
    /** true saat kode terverifikasi: kotak menyala berurutan dari kiri ke kanan. */
    verified: Boolean = false
) {
    val length = digits.size
    val value = digits.joinToString("")
    val focusRequester = remember { FocusRequester() }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shake = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        delay(350)
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(errorTick) {
        if (errorTick > 0) {
            for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x, tween(45))
        }
    }

    val cursorAlpha by rememberInfiniteTransition(label = "otpCursor").animateFloat(
        initialValue = 1f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "otpCursorA"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shake.value.dp.toPx() }
    ) {
        BasicTextField(
            value = TextFieldValue(value, selection = TextRange(value.length)),
            onValueChange = { tfv ->
                val clean = tfv.text.filter { it.isDigit() }.take(length)
                if (clean != value) onDigitsChange(List(length) { i -> clean.getOrNull(i)?.toString() ?: "" })
            },
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            modifier = Modifier
                .matchParentSize()
                .focusRequester(focusRequester)
                .graphicsLayer { alpha = 0f }
                .testTag("otp_hidden_input"),
            textStyle = TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Color.Transparent),
            cursorBrush = SolidColor(Color.Transparent)
        )

        Row(
            Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    focusRequester.requestFocus()
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            digits.forEachIndexed { index, d ->
                val filled = d.isNotEmpty()
                val active = focused && index == value.length.coerceAtMost(length - 1) && !(value.length == length && index == length - 1 && filled)
                val bounce = remember { Animatable(1f) }
                val reduceMo = rememberReduceMotion()
                LaunchedEffect(filled) {
                    // Tegas dan tanpa pantulan: mengecil sedikit lalu kembali
                    if (filled && !reduceMo) {
                        bounce.snapTo(0.94f)
                        bounce.animateTo(1f, tween(120, easing = EaseOutEntrance))
                    }
                }
                LaunchedEffect(verified) {
                    if (verified && !reduceMo) {
                        delay(index * 55L)
                        bounce.animateTo(1.07f, tween(110, easing = EaseOutEntrance))
                        bounce.animateTo(1f, tween(160, easing = EaseInOutMove))
                    }
                }
                val border by animateColorAsState(
                    targetValue = when {
                        isError -> Coral
                        active -> if (isDark) Fresh.DarkAccent else Fresh.LightAccent
                        filled -> Mint
                        else -> if (isDark) Color.White.copy(alpha = 0.16f) else Color(0xFF161A17).copy(alpha = 0.14f)
                    },
                    label = "otpBorder$index"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(0.86f)
                        .graphicsLayer {
                            scaleX = bounce.value
                            scaleY = bounce.value
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isError -> Coral.copy(alpha = 0.12f)
                                filled -> Mint.copy(alpha = if (isDark) 0.14f else 0.12f)
                                else -> if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFF6F7F3)
                            }
                        )
                        .border(if (active || filled) 1.8.dp else 1.dp, border, RoundedCornerShape(14.dp))
                        .testTag("otp_box_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    if (filled) {
                        Text(d, color = if (isDark) Color.White else Color(0xFF161A17), fontSize = 22.sp, fontWeight = FontWeight.Black)
                    } else if (active) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(22.dp)
                                .graphicsLayer { alpha = cursorAlpha }
                                .background(if (isDark) Fresh.DarkAccent else Fresh.LightAccent)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 7. EFFECT: Check Draw — lingkaran tergambar, lalu centang, lalu riak cahaya.
 */
@Composable
fun CheckDrawCelebrationCard(
    fullName: String,
    email: String,
    isDark: Boolean,
    onFinish: () -> Unit
) {
    val ring = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val ripple = remember { Animatable(0f) }
    val content = remember { Animatable(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        ring.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        launch { ripple.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) }
        check.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
        content.animateTo(1f, tween(320, easing = EaseOutEntrance))
    }
    val text = if (isDark) Color.White else Color(0xFF161A17)
    val sub = if (isDark) Dim else Color(0xFF4E5650)

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().testTag("check_draw_canvas")) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * 0.34f
                if (ripple.value > 0f) {
                    drawCircle(
                        color = Mint.copy(alpha = 0.35f * (1f - ripple.value)),
                        radius = r * (1f + 0.45f * ripple.value),
                        center = center,
                        style = Stroke(3.dp.toPx())
                    )
                }
                drawCircle(Mint.copy(alpha = 0.14f * ring.value), radius = r, center = center)
                drawArc(
                    color = Mint,
                    startAngle = -90f,
                    sweepAngle = 360f * ring.value,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                )
                val p = check.value
                if (p > 0f) {
                    val a = Offset(center.x - r * 0.45f, center.y + r * 0.02f)
                    val b = Offset(center.x - r * 0.1f, center.y + r * 0.36f)
                    val c = Offset(center.x + r * 0.5f, center.y - r * 0.32f)
                    val path = Path().apply {
                        moveTo(a.x, a.y)
                        if (p < 0.4f) {
                            val t = p / 0.4f
                            lineTo(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                        } else {
                            lineTo(b.x, b.y)
                            val t = (p - 0.4f) / 0.6f
                            lineTo(b.x + (c.x - b.x) * t, b.y + (c.y - b.y) * t)
                        }
                    }
                    drawPath(path, Mint, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.graphicsLayer {
                alpha = content.value
                translationY = (1f - content.value) * 16.dp.toPx()
            }
        ) {
            Text(if (EmailOtpService.EMAIL_VERIFICATION_ENABLED) tr("Email Terverifikasi") else tr("Akun Berhasil Dibuat"), color = text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (EmailOtpService.EMAIL_VERIFICATION_ENABLED) tr("Halo {0}, email {1} berhasil diverifikasi.\nAkun DRACK Wallet Anda sudah aktif.", fullName.trim().ifBlank { "Pengguna" }, email)
                else tr("Halo {0}, akun {1} sudah tersimpan di database.\nMasuk dengan email ini di HP atau website untuk membuka data Anda.", fullName.trim().ifBlank { "Pengguna" }, email),
                color = sub, fontSize = 13.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onFinish,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("btn_signup_finish"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF041B36))
            ) {
                Text(tr("Mulai Kelola Keuangan"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}
