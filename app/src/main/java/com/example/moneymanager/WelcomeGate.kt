package com.example.moneymanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pengguna yang belum punya akun (belum masuk) melihat perkenalan dan layar masuk lebih dulu; aplikasi baru terbuka
 * setelah masuk atau daftar. Satu sakelar supaya mudah dimatikan.
 */
/** Layar sambutan + masuk akun sebelum aplikasi. Bisa dimatikan (mis. di tes) lewat AccountGate.required. */
object AccountGate { @Volatile var required = true }

private val GateGreen = Color(0xFF1F7FD0)
private val GateGreenDeep = Color(0xFF1666B0)

/** Perkenalan (3 halaman) lalu layar masuk. */
@Composable
fun WelcomeGate(vm: MainViewModel, onSignUp: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    if (step == 0) WelcomeScreen(onGetStarted = { step = 1 }, onSkip = { step = 1 })
    else SignInScreen(vm = vm, onBack = { step = 0 }, onSignUp = onSignUp)
}

private data class Slide(val title: String, val body: String)

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit, onSkip: () -> Unit, startPage: Int = 0) {
    val slides = listOf(
        Slide(tr("Uangmu.\\nLebih cerdas berdua."), tr("Catat pemasukan dan pengeluaran, atur anggaran, dan kelola uang bersama pasangan dalam satu aplikasi.")),
        Slide(tr("Catat lebih cepat."), tr("Tawaran catat dari notifikasi m-banking dan e-wallet, pindai struk, dan input suara. Tidak ada yang tersimpan sebelum Anda setuju.")),
        Slide(tr("Obrolan yang privat."), tr("Pesan di Ruang Pasangan dienkripsi ujung ke ujung. Hanya kalian berdua yang bisa membacanya."))
    ).map { it.copy(title = it.title.replace("\\n", "\n")) }
    val pager = rememberPagerState(initialPage = startPage) { slides.size }
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp).testTag("welcome_screen")) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
            Text(
                tr("Lewati"), color = GateGreen, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onSkip).padding(horizontal = 10.dp, vertical = 10.dp).testTag("welcome_skip")
            )
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.Start) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { WelcomeCard(page) }
                Text(slides[page].title, color = Color(0xFF0F1B2D), fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(14.dp))
                Text(slides[page].body, color = Color(0xFF5B6575), fontSize = 16.sp, lineHeight = 24.sp)
                Spacer(Modifier.height(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center) {
            repeat(slides.size) { i ->
                Box(
                    Modifier.padding(horizontal = 4.dp).size(if (i == pager.currentPage) 10.dp else 8.dp)
                        .clip(CircleShape).background(if (i == pager.currentPage) GateGreen else Color(0xFFD9DEE3))
                )
            }
        }
        GateButton(tr("Mulai"), onGetStarted, Modifier.testTag("welcome_start"))
        Text(
            tr("Pelajari lebih lanjut"), color = GateGreen, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { runCatching { uri.openUri("https://drack.site") } }
                .padding(vertical = 16.dp).testTag("welcome_learn_more")
        )
    }
}

/** Kartu hijau miring dengan cip dan logo, di atas lingkaran lembut dan bayangan. */
@Composable
private fun WelcomeCard(page: Int) {
    Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(220.dp).offset(x = 50.dp, y = (-10).dp).clip(CircleShape).background(Color(0xFFEAF3FC)))
        Box(
            Modifier.size(width = 260.dp, height = 164.dp)
                .graphicsLayer { rotationZ = if (page == 1) 8f else if (page == 2) -4f else -14f }
                .shadow(22.dp, RoundedCornerShape(22.dp), ambientColor = GateGreen.copy(alpha = 0.35f), spotColor = GateGreen.copy(alpha = 0.45f))
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF6E8BFF), Color(0xFF2E9BEA), Color(0xFF5BE6A8))))
                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.05f))), RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            Box(Modifier.size(width = 42.dp, height = 32.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.88f)))
            Text("))", color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd))
            Text("DRACK", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, modifier = Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun GateButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    Box(
        modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50))
            .background(if (enabled) GateGreen else GateGreen.copy(alpha = 0.45f))
            .clickable(enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
        else Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Dua bola warna di belakang panel kaca (merek: biru-teal dan mint) supaya blur dan bias kaca punya sesuatu untuk dibiaskan. */
@Composable
private fun AuthOrbs(settle: Float) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val r1 = size.minDimension * 0.34f
        val c1 = androidx.compose.ui.geometry.Offset(size.width * 0.78f, size.height * (0.20f + 0.04f * (1f - settle)))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF5BD3F0), GateGreen, Color(0xFF0B3C7A)), center = c1 - androidx.compose.ui.geometry.Offset(r1 * 0.35f, r1 * 0.4f), radius = r1 * 1.5f), r1, c1)
        val r2 = size.minDimension * 0.17f
        val c2 = androidx.compose.ui.geometry.Offset(size.width * 0.17f, size.height * (0.40f - 0.04f * (1f - settle)))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB9F7DC), Color(0xFF5BE6A8), Color(0xFF0E8F63)), center = c2 - androidx.compose.ui.geometry.Offset(r2 * 0.35f, r2 * 0.4f), radius = r2 * 1.5f), r2, c2)
    }
}

