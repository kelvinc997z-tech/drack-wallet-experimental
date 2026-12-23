package com.example.moneymanager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Mode aman: efek berat yang baru (blur Haze, sensor kemiringan, miring saat disentuh)
 * dimatikan. Aktif otomatis setelah aplikasi crash, sampai aplikasi di-update/dipasang ulang.
 */
object SafeMode {
    var enabled by mutableStateOf(false)
}

/**
 * Pencatat crash sederhana tanpa layanan pihak ketiga.
 * Saat terjadi crash, detail error disimpan ke berkas lokal; pada pembukaan berikutnya aplikasi
 * menampilkan laporan itu (bisa disalin/dibagikan) dan menyalakan [SafeMode].
 */
object CrashReporter {
    private const val FILE = "last_crash.txt"
    private const val PREFS = "drackwallet_safemode"
    private const val KEY_INSTALL = "safe_mode_install_time"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }

    /** Laporan crash terakhir yang belum dibaca, atau null. */
    fun pendingReport(context: Context): String? = try {
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()
    } catch (_: Throwable) {
        null
    }

    fun clearReport(context: Context) {
        try { File(context.filesDir, FILE).delete() } catch (_: Throwable) {}
    }

    /** Mode aman tetap aktif sampai aplikasi di-update (waktu pemasangan berubah). */
    fun shouldUseSafeMode(context: Context): Boolean {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_INSTALL, -1L)
        return stored != -1L && stored == installTime(context)
    }

    fun disableSafeMode(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_INSTALL).apply()
        SafeMode.enabled = false
    }

    private fun installTime(context: Context): Long = try {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    } catch (_: Throwable) {
        0L
    }

    private class Handler(
        private val app: Context,
        private val previous: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, error: Throwable) {
            try {
                File(app.filesDir, FILE).writeText(buildReport(app, thread, error))
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putLong(KEY_INSTALL, installTime(app)).commit()
            } catch (_: Throwable) {
                // Jangan sampai pencatat crash ikut membuat crash baru.
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    /** Laporan crash disalin/dibagikan: sembunyikan string panjang (alamat, kunci, token), heksa 0x..., dan email. */
    internal fun redact(s: String): String = s
        .replace(Regex("[A-Za-z0-9+/_=-]{32,}"), "[disamarkan]")
        .replace(Regex("0x[0-9a-fA-F]{8,}"), "0x[disamarkan]")
        .replace(Regex("[\\w.+-]+@[\\w-]+\\.[\\w.-]+"), "[email]")

    private fun buildReport(context: Context, thread: Thread, error: Throwable): String {
        val version = try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            "${pi.versionName}"
        } catch (_: Throwable) { "?" }
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return buildString {
            appendLine(tr("DRACK Wallet crash report"))
            appendLine(tr("Waktu   : {0}", time))
            appendLine(tr("Versi   : {0}", version))
            appendLine(tr("Perangkat: {0} {1} (Android {2}, API {3})", Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT))
            appendLine(tr("Thread  : {0}", thread.name))
            appendLine()
            append(redact(Log.getStackTraceString(error).take(12_000)))
        }
    }
}

/**
 * Layar yang muncul setelah aplikasi crash: menampilkan laporan error agar bisa dikirim
 * ke pengembang, lalu melanjutkan ke aplikasi dalam mode aman.
 */
@Composable
fun CrashReportScreen(report: String, onContinue: () -> Unit) {
    val context = LocalContext.current
    var copied by androidx.compose.runtime.remember { mutableStateOf(false) }
    val firstLine = report.lineSequence().firstOrNull { it.contains("Exception") || it.contains("Error") }?.trim()

    MaterialTheme(colorScheme = darkColorScheme()) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(tr("Aplikasi tertutup tiba-tiba"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                tr("Mohon salin atau bagikan laporan di bawah ke pengembang. Sementara itu aplikasi berjalan dalam ") +
                    tr("mode aman (efek blur dan sensor kemiringan dimatikan) sampai aplikasi di-update."),
                color = Color(0xFF9AA3B2), fontSize = 13.sp
            )
            if (firstLine != null) {
                Text(firstLine, color = Color(0xFFFF9B9B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A1F1C))
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(report, color = Color(0xFFE5E7EB), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText(tr("DRACK Wallet crash"), report))
                        copied = true
                    },
                    modifier = Modifier.weight(1f).testTag("btn_copy_crash")
                ) { Text(if (copied) tr("Tersalin ✓") else tr("Salin laporan")) }
                OutlinedButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, tr("DRACK Wallet crash report"))
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        context.startActivity(Intent.createChooser(send, tr("Bagikan laporan crash")))
                    },
                    modifier = Modifier.weight(1f).testTag("btn_share_crash")
                ) { Text(tr("Bagikan")) }
            }
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_continue_safe_mode"),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E9BEA), contentColor = Color.White)
            ) { Text(tr("Lanjut ke aplikasi (mode aman)"), fontWeight = FontWeight.Bold) }
        }
    }
}
