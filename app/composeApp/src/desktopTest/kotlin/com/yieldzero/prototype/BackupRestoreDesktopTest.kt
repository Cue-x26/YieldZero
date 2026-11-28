package com.yieldzero.prototype

import com.yieldzero.prototype.data.BackupResult
import com.yieldzero.prototype.data.BackupRestoreService
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.RestoreResult
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.model.Quadrant
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.*

class BackupRestoreDesktopTest {

    private lateinit var testDir: File
    private lateinit var driverFactory: DriverFactory
    private lateinit var databaseService: DatabaseService
    private lateinit var backupService: BackupRestoreService
    private val testDbName = "test_backup_restore.db"

    @BeforeTest
    fun setup() {
        val tempBase = File(System.getProperty("java.io.tmpdir"), "yieldzero_backup_test_${System.currentTimeMillis()}")
        tempBase.mkdirs()
        testDir = tempBase

        driverFactory = DriverFactory()
        if (::databaseService.isInitialized) {
            databaseService.closeConnection()
        }
        cleanDbFiles()

        val driver = driverFactory.createDriver(testDbName)
        val db = AppDatabase(driver)
        databaseService = DatabaseService(db, driverFactory, driver)
        backupService = BackupRestoreService(driverFactory, db, databaseService, dbName = testDbName)
    }

    @AfterTest
    fun tearDown() {
        if (::databaseService.isInitialized) {
            databaseService.closeConnection()
        }
        cleanDbFiles()
        testDir.deleteRecursively()
    }

    private fun cleanDbFiles() {
        try {
            val dbPath = driverFactory.getDatabasePath(testDbName)
            val dbFile = File(dbPath)
            val walFile = File(dbFile.parent, "${dbFile.name}-wal")
            val shmFile = File(dbFile.parent, "${dbFile.name}-shm")
            if (dbFile.exists()) dbFile.delete()
            if (walFile.exists()) walFile.delete()
            if (shmFile.exists()) shmFile.delete()

            val backupDir = File(driverFactory.getBackupDirectory())
            if (backupDir.exists()) {
                backupDir.listFiles()?.forEach { file ->
                    if (file.name.startsWith("yieldzero_backup_") || file.name.startsWith("staging_") || file.name.startsWith("safety_")) {
                        file.deleteRecursively()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    @Test
    fun testBackupCreationAndManifestIntegrity() {
        // Seed test data
        val task = databaseService.createTask("Test Backup Task", "Important description", Quadrant.Q1)
        val habit = databaseService.createHabit("Daily Journal", "Daily", 127)

        val result = backupService.createBackup(
            deviceId = "test-device-uuid",
            deviceName = "CachyOS Test Laptop",
            platformName = "Linux Desktop"
        )

        assertTrue(result is BackupResult.Success, "Backup should succeed")
        val success = result as BackupResult.Success

        val zipFile = File(success.zipFilePath)
        assertTrue(zipFile.exists(), "Backup ZIP file should exist on disk")
        assertTrue(zipFile.length() > 0L, "Backup ZIP file should have non-zero size")

        // Verify Manifest
        val manifest = success.manifest
        assertEquals(1, manifest.formatVersion)
        assertEquals("0.2.3", manifest.appVersion)
        assertEquals("Linux Desktop", manifest.platform)
        assertEquals("test-device-uuid", manifest.deviceId)
        assertTrue(manifest.contentSummary.tasksCount >= 1L)
        assertTrue(manifest.contentSummary.habitsCount >= 1L)
        assertTrue(manifest.integrity.databaseSha256.isNotBlank())
    }

    @Test
    fun testSafeRestoreReplacesDatasetAndBumpsEpoch() {
        // 1. Initial State: Create initial task
        val t1 = databaseService.createTask("Task Before Backup", "Original", Quadrant.Q1)
        val backupResult = backupService.createBackup()
        assertTrue(backupResult is BackupResult.Success)
        val backupZip = (backupResult as BackupResult.Success).zipFilePath

        // 2. Mutate State: Add new task that should disappear upon restore
        val t2 = databaseService.createTask("Task After Backup (Will Be Overwritten)", "Transient", Quadrant.Q4)
        assertTrue(databaseService.tasks.value.any { it.title == "Task After Backup (Will Be Overwritten)" })

        // 3. Execute Restore
        val restoreResult = backupService.restoreBackup(backupZip)
        assertTrue(restoreResult is RestoreResult.Success, "Restore must succeed")
        val success = restoreResult as RestoreResult.Success

        // Verify Epoch bump
        assertTrue(success.epochCounter >= 2L, "Epoch counter must be bumped on restore")
        assertTrue(success.newEpoch.isNotBlank(), "New epoch UUID must be assigned")

        // Verify dataset replacement (replace, never merge)
        databaseService.reloadAll()
        val currentTasks = databaseService.tasks.value
        assertTrue(currentTasks.any { it.title == "Task Before Backup" }, "Original task must be restored")
        assertFalse(currentTasks.any { it.title == "Task After Backup (Will Be Overwritten)" }, "Post-backup additions must be completely wiped (replace, never merge invariant)")

        // Verify Safety Backup was created
        assertNotNull(success.safetyBackupPath)
        assertTrue(File(success.safetyBackupPath!!).exists(), "Safety backup file must exist")
    }

    @Test
    fun testZipSlipDefenseRejectsMaliciousArchive() {
        val maliciousZip = File(testDir, "malicious_zipslip.zip")
        ZipOutputStream(FileOutputStream(maliciousZip)).use { zos ->
            // Normal manifest entry
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write("""{"format_version": 1, "integrity": {"database_file": "../../../etc/passwd"}}""".toByteArray())
            zos.closeEntry()

            // Path traversal entry
            zos.putNextEntry(ZipEntry("../../../tmp/escaped_file.txt"))
            zos.write("Malicious payload".toByteArray())
            zos.closeEntry()
        }

        val result = backupService.restoreBackup(maliciousZip.absolutePath)
        assertTrue(result is RestoreResult.Error, "Malicious archive with Zip-Slip path must be rejected")
        val error = result as RestoreResult.Error
        assertEquals(1, error.stage, "Must fail at Stage 1 (Pre-flight validation)")
        assertTrue(error.message.contains("Zip-Slip", ignoreCase = true) || error.message.contains("Prohibited", ignoreCase = true))
    }

    @Test
    fun testTamperedDatabaseSha256Rejection() {
        val backupResult = backupService.createBackup()
        assertTrue(backupResult is BackupResult.Success)
        val validZip = File((backupResult as BackupResult.Success).zipFilePath)

        // Create tampered zip with invalid manifest hash
        val tamperedZip = File(testDir, "tampered_backup.zip")
        ZipOutputStream(FileOutputStream(tamperedZip)).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            val tamperedManifest = """
                {
                  "format_version": 1,
                  "integrity": {
                    "database_file": "database/yieldzero.sqlite",
                    "database_sha256": "0000000000000000000000000000000000000000000000000000000000000000",
                    "attachments": []
                  },
                  "content_summary": {}
                }
            """.trimIndent()
            zos.write(tamperedManifest.toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("database/yieldzero.sqlite"))
            zos.write("DummyCorruptDatabaseBytes".toByteArray())
            zos.closeEntry()
        }

        val result = backupService.restoreBackup(tamperedZip.absolutePath)
        assertTrue(result is RestoreResult.Error, "Tampered database hash must be rejected")
        val error = result as RestoreResult.Error
        assertEquals(1, error.stage, "Must fail at Stage 1 Pre-flight check")
        assertTrue(error.message.contains("SHA-256", ignoreCase = true))
    }
}
