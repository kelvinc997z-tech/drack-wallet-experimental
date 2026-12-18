package com.example.moneymanager

import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Mode ringan: HP lemah dikenali otomatis, pilihan pengguna menang, dan pilihan baru tersimpan. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerfTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val gb = 1024L * 1024 * 1024

    @Test fun weakDeviceDetection() {
        assertFalse(Perf.isWeak(34, lowRam = false, totalMem = 8 * gb, cores = 8))
        assertTrue(Perf.isWeak(Build.VERSION_CODES.R, lowRam = false, totalMem = 8 * gb, cores = 8)) // Android 11: blur tidak didukung
        assertTrue(Perf.isWeak(34, lowRam = true, totalMem = 8 * gb, cores = 8))
        assertTrue(Perf.isWeak(34, lowRam = false, totalMem = 2 * gb, cores = 8))
        assertTrue(Perf.isWeak(34, lowRam = false, totalMem = 6 * gb, cores = 4))
        assertFalse(Perf.isWeak(34, lowRam = false, totalMem = 0, cores = 8)) // tidak diketahui: anggap kuat
    }

    @Test fun userChoiceWinsAndPersists() {
        AppPrefs.forgetForTest(); AppPrefs.init(app)
        AppPrefs.choosePerfMode("on"); assertTrue(Perf.lite)
        AppPrefs.choosePerfMode("off"); assertFalse(Perf.lite)
        AppPrefs.choosePerfMode("auto"); assertEquals(Perf.weakDevice, Perf.lite)
        AppPrefs.choosePerfMode("on")
        AppPrefs.forgetForTest(); AppPrefs.init(app)
        assertEquals("on", AppPrefs.perfMode)
    }

    @Test fun prefsPersistAcrossRestart() {
        AppPrefs.forgetForTest(); AppPrefs.init(app)
        AppPrefs.chooseIconStyle("color"); AppPrefs.chooseShowStreak(false)
        AppPrefs.forgetForTest(); AppPrefs.init(app)
        assertEquals("color", AppPrefs.iconStyle)
        assertEquals(false, AppPrefs.showStreak)
    }

    /** Semua ikon di menu pengaturan punya ikon garis (bukan emoji). */
    @Test fun settingsIconsAreVectors() {
        listOf("🎨", "🏠", "🌐", "🌙", "💧", "🧩", "💎", "📱", "✨", "🔥", "📈", "🎤", "💵", "🔔", "🏷️", "🔒", "🔓", "☁", "⭐",
            "ℹ️", "🤝", "❤", "🔢", "🗑", "🔑", "💾", "📄", "🛡️", "👛").filter { appIconFor(it) == null }.let {
            assertTrue("ikon tanpa vektor: $it", it.isEmpty())
        }
    }

    @After fun reset() {
        AppPrefs.choosePerfMode("auto"); AppPrefs.chooseIconStyle("line"); AppPrefs.chooseShowStreak(true)
    }
}
