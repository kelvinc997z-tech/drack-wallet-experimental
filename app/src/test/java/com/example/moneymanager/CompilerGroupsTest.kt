package com.example.moneymanager

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Composable private fun composedColor(): Color = if (LocalIsDark.current) Color.Red else Color.Blue
@Composable private fun Child(name: String, gone: MutableList<String>, value: Any?) { DisposableEffect(Unit) { onDispose { gone += name + value.toString().take(0) } } }

/**
 * Optimasi OptimizeNonSkippingGroups di kompiler Compose 2.2.10 salah menandai "if" bersarang yang memanggil composable:
 * semua yang ada setelahnya dibuang dan dibangun ulang saat syaratnya berubah (keyboard Catat menutup sendiri, layar dan
 * animasi dibangun ulang saat ganti tema). Optimasinya dimatikan di app/build.gradle.kts; tes ini menjaganya tetap mati.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompilerGroupsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun nestedConditionsKeepTheirSiblings() {
        val gone = ArrayList<String>()
        var a by mutableStateOf(false); var b by mutableStateOf(false)
        rule.setContent {
            Column { val v = if (a) (if (b) composedColor() else Color.Green) else Color.Gray; Child("nilai", gone, v) }
            Column { Child("argumen", gone, if (a) (if (b) composedColor() else Color.Green) else Color.Gray); Child("setelah argumen", gone, null) }
            Column { val v = if (a) (if (b) composedColor() else composedColor()) else Color.Gray; Child("dua cabang", gone, v) }
        }
        rule.waitForIdle(); a = true; rule.waitForIdle(); b = true; rule.waitForIdle(); a = false; rule.waitForIdle()
        assertEquals(emptyList<String>(), gone)
    }
}
