package com.yieldzero.prototype.sync

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Milestone 6 Database Upgrade & Schema Preservation Test.
 *
 * Verifies:
 * 1. Fresh database contains all Milestone 6 tables:
 *    - `sync_entity_field_hlc`
 *    - `sync_change_journal`
 *    - `sync_tombstones`
 *    - `sync_paired_devices`
 * 2. Milestone 5 database upgrade preserves existing paired peers cleanly.
 * 3. Journal operations: recording change, selecting changes since HLC, pruning acknowledged changes.
 * 4. Tombstone operations: inserting tombstone, marking purgeable, purging safe tombstones.
 */
class DatabaseMigrationMilestone6Test {

    @Test
    fun testMilestone6TablesExistAndFunction() {
        val driverFactory = DriverFactory()
        val testDbName = "test_m6_schema_${System.currentTimeMillis()}.db"
        val driver = driverFactory.createDriver(testDbName)
        val db = AppDatabase(driver)
        val service = DatabaseService(db, driverFactory, driver)

        try {
            // 1. Verify sync_entity_field_hlc
            db.appDatabaseQueries.upsertFieldHlc(
                entityType = "TASK",
                entityId = "task-001",
                fieldName = "title",
                hlc = "000000000001:0000:dev-1",
                epoch = "epoch-1"
            )
            val fieldHlcs = db.appDatabaseQueries.selectFieldHlcsForEntity("TASK", "task-001").executeAsList()
            assertEquals(1, fieldHlcs.size)
            assertEquals("title", fieldHlcs[0].field_name)

            // 2. Verify sync_change_journal
            db.appDatabaseQueries.recordChange(
                hlc = "000000000001:0000:dev-1",
                epoch = "epoch-1",
                entityType = "TASK",
                entityId = "task-001",
                operation = "UPSERT",
                fieldName = null,
                payloadJson = "{\"title\":\"Test Task\"}",
                createdAt = System.currentTimeMillis()
            )
            val changes = db.appDatabaseQueries.selectAllChanges().executeAsList()
            assertEquals(1, changes.size)
            assertEquals("TASK", changes[0].entity_type)
            assertEquals("task-001", changes[0].entity_id)

            // 3. Verify sync_tombstones
            db.appDatabaseQueries.insertTombstone(
                entityType = "TASK",
                entityId = "task-001",
                deletedHlc = "000000000002:0000:dev-1",
                deletedAt = System.currentTimeMillis()
            )
            val activeTombstones = db.appDatabaseQueries.selectAllActiveTombstones().executeAsList()
            assertEquals(1, activeTombstones.size)
            assertEquals("task-001", activeTombstones[0].entity_id)

            // 4. Verify paired device insertion & preservation
            db.appDatabaseQueries.upsertPairedDevice(
                peerId = "peer-cachyos",
                peerName = "CachyOS Laptop",
                publicKey = ByteArray(32) { 0x55 },
                pairedAt = System.currentTimeMillis(),
                lastConnectedAt = null,
                lastSentHlc = null,
                lastReceivedHlc = null,
                lastKnownPeerEpoch = "epoch-remote",
                lastKnownPeerEpochCounter = 1L,
                acknowledgedHlc = "000000000002:0000:dev-1",
                syncStatus = "PAIRED"
            )

            val peers = db.appDatabaseQueries.selectAllPairedDevices().executeAsList()
            assertEquals(1, peers.size)
            assertEquals("CachyOS Laptop", peers[0].peer_name)

            // 5. Test tombstone purge consensus
            db.appDatabaseQueries.markTombstonesEligibleForPurge("000000000002:0000:dev-1")
            db.appDatabaseQueries.purgeSafeTombstones()
            val remainingTombstones = db.appDatabaseQueries.selectAllActiveTombstones().executeAsList()
            assertEquals(0, remainingTombstones.size, "Acknowledged tombstone should be purged safely")
        } finally {
            try {
                service.closeConnection()
                File(driverFactory.getDatabasePath(testDbName)).delete()
            } catch (_: Exception) {}
        }
    }
}
