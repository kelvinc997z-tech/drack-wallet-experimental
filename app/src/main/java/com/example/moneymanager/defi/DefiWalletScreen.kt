package com.example.moneymanager.defi



import com.example.moneymanager.NavInk
import com.example.moneymanager.I18n
import com.example.moneymanager.tr
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.moneymanager.Amber
import com.example.moneymanager.AppBackButton
import com.example.moneymanager.AppIcon
import com.example.moneymanager.appFieldColors
import com.example.moneymanager.BankBlue
import com.example.moneymanager.Coral
import com.example.moneymanager.DialogSurface
import com.example.moneymanager.DialogTitle
import com.example.moneymanager.Dim
import com.example.moneymanager.GlassCard
import com.example.moneymanager.GooseyCenter
import com.example.moneymanager.Hairline
import com.example.moneymanager.Ink
import com.example.moneymanager.Mint
import com.example.moneymanager.Sky
import com.example.moneymanager.pressScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

internal val DefiPurple = Color(0xFF7C3AED)
internal val KaspaColor = Color(0xFF49EACB)
internal const val KASPA_COINGECKO = "kaspa"
/** Jumlah alamat penerima & kembalian Kaspa yang dipindai (gap limit). */
internal const val KASPA_SCAN = 25
internal val DefiGradient = listOf(Color(0xFF4C1D95), DefiPurple, Color(0xFF2E9BEA), Color(0xFF34D3A0))

internal sealed interface Page {
    object Home : Page
    object Import : Page
    data class ChooseAccount(val phrase: String, val addresses: List<String>) : Page
    data class Create(val phrase: String) : Page
    data class VerifyCreate(val phrase: String, val asks: List<Int>) : Page
    object Receive : Page
    object Send : Page
    object Trc20Send : Page
    data class Trc20Rev(val r: Trc20Review) : Page
    data class Review(val to: String, val value: BigInteger, val quote: EvmWallet.GasQuote) : Page
    data class Sent(val hash: String, val chainName: String, val url: String) : Page
    data class SolReview(val to: String, val lamports: Long, val fee: Long, val max: Boolean) : Page
    data class XrpReview(val to: String, val drops: Long, val fee: Long, val tag: Long?, val max: Boolean) : Page
    data class SimpleReview(val to: String, val amount: Long, val fee: Long, val max: Boolean, val plan: BtcWallet.Plan? = null, val feeNote: String? = null) : Page
    data class QrisView(val info: Qris.Info) : Page
    data class KaspaReview(val to: String, val amount: Long?, val utxos: String, val feeRate: Double, val fees: Long, val finalAmount: Long, val txCount: Int) : Page
    object Reveal : Page
}

internal tailrec fun Context.findActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * DeFi Wallet — dompet kripto non-kustodian (EVM) di dalam DRACK Wallet.
 * Dibuka dari tombol + di Beranda. Seed phrase tidak pernah keluar dari perangkat.
 */
/**
 * DeFi Wallet terikat ke akun DRACK yang sedang login: tanpa login layar ini tidak bisa dibuka,
 * dan setiap akun punya dompet (seed phrase & kunci Keystore) sendiri.
 */
@Composable
fun DefiWalletGate(onBack: () -> Unit, onLogin: () -> Unit) {
    val account by remember { com.example.moneymanager.Supa.user }.collectAsState(initial = com.example.moneymanager.Supa.currentUser())
    val u = account?.uid
    if (u == null) DefiLoginRequired(onBack = onBack, onLogin = onLogin)
    else key(u) { DefiWalletScreen(uid = u, onBack = onBack) }
}

@Composable
private fun DefiLoginRequired(onBack: () -> Unit, onLogin: () -> Unit) {
    BackHandler { onBack() }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("\uD83D\uDD12", fontSize = 44.sp)
        Spacer(Modifier.height(16.dp))
        Text(tr("Masuk untuk membuka DeFi Wallet"), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            tr("DeFi Wallet terhubung ke akun DRACK Anda. Setiap akun punya dompet sendiri, dan dompet tidak bisa dibuka saat Anda keluar dari akun."),
            color = Dim, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp
        )
        Spacer(Modifier.height(22.dp))
        Button(onClick = onLogin, modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_defi_login"), shape = RoundedCornerShape(16.dp)) {
            Text(tr("Masuk ke akun DRACK"), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack) { Text(tr("Kembali"), color = Dim) }
    }
}

