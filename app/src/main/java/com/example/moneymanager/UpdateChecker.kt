package com.example.moneymanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Rilis terbaru dari https://dl.drack.site/latest.json (ditulis oleh workflow release-apk). */
data class LatestRelease(val version: String, val versionCode: Int, val url: String, val sha256: String, val size: Long)

private const val LATEST_URL = "https://dl.drack.site/latest.json"
private const val PREFS = "drack_update"

/** null bila gagal/tidak valid; URL unduhan wajib dari dl.drack.site agar JSON palsu tak bisa mengarahkan ke host lain. */
private suspend fun fetchLatest(): LatestRelease? = withContext(Dispatchers.IO) {
    runCatching {
        val conn = java.net.URL(LATEST_URL).openConnection() as java.net.HttpURLConnection
        try {
            conn.connectTimeout = 8_000; conn.readTimeout = 8_000
            if (conn.responseCode !in 200..299) return@runCatching null
            val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val url = j.getString("url")
            if (!url.startsWith("https://dl.drack.site/")) return@runCatching null
            LatestRelease(j.getString("version"), j.getInt("versionCode"), url, j.getString("sha256").lowercase(), j.optLong("size"))
        } finally { conn.disconnect() }
    }.getOrNull()
}

/** Unduh APK ke penyimpanan privat dan cocokkan sha256 dengan latest.json; file dihapus bila tidak cocok. */
private suspend fun downloadApk(context: Context, r: LatestRelease, onProgress: (Int) -> Unit): java.io.File = withContext(Dispatchers.IO) {
    val dir = java.io.File(context.filesDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
    val out = java.io.File(dir, "drack-wallet.apk")
    val md = java.security.MessageDigest.getInstance("SHA-256")
    val conn = java.net.URL(r.url).openConnection() as java.net.HttpURLConnection
    try {
        conn.connectTimeout = 10_000; conn.readTimeout = 20_000
        check(conn.responseCode in 200..299) { "HTTP ${conn.responseCode}" }
        val total = conn.contentLengthLong
        var done = 0L
        conn.inputStream.use { input -> out.outputStream().use { os ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf); if (n < 0) break
                os.write(buf, 0, n); md.update(buf, 0, n); done += n
                if (total > 0) onProgress((done * 100 / total).toInt())
            }
        } }
    } finally { conn.disconnect() }
    val hex = md.digest().joinToString("") { "%02x".format(it) }
    if (hex != r.sha256) { out.delete(); throw IllegalStateException(tr("File unduhan tidak cocok. Coba lagi nanti.")) }
    if (!signedByUs(context, out, r.versionCode)) { out.delete(); throw IllegalStateException(tr("Tanda tangan file pembaruan tidak sah. Pembaruan dibatalkan.")) }
    out
}

/** sha256 sertifikat penandatangan rilis DRACK; sengaja tertanam di aplikasi, bukan dari latest.json, agar server yang bocor tak bisa menggantinya. */
private const val RELEASE_CERT_SHA256 = "7fa5fd2bf5aa753010d4ba777efe82903e8d5ecf7bf576e53cd474dddf859b64"

/** APK harus berpaket sama, versionCode sesuai latest.json, dan hanya ditandatangani sertifikat rilis di atas. */
@Suppress("DEPRECATION")
private fun signedByUs(context: Context, apk: java.io.File, versionCode: Int): Boolean {
    val pm = context.packageManager
    val flags = if (android.os.Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES else android.content.pm.PackageManager.GET_SIGNATURES
    val info = pm.getPackageArchiveInfo(apk.path, flags) ?: return false
    if (info.packageName != context.packageName || info.versionCode != versionCode) return false
    val sigs = (if (android.os.Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures) ?: return false
    if (sigs.isEmpty()) return false
    return sigs.all { sig -> java.security.MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } == RELEASE_CERT_SHA256 }
}

/** Buka pemasang Android; bila izin "pasang dari sumber ini" belum ada, buka pengaturannya dulu. */
private fun installApk(context: Context, apk: java.io.File): Boolean {
    // canRequestPackageInstalls baru ada di API 26; di API 24-25 izin ini tidak ada dan pemasang langsung terbuka
    if (android.os.Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return false
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
}

private fun mb(bytes: Long) = "%.1f MB".format(bytes / 1_048_576.0)

/** Dialog pembaruan bergaya aplikasi: info versi, bilah progres beranimasi saat mengunduh, lalu pemasang Android. Kunci tanda tangan harus sama. */
@Composable
fun UpdatePrompt() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var latest by remember { mutableStateOf<LatestRelease?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }   // null = belum mengunduh
    var error by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf<java.io.File?>(null) }
    if (!BuildConfig.SELF_UPDATE) return
    LaunchedEffect(Unit) {
        val r = fetchLatest() ?: return@LaunchedEffect
        val skipped = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("skip", 0)
        if (r.versionCode > BuildConfig.VERSION_CODE && r.versionCode != skipped) latest = r
    }
    val r = latest ?: return
    val busy = progress != null && ready == null && error == null
    val shown by animateFloatAsState((progress ?: 0) / 100f, tween(300), label = "update-progress")
    fun start() {
        progress = 0; error = null
        scope.launch {
            try { ready = downloadApk(context, r) { progress = it }; installApk(context, ready!!) }
            catch (e: Exception) { error = e.message ?: tr("Unduhan gagal."); progress = null }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) latest = null },
        containerColor = DialogSurface,
        title = { Text(tr("Versi baru tersedia"), color = Ink, fontSize = AppType.dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DRACK Wallet ${r.version}", color = Sky, fontSize = AppType.body, fontWeight = FontWeight.Bold)
                    if (r.size > 0) Text(mb(r.size), color = Dim, fontSize = AppType.caption)
                }
                when {
                    busy || ready != null -> {
                        LinearProgressIndicator(
                            progress = { if (ready != null) 1f else shown },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = Sky, trackColor = appTrackColor(), drawStopIndicator = {}
                        )
                        Text(
                            if (ready != null) tr("Unduhan selesai. Tekan Pasang dan setujui di layar Android. Bila diminta izin, aktifkan lalu kembali ke sini.")
                            else if (r.size > 0) tr("Mengunduh… {0}% ({1} dari {2})", progress ?: 0, mb(r.size * (progress ?: 0) / 100), mb(r.size))
                            else tr("Mengunduh… {0}%", progress ?: 0),
                            color = Dim, fontSize = AppType.label
                        )
                    }
                    error != null -> Text(error!!, color = appExpenseColor(), fontSize = AppType.label)
                    else -> Text(tr("Data Anda tetap aman saat memperbarui."), color = Dim, fontSize = AppType.label)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy, shape = AppButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = ButtonFill, contentColor = OnButton),
                onClick = { if (ready != null) installApk(context, ready!!) else start() }
            ) { Text(if (ready != null) tr("Pasang") else if (error != null) tr("Coba lagi") else if (busy) tr("Mengunduh…") else tr("Unduh"), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("skip", r.versionCode).apply()
                latest = null
            }) { Text(tr("Lewati versi ini"), color = Dim) }
        }
    )
}
