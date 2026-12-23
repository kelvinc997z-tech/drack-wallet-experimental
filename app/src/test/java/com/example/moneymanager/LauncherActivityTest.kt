package com.example.moneymanager

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Semua yang harus berjalan sejak aplikasi dibuka, diuji lewat activity peluncur yang terdaftar di manifest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LauncherActivityTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun ready() {
        // Di HP dinyalakan oleh androidx.startup dari manifest; Robolectric tidak menjalankannya
        runCatching { WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
        AccountGate.required = false; CoupleInviteLink.clear()
    }
    @After fun reset() { Perf.forgetForTest(); AppPrefs.chooseRefreshRate(RefreshRate.DEFAULT); CoupleInviteLink.clear(); app.getSharedPreferences("drack_streak", Context.MODE_PRIVATE).edit().clear().commit() }

    private fun launcher(): Intent = app.packageManager.getLaunchIntentForPackage(app.packageName)!!.also { assertEquals("com.example.MainActivity", it.component!!.className) }
    private fun scheduled(name: String) = WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get().any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
    private fun settle() { repeat(5) { ShadowLooper.idleMainLooper(); Thread.sleep(20) } }

    @Test fun periodicWorkIsScheduledOnStart() {
        ActivityScenario.launch<com.example.MainActivity>(launcher()).use {
            settle()
            assertTrue("pengingat streak", scheduled("drack_streak_reminder"))
            assertEquals("cadangan otomatis", CloudBackup.autoEnabled(app), scheduled("drack_cloud_backup_auto"))
            assertTrue(CloudBackup.autoEnabled(app))
        }
    }

    @Test fun savedOffSwitchIsRespected() {
        app.getSharedPreferences("drack_streak", Context.MODE_PRIVATE).edit().putBoolean("remind_on", false).commit()
        ActivityScenario.launch<com.example.MainActivity>(launcher()).use {
            settle()
            assertEquals(false, StreakReminder.enabled)
            assertEquals(false, scheduled("drack_streak_reminder"))
        }
        StreakReminder.setEnabled(app, true)
    }

    @Test fun inviteLinkIsHandled() {
        val link = Intent(Intent.ACTION_VIEW, Uri.parse("https://drack.site/join?code=DW-ABCD2345")).setPackage(app.packageName)
        val target = app.packageManager.resolveActivity(link, 0)
        assertEquals("com.example.MainActivity", target!!.activityInfo.name)
        assertNotNull(com.example.data.repository.CoupleRepository.parseInviteCode(link.dataString!!))
        val c = org.robolectric.Robolectric.buildActivity(com.example.MainActivity::class.java, link).create()
        assertEquals("DW-ABCD2345", CoupleInviteLink.pending.value)
        CoupleInviteLink.clear()
        c.newIntent(link)
        assertEquals("DW-ABCD2345", CoupleInviteLink.pending.value)
        c.destroy()
    }

    @Test fun refreshRateFollowsTheSetting() {
        ActivityScenario.launch<com.example.MainActivity>(launcher()).use { s ->
            settle()
            fun mode(): Int { var m = -1; s.onActivity { m = it.window.attributes.preferredDisplayModeId }; return m }
            var only = 0; s.onActivity { only = app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0).mode.modeId }
            assertEquals("adaptif: sistem yang mengatur", 0, mode())
            AppPrefs.chooseRefreshRate(RefreshRate.MAX); settle(); assertEquals(only, mode())
            AppPrefs.chooseRefreshRate(RefreshRate.ADAPTIVE); settle(); assertEquals(0, mode())
            AppPrefs.chooseRefreshRate(RefreshRate.STANDARD); settle(); assertEquals(only, mode())
        }
    }

    @Test fun streakNotificationOpensTheApp() {
        StreakReminder.notify(app, Streak(current = 4, best = 4, loggedToday = false))
        val n = Shadows.shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.last()
        val to = Shadows.shadowOf(n.contentIntent).savedIntent.component!!
        assertTrue("activity terdaftar", app.packageManager.getActivityInfo(to, 0).enabled)
        assertEquals("com.example.MainActivity", to.className)
    }
}
