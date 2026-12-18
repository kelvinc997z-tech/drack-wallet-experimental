package com.example.moneymanager

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.repository.CoupleRepository
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.example.ui.screens.CoupleCollaborationScreen
import com.example.ui.screens.CoupleSkeleton
import com.example.ui.screens.CouplePairingScreen
import com.example.ui.screens.CoupleSignInRequired
import com.example.ui.screens.JoinWithCodeDialog
import com.example.ui.screens.shareCoupleInvite
import com.example.ui.viewmodel.CoupleUiState
import com.example.ui.viewmodel.CoupleViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tautan undangan yang membuka aplikasi (https://drack.site/join?code=... atau drackwallet://couple/join?code=...).
 * MainActivity mengisi [pending]; AppRoot lalu membuka Ruang Pasangan dan kodenya terisi otomatis.
 */
object CoupleInviteLink {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    /** True bila [intent] berisi tautan undangan yang sah. */
    fun handle(intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        val host = data.host.orEmpty().lowercase()
        val isJoin = (data.scheme == "https" && (host == "drack.site" || host == "www.drack.site") && data.path.orEmpty().startsWith("/join")) ||
            (data.scheme == "drackwallet" && host == "couple")
        if (!isJoin) return false
        val code = CoupleRepository.parseInviteCode(data.toString()) ?: return false
        _pending.value = code
        return true
    }

    fun clear() {
        _pending.value = null
    }
}

@Composable
fun CoupleSpaceRootScreen(
    coupleVm: CoupleViewModel = viewModel(),
    onBack: () -> Unit,
    onLogin: () -> Unit = {},
    onToggleTheme: (Boolean) -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    spacePosition: androidx.compose.runtime.State<Float>? = null
) {
    val context = LocalContext.current
    val uiState by coupleVm.uiState.collectAsState()
    val currentUser by coupleVm.currentUser.collectAsState()
    val busy by coupleVm.busy.collectAsState()
    val pendingInvite by CoupleInviteLink.pending.collectAsState()
    val sharedTxs by coupleVm.sharedTransactions.collectAsState()
    val familyGoals by coupleVm.familyGoals.collectAsState()
    val groceries by coupleVm.groceries.collectAsState()
    val messages by coupleVm.chatMessages.collectAsState()
    val unreadChat by coupleVm.unreadChat.collectAsState()
    val chatCode by coupleVm.chatCodeState.collectAsState()
    val tasks by coupleVm.tasks.collectAsState()
    val wallets by coupleVm.wallets.collectAsState()
    val holdings by coupleVm.holdings.collectAsState()
    val financialHealth by coupleVm.financialHealth.collectAsState()

    var joinDialogCode by remember { mutableStateOf<String?>(null) }

    // Back: mundur satu layar di dalam Ruang Pasangan; keluar ke ruang pribadi hanya dari Beranda pasangan
    val coupleNav = com.example.ui.screens.CoupleNav
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(coupleNav.dest, coupleNav.moneySub, coupleNav.planSub) }.collect { coupleNav.record() }
    }
    BackHandler { if (!coupleNav.back()) onBack() }

    // Tautan undangan dibuka saat sudah punya ruang: sudah berpasangan = beri tahu; belum = tawarkan bergabung
    LaunchedEffect(pendingInvite, uiState) {
        val code = pendingInvite ?: return@LaunchedEffect
        val state = uiState
        if (state is CoupleUiState.Ready) {
            if (state.space.isPaired) {
                GooseyCenter.toast(tr("Kamu sudah terhubung dengan pasangan."))
            } else if (code != state.space.inviteCode) {
                joinDialogCode = code
            }
            CoupleInviteLink.clear()
        }
    }

    val state = uiState
    val readySpace = (state as? CoupleUiState.Ready)?.space

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Tema bergambar: jangan menutup latar dengan warna solid, kartu kaca mengambil gambar yang sama dengan layar lain
            .then(if (ThemeState.theme == null) Modifier.background(appBgColor()) else Modifier)
            .statusBarsPadding()
    ) {
        CoupleTopBar(email = currentUser?.email, onBack = onBack, onToggleTheme = onToggleTheme, onOpenReminders = onOpenReminders, onOpenProfile = onOpenProfile, spacePosition = spacePosition)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.screen, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            if (readySpace != null && !readySpace.isPaired) {
                IconButton(
                    onClick = { shareCoupleInvite(context, readySpace) },
                    modifier = Modifier.testTag("btn_share_invite_top")
                ) {
                    Icon(Icons.Default.Share, contentDescription = tr("Bagikan undangan"), tint = Sky)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (state) {
                CoupleUiState.SignedOut -> CoupleSignInRequired(onLogin = onLogin)

                CoupleUiState.Loading -> CoupleLoading()

                is CoupleUiState.Error -> CoupleLoadError(message = state.message, onRetry = coupleVm::retry)

                CoupleUiState.NoSpace -> CouplePairingScreen(
                    accountLabel = currentUser?.email.orEmpty(),
                    defaultName = currentUser?.displayName?.takeIf { it.isNotBlank() }
                        ?: currentUser?.email?.substringBefore("@").orEmpty(),
                    initialInviteCode = pendingInvite,
                    busy = busy,
                    onCreateSpace = { partnerName, partnerRole, coupleName, onError ->
                        coupleVm.createCoupleSpace(
                            partnerName = partnerName,
                            partnerRole = partnerRole,
                            coupleName = coupleName,
                            onSuccess = { GooseyCenter.toast(tr("Ruang dibuat. Kirim kodenya ke pasangan.")) },
                            onError = onError
                        )
                    },
                    onJoinSpace = { inviteInput, partnerName, partnerRole, onError ->
                        coupleVm.joinCoupleSpace(
                            inviteInput = inviteInput,
                            partnerName = partnerName,
                            partnerRole = partnerRole,
                            onSuccess = { joined ->
                                CoupleInviteLink.clear()
                                GooseyCenter.toast(tr("Terhubung dengan {0}", joined.partner1Name))
                            },
                            onError = onError
                        )
                    }
                )

                is CoupleUiState.Ready -> {
                    val space = state.space
                    CoupleCollaborationScreen(
                        coupleSpace = space,
                        myUid = currentUser?.uid.orEmpty(),
                        sharedTransactions = sharedTxs,
                        familyGoals = familyGoals,
                        groceries = groceries,
                        financialHealth = financialHealth,
                        onAddSharedTransaction = { title, amount, type, category, wallet, splitType, notes ->
                            coupleVm.addSharedTransaction(title, amount, type, category, wallet, splitType, notes)
                        },
                        onDeleteSharedTransaction = coupleVm::deleteSharedTransaction,
                        onEditSharedTransaction = coupleVm::updateSharedTransaction,
                        onAddReaction = coupleVm::addTransactionReaction,
                        onRenameCouple = coupleVm::renameCouple,
                        onAddGoal = coupleVm::addFamilyGoal,
                        onEditGoal = coupleVm::updateFamilyGoal,
                        onDeleteGoal = coupleVm::deleteFamilyGoal,
                        onDepositGoal = coupleVm::depositToGoal,
                        onAddGrocery = coupleVm::addGroceryItem,
                        onToggleGrocery = coupleVm::toggleGrocery,
                        onEditGrocery = coupleVm::editGrocery,
                        onDeleteGrocery = coupleVm::deleteGrocery,
                        onClearBoughtGroceries = coupleVm::clearBoughtGroceries,
                        onInvitePartnerClick = { shareCoupleInvite(context, space) },
                        onJoinWithCodeClick = { joinDialogCode = "" },
                        wallets = wallets,
                        onSaveWallet = coupleVm::saveWallet,
                        onSaveAccount = coupleVm::saveAccount,
                        holdings = holdings,
                        onSaveHolding = coupleVm::saveHolding,
                        onDeleteHolding = coupleVm::deleteHolding,
                        onDeleteWallet = coupleVm::deleteWallet,
                        messages = messages,
                        onSendMessage = coupleVm::sendMessage,
                        onDeleteMessage = coupleVm::deleteMessage,
                        onChatVisible = coupleVm::setChatVisible,
                        chatKeyCode = chatCode,
                        onCreateChatKey = coupleVm::createChatCode,
                        onSetChatKey = coupleVm::setChatCode,
                        onSendSticker = coupleVm::sendSticker,
                        onSendTx = coupleVm::sendTransaction,
                        unreadChat = unreadChat,
                        tasks = tasks,
                        onSaveTask = coupleVm::saveTask,
                        onSetTaskDone = coupleVm::setTaskDone,
                        onDeleteTask = coupleVm::deleteTask,
                        nav = com.example.ui.screens.CoupleNav,
                        externalNav = true
                    )
                }
            }
        }
    }

    joinDialogCode?.let { initial ->
        JoinWithCodeDialog(
            initialCode = initial,
            defaultName = readySpace?.partner1Name.orEmpty(),
            busy = busy,
            onDismiss = { joinDialogCode = null },
            onJoin = { inviteInput, partnerName, partnerRole, onError ->
                coupleVm.joinCoupleSpace(
                    inviteInput = inviteInput,
                    partnerName = partnerName,
                    partnerRole = partnerRole,
                    onSuccess = { joined ->
                        joinDialogCode = null
                        GooseyCenter.toast(tr("Terhubung dengan {0}", joined.partner1Name))
                    },
                    onError = onError
                )
            }
        )
    }
}

