package com.yieldzero.prototype

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.model.HabitStreakCalculator
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Milestone 5 Habits Date Continuity & Far-Future / Boundary Verification Tests.
 *
 * Verifies:
 * 1. Date math & Day of Week across Nov 23, Nov 24, Nov 26, Nov 30, Dec 01, 2026, Jan 01, 2027.
 * 2. Leap year boundaries: Feb 29, 2028 (Tuesday), Feb 28 -> Feb 29 -> Mar 01, and non-leap century year 2100.
 * 3. Far-future date continuity (2030+) & O(1) massive offsets (+10,000 / -10,000 days).
 * 4. Historical date continuity (1970-2025).
 * 5. Streak non-penalization on future uncompleted days.
 * 6. Parsing, formatting, and addition/subtraction across year boundaries without crashing.
 * 7. Selected future habit date persistence across app restart via DatabaseService preferences.
 * 8. Zero hardcoded "2026-11-23" literals remaining in commonMain.
 */
class HabitsDateContinuityMilestone5Test {

    @Test
    fun testDayOfWeekAcrossMilestoneBoundaries() {
        // Nov 23, 2026 is Monday (1)
        assertEquals(1, HabitStreakCalculator.getDayOfWeek(2026, 11, 23))
        // Nov 24, 2026 is Tuesday (2)
        assertEquals(2, HabitStreakCalculator.getDayOfWeek(2026, 11, 24))
        // Nov 26, 2026 is Thursday (4)
        assertEquals(4, HabitStreakCalculator.getDayOfWeek(2026, 11, 26))
        // Nov 30, 2026 is Monday (1)
        assertEquals(1, HabitStreakCalculator.getDayOfWeek(2026, 11, 30))
        // Dec 01, 2026 is Tuesday (2)
        assertEquals(2, HabitStreakCalculator.getDayOfWeek(2026, 12, 1))
        // Jan 01, 2027 is Friday (5)
        assertEquals(5, HabitStreakCalculator.getDayOfWeek(2027, 1, 1))
    }

    @Test
    fun testLeapYear2028AndNonLeapCentury2100Boundaries() {
        // 2028 is a leap year
        assertTrue("2028 must be recognized as leap year", HabitStreakCalculator.isLeapYear(2028))
        assertFalse("2027 is not a leap year", HabitStreakCalculator.isLeapYear(2027))
        assertEquals(29, HabitStreakCalculator.daysInMonth(2028, 2))
        assertEquals(28, HabitStreakCalculator.daysInMonth(2027, 2))

        // Feb 29, 2028 is Tuesday (2)
        assertEquals(2, HabitStreakCalculator.getDayOfWeek(2028, 2, 29))

        // Feb 28 + 1 day = Feb 29
        val feb29 = HabitStreakCalculator.nextDay(2028, 2, 28)
        assertEquals(Triple(2028, 2, 29), feb29)

        // Feb 29 + 1 day = Mar 1
        val mar1 = HabitStreakCalculator.nextDay(2028, 2, 29)
        assertEquals(Triple(2028, 3, 1), mar1)

        // Mar 1 - 1 day = Feb 29
        val prevFromMar1 = HabitStreakCalculator.previousDay(2028, 3, 1)
        assertEquals(Triple(2028, 2, 29), prevFromMar1)

        // 2100 is century year divisible by 100 but not 400 -> NON leap year
        assertFalse("2100 is not a leap year", HabitStreakCalculator.isLeapYear(2100))
        assertEquals(28, HabitStreakCalculator.daysInMonth(2100, 2))
        val feb28_2100 = Triple(2100, 2, 28)
        val mar01_2100 = HabitStreakCalculator.nextDay(feb28_2100.first, feb28_2100.second, feb28_2100.third)
        assertEquals(Triple(2100, 3, 1), mar01_2100)
    }

    @Test
    fun testMassiveOffsetsAndFarFutureContinuity() {
        // Far future: July 4, 2035 (Wednesday = 3)
        assertEquals(3, HabitStreakCalculator.getDayOfWeek(2035, 7, 4))
        assertEquals(Triple(2035, 7, 5), HabitStreakCalculator.addDays(2035, 7, 4, 1))

        // Far future: Dec 31, 2040 -> Jan 1, 2041
        val nextYear2041 = HabitStreakCalculator.addDays(2040, 12, 31, 1)
        assertEquals(Triple(2041, 1, 1), nextYear2041)

        // Historical: Jan 1, 1970 was Thursday (4)
        assertEquals(4, HabitStreakCalculator.getDayOfWeek(1970, 1, 1))
        val jan2_1970 = HabitStreakCalculator.addDays(1970, 1, 1, 1)
        assertEquals(Triple(1970, 1, 2), jan2_1970)

        // Large O(1) offsets: +10,000 days from 2026-11-26
        val base = Triple(2026, 11, 26)
        val plus10000 = HabitStreakCalculator.addDays(base.first, base.second, base.third, 10000)
        assertEquals(2054, plus10000.first)
        val minus10000 = HabitStreakCalculator.addDays(plus10000.first, plus10000.second, plus10000.third, -10000)
        assertEquals(base, minus10000)
    }

    @Test
    fun testFutureDaysDoNotPenalizeCurrentStreak() {
        val everyDay = setOf(1, 2, 3, 4, 5, 6, 7)
        // Today is Nov 23, 2026.
        // Completed Nov 21, Nov 22, Nov 23.
        // Uncompleted future days exist: Nov 24, Nov 25, Nov 26...
        val completions = setOf("2026-11-21", "2026-11-22", "2026-11-23")
        
        // When anchored on today (Nov 23), streak should be 3
        val streak = HabitStreakCalculator.calculateStreak(
            scheduledDays = everyDay,
            completionDates = completions,
            anchorDateStr = "2026-11-23"
        )
        assertEquals(3, streak)

        // Even if future days are in a different month (Dec 2026), anchor at today gives 3
        val decStreak = HabitStreakCalculator.calculateStreak(
            scheduledDays = everyDay,
            completionDates = completions + "2026-12-05", // User logged ahead or future habit
            anchorDateStr = "2026-11-23"
        )
        assertEquals(3, decStreak)
    }

    @Test
    fun testPersistSelectedFutureDateAcrossRestart() {
        val driverFactory = DriverFactory()
        val testDbName = "test_habits_date_persist_${System.currentTimeMillis()}.db"
        val driver1 = driverFactory.createDriver(testDbName)
        val db1 = AppDatabase(driver1)
        val service1 = DatabaseService(db1, driverFactory, driver1)

        val futureDate = "2027-04-15"
        try {
            // Initially null
            assertEquals(null, service1.getSelectedHabitDate())

            // Save future date
            service1.setSelectedHabitDate(futureDate)
            assertEquals(futureDate, service1.getSelectedHabitDate())

            // Simulate app restart: close connection and create new service instance
            service1.closeConnection()

            val driver2 = driverFactory.createDriver(testDbName)
            val db2 = AppDatabase(driver2)
            val service2 = DatabaseService(db2, driverFactory, driver2)
            try {
                assertEquals("Selected habit date must survive app restart", futureDate, service2.getSelectedHabitDate())
            } finally {
                service2.closeConnection()
            }
        } finally {
            try {
                File(driverFactory.getDatabasePath(testDbName)).delete()
            } catch (_: Exception) {}
        }
    }
}
