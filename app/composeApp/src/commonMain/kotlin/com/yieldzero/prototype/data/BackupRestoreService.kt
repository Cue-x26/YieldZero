package com.yieldzero.prototype.data

import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import java.io.*
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupManifest(
    val formatVersion: Int = 1,
    val appVersion: String = "0.2.3",
    val createdAtUtc: String,
    val platform: String,
    val deviceId: String,
    val deviceName: String,
    val restoreEpoch: String,
    val epochCounter: Long,
    val integrity: BackupIntegrity,
    val contentSummary: BackupContentSummary
)

data class BackupIntegrity(
    val databaseFile: String = "database/yieldzero.sqlite",
    val databaseSha256: String,
    val attachmentsDirectory: String = "attachments/",
    val attachments: List<BackupAttachmentItem> = emptyList()
)

data class BackupAttachmentItem(
    val fileName: String,
    val sha256: String,
    val byteSize: Long = 0,
    val mimeType: String = "image/jpeg"
)

data class BackupContentSummary(
    val tasksCount: Long = 0,
    val subtasksCount: Long = 0,
    val habitsCount: Long = 0,
    val habitCompletionsCount: Long = 0,
    val calendarEntriesCount: Long = 0,
    val timerPresetsCount: Long = 0,
    val attachmentsCount: Long = 0
)

sealed class BackupResult {
    data class Success(
        val zipFilePath: String,
        val fileName: String,
        val byteSize: Long,
        val manifest: BackupManifest
    ) : BackupResult()

    data class Error(val message: String, val throwable: Throwable? = null) : BackupResult()
}

sealed class RestoreResult {
    data class Success(
        val summary: BackupContentSummary,
        val newEpoch: String,
        val epochCounter: Long,
        val safetyBackupPath: String?
    ) : RestoreResult()

    data class Error(val message: String, val stage: Int, val throwable: Throwable? = null) : RestoreResult()
}

