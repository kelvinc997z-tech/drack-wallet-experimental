package com.example.moneymanager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.notification.IslandNotif
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Pengingat malam streak: sekitar pukul 19.30, bila hari ini belum ada transaksi dan rangkaian masih hidup,
 * kirim satu notifikasi. Bisa dimatikan di Pengaturan > Preferensi.
 */
object StreakReminder {
    private const val NAME = "drack_streak_reminder"
    private const val PREFS = "drack_streak"
    private const val KEY_ON = "remind_on"
    const val CHANNEL_ID = "channel_streak"
    private const val NOTIF_ID = 4701
    val TIME: LocalTime = LocalTime.of(19, 30)

    var enabled by mutableStateOf(true); private set

    fun init(c: Context) {
        enabled = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, true)
        sync(c)
    }

    fun setEnabled(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        sync(c, replace = true)
    }

    /** Menit sampai pukul [TIME] berikutnya. */
    fun minutesUntilNext(now: LocalDateTime = LocalDateTime.now()): Long {
        var next = now.toLocalDate().atTime(TIME)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMinutes()
    }

    private fun sync(c: Context, replace: Boolean = false) {
        val wm = runCatching { WorkManager.getInstance(c.applicationContext) }.getOrNull() ?: return
        if (!enabled) { wm.cancelUniqueWork(NAME); return }
        val req = PeriodicWorkRequestBuilder<StreakReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(minutesUntilNext(), TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(NAME, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Teks pengingat untuk rangkaian [s], atau null bila tidak perlu mengingatkan. */
    fun message(s: Streak): Pair<String, String>? {
        if (s.loggedToday || s.current <= 0) return null
        return tr("Streak {0} harimu hampir putus", s.current) to
            tr("Catat satu transaksi sebelum tengah malam supaya streak tetap jalan. Drako menunggu!")
    }

    fun notify(c: Context, s: Streak) {
        val (title, body) = message(s) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, tr("Pengingat streak"), NotificationManager.IMPORTANCE_DEFAULT)
            (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
        val intent = Intent(c, com.example.MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val pi = PendingIntent.getActivity(c, NOTIF_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = IslandNotif.builder(c, CHANNEL_ID, title, body, IslandNotif.Accent.AMBER, pi).setAutoCancel(true).build()
        try { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) } catch (_: SecurityException) { }
    }
}

class StreakReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        // Jadwal periodik bisa bergeser; jangan mengingatkan terlalu pagi
        if (LocalTime.now().isBefore(LocalTime.of(17, 0))) return Result.success()
        val dates = runCatching { AppDb.build(c).dao().txDatesOnce() }.getOrNull() ?: return Result.success()
        StreakReminder.notify(c, computeStreak(dates, LocalDate.now()))
        return Result.success()
    }
}
