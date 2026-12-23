package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.moneymanager.CrashReportScreen
import com.example.moneymanager.CrashReporter
import com.example.moneymanager.DrackWalletApp
import com.example.moneymanager.SafeMode
import com.example.moneymanager.ThemeState
import com.example.moneymanager.WalletProfile

/**
 * Activity peluncur (terdaftar di AndroidManifest sebagai `.MainActivity`).
 *
 * Sebelumnya activity ini memanggil `AppRoot()` dengan skema warna gelap yang di-hardcode
 * dan `onToggleTheme = {}`, sehingga toggle Siang/Malam tidak berpengaruh dan preferensi tema
 * tidak pernah dimuat. Sekarang memakai [DrackWalletApp] yang membaca [ThemeState].
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Catat crash apa pun agar bisa dilaporkan dari dalam aplikasi pada pembukaan berikutnya
        CrashReporter.install(this)
        val pendingCrash = CrashReporter.pendingReport(this)
        SafeMode.enabled = CrashReporter.shouldUseSafeMode(this)

        // Tombol cepat dari widget layar utama (Pemasukan / Pengeluaran)
        if (savedInstanceState == null) {
            com.example.moneymanager.DrackWidget.handleIntent(intent)
            com.example.moneymanager.NotifOffer.handleIntent(this, intent)
            // Tautan undangan Ruang Pasangan (drack.site/join?code=...)
            com.example.moneymanager.CoupleInviteLink.handle(intent)
        }
        enableEdgeToEdge()

        // Sembunyikan saldo dari layar "aplikasi terbaru" bila kunci biometrik / PIN aktif
        if (com.example.security.BiometricAuthManager.isBiometricLockEnabled(this) || com.example.security.AppPinManager.isSet(this)) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }

        // Muat preferensi Light/Dark sebelum frame pertama agar tidak berkedip
        ThemeState.init(this)
        WalletProfile.init(this)
        // HP lemah (RAM kecil, Android 11 ke bawah, 4 inti): efek kaca dibuat ringan otomatis
        com.example.moneymanager.Perf.init(this)
        // Pekerjaan berkala sesuai saklar di Pengaturan: cadangan otomatis dan pengingat streak pukul 19.30
        com.example.moneymanager.CloudBackupWorker.sync(applicationContext, com.example.moneymanager.CloudBackup.autoEnabled(applicationContext))
        com.example.moneymanager.StreakReminder.init(applicationContext)

        setContent {
            // Pengaturan > Tampilan > Kecepatan layar, diterapkan ulang saat diganti
            val refresh = com.example.moneymanager.AppPrefs.refreshRate
            LaunchedEffect(refresh) { com.example.moneymanager.RefreshRate.apply(this@MainActivity, window, refresh) }
            var crashReport by remember { mutableStateOf(pendingCrash) }
            val report = crashReport
            if (report != null) {
                CrashReportScreen(
                    report = report,
                    onContinue = {
                        CrashReporter.clearReport(this)
                        crashReport = null
                    }
                )
            } else {
                DrackWalletApp()
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.example.moneymanager.DrackWidget.handleIntent(intent)
        com.example.moneymanager.NotifOffer.handleIntent(this, intent)
        com.example.moneymanager.CoupleInviteLink.handle(intent)
    }
}
