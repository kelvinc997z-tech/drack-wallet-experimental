package com.example.moneymanager

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Saklar Efek kaca: bawaan nyala, tersimpan, dan hanya berlaku di tema bawaan. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GlassFxPrefTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun reset() { AppPrefs.chooseGlassFx(true) }

    @Test fun defaultOnAndPersists() {
        AppPrefs.init(app)
        assertTrue("Efek kaca bawaan harus nyala", AppPrefs.glassFx)
        assertTrue(Fresh.GlassOn)
        AppPrefs.chooseGlassFx(false)
        assertFalse(Fresh.GlassOn)
        val saved = app.getSharedPreferences("drack_prefs", Context.MODE_PRIVATE).getBoolean("glass_fx", true)
        assertEquals(false, saved)
    }
}
