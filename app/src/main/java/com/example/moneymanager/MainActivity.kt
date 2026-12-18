package com.example.moneymanager

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.chrisbanes.haze.hazeSource
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CloudBackupWorker.sync(applicationContext, CloudBackup.autoEnabled(applicationContext))
        StreakReminder.init(applicationContext)

        // Lock window display to stable 60Hz and hardware acceleration for zero-jank scrolling
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            window.attributes.preferredRefreshRate = 60f
        }
        window.setFlags(
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        )

        // Sembunyikan saldo dari layar "aplikasi terbaru" bila kunci biometrik ATAU PIN aktif
        if (com.example.security.BiometricAuthManager.isBiometricLockEnabled(this) || com.example.security.AppPinManager.isSet(this)) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        ThemeState.init(this) // juga memuat warna wallpaper untuk Material You
        // Tautan undangan Ruang Pasangan (drack.site/join?code=...); tidak diproses ulang saat Activity dibuat ulang
        if (savedInstanceState == null) CoupleInviteLink.handle(intent)
        setContent {
            // Kecepatan refresh layar dari Pengaturan > Tampilan > Kecepatan layar (diterapkan ulang saat diganti)
            val refresh = AppPrefs.refreshRate
            androidx.compose.runtime.LaunchedEffect(refresh) { RefreshRate.apply(this@MainActivity, refresh) }
            DrackWalletApp()
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CoupleInviteLink.handle(intent)
    }
}

@Composable
fun DrackWalletApp(vm: MainViewModel = viewModel()) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDark = ThemeState.isDark

    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) {
                val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val custom = ThemeState.theme
    val colorScheme = if (custom != null) {
        val c = custom
        val base = if (c.dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = c.cta, onPrimary = c.ctaInk, secondary = c.accent, secondaryContainer = c.accent.copy(alpha = 0.16f).compositeOver(c.card), onSecondaryContainer = c.ink,
            background = c.bg, onBackground = c.ink, surface = c.card, onSurface = c.ink,
            surfaceVariant = c.ink.copy(alpha = 0.06f).compositeOver(c.card), onSurfaceVariant = c.dim, outline = c.ink.copy(alpha = 0.2f)
        )
    } else if (isDark) {
        // Embun gelap: grafit sage, permukaan grafit, tombol gading
        darkColorScheme(
            primary = BankBlue, onPrimary = BankOnPrimary,
            secondary = Sky, secondaryContainer = Color(0xFF1F2A24), onSecondaryContainer = Fresh.DarkInk,
            tertiary = Mint, background = BankBg, onBackground = Fresh.DarkInk,
            surface = BankSurface, onSurface = Fresh.DarkInk,
            surfaceVariant = Color(0xFF212622), onSurfaceVariant = Dim, outline = Color(0xFF2E3430)
        )
    } else {
        // Embun terang: latar sage kalem, kartu kaca putih, tombol tinta berteks putih
        lightColorScheme(
            primary = BankBlue, onPrimary = BankOnPrimary,
            secondary = Fresh.LightAccent, secondaryContainer = Color(0xFFE3ECE5), onSecondaryContainer = Color(0xFF22382B),
            tertiary = Color(0xFF0E7A4F), background = Fresh.LightBg, onBackground = Fresh.LightInk,
            surface = Fresh.LightSurface, onSurface = Fresh.LightInk,
            surfaceVariant = Fresh.LightSubtle, onSurfaceVariant = Fresh.LightDim, outline = Fresh.LightOutline
        )
    }

    // Kurs mata uang tampilan: diperbarui saat aplikasi dibuka (bila bukan IDR); offline → kurs terakhir tersimpan
    val currency = AppPrefs.currency
    LaunchedEffect(currency) {
        if (currency != "IDR") runCatching { Holdings.fetch(context, listOf("fx:$currency")) }.onSuccess { (q, at) -> AppPrefs.saveFx(q, at) }
    }
    CompositionLocalProvider(LocalIsDark provides isDark) {
        MaterialTheme(colorScheme = colorScheme, typography = FreshTypography) {
          // Status DRACK Pro mengikuti akun yang masuk; dialog upgrade untuk seluruh aplikasi
          val proUser by vm.user.collectAsState()
          LaunchedEffect(proUser?.uid) { Pro.load(context, proUser?.uid) }
          ProUpgradeDialog()
          // Ganti mata uang/kurs → seluruh layar digambar ulang (format uang dibaca saat komposisi)
          key(currency, AppPrefs.fxRates[currency]) {
            AppRoot(
                vm = vm,
                isDark = isDark,
                onToggleTheme = { newDark ->
                    ThemeState.toggle(context, newDark)
                }
            )
          }
        }
    }
}

