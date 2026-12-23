package com.example.moneymanager.defi


import com.example.moneymanager.NavInk
import com.example.moneymanager.tr
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.moneymanager.Hairline
import com.example.moneymanager.Ink
import com.example.moneymanager.Mint
import com.example.moneymanager.Sky
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/** Pemindai QR kamera (zxing-android-embedded). Hasil null bila dibatalkan. */
@Composable
internal fun rememberQrScanner(onResult: (String?) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ScanContract()) { r -> onResult(r.contents) }
    return { prompt ->
        launcher.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(prompt)
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        )
    }
}

// --------------------------------------------------------------------------------- XRP: kirim

@Composable
internal fun XrpSendPage(c: DefiController, busy: Boolean, onNext: (to: String, amount: String, tag: String, max: Boolean) -> Unit) {
    val context = LocalContext.current
    val ch = c.chain
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }
    val scan = rememberQrScanner { raw -> raw?.let { to = parseXrpQr(it) } }
    val err = if (to.isBlank()) null else XrplWallet.checkAddress(to)
    val valid = to.isNotBlank() && err == null
    val tagValid = tag.isEmpty() || (tag.toLongOrNull()?.let { it in 0..4_294_967_295L } == true)
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChainLogo(ch, 30.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(tr("Jaringan: {0}", ch.name), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(tr("Saldo: {0} XRP", c.balances[ch.id]?.let { c.formatAmount(ch, it, 6) } ?: "-"), color = Dim, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = to, onValueChange = { to = it.trim() }, label = { Text(tr("Alamat XRP tujuan (r…)")) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), isError = err != null,
            supportingText = { when { err != null -> Text(err, color = NavInk.legible(Coral)); valid && to == c.xrpAddress -> Text(tr("Ini alamat Anda sendiri."), color = NavInk.legible(Amber)); valid -> Text(tr("Format alamat valid ✓"), color = NavInk.legible(Mint)) } },
            trailingIcon = {
                Row {
                    TextButton(onClick = { scan(tr("Arahkan kamera ke QR alamat XRP")) }) { Text(tr("Pindai"), color = Sky) }
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.let { to = parseXrpQr(it) }
                    }) { Text(tr("Tempel"), color = Sky) }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = tag, onValueChange = { v -> tag = v.filter { it.isDigit() }.take(10) },
            label = { Text(tr("Destination Tag (opsional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(), isError = !tagValid,
            supportingText = { Text(if (tagValid) tr("Wajib diisi bila mengirim ke bursa/exchange.") else tr("Tag maksimal 4294967295."), color = if (tagValid) Dim else Coral) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = amount, onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' }.take(24) },
            label = { Text(tr("Nominal (XRP)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            supportingText = { XrplWallet.parseAmount(amount)?.let { d -> c.idrOf(ch, BigInteger.valueOf(d))?.let { Text(it, color = Dim) } } },
            trailingIcon = { TextButton(onClick = { onNext(to, "", tag, true) }, enabled = valid && tagValid && !busy) { Text(tr("Maks"), color = Sky) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            colors = fieldColors(), shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = com.example.moneymanager.dotTextFamily() ?: com.example.moneymanager.TextFamily, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        )
    }
    WarnBox(tr("Mulai dengan nominal kecil. Akun XRP wajib menyisakan cadangan minimum (saat ini 1 XRP) dan alamat baru harus menerima minimal sebesar cadangan itu."))
    DefiButton(tr("Periksa transaksi"), onClick = { onNext(to, amount, tag, false) }, enabled = valid && tagValid && amount.isNotBlank() && !busy, loading = busy)
}

/** Isi QR alamat XRP bisa berupa "r…" polos atau URI "ripple:r…?dt=123"; ambil alamatnya saja. */
internal fun parseXrpQr(raw: String): String {
    val s = raw.trim().removePrefix("ripple:").removePrefix("xrpl:")
    return s.substringBefore('?').trim()
}

@Composable
internal fun XrpReviewPage(c: DefiController, p: Page.XrpReview, busy: Boolean, onConfirm: () -> Unit) {
    val ch = c.chain
    GlassCard(Modifier.fillMaxWidth()) {
        Text(tr("Periksa dengan teliti"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(tr("Transaksi blockchain tidak bisa dibatalkan."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        KV(tr("Jaringan"), ch.name)
        KV(tr("Dari"), short(c.xrpAddress.orEmpty(), 6, 6))
        KV(tr("Ke"), short(p.to, 8, 8))
        p.tag?.let { KV(tr("Destination Tag"), it.toString()) }
        Spacer(Modifier.height(8.dp))
        KV(tr("Nominal"), "${XrplWallet.format(p.drops)} XRP" + if (p.max) tr(" (semua kecuali cadangan)") else "", bold = true)
        c.idrOf(ch, BigInteger.valueOf(p.drops))?.let { KV("", it) }
        KV(tr("Biaya jaringan"), "${XrplWallet.format(p.fee)} XRP")
        KV("Total", "${XrplWallet.format(p.drops + p.fee)} XRP", bold = true)
        Text(tr("Ditandatangani di HP (secp256k1). Kunci tidak pernah dikirim ke server."), color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
    DefiButton(tr("Konfirmasi dengan sidik jari / PIN"), onClick = onConfirm, enabled = !busy, loading = busy)
}

// --------------------------------------------------------------------------------- QRIS: pindai & baca

@Composable
internal fun QrisPage(c: DefiController, info: Qris.Info, onScanAgain: () -> Unit) {
    var amountText by remember(info) { mutableStateOf(info.amount?.toString() ?: "") }
    val rupiah = info.amount ?: amountText.filter { it.isDigit() }.take(12).toLongOrNull()
    val xrpPrice = c.prices["ripple"]
    GlassCard(Modifier.fillMaxWidth()) {
        Text(info.merchantName, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(listOfNotNull(info.city, info.postalCode).joinToString(" · ").ifBlank { "QRIS" }, color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        info.nmid?.let { KV(tr("NMID"), it) }
        KV(tr("Jenis QRIS"), if (info.dynamic) tr("Dinamis (nominal dari merchant)") else tr("Statis (nominal diisi pembeli)"))
        info.tipNote?.let { KV(tr("Tip / biaya"), it) }
        KV(tr("Checksum"), if (info.crcValid) "Valid" else tr("Tidak cocok: kode mungkin rusak atau diubah"))
        if (!info.crcValid) Text(tr("Jangan bayar memakai kode ini. Minta merchant menampilkan ulang QRIS-nya."), color = NavInk.legible(Coral), fontSize = 12.sp)
    }
    GlassCard(Modifier.fillMaxWidth()) {
        if (info.amount != null) {
            KV(tr("Nominal"), formatRupiah(info.amount), bold = true)
        } else {
            OutlinedTextField(
                value = amountText, onValueChange = { v -> amountText = v.filter { it.isDigit() }.take(12) },
                label = { Text(tr("Nominal (Rp)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                colors = fieldColors(), shape = RoundedCornerShape(14.dp)
            )
        }
        if (rupiah != null && rupiah > 0) {
            val est = xrpPrice?.takeIf { it > 0 }?.let { BigDecimal.valueOf(rupiah).divide(BigDecimal.valueOf(it), 6, RoundingMode.UP) }
            KV(tr("Perkiraan dalam XRP"), est?.let { "≈ ${it.stripTrailingZeros().toPlainString()} XRP" } ?: tr("Harga XRP belum termuat"))
            Text(tr("Kurs dari CoinGecko, hanya perkiraan."), color = Dim, fontSize = 11.sp)
        }
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hairline.copy(alpha = 0.06f)).padding(12.dp)
    ) {
        Text(
            tr("Bayar QRIS dengan XRP belum tersedia. QRIS hanya bisa dibayar lewat Penyedia Jasa Pembayaran berizin Bank Indonesia, ") +
                tr("jadi butuh mitra yang menukar XRP ke Rupiah. Untuk sekarang, bayar QRIS ini dengan aplikasi bank atau e-wallet Anda."),
            color = Dim, fontSize = 12.sp, lineHeight = 17.sp
        )
    }
    // TODO: sambungkan ke API mitra PJP berizin (XRP → Rupiah → QRIS) bila kerja sama sudah ada
    DefiButton(tr("Bayar dengan XRP (segera hadir)"), onClick = {}, enabled = false)
    DefiButton(tr("Pindai QRIS lain"), onClick = onScanAgain, primary = false)
}

private fun formatRupiah(v: Long): String = "Rp " + java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("id-ID")).format(v)
