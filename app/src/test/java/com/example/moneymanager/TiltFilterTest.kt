package com.example.moneymanager

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TiltFilterTest {
    @Test fun stillPhoneStopsSendingUpdates() {
        val f = TiltFilter()
        f.update(0f, 0f) // posisi awal saat layar dibuka
        var sent = 0
        // HP dimiringkan lalu diam: nilai bergerak dulu, lalu berhenti dikirim
        repeat(20) { if (f.update(0.2f, 0.1f) != null) sent++ }
        assertTrue("harus ada update saat bergerak", sent > 0)
        var tail = 0
        // patokan mengikuti posisi baru → kartu kembali datar, lalu sepenuhnya diam
        repeat(3000) { if (f.update(0.2f, 0.1f) != null) tail++ }
        var afterSettle = 0
        repeat(300) { if (f.update(0.2f, 0.1f) != null) afterSettle++ }
        assertEquals(0, afterSettle)
        assertTrue(tail < 3000)
    }

    @Test fun settlesExactlyFlat() {
        val f = TiltFilter()
        var last: Offset? = null
        f.update(0f, 0f)
        repeat(10) { f.update(0.3f, 0f)?.let { last = it } }
        assertNotNull(last)
        repeat(4000) { f.update(0.3f, 0f)?.let { last = it } }
        assertEquals(Offset.Zero, last)
    }

    @Test fun tinyJitterIsIgnored() {
        val f = TiltFilter()
        f.update(0f, 0f)
        var sent = 0
        repeat(500) { i -> if (f.update(if (i % 2 == 0) 0.001f else -0.001f, 0f) != null) sent++ }
        assertEquals(0, sent)
    }
}
