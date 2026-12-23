package com.example.moneymanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StreakTest {
    private val zone = ZoneId.of("Asia/Jakarta")
    private val today = LocalDate.of(2026, 12, 10)
    private fun ms(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun streak(vararg back: Long) = computeStreak(back.map { ms(today.minusDays(it)) }, today, zone)

    @Test fun empty() = assertEquals(Streak(0, 0, false), computeStreak(emptyList(), today, zone))
    @Test fun runEndingToday() { val s = streak(0, 1, 2); assertEquals(3, s.current); assertTrue(s.loggedToday) }
    @Test fun aliveWhenOnlyYesterdayLogged() { val s = streak(1, 2); assertEquals(2, s.current); assertFalse(s.loggedToday) }
    // 10 Des 2026 = Kamis. Kemarin (Rabu) bolong, Selasa bercatat: pembeku minggu ini menutupnya.
    @Test fun freezeBridgesOneMissedDay() { val s = streak(2, 3, 4); assertEquals(3, s.current); assertEquals(setOf(today.minusDays(1)), s.frozen); assertEquals(0, s.freezeLeft) }
    @Test fun brokenAfterTwoMissedDays() { val s = streak(3, 4, 5); assertEquals(0, s.current); assertEquals(3, s.best) }
    @Test fun onlyOneFreezePerWeek() { val s = streak(0, 2, 4, 5); assertEquals(2, s.current); assertEquals(setOf(today.minusDays(1)), s.frozen) }
    @Test fun freezeInEarlierWeekStillUsable() { val s = streak(0, 1, 2, 3, 5, 6); assertEquals(6, s.current); assertEquals(1, s.freezeLeft) }
    @Test fun sameDayCountsOnce() = assertEquals(1, streak(0, 0, 0).current)
    @Test fun bestKeptAfterBreak() { val s = streak(0, 5, 6, 7, 8); assertEquals(1, s.current); assertEquals(4, s.best) }
}
