package com.example.moneymanager

import android.graphics.Bitmap
import androidx.compose.foundation.background
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Tangkapan lokal tema Liquid Aqua (kaca bening di atas pemandangan hijau-biru). Hanya untuk dicek mata. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w390dp-h844dp-xxhdpi")
class AquaShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun home() = shot("aqua-beranda") { s, vm ->
        Box(Modifier.fillMaxSize()) {
            HomeScreen(s = s, vm = vm, isDarkMode = false)
            Box(Modifier.align(Alignment.BottomCenter)) {
                LiquidGlassNav(currentTab = 0, onTabSelected = {}, menuOpen = false, onMenuClick = {}, backdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop(), solid = true)
            }
        }
    }

    @Test fun toggles() = shot("aqua-toggle") { _, _ ->
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Toggle Liquid Glass", fontSize = 22.sp, color = Ink)
            GlassCard(Modifier.fillMaxWidth()) {
                for ((label, on) in listOf("Tawarkan catat dari notifikasi" to true, "Sembunyikan saldo" to false, "Pengingat harian" to true)) {
                    var v by remember { mutableStateOf(on) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        AppSwitch(checked = v, onCheckedChange = { v = it })
                    }
                }
            }
        }
    }

    @Test fun welcome1() = shot("gate-welcome-1", glass = false) { _, _ -> WelcomeScreen(onGetStarted = {}, onSkip = {}, startPage = 0) }
    @Test fun welcome2() = shot("gate-welcome-2", glass = false) { _, _ -> WelcomeScreen(onGetStarted = {}, onSkip = {}, startPage = 1) }
    @Test fun signin() = shot("gate-signin", glass = false) { _, vm -> SignInScreen(vm = vm, onBack = {}, onSignUp = {}) }

    @Test fun picker() = shot("tema-picker", glass = false) { _, _ ->
        var c by remember { mutableStateOf(androidx.compose.ui.graphics.Color(0xFFA12B3C)) }
        Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White).padding(20.dp)) { ColorPicker(c) { c = it } }
    }

    @Test fun settingsThemes() = shot("tema-pengaturan", glass = false) { _, _ ->
        Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFF2F2F7)).padding(12.dp)) { PreferencesSection(onPickLanguage = {}) }
    }

    @Test fun navGlass() = shot("nav-glass", glass = false) { _, _ ->
        val bd = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().layerBackdrop(bd).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF9DB0D6), androidx.compose.ui.graphics.Color(0xFFE9E4DA), androidx.compose.ui.graphics.Color(0xFFD9A441), androidx.compose.ui.graphics.Color(0xFF8FA2CC))))) {
                Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Beranda", fontSize = 26.sp, color = androidx.compose.ui.graphics.Color(0xFF1B2433))
                    repeat(6) { i -> Box(Modifier.fillMaxWidth().height(96.dp).background(if (i % 2 == 0) androidx.compose.ui.graphics.Color(0xFFD9A441).copy(alpha = 0.55f) else androidx.compose.ui.graphics.Color(0xFF9DB4E8).copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(20.dp))) }
                }
            }
            var sel by remember { mutableStateOf(0) }
            // Pindah ke tab "Aset" (indeks 2) dari luar, seperti navigasi sungguhan; lensa harus ikut bergeser
            androidx.compose.runtime.LaunchedEffect(Unit) { sel = 3 }
            Box(Modifier.align(Alignment.BottomCenter)) { LiquidGlassNav(currentTab = sel, onTabSelected = { sel = it }, menuOpen = false, onMenuClick = {}, backdrop = bd) }
        }
    }

    private fun shot(file: String, glass: Boolean = true, body: @androidx.compose.runtime.Composable (UiState, MainViewModel) -> Unit) {
        ThemeState.init(app)
        ThemeState.setCustom(app, THEMES.first { it.id == "aqua" })
        try {
            val vm = MainViewModel(app)
            rule.setContent {
                val s by vm.state.collectAsState()
                CompositionLocalProvider(LocalIsDark provides false) {
                    MaterialTheme(colorScheme = lightColorScheme()) {
                        if (glass) GlassBackground { body(s, vm) } else body(s, vm)
                    }
                }
            }
            rule.waitForIdle()
            val v = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            var copied = -1
            android.view.PixelCopy.request(rule.activity.window, bmp, { copied = it }, android.os.Handler(android.os.Looper.getMainLooper()))
            var n = 0
            while (copied == -1 && n++ < 400) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(10) }
            println("PIXELCOPY result=$copied")
            val dir = File(System.getProperty("aqua.shots.dir") ?: "build/aqua-shots").apply { mkdirs() }
            File(dir, "$file.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { ThemeState.setMode(app, "dark") }
    }
}
