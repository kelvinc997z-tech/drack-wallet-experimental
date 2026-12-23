package com.example.moneymanager.defi

import com.example.moneymanager.NavInk
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneymanager.Amber
import com.example.moneymanager.Coral
import com.example.moneymanager.Dim
import com.example.moneymanager.GlassCard
import com.example.moneymanager.Ink
import com.example.moneymanager.Mint
import com.example.moneymanager.Sky
import com.example.moneymanager.tr
import java.math.BigInteger

/** Pemilih aset di halaman kirim TRON: TRX atau USDT (TRC-20). */
@Composable
internal fun TronAssetSwitch(usdtSelected: Boolean, onTrx: () -> Unit, onUsdt: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !usdtSelected, onClick = onTrx, label = { Text("TRX") })
        FilterChip(selected = usdtSelected, onClick = onUsdt, label = { Text("USDT (TRC-20)") })
    }
}

/** Kirim USDT di jaringan TRON: alamat tujuan + nominal. Biaya dibayar dengan TRX, bukan USDT. */
@Composable
internal fun Trc20SendPage(c: DefiController, busy: Boolean, onTrx: () -> Unit, onNext: (to: String, amount: String, max: Boolean) -> Unit) {
    val context = LocalContext.current
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val scan = rememberQrScanner { raw -> raw?.let { to = cleanQr(it) } }
    val err = if (to.isBlank()) null else TronWallet.checkAddress(to)
    val valid = to.isNotBlank() && err == null
    TronAssetSwitch(usdtSelected = true, onTrx = onTrx, onUsdt = {})
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Jaringan: TRON (TRC-20)"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(tr("Saldo: {0} USDT", c.usdtTrc20?.let { EvmWallet.format(it, TronWallet.USDT_DECIMALS, 6) } ?: "-"), color = Dim, fontSize = 12.sp)
        Text(tr("Saldo TRX untuk biaya: {0} TRX", c.balances[c.chain.id]?.let { c.formatAmount(c.chain, it, 4) } ?: "-"), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = to, onValueChange = { to = it.trim() }, label = { Text(tr("Alamat TRON tujuan (T…)")) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), isError = err != null,
            supportingText = { when { err != null -> Text(err, color = NavInk.legible(Coral)); valid && to == c.trxAddress -> Text(tr("Ini alamat Anda sendiri."), color = NavInk.legible(Amber)); valid -> Text(tr("Format alamat valid ✓"), color = NavInk.legible(Mint)) } },
            trailingIcon = {
                Row {
                    TextButton(onClick = { scan(tr("Arahkan kamera ke QR alamat")) }) { Text(tr("Pindai"), color = Sky) }
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.let { to = cleanQr(it) }
                    }) { Text(tr("Tempel"), color = Sky) }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = amount, onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' }.take(24) },
            label = { Text(tr("Nominal (USDT)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            trailingIcon = { TextButton(onClick = { onNext(to, "", true) }, enabled = valid && !busy) { Text(tr("Maks"), color = Sky) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        )
    }
    WarnBox(tr("Hanya kirim ke alamat TRON (T…) yang mendukung USDT TRC-20; jangan ke alamat jaringan lain. Biaya dibayar dengan TRX: ±13 TRX bila penerima sudah pernah punya USDT, bisa ±27 TRX bila belum. Mulai dengan nominal kecil."))
    DefiButton(tr("Periksa transaksi"), onClick = { onNext(to, amount, false) }, enabled = valid && amount.isNotBlank() && !busy, loading = busy)
}

internal data class Trc20Review(val to: String, val amount: BigInteger, val feeLimit: Long, val estimateSun: Long, val energy: Long, val max: Boolean)

@Composable
internal fun Trc20ReviewPage(c: DefiController, p: Trc20Review, busy: Boolean, onConfirm: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Periksa dengan teliti"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(tr("Transaksi blockchain tidak bisa dibatalkan."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        KV(tr("Jaringan"), "TRON (TRC-20)")
        KV(tr("Dari"), short(c.trxAddress.orEmpty(), 6, 6))
        KV(tr("Ke"), short(p.to, 8, 8))
        KV(tr("Kontrak"), short(TronWallet.USDT_CONTRACT, 6, 6))
        Spacer(Modifier.height(8.dp))
        KV(tr("Nominal"), "${EvmWallet.format(p.amount, TronWallet.USDT_DECIMALS, 6)} USDT" + if (p.max) tr(" (semua saldo)") else "", bold = true)
        KV(tr("Perkiraan biaya"), "±${TronWallet.format(p.estimateSun, 2)} TRX")
        KV(tr("Biaya maksimum"), "${TronWallet.format(p.feeLimit, 2)} TRX")
        Text(tr("Biaya dibayar dengan TRX dan hanya dibakar sebesar yang dipakai. Ditandatangani di HP (secp256k1); kunci tidak pernah dikirim ke server."), color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
    DefiButton(tr("Konfirmasi dengan sidik jari / PIN"), onClick = onConfirm, enabled = !busy, loading = busy)
}