@Composable
fun DefiWalletScreen(uid: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val c = remember(uid) { DefiController(context, scope, uid) }
    var page by remember { mutableStateOf<Page>(Page.Home) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    // Dompet yang sudah ada harus dibuka dengan sidik jari/PIN setiap kali layar dibuka
    var unlocked by remember { mutableStateOf(false) }
    // SDK resmi Kaspa berjalan di proses terpisah (:kaspa) agar kehabisan memori tidak menutup aplikasi
    var kaspaEngine by remember { mutableStateOf<KaspaClient?>(null) }
    // Status pemuatan SDK Kaspa (ditampilkan di kartu "Aktifkan Kaspa")
    var kaspaStatus by remember { mutableStateOf<String?>(null) }
    fun engine(): KaspaClient = kaspaEngine?.takeIf { !it.isDestroyed }
        ?: KaspaClient(context, onDestroyed = { kaspaEngine = null }).also { kaspaEngine = it }
    DisposableEffect(Unit) { onDispose { kaspaEngine?.destroy() } }

    // Lindungi layar: tidak bisa di-screenshot/direkam, tidak tampil di "Recent apps",
    // dan sentuhan diabaikan bila ada overlay aplikasi lain (anti-tapjacking).
    val view = LocalView.current
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) activity?.setRecentsScreenshotEnabled(false)
        val prevFilter = view.filterTouchesWhenObscured
        view.filterTouchesWhenObscured = true
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) activity?.setRecentsScreenshotEnabled(true)
            view.filterTouchesWhenObscured = prevFilter
        }
    }
    LaunchedEffect(c.hasWallet, unlocked) { if (c.hasWallet && unlocked) c.refresh() }

    fun go(p: Page) { error = null; page = p }
    // Pemindai QRIS: hanya membaca kode (merchant, nominal, checksum); pembayaran belum tersedia
    val qrisScanner = rememberQrScanner { raw ->
        if (raw != null) when (val r = Qris.parse(raw)) {
            is Qris.Result.Ok -> go(Page.QrisView(r.info))
            is Qris.Result.Error -> error = r.message
        }
    }
    fun scanQris() = qrisScanner(tr("Arahkan kamera ke kode QRIS"))
    fun back() {
        error = null
        page = when (val p = page) {
            Page.Home -> { onBack(); return }
            is Page.ChooseAccount -> Page.Import
            is Page.VerifyCreate -> Page.Create(p.phrase)
            is Page.Review -> Page.Send
            is Page.KaspaReview -> Page.Send
            is Page.SolReview -> Page.Send
            is Page.SimpleReview -> Page.Send
            Page.Trc20Send -> Page.Send
            is Page.Trc20Rev -> Page.Trc20Send
            else -> Page.Home
        }
    }
    BackHandler { if (!busy) back() }

    suspend fun auth(title: String, subtitle: String): Boolean {
        val act = activity ?: run { error = tr("Autentikasi tidak tersedia"); return false }
        if (!c.vault.isDeviceSecure()) { error = tr("Aktifkan kunci layar (PIN/pola/sidik jari) di pengaturan HP terlebih dulu."); return false }
        return when (val r = DefiAuth.authenticate(act, title, subtitle)) {
            DefiAuth.Result.Success -> true
            is DefiAuth.Result.Error -> { if (!r.cancelled) error = r.message; false }
        }
    }

    fun runBusy(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            try { block() } catch (e: VaultException) {
                error = e.message
                if (e.invalidated) GooseyCenter.toast(e.message ?: tr("Brankas tidak valid"))
            } catch (e: RpcException) {
                error = e.message
            } catch (e: KaspaException) {
                error = e.message
            } catch (e: SolanaException) {
                error = e.message
            } catch (e: IllegalStateException) {
                error = e.message ?: tr("Terjadi kesalahan")
            } catch (e: Exception) {
                error = tr("Terjadi kesalahan: {0}", e.javaClass.simpleName)
            } finally { busy = false }
        }
    }

    /** Menurunkan alamat Kaspa (penerima & kembalian) dari seed phrase lewat SDK resmi. Panggil setelah auth(). */
    suspend fun deriveKaspa(eng: KaspaClient): DefiStore.KaspaAddresses {
        val lists = c.vault.withPhraseSuspend { phrase ->
            (0..1).map { chain ->
                val r = eng.call("addresses", org.json.JSONObject().put("phrase", phrase).put("network", "mainnet").put("chain", chain).put("from", 0).put("count", KASPA_SCAN))
                val arr = r.getJSONArray("addresses")
                (0 until arr.length()).map { arr.getString(it) }
            }
        }
        return DefiStore.KaspaAddresses(lists[0], lists[1])
    }

    /** Verifikasi: turunkan ulang alamat dari seed phrase dan cocokkan dengan alamat yang ditampilkan. */
    fun verifyKaspa() = runBusy {
        GooseyCenter.toast(tr("Memuat SDK resmi Kaspa…"), "Kaspa")
        val eng = engine()
        eng.version()
        if (!auth(tr("Verifikasi alamat Kaspa"), tr("Menurunkan ulang alamat dari seed phrase"))) return@runBusy
        val fresh = deriveKaspa(eng)
        val old = c.kaspa
        if (old != null && old.receive == fresh.receive && old.change == fresh.change) {
            c.markKaspaVerified()
            GooseyCenter.toast(tr("Alamat Kaspa cocok dengan seed phrase ✓"), "Kaspa")
        } else {
            c.saveKaspa(fresh)
            c.markKaspaVerified()
            error = tr("Alamat yang tersimpan sebelumnya TIDAK cocok dengan seed phrase dan sudah diganti dengan alamat yang benar. Jangan pakai alamat lama.")
        }
    }

    val walletHome = page == Page.Home && c.hasWallet && unlocked
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        if (!walletHome) DefiHeader(
            title = when (page) {
                Page.Home -> tr("DeFi Wallet")
                Page.Import, is Page.ChooseAccount -> tr("Impor Seed Phrase")
                is Page.Create, is Page.VerifyCreate -> tr("Dompet Baru")
                Page.Receive -> tr("Terima")
                Page.Trc20Send, is Page.Trc20Rev -> tr("Kirim {0}", "USDT")
                Page.Send, is Page.Review, is Page.KaspaReview, is Page.SolReview, is Page.XrpReview, is Page.SimpleReview -> tr("Kirim {0}", c.chain.symbol)
                is Page.QrisView -> "QRIS"
                is Page.Sent -> tr("Terkirim")
                Page.Reveal -> tr("Seed Phrase")
            },
            onBack = { if (!busy) back() },
            menu = null
        )
        AnimatedContent(targetState = page, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "defiPage", modifier = Modifier.weight(1f)) { p ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (p) {
                    Page.Home -> if (c.hasWallet && !unlocked) LockedCard(c.address.orEmpty(), busy) {
                        runBusy {
                        if (auth(tr("Buka DeFi Wallet"), tr("Verifikasi untuk melihat dompet"))) {
                            // Alamat Solana dibuat sekali dari seed phrase (dalam jendela autentikasi)
                            runCatching { withContext(Dispatchers.Default) { c.ensureSolanaAddress() } }
                            runCatching { withContext(Dispatchers.Default) { c.ensureXrpAddress(); c.ensureBtcAddress(); c.ensureTrxAddress() } }
                            unlocked = true
                        }
                    }
                    } else if (c.hasWallet) DefiHome(
                        c = c,
                        busy = busy,
                        onBack = onBack,
                        onReceive = { go(Page.Receive) },
                        onSend = { go(Page.Send) },
                        onScanQris = { scanQris() },
                        onOpen = { url -> openUrl(context, url) },
                        onReveal = { go(Page.Reveal) },
                        onDelete = { confirmDelete = true },
                        kaspaStatus = kaspaStatus,
                        onActivateKaspa = {
                            runBusy {
                                // Muat SDK dulu (langkah terberat) sebelum meminta sidik jari, agar jendela autentikasi tidak habis
                                kaspaStatus = tr("Memuat SDK resmi Kaspa…")
                                val ticker = scope.launch {
                                    var sec = 0
                                    while (true) { kotlinx.coroutines.delay(1000); sec++; kaspaStatus = tr("Memuat SDK resmi Kaspa… {0} dtk", sec) }
                                }
                                val sdkVersion = try {
                                    engine().version()
                                } catch (e: KaspaException) {
                                    GooseyCenter.toast(e.message ?: tr("SDK Kaspa gagal dimuat"), "Kaspa")
                                    throw e
                                } finally {
                                    ticker.cancel()
                                    kaspaStatus = null
                                }
                                val eng = engine()
                                if (!auth(tr("Aktifkan Kaspa"), tr("Membuat alamat Kaspa dari seed phrase Anda"))) return@runBusy
                                c.saveKaspa(deriveKaspa(eng))
                                // Alamat baru saja diturunkan dari seed phrase oleh SDK resmi
                                c.markKaspaVerified()
                                GooseyCenter.toast(tr("Alamat Kaspa siap (SDK resmi rusty-kaspa {0})", sdkVersion), tr("DeFi Wallet"))
                            }
                        }
                    )
                    else Onboarding(
                        deviceSecure = c.vault.isDeviceSecure(),
                        onImport = { go(Page.Import) },
                        onCreate = { runBusy { go(Page.Create(withContext(Dispatchers.Default) { EvmWallet.newPhrase(12) })) } },
                        onOpenSecurity = { openSecuritySettings(context) }
                    )

                    Page.Import -> ImportPhrase(busy = busy, onSubmit = { raw ->
                        runBusy {
                            val normalized = EvmWallet.normalize(raw)
                            val problem = withContext(Dispatchers.Default) { EvmWallet.checkPhrase(normalized) }
                            if (problem != null) { error = problem; return@runBusy }
                            val addrs = withContext(Dispatchers.Default) { EvmWallet.addresses(normalized, 5) }
                            go(Page.ChooseAccount(normalized, addrs))
                        }
                    })

                    is Page.ChooseAccount -> ChooseAccount(p.addresses, busy) { index ->
                        runBusy {
                            if (!auth(tr("Simpan dompet"), tr("Seed phrase akan dienkripsi di HP ini"))) return@runBusy
                            withContext(Dispatchers.IO) { c.vault.save(p.phrase, index, p.addresses[index]) }
                            c.reloadWallet()
                            c.markSeedBackedUp() // seed phrase diimpor = sudah dimiliki pengguna
                            runCatching { withContext(Dispatchers.Default) { c.ensureSolanaAddress() } }
                            runCatching { withContext(Dispatchers.Default) { c.ensureXrpAddress(); c.ensureBtcAddress(); c.ensureTrxAddress() } }
                            unlocked = true
                            GooseyCenter.toast(tr("DeFi Wallet berhasil diimpor dan dienkripsi"), tr("DeFi Wallet"))
                            go(Page.Home)
                        }
                    }

                    is Page.Create -> CreatePhrase(p.phrase) {
                        val asks = (0 until 12).shuffled(java.security.SecureRandom()).take(3).sorted()
                        go(Page.VerifyCreate(p.phrase, asks))
                    }

                    is Page.VerifyCreate -> VerifyPhrase(p.phrase, p.asks, busy) {
                        runBusy {
                            if (!auth(tr("Simpan dompet baru"), tr("Seed phrase akan dienkripsi di HP ini"))) return@runBusy
                            val addr = withContext(Dispatchers.Default) { EvmWallet.addresses(p.phrase, 1).first() }
                            withContext(Dispatchers.IO) { c.vault.save(p.phrase, 0, addr) }
                            c.reloadWallet()
                            c.markSeedBackedUp() // sudah dicatat & diverifikasi di langkah sebelumnya
                            runCatching { withContext(Dispatchers.Default) { c.ensureSolanaAddress() } }
                            runCatching { withContext(Dispatchers.Default) { c.ensureXrpAddress(); c.ensureBtcAddress(); c.ensureTrxAddress() } }
                            unlocked = true
                            GooseyCenter.toast(tr("Dompet baru siap dipakai"), tr("DeFi Wallet"))
                            go(Page.Home)
                        }
                    }

                    Page.Receive -> {
                        if (!c.seedBackedUp) SeedBackupNotice(onOpen = { go(Page.Reveal) })
                        if (c.chain.kind == ChainKind.TRON && c.trxAddress != null) ReceivePage(c.trxAddress!!, context,
                            tr("Alamat ini untuk TRX dan USDT (TRC-20) di jaringan TRON (T…). Jangan kirim aset dari jaringan lain, dan jangan kirim token TRC-20 selain USDT: saldonya tidak tampil di sini."))
                        else if (c.chain.kind == ChainKind.BITCOIN && c.btcAddress != null) ReceivePage(c.btcAddress!!, context,
                            tr("Alamat ini hanya untuk BTC di jaringan Bitcoin (bc1q…, SegWit). Jangan kirim aset lain ke alamat ini."))
                        else if (c.chain.kind == ChainKind.XRPL && c.xrpAddress != null) ReceivePage(c.xrpAddress!!, context,
                            tr("Alamat ini hanya untuk XRP di XRP Ledger. Saat menarik dari bursa, tidak perlu Destination Tag untuk dompet ini. Alamat baru aktif setelah menerima minimal 1 XRP (cadangan akun)."))
                        else if (c.chain.kind == ChainKind.SOLANA && c.solAddress != null) ReceivePage(c.solAddress!!, context,
                            tr("Alamat ini hanya untuk SOL dan token SPL di jaringan {0}. Jangan kirim aset dari jaringan EVM/Bitcoin ke alamat ini.", c.chain.name))
                        else if (c.kaspaMode && c.kaspa != null) {
                            KaspaVerifyCard(verified = c.kaspaVerified, busy = busy, onVerify = { verifyKaspa() })
                            ReceivePage(c.kaspa!!.primary, context,
                                tr("Alamat ini hanya untuk KAS di jaringan Kaspa (kaspa:…). Jangan kirim token EVM/ERC-20 ke alamat ini."))
                        }
                        else ReceivePage(c.address.orEmpty(), context,
                            tr("Alamat ini sama untuk semua jaringan EVM. Pastikan pengirim memakai jaringan {0} ({1}). Aset dari jaringan non-EVM (mis. Bitcoin, Solana, Tron, Kaspa) akan hilang.", c.network.name, c.network.symbol))
                    }

                    Page.Send -> if (c.chain.kind == ChainKind.BITCOIN) SimpleSendPage(c, busy, c.btcAddress, tr("Alamat Bitcoin tujuan (bc1q…)"), 8, BtcWallet::checkAddress, BtcWallet::parseAmount,
                        tr("Mulai dengan nominal kecil. Hanya alamat bc1q (SegWit) yang didukung. Biaya mengikuti kepadatan jaringan saat ini.")) { to, amountText, max ->
                        runBusy {
                            val from = c.btcAddress ?: run { error = tr("Alamat Bitcoin belum tersedia. Buka ulang DeFi Wallet."); return@runBusy }
                            BtcWallet.checkAddress(to)?.let { error = it; return@runBusy }
                            val dest = to.trim().lowercase()
                            if (dest == from) { error = tr("Tidak bisa mengirim ke alamat sendiri."); return@runBusy }
                            val amount = if (max) 0L else BtcWallet.parseAmount(amountText) ?: run { error = tr("Nominal tidak valid (maks. 8 angka desimal)."); return@runBusy }
                            val utxos = BtcApi.utxos(from); val rate = BtcApi.feeRate()
                            val plan = BtcWallet.plan(utxos, amount, max, rate).getOrElse { error = it.message; return@runBusy }
                            if (plan.fee > plan.amount) { error = tr("Biaya jaringan lebih besar dari nominal. Naikkan nominal atau tunggu jaringan sepi."); return@runBusy }
                            go(Page.SimpleReview(dest, plan.amount, plan.fee, max, plan, tr("{0} BTC (±{1} sat/vB)", BtcWallet.format(plan.fee), Math.round(rate))))
                        }
                    } else if (c.chain.kind == ChainKind.TRON) SimpleSendPage(c, busy, c.trxAddress, tr("Alamat TRON tujuan (T…)"), 6, TronWallet::checkAddress, TronWallet::parseAmount,
                        tr("Mulai dengan nominal kecil. Biaya TRON bisa 0 (bandwidth gratis) atau terbakar dari saldo TRX; mengirim ke alamat baru memakai ±1 TRX. 'Maks' menyisakan 1 TRX untuk biaya."),
                        extra = { TronAssetSwitch(usdtSelected = false, onTrx = {}, onUsdt = { error = null; go(Page.Trc20Send) }) }) { to, amountText, max ->
                        runBusy {
                            val from = c.trxAddress ?: run { error = tr("Alamat TRON belum tersedia. Buka ulang DeFi Wallet."); return@runBusy }
                            TronWallet.checkAddress(to)?.let { error = it; return@runBusy }
                            val dest = to.trim()
                            if (dest == from) { error = tr("Tidak bisa mengirim ke alamat sendiri."); return@runBusy }
                            val bal = TronApi.balance(from).also { c.balances[c.chain.id] = java.math.BigInteger.valueOf(it) }
                            val reserve = 1_000_000L
                            val sun = if (max) bal - reserve else TronWallet.parseAmount(amountText) ?: run { error = tr("Nominal tidak valid (maks. 6 angka desimal)."); return@runBusy }
                            if (sun <= 0) { error = tr("Saldo tidak cukup (sisakan 1 TRX untuk biaya)."); return@runBusy }
                            if (sun > bal) { error = tr("Saldo tidak cukup."); return@runBusy }
                            go(Page.SimpleReview(dest, sun, 0, max, null, tr("0 – 1 TRX (tergantung bandwidth)")))
                        }
                    } else if (c.chain.kind == ChainKind.XRPL) XrpSendPage(c, busy) { to, amountText, tagText, max ->
                        runBusy {
                            val from = c.xrpAddress ?: run { error = tr("Alamat XRP belum tersedia. Buka ulang DeFi Wallet."); return@runBusy }
                            XrplWallet.checkAddress(to)?.let { error = it; return@runBusy }
                            val dest = to.trim()
                            if (dest == from) { error = tr("Tidak bisa mengirim ke alamat sendiri."); return@runBusy }
                            val tag = tagText.takeIf { it.isNotBlank() }?.toLongOrNull()
                            val me = XrplApi.account(from).also { c.balances[c.chain.id] = java.math.BigInteger.valueOf(it.drops) }
                            if (!me.activated) { error = tr("Akun XRP Anda belum aktif. Terima minimal 1 XRP dulu (cadangan akun)."); return@runBusy }
                            val reserve = XrplApi.reserve()
                            val fee = XrplApi.fee()
                            val spendable = me.drops - reserve.baseDrops - fee
                            val drops = if (max) spendable else XrplWallet.parseAmount(amountText) ?: run { error = tr("Nominal tidak valid (maks. 6 angka desimal)."); return@runBusy }
                            if (drops <= 0) { error = tr("Saldo tidak cukup. {0} XRP wajib tersisa sebagai cadangan akun.", XrplWallet.format(reserve.baseDrops)); return@runBusy }
                            if (drops > spendable) { error = tr("Saldo tidak cukup untuk nominal + biaya. Maksimal {0} XRP (cadangan {1} XRP tidak bisa dikirim).", XrplWallet.format(maxOf(0, spendable)), XrplWallet.format(reserve.baseDrops)); return@runBusy }
                            val dst = XrplApi.account(dest)
                            if (!dst.activated && drops < reserve.baseDrops) { error = tr("Alamat tujuan belum aktif: kirim minimal {0} XRP agar alamat itu aktif.", XrplWallet.format(reserve.baseDrops)); return@runBusy }
                            if (dst.requireDestTag && tag == null) { error = tr("Alamat tujuan mewajibkan Destination Tag (biasanya alamat bursa). Isi tag dari bursa tujuan."); return@runBusy }
                            go(Page.XrpReview(dest, drops, fee, tag, max))
                        }
                    } else if (c.chain.kind == ChainKind.SOLANA) SolSendPage(c, busy) { to, amountText, max ->
                        runBusy {
                            val from = c.solAddress ?: run { error = tr("Alamat Solana belum tersedia. Buka ulang DeFi Wallet."); return@runBusy }
                            SolanaWallet.checkAddress(to)?.let { error = it; return@runBusy }
                            val dest = to.trim()
                            if (dest == from) { error = tr("Tidak bisa mengirim ke alamat sendiri."); return@runBusy }
                            val api = SolanaApi(c.chain.sol!!)
                            val bal = api.balance(from).also { c.balances[c.chain.id] = java.math.BigInteger.valueOf(it) }
                            val rentMin = api.minRentExempt()
                            val blockhash = api.latestBlockhash()
                            val probe = SolanaWallet.transferMessage(Base58.decode(from), Base58.decode(dest), 1, Base58.decode(blockhash))
                            val fee = api.feeForMessage(android.util.Base64.encodeToString(probe, android.util.Base64.NO_WRAP)) ?: SolanaWallet.SIGNATURE_FEE_LAMPORTS
                            val lamports = if (max) bal - fee else SolanaWallet.parseAmount(amountText) ?: run { error = tr("Nominal tidak valid (maks. 9 angka desimal)."); return@runBusy }
                            if (lamports <= 0) { error = tr("Saldo tidak cukup untuk biaya jaringan."); return@runBusy }
                            val remaining = bal - lamports - fee
                            if (remaining < 0) { error = tr("Saldo tidak cukup untuk nominal + biaya ({0} SOL).", SolanaWallet.format(fee, 9)); return@runBusy }
                            if (remaining in 1 until rentMin) { error = tr("Sisa saldo harus 0 atau minimal {0} SOL (aturan rent Solana). Kurangi nominal atau pakai Maks.", SolanaWallet.format(rentMin, 9)); return@runBusy }
                            if (api.balance(dest) == 0L && lamports < rentMin) { error = tr("Alamat tujuan masih kosong: kirim minimal {0} SOL (aturan rent Solana).", SolanaWallet.format(rentMin, 9)); return@runBusy }
                            go(Page.SolReview(dest, lamports, fee, max))
                        }
                    } else if (c.kaspaMode) KaspaSendPage(c, busy) { to, amountText, max ->
                        runBusy {
                            val k = c.kaspa ?: return@runBusy
                            val eng = engine()
                            val v = eng.call("validateAddress", org.json.JSONObject().put("address", to.trim()).put("network", "mainnet"))
                            if (!v.optBoolean("valid")) { error = tr("Alamat Kaspa tidak valid (harus diawali kaspa: dan checksum benar)."); return@runBusy }
                            val dest = v.getString("address")
                            val amount: Long? = if (max) null else EvmWallet.parseAmount(amountText, KaspaApi.DECIMALS)?.let {
                                if (it.bitLength() > 62) null else it.toLong()
                            } ?: run { error = tr("Nominal tidak valid (maks. 8 angka desimal)."); return@runBusy }
                            val bals = c.refreshKaspaBalances()
                            val funded = bals.filterValues { it > 0 }.keys.toList()
                            if (funded.isEmpty()) { error = tr("Saldo KAS kosong."); return@runBusy }
                            val utxos = KaspaApi.utxos(funded)
                            val feeRate = KaspaApi.feeRate()
                            val args = org.json.JSONObject().put("utxos", utxos).put("to", dest).put("amount", amount?.toString() ?: org.json.JSONObject.NULL)
                                .put("changeAddress", k.primary).put("feeRate", feeRate).put("network", "mainnet")
                            val est = eng.call("estimate", args)
                            go(Page.KaspaReview(dest, amount, utxos.toString(), feeRate, est.optLong("fees"), est.optLong("finalAmount", amount ?: 0), est.optInt("transactions", 1)))
                        }
                    } else SendPage(c, busy) { to, amountText, max ->
                        runBusy {
                            val from = c.address ?: return@runBusy
                            val dest = when (val chk = EvmWallet.checkAddress(to)) {
                                is EvmWallet.AddressCheck.Invalid -> { error = chk.message; return@runBusy }
                                is EvmWallet.AddressCheck.Valid -> chk.checksummed
                            }
                            val rpc = c.rpc
                            val bal = rpc.balance(from).also { c.balance = it }
                            val buffer = c.network.l1FeeBufferWei
                            if (max) {
                                val q = rpc.gasQuote(from, dest, BigInteger.ZERO)
                                val v = bal - q.maxCost - buffer
                                if (v.signum() <= 0) { error = tr("Saldo tidak cukup untuk membayar biaya jaringan."); return@runBusy }
                                go(Page.Review(dest, v, q))
                            } else {
                                val v = EvmWallet.parseAmount(amountText) ?: run { error = tr("Nominal tidak valid (maks. 18 angka desimal)."); return@runBusy }
                                if (v > bal) { error = tr("Saldo tidak cukup."); return@runBusy }
                                val q = rpc.gasQuote(from, dest, v)
                                if (v + q.maxCost + buffer > bal) { error = tr("Saldo tidak cukup untuk nominal + biaya jaringan (maks. {0} {1}). Kurangi nominal atau pakai Maks.", EvmWallet.format(q.maxCost + buffer), c.network.symbol); return@runBusy }
                                go(Page.Review(dest, v, q))
                            }
                        }
                    }

                    is Page.Review -> ReviewPage(c, p, busy) {
                        runBusy {
                            val from = c.address ?: return@runBusy
                            val net = c.network
                            val rpc = EvmRpc(net)
                            // Pastikan node benar-benar jaringan yang dipilih (lindungi dari salah jaringan)
                            if (rpc.chainId() != net.chainId) { error = tr("Node RPC tidak sesuai jaringan {0}. Transaksi dibatalkan.", net.name); return@runBusy }
                            val nonce = rpc.pendingNonce(from)
                            if (!auth(tr("Konfirmasi kirim"), "${EvmWallet.format(p.value)} ${net.symbol} ke ${short(p.to)}")) return@runBusy
                            val raw = withContext(Dispatchers.Default) {
                                c.vault.withPhrase { phrase ->
                                    val key = EvmWallet.keyAt(phrase, c.vault.accountIndex)
                                    check(EvmWallet.addressOf(key).equals(from, ignoreCase = true)) { tr("Kunci tidak cocok dengan alamat dompet") }
                                    EvmWallet.signTransfer(key, net.chainId, nonce, p.to, p.value, p.quote)
                                }
                            }
                            val hash = rpc.sendRaw(raw)
                            c.store.add(DefiStore.SentTx(hash, net.chainId, p.to, p.value, System.currentTimeMillis(), "pending"))
                            c.history = c.store.history()
                            go(Page.Sent(hash, net.name, net.txUrl(hash)))
                            c.refresh()
                        }
                    }

                    is Page.KaspaReview -> KaspaReviewPage(c, p, busy) {
                        runBusy {
                            val k = c.kaspa ?: return@runBusy
                            val eng = engine()
                            val utxos = org.json.JSONArray(p.utxos)
                            val paths = org.json.JSONObject()
                            for (i in 0 until utxos.length()) {
                                val a = utxos.getJSONObject(i).getString("address")
                                val path = k.pathOf(a) ?: run { error = tr("UTXO dari alamat yang tidak dikenal. Dibatalkan."); return@runBusy }
                                paths.put(a, org.json.JSONArray(listOf(path.first, path.second)))
                            }
                            val amountText = p.amount?.let { EvmWallet.format(BigInteger.valueOf(it), KaspaApi.DECIMALS, 8) } ?: tr("semua saldo")
                            if (!auth(tr("Konfirmasi kirim KAS"), tr("{0} KAS ke {1}", amountText, short(p.to, 12, 6)))) return@runBusy
                            val signed = c.vault.withPhraseSuspend { phrase ->
                                eng.call("sign", org.json.JSONObject().put("phrase", phrase).put("paths", paths).put("utxos", utxos).put("to", p.to)
                                    .put("amount", p.amount?.toString() ?: org.json.JSONObject.NULL).put("changeAddress", k.primary)
                                    .put("feeRate", p.feeRate).put("network", "mainnet"))
                            }
                            val txs = signed.getJSONArray("transactions")
                            var lastId = ""
                            for (i in 0 until txs.length()) {
                                val t = txs.getJSONObject(i)
                                val id = KaspaApi.submit(t.getString("rest"))
                                check(id.equals(t.getString("id"), ignoreCase = true)) { tr("ID transaksi dari node tidak cocok. Periksa riwayat di explorer.") }
                                lastId = id
                            }
                            val sent = signed.optLong("finalAmount", p.finalAmount)
                            c.store.add(DefiStore.SentTx(lastId, KASPA_CHAIN_ID, p.to, BigInteger.valueOf(sent), System.currentTimeMillis(), "pending"))
                            c.history = c.store.history()
                            go(Page.Sent(lastId, "Kaspa", KaspaApi.txUrl(lastId)))
                            c.refresh()
                        }
                    }

                    is Page.SolReview -> SolReviewPage(c, p, busy) {
                        runBusy {
                            val from = c.solAddress ?: return@runBusy
                            val ch = c.chain
                            val api = SolanaApi(ch.sol!!)
                            if (!auth(tr("Konfirmasi kirim SOL"), tr("{0} SOL ke {1}", SolanaWallet.format(p.lamports, 9), short(p.to, 6, 6)))) return@runBusy
                            val blockhash = api.latestBlockhash()
                            val idx = c.vault.accountIndex
                            val signed = withContext(Dispatchers.Default) {
                                c.vault.withPhrase { phrase -> SolanaWallet.signTransfer(phrase, idx, from, p.to, p.lamports, blockhash) }
                            }
                            val sig = api.send(android.util.Base64.encodeToString(signed.raw, android.util.Base64.NO_WRAP))
                            check(sig == signed.signature) { tr("Signature dari server tidak cocok. Periksa riwayat di explorer.") }
                            c.store.add(DefiStore.SentTx(sig, ch.historyId, p.to, java.math.BigInteger.valueOf(p.lamports), System.currentTimeMillis(), "pending"))
                            c.history = c.store.history()
                            go(Page.Sent(sig, ch.name, ch.txUrl(sig)))
                            c.refresh()
                        }
                    }

                    is Page.XrpReview -> XrpReviewPage(c, p, busy) {
                        runBusy {
                            val from = c.xrpAddress ?: return@runBusy
                            val ch = c.chain
                            if (!auth(tr("Konfirmasi kirim XRP"), tr("{0} XRP ke {1}", XrplWallet.format(p.drops), short(p.to, 6, 6)))) return@runBusy
                            val me = XrplApi.account(from)
                            val last = XrplApi.currentLedger() + 20 // kedaluwarsa ±1 menit bila tidak masuk ledger
                            val idx = c.vault.accountIndex
                            val signed = withContext(Dispatchers.Default) {
                                c.vault.withPhrase { phrase -> XrplWallet.signPayment(phrase, idx, p.to, p.drops, p.fee, me.sequence, last, p.tag) }
                            }
                            XrplApi.submit(signed.blobHex)
                            c.store.add(DefiStore.SentTx(signed.hash, ch.historyId, p.to, java.math.BigInteger.valueOf(p.drops), System.currentTimeMillis(), "pending"))
                            c.history = c.store.history()
                            go(Page.Sent(signed.hash, ch.name, ch.txUrl(signed.hash)))
                            c.refresh()
                        }
                    }

                    Page.Trc20Send -> Trc20SendPage(c, busy, onTrx = { error = null; go(Page.Send) }) { to, amountText, max ->
                        runBusy {
                            val from = c.trxAddress ?: run { error = tr("Alamat TRON belum tersedia. Buka ulang DeFi Wallet."); return@runBusy }
                            TronWallet.checkAddress(to)?.let { error = it; return@runBusy }
                            val dest = to.trim()
                            if (dest == from) { error = tr("Tidak bisa mengirim ke alamat sendiri."); return@runBusy }
                            val usdt = TronApi.trc20Balance(from).also { c.usdtTrc20 = it }
                            val amount = if (max) usdt else TronWallet.parseToken(amountText) ?: run { error = tr("Nominal tidak valid (maks. 6 angka desimal)."); return@runBusy }
                            if (amount.signum() <= 0) { error = tr("Saldo USDT kosong."); return@runBusy }
                            if (amount > usdt) { error = tr("Saldo USDT tidak cukup."); return@runBusy }
                            val quote = TronApi.trc20Quote(from, dest, amount)
                            val trx = TronApi.balance(from).also { c.balances[c.chain.id] = java.math.BigInteger.valueOf(it) }
                            if (trx < quote.feeLimitSun) { error = tr("Saldo TRX tidak cukup untuk biaya: butuh minimal {0} TRX (perkiraan biaya ±{1} TRX).", TronWallet.format(quote.feeLimitSun, 2), TronWallet.format(quote.estimateSun, 2)); return@runBusy }
                            go(Page.Trc20Rev(Trc20Review(dest, amount, quote.feeLimitSun, quote.estimateSun, quote.energy, max)))
                        }
                    }

                    is Page.Trc20Rev -> Trc20ReviewPage(c, p.r, busy) {
                        runBusy {
                            val r = p.r
                            val from = c.trxAddress ?: return@runBusy
                            val idx = c.vault.accountIndex
                            val unit = EvmWallet.format(r.amount, TronWallet.USDT_DECIMALS, 6)
                            if (!auth(tr("Konfirmasi kirim {0}", "USDT"), tr("{0} {1} ke {2}", unit, "USDT", short(r.to, 6, 6)))) return@runBusy
                            val tx = TronApi.createTrc20Transfer(from, r.to, r.amount, r.feeLimit)
                            val sig = withContext(Dispatchers.Default) { c.vault.withPhrase { TronWallet.sign(it, idx, tx.getString("txID")) } }
                            val hash = TronApi.broadcastSigned(tx, sig)
                            c.store.add(DefiStore.SentTx(hash, USDT_TRC20_HISTORY_ID, r.to, r.amount, System.currentTimeMillis(), "pending"))
                            c.history = c.store.history()
                            go(Page.Sent(hash, "TRON · USDT", TronApi.txUrl(hash)))
                            c.refresh()
                        }
                    }

                    is Page.SimpleReview -> SimpleReviewPage(c, p, busy) {
                        runBusy {
                            val ch = c.chain
                            val idx = c.vault.accountIndex
                            val unit = if (ch.kind == ChainKind.BITCOIN) BtcWallet.format(p.amount) else TronWallet.format(p.amount)
                            if (!auth(tr("Konfirmasi kirim {0}", ch.symbol), tr("{0} {1} ke {2}", unit, ch.symbol, short(p.to, 6, 6)))) return@runBusy
                            val hash: String
                            if (ch.kind == ChainKind.BITCOIN) {
                                val from = c.btcAddress ?: return@runBusy
                                val plan = p.plan ?: return@runBusy
                                val signed = withContext(Dispatchers.Default) { c.vault.withPhrase { BtcWallet.sign(it, idx, plan, p.to, from) } }
                                val id = BtcApi.broadcast(signed.rawHex)
                                check(id.equals(signed.txid, true)) { tr("TXID dari server tidak cocok. Periksa riwayat di explorer.") }
                                hash = signed.txid
                            } else {
                                val from = c.trxAddress ?: return@runBusy
                                val tx = TronApi.createTransfer(from, p.to, p.amount)
                                val sig = withContext(Dispatchers.Default) { c.vault.withPhrase { TronWallet.sign(it, idx, tx.getString("txID")) } }
                                hash = TronApi.broadcast(tx, sig)
                            }
                            c.store.add(DefiStore.SentTx(hash, ch.historyId, p.to, java.math.BigInteger.valueOf(p.amount), System.currentTimeMillis(), "pending"))
                            c.history = c.store.history()
                            go(Page.Sent(hash, ch.name, ch.txUrl(hash)))
                            c.refresh()
                        }
                    }

                    is Page.QrisView -> QrisPage(c, p.info, onScanAgain = { scanQris() })

                    is Page.Sent -> SentPage(p, onOpen = { openUrl(context, p.url) }, onDone = { go(Page.Home) })

                    Page.Reveal -> RevealPage(busy, backedUp = c.seedBackedUp, onBackedUp = {
                        c.markSeedBackedUp()
                        GooseyCenter.toast(tr("Seed phrase ditandai sudah dicatat"), tr("DeFi Wallet"))
                    }) { onShow ->
                        runBusy {
                            if (!auth(tr("Tampilkan seed phrase"), tr("Pastikan tidak ada orang di sekitar Anda"))) return@runBusy
                            val words = withContext(Dispatchers.Default) { c.vault.withPhrase { it.split(' ') } }
                            onShow(words)
                        }
                    }
                }
                error?.let { ErrorBox(it) }
            }
        }
    }

    if (confirmDelete) DeleteDialog(onDismiss = { confirmDelete = false }) {
        confirmDelete = false
        runBusy {
            if (!auth(tr("Hapus dompet"), tr("Dompet akan dihapus dari HP ini"))) return@runBusy
            c.vault.delete()
            c.store.clear()
            c.reloadWallet()
            GooseyCenter.toast(tr("DeFi Wallet dihapus dari perangkat ini"), tr("DeFi Wallet"))
            go(Page.Home)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Halaman
// ---------------------------------------------------------------------------------------------

@Composable
internal fun Onboarding(deviceSecure: Boolean, onImport: () -> Unit, onCreate: () -> Unit, onOpenSecurity: () -> Unit) {
    HeroCard {
        Text(tr("DeFi Wallet"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text(tr("Dompet kripto non-kustodian: hanya Anda yang memegang kunci."), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf("Ethereum", "Base", "Arbitrum", "Optimism", "Polygon", "BNB").forEach { Chip(it) }
        }
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Standar keamanan"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Spacer(Modifier.height(8.dp))
        SecurityPoint("🛡", tr("Seed phrase dienkripsi AES-256 di Android Keystore (chip keamanan/StrongBox bila ada)."))
        SecurityPoint("🔒", tr("Setiap kirim & lihat seed phrase wajib sidik jari atau PIN HP."))
        SecurityPoint("☁", tr("Tidak pernah dikirim ke server, cloud, Firestore, maupun website DRACK."))
        SecurityPoint("🙈", tr("Layar diblokir dari screenshot, rekam layar, dan pratinjau aplikasi terbaru."))
        SecurityPoint("✅", tr("Transaksi diperiksa ulang (alamat, nominal, chain ID) sebelum dikirim."))
    }
    if (!deviceSecure) {
        WarnBox(tr("HP ini belum memakai kunci layar. Aktifkan PIN/pola/sidik jari agar dompet bisa dienkripsi dengan aman."))
        DefiButton(tr("Buka pengaturan keamanan"), onClick = onOpenSecurity, primary = false)
    }
    DefiButton(tr("Impor seed phrase"), onClick = onImport, enabled = deviceSecure)
    DefiButton(tr("Buat dompet baru"), onClick = onCreate, enabled = deviceSecure, primary = false)
    Text(
        tr("Seed phrase 12–24 kata dari MetaMask, Rainbow, Coinbase Wallet, Trust Wallet, atau dompet lain yang Anda pakai lewat WAGMI/WalletConnect bisa diimpor di sini."),
        color = Dim, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun LockedCard(address: String, busy: Boolean, onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Spacer(Modifier.height(24.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(Brush.linearGradient(DefiGradient)), contentAlignment = Alignment.Center) {
            AppIcon("🔒", tint = Color.White, size = 40.dp)
        }
    }
    Text(tr("Dompet terkunci"), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(short(address, 8, 6), color = Dim, fontFamily = FontFamily.Monospace, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    DefiButton(tr("Buka dengan sidik jari / PIN"), onClick = onUnlock, enabled = !busy, loading = busy)
}

@Composable
internal fun ImportPhrase(busy: Boolean, onSubmit: (String) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { text = "" } }
    val count = EvmWallet.wordCount(text)
    WarnBox(tr("Jangan pernah membagikan seed phrase kepada siapa pun, termasuk yang mengaku dari DRACK. Siapa pun yang memilikinya bisa menguras dompet Anda."))
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Seed phrase (frasa pemulihan)"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(tr("Pisahkan setiap kata dengan spasi."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 6,
            placeholder = { Text("kata1 kata2 kata3 …", color = Dim) },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            colors = fieldColors(),
            shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("{0} kata", count),
                color = if (count in EvmWallet.WORD_COUNTS) Mint else Dim,
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
            )
            SmallAction(if (visible) tr("Sembunyikan") else tr("Tampilkan"), if (visible) "🙈" else "👁") { visible = !visible }
            Spacer(Modifier.width(8.dp))
            SmallAction(tr("Tempel"), "📋") {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                if (!pasted.isNullOrBlank()) {
                    text = pasted
                    // Hapus seed phrase dari clipboard agar tidak bisa dibaca aplikasi lain
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
                    GooseyCenter.toast(tr("Seed phrase ditempel. Clipboard sudah dibersihkan."), tr("DeFi Wallet"))
                }
            }
        }
    }
    DefiButton(tr("Lanjut"), onClick = { onSubmit(text) }, enabled = count in EvmWallet.WORD_COUNTS && !busy, loading = busy)
}

@Composable
internal fun ChooseAccount(addresses: List<String>, busy: Boolean, onSave: (Int) -> Unit) {
    var selected by remember { mutableIntStateOf(0) }
    Text(tr("Seed phrase valid. Pilih akun yang alamatnya sama dengan di dompet Anda (mis. MetaMask: Akun 1 = alamat pertama)."), color = Dim, fontSize = 13.sp, lineHeight = 18.sp)
    GlassCard(Modifier.fillMaxWidth()) {
        addresses.forEachIndexed { i, a ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (i == selected) DefiPurple.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { selected = i }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (i == selected) DefiPurple else Dim, CircleShape),
                    contentAlignment = Alignment.Center
                ) { if (i == selected) Box(Modifier.size(10.dp).clip(CircleShape).background(DefiPurple)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Akun {0}", i + 1), color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(short(a, 10, 8), color = Dim, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text(EvmWallet.path(i), color = Dim.copy(alpha = 0.7f), fontSize = 10.sp)
                }
            }
        }
    }
    DefiButton(tr("Simpan dengan sidik jari / PIN"), onClick = { onSave(selected) }, enabled = !busy, loading = busy)
}

@Composable
internal fun CreatePhrase(phrase: String, onNext: () -> Unit) {
    var ack by remember { mutableStateOf(false) }
    WarnBox(tr("Tulis 12 kata ini di kertas sesuai urutan dan simpan di tempat aman. Jangan screenshot atau simpan di cloud. Kehilangan seed phrase = kehilangan dana."))
    WordGrid(phrase.split(' '))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { ack = !ack }) {
        Checkbox(checked = ack, onCheckedChange = { ack = it }, colors = CheckboxDefaults.colors(checkedColor = DefiPurple))
        Text(tr("Saya sudah menulis seed phrase ini dengan benar."), color = Ink, fontSize = 13.sp)
    }
    DefiButton(tr("Lanjut verifikasi"), onClick = onNext, enabled = ack)
}

@Composable
internal fun VerifyPhrase(phrase: String, asks: List<Int>, busy: Boolean, onOk: () -> Unit) {
    val words = remember(phrase) { phrase.split(' ') }
    val answers = remember { mutableStateListOf("", "", "") }
    var wrong by remember { mutableStateOf(false) }
    Text(tr("Masukkan kata sesuai nomornya untuk memastikan catatan Anda benar."), color = Dim, fontSize = 13.sp)
    GlassCard(Modifier.fillMaxWidth()) {
        asks.forEachIndexed { i, idx ->
            OutlinedTextField(
                value = answers[i],
                onValueChange = { answers[i] = it.trim().lowercase(Locale.ROOT); wrong = false },
                label = { Text(tr("Kata ke-{0}", idx + 1)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (i < 2) ImeAction.Next else ImeAction.Done),
                colors = fieldColors(),
                shape = RoundedCornerShape(14.dp)
            )
        }
    }
    if (wrong) ErrorBox(tr("Kata belum cocok. Periksa kembali catatan Anda."))
    DefiButton(tr("Simpan dompet"), enabled = answers.all { it.isNotEmpty() } && !busy, loading = busy, onClick = {
        if (asks.indices.all { answers[it] == words[asks[it]] }) onOk() else wrong = true
    })
}

@Composable
internal fun HistoryCard(c: DefiController, onOpen: (String) -> Unit) {
    val hist = c.history
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Riwayat kirim"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(tr("Transaksi masuk & lengkap: buka Explorer."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        if (hist.isEmpty()) Text(tr("Belum ada transaksi yang dikirim dari HP ini."), color = Dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
        hist.take(15).forEach { tx ->
            val n = tx.network
            val url = if (tx.isKaspa) KaspaApi.txUrl(tx.hash) else n?.txUrl(tx.hash)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { url?.let(onOpen) }.padding(vertical = 9.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Coral.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    AppIcon("↗", tint = Coral, size = 18.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Ke {0}", if (tx.isKaspa) short(tx.to, 12, 6) else short(tx.to)), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${if (tx.isKaspa) "Kaspa" else n?.name ?: "Chain ${tx.chainId}"} · ${java.text.SimpleDateFormat("d MMM HH.mm", I18n.locale).format(java.util.Date(tx.time))}", color = Dim, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (tx.isKaspa) "-${EvmWallet.format(tx.valueWei, KaspaApi.DECIMALS)} KAS" else "-${EvmWallet.format(tx.valueWei)} ${n?.symbol ?: ""}", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    val (label, col) = when (tx.status) { "success" -> tr("Berhasil") to Mint; "failed" -> tr("Gagal") to Coral; else -> tr("Diproses") to Amber }
                    Text(label, color = col, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        AppIcon("🛡", tint = Mint, size = 14.dp)
        Spacer(Modifier.width(6.dp))
        Text(tr("Kunci privat terenkripsi di Android Keystore · tidak pernah ke cloud"), color = Dim, fontSize = 11.sp)
    }
}

@Composable
internal fun ReceivePage(address: String, context: Context, warning: String) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("Pindai untuk mengirim ke dompet ini"), color = Dim, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(10.dp)) { QrCode(address, 220.dp) }
            Spacer(Modifier.height(14.dp))
            Text(groupedAddress(address), color = Ink, fontFamily = FontFamily.Monospace, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                DefiButton(tr("Salin"), onClick = { copyAddress(context, address) }, modifier = Modifier.weight(1f))
                DefiButton(tr("Bagikan"), primary = false, modifier = Modifier.weight(1f), onClick = {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, address)
                    runCatching { context.startActivity(Intent.createChooser(i, tr("Bagikan alamat"))) }
                })
            }
        }
    }
    WarnBox(warning)
}

