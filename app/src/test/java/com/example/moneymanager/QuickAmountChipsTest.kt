package com.example.moneymanager

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.compose.material3.MaterialTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Chip nominal cepat di layar Catat menambah ke jumlah yang sudah ada. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
class QuickAmountChipsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @Test fun chipsAddUp() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        I18n.set(app, I18n.Lang.ID); ThemeState.init(app)
        val vm = MainViewModel(app)
        val acc = listOf(AccountEntity(id = 1, name = "BCA", initialBalance = 0, type = "BANK") to 1_000_000L)
        rule.setContent { MaterialTheme { ManualAddTxScreen(UiState(accounts = acc), vm, onBack = {}) } }
        rule.onNodeWithTag("quick_amount_10000").assertIsDisplayed().performClick()
        rule.onNodeWithTag("quick_amount_50000").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("amount_display", useUnmergedTree = true).assertTextContains("60.000", substring = true)
    }

    /** Jumlah diketik lewat keyboard angka HP; tampilannya langsung berformat dan Geser untuk simpan tetap ada di layar. */
    @Test fun typedAmountIsFormatted() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        I18n.set(app, I18n.Lang.ID); ThemeState.init(app)
        val vm = MainViewModel(app)
        val acc = listOf(AccountEntity(id = 1, name = "BCA", initialBalance = 0, type = "BANK") to 1_000_000L)
        rule.setContent { MaterialTheme { ManualAddTxScreen(UiState(accounts = acc), vm, onBack = {}) } }
        rule.onNodeWithTag("amount_input").performTextInput("75000")
        rule.waitForIdle()
        rule.onNodeWithTag("amount_display", useUnmergedTree = true).assertTextContains("75.000", substring = true)
        rule.onNodeWithText("Geser untuk simpan", useUnmergedTree = true).assertIsDisplayed()
    }
}