@Composable
internal fun CoupleLoading() {
    Column(Modifier.fillMaxSize().testTag("couple_loading")) {
        Text(
            tr("Memuat ruang pasangan"), color = Dim, fontSize = AppType.body,
            modifier = Modifier
                .padding(horizontal = AppSpace.screen, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        CoupleSkeleton()
    }
}

@Composable
internal fun CoupleLoadError(message: String, onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = AppSpace.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.WifiOff, contentDescription = null, tint = Dim, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            tr("Ruang pasangan belum bisa dimuat"),
            color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(message, color = Dim, fontSize = AppType.body, textAlign = TextAlign.Center, lineHeight = 20.sp)
        Spacer(Modifier.height(20.dp))
        AppPrimaryButton(
            text = tr("Coba lagi"),
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth().testTag("btn_couple_retry")
        )
    }
}


/** Bilah atas Ruang Pasangan, sama dengan Beranda pribadi: switch ruang di kiri; terang/gelap, pengingat, profil di kanan. */
@Composable
internal fun CoupleTopBar(
    email: String?, onBack: () -> Unit, onToggleTheme: (Boolean) -> Unit,
    onOpenReminders: () -> Unit, onOpenProfile: () -> Unit, spacePosition: androidx.compose.runtime.State<Float>? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpace.screen, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(Modifier.topBarGroup()) {
            SpaceSwitch(couple = true, onPersonal = onBack, onCouple = {}, compact = true, transitionPosition = spacePosition)
        }
        Row(Modifier.topBarGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlipKnopDayNight(isDark = ThemeState.isDark, onToggle = onToggleTheme)
            Box(
                Modifier.minimumInteractiveComponentSize().size(36.dp).clip(CircleShape).background(appControlFill()).border(1.dp, appOutline(), CircleShape).clickable { onOpenReminders() },
                contentAlignment = Alignment.Center
            ) { AppIcon("🔔", tint = appTextPrimary(), size = 18.dp) }
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(appControlFill())
                    .border(1.dp, if (email != null) Mint else appOutline(), CircleShape).clickable { onOpenProfile() },
                contentAlignment = Alignment.Center
            ) {
                if (email != null) Text(email.take(1).uppercase(), color = appIncomeColor(), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                else AppIcon("👤", size = 15.dp)
            }
        }
    }
}
