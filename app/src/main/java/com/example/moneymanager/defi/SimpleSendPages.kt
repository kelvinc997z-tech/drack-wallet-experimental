package com.example.moneymanager.defi

import com.example.moneymanager.NavInk
import com.example.moneymanager.tr
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
import java.math.BigInteger

/** Kirim untuk jaringan satu-alamat sederhana (Bitcoin, TRON): alamat tujuan + nominal. */
@Composable
internal fun SimpleSendPage(
    c: DefiController, busy: Boolean, own: String?, addressHint: String, decimals: Int,
    check: (String) -> String?, parse: (String) -> Long?, warn: String,
    extra: (@Composable () -> Unit)? = null,
    onNext: (to: String, amount: String, max: Boolean) -> Unit
) {
    val context = LocalContext.current
    val ch = c.chain
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val scan = rememberQrScanner { raw -> raw?.let { to = cleanQr(it) } }
    val err = if (to.isBlank()) null else check(to)
    val valid = to.isNotBlank() && err == null
    extra?.invoke()
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChainLogo(ch, 30.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(tr("Jaringan: {0}", ch.name), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(tr("Saldo: {0} {1}", c.balances[ch.id]?.let { c.formatAmount(ch, it, decimals) } ?: "-", ch.symbol), color = Dim, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = to, onValueChange = { to = it.trim() }, label = { Text(addressHint) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), isError = err != null,
            supportingText = { when { err != null -> Text(err, color = NavInk.legible(Coral)); valid && to == own -> Text(tr("Ini alamat Anda sendiri."), color = NavInk.legible(Amber)); valid -> Text(tr("Format alamat valid ✓"), color = NavInk.legible(Mint)) } },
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
            label = { Text(tr("Nominal ({0})", ch.symbol)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            supportingText = { parse(amount)?.let { d -> c.idrOf(ch, BigInteger.valueOf(d))?.let { Text(it, color = Dim) } } },
            trailingIcon = { TextButton(onClick = { onNext(to, "", true) }, enabled = valid && !busy) { Text(tr("Maks"), color = Sky) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        )
    }
    WarnBox(warn)
    DefiButton(tr("Periksa transaksi"), onClick = { onNext(to, amount, false) }, enabled = valid && amount.isNotBlank() && !busy, loading = busy)
}

/** Isi QR bisa "bitcoin:bc1q…?amount=…" atau "tron:T…"; ambil alamatnya saja. */
internal fun cleanQr(raw: String): String = raw.trim().substringAfter(':', raw.trim()).let { if (raw.contains(':')) it else raw.trim() }.substringBefore('?').trim()

@Composable
internal fun SimpleReviewPage(c: DefiController, p: Page.SimpleReview, busy: Boolean, onConfirm: () -> Unit) {
    val ch = c.chain
    val fmt: (Long) -> String = { if (ch.kind == ChainKind.BITCOIN) BtcWallet.format(it) else TronWallet.format(it) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Periksa dengan teliti"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(tr("Transaksi blockchain tidak bisa dibatalkan."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        KV(tr("Jaringan"), ch.name)
        KV(tr("Dari"), short(c.addressOf(ch).orEmpty(), 6, 6))
        KV(tr("Ke"), short(p.to, 8, 8))
        Spacer(Modifier.height(8.dp))
        KV(tr("Nominal"), "${fmt(p.amount)} ${ch.symbol}" + if (p.max) tr(" (semua saldo)") else "", bold = true)
        c.idrOf(ch, BigInteger.valueOf(p.amount))?.let { KV("", it) }
        KV(tr("Biaya jaringan"), p.feeNote ?: "${fmt(p.fee)} ${ch.symbol}")
        if (p.fee > 0) KV("Total", "${fmt(p.amount + p.fee)} ${ch.symbol}", bold = true)
        Text(tr("Ditandatangani di HP (secp256k1). Kunci tidak pernah dikirim ke server."), color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
    DefiButton(tr("Konfirmasi dengan sidik jari / PIN"), onClick = onConfirm, enabled = !busy, loading = busy)
}
