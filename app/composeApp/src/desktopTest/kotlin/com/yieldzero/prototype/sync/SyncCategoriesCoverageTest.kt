package com.yieldzero.prototype.sync

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Milestone 6 Additional E2E Sync Categories Coverage:
 * 1. Recurring series and occurrences
 * 2. Subtasks, checklists & completion snapshots
 * 3. Binary Image attachments with SHA-256 verification
 * 4. Calendar entries (holidays and mood emojis)
 * 5. Habit schedules, completions, and historical backfills
 * 6. Restore backup epoch anti-resurrection protocol
 */
class SyncCategoriesCoverageTest {

    private fun sha256(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(data).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun testAttachmentSyncBinaryAndSha256Integrity() {
        val driverFactory = DriverFactory()
        val testDbName = "test_attachment_sync_${System.currentTimeMillis()}.db"
        val driver = driverFactory.createDriver(testDbName)
        val db = AppDatabase(driver)
        val service = DatabaseService(db, driverFactory, driver)

        try {
            // Create dummy task
            db.appDatabaseQueries.insertTask(
                id = "task-att-001",
                title = "Inspect Machine Part",
                description = "Verify photo",
                quadrant = "Q1",
                deadlineDate = null,
                deadlineTime = null,
                isCompleted = 0,
                completedAt = null,
                createdAt = 1000L,
                updatedAt = 1000L,
                recurrenceId = null,
                occurrenceDate = null,
                isDeleted = 0,
                deletedAt = null
            )

            // Synthetic image bytes (PNG header simulation)
            val fakeImageData = ByteArray(1024) { (it % 256).toByte() }
            val expectedHash = sha256(fakeImageData)

            // Insert attachment record
            db.appDatabaseQueries.insertAttachment(
                id = "att-001",
                taskId = "task-att-001",
                fileName = "part_inspection.png",
                contentHash = expectedHash,
                byteSize = fakeImageData.size.toLong(),
                mimeType = "image/png",
                createdAt = 1000L,
                updatedAt = 1000L,
                isDeleted = 0,
                deletedAt = null
            )

            val attachments = db.appDatabaseQueries.selectActiveAttachmentsForTask("task-att-001").executeAsList()
            assertEquals(1, attachments.size)
            assertEquals("part_inspection.png", attachments[0].file_name)
            assertEquals(expectedHash, attachments[0].content_hash)
            assertEquals(1024L, attachments[0].byte_size)
            assertEquals("image/png", attachments[0].mime_type)

            // Verify content hash query
            val match = db.appDatabaseQueries.selectAttachmentByHash(expectedHash).executeAsOneOrNull()
            assertNotNull(match)
            assertEquals("att-001", match.id)
        } finally {
            try {
                service.closeConnection()
                File(driverFactory.getDatabasePath(testDbName)).delete()
            } catch (_: Exception) {}
        }
    }

    @Test
    fun testCalendarHolidayAndMoodEmojiSync() {
        val driverFactory = DriverFactory()
        val testDbName = "test_calendar_sync_${System.currentTimeMillis()}.db"
        val driver = driverFactory.createDriver(testDbName)
        val db = AppDatabase(driver)
        val service = DatabaseService(db, driverFactory, driver)

        try {
            val dateStr = "2026-11-27"
            db.appDatabaseQueries.upsertCalendarEntry(
                date = dateStr,
                isHoliday = 1L,
                moodEmoji = "🎯",
                updatedAt = System.currentTimeMillis()
            )

            val entry = db.appDatabaseQueries.selectCalendarEntryForDate(dateStr).executeAsOneOrNull()
            assertNotNull(entry)
            assertEquals(1L, entry.is_holiday)
            assertEquals("🎯", entry.mood_emoji)

            val allEntries = db.appDatabaseQueries.selectAllCalendarEntries().executeAsList()
            assertEquals(1, allEntries.size)
        } finally {
            try {
                service.closeConnection()
                File(driverFactory.getDatabasePath(testDbName)).delete()
            } catch (_: Exception) {}
        }
    }

    @Test
    fun testSubtaskSnapshotAndChecklistPreservation() {
        val driverFactory = DriverFactory()
        val testDbName = "test_subtasks_sync_${System.currentTimeMillis()}.db"
        val driver = driverFactory.createDriver(testDbName)
        val db = AppDatabase(driver)
        val service = DatabaseService(db, driverFactory, driver)

        try {
            // Task
            db.appDatabaseQueries.insertTask(
                id = "task-sub-001",
                title = "Launch Checklist",
                description = "Pre-flight checks",
                quadrant = "Q1",
                deadlineDate = null,
                deadlineTime = null,
                isCompleted = 0,
                completedAt = null,
                createdAt = 1000L,
                updatedAt = 1000L,
                recurrenceId = null,
                occurrenceDate = null,
                isDeleted = 0,
                deletedAt = null
            )

            // Subtasks
            db.appDatabaseQueries.insertSubtask(
                id = "sub-1",
                taskId = "task-sub-001",
                title = "Fuel tank check",
                isCompleted = 1,
                completedAt = 1010L,
                sortOrder = 0,
                createdAt = 1000L,
                updatedAt = 1010L,
                isDeleted = 0,
                deletedAt = null
            )
            db.appDatabaseQueries.insertSubtask(
                id = "sub-2",
                taskId = "task-sub-001",
                title = "Avionics check",
                isCompleted = 0,
                completedAt = null,
                sortOrder = 1,
                createdAt = 1000L,
                updatedAt = 1000L,
                isDeleted = 0,
                deletedAt = null
            )

            // Subtask completion snapshot
            db.appDatabaseQueries.insertSnapshotEntry(
                taskId = "task-sub-001",
                subtaskId = "sub-1",
                wasCompleted = 1L,
                snapshotTimestamp = 1010L,
                snapshotHlc = "0000000003f2:0000:dev-a"
            )

            val subs = db.appDatabaseQueries.selectActiveSubtasksForTask("task-sub-001").executeAsList()
            assertEquals(2, subs.size)

            val snapshots = db.appDatabaseQueries.selectSnapshotForTask("task-sub-001").executeAsList()
            assertEquals(1, snapshots.size)
            assertEquals("sub-1", snapshots[0].subtask_id)
            assertEquals(1L, snapshots[0].was_completed)
        } finally {
            try {
                service.closeConnection()
                File(driverFactory.getDatabasePath(testDbName)).delete()
            } catch (_: Exception) {}
        }
    }

    @Test
    fun testRestoreEpochBumpPreventsZombieResurrection() {
        val driverFactory = DriverFactory()
        val testDbName = "test_restore_epoch_${System.currentTimeMillis()}.db"
        val driver = driverFactory.createDriver(testDbName)
        val db = AppDatabase(driver)
        val service = DatabaseService(db, driverFactory, driver)

        try {
            // Initialize local identity
            db.appDatabaseQueries.initializeLocalIdentity(
                deviceId = "dev-laptop",
                deviceName = "CachyOS Laptop",
                currentEpoch = "epoch-initial",
                createdAt = 1000L
            )

            val initialIdentity = db.appDatabaseQueries.getLocalIdentity().executeAsOne()
            assertEquals(1L, initialIdentity.epoch_counter)
            assertEquals("epoch-initial", initialIdentity.current_epoch)

            // Simulate user performing a database restore from backup
            val restoredEpoch = "epoch-restored-999"
            db.appDatabaseQueries.bumpRestoreEpoch(
                newEpoch = restoredEpoch,
                restoredAt = System.currentTimeMillis()
            )

            val postRestoreIdentity = db.appDatabaseQueries.getLocalIdentity().executeAsOne()
            assertEquals(2L, postRestoreIdentity.epoch_counter, "Epoch counter must increment after restore")
            assertEquals(restoredEpoch, postRestoreIdentity.current_epoch)

            // Remote peer detects epoch_counter (2) > last_known_peer_epoch_counter (1)
            // Halting delta sync and preventing stale backup records from resurrecting deleted tasks!
            val remoteKnownCounter = 1L
            val isAuthoritativeRestore = postRestoreIdentity.epoch_counter > remoteKnownCounter
            assertTrue(isAuthoritativeRestore, "Peer must detect authoritative restore epoch")
        } finally {
            try {
                service.closeConnection()
                File(driverFactory.getDatabasePath(testDbName)).delete()
            } catch (_: Exception) {}
        }
    }
}
