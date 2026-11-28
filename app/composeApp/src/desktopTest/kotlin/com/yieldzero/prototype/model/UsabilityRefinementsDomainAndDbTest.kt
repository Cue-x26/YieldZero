package com.yieldzero.prototype.model

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.gatea.domain.TaskRepository
import com.yieldzero.prototype.media.PhotoPickOutcome
import com.yieldzero.prototype.media.importDesktopImageFile
import com.yieldzero.prototype.media.loadAttachmentImageBitmap
import com.yieldzero.prototype.timing.TimerEngine
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UsabilityRefinementsDomainAndDbTest {

    private fun openTestDiskDriver(dbFile: File): SqlDriver {
        val existed = dbFile.exists() && dbFile.length() > 0L
        val props = java.util.Properties().apply {
            put("journal_mode", "WAL")
            put("synchronous", "FULL")
            put("foreign_keys", "true")
            put("busy_timeout", "5000")
        }
        val driver = JdbcSqliteDriver("jdbc:sqlite:${dbFile.absolutePath}", props)
        if (!existed) {
            AppDatabase.Schema.create(driver)
            driver.execute(null, "PRAGMA user_version = ${AppDatabase.Schema.version};", 0)
        }
        return driver
    }

    private fun resetTimers() {
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
        TimerEngine.selectAmbientSound(null)
    }

    @AfterTest
    fun tearDown() {
        resetTimers()
    }

    @Test
    fun testDynamicDeadlineShortcutsAndFridayRemoved() {
        val shortcuts = DateTimeUtils.buildDeadlineShortcuts(LocalDate.of(2026, 11, 28))
        assertEquals(listOf("Today", "Tomorrow", "In 3 Days", "Next Week"), shortcuts.map { it.label })
        assertFalse(shortcuts.any { it.label.contains("Friday", ignoreCase = true) })
        assertEquals(
            listOf("Nov 28, 2026", "Nov 29, 2026", "Dec 01, 2026", "Dec 05, 2026"),
            shortcuts.map { it.formattedDate }
        )

        // Month boundary (Jan 31 -> Feb 1, Feb 3, Feb 7)
        val monthEnd = DateTimeUtils.buildDeadlineShortcuts(LocalDate.of(2026, 1, 31))
        assertEquals(
            listOf("Jan 31, 2026", "Feb 01, 2026", "Feb 03, 2026", "Feb 07, 2026"),
            monthEnd.map { it.formattedDate }
        )

        // Year boundary (Dec 30, 2026 -> Dec 30, Dec 31, Jan 02, Jan 06 2027)
        val yearEnd = DateTimeUtils.buildDeadlineShortcuts(LocalDate.of(2026, 12, 30))
        assertEquals(
            listOf("Dec 30, 2026", "Dec 31, 2026", "Jan 02, 2027", "Jan 06, 2027"),
            yearEnd.map { it.formattedDate }
        )

        // Leap year (2028-02-26 + 3 days = Feb 29, 2028)
        val leapYear = DateTimeUtils.buildDeadlineShortcuts(LocalDate.of(2028, 2, 26))
        assertEquals(
            listOf("Feb 26, 2028", "Feb 27, 2028", "Feb 29, 2028", "Mar 04, 2028"),
            leapYear.map { it.formattedDate }
        )
    }

    @Test
    fun testDstAwareDeadlineTimestampCalculation() {
        val nyZone = ZoneId.of("America/New_York")
        // 2026-11-01 02:00 is US Eastern Fall-Back transition (25-hour day)
        val beforeFallBack = DateTimeUtils.calculateDeadlineTimestampMillis(
            dateStr = "Oct 31, 2026",
            timeStr = "09:30",
            today = LocalDate.of(2026, 10, 30),
            zoneId = nyZone
        )
        val afterFallBack = DateTimeUtils.calculateDeadlineTimestampMillis(
            dateStr = "Nov 01, 2026",
            timeStr = "09:30",
            today = LocalDate.of(2026, 10, 30),
            zoneId = nyZone
        )
        assertEquals(25L * 3600L * 1000L, afterFallBack - beforeFallBack)
        assertEquals("09:30", DateTimeUtils.formatEpochTimeForDisplay(afterFallBack, is24Hour = true, zoneId = nyZone))
        assertEquals("9:30 AM", DateTimeUtils.formatEpochTimeForDisplay(afterFallBack, is24Hour = false, zoneId = nyZone))
    }

    @Test
    fun testTimeFormatConversionAndValidation() {
        assertEquals(12 to false, DateTimeUtils.to12HourParts(0))
        assertEquals(1 to false, DateTimeUtils.to12HourParts(1))
        assertEquals(12 to true, DateTimeUtils.to12HourParts(12))
        assertEquals(1 to true, DateTimeUtils.to12HourParts(13))
        assertEquals(11 to true, DateTimeUtils.to12HourParts(23))

        assertEquals(0, DateTimeUtils.from12HourParts(12, isPm = false))
        assertEquals(12, DateTimeUtils.from12HourParts(12, isPm = true))
        assertEquals(14, DateTimeUtils.from12HourParts(2, isPm = true))
        assertEquals(7, DateTimeUtils.from12HourParts(7, isPm = false))

        assertEquals("14:42", DateTimeUtils.formatTimeForDisplay("14:42", is24Hour = true))
        assertEquals("2:42 PM", DateTimeUtils.formatTimeForDisplay("14:42", is24Hour = false))
        assertEquals("12:07 AM", DateTimeUtils.formatTimeForDisplay("00:07", is24Hour = false))
        assertEquals(14 to 42, DateTimeUtils.parseClockTime24("2:42 PM"))

        // Hour validation 24h vs 12h
        assertEquals(0, DateTimeUtils.validateHourInput("0", is24Hour = true))
        assertEquals(23, DateTimeUtils.validateHourInput("23", is24Hour = true))
        assertNull(DateTimeUtils.validateHourInput("24", is24Hour = true))
        assertEquals(1, DateTimeUtils.validateHourInput("1", is24Hour = false))
        assertEquals(12, DateTimeUtils.validateHourInput("12", is24Hour = false))
        assertNull(DateTimeUtils.validateHourInput("0", is24Hour = false))
        assertNull(DateTimeUtils.validateHourInput("13", is24Hour = false))
        assertNull(DateTimeUtils.validateHourInput("", is24Hour = true))

        // Arbitrary minute 00..59 validation
        for (m in 0..59) {
            assertEquals(m, DateTimeUtils.validateMinuteInput(m.toString()))
            assertEquals(m, DateTimeUtils.validateMinuteInput(m.toString().padStart(2, '0')))
        }
        assertNull(DateTimeUtils.validateMinuteInput("60"))
        assertNull(DateTimeUtils.validateMinuteInput("-1"))
        assertNull(DateTimeUtils.validateMinuteInput(""))
    }

    @Test
    fun testCompletedTasksMoveToBottomAcrossRepositoryAndDiskDatabaseReopen() {
        val tempDir = createTempDirectory("yz_order_test").toFile()
        try {
            val dbFile = File(tempDir, "ordering.db")
            val factory = DriverFactory()
            val driver1 = openTestDiskDriver(dbFile)
            val db1 = AppDatabase(driver1)
            val service1 = DatabaseService(db1, factory, driver1)
            val repo1 = TaskRepository(db1)

            val tA = service1.createTask("Task A Oldest", "", Quadrant.Q1)
            Thread.sleep(15)
            val tB = service1.createTask("Task B Middle", "", Quadrant.Q1)
            Thread.sleep(15)
            val tC = service1.createTask("Task C Newest", "", Quadrant.Q1)
            val tQ2 = service1.createTask("Task Q2 Other", "", Quadrant.Q2)

            // Initially newest first in Q1: C, B, A
            assertEquals(listOf(tC.id, tB.id, tA.id), service1.tasks.value.filter { it.quadrant == Quadrant.Q1 }.map { it.id })

            // Complete C -> moves to bottom: B, A, C
            service1.toggleTaskComplete(tC, true)
            assertEquals(listOf(tB.id, tA.id, tC.id), service1.tasks.value.filter { it.quadrant == Quadrant.Q1 }.map { it.id })
            assertEquals(
                listOf(tB.id, tA.id, tC.id),
                repo1.getTasksByQuadrant(com.yieldzero.prototype.gatea.domain.Quadrant.Q1).map { it.id }
            )

            // Create D -> stays above completed C: D, B, A, C
            Thread.sleep(15)
            val tD = service1.createTask("Task D Brand New", "", Quadrant.Q1)
            assertEquals(listOf(tD.id, tB.id, tA.id, tC.id), service1.tasks.value.filter { it.quadrant == Quadrant.Q1 }.map { it.id })

            // Complete D -> both D and C sit at bottom after incomplete tasks B, A
            service1.toggleTaskComplete(tD, true)
            assertEquals(listOf(tB.id, tA.id, tD.id, tC.id), service1.tasks.value.filter { it.quadrant == Quadrant.Q1 }.map { it.id })
            assertTrue(service1.tasks.value.any { it.id == tQ2.id && !it.isCompleted })

            // Reopen database on fresh connection & verify persisted ordering
            driver1.close()
            val driver2 = openTestDiskDriver(dbFile)
            val db2 = AppDatabase(driver2)
            val service2 = DatabaseService(db2, factory, driver2)
            service2.reloadAll()

            val q1Reloaded = service2.tasks.value.filter { it.quadrant == Quadrant.Q1 }
            assertEquals(listOf(tB.id, tA.id, tD.id, tC.id), q1Reloaded.map { it.id })

            // Unchecking C restores it above completed D cleanly
            val completedC = q1Reloaded.first { it.id == tC.id }
            service2.toggleTaskComplete(completedC, false)
            val q1AfterUncheck = service2.tasks.value.filter { it.quadrant == Quadrant.Q1 }
            assertEquals(listOf(tC.id, tB.id, tA.id, tD.id), q1AfterUncheck.map { it.id })
            assertFalse(q1AfterUncheck.first { it.id == tC.id }.isCompleted)
            assertTrue(q1AfterUncheck.last().isCompleted)

            // Direct comparator check
            val mixed = TaskOrdering.sortTasks(q1AfterUncheck.reversed())
            assertEquals(listOf(tC.id, tB.id, tA.id, tD.id), mixed.map { it.id })

            driver2.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testGlobalPreferencesPersistenceAndPreservationAcrossTasksAndTimers() {
        val tempDir = createTempDirectory("yz_prefs_test").toFile()
        try {
            val dbFile = File(tempDir, "prefs.db")
            val factory = DriverFactory()
            val driver1 = openTestDiskDriver(dbFile)
            val db1 = AppDatabase(driver1)
            val service1 = DatabaseService(db1, factory, driver1)
            service1.reloadAll()

            // Initial default state: Monday = 1, savedTimeFormat = null
            assertEquals(1, service1.settingsState.value.firstDayOfWeek)
            assertNull(service1.settingsState.value.savedTimeFormat)

            // Create task with deadline time and start timer
            val createdTask = service1.createTask(
                title = "Afternoon Review",
                quadrant = Quadrant.Q2,
                deadlineDate = "Dec 01, 2026",
                deadlineTime = "14:42"
            )
            TimerEngine.startCountdown(600L)
            val targetBeforePrefChange = TimerEngine.countdownTargetEndTimeMs

            // Persist 12h + Sunday week start
            service1.setTimeFormatPreference(TimeFormatPreference.H12)
            service1.setFirstDayOfWeek(7)

            assertEquals(TimeFormatPreference.H12, service1.settingsState.value.savedTimeFormat)
            assertFalse(service1.settingsState.value.is24Hour)
            assertEquals(7, service1.settingsState.value.firstDayOfWeek)

            // Stored canonical deadlineTime & timer state remain intact
            val reloadedTask = service1.tasks.value.first { it.id == createdTask.id }
            assertEquals("14:42", reloadedTask.deadlineTime)
            assertEquals(targetBeforePrefChange, TimerEngine.countdownTargetEndTimeMs)
            assertTrue(TimerEngine.isCountdownRunning)

            // Invalid firstDayOfWeek falls back safely to Monday (1)
            service1.setFirstDayOfWeek(99)
            assertEquals(1, service1.settingsState.value.firstDayOfWeek)
            service1.setFirstDayOfWeek(7)

            // Reopen DB on disk & verify persistence
            driver1.close()
            val driver2 = openTestDiskDriver(dbFile)
            val service2 = DatabaseService(AppDatabase(driver2), factory, driver2)
            service2.reloadAll()

            assertEquals(TimeFormatPreference.H12, service2.settingsState.value.savedTimeFormat)
            assertFalse(service2.settingsState.value.is24Hour)
            assertEquals(7, service2.settingsState.value.firstDayOfWeek)
            val persistedDeadline = service2.tasks.value.firstOrNull { it.id == createdTask.id }?.deadlineTime
            assertEquals("14:42", persistedDeadline)

            driver2.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testWeekCalendarUtilsAndHabitSundayHeatmapWithoutRestOption() {
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), WeekCalendarUtils.orderedWeekdays(1))
        assertEquals(listOf(7, 1, 2, 3, 4, 5, 6), WeekCalendarUtils.orderedWeekdays(7))
        assertEquals(listOf(3, 4, 5, 6, 7, 1, 2), WeekCalendarUtils.orderedWeekdays(3))

        // Nov 1, 2026 is a Sunday (dow = 7)
        assertEquals(6, WeekCalendarUtils.leadingBlanksForMonth(2026, 11, firstDayOfWeek = 1))
        assertEquals(0, WeekCalendarUtils.leadingBlanksForMonth(2026, 11, firstDayOfWeek = 7))

        // Every sample habit has all 7 days scheduled (including Sunday = 7), zero rest days
        assertTrue(SampleData.initialHabits.all { it.scheduledDays == setOf(1, 2, 3, 4, 5, 6, 7) })
        assertTrue(SampleData.generateHeatmapDays().none { it.isRestDay })

        // Verify Sunday check-off updates DB completions, streak, and global heatmap with zero rest days
        val tempDir = createTempDirectory("yz_habits_sunday_test").toFile()
        try {
            val dbFile = File(tempDir, "habits.db")
            val factory = DriverFactory()
            val driver = openTestDiskDriver(dbFile)
            val service = DatabaseService(AppDatabase(driver), factory, driver)
            service.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)

            val habit = service.habits.value.first()
            assertEquals(setOf(1, 2, 3, 4, 5, 6, 7), habit.scheduledDays)

            val sundayOne = "2026-11-22" // Sunday
            val sundayTwo = "2026-11-29" // Sunday
            service.toggleHabitCompletionForDate(habit.id, sundayOne, isCompleted = true)
            service.toggleHabitCompletionForDate(habit.id, sundayTwo, isCompleted = true)

            val completions = service.getCompletionsForHabit(habit.id)
            assertTrue(completions.contains(sundayOne))
            assertTrue(completions.contains(sundayTwo))

            val heatmapMondayStart = service.getGlobalHeatmapDays(weeksCount = 16, anchorDateStr = sundayTwo)
            assertTrue(heatmapMondayStart.none { it.isRestDay }, "No rest days may remain in heatmap")
            assertTrue(heatmapMondayStart.first { it.date == sundayOne }.count >= 1)
            assertTrue(heatmapMondayStart.first { it.date == sundayTwo }.count >= 1)

            // Switching week start to Sunday preserves historical ISO dates identically
            service.setFirstDayOfWeek(7)
            val heatmapSundayStart = service.getGlobalHeatmapDays(weeksCount = 16, anchorDateStr = sundayTwo)
            assertTrue(heatmapSundayStart.none { it.isRestDay })
            assertTrue(heatmapSundayStart.first { it.date == sundayOne }.count >= 1)
            assertTrue(heatmapSundayStart.first { it.date == sundayTwo }.count >= 1)

            // Streak calculation counts completed Sunday seamlessly
            val streak = HabitStreakCalculator.calculateStreak(
                scheduledDays = habit.scheduledDays,
                completionDates = setOf("2026-11-21", sundayOne, "2026-11-23"),
                anchorDateStr = "2026-11-23"
            )
            assertEquals(3, streak)

            driver.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testDesktopPhotoImportValidationDeduplicationSqlitePersistenceAndDelete() = runBlocking {
        val tempDir = createTempDirectory("yz_photo_test").toFile()
        try {
            val attachmentsDir = File(tempDir, "attachments")

            fun writeTestPng(file: File, argbColor: Int) {
                val surface = Surface.makeRasterN32Premul(32, 24)
                val paint = Paint().apply { color = argbColor }
                surface.canvas.drawRect(Rect.makeWH(32f, 24f), paint)
                val image = surface.makeImageSnapshot()
                val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("Failed PNG encode")
                file.writeBytes(data.bytes)
                surface.close()
                paint.close()
                image.close()
                data.close()
            }

            val srcPhotoA = File(tempDir, "photo_a.png")
            val srcPhotoACopy = File(tempDir, "photo_a_copy.png")
            val srcPhotoB = File(tempDir, "photo_b.png")
            val badTextFile = File(tempDir, "notes.txt").apply { writeText("plain text") }
            val corruptPng = File(tempDir, "corrupt.png").apply { writeBytes("not a valid png".toByteArray()) }

            writeTestPng(srcPhotoA, 0xFFCC3322.toInt())
            srcPhotoA.copyTo(srcPhotoACopy, overwrite = true)
            writeTestPng(srcPhotoB, 0xFF2255CC.toInt())

            // Reject invalid / unsupported files cleanly
            assertTrue(importDesktopImageFile(File(tempDir, "missing.png"), attachmentsDir) is PhotoPickOutcome.Error)
            assertTrue(importDesktopImageFile(badTextFile, attachmentsDir) is PhotoPickOutcome.Error)
            assertTrue(importDesktopImageFile(corruptPng, attachmentsDir) is PhotoPickOutcome.Error)

            // Valid import & decode to downsampled ImageBitmap
            val outcomeA = importDesktopImageFile(srcPhotoA, attachmentsDir) as PhotoPickOutcome.Success
            val outcomeACopy = importDesktopImageFile(srcPhotoACopy, attachmentsDir) as PhotoPickOutcome.Success
            val outcomeB = importDesktopImageFile(srcPhotoB, attachmentsDir) as PhotoPickOutcome.Success

            assertEquals(outcomeA.contentHash, outcomeACopy.contentHash)
            assertNotEquals(outcomeA.contentHash, outcomeB.contentHash)
            assertTrue(File(outcomeA.storedFilePath).exists())
            val decodedBitmap = loadAttachmentImageBitmap(outcomeA.storedFilePath, maxDimensionPx = 256)
            assertNotNull(decodedBitmap)
            assertTrue(decodedBitmap.width > 0 && decodedBitmap.height > 0)

            // Persist attachment additions & soft-deletions through updateTask across disk SQLite reopen
            val dbFile = File(tempDir, "attachments.db")
            val factory = DriverFactory()
            val driver1 = openTestDiskDriver(dbFile)
            val service1 = DatabaseService(AppDatabase(driver1), factory, driver1)

            val task = service1.createTask("Photo Attachment Task", quadrant = Quadrant.Q1)
            val attA = TaskAttachment(
                id = "att_1",
                taskId = task.id,
                fileName = outcomeA.storedFileName,
                filePath = outcomeA.storedFilePath,
                byteSize = outcomeA.byteSize,
                mimeType = outcomeA.mimeType,
                contentHash = outcomeA.contentHash
            )
            val attB = TaskAttachment(
                id = "att_2",
                taskId = task.id,
                fileName = outcomeB.storedFileName,
                filePath = outcomeB.storedFilePath,
                byteSize = outcomeB.byteSize,
                mimeType = outcomeB.mimeType,
                contentHash = outcomeB.contentHash
            )

            service1.updateTask(task.copy(attachments = listOf(attA, attB)))
            driver1.close()

            // Reopen & verify both persisted with contentHash
            val driver2 = openTestDiskDriver(dbFile)
            val service2 = DatabaseService(AppDatabase(driver2), factory, driver2)
            service2.reloadAll()

            val loaded1 = service2.tasks.value.first { it.id == task.id }
            assertEquals(2, loaded1.attachments.size)
            assertEquals(setOf(outcomeA.contentHash, outcomeB.contentHash), loaded1.attachments.map { it.contentHash }.toSet())

            // Delete attA via updateTask & verify persistence
            service2.updateTask(loaded1.copy(attachments = listOf(attB)))
            driver2.close()

            val driver3 = openTestDiskDriver(dbFile)
            val service3 = DatabaseService(AppDatabase(driver3), factory, driver3)
            service3.reloadAll()
            val loaded2 = service3.tasks.value.first { it.id == task.id }
            assertEquals(listOf(attB.id), loaded2.attachments.map { it.id })

            driver3.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
