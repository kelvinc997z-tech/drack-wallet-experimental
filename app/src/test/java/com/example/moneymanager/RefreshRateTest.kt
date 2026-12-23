package com.example.moneymanager

import com.example.moneymanager.RefreshRate.Mode
import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshRateTest {
    private val cur = Mode(1, 1080, 2400, 60f)
    private val modes = listOf(cur, Mode(2, 1080, 2400, 90f), Mode(3, 1080, 2400, 120f), Mode(4, 1440, 3200, 144f), Mode(5, 1080, 2400, 30f))

    @Test fun defaultIsAdaptive() = assertEquals(RefreshRate.ADAPTIVE, RefreshRate.DEFAULT)
    @Test fun maxPicksHighestAtSameResolution() = assertEquals(3, RefreshRate.pickModeId(modes, cur, RefreshRate.MAX))
    @Test fun standardPicks60() = assertEquals(1, RefreshRate.pickModeId(modes, Mode(3, 1080, 2400, 120f), RefreshRate.STANDARD))
    @Test fun adaptiveLeavesItToSystem() = assertEquals(0, RefreshRate.pickModeId(modes, cur, RefreshRate.ADAPTIVE))
    /** Android 15+: animasi tanpa sentuhan tidak boleh turun ke 60 Hz, kecuali pengguna memilih 60 Hz. */
    @Test fun onlySixtyLetsTheSystemSlowDown() = assertEquals(listOf(RefreshRate.STANDARD), RefreshRate.ALL.filter { RefreshRate.maySlowDown(it) })
    @Test fun sixtyHzPhoneUnchanged() {
        val only = listOf(cur)
        assertEquals(1, RefreshRate.pickModeId(only, cur, RefreshRate.MAX))
        assertEquals(1, RefreshRate.pickModeId(only, cur, RefreshRate.STANDARD))
    }
    @Test fun noMatchingResolutionMeansSystem() = assertEquals(0, RefreshRate.pickModeId(listOf(Mode(9, 720, 1600, 90f)), cur, RefreshRate.MAX))
}
