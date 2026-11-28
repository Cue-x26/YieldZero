package com.yieldzero.prototype.gatea

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Milestone 5 Device Pairing Cleanliness & Schema Verification Tests.
 *
 * Verifies:
 * 1. Fresh database initialization contains 0 rows in sync_paired_devices table
 *    (no hardcoded or seeded CachyOS laptop peer records).
 * 2. Inserting a legitimate authenticated paired device persists across database connections.
 * 3. Database upgrade/reopen preserves legitimate paired devices.
 * 4. DatabaseService methods `getPairedDeviceNames`, `registerPairedDevice`, and `unpairDevice` work cleanly.
 */
class PairingCleanlinessAndUpgradeMilestone5Test {

    @Test
    fun testFreshDatabaseHasZeroPairedDevices() {
        val driverFactory = DriverFactory()
        val testDbName = "test_clean_pairing_${System.currentTimeMillis()}.db"
        val driver = driverFactory.createDriver(testDbName)
        val db = AppDatabase(driver)
        val service = DatabaseService(db, driverFactory, driver)

        try {
            val pairedDevices = db.appDatabaseQueries.selectAllPairedDevices().executeAsList()
            assertEquals(0, pairedDevices.size, "Fresh database must have ZERO paired devices seeded")
            assertEquals(0, service.getPairedDeviceNames().size, "Service paired device names must be empty on fresh install")
        } finally {
            try {
                service.closeConnection()
                File(driverFactory.getDatabasePath(testDbName)).delete()
            } catch (_: Exception) {}
        }
    }

    @Test
    fun testLegitimatePairingPersistsAcrossConnectionReopen() {
        val driverFactory = DriverFactory()
        val testDbName = "test_persist_pairing_${System.currentTimeMillis()}.db"
        val driver1 = driverFactory.createDriver(testDbName)
        val db1 = AppDatabase(driver1)
        val service1 = DatabaseService(db1, driverFactory, driver1)

        val peerId = "peer_samsung_galaxy_a15"
        val peerName = "Samsung Galaxy A15"

        try {
            // Insert legitimate paired device via service
            service1.registerPairedDevice(
                peerId = peerId,
                peerName = peerName,
                publicKey = ByteArray(32) { 0x42 }
            )

            val paired1 = service1.getPairedDeviceNames()
            assertEquals(1, paired1.size)
            assertEquals(peerName, paired1[0])

            // Close and reopen connection to simulate app upgrade/restart
            service1.closeConnection()

            val driver2 = driverFactory.createDriver(testDbName)
            val db2 = AppDatabase(driver2)
            val service2 = DatabaseService(db2, driverFactory, driver2)
            try {
                val paired2 = service2.getPairedDeviceNames()
                assertEquals(1, paired2.size, "Legitimate paired device must persist across reopen/upgrade")
                assertEquals(peerName, paired2[0])

                // Test unpair
                service2.unpairDevice(peerId)
                assertEquals(0, service2.getPairedDeviceNames().size, "Device must unpair cleanly")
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
