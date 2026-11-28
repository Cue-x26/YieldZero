package com.yieldzero.prototype

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.model.*
import kotlin.test.*

class RecurrenceEngineTest {

    @Test
    fun testDailyRecurrenceCalculations() {
        val rule1 = RecurrenceRule(RecurrenceInterval.DAILY, intervalValue = 1)
        val next1 = RecurrenceEngine.calculateNextOccurrenceDate("2026-11-23", rule1)
        assertEquals("2026-11-24", next1)

        val rule3 = RecurrenceRule(RecurrenceInterval.DAILY, intervalValue = 3)
        val next3 = RecurrenceEngine.calculateNextOccurrenceDate("2026-11-28", rule3)
        assertEquals("2026-12-01", next3)
    }

    @Test
    fun testWeeklyRecurrenceWithWeekdayMatching() {
        // 2026-11-23 is Monday (dow = 1)
        // Rule: Mon, Wed, Fri
        val rule = RecurrenceRule(
            interval = RecurrenceInterval.WEEKLY,
            intervalValue = 1,
            daysOfWeek = setOf(1, 3, 5) // Mon, Wed, Fri
        )

        // Starting from Monday, next should be Wednesday (2026-11-25)
        val nextWed = RecurrenceEngine.calculateNextOccurrenceDate("2026-11-23", rule)
        assertEquals("2026-11-25", nextWed)

        // Starting from Wednesday, next should be Friday (2026-11-27)
        val nextFri = RecurrenceEngine.calculateNextOccurrenceDate("2026-11-25", rule)
        assertEquals("2026-11-27", nextFri)

        // Starting from Friday, next should cycle to next Monday (2026-11-30)
        val nextMon = RecurrenceEngine.calculateNextOccurrenceDate("2026-11-27", rule)
        assertEquals("2026-11-30", nextMon)
    }

    @Test
    fun testMonthlyRecurrenceWithMonthEndClamping() {
        val rule = RecurrenceRule(RecurrenceInterval.MONTHLY, intervalValue = 1)

        // Jan 31 -> Feb 28 in non-leap year (2026)
        val feb2026 = RecurrenceEngine.calculateNextOccurrenceDate("2026-01-31", rule)
        assertEquals("2026-02-28", feb2026)

        // Jan 31 -> Feb 29 in leap year (2028)
        val feb2028 = RecurrenceEngine.calculateNextOccurrenceDate("2028-01-31", rule)
        assertEquals("2028-02-29", feb2028)

        // Aug 31 -> Sep 30 (September has 30 days)
        val sep2026 = RecurrenceEngine.calculateNextOccurrenceDate("2026-08-31", rule)
        assertEquals("2026-09-30", sep2026)
    }

    @Test
    fun testYearlyRecurrenceWithLeapYearClamping() {
        val rule = RecurrenceRule(RecurrenceInterval.YEARLY, intervalValue = 1)

        // Feb 29, 2028 -> Feb 28, 2029 (non-leap year clamped)
        val next = RecurrenceEngine.calculateNextOccurrenceDate("2028-02-29", rule)
        assertEquals("2029-02-28", next)
    }

    @Test
    fun testTaskCompletionAutoInstantiatesNextOccurrenceInDatabase() {
        val driverFactory = DriverFactory()
        val driver = driverFactory.createInMemoryDriver()
        val db = AppDatabase(driver)
        val dbService = DatabaseService(db, driverFactory)

        val rule = RecurrenceRule(RecurrenceInterval.DAILY, intervalValue = 1)
        val task = dbService.createTask(
            title = "Recurring Standup Note",
            description = "Daily standup discussion",
            quadrant = Quadrant.Q1,
            deadlineDate = "2026-11-23",
            deadlineTime = "09:30",
            subtasks = listOf(Subtask("st_1", "Draft items", isCompleted = true)),
            recurrenceRule = rule
        )

        assertEquals("2026-11-23", task.deadlineDate)
        assertFalse(task.isCompleted)

        // Toggle task complete
        dbService.toggleTaskComplete(task, isCompleted = true)

        val allTasks = dbService.tasks.value
        // Original task should be completed
        val originalCompleted = allTasks.find { it.id == task.id }
        assertNotNull(originalCompleted)
        assertTrue(originalCompleted.isCompleted)

        // Next occurrence should be instantiated with deadline tomorrow (2026-11-24)
        val nextOccurrence = allTasks.find { it.title == "Recurring Standup Note" && !it.isCompleted }
        assertNotNull(nextOccurrence, "Next occurrence must be automatically instantiated")
        assertEquals("2026-11-24", nextOccurrence.deadlineDate)
        assertEquals(Quadrant.Q1, nextOccurrence.quadrant)
        assertEquals(1, nextOccurrence.subtasks.size)
        // Next occurrence subtasks must be reset to uncompleted
        assertFalse(nextOccurrence.subtasks.first().isCompleted)
    }
}