/** Layar masuk bergaya Liquid Glass: panel kaca tunggal di atas bola warna; muncul dengan pegas. */
@Composable
fun SignInScreen(vm: MainViewModel, onBack: () -> Unit, onSignUp: () -> Unit) {
    val loading by vm.authLoading.collectAsState()
    val error by vm.authError.collectAsState()
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val canSubmit = email.isNotBlank() && password.isNotEmpty()
    val submit = { vm.signInWithEmail(email, password) }
    val calm = rememberReduceMotion()
    var shown by remember { mutableStateOf(calm) }
    LaunchedEffect(Unit) { shown = true }
    val settle by androidx.compose.animation.core.animateFloatAsState(
        if (shown) 1f else 0f,
        if (calm) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = 0.68f, stiffness = androidx.compose.animation.core.Spring.StiffnessLow),
        label = "signinSettle"
    )
    val ink = appTextPrimary()
    val dim = appTextDim()
    Box(Modifier.fillMaxSize().testTag("signin_screen")) {
        AuthOrbs(settle)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp)) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.padding(top = 12.dp).size(44.dp).clip(CircleShape).background(ink.copy(alpha = 0.08f)).testTag("signin_back")
            ) { Icon(Icons.Default.ArrowBack, contentDescription = tr("Kembali"), tint = ink) }
            // Drako menyambut; menutup mata saat kata sandi diketik, bersorak saat sedang masuk
            var pwFocused by remember { mutableStateOf(false) }
            val drakoMood = when {
                loading -> DrakoMood.CHEER
                pwFocused && !visible -> DrakoMood.SHY
                else -> DrakoMood.IDLE
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                DrakoMascot(
                    drakoMood,
                    Modifier.padding(bottom = 4.dp).sizeIn(maxWidth = 210.dp, maxHeight = 210.dp).fillMaxSize()
                        .graphicsLayer { alpha = settle.coerceIn(0f, 1f); translationY = (1f - settle) * 24.dp.toPx() }
                        .testTag("signin_mascot")
                )
            }
            GlassCard(
                Modifier.fillMaxWidth().graphicsLayer {
                    val k = settle.coerceAtLeast(0f)
                    alpha = k.coerceIn(0f, 1f); scaleX = 0.94f + 0.06f * k; scaleY = 0.94f + 0.06f * k; translationY = (1f - k) * 48.dp.toPx()
                },
                contentPadding = 22.dp,
                frostAlpha = if (LocalIsDark.current) 0.62f else 0.55f
            ) {
                Text(tr("Selamat datang kembali"), color = ink, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                Text(tr("Masuk untuk melanjutkan"), color = dim, fontSize = 15.sp)
                Spacer(Modifier.height(22.dp))
                GateField(email, { email = it; notice = null }, tr("Email"), Icons.Default.Person, KeyboardType.Email, Modifier.testTag("signin_email"))
                Spacer(Modifier.height(12.dp))
                GateField(
                    password, { password = it }, tr("Kata sandi"), Icons.Default.Lock, KeyboardType.Password, Modifier.testTag("signin_password").onFocusChanged { pwFocused = it.isFocused },
                    visual = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailing = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = if (visible) tr("Sembunyikan kata sandi") else tr("Tampilkan kata sandi"), tint = ink)
                        }
                    }
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                    Text(
                        tr("Lupa kata sandi?"), color = if (LocalIsDark.current) Color(0xFF7CC0FF) else GateGreen, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = email.isNotBlank()) {
                            vm.sendPasswordReset(email) { notice = tr("Tautan ganti kata sandi dikirim ke email Anda.") }
                        }.padding(horizontal = 8.dp, vertical = 10.dp).testTag("signin_forgot")
                    )
                }
                val msg = notice ?: error
                if (msg != null) Text(msg, color = if (notice != null) (if (LocalIsDark.current) Color(0xFF7CC0FF) else GateGreen) else Color(0xFFE5645A), fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp).testTag("signin_message"))
                GateButton(tr("Masuk"), { submit() }, Modifier.testTag("signin_submit"), enabled = canSubmit, loading = loading)
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Belum punya akun?") + " ", color = dim, fontSize = 15.sp)
                Text(
                    tr("Daftar"), color = if (LocalIsDark.current) Color(0xFF7CC0FF) else GateGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onSignUp).padding(horizontal = 4.dp, vertical = 12.dp).testTag("signin_signup")
                )
            }
        }
    }
}

@Composable
private fun GateField(
    value: String, onChange: (String) -> Unit, placeholder: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    keyboard: KeyboardType, modifier: Modifier = Modifier, visual: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    val ink = appTextPrimary()
    val fill = ink.copy(alpha = 0.07f)
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, visualTransformation = visual,
        placeholder = { Text(placeholder, color = appTextDim()) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = ink) },
        trailingIcon = trailing,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fill, unfocusedContainerColor = fill,
            focusedIndicatorColor = GateGreen, unfocusedIndicatorColor = ink.copy(alpha = 0.14f),
            focusedTextColor = ink, unfocusedTextColor = ink, cursorColor = GateGreen
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 58.dp)
    )
}
