package com.example.moneymanager

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.DatePickerDialog
import androidx.compose.ui.platform.LocalContext
import com.example.report.TransactionExportHelper
import com.example.security.BiometricAuthManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun EmailAuthScreen(
    vm: MainViewModel,
    onBack: (() -> Unit)? = null,
    onSuccessLogin: (() -> Unit)? = null,
    isDark: Boolean = true,
    onToggleTheme: ((Boolean) -> Unit)? = null,
    onNavigateToSignUp: (() -> Unit)? = null,
    onGooseyNotify: ((GooseyNotification) -> Unit)? = null,
    /** Buka Kategori & Subkategori (nama + ikon). */
    onOpenManageCategories: (() -> Unit)? = null,
    /** Buka layar Utang & Piutang. */
    onOpenDebts: (() -> Unit)? = null,
    /** Buka Ruang Pasangan. */
    onOpenCouple: (() -> Unit)? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val currentUser by vm.user.collectAsState()
    val authLoading by vm.authLoading.collectAsState()
    val authError by vm.authError.collectAsState()

    // 0: Masuk (Sign in), 1: Daftar (Sign up)
    var isSignUpMode by remember { mutableStateOf(false) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var localNotice by remember { mutableStateOf<String?>(null) }
    var isSuccessNotice by remember { mutableStateOf(false) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf<PinSetupMode?>(null) }
    val lockContext = LocalContext.current
    LaunchedEffect(Unit) { AppLockState.refresh(lockContext) }
    var showRenameWallet by remember { mutableStateOf(false) }
    var showVerifyEmail by remember { mutableStateOf(false) }
    var emailVerifiedNow by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }

    val emailValid = remember(email) {
        email.isNotBlank() && android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    }
    val passwordValid = remember(password) {
        password.length >= 6
    }
    val confirmPasswordValid = remember(password, confirmPassword, isSignUpMode) {
        !isSignUpMode || password == confirmPassword
    }

    val canSubmit = emailValid && passwordValid && confirmPasswordValid && !authLoading

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding() // kolom & tombol tidak tertutup keyboard (edge-to-edge)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .padding(bottom = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top navigation bar
        ScreenHeader(
            title = if (currentUser != null) tr("Profil Akun") else tr("Autentikasi"),
            subtitle = if (currentUser != null) tr("Pengaturan, keamanan & data akun") else tr("Masuk untuk sinkronisasi antar perangkat"),
            onBack = onBack
        )

        // If User is already signed in
        val user = currentUser
        if (user != null) {
            val st by vm.state.collectAsState()
            ProfileHeaderCard(
                displayName = WalletProfile.name,
                email = user.email,
                isVerified = if (EmailOtpService.EMAIL_VERIFICATION_ENABLED) (user.isEmailVerified || emailVerifiedNow) else null,
                onVerifyEmail = if (EmailOtpService.EMAIL_VERIFICATION_ENABLED && user.email != null) ({ showVerifyEmail = true }) else null,
                stats = listOf(
                    "Rekening" to st.accounts.size.toString(),
                    "Kantong" to st.pockets.size.toString(),
                    tr("Transaksi bln ini") to st.monthTx.size.toString()
                ),
                onEditName = { showRenameWallet = true },
                modifier = Modifier.padding(top = 4.dp)
            )
            if (showVerifyEmail && user.email != null) {
                EmailVerifyDialog(
                    email = user.email!!,
                    onDismiss = { showVerifyEmail = false },
                    onVerified = {
                        showVerifyEmail = false
                        emailVerifiedNow = true
                        onGooseyNotify?.invoke(GooseyNotification(title = tr("Email Terverifikasi"), message = tr("{0} berhasil diverifikasi.", user.email), iconEmoji = "✅", accentColor = Mint))
                    },
                )
            }
        } else {
            // Masuk dengan email yang belum terverifikasi: minta kode OTP dari email
            val pendingVerify by vm.pendingVerifyEmail.collectAsState()
            pendingVerify?.let { pe ->
                EmailVerifyDialog(
                    email = pe,
                    onDismiss = { vm.clearPendingVerify() },
                    onVerified = {
                        vm.clearPendingVerify()
                        vm.clearAuthError()
                        onGooseyNotify?.invoke(GooseyNotification(title = tr("Email Terverifikasi"), message = tr("{0} berhasil diverifikasi.", pe), iconEmoji = "✅", accentColor = Mint))
                    },
                )
            }
            // Header Branding
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 4.dp).themeScrim(16.dp, 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Sky.copy(alpha = 0.15f))
                    .border(1.5.dp, Sky.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = Sky,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = tr("DRACK Wallet Manager"),
                color = Ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isSignUpMode) tr("Daftar akun baru dengan email") else tr("Masuk dengan email untuk sinkronisasi"),
                color = Dim,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }

        // Mode Switcher: Masuk vs Daftar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .controlBase(RoundedCornerShape(14.dp), Hairline.copy(alpha = 0.08f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val tabs = listOf(false to tr("Masuk"), true to tr("Daftar Akun Baru"))
            tabs.forEach { (mode, label) ->
                val selected = isSignUpMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) (if (ThemeState.theme != null) ButtonFill else Sky.copy(alpha = 0.25f)) else Color.Transparent)
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected && ThemeState.theme == null) Sky else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            if (mode && onNavigateToSignUp != null) {
                                onNavigateToSignUp()
                            } else {
                                isSignUpMode = mode
                                vm.clearAuthError()
                                localNotice = null
                            }
                        }
                        .padding(vertical = 10.dp)
                        .testTag(if (mode) "signup_tab" else "signin_tab"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) (if (ThemeState.theme != null) OnButton else Sky) else Dim,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // Error / Notice Display
        val currentError = authError ?: (if (!isSuccessNotice) localNotice else null)
        if (!currentError.isNullOrBlank()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_error_box")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Peringatan",
                        tint = Coral,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = currentError,
                        color = NavInk.legible(Coral),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        if (isSuccessNotice && localNotice != null) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Sukses",
                        tint = Mint,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = localNotice.orEmpty(),
                        color = NavInk.legible(Mint),
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Form Fields in GlassCard
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            // Email Field
            Text(tr("Alamat Email"), color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    vm.clearAuthError()
                },
                placeholder = { Text(tr("nama@email.com"), color = Dim) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("email_input"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                leadingIcon = {
                    Icon(Icons.Default.Email, contentDescription = tr("Email"), tint = if (emailValid) Sky else Dim)
                },
                isError = email.isNotBlank() && !emailValid,
                colors = appFieldColors(),
                shape = AppFieldShape
            )

            Spacer(Modifier.height(12.dp))

            // Password Field
            Text(tr("Kata Sandi"), color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    vm.clearAuthError()
                },
                placeholder = { Text(tr("Minimal 6 karakter"), color = Dim) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("password_input"),
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                leadingIcon = {
                    Icon(Icons.Default.Lock, contentDescription = "Password", tint = if (passwordValid) Sky else Dim)
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (passwordVisible) tr("Sembunyikan") else tr("Tampilkan"),
                            tint = Dim
                        )
                    }
                },
                isError = password.isNotEmpty() && !passwordValid,
                colors = appFieldColors(),
                shape = AppFieldShape
            )

            // Confirm Password Field (Sign Up only)
            if (isSignUpMode) {
                Spacer(Modifier.height(12.dp))
                Text(tr("Konfirmasi Kata Sandi"), color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    placeholder = { Text(tr("Ulangi kata sandi"), color = Dim) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_password_input"),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    leadingIcon = {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = if (confirmPassword.isNotEmpty() && confirmPasswordValid) Mint else Dim
                        )
                    },
                    isError = confirmPassword.isNotEmpty() && !confirmPasswordValid,
                    colors = appFieldColors(),
                    shape = AppFieldShape
                )
            }

            // Forgot password button (Sign in only)
            if (!isSignUpMode) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = tr("Lupa kata sandi?"),
                        color = Sky,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable {
                                resetEmailInput = email
                                showForgotPasswordDialog = true
                            }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }

        // Primary Submit Button
        Button(
            onClick = {
                if (canSubmit) {
                    if (isSignUpMode) {
                        vm.signUpWithEmail(
                            email = email.trim(),
                            password = password,
                            onSuccess = {
                                localNotice = tr("Akun berhasil dibuat dan kamu telah masuk!")
                                isSuccessNotice = true
                                onSuccessLogin?.invoke()
                            }
                        )
                    } else {
                        vm.signInWithEmail(
                            email = email.trim(),
                            password = password,
                            onSuccess = {
                                localNotice = tr("Berhasil masuk ke DRACK Wallet!")
                                isSuccessNotice = true
                                onSuccessLogin?.invoke()
                            }
                        )
                    }
                }
            },
            enabled = canSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .then(if (canSubmit) Modifier.clip(RoundedCornerShape(14.dp)) else Modifier.controlBase(AppButtonShape, Color.Transparent))
                .testTag("submit_auth_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = ButtonFill,
                contentColor = OnButton,
                disabledContainerColor = Hairline.copy(alpha = 0.12f),
                disabledContentColor = Dim
            )
        ) {
            if (authLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = OnButton,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(tr("Memproses..."), fontWeight = FontWeight.Bold)
            } else {
                Text(
                    text = if (isSignUpMode) tr("Daftar Akun Baru") else tr("Masuk dengan Email"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }

        // Divider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = Hairline.copy(alpha = 0.15f))
            Text(" ATAU ", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp).themeScrim(8.dp, 2.dp))
            HorizontalDivider(modifier = Modifier.weight(1f), color = Hairline.copy(alpha = 0.15f))
        }

        // Guest / Offline Mode Button
        OutlinedButton(
            onClick = {
                onBack?.invoke() ?: onSuccessLogin?.invoke()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .controlBase(AppButtonShape, Color.Transparent),
            shape = AppButtonShape,
            border = BorderStroke(1.dp, appOutline()),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink)
        ) {
            Icon(Icons.Default.Storage, contentDescription = null, tint = Mint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Lanjutkan Mode Offline"))
        }

        Text(
            text = tr("Semua transaksi kamu secara otomatis disimpan secara aman di penyimpanan lokal perangkat, bahkan tanpa koneksi internet."),
            color = Dim,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 12.dp).themeScrim(12.dp, 6.dp)
        )
        } // End of unauthenticated else block

        val context = LocalContext.current
        var isBioEnabled by remember {
            mutableStateOf(BiometricAuthManager.isBiometricLockEnabled(context))
        }

        // --- Pengaturan: daftar menu; tiap baris membuka halamannya sendiri (SettingsHost, SettingsPrefs.kt) ---
        val ctx = context
        var pickLang by remember { mutableStateOf(false) }
        remember { NotifPrefs.init(ctx); true }
        val subCount by vm.subcategories.collectAsState()
        val debtList by vm.debts.collectAsState()
        val activeDebts = debtList.count { !it.isSettled }
        val sync by vm.syncStatus.collectAsState()
        val (syncTitle, syncColor) = when (sync) {
            is CloudSync.Status.Active -> tr("Tersinkron dengan website") to Mint
            CloudSync.Status.Connecting -> tr("Menghubungkan…") to Sky
            is CloudSync.Status.Paused -> tr("Dijeda") to Amber
            is CloudSync.Status.Error -> tr("Bermasalah") to Coral
            CloudSync.Status.Off -> tr("Nonaktif") to Dim
        }
        val syncShort = when (sync) {
            is CloudSync.Status.Active -> tr("Tersinkron")
            CloudSync.Status.Off -> tr("Hanya di HP")
            else -> syncTitle
        }
        val appVersion = remember {
            try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        }
        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
        val hasFinance = onOpenManageCategories != null || onOpenDebts != null || onOpenCouple != null

        SettingsHost(
            onPickLanguage = { pickLang = true },
            extraPage = { route, _, back ->
                when (route) {
                    SettingsRoute.CATAT -> SettingsPageFrame(tr("Catat otomatis"), "settings_page_catat", back) { NotifCaptureSection() }
                    SettingsRoute.KEUANGAN -> SettingsPageFrame(tr("Kategori & keuangan"), "settings_page_keuangan", back) {
                        SettingsSection("", Modifier.testTag("finance_settings_card")) {
                            if (onOpenManageCategories != null) {
                                SettingsRow(
                                    icon = "🏷️", accent = Color(0xFFF472B6),
                                    title = tr("Kategori & Subkategori"),
                                    subtitle = tr("{0} subkategori dengan nama & ikon sendiri", subCount.size),
                                    onClick = onOpenManageCategories,
                                    modifier = Modifier.testTag("btn_settings_categories"),
                                    trailing = { Text("›", color = Dim, fontSize = 22.sp) }
                                )
                            }
                            if (onOpenManageCategories != null && onOpenDebts != null) SettingsDivider()
                            if (onOpenDebts != null) {
                                SettingsRow(
                                    icon = "🤝", accent = Color(0xFFA78BFA),
                                    title = tr("Utang & Piutang"),
                                    subtitle = tr("Pinjaman dengan nama, rekening, tanggal & jam"),
                                    onClick = onOpenDebts,
                                    modifier = Modifier.testTag("btn_settings_debts"),
                                    trailing = {
                                        if (activeDebts > 0) SettingsValueChip(tr("{0} aktif", activeDebts), Warn)
                                        else Text("›", color = Dim, fontSize = 22.sp)
                                    }
                                )
                            }
                            if (onOpenCouple != null) {
                                if (onOpenManageCategories != null || onOpenDebts != null) SettingsDivider()
                                SettingsRow(
                                    icon = "❤", accent = Coral,
                                    title = tr("Pasangan"),
                                    subtitle = tr("Kelola keuangan berdua"),
                                    onClick = onOpenCouple,
                                    modifier = Modifier.testTag("btn_settings_couple"),
                                    trailing = { Text("›", color = Dim, fontSize = 22.sp) }
                                )
                            }
                        }
                    }
                    SettingsRoute.KEAMANAN -> SettingsPageFrame(tr("Keamanan"), "settings_page_keamanan", back) {
                        SettingsSection("", Modifier.testTag("biometric_security_card")) {
                            SettingsRow(
                                icon = if (isBioEnabled) "🔒" else "🔓",
                                accent = if (isBioEnabled) Mint else Dim,
                                title = tr("Kunci sidik jari"),
                                subtitle = if (isBioEnabled) tr("Aplikasi dikunci dengan sidik jari / PIN HP")
                                           else tr("Kunci DRACK Wallet dengan sidik jari"),
                                trailing = {
                                    AppSwitch(
                                        checked = isBioEnabled,
                                        onCheckedChange = { newState ->
                                            isBioEnabled = newState
                                            BiometricAuthManager.setBiometricLockEnabled(context, newState)
                                            AppLockState.refresh(context)
                                            GooseyCenter.toast(if (newState) tr("Kunci biometrik berhasil diaktifkan") else tr("Kunci biometrik dinonaktifkan"))
                                        },
                                        modifier = Modifier.testTag("biometric_toggle_switch"),
                                        colors = appSwitchColors(Mint, OnBright)
                                    )
                                }
                            )
                            SettingsDivider()
                            val pinOn = AppLockState.pin
                            SettingsRow(
                                icon = "🔢",
                                accent = if (pinOn) Mint else Sky,
                                title = tr("PIN Aplikasi"),
                                subtitle = if (pinOn) tr("PIN 6 digit dipakai saat membuka aplikasi")
                                           else tr("Buka aplikasi dengan PIN 6 digit"),
                                onClick = { pinDialog = if (pinOn) PinSetupMode.Change else PinSetupMode.Create },
                                modifier = Modifier.testTag("btn_app_pin"),
                                trailing = { SettingsValueChip(if (pinOn) tr("Aktif") else tr("Atur"), if (pinOn) Mint else Sky) }
                            )
                            if (pinOn) {
                                SettingsDivider()
                                SettingsRow(
                                    icon = "🗑", accent = Coral,
                                    title = tr("Hapus PIN"),
                                    subtitle = tr("Perlu PIN saat ini untuk menghapus"),
                                    onClick = { pinDialog = PinSetupMode.Remove }
                                )
                            }
                            val signedInEmail = currentUser?.email
                            if (signedInEmail != null) {
                                SettingsDivider()
                                SettingsRow(
                                    icon = "🔑", accent = Sky,
                                    title = tr("Ganti Kata Sandi"),
                                    subtitle = tr("Kirim tautan ganti kata sandi ke {0}", signedInEmail),
                                    onClick = {
                                        vm.sendPasswordReset(signedInEmail) {
                                            GooseyCenter.show(
                                                GooseyNotification(
                                                    title = tr("Tautan Terkirim"),
                                                    message = tr("Cek email {0} untuk mengganti kata sandi.", signedInEmail),
                                                    iconEmoji = "✉️",
                                                    accentColor = Mint
                                                )
                                            )
                                        }
                                    },
                                    trailing = { Text("›", color = Dim, fontSize = 22.sp) },
                                    modifier = Modifier.testTag("btn_change_password")
                                )
                            }
                        }
                    }
                    SettingsRoute.DATA -> SettingsPageFrame(tr("Data & cadangan"), "settings_page_data", back) {
                        SettingsSection("") {
                            SettingsRow(
                                icon = "☁", accent = syncColor,
                                title = tr("Sinkronisasi Cloud"),
                                subtitle = when (val st = sync) {
                                    is CloudSync.Status.Active -> tr("Data yang sama dipakai di website & perangkat lain")
                                    CloudSync.Status.Connecting -> tr("Menyambungkan data ke akun kamu")
                                    is CloudSync.Status.Paused -> st.reason
                                    is CloudSync.Status.Error -> st.message
                                    CloudSync.Status.Off -> tr("Masuk dengan akun agar data tersinkron ke website")
                                },
                                trailing = { SettingsValueChip(syncShort, syncColor) },
                                modifier = Modifier.testTag("row_cloud_sync")
                            )
                            SettingsDivider()
                            ExpandableSettingsRow(
                                icon = "💾", accent = Sky,
                                title = tr("Cadangan & Pulihkan"),
                                subtitle = tr("Cadangan Cloud DRACK atau file")
                            ) {
                                CloudBackupSection(
                                    isDark = isDark,
                                    signedInEmail = currentUser?.email,
                                    onNotify = { onGooseyNotify?.invoke(it) }
                                )
                            }
                            SettingsDivider()
                            ExpandableSettingsRow(
                                icon = "📄", accent = Amber,
                                title = tr("Ekspor Data Transaksi"),
                                subtitle = tr("Excel, CSV, atau PDF dengan filter")
                            ) {
                                AccountTransactionExportCard(vm = vm)
                            }
                        }
                    }
                    SettingsRoute.PRO -> SettingsPageFrame(tr("DRACK Pro"), "settings_page_pro", back) { ProSection(title = "") }
                    SettingsRoute.TENTANG -> SettingsPageFrame(tr("Tentang"), "settings_page_tentang", back) {
                        SettingsSection("") {
                            SettingsRow(
                                icon = "ℹ️", accent = Sky,
                                title = tr("DRACK Wallet"),
                                subtitle = (if (appVersion.isNotBlank()) "v$appVersion\n" else "") + "© PT DRACK THINGS INDONESIA"
                            )
                            SettingsDivider()
                            SettingsRow(
                                icon = "🛡️", accent = Mint,
                                title = tr("Kebijakan Privasi"),
                                onClick = { runCatching { uriHandler.openUri("https://drack.site/privasi") } },
                                modifier = Modifier.testTag("btn_privacy_policy"),
                                trailing = { Text("›", color = Dim, fontSize = 22.sp) }
                            )
                        }
                    }
                }
            }
        ) { open ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SettingsGroup(null, preferenceRows(open))
                SettingsGroup(null, buildList {
                    add { SettingsNavRow("🔔", tr("Catat otomatis"), if (NotifPrefs.enabled) tr("Nyala") else tr("Mati"), "pref_catat", accent = Amber) { open(SettingsRoute.CATAT) } }
                    if (hasFinance) add { SettingsNavRow("🏷️", tr("Kategori & keuangan"), if (activeDebts > 0) tr("{0} utang aktif", activeDebts) else null, "pref_keuangan", accent = Color(0xFFA78BFA)) { open(SettingsRoute.KEUANGAN) } }
                })
                SettingsGroup(null, listOf(
                    { SettingsNavRow("🔒", tr("Keamanan"), if (isBioEnabled || AppLockState.pin) tr("Terkunci") else tr("Tanpa kunci"), "pref_keamanan", accent = Mint) { open(SettingsRoute.KEAMANAN) } },
                    { SettingsNavRow("☁", tr("Data & cadangan"), syncShort, "pref_data", accent = Sky) { open(SettingsRoute.DATA) } },
                ))
                SettingsGroup(null, listOf(
                    { SettingsNavRow("⭐", tr("DRACK Pro"), if (!Pro.loaded) null else if (Pro.isPro) tr("Aktif") else tr("Belum Pro"), "pref_pro", accent = Amber) { open(SettingsRoute.PRO) } },
                    { SettingsNavRow("ℹ️", tr("Tentang"), if (appVersion.isNotBlank()) "v" + appVersion.substringBefore("-") else null, "pref_tentang", accent = Sky) { open(SettingsRoute.TENTANG) } },
                ))
                if (currentUser != null) {
                    SettingsGroup(null, listOf({
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp))
                                .clickable { showSignOutConfirm = true }.padding(horizontal = 4.dp).testTag("btn_sign_out"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) { Text(tr("Keluar dari akun"), color = NavInk.legible(Coral), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    }))
                }
            }
        }
        if (pickLang) {
            AlertDialog(
                onDismissRequest = { pickLang = false },
                title = { Text(tr("Bahasa aplikasi")) },
                text = {
                    Column {
                        I18n.Lang.entries.forEach { l ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        pickLang = false
                                        if (l != I18n.lang) {
                                            I18n.set(ctx, l)
                                            (ctx as? android.app.Activity)?.recreate()
                                        }
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp)
                                    .testTag("lang_${l.code}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = l == I18n.lang, onClick = null)
                                Spacer(Modifier.width(12.dp))
                                Text(l.label, color = Ink, fontSize = 15.sp)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(tr("Mata uang tampilan diatur terpisah di Pengaturan."), color = Dim, fontSize = 12.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { pickLang = false }) { Text(tr("Tutup")) } }
            )
        }
    }

    if (showRenameWallet) {
        EditWalletNameDialog(onDismiss = { showRenameWallet = false }, withAvatar = true)
    }

    pinDialog?.let { mode ->
        PinSetupDialog(mode = mode, onDismiss = { pinDialog = null }, onDone = { pinDialog = null })
    }

    // Konfirmasi keluar akun
    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = DialogSurface,
            title = { DialogTitle(tr("Keluar dari akun?")) },
            text = {
                Text(
                    tr("Perubahan terakhir dikirim dulu ke cloud, lalu data akun dihapus dari HP ini agar tidak terlihat orang lain. ") +
                        tr("Masuk lagi dengan email yang sama untuk memuat semua data kamu."),
                    color = Dim, fontSize = 13.sp, lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        vm.signOut()
                        localNotice = tr("Berhasil keluar dari akun")
                        isSuccessNotice = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Color(0xFF2A0A0A)),
                    shape = AppButtonShape,
                    modifier = Modifier.testTag("btn_confirm_sign_out")
                ) { Text(tr("Keluar"), fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }) { Text(tr("Batal"), color = Dim) } }
        )
    }

    // Forgot Password Dialog
    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showForgotPasswordDialog = false },
            containerColor = DialogSurface,
            title = {
                Text(tr("Reset Kata Sandi"), color = Ink, fontWeight = FontWeight.Bold, fontSize = AppType.dialogTitle)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("Masukkan email yang terdaftar untuk menerima tautan pemulihan kata sandi:"),
                        color = Dim,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = resetEmailInput,
                        onValueChange = { resetEmailInput = it },
                        placeholder = { Text(tr("nama@email.com"), color = Dim) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = appFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (resetEmailInput.isNotBlank()) {
                            vm.sendPasswordReset(
                                email = resetEmailInput.trim(),
                                onSuccess = {
                                    showForgotPasswordDialog = false
                                    localNotice = tr("Tautan reset telah dikirim ke {0}", resetEmailInput.trim())
                                    isSuccessNotice = true
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton)
                ) {
                    Text(tr("Kirim Tautan"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotPasswordDialog = false }) {
                    Text(tr("Batal"), color = Dim)
                }
            }
        )
    }
}

