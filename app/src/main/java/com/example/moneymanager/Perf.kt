package com.example.moneymanager

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Mode ringan untuk HP yang lemah. Saat aktif:
 * - blur bilah navigasi bawah dimatikan (bilah jadi kaca pekat tembus pandang, tanpa merekam layar tiap frame),
 * - kartu kaca memakai isian tembus pandang biasa (tanpa efek blur/lensa per kartu).
 * Tata letak, warna, dan huruf tetap sama.
 *
 * "auto" menyalakannya di Android 11 ke bawah (tidak ada blur), HP RAM kecil, atau prosesor 4 inti ke bawah.
 */
object Perf {
    /** Hasil deteksi perangkat (bukan pilihan pengguna). */
    var weakDevice by mutableStateOf(false); private set

    /** Mode ringan yang berlaku sekarang, gabungan deteksi dan pilihan di Pengaturan > Tema > Efek kaca. */
    val lite: Boolean get() = when (AppPrefs.perfMode) { "on" -> true; "off" -> false; else -> weakDevice }

    /** Mode hemat baterai sistem sedang menyala (dipantau selama aplikasi hidup). */
    var powerSave by mutableStateOf(false); private set
    private var watching = false

    fun init(ctx: Context) {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        powerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
        if (!watching && pm != null) runCatching {
            ctx.applicationContext.registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context?, i: android.content.Intent?) { powerSave = runCatching { pm.isPowerSaveMode }.getOrDefault(false) }
            }, android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            watching = true
        }
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mem = ActivityManager.MemoryInfo().also { runCatching { am?.getMemoryInfo(it) } }
        weakDevice = isWeak(Build.VERSION.SDK_INT, am?.isLowRamDevice == true, mem.totalMem, Runtime.getRuntime().availableProcessors())
    }

    /** Hanya untuk tes: lupakan hasil deteksi supaya tes lain tidak memakai mode mesin tes. */
    internal fun forgetForTest() { weakDevice = false; powerSave = false }

    /** Aturan deteksi, dipisah supaya bisa diuji. RAM di bawah 3 GB atau 4 inti ke bawah dianggap lemah. */
    internal fun isWeak(sdk: Int, lowRam: Boolean, totalMem: Long, cores: Int): Boolean =
        sdk < Build.VERSION_CODES.S || lowRam || (totalMem in 1 until 3L * 1024 * 1024 * 1024) || cores in 1..4
}
