package com.example.moneymanager.defi



import com.example.moneymanager.NavInk
import com.example.moneymanager.AppBottomSheet
import com.example.moneymanager.I18n
import com.example.moneymanager.tr
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneymanager.Amber
import com.example.moneymanager.AppBackButton
import com.example.moneymanager.AppIcon
import com.example.moneymanager.Coral
import com.example.moneymanager.DialogSurface
import com.example.moneymanager.SheetSurface
import com.example.moneymanager.Dim
import com.example.moneymanager.GlassCard
import com.example.moneymanager.Hairline
import com.example.moneymanager.Ink
import com.example.moneymanager.Mint
import com.example.moneymanager.Sky
import com.example.moneymanager.pressScale
import com.example.moneymanager.glassSurface
import java.math.BigInteger
import java.util.Locale

private val SolPurple = Color(0xFF9945FF)
private val SolGreen = Color(0xFF14F195)

/** Logo resmi tiap jaringan (sumber: @web3icons/core, lisensi MIT); jaringan uji ditampilkan abu-abu. */
internal fun chainLogoRes(ch: Chain): Int? = when (ch.kind) {
    ChainKind.SOLANA -> R.drawable.ic_net_sol
    ChainKind.KASPA -> R.drawable.ic_net_kas
    ChainKind.TRON -> null
    ChainKind.BITCOIN -> null // lingkaran oranye + simbol BTC
    ChainKind.XRPL -> null // lingkaran warna + simbol "XRP" (tanpa logo merek)
    ChainKind.EVM -> when (ch.id) {
        "eth", "sepolia" -> R.drawable.ic_net_eth
        "base" -> R.drawable.ic_net_base
        "arb" -> R.drawable.ic_net_arb
        "op" -> R.drawable.ic_net_op
        "polygon" -> R.drawable.ic_net_polygon
        "bsc" -> R.drawable.ic_net_bsc
        else -> null
    }
}