@Composable
private fun AccountTransactionExportCard(vm: MainViewModel) {
    val context = LocalContext.current
    val allTxs by vm.allTransactions.collectAsState()
    val state by vm.state.collectAsState()
    val allCategories = CategoryRegistry.all

    var selectedFormat by remember { mutableStateOf(TransactionExportHelper.ExportFormat.XLS) }
    var selectedType by remember { mutableStateOf(TransactionExportHelper.FilterType.ALL) }
    var selectedCategoryId by remember { mutableStateOf("ALL") }
    var startDateMillis by remember { mutableStateOf<Long?>(null) }
    var endDateMillis by remember { mutableStateOf<Long?>(null) }
    var datePreset by remember { mutableStateOf("Semua") }

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", I18n.locale) }

    fun pickDate(initialMillis: Long?, onDatePicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply {
            if (initialMillis != null) timeInMillis = initialMillis
        }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val pickedCal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onDatePicked(pickedCal.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val currentFilter = remember(selectedType, selectedCategoryId, startDateMillis, endDateMillis) {
        TransactionExportHelper.ExportFilter(
            type = selectedType,
            categoryId = selectedCategoryId,
            startMillis = startDateMillis,
            endMillis = endDateMillis
        )
    }

    val filteredList = remember(allTxs, currentFilter) {
        TransactionExportHelper.filterTransactions(allTxs, currentFilter)
    }

    GlassCard(modifier = Modifier.fillMaxWidth().testTag("transaction_export_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Sky.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    AppIcon("📊", size = 21.dp)
                }
                Column {
                    Text(tr("Ekspor Data Transaksi"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(tr("Unduh laporan dalam format XLS, CSV, atau PDF"), color = Dim, fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 1. Format File Selector
        Text(tr("Pilih Format Berkas:"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TransactionExportHelper.ExportFormat.entries.forEach { fmt ->
                val isSel = selectedFormat == fmt
                val badgeColor = when (fmt) {
                    TransactionExportHelper.ExportFormat.XLS -> Mint
                    TransactionExportHelper.ExportFormat.CSV -> Sky
                    TransactionExportHelper.ExportFormat.PDF -> Coral
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSel) badgeColor.copy(alpha = 0.22f) else Hairline.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, if (isSel) badgeColor else Hairline.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedFormat = fmt }
                        .testTag("export_format_${fmt.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when (fmt) {
                                TransactionExportHelper.ExportFormat.XLS -> "📗 Excel"
                                TransactionExportHelper.ExportFormat.CSV -> "📄 CSV"
                                TransactionExportHelper.ExportFormat.PDF -> "📕 PDF"
                            },
                            color = if (isSel) badgeColor else Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = ".${fmt.extension}",
                            color = Dim,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // 2. Filter Tipe Transaksi
        Text(tr("Filter Tipe Transaksi:"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TransactionExportHelper.FilterType.entries.forEach { fType ->
                FilterChip(
                    selected = selectedType == fType,
                    onClick = { selectedType = fType },
                    label = { Text(fType.label, fontSize = 11.sp) },
                    colors = appFilterChipColors(),
                    border = appFilterChipBorder(selectedType == fType),
                    modifier = Modifier.testTag("export_type_${fType.name.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 3. Filter Kategori
        Text(tr("Filter Kategori:"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedCategoryId == "ALL",
                onClick = { selectedCategoryId = "ALL" },
                label = { Text(tr("Semua Kategori"), fontSize = 11.sp) },
                colors = appFilterChipColors(),
                border = appFilterChipBorder(selectedCategoryId == "ALL")
            )
            allCategories.forEach { cat ->
                val labelText = if (cat.icon.isNotBlank()) "${cat.icon} ${cat.name}" else cat.name
                FilterChip(
                    selected = selectedCategoryId == cat.id,
                    onClick = { selectedCategoryId = cat.id },
                    label = { Text(labelText, fontSize = 11.sp) },
                    colors = appFilterChipColors(),
                    border = appFilterChipBorder(selectedCategoryId == cat.id)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 4. Rentang Tanggal (Start & End Date)
        Text(tr("Rentang Tanggal (Mulai & Selesai):"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Semua", tr("Bulan Ini"), tr("30 Hari Terakhir")).forEach { preset ->
                val isP = datePreset == preset
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isP) Sky.copy(alpha = 0.25f) else Hairline.copy(alpha = 0.08f))
                        .border(1.dp, if (isP) Sky else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable {
                            datePreset = preset
                            when (preset) {
                                "Semua" -> {
                                    startDateMillis = null
                                    endDateMillis = null
                                }
                                tr("Bulan Ini") -> {
                                    val now = Calendar.getInstance()
                                    now.set(Calendar.DAY_OF_MONTH, 1)
                                    now.set(Calendar.HOUR_OF_DAY, 0)
                                    now.set(Calendar.MINUTE, 0)
                                    now.set(Calendar.SECOND, 0)
                                    now.set(Calendar.MILLISECOND, 0)
                                    startDateMillis = now.timeInMillis
                                    endDateMillis = System.currentTimeMillis()
                                }
                                tr("30 Hari Terakhir") -> {
                                    startDateMillis = System.currentTimeMillis() - 30L * 86400000L
                                    endDateMillis = System.currentTimeMillis()
                                }
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(preset, color = if (isP) Sky else Ink, fontSize = 11.sp, fontWeight = if (isP) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Custom Start and End Pickers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    pickDate(startDateMillis) { picked ->
                        startDateMillis = picked
                        datePreset = "Kustom"
                    }
                },
                shape = AppButtonShape,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Mulai:", color = Dim, fontSize = 10.sp)
                    Text(
                        text = if (startDateMillis != null) dateFormat.format(Date(startDateMillis!!)) else "Semua",
                        color = Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    pickDate(endDateMillis) { picked ->
                        endDateMillis = picked
                        datePreset = "Kustom"
                    }
                },
                shape = AppButtonShape,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Selesai:", color = Dim, fontSize = 10.sp)
                    Text(
                        text = if (endDateMillis != null) dateFormat.format(Date(endDateMillis!!)) else tr("Sekarang"),
                        color = Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Summary Match Info
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Hairline.copy(alpha = 0.06f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(tr("Jumlah Transaksi Cocok:"), color = Dim, fontSize = 11.sp)
            Text(
                text = tr("{0} data", filteredList.size),
                color = if (filteredList.isNotEmpty()) Mint else Coral,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(10.dp))

        // Action Buttons: Ekspor & Bagikan
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (filteredList.isEmpty()) {
                        GooseyCenter.toast(tr("Tidak ada data transaksi yang cocok dengan filter"))
                        return@Button
                    }
                    if (!Pro.allow("Ekspor")) return@Button
                    val result = try {
                        TransactionExportHelper.exportTransactions(
                            context = context,
                            txs = allTxs,
                            accounts = state.accounts.map { it.first },
                            format = selectedFormat,
                            filter = currentFilter
                        )
                    } catch (e: Throwable) {
                        GooseyCenter.toast(tr("Ekspor gagal: {0}", e.message ?: e.javaClass.simpleName))
                        return@Button
                    }
                    if (result.isSavedToDownloads) GooseyCenter.toast(tr("Berhasil disimpan ke Unduhan: {0}", result.fileName))
                    else {
                        GooseyCenter.toast(tr("Tidak bisa menyimpan ke Unduhan, memilih tujuan lewat Bagikan"))
                        TransactionExportHelper.shareExportFile(context, result)
                    }
                },
                enabled = filteredList.isNotEmpty(),
                shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton),
                modifier = Modifier
                    .weight(1f)
                    .height(AppButtonHeight)
                    .testTag("btn_export_download")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Ekspor ({0})", selectedFormat.name), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    if (filteredList.isEmpty()) {
                        GooseyCenter.toast(tr("Tidak ada data transaksi yang cocok untuk dibagikan"))
                        return@OutlinedButton
                    }
                    if (!Pro.allow("Ekspor")) return@OutlinedButton
                    val result = try {
                        TransactionExportHelper.exportTransactions(
                            context = context,
                            txs = allTxs,
                            accounts = state.accounts.map { it.first },
                            format = selectedFormat,
                            filter = currentFilter
                        )
                    } catch (e: Throwable) {
                        GooseyCenter.toast(tr("Ekspor gagal: {0}", e.message ?: e.javaClass.simpleName))
                        return@OutlinedButton
                    }
                    TransactionExportHelper.shareExportFile(context, result)
                },
                enabled = filteredList.isNotEmpty(),
                shape = AppButtonShape,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
                border = BorderStroke(1.dp, Hairline.copy(alpha = 0.25f)),
                modifier = Modifier
                    .weight(1f)
                    .height(AppButtonHeight)
                    .testTag("btn_export_share")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Mint)
                Spacer(Modifier.width(6.dp))
                Text(tr("Bagikan"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
