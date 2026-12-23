package com.example.moneymanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperBlurTest {
    @Test fun uniformImageStaysUniform() {
        val px = IntArray(40 * 30) { 0xFF336699.toInt() }
        val out = WallpaperBlur.blur(px, 40, 30, 4f)
        assertTrue(out.all { it == 0xFF336699.toInt() })
    }

    @Test fun hardEdgeIsSoftenedButKeepsEnds() {
        val w = 60; val h = 4
        val px = IntArray(w * h) { if (it % w < w / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val out = WallpaperBlur.blur(px, w, h, 3f)
        val mid = out[w / 2] and 255
        assertTrue("tepi tengah harus jadi abu, dapat $mid", mid in 60..200)
        assertEquals(0, out[0] and 255)
        assertEquals(255, out[w - 1] and 255)
    }

    @Test fun boxSizesMatchSigma() {
        // Tiga kotak berukuran ganjil dengan variansi total mendekati sigma^2
        for (sigma in listOf(1.5f, 4f, 9f)) {
            val b = WallpaperBlur.boxSizes(sigma)
            assertTrue(b.all { it % 2 == 1 })
            val variance = b.sumOf { ((it * it - 1) / 12.0) }
            assertTrue("sigma $sigma var $variance", kotlin.math.abs(kotlin.math.sqrt(variance) - sigma) < 1.0)
        }
    }

    @Test fun radiusToSigmaMatchesSkia() {
        assertEquals(0.5f + 30f * 0.57735f, WallpaperBlur.sigmaForRadius(30f), 0.001f)
    }
}
