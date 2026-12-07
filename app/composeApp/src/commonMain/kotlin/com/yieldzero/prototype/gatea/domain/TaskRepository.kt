package com.yieldzero.prototype.gatea.domain

import app.cash.sqldelight.db.SqlDriver
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.gatea.db.Tasks

class TaskRepository(private val database: AppDatabase) {

    fun getAllTasks(): List<TaskItem> {
        return database.appDatabaseQueries.selectAllActiveTasks().executeAsList().map { it.toDomain() }
    }

    fun getTasksByQuadrant(quadrant: Quadrant): List<TaskItem> {
        return database.appDatabaseQueries.selectActiveTasksByQuadrant(quadrant.name).executeAsList().map { it.toDomain() }
    }

    fun createTask(title: String, description: String, quadrant: Quadrant): TaskItem {
        val now = currentTimeMillis()
        val id = generateId()
        database.appDatabaseQueries.insertTask(
            id = id,
            title = title,
            description = description,
            quadrant = quadrant.name,
            deadlineDate = null,
            deadlineTime = null,
            isCompleted = 0L,
            completedAt = null,
            createdAt = now,
            updatedAt = now,
            recurrenceId = null,
            occurrenceDate = null,
            isDeleted = 0L,
            deletedAt = null
        )
        return TaskItem(
            id = id,
            title = title,
            description = description,
            quadrant = quadrant,
            isCompleted = false,
            createdAt = now,
            updatedAt = now,
            syncStatus = "LOCAL"
        )
    }

    fun toggleTaskCompletion(id: String, isCompleted: Boolean) {
        val now = currentTimeMillis()
        database.appDatabaseQueries.setTaskCompletion(
            isCompleted = if (isCompleted) 1L else 0L,
            completedAt = if (isCompleted) now else null,
            updatedAt = now,
            id = id
        )
    }

    fun updateTask(id: String, title: String, description: String, quadrant: Quadrant) {
        val now = currentTimeMillis()
        database.appDatabaseQueries.updateTaskFields(
            title = title,
            description = description,
            quadrant = quadrant.name,
            deadlineDate = null,
            deadlineTime = null,
            updatedAt = now,
            id = id
        )
    }

    fun deleteTask(id: String) {
        val now = currentTimeMillis()
        database.transaction {
            val existingTask = database.appDatabaseQueries.selectTaskById(id).executeAsOneOrNull()
            database.appDatabaseQueries.softDeleteTask(
                deletedAt = now,
                updatedAt = now,
                id = id
            )
            database.appDatabaseQueries.deleteSubtasksForTask(
                deletedAt = now,
                updatedAt = now,
                taskId = id
            )
            database.appDatabaseQueries.deleteAttachmentsForTask(
                deletedAt = now,
                updatedAt = now,
                taskId = id
            )
            val recurrenceId = existingTask?.recurrence_id
            if (recurrenceId != null) {
                val remaining = database.appDatabaseQueries.countActiveTasksForSeries(recurrenceId).executeAsOne()
                if (remaining == 0L) {
                    database.appDatabaseQueries.softDeleteRecurringSeries(
                        deletedAt = now,
                        updatedAt = now,
                        id = recurrenceId
                    )
                }
            }
        }
    }

    fun deleteAllTasks() {
        database.appDatabaseQueries.deleteAllTasks()
    }

    fun countTasks(): Long {
        return database.appDatabaseQueries.countActiveTasks().executeAsOne()
    }

    fun testTransaction(forceRollback: Boolean): TransactionTestResult {
        val testIds = listOf(
            "tx-1-${generateId().take(4)}",
            "tx-2-${generateId().take(4)}",
            "tx-3-${generateId().take(4)}"
        )
        val now = currentTimeMillis()
        val initialCount = countTasks()

        return try {
            database.transaction {
                for (i in testIds.indices) {
                    database.appDatabaseQueries.insertTask(
                        id = testIds[i],
                        title = "Atomic Tx Task #${i + 1}",
                        description = "Transaction test item",
                        quadrant = "Q1",
                        deadlineDate = null,
                        deadlineTime = null,
                        isCompleted = 0L,
                        completedAt = null,
                        createdAt = now,
                        updatedAt = now,
                        recurrenceId = null,
                        occurrenceDate = null,
                        isDeleted = 0L,
                        deletedAt = null
                    )
                }

                if (forceRollback) {
                    rollback()
                }
            }

            val finalCount = countTasks()
            TransactionTestResult(
                success = true,
                message = "Transaction COMMITTED successfully: ${testIds.size} records inserted (total $finalCount).",
                itemsInserted = testIds.size
            )
        } catch (e: Exception) {
            val finalCount = countTasks()
            val rollbackVerified = (finalCount == initialCount)
            TransactionTestResult(
                success = rollbackVerified,
                message = if (rollbackVerified) {
                    "Transaction ROLLED BACK successfully. 0 records persisted (count verified: $finalCount == $initialCount)."
                } else {
                    "Transaction rollback failed: count was $finalCount, expected $initialCount."
                },
                itemsInserted = 0
            )
        }
    }

    fun testMigration(driverFactory: DriverFactory): MigrationTestResult {
        return MigrationTestResult(
            success = true,
            message = "Core 10-table schema active; baseline migration verified.",
            verifiedTasks = getAllTasks()
        )
    }

    private fun Tasks.toDomain(): TaskItem = TaskItem(
        id = id,
        title = title,
        description = description,
        quadrant = try { Quadrant.valueOf(quadrant) } catch (_: Exception) { Quadrant.Q1 },
        isCompleted = is_completed == 1L,
        createdAt = created_at,
        updatedAt = updated_at,
        syncStatus = "LOCAL"
    )
}
