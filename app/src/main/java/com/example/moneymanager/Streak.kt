package com.example.moneymanager

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Rangkaian hari berturut-turut yang ada transaksinya.
 * [frozen] = hari bolong yang dimaafkan pembeku; [logged] = hari bercatat (untuk kalender);
 * [freezeLeft] = pembeku minggu ini yang belum terpakai (0 atau 1).
 */
data class Streak(
    val current: Int,
    val best: Int,
    val loggedToday: Boolean,
    val frozen: Set<LocalDate> = emptySet(),
    val logged: Set<LocalDate> = emptySet(),
    val freezeLeft: Int = 1,
)

/** Senin dari minggu yang memuat [d]: satu pembeku per minggu Senin sampai Minggu. */
fun weekStart(d: LocalDate): LocalDate = d.with(java.time.DayOfWeek.MONDAY)

/**
 * Streak dari tanggal transaksi (epoch ms). Rangkaian tetap hidup bila hari ini belum dicatat tetapi
 * kemarin sudah. Pembeku: satu hari bolong per minggu (Senin sampai Minggu) dimaafkan otomatis bila
 * hari sebelumnya bercatat; hari yang dibekukan tidak menambah hitungan. Dua hari bolong berturut-turut
 * tetap memutus rangkaian.
 */
fun computeStreak(dates: List<Long>, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Streak {
    val days = dates.map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.filter { !it.isAfter(today) }.toSortedSet()
    if (days.isEmpty()) return Streak(0, 0, false)
    val loggedToday = today in days
    var cur = 0
    val frozen = mutableSetOf<LocalDate>()
    val usedWeeks = mutableSetOf<LocalDate>()
    var d = if (loggedToday) today else today.minusDays(1)
    val first = days.first()
    while (!d.isBefore(first)) {
        if (d in days) { cur++; d = d.minusDays(1); continue }
        val wk = weekStart(d)
        if (d.minusDays(1) in days && wk !in usedWeeks) { frozen += d; usedWeeks += wk; d = d.minusDays(1); continue }
        break
    }
    var best = 0
    var run = 0
    var prev: LocalDate? = null
    for (x in days) {
        run = if (prev != null && prev.plusDays(1) == x) run + 1 else 1
        if (run > best) best = run
        prev = x
    }
    val freezeLeft = if (weekStart(today) in usedWeeks) 0 else 1
    return Streak(cur, maxOf(best, cur), loggedToday, frozen, days.filter { !it.isBefore(today.minusDays(40)) }.toSet(), freezeLeft)
}

/** Tonggak streak: 7, 14, 30, 50, 100 hari. Makin tinggi, nyala api makin hidup. */
val STREAK_MILESTONES = listOf(7, 14, 30, 50, 100)

/** Tingkat animasi: 0 = diam (<7), 1 = 7+, 2 = 30+, 3 = 100+. */
fun streakTier(days: Int): Int = when { days >= 100 -> 3; days >= 30 -> 2; days >= 7 -> 1; else -> 0 }

/** Sisa dari lencana api lama (tidak dipakai lagi sejak lencana memakai Drako); dipertahankan untuk kompatibilitas. */
internal const val STREAK_PULSES = 3

/**
 * Lencana streak ringkas: Drako sesuai tahap (telur sampai naga dewasa) + jumlah hari. Diam di mode ringan.
 * Bisa disembunyikan di Pengaturan > Tampilan (AppPrefs.showStreak).
 */
@Composable
fun StreakBadge(streak: Streak, modifier: Modifier = Modifier, tint: Color? = null) {
    if (!AppPrefs.showStreak) return
    val idle = streak.current <= 0 // belum ada rangkaian: tetap tampil sebagai telur, angka redup
    val desc = if (idle) tr("Belum ada streak") else tr("{0} hari beruntun", streak.current)
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (open) StreakSheet(streak, onDismiss = { open = false })
    Row(
        modifier.clip(RoundedCornerShape(50)).clickable { open = true }.semantics { contentDescription = desc }.testTag("streak_badge"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Ikon streak = Drako sesuai tahap (telur, retak, bayi, muda, dewasa), menggantikan api. Mode ringan: diam.
        DrakoStageMascot(drakoStage(streak.current), Modifier.size(width = 36.dp, height = 28.dp).testTag("streak_badge_drako"), sample = 2, bust = true, still = Perf.lite)
        Text(streak.current.toString(), color = (tint ?: if (streak.loggedToday) Ink else Dim).copy(alpha = if (idle) 0.5f else if (streak.loggedToday) 1f else 0.7f), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
