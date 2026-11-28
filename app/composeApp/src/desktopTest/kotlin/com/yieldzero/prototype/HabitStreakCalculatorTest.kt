package com.yieldzero.prototype

import com.yieldzero.prototype.model.HabitStreakCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class HabitStreakCalculatorTest {

    @Test
    fun testDayOfWeekCalculation() {
        // Nov 23, 2026 is Monday (1)
        assertEquals(1, HabitStreakCalculator.getDayOfWeek(2026, 11, 23))
        // Nov 22, 2026 is Sunday (7)
        assertEquals(7, HabitStreakCalculator.getDayOfWeek(2026, 11, 22))
        // Nov 26, 2026 is Thursday (4)
        assertEquals(4, HabitStreakCalculator.getDayOfWeek(2026, 11, 26))
        // Feb 29, 2024 is Thursday (4) (leap year)
        assertEquals(4, HabitStreakCalculator.getDayOfWeek(2024, 2, 29))
    }

    @Test
    fun testEverydayHabitStreak() {
        val everyDay = setOf(1, 2, 3, 4, 5, 6, 7)
        // Completed Nov 21 (Sat), Nov 22 (Sun), Nov 23 (Mon)
        val completions = setOf("2026-11-21", "2026-11-22", "2026-11-23")
        val streak = HabitStreakCalculator.calculateStreak(
            scheduledDays = everyDay,
            completionDates = completions,
            anchorDateStr = "2026-11-23"
        )
        assertEquals(3, streak)
    }

    @Test
    fun testRestDayDoesNotBreakStreak() {
        // Mon-Sat habit (Sunday is a rest day, 7 not in scheduledDays)
        val monToSat = setOf(1, 2, 3, 4, 5, 6)
        // Nov 21 was Sat (completed)
        // Nov 22 was Sun (rest day, NOT completed)
        // Nov 23 is Mon (completed)
        val completions = setOf("2026-11-20", "2026-11-21", "2026-11-23")
        val streak = HabitStreakCalculator.calculateStreak(
            scheduledDays = monToSat,
            completionDates = completions,
            anchorDateStr = "2026-11-23"
        )
        // Streak is 3 (Nov 23 Mon + Nov 21 Sat + Nov 20 Fri; Sun 22 was skipped as a rest day)
        assertEquals(3, streak)
    }

    @Test
    fun testMissedScheduledDayBreaksStreak() {
        val monToFri = setOf(1, 2, 3, 4, 5)
        // Nov 23 is Mon (completed)
        // Nov 20 was Fri (NOT completed - missed!)
        // Nov 19 was Thu (completed)
        val completions = setOf("2026-11-19", "2026-11-23")
        val streak = HabitStreakCalculator.calculateStreak(
            scheduledDays = monToFri,
            completionDates = completions,
            anchorDateStr = "2026-11-23"
        )
        // Friday was missed -> streak broke, so only Monday counts = 1
        assertEquals(1, streak)
    }

    @Test
    fun testBackfillingRestoresStreak() {
        val monToFri = setOf(1, 2, 3, 4, 5)
        val brokenCompletions = setOf("2026-11-19", "2026-11-23")
        assertEquals(1, HabitStreakCalculator.calculateStreak(monToFri, brokenCompletions, "2026-11-23"))

        // User backfills Friday Nov 20!
        val backfilledCompletions = brokenCompletions + "2026-11-20"
        val restoredStreak = HabitStreakCalculator.calculateStreak(monToFri, backfilledCompletions, "2026-11-23")
        // Now Nov 23, 20, 19 are all contiguous across weekend rest days -> streak restored to 3!
        assertEquals(3, restoredStreak)
    }
}
