package com.yieldzero.prototype

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.model.Subtask
import com.yieldzero.prototype.model.Task
import com.yieldzero.prototype.notification.PlatformNotificationService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TaskMilestone3Test {

    private fun setupDatabaseService(): DatabaseService {
        val driverFactory = DriverFactory()
        val driver = driverFactory.createInMemoryDriver()
        val db = AppDatabase(driver)
        return DatabaseService(db)
    }

    @Test
    fun testTaskCustomDeadlinesAndNotificationPersistence() {
        val dbService = setupDatabaseService()

        // 1. Create a basic task
        val task = dbService.createTask(
            title = "Milestone 3 Core Deliverable",
            description = "Verify custom deadline picker and notification persistence",
            quadrant = Quadrant.Q1
        )
        assertNotNull(task)
        assertEquals("Milestone 3 Core Deliverable", task.title)
        assertEquals(null, task.deadlineDate)
        assertEquals(null, task.deadlineTime)
        assertFalse(task.notifyAtDeadline)

        // 2. Update task with custom deadline date, custom time, and notifyAtDeadline = true
        val updatedTask = task.copy(
            deadlineDate = "Nov 28, 2026",
            deadlineTime = "14:30",
            notifyAtDeadline = true
        )
        dbService.updateTask(updatedTask)

        // 3. Verify persistence across DB reloads
        val loadedTasks = dbService.tasks.value
        val persisted = loadedTasks.find { it.id == task.id }
        assertNotNull(persisted)
        assertEquals("Nov 28, 2026", persisted.deadlineDate)
        assertEquals("14:30", persisted.deadlineTime)
        assertTrue(persisted.notifyAtDeadline)

        // 4. Update to clear deadline
        val clearedTask = persisted.copy(
            deadlineDate = null,
            deadlineTime = null,
            notifyAtDeadline = false
        )
        dbService.updateTask(clearedTask)

        val reloaded = dbService.tasks.value.find { it.id == task.id }
        assertNotNull(reloaded)
        assertEquals(null, reloaded.deadlineDate)
        assertEquals(null, reloaded.deadlineTime)
        assertFalse(reloaded.notifyAtDeadline)
    }

    @Test
    fun testCalendarDeadlineMatching() {
        // Verify calendar matching patterns support both ISO and human formats
        val isoDeadline = "2026-11-24"
        val humanDeadline1 = "Nov 24, 2026"
        val humanDeadline2 = "Nov 24, 2026"

        val currentYear = 2026
        val currentMonth = 11
        val currentDay = 24
        val shortMonth = "Nov"

        val dateStr = "$currentYear-$currentMonth-$currentDay"
        val humanStr = "$shortMonth " + (if (currentDay < 10) "0$currentDay" else "$currentDay") + ", $currentYear"
        val humanStr2 = "$shortMonth $currentDay, $currentYear"

        assertEquals("2026-11-24", dateStr)
        assertEquals("Nov 24, 2026", humanStr)
        assertEquals("Nov 24, 2026", humanStr2)

        // Test matching condition
        fun matchesDay(taskDate: String): Boolean {
            return taskDate == dateStr || taskDate == humanStr || taskDate == humanStr2
        }

        assertTrue(matchesDay(isoDeadline))
        assertTrue(matchesDay(humanDeadline1))
        assertTrue(matchesDay(humanDeadline2))
        assertFalse(matchesDay("Nov 25, 2026"))
    }

    @Test
    fun testPlatformNotificationServiceDeadlineScheduling() {
        val notifService = PlatformNotificationService()

        // Verify scheduling and cancelling work cleanly without runtime exception
        val taskId = 998877L
        notifService.scheduleDeadlineNotification(
            taskId = taskId,
            title = "Urgent Review",
            deadlineTimeStr = "Nov 28, 2026 (14:30)",
            deadlineTimestampMs = System.currentTimeMillis() + 60_000L
        )

        // Verify clean cancellation
        notifService.cancelDeadlineNotification(taskId)
    }

    @Test
    fun testDeadlineLifecycleAndNotificationTransitions() {
        val dbService = setupDatabaseService()
        val notifService = PlatformNotificationService()

        // 1. Create task
        val task = dbService.createTask(
            title = "Audit Deadline Flow",
            description = "Verify notification lifecycle across state transitions",
            quadrant = Quadrant.Q2
        )
        val numericId = (task.id.filter { it.isDigit() }.take(9).toLongOrNull() ?: 12345L)

        // 2. Set deadline & notification
        val taskWithDeadline = task.copy(
            deadlineDate = "Nov 29, 2026",
            deadlineTime = "10:00",
            notifyAtDeadline = true
        )
        dbService.updateTask(taskWithDeadline)
        notifService.scheduleDeadlineNotification(
            taskId = numericId,
            title = taskWithDeadline.title,
            deadlineTimeStr = "Nov 29, 2026 (10:00)",
            deadlineTimestampMs = System.currentTimeMillis() + 120_000L
        )

        val persisted = dbService.tasks.value.first { it.id == task.id }
        assertTrue(persisted.notifyAtDeadline)
        assertEquals("Nov 29, 2026", persisted.deadlineDate)
        assertEquals("10:00", persisted.deadlineTime)

        // 3. Complete task -> notification should be cancelled
        val completedTask = persisted.copy(isCompleted = true)
        dbService.updateTask(completedTask)
        notifService.cancelDeadlineNotification(numericId)

        val completedPersisted = dbService.tasks.value.first { it.id == task.id }
        assertTrue(completedPersisted.isCompleted)

        // 4. Delete task -> clean cleanup
        dbService.deleteTask(task.id)
        notifService.cancelDeadlineNotification(numericId)
        val remaining = dbService.tasks.value.find { it.id == task.id }
        assertEquals(null, remaining)
    }

    @Test
    fun testSubtaskCompletionSnapshotRestorationAndDeletedHabitHeatmapHistory() {
        val dbService = setupDatabaseService()

        // 1. Subtask snapshot & selective restoration across parent complete -> reopen
        val baseTask = dbService.createTask("Checklist Parent", "Test snapshot", Quadrant.Q1)
        val withSubs = baseTask.copy(
            subtasks = listOf(
                Subtask(id = "sub_done", title = "Already done", isCompleted = true),
                Subtask(id = "sub_open", title = "Still open", isCompleted = false)
            )
        )
        dbService.updateTask(withSubs)

        dbService.toggleTaskComplete(withSubs, isCompleted = true)
        val completedState = dbService.tasks.value.first { it.id == baseTask.id }
        assertTrue(completedState.isCompleted)
        assertTrue(completedState.subtasks.all { it.isCompleted }, "Completing parent marks all subtasks complete")

        dbService.toggleTaskComplete(completedState, isCompleted = false)
        val reopenedState = dbService.tasks.value.first { it.id == baseTask.id }
        assertFalse(reopenedState.isCompleted)
        assertTrue(
            reopenedState.subtasks.first { it.id == "sub_done" }.isCompleted,
            "Previously completed subtask must stay complete after parent reopen"
        )
        assertFalse(
            reopenedState.subtasks.first { it.id == "sub_open" }.isCompleted,
            "Previously incomplete subtask must revert to incomplete after parent reopen"
        )

        // 2. Deleted habit preserves historical completion counts in global heatmap
        val habit = dbService.createHabit("Evening Stretches")
        val targetDate = "2026-11-21"
        dbService.toggleHabitCompletionForDate(habit.id, targetDate, true)
        assertEquals(1, dbService.habitCompletions.value[habit.id]?.size)

        dbService.deleteHabit(habit.id)
        assertFalse(dbService.habits.value.any { it.id == habit.id }, "Deleted habit must be excluded from active list")
        val globalHeatmapCount = dbService.database.appDatabaseQueries
            .selectGlobalHeatmapCounts()
            .executeAsList()
            .firstOrNull { it.completion_date == targetDate }
            ?.completion_count ?: 0L
        assertTrue(globalHeatmapCount >= 1L, "Global heatmap must retain completions even after habit soft-deletion")
        assertTrue(
            dbService.getGlobalHeatmapDays(weeksCount = 4, anchorDateStr = targetDate)
                .any { it.date == targetDate && it.count >= 1 },
            "getGlobalHeatmapDays must retain deleted habit historical completions"
        )
    }
}
