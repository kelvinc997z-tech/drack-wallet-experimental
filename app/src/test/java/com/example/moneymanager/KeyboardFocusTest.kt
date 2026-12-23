package com.example.moneymanager

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Kolom isian harus tetap fokus (keyboard tetap terbuka) saat data di database berubah di tengah mengetik,
 * mis. ketika sinkronisasi cloud memasukkan transaksi/rekening baru.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeyboardFocusTest {
    @get:Rule val rule = createComposeRule()

    private fun dataChangesLikeSync(app: Application, n: Int) = runBlocking {
        val dao = AppDb.build(app).dao()
        dao.insertAccounts(listOf(AccountEntity(id = 900_000L + n, name = "Sync $n", initialBalance = 1000L * n)))
        dao.insertTxs(listOf(TxEntity(id = 800_000L + n, accountId = 900_000L + n, categoryId = "food", amount = 500L * n, type = TxType.OUT, note = "sync", date = System.currentTimeMillis())))
    }

    @Test
    fun fieldsKeepFocusWhileDataSyncs() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MainViewModel(app)
        rule.setContent {
            val s by vm.state.collectAsState()
            ManualAddTxScreen(s = s, vm = vm, initialType = 0)
        }
        rule.waitForIdle()
        for (tag in listOf("note_input")) {
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag(tag).performTextInput("12")
            rule.onNodeWithTag(tag).assertIsFocused()
            for (i in 1..3) {
                dataChangesLikeSync(app, tag.length * 10 + i)
                rule.mainClock.advanceTimeBy(1500)
                rule.waitForIdle()
                rule.onNodeWithTag(tag).assertIsFocused()
            }
        }
    }

    @Test
    fun fullAppKeepsFocusWhileDataSyncs() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AccountGate.required = false
        val vm = MainViewModel(app)
        rule.setContent { DrackWalletApp(vm) }
        rule.waitForIdle()
        // Tombol bisa tertutup bilah navigasi kaca yang melayang di bawah layar uji, sehingga ketukan
        // jatuh ke bilah itu. Tes ini menguji fokus kolom isian, bukan ketukan, jadi aksi klik dipanggil langsung.
        rule.onNodeWithTag("okx_btn_send").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        for (tag in listOf("note_input")) {
            rule.onNodeWithTag(tag).performScrollTo().performClick()
            rule.onNodeWithTag(tag).performTextInput("34")
            rule.onNodeWithTag(tag).assertIsFocused()
            for (i in 1..3) {
                dataChangesLikeSync(app, 500 + tag.length * 10 + i)
                rule.mainClock.advanceTimeBy(1500)
                rule.waitForIdle()
                rule.onNodeWithTag(tag).assertIsFocused()
            }
        }
    }
}
