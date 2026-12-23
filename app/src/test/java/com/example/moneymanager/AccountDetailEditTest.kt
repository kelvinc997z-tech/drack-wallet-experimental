package com.example.moneymanager

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Rincian rekening: "Ubah Rekening" langsung membuka formulir rekening itu (bukan daftar Kelola Rekening),
 * dan judul Riwayat Transaksi punya baris sendiri dengan pilihan Bulan Ini / Semua Database di bawahnya.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class AccountDetailEditTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    private fun open(): MainViewModel {
        I18n.set(app, I18n.Lang.ID)
        ThemeState.init(app)
        AccountGate.required = false
        runBlocking {
            val dao = AppDb.build(app).dao()
            dao.insertAccounts(listOf(AccountEntity(id = 720_001L, name = "BCA", initialBalance = 0L), AccountEntity(id = 720_002L, name = "Jago", initialBalance = 0L)))
        }
        val vm = MainViewModel(app)
        rule.setContent {
            val s by vm.state.collectAsState()
            val bca = s.accounts.firstOrNull { it.first.id == 720_001L }
            Box(Modifier.fillMaxSize().background(SheetSurface)) {
                if (bca != null) AccountDetailSheet(account = bca.first, balance = bca.second, s = s, vm = vm, onDone = {})
            }
        }
        rule.waitUntil(5000) { rule.onAllNodesWithText("BCA").fetchSemanticsNodes().isNotEmpty() }
        return vm
    }

    /** Tombol Ubah Rekening ada di rincian dan tidak lagi menutup lembar ini untuk membuka daftar Kelola Rekening. */
    @Test fun editButtonStaysInDetail() {
        var closed = false
        I18n.set(app, I18n.Lang.ID); ThemeState.init(app); AccountGate.required = false
        runBlocking { AppDb.build(app).dao().insertAccounts(listOf(AccountEntity(id = 720_001L, name = "BCA", initialBalance = 0L))) }
        val vm = MainViewModel(app)
        rule.setContent {
            val s by vm.state.collectAsState()
            s.accounts.firstOrNull { it.first.id == 720_001L }?.let { AccountDetailSheet(it.first, it.second, s, vm, onDone = { closed = true }) }
        }
        rule.waitUntil(5000) { rule.onAllNodesWithText("BCA").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("account_detail_edit").assertIsDisplayed()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("account_detail_edit").performClick()
        assertTrue("rincian tidak boleh ditutup saat Ubah Rekening ditekan", !closed)
    }

    @Test fun historyRangeIsOnePillWithMenu() {
        open()
        val title = rule.onNodeWithText("Riwayat Transaksi").fetchSemanticsNode().boundsInRoot
        val pill = rule.onNodeWithTag("history_range").fetchSemanticsNode().boundsInRoot
        assertTrue("tombol rentang di kanan judul dengan jarak", pill.left >= title.right + 8f)
        assertEquals(0, rule.onAllNodesWithText("Semua Database").fetchSemanticsNodes().size)
        rule.onNodeWithTag("history_range").performClick()
        rule.onNodeWithTag("history_range_all").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Semua waktu").assertIsDisplayed()
        rule.onNodeWithTag("history_range").performClick()
        rule.onNodeWithTag("history_range_month").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
        rule.onNodeWithText("Bulan Ini").assertIsDisplayed()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        File("build/detail-shots").apply { mkdirs() }.let { d ->
            File(d, "rincian-rekening.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        }
    }
}