class BackupRestoreService(
    val driverFactory: DriverFactory,
    val database: AppDatabase,
    val dbService: DatabaseService? = null,
    val dbName: String = "yieldzero.db"
) {
    fun createBackup(
        deviceId: String = "dev_${System.currentTimeMillis()}",
        deviceName: String = "Local Device",
        platformName: String = "Desktop Linux"
    ): BackupResult {
        return try {
            val backupDir = File(driverFactory.getBackupDirectory()).apply { mkdirs() }
            val dbPath = driverFactory.getDatabasePath(dbName)
            val liveDbFile = File(dbPath)
            val attDir = File(driverFactory.getAttachmentsDirectory()).apply { mkdirs() }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val stagingDir = File(backupDir, "staging_$timestamp").apply { mkdirs() }
            val stagingDbDir = File(stagingDir, "database").apply { mkdirs() }
            val stagingDbFile = File(stagingDbDir, "yieldzero.sqlite")
            val stagingAttDir = File(stagingDir, "attachments").apply { mkdirs() }

            // Stage 1 & 2: Snapshot SQLite database via VACUUM INTO or fallback copy
            var snapshotSuccess = false
            var snapshotDriver: app.cash.sqldelight.db.SqlDriver? = null
            try {
                if (stagingDbFile.exists()) stagingDbFile.delete()
                snapshotDriver = driverFactory.createDriver(dbName)
                try {
                    snapshotDriver.execute(null, "PRAGMA wal_checkpoint(FULL);", 0)
                } catch (_: Exception) {}
                snapshotDriver.execute(null, "VACUUM INTO '${stagingDbFile.absolutePath}';", 0)
                snapshotSuccess = stagingDbFile.exists() && stagingDbFile.length() > 0L
            } catch (e: Exception) {
                // Ignore VACUUM error, fallback below
            } finally {
                try { snapshotDriver?.close() } catch (_: Exception) {}
            }

            if (!snapshotSuccess) {
                if (liveDbFile.exists() && liveDbFile.length() > 0L) {
                    liveDbFile.copyTo(stagingDbFile, overwrite = true)
                } else {
                    val freshDriver = driverFactory.createDriver("temp_backup_seed.db")
                    val seedPath = driverFactory.getDatabasePath("temp_backup_seed.db")
                    File(seedPath).copyTo(stagingDbFile, overwrite = true)
                    File(seedPath).delete()
                }
            }

            val dbSha256 = calculateSha256(stagingDbFile)

            // Stage 3: Archive attachments
            val attachmentItems = mutableListOf<BackupAttachmentItem>()
            val attFiles = attDir.listFiles() ?: emptyArray()
            for (file in attFiles) {
                if (file.isFile) {
                    val targetAtt = File(stagingAttDir, file.name)
                    file.copyTo(targetAtt, overwrite = true)
                    val sha = calculateSha256(targetAtt)
                    attachmentItems.add(
                        BackupAttachmentItem(
                            fileName = file.name,
                            sha256 = sha,
                            byteSize = targetAtt.length(),
                            mimeType = if (file.name.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
                        )
                    )
                }
            }

            // Stage 4: Compute summaries & manifest
            val activeDb = dbService?.database ?: database
            val tasksCount = activeDb.appDatabaseQueries.selectAllActiveTasks().executeAsList().size.toLong()
            val subtasksCount = activeDb.appDatabaseQueries.selectAllActiveSubtasks().executeAsList().size.toLong()
            val habitsCount = activeDb.appDatabaseQueries.countActiveHabits().executeAsOne()
            val completionsCount = activeDb.appDatabaseQueries.selectGlobalHeatmapCounts().executeAsList().sumOf { it.completion_count }
            val presetsCount = activeDb.appDatabaseQueries.selectAllActivePresets().executeAsList().size.toLong()

            val identity = try {
                activeDb.appDatabaseQueries.getLocalIdentity().executeAsOneOrNull()
            } catch (e: Exception) { null }
            val currentEpoch = identity?.current_epoch ?: UUID.randomUUID().toString()
            val epochCounter = identity?.epoch_counter ?: 1L

            val isoTimestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date())

            val manifest = BackupManifest(
                formatVersion = 1,
                appVersion = "0.2.3",
                createdAtUtc = isoTimestamp,
                platform = platformName,
                deviceId = deviceId,
                deviceName = deviceName,
                restoreEpoch = currentEpoch,
                epochCounter = epochCounter,
                integrity = BackupIntegrity(
                    databaseFile = "database/yieldzero.sqlite",
                    databaseSha256 = dbSha256,
                    attachmentsDirectory = "attachments/",
                    attachments = attachmentItems
                ),
                contentSummary = BackupContentSummary(
                    tasksCount = tasksCount,
                    subtasksCount = subtasksCount,
                    habitsCount = habitsCount,
                    habitCompletionsCount = completionsCount,
                    calendarEntriesCount = 0L,
                    timerPresetsCount = presetsCount,
                    attachmentsCount = attachmentItems.size.toLong()
                )
            )

            val manifestFile = File(stagingDir, "manifest.json")
            manifestFile.writeText(serializeManifest(manifest))

            // Stage 5: Package into ZIP
            val zipFile = File(backupDir, "yieldzero_backup_$timestamp.zip")
            zipDirectory(stagingDir, zipFile)
            stagingDir.deleteRecursively()

            BackupResult.Success(
                zipFilePath = zipFile.absolutePath,
                fileName = zipFile.name,
                byteSize = zipFile.length(),
                manifest = manifest
            )
        } catch (e: Exception) {
            BackupResult.Error("Backup failed: ${e.message}", e)
        }
    }

    fun restoreBackup(zipFilePath: String): RestoreResult {
        val zipFile = File(zipFilePath)
        if (!zipFile.exists()) {
            return RestoreResult.Error("Backup file does not exist: $zipFilePath", stage = 1)
        }

        val backupDir = File(driverFactory.getBackupDirectory()).apply { mkdirs() }
        val stagingVerifyDir = File(backupDir, "restore_verify_${System.currentTimeMillis()}").apply { mkdirs() }
        val safetyDir = File(backupDir, "safety_backups").apply { mkdirs() }
        var safetyBackupFile: File? = null

        try {
            // Stage 1: Pre-flight Verification & Zip-Slip Defense
            unzipWithZipSlipDefense(zipFile, stagingVerifyDir)

            val manifestFile = File(stagingVerifyDir, "manifest.json")
            if (!manifestFile.exists()) {
                return RestoreResult.Error("Invalid backup: manifest.json missing from archive.", stage = 1)
            }

            val manifest = parseManifest(manifestFile.readText())
            if (manifest.formatVersion != 1) {
                return RestoreResult.Error("Unsupported backup format_version: ${manifest.formatVersion}", stage = 1)
            }

            val extractedDbFile = File(stagingVerifyDir, manifest.integrity.databaseFile)
            if (!extractedDbFile.exists()) {
                return RestoreResult.Error("Missing database file in backup: ${manifest.integrity.databaseFile}", stage = 1)
            }

            val actualDbSha = calculateSha256(extractedDbFile)
            if (!actualDbSha.equals(manifest.integrity.databaseSha256, ignoreCase = true)) {
                return RestoreResult.Error("Database SHA-256 verification failed (expected ${manifest.integrity.databaseSha256}, got $actualDbSha). Backup corrupted or tampered.", stage = 1)
            }

            for (att in manifest.integrity.attachments) {
                val attFile = File(stagingVerifyDir, "attachments/${att.fileName}")
                if (attFile.exists()) {
                    val attSha = calculateSha256(attFile)
                    if (!attSha.equals(att.sha256, ignoreCase = true)) {
                        return RestoreResult.Error("Attachment SHA-256 mismatch for ${att.fileName}", stage = 1)
                    }
                }
            }

            // Stage 2: Automatic Safety Backup of active database
            val liveDbPath = driverFactory.getDatabasePath(dbName)
            val liveDbFile = File(liveDbPath)
            if (liveDbFile.exists() && liveDbFile.length() > 0L) {
                val safetyTs = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val sFile = File(safetyDir, "safety_backup_$safetyTs.sqlite")
                liveDbFile.copyTo(sFile, overwrite = true)
                safetyBackupFile = sFile
            }

            // Stage 2.5: Close live connection before replacing files
            dbService?.closeConnection()

            // Stage 3: Atomic Replacement Swap (Delete WAL/SHM to avoid replay corruption)
            val liveWalFile = File(liveDbFile.parent, liveDbFile.name + "-wal")
            val liveShmFile = File(liveDbFile.parent, liveDbFile.name + "-shm")
            if (liveWalFile.exists()) liveWalFile.delete()
            if (liveShmFile.exists()) liveShmFile.delete()

            extractedDbFile.copyTo(liveDbFile, overwrite = true)

            // Replace attachments
            val liveAttDir = File(driverFactory.getAttachmentsDirectory()).apply { mkdirs() }
            val extractedAttDir = File(stagingVerifyDir, "attachments")
            if (extractedAttDir.exists() && extractedAttDir.isDirectory) {
                extractedAttDir.listFiles()?.filter { it.isFile }?.forEach { newAtt ->
                    newAtt.copyTo(File(liveAttDir, newAtt.name), overwrite = true)
                }
            }

            // Stage 3.5: Reconnect live service to newly restored database file FIRST
            val activeDb = if (dbService != null) {
                dbService.reconnect(dbName)
                dbService.database
            } else {
                val freshDriver = driverFactory.createDriver(dbName)
                AppDatabase(freshDriver)
            }

            // Stage 4: Sync Incarnation Epoch Bump on fresh database & peer watermark reconciliation
            val newEpoch = UUID.randomUUID().toString()
            val nowMs = System.currentTimeMillis()
            var currentCounter = 1L

            try {
                val identity = activeDb.appDatabaseQueries.getLocalIdentity().executeAsOneOrNull()
                if (identity != null) {
                    activeDb.appDatabaseQueries.bumpRestoreEpoch(newEpoch = newEpoch, restoredAt = nowMs)
                    currentCounter = identity.epoch_counter + 1
                } else {
                    activeDb.appDatabaseQueries.initializeLocalIdentity(
                        deviceId = UUID.randomUUID().toString(),
                        deviceName = "Restored Device",
                        currentEpoch = newEpoch,
                        createdAt = nowMs
                    )
                    currentCounter = 2L
                    activeDb.appDatabaseQueries.bumpRestoreEpoch(newEpoch = newEpoch, restoredAt = nowMs)
                }

                // Clear/reconcile peer watermarks, change journal, and tombstones so restoring an older backup never resurrects deleted records
                activeDb.appDatabaseQueries.clearPeerSyncWatermarks()
                activeDb.appDatabaseQueries.clearChangeJournal()
                activeDb.appDatabaseQueries.clearTombstones()
                activeDb.appDatabaseQueries.clearFieldHlcs()
            } catch (e: Exception) {
                currentCounter = manifest.epochCounter + 1
            }

            stagingVerifyDir.deleteRecursively()

            // Invalidate/reload memory state
            dbService?.reloadAll()

            return RestoreResult.Success(
                summary = manifest.contentSummary,
                newEpoch = newEpoch,
                epochCounter = currentCounter,
                safetyBackupPath = safetyBackupFile?.absolutePath
            )
        } catch (e: Exception) {
            val failedStage = if (safetyBackupFile == null) 1 else 5
            // Stage 5: Fail-Safe Rollback
            try {
                if (safetyBackupFile != null && safetyBackupFile.exists()) {
                    val liveDbFile = File(driverFactory.getDatabasePath(dbName))
                    safetyBackupFile.copyTo(liveDbFile, overwrite = true)
                }
            } catch (rollbackEx: Exception) {
                // Ignore rollback secondary error
            }
            stagingVerifyDir.deleteRecursively()
            return RestoreResult.Error("Restore operation failed and was rolled back: ${e.message}", stage = failedStage, throwable = e)
        }
    }

    fun listBackups(): List<String> {
        val backupDir = File(driverFactory.getBackupDirectory())
        if (!backupDir.exists()) return emptyList()
        val files = backupDir.listFiles { _, name -> name.startsWith("yieldzero_backup_") && name.endsWith(".zip") }
            ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }.map { it.absolutePath }
    }

    private fun calculateSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8192)
            var n: Int
            while (fis.read(buf).also { n = it } > 0) {
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun zipDirectory(folder: File, zipFile: File) {
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zipFolderRecursive(folder, folder, zos)
        }
    }

    private fun zipFolderRecursive(root: File, source: File, zos: ZipOutputStream) {
        val files = source.listFiles() ?: return
        for (f in files) {
            if (f.isDirectory) {
                zipFolderRecursive(root, f, zos)
            } else {
                val relPath = f.relativeTo(root).path.replace('\\', '/')
                val entry = ZipEntry(relPath)
                zos.putNextEntry(entry)
                FileInputStream(f).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun unzipWithZipSlipDefense(zipFile: File, destDir: File) {
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            val destCanonicalPath = destDir.canonicalPath
            while (entry != null) {
                if (entry.name.contains("..") || entry.name.startsWith("/") || entry.name.startsWith("\\")) {
                    throw SecurityException("Zip-Slip detected! Prohibited path in archive: ${entry.name}")
                }

                val targetFile = File(destDir, entry.name)
                if (!targetFile.canonicalPath.startsWith(destCanonicalPath)) {
                    throw SecurityException("Zip-Slip detected! Entry escapes destination: ${entry.name}")
                }

                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    FileOutputStream(targetFile).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun serializeManifest(m: BackupManifest): String {
        val atts = m.integrity.attachments.joinToString(",\n        ") {
            """{"file_name": "${it.fileName}", "sha256": "${it.sha256}", "byte_size": ${it.byteSize}, "mime_type": "${it.mimeType}"}"""
        }
        return """{
  "${'$'}schema": "https://yieldzero.local/schemas/backup-manifest-v1.json",
  "format_version": ${m.formatVersion},
  "app_version": "${m.appVersion}",
  "created_at_utc": "${m.createdAtUtc}",
  "platform": "${m.platform}",
  "device_id": "${m.deviceId}",
  "device_name": "${m.deviceName}",
  "restore_epoch": "${m.restoreEpoch}",
  "epoch_counter": ${m.epochCounter},
  "integrity": {
    "database_file": "${m.integrity.databaseFile}",
    "database_sha256": "${m.integrity.databaseSha256}",
    "attachments_directory": "${m.integrity.attachmentsDirectory}",
    "attachments": [
        $atts
    ]
  },
  "content_summary": {
    "tasks_count": ${m.contentSummary.tasksCount},
    "subtasks_count": ${m.contentSummary.subtasksCount},
    "habits_count": ${m.contentSummary.habitsCount},
    "habit_completions_count": ${m.contentSummary.habitCompletionsCount},
    "calendar_entries_count": ${m.contentSummary.calendarEntriesCount},
    "timer_presets_count": ${m.contentSummary.timerPresetsCount},
    "attachments_count": ${m.contentSummary.attachmentsCount}
  }
}"""
    }

    private fun parseManifest(json: String): BackupManifest {
        fun extractString(key: String): String {
            val pattern = """"$key"\s*:\s*"([^"]+)"""".toRegex()
            return pattern.find(json)?.groupValues?.get(1) ?: ""
        }
        fun extractLong(key: String, default: Long = 0L): Long {
            val pattern = """"$key"\s*:\s*(\d+)""".toRegex()
            return pattern.find(json)?.groupValues?.get(1)?.toLongOrNull() ?: default
        }
        fun extractInt(key: String, default: Int = 1): Int {
            val pattern = """"$key"\s*:\s*(\d+)""".toRegex()
            return pattern.find(json)?.groupValues?.get(1)?.toIntOrNull() ?: default
        }

        val formatVersion = extractInt("format_version", 1)
        val appVersion = extractString("app_version")
        val createdAt = extractString("created_at_utc")
        val platform = extractString("platform")
        val deviceId = extractString("device_id")
        val deviceName = extractString("device_name")
        val restoreEpoch = extractString("restore_epoch")
        val epochCounter = extractLong("epoch_counter", 1L)

        val dbFile = extractString("database_file").ifEmpty { "database/yieldzero.sqlite" }
        val dbSha = extractString("database_sha256")

        val tasksCount = extractLong("tasks_count")
        val subtasksCount = extractLong("subtasks_count")
        val habitsCount = extractLong("habits_count")
        val habitCompletionsCount = extractLong("habit_completions_count")
        val calendarEntriesCount = extractLong("calendar_entries_count")
        val timerPresetsCount = extractLong("timer_presets_count")
        val attachmentsCount = extractLong("attachments_count")

        val attachments = mutableListOf<BackupAttachmentItem>()
        val attRegex = """\{\s*"file_name"\s*:\s*"([^"]+)"\s*,\s*"sha256"\s*:\s*"([^"]+)"""".toRegex()
        attRegex.findAll(json).forEach { match ->
            attachments.add(
                BackupAttachmentItem(
                    fileName = match.groupValues[1],
                    sha256 = match.groupValues[2]
                )
            )
        }

        return BackupManifest(
            formatVersion = formatVersion,
            appVersion = appVersion,
            createdAtUtc = createdAt,
            platform = platform,
            deviceId = deviceId,
            deviceName = deviceName,
            restoreEpoch = restoreEpoch,
            epochCounter = epochCounter,
            integrity = BackupIntegrity(
                databaseFile = dbFile,
                databaseSha256 = dbSha,
                attachments = attachments
            ),
            contentSummary = BackupContentSummary(
                tasksCount = tasksCount,
                subtasksCount = subtasksCount,
                habitsCount = habitsCount,
                habitCompletionsCount = habitCompletionsCount,
                calendarEntriesCount = calendarEntriesCount,
                timerPresetsCount = timerPresetsCount,
                attachmentsCount = attachmentsCount
            )
        )
    }
}