private val GrayscaleFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Logo jaringan berbentuk lingkaran; cadangan: lingkaran warna jaringan dengan simbolnya. */
@Composable
internal fun ChainLogo(ch: Chain, size: Dp = 40.dp) {
    val res = chainLogoRes(ch)
    if (res != null) {
        Image(
            painter = painterResource(res),
            contentDescription = ch.name,
            contentScale = ContentScale.Crop,
            colorFilter = if (ch.isTestnet) GrayscaleFilter else null,
            modifier = Modifier.size(size).clip(CircleShape)
        )
        return
    }
    val col = Color(ch.color)
    val brush = if (ch.kind == ChainKind.SOLANA) Brush.linearGradient(listOf(SolPurple, SolGreen)) else Brush.linearGradient(listOf(col, col.copy(alpha = 0.65f)))
    Box(Modifier.size(size).clip(CircleShape).background(brush), contentAlignment = Alignment.Center) {
        Text(ch.symbol.take(if (ch.symbol.length > 3) 1 else 3), color = Color.White, fontSize = (size.value * 0.30f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Identicon akun 5×5 simetris dari alamat (tanpa jaringan, hanya hash lokal). */
@Composable
internal fun Identicon(seed: String, size: Dp = 36.dp) {
    val bytes = remember(seed) { java.security.MessageDigest.getInstance("SHA-256").digest(seed.toByteArray()) }
    val fg = Color(android.graphics.Color.HSVToColor(floatArrayOf((bytes[0].toInt() and 0xff) * 360f / 255f, 0.55f, 0.95f)))
    val bg = Color(android.graphics.Color.HSVToColor(floatArrayOf((bytes[1].toInt() and 0xff) * 360f / 255f, 0.45f, 0.30f)))
    Canvas(Modifier.size(size).clip(CircleShape)) {
        drawRect(bg)
        val cell = this.size.minDimension / 5
        for (y in 0 until 5) for (x in 0 until 3) {
            if ((bytes[2 + y * 3 + x].toInt() and 1) == 1) {
                drawRect(fg, Offset(x * cell, y * cell), Size(cell, cell))
                drawRect(fg, Offset((4 - x) * cell, y * cell), Size(cell, cell))
            }
        }
    }
}

@Composable
internal fun DefiHome(
    c: DefiController,
    busy: Boolean,
    onBack: () -> Unit,
    onReceive: () -> Unit,
    onSend: () -> Unit,
    onScanQris: () -> Unit = {},
    onOpen: (String) -> Unit,
    onReveal: () -> Unit,
    onDelete: () -> Unit,
    onActivateKaspa: () -> Unit,
    kaspaStatus: String? = null,
) {
    val context = LocalContext.current
    val ch = c.chain
    val addr = c.addressOf(ch)
    var showPicker by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }

    // ---------- bar atas: akun · jaringan · menu
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AppBackButton(onClick = onBack)
        Spacer(Modifier.width(10.dp))
        Identicon(c.address ?: "drack", 34.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).clickable(enabled = addr != null) { addr?.let { copyAddress(context, it) } }) {
            Text(tr("Akun {0}", c.vault.accountIndex + 1), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(addr?.let { short(it, 5, 4) + "  ⧉" } ?: tr("Belum aktif"), color = Dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Row(
            Modifier.glassSurface(RoundedCornerShape(20.dp))
                .pressScale { showPicker = true }.padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChainLogo(ch, 22.dp)
            Spacer(Modifier.width(6.dp))
            Text(ch.name, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("  ▾", color = Dim, fontSize = 11.sp)
        }
        Spacer(Modifier.width(6.dp))
        Box {
            Box(Modifier.size(38.dp).glassSurface(CircleShape).pressScale { menu = true }, contentAlignment = Alignment.Center) {
                Text("⋯", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(DialogSurface)) {
                DropdownMenuItem(text = { Text(tr("Tampilkan seed phrase")) }, leadingIcon = { AppIcon("🔑", size = 18.dp) }, onClick = { menu = false; onReveal() })
                DropdownMenuItem(text = { Text(if (c.hideBalance) tr("Tampilkan saldo") else tr("Sembunyikan saldo")) }, leadingIcon = { AppIcon(if (c.hideBalance) "👁" else "🙈", size = 18.dp) }, onClick = { menu = false; c.toggleHide() })
                DropdownMenuItem(text = { Text(if (c.showTestnets) tr("Sembunyikan jaringan uji") else tr("Tampilkan jaringan uji")) }, leadingIcon = { AppIcon("🧪", size = 18.dp) }, onClick = { menu = false; c.toggleTestnets() })
                DropdownMenuItem(text = { Text(tr("Hapus dompet dari HP ini"), color = NavInk.legible(Coral)) }, leadingIcon = { AppIcon("🗑", tint = Coral, size = 18.dp) }, onClick = { menu = false; onDelete() })
            }
        }
    }

    // ---------- saldo
    val bal = c.balances[ch.id]
    GlassCard(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp)) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (ch.kind == ChainKind.KASPA && c.kaspa == null) {
            KaspaActivateCard(busy, kaspaStatus, onActivateKaspa)
        } else {
            Text(
                when {
                    c.hideBalance -> "••••••"
                    bal == null -> "- ${ch.symbol}"
                    else -> "${c.formatAmount(ch, bal, 4)} ${ch.symbol}"
                },
                color = Ink, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val fiat = if (!c.hideBalance && bal != null) c.idrOf(ch, bal) else null
            Text(fiat ?: if (ch.isTestnet) tr("Jaringan uji coba · tidak bernilai") else " ", color = Dim, fontSize = 14.sp)
            c.balanceError?.let { Text(it, color = NavInk.legible(Coral), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)) }
            c.portfolioIdr?.takeIf { !c.hideBalance }?.let {
                Spacer(Modifier.height(10.dp))
                Text(
                    tr("Total semua jaringan  {0}", c.formatIdr(it)), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.glassSurface(RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    }
    // ---------- tombol aksi bulat
    val ready = addr != null
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        RoundAction(tr("Terima"), "↙", ready, onReceive)
        RoundAction(tr("Kirim"), "↗", ready, onSend)
        RoundAction(tr("Pindai QRIS"), "📷", true, onScanQris)
        RoundAction(if (c.loading) tr("Memuat") else tr("Muat ulang"), "🔄", !c.loading) { c.refresh() }
    }

    // ---------- tab
    Row(Modifier.fillMaxWidth().glassSurface(RoundedCornerShape(14.dp)).padding(4.dp)) {
        listOf("Token", tr("Aktivitas")).forEachIndexed { i, t ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (tab == i) Ink.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { tab = i }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) { Text(t, color = if (tab == i) Ink else Dim, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Medium, fontSize = 13.sp) }
        }
    }

    if (tab == 0) {
        // Aset di jaringan terpilih
        GlassCard(Modifier.fillMaxWidth()) {
            TokenRow(logo = { ChainLogo(ch) }, title = ch.name, subtitle = ch.symbol + if (ch.isTestnet) tr(" · uji coba") else "",
                amount = if (c.hideBalance) "•••" else bal?.let { c.formatAmount(ch, it, 6) } ?: "-", fiat = if (c.hideBalance) null else bal?.let { c.idrOf(ch, it) })
            if (ch.kind == ChainKind.TRON) c.usdtTrc20.let { u ->
                TokenRow(logo = { TokenLogo("USDT") }, title = "USDT", subtitle = tr("Token TRC-20 · {0}", short(TronWallet.USDT_CONTRACT, 4, 4)),
                    amount = if (c.hideBalance) "•••" else u?.let { EvmWallet.format(it, TronWallet.USDT_DECIMALS, 2) } ?: "-", fiat = null)
            }
            c.tokens.forEach { t ->
                TokenRow(logo = { TokenLogo(t.symbol) }, title = t.symbol, subtitle = tr("Token SPL · {0}", short(t.mint, 4, 4)), amount = if (c.hideBalance) "•••" else t.amount, fiat = null)
            }
            if (ch.kind == ChainKind.SOLANA && c.tokens.isNotEmpty()) Text(tr("Token SPL ditampilkan saja; kirim token SPL akan hadir berikutnya."), color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        // Jaringan lain — pindah dengan sekali ketuk
        Text(tr("Aset di jaringan lain"), color = Dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            c.visibleChains.filter { it.id != ch.id }.forEach { other ->
                val b = c.balances[other.id]
                val inactive = c.addressOf(other) == null
                TokenRow(
                    logo = { ChainLogo(other, 34.dp) }, title = other.name, subtitle = other.ecosystem + if (other.isTestnet) " · uji" else "",
                    amount = when { inactive -> tr("Aktifkan"); c.hideBalance -> "•••"; b == null -> "-"; else -> "${c.formatAmount(other, b, 4)} ${other.symbol}" },
                    fiat = if (c.hideBalance || inactive) null else b?.let { c.idrOf(other, it) },
                    onClick = { c.select(other) }
                )
            }
        }
    } else {
        ActivityList(c, onOpen)
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        AppIcon("🛡", tint = Mint, size = 14.dp)
        Spacer(Modifier.width(6.dp))
        Text(tr("Kunci privat terenkripsi di Android Keystore · tidak pernah ke cloud"), color = Dim, fontSize = 11.sp)
    }

    if (showPicker) NetworkSheet(c, onDismiss = { showPicker = false })
}

@Composable
private fun RoundAction(label: String, icon: String, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
        Box(
            Modifier.size(54.dp).clip(CircleShape)
                .glassSurface(CircleShape, tint = if (enabled) null else Hairline, tintAlpha = 0.06f)
                .pressScale(targetScale = 0.9f, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) { AppIcon(icon, tint = if (enabled) Ink else Dim, size = 22.dp) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (enabled) Ink else Dim, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun TokenLogo(symbol: String) {
    val col = when { symbol.startsWith("USDC") -> Color(0xFF2775CA); symbol.startsWith("USDT") -> Color(0xFF26A17B); else -> Color(0xFF64748B) }
    Box(Modifier.size(40.dp).clip(CircleShape).background(col), contentAlignment = Alignment.Center) {
        Text(symbol.take(1), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    }
}

@Composable
private fun TokenRow(logo: @Composable () -> Unit, title: String, subtitle: String, amount: String, fiat: String?, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 8.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        logo()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Dim, fontSize = 11.sp, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(amount, color = if (amount == "Aktifkan") Sky else Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            fiat?.let { Text(it, color = Dim, fontSize = 11.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun ActivityList(c: DefiController, onOpen: (String) -> Unit) {
    val hist = c.history
    GlassCard(Modifier.fillMaxWidth()) {
        if (hist.isEmpty()) Text(tr("Belum ada transaksi yang dikirim dari HP ini. Transaksi masuk: buka Explorer."), color = Dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
        hist.take(25).forEach { tx ->
            val ch = tx.chain
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { ch?.let { onOpen(it.txUrl(tx.hash)) } }.padding(vertical = 9.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (ch != null) ChainLogo(ch, 36.dp) else Box(Modifier.size(36.dp).clip(CircleShape).background(Hairline.copy(alpha = 0.1f)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Kirim ke {0}", short(tx.to, 6, 4)), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${ch?.name ?: "Jaringan ${tx.chainId}"} · ${java.text.SimpleDateFormat("d MMM HH.mm", I18n.locale).format(java.util.Date(tx.time))}", color = Dim, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("-${if (ch != null) EvmWallet.format(tx.valueWei, ch.decimals) else tx.valueWei.toString()} ${tx.symbolOverride ?: ch?.symbol ?: ""}", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    val (label, col) = when (tx.status) { "success" -> tr("Berhasil") to Mint; "failed" -> tr("Gagal") to Coral; else -> tr("Diproses") to Amber }
                    Text(label, color = col, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun KaspaActivateCard(busy: Boolean, status: String?, onActivate: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Aktifkan Kaspa"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            tr("Alamat kaspa:… dibuat dari seed phrase yang sama memakai SDK resmi rusty-kaspa. Bila seed phrase berasal dari dompet EVM, alamat Kaspa-nya baru (saldo 0)."),
            color = Dim, fontSize = 12.sp, lineHeight = 17.sp
        )
        Spacer(Modifier.height(10.dp))
        DefiButton(tr("Aktifkan dengan sidik jari / PIN"), onClick = onActivate, enabled = !busy, loading = busy)
        if (status != null) Text(status, color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

// --------------------------------------------------------------------------------- pemilih jaringan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkSheet(c: DefiController, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    AppBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = SheetSurface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Text(tr("Pilih jaringan"), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(tr("Saldo diperbarui otomatis untuk semua jaringan."), color = Dim, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(30) }, singleLine = true,
                placeholder = { Text(tr("Cari: Solana, Ethereum, Base…"), color = Dim) },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search)
            )
            Spacer(Modifier.height(8.dp))
            val q = query.trim().lowercase()
            val list = Chains.all.filter { (c.showTestnets || !it.isTestnet) && (q.isEmpty() || it.name.lowercase().contains(q) || it.symbol.lowercase().contains(q) || it.ecosystem.lowercase().contains(q)) }
            listOf(false, true).forEach { testnet ->
                val group = list.filter { it.isTestnet == testnet }
                if (group.isNotEmpty()) {
                    Text(if (testnet) tr("JARINGAN UJI") else tr("JARINGAN UTAMA"), color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                    group.forEach { ch -> NetworkRow(c, ch) { c.select(ch); onDismiss() } }
                }
            }
            if (list.isEmpty()) Text(tr("Jaringan tidak ditemukan."), color = Dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { c.toggleTestnets() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Tampilkan jaringan uji"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("Solana Devnet & Sepolia: koin tidak bernilai, untuk mencoba"), color = Dim, fontSize = 11.sp)
                }
                Switch(checked = c.showTestnets, onCheckedChange = { c.toggleTestnets() }, colors = SwitchDefaults.colors(checkedTrackColor = SolPurple))
            }
            Spacer(Modifier.height(6.dp))
            Text(tr("Ethereum, Base, Arbitrum, Optimism, Polygon & BNB memakai alamat 0x yang sama. Solana dan Kaspa punya alamat sendiri."), color = Dim, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun NetworkRow(c: DefiController, ch: Chain, onClick: () -> Unit) {
    val on = ch.id == c.chain.id
    val b = c.balances[ch.id]
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (on) Color(ch.color).copy(alpha = 0.12f) else Color.Transparent)
            .border(1.dp, if (on) Color(ch.color).copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChainLogo(ch, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ch.name, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.width(6.dp))
                Text(ch.ecosystem, color = Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Hairline.copy(alpha = 0.08f)).padding(horizontal = 5.dp, vertical = 1.dp))
            }
            Text(c.addressOf(ch)?.let { short(it, 6, 4) } ?: tr("Belum aktif"), color = Dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (c.hideBalance) "•••" else b?.let { "${c.formatAmount(ch, it, 4)} ${ch.symbol}" } ?: "-", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (!c.hideBalance) b?.let { c.idrOf(ch, it) }?.let { Text(it, color = Dim, fontSize = 11.sp) }
        }
        if (on) { Spacer(Modifier.width(8.dp)); AppIcon("✅", tint = Mint, size = 18.dp) }
    }
}

// --------------------------------------------------------------------------------- Solana: kirim

@Composable
internal fun SolSendPage(c: DefiController, busy: Boolean, onNext: (to: String, amount: String, max: Boolean) -> Unit) {
    val context = LocalContext.current
    val ch = c.chain
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val err = if (to.isBlank()) null else SolanaWallet.checkAddress(to)
    val valid = to.isNotBlank() && err == null
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChainLogo(ch, 30.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(tr("Jaringan: {0}", ch.name), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(tr("Saldo: {0} SOL", c.balances[ch.id]?.let { c.formatAmount(ch, it, 9) } ?: "-"), color = Dim, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = to, onValueChange = { to = it.trim() }, label = { Text(tr("Alamat Solana tujuan")) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), isError = err != null,
            supportingText = { when { err != null -> Text(err, color = NavInk.legible(Coral)); valid && to == c.solAddress -> Text(tr("Ini alamat Anda sendiri."), color = NavInk.legible(Amber)); valid -> Text(tr("Format alamat valid ✓"), color = NavInk.legible(Mint)) } },
            trailingIcon = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.let { to = it }
                }) { Text(tr("Tempel"), color = Sky) }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = amount, onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' }.take(24) },
            label = { Text(tr("Nominal (SOL)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            supportingText = { SolanaWallet.parseAmount(amount)?.let { l -> c.idrOf(ch, BigInteger.valueOf(l))?.let { Text(it, color = Dim) } } },
            trailingIcon = { TextButton(onClick = { onNext(to, "", true) }, enabled = valid && !busy) { Text(tr("Maks"), color = Sky) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        )
    }
    if (ch.isTestnet) WarnBox(tr("Solana Devnet adalah jaringan uji coba: SOL-nya tidak bernilai. Cocok untuk mencoba alur kirim."))
    else WarnBox(tr("Mulai dengan nominal kecil. Biaya jaringan Solana sekitar 0,000005 SOL; alamat baru harus menerima minimal ±0,00089 SOL (aturan rent)."))
    DefiButton(tr("Periksa transaksi"), onClick = { onNext(to, amount, false) }, enabled = valid && amount.isNotBlank() && !busy, loading = busy)
}

@Composable
internal fun SolReviewPage(c: DefiController, p: Page.SolReview, busy: Boolean, onConfirm: () -> Unit) {
    val ch = c.chain
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Periksa dengan teliti"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(tr("Transaksi blockchain tidak bisa dibatalkan."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        KV(tr("Jaringan"), ch.name)
        KV(tr("Dari"), short(c.solAddress.orEmpty(), 6, 6))
        Text("Ke", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        Text(
            buildAnnotatedString {
                val a = p.to
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = SolPurple)) { append(a.take(6)) }
                append(a.substring(6, a.length - 6))
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = SolPurple)) { append(a.takeLast(6)) }
            },
            color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp
        )
        Spacer(Modifier.height(8.dp))
        KV(tr("Nominal"), "${SolanaWallet.format(p.lamports, 9)} SOL" + if (p.max) " (semua)" else "", bold = true)
        c.idrOf(ch, BigInteger.valueOf(p.lamports))?.let { KV("", it) }
        KV(tr("Biaya jaringan"), "${SolanaWallet.format(p.fee, 9)} SOL")
        KV("Total", "${SolanaWallet.format(p.lamports + p.fee, 9)} SOL", bold = true)
        Text(tr("Ditandatangani di HP (Ed25519) lalu diverifikasi ulang sebelum dikirim."), color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
    DefiButton(tr("Konfirmasi dengan sidik jari / PIN"), onClick = onConfirm, enabled = !busy, loading = busy)
}
