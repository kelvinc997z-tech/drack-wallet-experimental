package com.example.moneymanager

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pilihan warna Material You: ada di Android 12+, jatuh ke Netral di Android lama. */
@RunWith(RobolectricTestRunner::class)
class MaterialYouPrefTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @After fun reset() { AppPrefs.choosePalette("netral") }

    @Config(sdk = [36])
    @Test fun offeredAndActiveOnAndroid12Plus() {
        AppPrefs.init(app)
        FreshSchemes.loadDynamic(app)
        assertTrue(FreshSchemes.choices.any { it.first == FreshSchemes.YOU_ID })
        assertNotNull(FreshSchemes.you)
        AppPrefs.choosePalette(FreshSchemes.YOU_ID)
        assertEquals(FreshSchemes.YOU_ID, FreshSchemes.active.id)
    }

    /** Kelvin: mengetuk Material You langsung balik ke Netral. Penyebab: warna wallpaper hanya dimuat oleh Activity yang tidak dipakai. */
    @Config(sdk = [36])
    @Test fun staysSelectedWhenAppStartsNormally() {
        AppPrefs.forgetForTest(); AppPrefs.init(app)
        FreshSchemes.forgetDynamicForTest()
        ThemeState.init(app) // yang dipanggil Activity peluncur com.example.MainActivity
        AppPrefs.choosePalette(FreshSchemes.YOU_ID)
        assertEquals(FreshSchemes.YOU_ID, FreshSchemes.active.id)
        assertEquals(FreshSchemes.YOU_ID, app.getSharedPreferences("drack_prefs", android.content.Context.MODE_PRIVATE).getString("palette", null))
        // Buka ulang aplikasi: pilihan tetap Material You
        FreshSchemes.forgetDynamicForTest()
        AppPrefs.forgetForTest(); AppPrefs.init(app)
        ThemeState.init(app)
        assertEquals(FreshSchemes.YOU_ID, FreshSchemes.active.id)
        AppPrefs.choosePalette("netral")
    }

    /** Activity peluncur harus memanggil ThemeState.init, yang memuat warna Material You. */
    @Test fun launcherActivityLoadsThemeState() {
        val src = java.io.File("src/main/java/com/example/MainActivity.kt").readText()
        assertTrue(src.contains("ThemeState.init(this)"))
    }

    @Config(sdk = [30])
    @Test fun hiddenAndFallsBackBelowAndroid12() {
        AppPrefs.init(app)
        FreshSchemes.loadDynamic(app)
        assertFalse(FreshSchemes.choices.any { it.first == FreshSchemes.YOU_ID })
        assertNull(FreshSchemes.you)
        AppPrefs.choosePalette(FreshSchemes.YOU_ID)
        assertEquals("netral", FreshSchemes.active.id)
    }
}