@Composable
internal fun SendPage(c: DefiController, busy: Boolean, onNext: (to: String, amount: String, max: Boolean) -> Unit) {
    val context = LocalContext.current
    val net = c.network
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val addrCheck = if (to.isBlank()) null else EvmWallet.checkAddress(to)
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Jaringan: {0}", net.name), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(tr("Saldo: {0} {1}", c.balance?.let { EvmWallet.format(it) } ?: "-", net.symbol), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = to,
            onValueChange = { to = it.trim() },
            label = { Text(tr("Alamat tujuan (0x…)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            isError = addrCheck is EvmWallet.AddressCheck.Invalid,
            supportingText = {
                when (addrCheck) {
                    is EvmWallet.AddressCheck.Invalid -> Text(addrCheck.message, color = NavInk.legible(Coral))
                    is EvmWallet.AddressCheck.Valid -> Text(
                        if (addrCheck.checksummed.equals(c.address, true)) tr("Ini alamat Anda sendiri.") else tr("Alamat valid ✓"),
                        color = if (addrCheck.checksummed.equals(c.address, true)) Amber else Mint
                    )
                    null -> {}
                }
            },
            trailingIcon = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.let { to = it }
                }) { Text(tr("Tempel"), color = Sky) }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
            colors = fieldColors(),
            shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = amount,
            onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' }.take(40) },
            label = { Text(tr("Nominal ({0})", net.symbol)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            supportingText = { EvmWallet.parseAmount(amount)?.let { w -> c.idrValue(w)?.let { Text(it, color = Dim) } } },
            trailingIcon = { TextButton(onClick = { onNext(to, "", true) }, enabled = addrCheck is EvmWallet.AddressCheck.Valid && !busy) { Text(tr("Maks"), color = Sky) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            colors = fieldColors(),
            shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        )
    }
    if (net.isTestnet) WarnBox(tr("Sepolia adalah jaringan uji coba: koinnya tidak bernilai. Cocok untuk mencoba alur kirim dengan aman."))
    DefiButton(tr("Periksa transaksi"), onClick = { onNext(to, amount, false) }, enabled = addrCheck is EvmWallet.AddressCheck.Valid && amount.isNotBlank() && !busy, loading = busy)
}

@Composable
internal fun ReviewPage(c: DefiController, p: Page.Review, busy: Boolean, onConfirm: () -> Unit) {
    val net = c.network
    val fee = p.quote.maxCost
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Periksa dengan teliti"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(tr("Transaksi blockchain tidak bisa dibatalkan."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        KV(tr("Jaringan"), "${net.name} · chain ${net.chainId}")
        KV(tr("Dari"), short(c.address.orEmpty(), 8, 6))
        Text("Ke", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        // Alamat lengkap, awal & akhir ditebalkan → lindungi dari "address poisoning"
        Text(
            buildAnnotatedString {
                val a = p.to
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = DefiPurple)) { append(a.take(8)) }
                append(a.substring(8, a.length - 6))
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = DefiPurple)) { append(a.takeLast(6)) }
            },
            color = Ink, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp
        )
        Spacer(Modifier.height(8.dp))
        KV(tr("Nominal"), "${EvmWallet.format(p.value, maxFraction = 8)} ${net.symbol}", bold = true)
        c.idrValue(p.value)?.let { KV("", it) }
        KV(tr("Biaya jaringan (maks.)"), "${EvmWallet.format(fee, maxFraction = 8)} ${net.symbol}")
        KV(tr("Total maks."), "${EvmWallet.format(p.value + fee, maxFraction = 8)} ${net.symbol}", bold = true)
        Text(
            if (p.quote.eip1559) tr("EIP-1559 · biaya nyata biasanya lebih kecil dari batas maksimum.") else tr("Legacy gas (EIP-155)."),
            color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
        )
    }
    if (p.to.equals(c.address, ignoreCase = true)) WarnBox(tr("Anda mengirim ke alamat sendiri."))
    DefiButton(tr("Konfirmasi dengan sidik jari / PIN"), onClick = onConfirm, enabled = !busy, loading = busy)
}

