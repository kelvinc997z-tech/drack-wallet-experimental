package com.example.moneymanager

import android.graphics.Bitmap
import androidx.activity.ComponentDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import com.example.ui.screens.ThousandsTransformation
import com.example.ui.screens.filterTransactions
import com.example.ui.screens.goalDaysLeft
import com.example.ui.screens.goalMonthlyNeed
import com.example.ui.screens.groupByMonth
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChatMessage
import com.example.data.model.CoupleSpace
import com.example.data.model.CoupleTask
import com.example.data.model.FamilyGoal
import com.example.data.model.GroceryItem
import com.example.data.model.SerumaConstants
import com.example.data.model.SharedTransaction
import com.example.ui.screens.CoupleCollaborationScreen
import com.example.ui.screens.UNDO_MILLIS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h860dp-xxhdpi")
class CoupleScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val space = CoupleSpace(
        id = "c1", inviteCode = "ABCD-1234", partner1Uid = "u1", partner1Name = "Kelvin", partner1Role = "Suami",
        partner2Uid = "u2", partner2Name = "Nadia", partner2Role = "Istri", memberUids = listOf("u1", "u2"),
        partner1Income = 12_000_000.0, partner2Income = 8_000_000.0
    )
    private val txs = listOf(
        SharedTransaction("t1", "Gaji masuk kas", 6_000_000.0, "INCOME", "Gaji", paidByUid = "u1", paidByName = "Kelvin"),
        SharedTransaction("t2", "Belanja bulanan", 1_250_000.0, "EXPENSE", "Kebutuhan Rumah Tangga", paidByUid = "u2", paidByName = "Nadia", reactions = mapOf("u1" to "❤️")),
        SharedTransaction("t3", "Listrik & air", 650_000.0, "EXPENSE", "Tagihan", paidByUid = "u1", paidByName = "Kelvin"),
    )
    private val goals = listOf(FamilyGoal("g1", "Liburan Bali", 15_000_000.0, 6_500_000.0), FamilyGoal("g2", "Dana darurat", 30_000_000.0, 21_000_000.0))
    private val groceries = listOf(GroceryItem("i1", "Beras 5 kg"), GroceryItem("i2", "Telur 1 kg", isDone = true), GroceryItem("i3", "Sabun cuci"))

    /** Tangkapan jendela dialog/lembar bawah teratas (lembar dirender di jendela terpisah). */
    private fun shotDialog(name: String) {
        rule.waitForIdle()
        val dir = File(System.getProperty("couple.shots.dir") ?: "build/couple-shots").apply { mkdirs() }
        val v = (ShadowDialog.getLatestDialog() as android.app.Dialog).window!!.decorView
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(System.getProperty("couple.shots.dir") ?: "build/couple-shots").apply { mkdirs() }
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        captureWindow(rule.activity.window, bmp)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun tabsRenderAndChatSendsMessageAndTasksShow() {
        val sent = mutableListOf<String>()
        val chat = listOf(ChatMessage("m1", "u2", "Sari", "Halo sayang", System.currentTimeMillis() - 60_000L))
        val taskList = listOf(CoupleTask(id = "k1", title = "Bayar listrik", assigneeUid = "u1", dueAt = System.currentTimeMillis() + 86_400_000L, remindBeforeMin = 60, createdByName = "Sari", createdAt = 1L))
        I18n.set(ApplicationProvider.getApplicationContext(), I18n.Lang.ID)
        rule.setContent {
            CompositionLocalProvider(LocalIsDark provides true) {
                MaterialTheme(colorScheme = darkColorScheme(primary = BankBlue, background = BankBg, surface = BankSurface)) {
                    Box(Modifier.fillMaxSize().background(BankBg)) {
                        CoupleCollaborationScreen(
                            coupleSpace = space, myUid = "u1", sharedTransactions = txs, familyGoals = goals, groceries = groceries,
                            financialHealth = SerumaConstants.calculateFinancialHealth(txs, goals),
                            onAddSharedTransaction = { _, _, _, _, _, _, _ -> }, onDeleteSharedTransaction = {}, onAddReaction = { _, _ -> },
                            onAddGoal = { _, _, _, _ -> }, onDepositGoal = { _, _ -> },
                            onAddGrocery = { _, _, _, _ -> }, onToggleGrocery = { _, _ -> }, onDeleteGrocery = {},
                            onInvitePartnerClick = {},
                            messages = chat, onSendMessage = { sent += it }, tasks = taskList
                        )
                    }
                }
            }
        }
        // Setiap fitur terjangkau paling banyak dua ketukan dari Beranda
        rule.onNodeWithTag("couple_tab_home").assertExists()
        shot("0-beranda")
        rule.onNodeWithTag("couple_nav_money").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("couple_tab_cash").assertExists(); shot("1-kas-bersama")
        rule.onNodeWithText("Kesehatan").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("couple_tab_health").assertExists(); shot("2-kesehatan")
        rule.onNodeWithTag("couple_nav_plan").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("couple_tab_goals").assertExists(); shot("4-impian")
        rule.onNodeWithText("Belanja").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("couple_tab_groceries").assertExists(); shot("5-belanja")
        rule.onNodeWithTag("couple_nav_talk").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("couple_tab_chat").assertExists(); shot("6-obrolan")
        rule.onNodeWithText("Halo sayang").assertExists()
        rule.onNodeWithTag("input_chat").performTextInput("Pulang jam berapa?")
        rule.onNodeWithTag("btn_send_chat").performClick(); rule.waitForIdle()
        assertEquals(listOf("Pulang jam berapa?"), sent)
        rule.onNodeWithTag("couple_nav_plan").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Tugas").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("couple_tab_tasks").assertExists(); shot("7-tugas")
        rule.onNodeWithText("Bayar listrik").assertExists()
    }

    @Test
    fun debtSheetClosesOnBackWhenKeyboardHidden() {
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        rule.setContent {
            val s by vm.state.collectAsState()
            DebtScreen(s = s, vm = vm, onBack = {})
        }
        rule.onNodeWithTag("btn_add_lend").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("debt_name_input").assertExists()
        (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodesWithTag("debt_name_input").fetchSemanticsNodes().size)
    }

    private val day = 86_400_000L
    private val now = System.currentTimeMillis()

    private fun showScreen(
        tx: List<SharedTransaction>, gl: List<FamilyGoal>, gr: List<GroceryItem>,
        onEditTx: (String, String, Double) -> Unit = { _, _, _ -> },
        onDeleteTx: (String) -> Unit = {},
        onEditGoal: (String, String, Double, Long?) -> Unit = { _, _, _, _ -> },
        onClear: (List<String>) -> Unit = {},
        wallets: List<com.example.data.model.CoupleWallet> = SerumaConstants.DEFAULT_WALLETS.mapIndexed { i, (n, ic) -> com.example.data.model.CoupleWallet("w_default_$i", n, ic, i) },
        onSaveWallet: (String?, String, String, String) -> Unit = { _, _, _, _ -> },
        onDeleteWallet: (String) -> Unit = {},
    ) {
        I18n.set(ApplicationProvider.getApplicationContext(), I18n.Lang.ID)
        rule.setContent {
            CompositionLocalProvider(LocalIsDark provides true) {
                MaterialTheme(colorScheme = darkColorScheme(primary = BankBlue, background = BankBg, surface = BankSurface)) {
                    Box(Modifier.fillMaxSize().background(BankBg)) {
                        CoupleCollaborationScreen(
                            coupleSpace = space, myUid = "u1", sharedTransactions = tx, familyGoals = gl, groceries = gr,
                            financialHealth = SerumaConstants.calculateFinancialHealth(tx, gl),
                            onAddSharedTransaction = { _, _, _, _, _, _, _ -> }, onDeleteSharedTransaction = onDeleteTx,
                            onEditSharedTransaction = { id, t, a, _, _, _, _, _ -> onEditTx(id, t, a) },
                            onAddReaction = { _, _ -> },
                            onAddGoal = { _, _, _, _ -> }, onEditGoal = onEditGoal, onDeleteGoal = {}, onDepositGoal = { _, _ -> },
                            onAddGrocery = { _, _, _, _ -> }, onToggleGrocery = { _, _ -> }, onDeleteGrocery = {}, onClearBoughtGroceries = onClear,
                            onInvitePartnerClick = {},
                            wallets = wallets, onSaveWallet = onSaveWallet, onDeleteWallet = onDeleteWallet
                        )
                    }
                }
            }
        }
        // Pengujian di sini bermula dari bagian Uang (kas bersama)
        rule.onNodeWithTag("couple_nav_money").performClick()
        rule.waitForIdle()
    }

    @Test
    fun helpersGroupFilterAndGoalMath() {
        val old = SharedTransaction("a", "Lama", 10.0, "EXPENSE", dateMillis = now - 70 * day)
        val list = listOf(txs[0], txs[1], old)
        assertEquals(2, filterTransactions(list, 1).size)
        assertEquals(1, filterTransactions(list, 2).size)
        assertEquals(3, filterTransactions(list, 0).size)
        assertEquals(2, groupByMonth(list).size)
        assertEquals(10, goalDaysLeft(now + 10 * day, now))
        assertEquals(-2, goalDaysLeft(now - 2 * day, now))
        assertEquals(null, goalDaysLeft(null, now))
        // sisa 4,5 juta, 60 hari = 2 bulan
        assertEquals(2_250_000.0, goalMonthlyNeed(FamilyGoal("g", "x", 10_000_000.0, 5_500_000.0), 60), 0.01)
        val t = ThousandsTransformation.filter(AnnotatedString("1250000"))
        assertEquals("1.250.000", t.text.text)
        assertEquals(9, t.offsetMapping.originalToTransformed(7))
        assertEquals(7, t.offsetMapping.transformedToOriginal(9))
        assertEquals("999", ThousandsTransformation.filter(AnnotatedString("999")).text.text)
    }

    @Test
    fun editAndDeleteTransactionFromSheet() {
        var edited: Triple<String, String, Double>? = null
        var deleted: String? = null
        showScreen(txs, goals, groceries, onEditTx = { id, t, a -> edited = Triple(id, t, a) }, onDeleteTx = { deleted = it })
        shot("1b-kas-bulan-filter")
        rule.onAllNodesWithTag("tx_card")[1].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Ubah transaksi").assertExists()
        shot("1c-ubah-transaksi")
        rule.onNodeWithTag("input_shared_tx_amount").performTextReplacement("2000000")
        rule.onNodeWithTag("btn_save_shared_tx").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(Triple("t2", "Belanja bulanan", 2_000_000.0), edited)
        rule.onAllNodesWithTag("tx_card")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("btn_delete_shared_tx").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("undo_bar").assertExists()
        assertEquals(null, deleted)
        rule.mainClock.advanceTimeBy(UNDO_MILLIS + 200); rule.waitForIdle()
        assertEquals("t1", deleted)
    }

    @Test
    fun goalsShowDeadlineAndGroceriesClearBought() {
        var cleared: List<String>? = null
        var editedGoal: String? = null
        val gl = listOf(
            FamilyGoal("g1", "Liburan Bali", 15_000_000.0, 6_500_000.0, targetDateMillis = now + 90 * day),
            FamilyGoal("g2", "Dana darurat", 30_000_000.0, 30_000_000.0),
            FamilyGoal("g3", "Motor", 20_000_000.0, 1_000_000.0, targetDateMillis = now - 5 * day),
        )
        showScreen(txs, gl, groceries, onEditGoal = { id, _, _, _ -> editedGoal = id }, onClear = { cleared = it })
        rule.onNodeWithTag("couple_nav_plan").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Impian tercapai, selamat berdua!").assertExists()
        shot("4b-impian-tenggat")
        rule.onAllNodesWithTag("btn_edit_goal")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Ubah target impian").assertExists()
        shot("4c-ubah-impian")
        rule.onNodeWithTag("btn_save_goal").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("g1", editedGoal)
        rule.onNodeWithText("Belanja").performClick()
        rule.waitForIdle()
        shot("5b-belanja-hapus-dibeli")
        rule.onNodeWithTag("btn_clear_bought").performClick()
        rule.waitForIdle()
        // Ditahan dulu dengan tombol Urungkan, baru dikirim setelah jeda
        rule.onNodeWithTag("undo_bar").assertExists()
        assertEquals(null, cleared)
        shot("5c-belanja-urungkan")
        rule.mainClock.advanceTimeBy(UNDO_MILLIS + 200); rule.waitForIdle()
        assertEquals(listOf("i2"), cleared)
    }

    @Test
    fun walletNameRules() {
        val ws = listOf(com.example.data.model.CoupleWallet("a", "Dana Liburan"), com.example.data.model.CoupleWallet("b", "Darurat"))
        assertEquals(null, com.example.data.model.walletNameProblem("Mobil", ws))
        assertEquals("Nama kantong wajib diisi", com.example.data.model.walletNameProblem("   ", ws))
        assertEquals("Nama kantong sudah ada", com.example.data.model.walletNameProblem("dana  liburan", ws))
        assertEquals(null, com.example.data.model.walletNameProblem("Dana Liburan", ws, selfId = "a")) // nama sendiri boleh
        assertEquals("Nama kantong maksimal 40 karakter", com.example.data.model.walletNameProblem("x".repeat(41), ws))
    }

    @Test
    fun walletsAddEditAndDeleteBySwipe() {
        val saved = mutableListOf<Triple<String?, String, String>>()
        val deleted = mutableListOf<String>()
        val notes = mutableListOf<String>()
        showScreen(txs, goals, groceries, onSaveWallet = { id, n, i, note -> saved += Triple(id, n, i); notes += note }, onDeleteWallet = { deleted += it })
        rule.onNodeWithTag("btn_manage_wallets").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("wallet_manager").assertExists()
        rule.onNodeWithTag("wallet_row_w_default_1").assertExists()
        shotDialog("1d-kelola-kantong")
        // geser kanan = ubah
        rule.onNodeWithTag("wallet_row_w_default_1").performTouchInput { swipeRight() }
        rule.waitForIdle()
        rule.onNodeWithTag("swipe_btn_edit").performClick() // geser membuka panel Ubah | Hapus; aksi jalan saat tombolnya diketuk
        rule.waitForIdle()
        rule.onNodeWithTag("wallet_editor").assertExists()
        shotDialog("1e-ubah-kantong")
        rule.onNodeWithTag("wallet_name_input").performTextReplacement("Dana Liburan")
        rule.onNodeWithTag("wallet_note_input").performTextReplacement("Untuk tiket & hotel")
        rule.onNodeWithTag("btn_save_wallet").performClick()
        rule.waitForIdle()
        assertEquals(listOf(Triple<String?, String, String>("w_default_1", "Dana Liburan", "🎯")), saved)
        assertEquals(listOf("Untuk tiket & hotel"), notes)
        // geser kiri = hapus, ditahan dengan Urungkan di dalam lembar
        rule.onNodeWithTag("wallet_row_w_default_2").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), deleted) // geser saja belum menghapus apa pun
        rule.onNodeWithTag("swipe_btn_delete").performClick()
        rule.waitForIdle()
        assertEquals(emptyList<String>(), deleted) // belum dikirim selama masih bisa diurungkan
        rule.onNodeWithTag("undo_bar").assertExists()
        shotDialog("1f-kantong-urungkan")
        rule.mainClock.advanceTimeBy(UNDO_MILLIS + 200); rule.waitForIdle()
        assertEquals(listOf("w_default_2"), deleted)
        // kantong baru; nama kembar menonaktifkan Simpan
        rule.onNodeWithTag("btn_new_wallet").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("wallet_name_input").performTextReplacement("Tabungan Impian")
        rule.onNodeWithTag("btn_save_wallet").assertIsNotEnabled()
        rule.onNodeWithTag("wallet_name_input").performTextReplacement("Mobil")
        rule.onNodeWithTag("btn_save_wallet").assertIsEnabled().performClick()
        rule.waitForIdle()
        assertEquals(Triple<String?, String, String>(null, "Mobil", ""), saved.last())
    }

    @Test
    fun lastWalletCannotBeDeleted() {
        val deleted = mutableListOf<String>()
        val one = listOf(com.example.data.model.CoupleWallet("only", "Satu-satunya", "🏠", 0))
        showScreen(txs, goals, groceries, wallets = one, onDeleteWallet = { deleted += it })
        rule.onNodeWithTag("btn_manage_wallets").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("wallet_row_only").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithTag("swipe_btn_delete").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag("undo_bar").assertCountEquals(0)
        assertEquals(emptyList<String>(), deleted)
    }
}
