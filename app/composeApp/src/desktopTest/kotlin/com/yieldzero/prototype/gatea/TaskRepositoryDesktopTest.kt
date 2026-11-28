package com.yieldzero.prototype.gatea

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.gatea.domain.Quadrant
import com.yieldzero.prototype.gatea.domain.TaskRepository
import com.yieldzero.prototype.model.Subtask
import com.yieldzero.prototype.model.Task
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TaskRepositoryDesktopTest {

    private fun setupRepository(): Pair<TaskRepository, DatabaseService> {
        val driverFactory = DriverFactory()
        val driver = driverFactory.createInMemoryDriver()
        val db = AppDatabase(driver)
        return Pair(TaskRepository(db), DatabaseService(db))
    }

    @Test
    fun testCrudOperations() {
        val (repo, _) = setupRepository()

        // 1. Create
        val task = repo.createTask("Test Task 1", "Detailed description", Quadrant.Q1)
        assertEquals("Test Task 1", task.title)
        assertEquals("Detailed description", task.description)
        assertEquals(Quadrant.Q1, task.quadrant)
        assertEquals(false, task.isCompleted)
        assertEquals(1, repo.countTasks())

        // 2. Read
        val allTasks = repo.getAllTasks()
        assertEquals(1, allTasks.size)
        assertEquals(task.id, allTasks[0].id)

        val q1Tasks = repo.getTasksByQuadrant(Quadrant.Q1)
        assertEquals(1, q1Tasks.size)

        val q2Tasks = repo.getTasksByQuadrant(Quadrant.Q2)
        assertEquals(0, q2Tasks.size)

        // 3. Update completion
        repo.toggleTaskCompletion(task.id, true)
        val updatedCompleted = repo.getAllTasks().first { it.id == task.id }
        assertTrue(updatedCompleted.isCompleted)

        // 4. Update content
        repo.updateTask(task.id, "Edited Task Title", "Updated description", Quadrant.Q2)
        val updatedContent = repo.getAllTasks().first { it.id == task.id }
        assertEquals("Edited Task Title", updatedContent.title)
        assertEquals("Updated description", updatedContent.description)
        assertEquals(Quadrant.Q2, updatedContent.quadrant)

        // 5. Delete
        repo.deleteTask(task.id)
        assertEquals(0, repo.countTasks())
    }

    @Test
    fun testAtomicTransactionCommitAndRollback() {
        val (repo, _) = setupRepository()

        // Rollback test: should insert 0 records
        val rollbackResult = repo.testTransaction(forceRollback = true)
        assertTrue(rollbackResult.success, "Rollback verification should succeed")
        assertEquals(0, repo.countTasks(), "No records should persist after rollback")

        // Commit test: should insert 3 records
        val commitResult = repo.testTransaction(forceRollback = false)
        assertTrue(commitResult.success, "Commit verification should succeed")
        assertEquals(3, repo.countTasks(), "3 records should persist after commit")
    }

    @Test
    fun testDatabaseServiceSeedAndPersistence() {
        val (_, service) = setupRepository()

        // Initially empty
        assertEquals(0, service.tasks.value.size)

        // Seed with sample data
        service.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)
        assertEquals(SampleData.initialTasks.size, service.tasks.value.size)
        assertEquals(SampleData.initialHabits.size, service.habits.value.size)

        // Add a new task
        val created = service.createTask(
            title = "Persistent Task Test",
            description = "Checking SQLite persistence",
            quadrant = com.yieldzero.prototype.model.Quadrant.Q2,
            subtasks = listOf(Subtask("st_test_1", "Subtask A", isCompleted = false))
        )
        assertTrue(service.tasks.value.any { it.id == created.id })

        // Delete task
        service.deleteTask(created.id)
        assertFalse(service.tasks.value.any { it.id == created.id })
    }

    @Test
    fun testSubtaskParentCompletionSnapshotAndRestore() {
        val (_, service) = setupRepository()

        val subtasks = listOf(
            Subtask("st_1", "Item 1", isCompleted = true),
            Subtask("st_2", "Item 2", isCompleted = false)
        )
        val parent = service.createTask(
            title = "Parent Task With Subtasks",
            quadrant = com.yieldzero.prototype.model.Quadrant.Q1,
            subtasks = subtasks
        )

        // Complete parent task
        service.toggleTaskComplete(parent, isCompleted = true)
        val completedParent = service.tasks.value.first { it.id == parent.id }
        assertTrue(completedParent.isCompleted)
        assertTrue(completedParent.subtasks.all { it.isCompleted })

        // Reopen parent task: should restore previous subtask states
        service.toggleTaskComplete(completedParent, isCompleted = false)
        val reopenedParent = service.tasks.value.first { it.id == parent.id }
        assertFalse(reopenedParent.isCompleted)
        val reopenedSubtasks = reopenedParent.subtasks
        assertTrue(reopenedSubtasks.first { it.id == "st_1" }.isCompleted, "Item 1 was previously complete")
        assertFalse(reopenedSubtasks.first { it.id == "st_2" }.isCompleted, "Item 2 was previously incomplete")
    }

    @Test
    fun testDeletedHabitPreservesHeatmapCounts() {
        val (_, service) = setupRepository()

        service.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)
        val initialHabitCount = service.habits.value.size
        val targetHabit = service.habits.value.first { !it.isCompletedToday }

        // Toggle completion today
        service.toggleHabitToday(targetHabit)
        val updatedHabit = service.habits.value.first { it.id == targetHabit.id }
        assertTrue(updatedHabit.isCompletedToday)

        // Soft-delete habit
        service.database.appDatabaseQueries.softDeleteHabit(
            deletedAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            id = targetHabit.id
        )
        service.reloadAll()

        // Habit disappears from active habits
        assertEquals(initialHabitCount - 1, service.habits.value.size)

        // But global heatmap still has counts for today!
        val globalCounts = service.database.appDatabaseQueries.selectGlobalHeatmapCounts().executeAsList()
        val todayStr = com.yieldzero.prototype.model.HabitStreakCalculator.todayIsoDate()
        val todayCount = globalCounts.find { it.completion_date == todayStr }?.completion_count ?: 0L
        assertTrue(todayCount >= 1L, "Deleted habit completion must be preserved in global heatmap")
    }

    @Test
    fun testProcessRestartPersistenceWithDiskDatabase() {
        val testDbFile = File(System.getProperty("java.io.tmpdir"), "yieldzero_restart_test_${System.currentTimeMillis()}.db")
        if (testDbFile.exists()) testDbFile.delete()

        // -------------------------------------------------------------
        // SIMULATED RUN 1: App starts fresh, creates records, persists
        // -------------------------------------------------------------
        run {
            val driver1 = JdbcSqliteDriver("jdbc:sqlite:${testDbFile.absolutePath}")
            AppDatabase.Schema.create(driver1)
            val db1 = AppDatabase(driver1)
            val service1 = DatabaseService(db1)

            service1.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)

            // Create new custom task
            val custom = service1.createTask(
                title = "Restart Survival Task",
                description = "Must survive JVM process restart",
                quadrant = com.yieldzero.prototype.model.Quadrant.Q2,
                deadlineDate = "Nov 29, 2026",
                deadlineTime = "14:00",
                subtasks = listOf(
                    Subtask("st_survive_1", "Subtask Alpha", isCompleted = false),
                    Subtask("st_survive_2", "Subtask Beta", isCompleted = true)
                )
            )

            // Modify quadrant of initial task
            val taskToMove = service1.tasks.value.first { it.id == "t1" }
            service1.moveQuadrant(taskToMove.id, com.yieldzero.prototype.model.Quadrant.Q4)

            // Complete custom task (snapshotting subtasks)
            val freshCustom = service1.tasks.value.first { it.id == custom.id }
            service1.toggleTaskComplete(freshCustom, isCompleted = true)

            // Close driver 1 completely (simulating process termination)
            driver1.close()
        }

        assertTrue(testDbFile.exists() && testDbFile.length() > 0, "Database file must physically exist on disk")

        // -------------------------------------------------------------
        // SIMULATED RUN 2: App starts up again, reconnects to same file
        // -------------------------------------------------------------
        run {
            val driver2 = JdbcSqliteDriver("jdbc:sqlite:${testDbFile.absolutePath}")
            val db2 = AppDatabase(driver2)
            val service2 = DatabaseService(db2)

            // Attempt to seed - should be a NO-OP because DB is not empty
            service2.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)

            // 1. Verify custom task survived
            val restoredCustom = service2.tasks.value.find { it.title == "Restart Survival Task" }
            assertNotNull(restoredCustom, "Created task must survive process restart on disk")
            assertEquals(com.yieldzero.prototype.model.Quadrant.Q2, restoredCustom.quadrant)
            assertEquals("Nov 29, 2026", restoredCustom.deadlineDate)
            assertEquals("14:00", restoredCustom.deadlineTime)
            assertTrue(restoredCustom.isCompleted, "Task completion must survive restart")

            // 2. Verify subtask completion states survived
            assertEquals(2, restoredCustom.subtasks.size)
            assertTrue(restoredCustom.subtasks.all { it.isCompleted }, "All subtasks should be marked completed while parent is complete")

            // 3. Reopen parent and verify snapshot restoration across restarts!
            service2.toggleTaskComplete(restoredCustom, isCompleted = false)
            val reopenedCustom = service2.tasks.value.first { it.id == restoredCustom.id }
            assertFalse(reopenedCustom.isCompleted)
            assertTrue(reopenedCustom.subtasks.first { it.title == "Subtask Beta" }.isCompleted, "Subtask Beta was complete before parent completion and must be restored")
            assertFalse(reopenedCustom.subtasks.first { it.title == "Subtask Alpha" }.isCompleted, "Subtask Alpha was incomplete before parent completion and must be restored")

            // 4. Verify moved quadrant survived
            val movedTask = service2.tasks.value.first { it.id == "t1" }
            assertEquals(com.yieldzero.prototype.model.Quadrant.Q4, movedTask.quadrant, "Quadrant modification must survive process restart")

            driver2.close()
        }

        // Clean up test file
        testDbFile.delete()
    }
}