sealed interface Sheet {
    object AddTx : Sheet
    object NewPocket : Sheet
    data class Move(val pocket: PocketUi, val deposit: Boolean) : Sheet
    object ManageAccounts : Sheet
    object ManageCategories : Sheet
    data class AccountDetail(val account: AccountEntity, val balance: Long) : Sheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    vm: MainViewModel = viewModel(),
    isDark: Boolean = true,
    onToggleTheme: (Boolean) -> Unit = {}
) {
    val s by vm.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? FragmentActivity
    val reduceMotion = rememberReduceMotion()
    // Sumber blur untuk efek kaca buram (glassmorphism) pada tab bar
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    val navBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    // Blur hanya dipakai di Android 12+, bila diaktifkan, dan tidak dalam mode aman (setelah crash)
    val useBlur = ENABLE_BACKDROP_BLUR && !SafeMode.enabled &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    // Semua notifikasi in-app dialirkan ke GooseyCenter dan ditampilkan dengan efek Goosey Drop.
    val notify: (GooseyNotification) -> Unit = { GooseyCenter.show(it) }

    // Pulau pencatat otomatis: menghubungkan pulau ke ViewModel selama layar utama tampil.
    DisposableEffect(vm, context) {
        val appCtx = context.applicationContext
        CaptureIslandCenter.quickAdd = { o, cat -> vm.quickAddFromOffer(o.draft, o.pkg, cat, o.at) }
        CaptureIslandCenter.onUndo = { vm.undoQuickAdd(it) }
        CaptureIslandCenter.onOpenForm = { o ->
            NotifOffer.pending = NotifOffer.Prefill(o.draft.amount, o.draft.isExpense, o.draft.note, o.pkg, o.draft.sourceLabel)
        }
        CaptureIslandCenter.onTimeout = { o -> NotifOffer.post(appCtx, o.draft, o.pkg) }
        onDispose {
            CaptureIslandCenter.quickAdd = null
            CaptureIslandCenter.onUndo = null
            CaptureIslandCenter.onOpenForm = null
            CaptureIslandCenter.onTimeout = null
        }
    }

    // Ganti mode siang/malam tanpa notifikasi (perubahan tampilan sudah terlihat langsung)
    val handleToggleTheme: (Boolean) -> Unit = { newDark -> onToggleTheme(newDark) }

    LaunchedEffect(Unit) {
        vm.events.collectLatest { e ->
            when (e) {
                is UiEvent.Message -> {
                    val isReminder = e.text.contains("Pengingat") || e.text.contains("⏰")
                    val (emoji, accent) = GooseyCenter.styleFor(e.text)
                    notify(
                        GooseyNotification(
                            title = if (isReminder) tr("Pengingat Pembayaran") else tr("DRACK Wallet"),
                            message = e.text,
                            iconEmoji = if (isReminder) "⏰" else emoji,
                            accentColor = if (isReminder) Amber else accent
                        )
                    )
                }
                is UiEvent.Deleted -> {
                    val msg = if (e.txs.size > 1) tr("Transfer dihapus (kedua sisi)") else tr("Transaksi dihapus")
                    notify(
                        GooseyNotification(
                            title = tr("Transaksi Dihapus"),
                            message = msg,
                            iconEmoji = "🗑",
                            accentColor = Coral,
                            actionLabel = "Urungkan",
                            onAction = { vm.restore(e.txs) }
                        )
                    )
                }
            }
        }
    }

    // Kunci aplikasi: sidik jari dan/atau PIN aplikasi (status diamati dari Profil juga)
    remember { AppLockState.refresh(context); true }
    var isAppLocked by remember { mutableStateOf(AppLockState.enabled && !ExternalPick.active(context)) }
    // Kunci lagi bila aplikasi lama di latar belakang
    val lockLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lockLifecycle) {
        var stoppedAt = 0L
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    stoppedAt = android.os.SystemClock.elapsedRealtime()
                    // Cadangan Cloud DRACK otomatis (tiap 4 jam, hanya bila masuk akun email)
                    CloudBackup.autoBackupIfDue(context)
                    DrackWidget.updateAll(context)
                }
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    if (stoppedAt > 0 && AppLockState.enabled &&
                        android.os.SystemClock.elapsedRealtime() - stoppedAt > APP_RELOCK_AFTER_MS && !ExternalPick.active(context)) isAppLocked = true
                    stoppedAt = 0L
                    CloudSync.active?.refresh()
                }
                else -> Unit
            }
        }
        lockLifecycle.lifecycle.addObserver(observer)
        onDispose { lockLifecycle.lifecycle.removeObserver(observer) }
    }
    var authError by remember { mutableStateOf<String?>(null) }

    fun triggerBiometricPrompt() {
        if (activity != null) {
            com.example.security.BiometricAuthManager.promptBiometricAuth(
                activity = activity,
                title = tr("Buka DRACK Wallet"),
                subtitle = tr("Gunakan sidik jari atau pemindai wajah untuk membuka"),
                negativeButtonText = tr("Batal"),
                onResult = { res ->
                    when (res) {
                        is com.example.security.BiometricAuthResult.Success -> {
                            isAppLocked = false
                            authError = null
                        }
                        is com.example.security.BiometricAuthResult.Error -> {
                            authError = res.message
                        }
                        is com.example.security.BiometricAuthResult.Failed -> {
                            authError = tr("Sidik jari / biometrik tidak cocok, coba lagi.")
                        }
                    }
                }
            )
        }
    }

    LaunchedEffect(isAppLocked) {
        if (isAppLocked && activity != null && AppLockState.biometric) {
            triggerBiometricPrompt()
        }
    }

    // 0: Beranda, 1: Mutasi, 2: Analisis (Visualisasi & AI Gemini), 3: Kantong, 4: Catat Transaksi, 5: Akun, 6: Pengingat,
    // 7: Ruang Pasangan, 8: Daftar, 9: DeFi, 10: Utang & Piutang
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val spaceDuration = if (reduceMotion) 0 else (TabHost.ENTER_MS * AppPrefs.animScale).toInt()
    val spacePosition = animateFloatAsState(
        if (tab == 7 && Pro.isPro) 1f else 0f,
        tween(spaceDuration, easing = EaseInOutMove), label = "spacePosition"
    )
    // Riwayat layar: tombol Back kembali ke layar SEBELUMNYA (bukan langsung ke Beranda). Beranda = akar.
    var tabHistory by rememberSaveable { mutableStateOf("") }
    fun go(t: Int) {
        if (t == tab) return
        val hist = tabHistory.split(',').filter { it.isNotBlank() }.map { it.toInt() }.toMutableList()
        if (t == 0) hist.clear() else {
            val at = hist.indexOf(t)
            if (at >= 0) { while (hist.size > at) hist.removeAt(hist.size - 1) } // kembali ke layar yang sudah ada di riwayat
            else hist.add(tab)
        }
        tabHistory = hist.takeLast(20).joinToString(",")
        tab = t
    }
    fun goBack() {
        val hist = tabHistory.split(',').filter { it.isNotBlank() }.map { it.toInt() }
        if (hist.isEmpty()) { go(0); return }
        tab = hist.last()
        tabHistory = hist.dropLast(1).joinToString(",")
    }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    // Tautan undangan Ruang Pasangan dibuka: langsung ke Ruang Pasangan (kode terisi otomatis di sana)
    val pendingCoupleInvite by CoupleInviteLink.pending.collectAsState()
    LaunchedEffect(pendingCoupleInvite) {
        if (pendingCoupleInvite != null && tab != 7) go(7)
    }
    // Tipe awal layar Catat Transaksi (0 = Pengeluaran, 1 = Pemasukan)
    var addTxType by rememberSaveable { mutableIntStateOf(0) }
    var addTxAccount by rememberSaveable { mutableStateOf<Long?>(null) }
    // Rekening terpilih hanya berlaku untuk satu kali buka layar catat dari kartu rekening
    // Isian awal dari "Tawaran catat dari notifikasi" (nominal + catatan), juga hanya untuk satu kali buka layar
    var addTxPrefill by remember { mutableStateOf<NotifOffer.Prefill?>(null) }
    var addTxNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(tab) { if (tab != 4) { addTxAccount = null; addTxPrefill = null } }
    // Pengguna mengetuk "Catat" pada tawaran dari notifikasi bank/e-wallet: buka layar Catat yang sudah terisi.
    // Tidak ada yang tersimpan sebelum pengguna menekan Simpan (kunci aplikasi tetap berlaku).
    val notifOffer = NotifOffer.pending
    LaunchedEffect(notifOffer) {
        val o = notifOffer ?: return@LaunchedEffect
        // Saat aplikasi baru dibuka, daftar rekening bisa belum dimuat: tunggu sebentar agar rekening cocok terpilih
        withTimeoutOrNull(1500) { snapshotFlow { s.accounts.isNotEmpty() }.first { it } }
        addTxType = if (o.isExpense) 0 else 1
        addTxAccount = NotifSources.pickAccount(
            s.accounts.map { it.first.id to it.first.name },
            NotifSources.hintsFor(o.packageName, o.sourceLabel)
        )
        addTxPrefill = o
        addTxNonce++
        NotifOffer.pending = null
        go(4)
    }
    // Accent bar dari tombol + di Beranda (berisi menu DeFi Wallet)
    var quickBarOpen by remember { mutableStateOf(false) }
    // Menu kartu (efek card deal) dari tombol Menu di tab bawah
    var navMenuOpen by remember { mutableStateOf(false) }

    // Tombol cepat dari widget layar utama → layar Catat Transaksi (kunci aplikasi tetap berlaku)
    val widgetAction = DrackWidget.pendingAction
    LaunchedEffect(widgetAction) {
        when (widgetAction) {
            DrackWidget.ACTION_ADD_INCOME -> { addTxType = 1; go(4) }
            DrackWidget.ACTION_ADD_EXPENSE -> { addTxType = 0; go(4) }
            DrackWidget.ACTION_ADD_TRANSFER -> { addTxType = 2; go(4) }
            DrackWidget.ACTION_OPEN_REMINDERS -> go(6)
            DrackWidget.ACTION_OPEN_ASSETS -> go(3)
        }
        if (widgetAction != null) DrackWidget.pendingAction = null
    }

    // Tombol Back: kembali ke layar sebelumnya (riwayat), Beranda bila riwayat habis
    BackHandler(enabled = tab != 0 && !isAppLocked) {
        goBack()
    }

    GlassBackground {
        val gateUser by vm.user.collectAsState()
        // Belum punya akun: perkenalan dan layar masuk dulu (layar Daftar, tab 8, tetap bisa dibuka dari sana)
        val authReady by vm.authReady.collectAsState()
        val needGate = AccountGate.required && authReady && gateUser == null && tab != 8 && !isAppLocked
        if (needGate) {
            WelcomeGate(vm = vm, onSignUp = { go(8) })
        } else if (AccountGate.required && !authReady && gateUser == null && tab != 8 && !isAppLocked) {
            // Sesi tersimpan sedang dimuat: tampilkan latar saja, jangan sekilas membuka halaman Mulai atau Beranda kosong
            Box(Modifier.fillMaxSize())
        } else if (isAppLocked) {
            AppLockScreen(
                pinEnabled = AppLockState.pin,
                biometricEnabled = AppLockState.biometric,
                biometricError = authError,
                onBiometric = { triggerBiometricPrompt() },
                onUnlocked = { isAppLocked = false; authError = null },
                onForgot = {
                    // Pemulihan aman: keluar akun + hapus data lokal; data akun kembali saat masuk lagi
                    vm.signOut()
                    com.example.security.AppPinManager.clear(context)
                    com.example.security.BiometricAuthManager.setBiometricLockEnabled(context, false)
                    AppLockState.refresh(context)
                    isAppLocked = false
                    go(5)
                }
            )
        } else {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
              CompositionLocalProvider(LocalHazeState provides (if (useBlur) hazeState else null)) {
                // Pindah layar: layar utama tetap hidup, transisi hanya pudar di tahap gambar (lihat TabHost.kt)
                TabHostContent(
                    current = tab,
                    reduceMotion = reduceMotion,
                    prewarm = !Perf.lite && !isAppLocked,
                    // Mode ringan: layar tidak direkam untuk blur bilah bawah (menghemat satu salinan layar per frame)
                    modifier = Modifier.fillMaxSize().then(if (Perf.lite) Modifier else Modifier.layerBackdrop(navBackdrop)).then(if (useBlur) Modifier.hazeSource(state = hazeState) else Modifier)
                ) { currentTab ->
                    when (currentTab) {
                        0 -> HomeScreen(
                            s = s,
                            vm = vm,
                            onNavigateToAuth = { go(5) },
                            onNavigateToAddTx = { addTxType = 0; go(4) },
                            onNavigateToAddTxType = { type -> addTxType = type; go(4) },
                            onNavigateToAnalytics = { go(2) },
                            onNavigateToReminders = { go(6) },
                            onNavigateToCoupleSpace = { go(7) },
                            spacePosition = spacePosition,
                            onNavigateToMutasi = { go(1) },
                            onNavigateToAssets = { go(3) },
                            onNavigateToDebts = { go(10) },
                            onOpenManageAccounts = { sheet = Sheet.ManageAccounts },
                            onOpenManageCategories = { sheet = Sheet.ManageCategories },
                            onOpenAccountDetail = { acc, bal -> sheet = Sheet.AccountDetail(acc, bal) },
                            onLockApp = { if (AppLockState.enabled) isAppLocked = true else GooseyCenter.toast(tr("Aktifkan PIN atau sidik jari di Profil → Keamanan terlebih dulu")) },
                            isDarkMode = isDark,
                            onToggleTheme = handleToggleTheme
                        )
                        1 -> MutasiScreen(s, vm)
                        2 -> ExpenseAnalyticsScreen(
                            s = s,
                            vm = vm,
                            onNavigateToAddTx = { addTxType = 0; go(4) }
                        )
                        3 -> AssetsScreen(
                            s = s,
                            vm = vm,
                            onMove = { p, dep -> sheet = Sheet.Move(p, dep) },
                            onNew = { sheet = Sheet.NewPocket },
                            onOpenAccountDetail = { acc, bal -> sheet = Sheet.AccountDetail(acc, bal) },
                            onOpenManageAccounts = { sheet = Sheet.ManageAccounts },
                            onAddTx = { type, accId -> addTxType = type; addTxAccount = accId; go(4) },
                            onOpenDefi = { go(9) }
                        )
                        4 -> key(addTxNonce) {
                            ManualAddTxScreen(
                                s = s,
                                vm = vm,
                                onBack = { goBack() },
                                onSuccessSaved = { goBack() },
                                onManageCategories = { sheet = Sheet.ManageCategories },
                                initialType = addTxType,
                                initialAccountId = addTxAccount,
                                prefillAmount = addTxPrefill?.amount ?: 0L,
                                prefillNote = addTxPrefill?.note.orEmpty()
                            )
                        }
                        5 -> EmailAuthScreen(
                            vm = vm,
                            onBack = { goBack() },
                            // login dari DeFi / Ruang Pasangan → kembali ke layar tersebut
                            onSuccessLogin = { if (tabHistory.split(',').lastOrNull() in setOf("9", "7")) goBack() else go(0) },
                            isDark = isDark,
                            onToggleTheme = handleToggleTheme,
                            onNavigateToSignUp = { go(8) },
                            onGooseyNotify = notify,
                            onOpenManageCategories = { sheet = Sheet.ManageCategories },
                            onOpenDebts = { go(10) },
                            onOpenCouple = { go(7) }
                        )
                        6 -> ReminderSchedulerScreen(
                            s = s,
                            vm = vm,
                            onBack = { goBack() }
                        )
                        7 -> if (Pro.isPro) CoupleSpaceRootScreen(
                            onBack = { go(0) }, // Back dari Ruang Pasangan selalu ke Beranda, tidak keluar aplikasi
                            onLogin = { go(5) },
                            onToggleTheme = handleToggleTheme,
                            onOpenReminders = { go(6) },
                            onOpenProfile = { go(5) },
                            spacePosition = spacePosition
                        ) else ProLockedScreen("Ruang Pasangan")
                        10 -> DebtScreen(
                            s = s,
                            vm = vm,
                            onBack = { goBack() }
                        )
                        9 -> com.example.moneymanager.defi.DefiWalletGate(onBack = { goBack() }, onLogin = { go(5) })
                        8 -> SignUpFlowScreen(
                            vm = vm,
                            onBack = { goBack() },
                            onSuccessSignUp = {
                                val hist = tabHistory.split(',')
                                if (hist.contains("9")) go(9) else if (hist.contains("7")) go(7) else go(0)
                            },
                            onGooseyNotify = notify,
                            isDark = isDark,
                            onToggleTheme = handleToggleTheme
                        )
                    }
                }

                // Liquid Bulge Bottom Navigation Bar (Visible on tabs 0, 1, 2, 3, 7, 10)
                if (tab in listOf(0, 1, 2, 3, 7, 10)) {
                    CardDealMenu(
                        visible = navMenuOpen,
                        currentTab = if (tab == 7) com.example.ui.screens.CoupleNav.menuCode() else tab,
                        onDismiss = { navMenuOpen = false },
                        onSelect = { navMenuOpen = false; if (tab == 7) com.example.ui.screens.CoupleNav.openMenu(it) else go(it) },
                        items = if (tab == 7) com.example.ui.screens.coupleMenuItems() else DEAL_MENU_ITEMS
                    )
                    // Catat Transaksi punya tombol angka sendiri di bawah, jadi bilah navigasi disembunyikan
                    if (tab != 4) {
                    // Ruang Pasangan punya bilah bawah sendiri; Pribadi mengembalikan bilah biasa
                    if (tab == 7 && AppPrefs.glassFx) CoupleGlassNav(
                        menuOpen = navMenuOpen,
                        onMenuClick = { quickBarOpen = false; navMenuOpen = !navMenuOpen },
                        onTabPicked = { quickBarOpen = false; navMenuOpen = false },
                        backdrop = navBackdrop,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    ) else if (tab == 7) com.example.ui.screens.CoupleBottomBar(
                        menuOpen = navMenuOpen,
                        onMenuClick = { quickBarOpen = false; navMenuOpen = !navMenuOpen },
                        onTabPicked = { quickBarOpen = false; navMenuOpen = false },
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    ) else if (AppPrefs.glassFx) LiquidGlassNav(
                        currentTab = tab,
                        onTabSelected = { quickBarOpen = false; navMenuOpen = false; go(it) },
                        menuOpen = navMenuOpen,
                        onMenuClick = { quickBarOpen = false; navMenuOpen = !navMenuOpen },
                        backdrop = navBackdrop,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    ) else
                    LiquidBulgeBottomBar(
                        currentTab = tab,
                        onTabSelected = { quickBarOpen = false; navMenuOpen = false; go(it) },
                        // Di Beranda tombol + membuka accent bar; di tab lain langsung catat transaksi
                        onFabClick = { navMenuOpen = false; if (tab == 0) quickBarOpen = !quickBarOpen else { addTxType = 0; go(4) } },
                        fabOpen = quickBarOpen && tab == 0,
                        menuOpen = navMenuOpen,
                        onMenuClick = { quickBarOpen = false; navMenuOpen = !navMenuOpen },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                    )
                    }
                    if (navMenuOpen) androidx.activity.compose.BackHandler { navMenuOpen = false }
                }
              } // CompositionLocalProvider(LocalHazeState)
            }
        }

        // Goosey Drop: satu host untuk semua notifikasi (pesan, hapus transaksi, pengingat, validasi)
        GooseyDropHost(modifier = Modifier.align(Alignment.TopCenter))
        // Pulau pencatat otomatis dari notifikasi bank/e-wallet (desain "One island, every state")
        CaptureIslandHost(modifier = Modifier.align(Alignment.TopCenter))
        StreakCelebrationHost(vm)
        // Pergantian terang/gelap: tema lama terbuka melingkar dari tombol
        ThemeFadeOverlay()
    }

    UpdatePrompt()
    WhatsNewPrompt()

    sheet?.let { sh ->
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            containerColor = SheetSurface
        ) {
            when (sh) {
                Sheet.AddTx -> AddTxSheet(s, vm) { sheet = null }
                Sheet.NewPocket -> PocketSheet(s, vm, "new", null) { sheet = null }
                is Sheet.Move -> PocketSheet(s, vm, if (sh.deposit) "in" else "out", sh.pocket) { sheet = null }
                Sheet.ManageAccounts -> ManageAccountsSheet(s, vm) { sheet = null }
                Sheet.ManageCategories -> ManageCategoriesSheet(vm) { sheet = null }
                is Sheet.AccountDetail -> AccountDetailSheet(
                    account = sh.account,
                    balance = sh.balance,
                    s = s,
                    vm = vm,
                    onDone = { sheet = null }
                )
            }
        }
    }
}
