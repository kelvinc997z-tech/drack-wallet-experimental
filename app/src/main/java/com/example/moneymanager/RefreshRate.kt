package com.example.moneymanager

import android.app.Activity
import android.os.Build
import android.view.Display

/**
 * Kecepatan refresh layar aplikasi (Pengaturan > Tampilan > Kecepatan layar):
 * - "max": mode layar dengan refresh tertinggi yang ditawarkan HP (90/120/144 Hz) pada resolusi yang sama,
 * - "adaptive": ikut sistem (refresh variabel bawaan HP),
 * - "60": dibatasi 60 Hz (lebih hemat baterai).
 * Memakai preferredDisplayModeId jendela (Android 6+) dan, di Android 15 ke atas, [android.view.Window.setFrameRatePowerSavingsBalanced]. HP 60 Hz tidak berubah apa pun.
 */
object RefreshRate {
    const val MAX = "max"
    const val ADAPTIVE = "adaptive"
    const val STANDARD = "60"
    val ALL = listOf(MAX, ADAPTIVE, STANDARD)
    /** Bawaan: Adaptif, ikut pengaturan HP. */
    const val DEFAULT = ADAPTIVE

    /** Satu mode layar: id, resolusi, dan refresh (Hz). */
    data class Mode(val id: Int, val width: Int, val height: Int, val hz: Float)

    /**
     * Id mode yang dipilih untuk [choice], hanya di antara mode beresolusi sama dengan [current]
     * (mengganti resolusi bisa membuat layar berkedip). 0 = biarkan sistem memilih.
     */
    fun pickModeId(modes: List<Mode>, current: Mode, choice: String): Int {
        val same = modes.filter { it.width == current.width && it.height == current.height }.ifEmpty { return 0 }
        return when (choice) {
            MAX -> same.maxByOrNull { it.hz }?.id ?: 0
            // Mode yang paling dekat ke 60 Hz tanpa di bawah 59 Hz
            STANDARD -> same.filter { it.hz >= 59f }.minByOrNull { kotlin.math.abs(it.hz - 60f) }?.id ?: 0
            else -> 0
        }
    }

    /** Hz tertinggi di resolusi sekarang, untuk keterangan di Pengaturan. */
    fun maxHz(activity: Activity): Int = runCatching {
        val d = display(activity) ?: return 60
        val cur = d.mode
        d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxOf { it.refreshRate }.toInt()
    }.getOrDefault(60)

    /** Terapkan ke [window]: jendela utama, dan tiap lembar bawah karena lembar punya jendela sendiri. */
    fun apply(activity: Activity, window: android.view.Window, choice: String) {
        runCatching {
            val d = display(activity) ?: return
            val cur = d.mode
            val modes = d.supportedModes.map { Mode(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) }
            val id = pickModeId(modes, Mode(cur.modeId, cur.physicalWidth, cur.physicalHeight, cur.refreshRate), choice)
            smooth(window, choice)
            val lp = window.attributes
            val hz = modes.firstOrNull { it.id == id }?.hz ?: 0f
            if (lp.preferredDisplayModeId == id && lp.preferredRefreshRate == hz) return
            lp.preferredDisplayModeId = id
            lp.preferredRefreshRate = hz
            window.attributes = lp
        }
    }

    /**
     * Android 15 ke atas boleh menurunkan laju layar per jendela untuk menghemat baterai: animasi yang jalan setelah jari
     * diangkat (bukaan tema, pil tab, lembar) turun ke 60 Hz walau layarnya 120 Hz. Hanya pilihan 60 Hz yang membolehkannya;
     * di Adaptif laju tetap diatur HP, tapi aplikasi tidak lagi minta diturunkan.
     */
    private fun smooth(window: android.view.Window, choice: String) {
        if (Build.VERSION.SDK_INT >= 35) window.isFrameRatePowerSavingsBalanced = maySlowDown(choice)
    }

    /** true bila HP boleh menurunkan laju saat animasi jalan tanpa sentuhan. */
    fun maySlowDown(choice: String): Boolean = choice == STANDARD

    @Suppress("DEPRECATION")
    private fun display(activity: Activity): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else activity.windowManager.defaultDisplay
}