@Composable
internal fun SentPage(p: Page.Sent, onOpen: () -> Unit, onDone: () -> Unit) {
    Spacer(Modifier.height(20.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(Mint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { AppIcon("✅", tint = Mint, size = 44.dp) }
    }
    Text(tr("Transaksi dikirim ke jaringan"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(tr("Menunggu konfirmasi di {0}. Status diperbarui otomatis di riwayat.", p.chainName), color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    GlassCard(Modifier.fillMaxWidth()) { KV("Hash", short(p.hash, 10, 8)) }
    DefiButton(tr("Lihat di explorer"), onClick = onOpen, primary = false)
    DefiButton(tr("Selesai"), onClick = onDone)
}

@Composable
internal fun RevealPage(busy: Boolean, backedUp: Boolean = true, onBackedUp: () -> Unit = {}, onRequest: (onShow: (List<String>) -> Unit) -> Unit) {
    var words by remember { mutableStateOf<List<String>?>(null) }
    var left by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { words = null } }
    LaunchedEffect(words) {
        if (words != null) {
            left = 60
            while (left > 0) { delay(1000); left-- }
            words = null
        }
    }
    WarnBox(tr("Siapa pun yang melihat seed phrase ini bisa mengambil seluruh aset Anda. Pastikan tidak ada orang atau kamera di sekitar."))
    val w = words
    if (w == null) {
        DefiButton(tr("Tampilkan (sidik jari / PIN)"), onClick = { onRequest { words = it } }, enabled = !busy, loading = busy)
    } else {
        WordGrid(w)
        Text(tr("Disembunyikan otomatis dalam {0} detik", left), color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (!backedUp) DefiButton(tr("Saya sudah mencatatnya di kertas"), onClick = { onBackedUp(); words = null })
        DefiButton(tr("Sembunyikan sekarang"), onClick = { words = null }, primary = false)
    }
}

/** Pengingat: seed phrase belum dicatat. Tanpa catatan ini dana tidak bisa dipulihkan bila HP hilang. */
@Composable
internal fun SeedBackupNotice(onOpen: () -> Unit) {
    WarnBox(tr("Seed phrase belum ditandai sudah dicatat. Bila HP hilang atau aplikasi dihapus, HANYA seed phrase yang bisa memulihkan dana. Catat di kertas sebelum menerima dana."))
    DefiButton(tr("Lihat & catat seed phrase"), onClick = onOpen, primary = false)
}

/**
 * Status verifikasi alamat Kaspa. "Periksa dari seed phrase" menurunkan ulang alamat lewat SDK resmi lalu
 * mencocokkannya; pengguna juga diminta mencocokkan di dompet resmi lain sebelum menerima dana besar.
 */
@Composable
internal fun KaspaVerifyCard(verified: Boolean, busy: Boolean, onVerify: () -> Unit) {
    val color = if (verified) Mint else Amber
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            if (verified) tr("✓ Alamat diverifikasi dari seed phrase (SDK resmi)") else tr("Verifikasi alamat sebelum menerima dana"),
            color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
        Text(tr("Jalur turunan: m/44'/111111'/0'/0/0 (standar Kaspa-NG, Kaspium, Tangem)."), color = Dim, fontSize = 12.sp)
        Text(
            tr("Sebelum menerima dana besar: impor seed phrase yang sama ke Kaspa-NG atau Kaspium: alamat penerima pertama ") +
                tr("harus SAMA PERSIS dengan alamat di bawah. Uji dulu dengan nominal kecil."),
            color = Dim, fontSize = 12.sp, lineHeight = 17.sp
        )
        DefiButton(
            if (verified) tr("Periksa ulang dari seed phrase") else tr("Periksa dari seed phrase (sidik jari / PIN)"),
            onClick = onVerify, enabled = !busy, loading = busy, primary = !verified
        )
    }
}

@Composable
internal fun DeleteDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogSurface,
        title = { DialogTitle(tr("Hapus dompet dari HP ini?")) },
        text = {
            Column {
                Text(tr("Dana TIDAK hilang dari blockchain, tetapi Anda hanya bisa mengaksesnya lagi dengan seed phrase. Pastikan seed phrase sudah dicatat."), color = Dim, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true, label = { Text(tr("Ketik HAPUS")) }, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = typed.trim() == "HAPUS") { Text(tr("Hapus"), color = if (typed.trim() == "HAPUS") Coral else Dim, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Batal"), color = Dim) } }
    )
}

// ---------------------------------------------------------------------------------------------
// Kaspa (SDK resmi rusty-kaspa v2.1.0)
// ---------------------------------------------------------------------------------------------

internal val KaspaGradient = listOf(Color(0xFF0B2E2B), Color(0xFF136F63), Color(0xFF1FB89E), Color(0xFF49EACB))

@Composable
internal fun KaspaSendPage(c: DefiController, busy: Boolean, onNext: (to: String, amount: String, max: Boolean) -> Unit) {
    val context = LocalContext.current
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val looksValid = to.startsWith("kaspa:") && to.length in 67..69
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Jaringan: Kaspa Mainnet"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(tr("Saldo: {0} KAS", c.kaspaBalance?.let { EvmWallet.format(BigInteger.valueOf(it), KaspaApi.DECIMALS, 8) } ?: "-"), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = to,
            onValueChange = { to = it.trim() },
            label = { Text(tr("Alamat tujuan (kaspa:…)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            isError = to.isNotEmpty() && !to.startsWith("kaspa:"),
            supportingText = {
                when {
                    to.isEmpty() -> {}
                    !to.startsWith("kaspa:") -> Text(tr("Alamat Kaspa diawali kaspa:"), color = NavInk.legible(Coral))
                    to == c.kaspa?.primary -> Text(tr("Ini alamat Anda sendiri."), color = NavInk.legible(Amber))
                    else -> Text(tr("Checksum diperiksa SDK resmi sebelum lanjut."), color = Dim)
                }
            },
            trailingIcon = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.let { to = it }
                }) { Text(tr("Tempel"), color = Sky) }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
            colors = fieldColors(),
            shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = amount,
            onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' }.take(24) },
            label = { Text(tr("Nominal (KAS)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            supportingText = { EvmWallet.parseAmount(amount, KaspaApi.DECIMALS)?.let { w -> if (w.bitLength() < 63) c.idrKas(w.toLong())?.let { Text(it, color = Dim) } } },
            trailingIcon = { TextButton(onClick = { onNext(to, "", true) }, enabled = looksValid && !busy) { Text(tr("Maks"), color = Sky) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            colors = fieldColors(),
            shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        )
    }
    WarnBox(tr("Mulai dengan nominal kecil. Nominal yang sangat kecil bisa ditolak aturan jaringan Kaspa (storage mass, KIP-9)."))
    DefiButton(tr("Periksa transaksi"), onClick = { onNext(to, amount, false) }, enabled = looksValid && amount.isNotBlank() && !busy, loading = busy)
}

@Composable
internal fun KaspaReviewPage(c: DefiController, p: Page.KaspaReview, busy: Boolean, onConfirm: () -> Unit) {
    val fmt = { v: Long -> EvmWallet.format(BigInteger.valueOf(v), KaspaApi.DECIMALS, 8) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Periksa dengan teliti"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(tr("Transaksi blockchain tidak bisa dibatalkan."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        KV(tr("Jaringan"), tr("Kaspa Mainnet"))
        KV(tr("Dari"), short(c.kaspa?.primary.orEmpty(), 12, 6))
        Text("Ke", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        Text(
            buildAnnotatedString {
                val a = p.to
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = KaspaColor)) { append(a.take(14)) }
                append(a.substring(14, a.length - 8))
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = KaspaColor)) { append(a.takeLast(8)) }
            },
            color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp
        )
        Spacer(Modifier.height(8.dp))
        KV(tr("Nominal"), "${fmt(p.finalAmount)} KAS" + if (p.amount == null) " (semua)" else "", bold = true)
        c.idrKas(p.finalAmount)?.let { KV("", it) }
        KV(tr("Biaya jaringan"), "${fmt(p.fees)} KAS")
        KV("Total", "${fmt(p.finalAmount + p.fees)} KAS", bold = true)
        Text(
            tr("Biaya dihitung SDK resmi (fee rate {0} sompi/gram)", "%.1f".format(Locale.US, p.feeRate)) + if (p.txCount > 1) tr(" · UTXO digabung dalam {0} transaksi.", p.txCount) else ".",
            color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
        )
    }
    if (p.to == c.kaspa?.primary) WarnBox(tr("Anda mengirim ke alamat sendiri."))
    DefiButton(tr("Konfirmasi dengan sidik jari / PIN"), onClick = onConfirm, enabled = !busy, loading = busy)
}

// ---------------------------------------------------------------------------------------------
// Komponen kecil
// ---------------------------------------------------------------------------------------------

@Composable
internal fun DefiHeader(title: String, onBack: () -> Unit, menu: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AppBackButton(onClick = onBack)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon("🛡", tint = Mint, size = 12.dp)
                Spacer(Modifier.width(4.dp))
                Text(tr("Non-kustodian · terenkripsi di perangkat"), color = Dim, fontSize = 11.sp)
            }
        }
        if (menu != null) {
            Box {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Hairline.copy(alpha = 0.06f)).pressScale { open = true }, contentAlignment = Alignment.Center) {
                    Text("⋯", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(DialogSurface)) { menu { open = false } }
            }
        }
    }
}

@Composable
internal fun HeroCard(colors: List<Color> = DefiGradient, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(colors))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        content = content
    )
}

@Composable
internal fun HeroAction(label: String, icon: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
            .pressScale(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(icon, tint = Color.White, size = 20.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun Chip(text: String) {
    Text(
        text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
internal fun SecurityPoint(icon: String, text: String) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(Mint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { AppIcon(icon, tint = Mint, size = 15.dp) }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
internal fun WordGrid(words: List<String>) {
    GlassCard(Modifier.fillMaxWidth()) {
        words.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { col, w ->
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Hairline.copy(alpha = 0.05f)).padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${row * 2 + col + 1}", color = Dim, fontSize = 11.sp, modifier = Modifier.width(22.dp))
                        Text(w, color = Ink, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun KV(k: String, v: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(v, color = Ink, fontSize = 13.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.End)
    }
}

@Composable
internal fun SmallAction(label: String, icon: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Hairline.copy(alpha = 0.06f)).pressScale(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(icon, tint = Sky, size = 14.dp)
        Spacer(Modifier.width(4.dp))
        Text(label, color = Sky, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun DefiButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), enabled: Boolean = true, primary: Boolean = true, loading: Boolean = false) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .height(52.dp)
            .clip(shape)
            .then(
                if (primary) Modifier.background(if (enabled) Brush.linearGradient(listOf(DefiPurple, BankBlue)) else Brush.linearGradient(listOf(Dim.copy(alpha = 0.3f), Dim.copy(alpha = 0.3f))))
                else Modifier.background(Hairline.copy(alpha = 0.06f)).border(1.dp, Hairline.copy(alpha = 0.12f), shape)
            )
            .pressScale(enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = if (primary) Color.White else Sky, strokeWidth = 2.dp)
        else Text(text, color = if (primary) Color.White else if (enabled) Ink else Dim, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
internal fun WarnBox(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Amber.copy(alpha = 0.12f)).border(1.dp, Amber.copy(alpha = 0.3f), RoundedCornerShape(14.dp)).padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        AppIcon("⚠", tint = Amber, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ink, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
internal fun ErrorBox(text: String) {
    Text(
        text, color = NavInk.legible(Coral), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Coral.copy(alpha = 0.12f)).border(1.dp, Coral.copy(alpha = 0.28f), RoundedCornerShape(12.dp)).padding(12.dp)
    )
}

@Composable
internal fun fieldColors() = appFieldColors(DefiPurple)

// ---------------------------------------------------------------------------------------------
// Utilitas
// ---------------------------------------------------------------------------------------------

internal fun short(a: String, head: Int = 6, tail: Int = 4) = if (a.length <= head + tail + 1) a else a.take(head) + "…" + a.takeLast(tail)

internal fun groupedAddress(a: String): String = when {
    a.startsWith("0x") && a.length == 42 -> a.take(2) + " " + a.drop(2).chunked(4).chunked(5).joinToString("\n") { it.joinToString(" ") }
    a.startsWith("kaspa:") -> "kaspa:\n" + a.removePrefix("kaspa:").chunked(4).chunked(5).joinToString("\n") { it.joinToString(" ") }
    else -> a.chunked(4).chunked(4).joinToString("\n") { it.joinToString(" ") }
}

internal fun copyAddress(context: Context, address: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(tr("Alamat dompet"), address)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) }
    }
    cm.setPrimaryClip(clip)
    GooseyCenter.toast(tr("Alamat disalin. Periksa kembali saat menempel."), tr("DeFi Wallet"))
}

internal fun openUrl(context: Context, url: String) {
    if (!url.startsWith("https://")) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

internal fun openSecuritySettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
