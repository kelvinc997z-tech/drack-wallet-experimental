package com.example.moneymanager

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Lencana streak harus tampil di kartu saldo tema bawaan (sebelumnya hanya ada di kartu tema khusus). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
class CleanHomeStreakTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun card(streak: Streak) {
        ThemeState.init(ApplicationProvider.getApplicationContext())
        rule.setContent {
            MaterialTheme {
                CleanBalanceCard(
                    total = 6_732_928, breakdown = "Rekening: Rp 428.984", cashflow = 1_401_598, isSurplus = true, hidden = false,
                    streak = streak, onToggleHide = {}, onExpense = {}, onAnalytics = {}
                )
            }
        }
    }

    @Test fun shownWithStreak() { card(Streak(5, 9, true)); rule.onNodeWithTag("streak_badge").assertIsDisplayed() }
    @Test fun shownAtZero() { card(Streak(0, 0, false)); rule.onNodeWithTag("streak_badge").assertIsDisplayed() }

    /** Pengaturan > Beranda > Tampilkan streak dimatikan: lencana tidak digambar, kartu tetap utuh. */
    @Test fun hiddenWhenTurnedOff() {
        AppPrefs.init(ApplicationProvider.getApplicationContext())
        AppPrefs.chooseShowStreak(false)
        card(Streak(5, 9, true))
        rule.onNodeWithTag("streak_badge").assertDoesNotExist()
        rule.onNodeWithTag("okx_balance_hero").assertIsDisplayed()
    }

    @After fun reset() { AppPrefs.chooseShowStreak(true) }
}
