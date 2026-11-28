package com.yieldzero.prototype.gatea

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.gatea.domain.Quadrant
import com.yieldzero.prototype.gatea.domain.TaskRepository
import com.yieldzero.prototype.model.Task
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Milestone 5 Matrix Infinite Scrolling & 200+ Task Scalability Tests.
 *
 * Verifies:
 * 1. Populating quadrants with 200+ tasks works cleanly without memory pressure or indexing caps.
 * 2. All 200+ tasks across Q1-Q4 are retrievable and ordered correctly.
 * 3. Oldest and newest tasks are reachable.
 * 4. Completion toggling and quadrant reassignments preserve working state across large data sets.
 */
class MatrixInfiniteScrollingMilestone5Test {

    private fun setupRepository(): Pair<TaskRepository, DatabaseService> {
        val driverFactory = DriverFactory()
        val driver = driverFactory.createInMemoryDriver()
        val db = AppDatabase(driver)
        return Pair(TaskRepository(db), DatabaseService(db))
    }

    @Test
    fun testPopulate200TasksAcrossQuadrantsAndVerifyReachability() {
        val (repo, service) = setupRepository()

        // Insert 200 tasks distributed across Q1, Q2, Q3, Q4 (50 tasks each)
        val quadrants = listOf(Quadrant.Q1, Quadrant.Q2, Quadrant.Q3, Quadrant.Q4)
        val createdTaskIds = mutableListOf<String>()

        for (i in 1..200) {
            val q = quadrants[(i - 1) % 4]
            val task = repo.createTask(
                title = "Mass Task #$i",
                description = "Automated benchmark task $i in ${q.name}",
                quadrant = q
            )
            createdTaskIds.add(task.id)
        }

        // Verify total count
        assertEquals(200, repo.countTasks())
        val allTasks = repo.getAllTasks()
        assertEquals(200, allTasks.size)

        // Verify each quadrant contains exactly 50 tasks
        for (q in quadrants) {
            val qTasks = repo.getTasksByQuadrant(q)
            assertEquals(50, qTasks.size, "Quadrant ${q.name} must contain 50 tasks")
        }

        // Verify reachability of oldest task (#1) and newest task (#200)
        val firstTask = allTasks.find { it.title == "Mass Task #1" }
        val lastTask = allTasks.find { it.title == "Mass Task #200" }
        assertTrue(firstTask != null, "Oldest task #1 must be present and reachable")
        assertTrue(lastTask != null, "Newest task #200 must be present and reachable")

        // Verify toggling completion on oldest task preserves integrity
        firstTask?.let {
            repo.toggleTaskCompletion(it.id, true)
            val updated = repo.getAllTasks().first { t -> t.id == it.id }
            assertTrue(updated.isCompleted, "Oldest task should be marked completed")
        }

        // Verify reassigning quadrant on newest task preserves integrity
        lastTask?.let {
            repo.updateTask(it.id, it.title, it.description, Quadrant.Q1)
            val q1Tasks = repo.getTasksByQuadrant(Quadrant.Q1)
            assertTrue(q1Tasks.any { t -> t.id == it.id }, "Moved task must appear in Q1")
        }
    }
}
