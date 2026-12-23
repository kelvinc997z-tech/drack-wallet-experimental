package com.example.moneymanager

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Keyboard HP di Catat tetap terbuka saat jumlah berubah dari kosong ke terisi dan sebaliknya.
 * Mengetik lewat InputConnection yang sama dengan yang dipakai keyboard sungguhan.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class AmountKeyboardTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val log = ArrayList<String>()

    @After fun reset() { ThemeState.setMode(app, "dark") }

    private fun tap(tag: String) {
        val n = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true)[0]
        runCatching { n.performScrollTo() }
        n.performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
    }

    private fun focusedView(v: View): View? = if (v.isFocused) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { focusedView(g.getChildAt(it)) } }

    private var ic: InputConnection? = null
    private var node = 0
    private var direct = ""
    private fun connect() = rule.runOnUiThread {
        ic = focusedView(rule.activity.window.decorView)?.onCreateInputConnection(EditorInfo())
        assertTrue("tidak ada sambungan keyboard", ic != null)
    }
    private fun key(d: String) { rule.runOnUiThread { ic!!.commitText(d, 1) }; rule.waitForIdle() }
    private fun del() { rule.runOnUiThread { ic!!.deleteSurroundingText(1, 0) }; rule.waitForIdle() }
    private fun check(step: String, text: String) {
        val n = rule.onNodeWithTag("amount_input").fetchSemanticsNode()
        if (node == 0) node = n.id
        assertEquals("$step: kolom angka dibuat ulang", node, n.id)
        assertEquals(step, text, n.config[SemanticsProperties.EditableText].text)
        assertTrue("$step: fokus hilang", n.config[SemanticsProperties.Focused])
        assertTrue("$step: keyboard diminta tutup $log", log.none { it == "tutup" })
    }

    private fun open(vararg tags: String) {
        I18n.set(app, I18n.Lang.ID); AppPrefs.init(app); ThemeState.init(app); ThemeState.setMode(app, "light"); AccountGate.required = false
        val now = System.currentTimeMillis()
        runBlocking {
            val dao = AppDb.build(app).dao()
            dao.insertAccounts(listOf(AccountEntity(id = 730_001L, name = "BCA", initialBalance = 8_450_000L)))
            dao.insertTxs((1..4).map { TxEntity(id = 630_000L + it, accountId = 730_001L, categoryId = "food", amount = 5_000L, type = TxType.OUT, note = "Tx $it", date = now - it * 3_600_000L) })
        }
        val vm = MainViewModel(app)
        rule.setContent {
            val s = vm.state.collectAsState().value
            when {
                direct.isEmpty() -> DrackWalletApp(vm)
                s.recent.size < 4 -> {}
                direct == "ubah" -> ManualAddTxScreen(s, vm, onBack = {}, editTx = s.recent.first())
                else -> ManualAddTxScreen(s, vm, onBack = {}, initialAccountId = 730_001L)
            }
        }
        rule.waitUntil(15_000) { vm.state.value.recent.size >= 4 }
        rule.waitForIdle()
        Shadows.shadowOf(app.getSystemService(InputMethodManager::class.java)).setSoftInputVisibilityHandler { log += if (it) "buka" else "tutup" }
        tags.forEach { tap(it) }
        rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
    }

    private fun typing() {
        connect()
        val start = rule.onNodeWithTag("amount_input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        check("terbuka", start)
        repeat(start.length) { del() }; check("kosong", "")
        key("7"); check("angka 1", "7"); key("5"); check("angka 2", "75"); key("0"); check("angka 3", "750")
        repeat(3) { del() }; check("dihapus habis", "")
        key("4"); check("ketik lagi", "4")
        tap("quick_amount_10000"); check("chip", "10004")
    }

    @Test fun fromHome() { open("okx_btn_send"); assertEquals(listOf("buka"), log); typing() }

    /** Dibuka dari kartu rekening (Catat di Aset): layar yang sama dengan rekening sudah terpilih. */
    @Test fun fromAccount() { direct = "rekening"; open(); typing() }

    /** Ubah Transaksi tidak membuka keyboard sendiri; setelah angkanya diketuk, aturannya sama. */
    @Test fun editTransaction() {
        direct = "ubah"; open()
        rule.onNodeWithTag("amount_input").performSemanticsAction(SemanticsActions.RequestFocus); rule.waitForIdle()
        typing()
    }

    /** Setelah ditutup sendiri oleh pengguna (geser atau Kembali), mengubah jumlah lewat chip tidak membukanya lagi. */
    @Test fun staysClosedAfterUserClosesIt() {
        open("okx_btn_send"); connect(); key("7")
        rule.runOnUiThread { app.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(rule.activity.window.decorView.windowToken, 0) }
        rule.waitForIdle(); log.clear()
        tap("quick_amount_10000"); rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        assertTrue("keyboard terbuka sendiri $log", log.isEmpty())
    }
}
