package com.yieldzero.prototype

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.PlatformContext
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.scene.ComposeSceneContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.domain.TaskRepository
import com.yieldzero.prototype.model.DateTimeUtils
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.model.RecurrenceInterval
import com.yieldzero.prototype.model.RecurrenceRule
import com.yieldzero.prototype.model.Subtask
import com.yieldzero.prototype.model.TaskAttachment
import com.yieldzero.prototype.sync.engine.SyncEngine
import com.yieldzero.prototype.ui.DesktopAppController
import com.yieldzero.prototype.ui.YieldZeroApp
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class TaskDeletionAndZeroSeedTest {

    private inner class UiHarness(
        width: Int = 1024,
        height: Int = 820,
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        private val owners = LinkedHashSet<SemanticsOwner>()
        private val surface = Surface.makeRasterN32Premul(width, height)
        private val composeCanvas = surface.canvas.asComposeCanvas()
        private var frameNs = 0L

        private val platformContext = object : PlatformContext by PlatformContext.Empty {
            override val windowInfo: WindowInfo = object : WindowInfo {
                override val isWindowFocused: Boolean = true
                override val containerSize: IntSize = IntSize(width, height)
            }
            override val inputModeManager: InputModeManager = object : InputModeManager {
                override val inputMode: InputMode = InputMode.Keyboard
                override fun requestInputMode(inputMode: InputMode): Boolean = true
            }
            override fun requestFocus(): Boolean = true
            override val semanticsOwnerListener = object : PlatformContext.SemanticsOwnerListener {
                override fun onSemanticsOwnerAppended(semanticsOwner: SemanticsOwner) {
                    owners.add(semanticsOwner)
                }

                override fun onSemanticsOwnerRemoved(semanticsOwner: SemanticsOwner) {
                    owners.remove(semanticsOwner)
                }

                override fun onSemanticsChange(semanticsOwner: SemanticsOwner) {}
                override fun onLayoutChange(semanticsOwner: SemanticsOwner, semanticsNodeId: Int) {}
            }
        }

        private val sceneContext = object : ComposeSceneContext {
            override val platformContext: PlatformContext = this@UiHarness.platformContext
        }

        var caughtError: Throwable? = null
        private val exceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
            caughtError = throwable
        }

        val scene: ComposeScene = CanvasLayersComposeScene(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            size = IntSize(width, height),
            coroutineContext = Dispatchers.Unconfined + exceptionHandler,
            composeSceneContext = sceneContext,
            invalidate = {}
        ).apply {
            setContent(content)
        }

        fun pump(frames: Int = 8, deltaMs: Long = 16L) {
            repeat(frames) {
                Snapshot.sendApplyNotifications()
                frameNs += deltaMs * 1_000_000L
                scene.render(composeCanvas, frameNs)
            }
        }

        private fun flattenNodes(root: SemanticsNode, out: MutableList<SemanticsNode>) {
            out.add(root)
            root.children.forEach { flattenNodes(it, out) }
        }

        fun allNodes(): List<SemanticsNode> {
            val out = mutableListOf<SemanticsNode>()
            owners.forEach { flattenNodes(it.unmergedRootSemanticsNode, out) }
            return out
        }

        fun allTexts(): List<String> = allNodes().mapNotNull { it.nodeText() }

        fun findByExactText(text: String): SemanticsNode? =
            allNodes().firstOrNull { it.nodeText() == text }

        fun findAllByExactText(text: String): List<SemanticsNode> =
            allNodes().filter { it.nodeText() == text }

        fun clickNode(node: SemanticsNode) {
            val clickable = generateSequence(node) { it.parent }
                .firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null }
            val invoked = clickable?.config?.getOrNull(SemanticsActions.OnClick)?.action?.invoke() ?: false
            if (!invoked) {
                val center = node.boundsInRoot.center
                scene.sendPointerEvent(
                    eventType = PointerEventType.Press,
                    position = center,
                    timeMillis = frameNs / 1_000_000L,
                    type = PointerType.Mouse,
                    button = PointerButton.Primary
                )
                pump(2)
                scene.sendPointerEvent(
                    eventType = PointerEventType.Release,
                    position = center,
                    timeMillis = frameNs / 1_000_000L,
                    type = PointerType.Mouse,
                    button = PointerButton.Primary
                )
            }
            pump(8)
        }

        fun addTaskViaQuickAdd(controller: DesktopAppController, title: String) {
            controller.openQuickAdd()
            pump(8)
            val input = allNodes().firstOrNull { it.config.getOrNull(SemanticsActions.SetText) != null }
            assertNotNull(input, "QuickAdd title field must be open")
            input.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString(title))
            pump(6)
            val addBtn = findByExactText("Add")
            assertNotNull(addBtn, "QuickAdd Add button must be present")
            clickNode(addBtn)
            pump(8)
        }

        fun deleteTaskFromUi(title: String) {
            val row = findByExactText(title)
            assertNotNull(row, "Task '$title' must be visible before deleting")
            clickNode(row)
            val deleteBtn = findByExactText("Delete")
            assertNotNull(deleteBtn, "Delete button in TaskDetailsSheet must be visible for '$title'")
            clickNode(deleteBtn)
            // Advance beyond exit animation & debounce window
            pump(20, deltaMs = 20L)
        }

        fun close() {
            scene.close()
            surface.close()
        }
    }

    private fun SemanticsNode.nodeText(): String? =
        config.getOrNull(SemanticsProperties.Text)?.joinToString("")?.takeIf { it.isNotEmpty() }

    private fun openDiskDriver(dbFile: File): SqlDriver {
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

    @Test
    fun testFreshInstallStartsWithZeroTasksAndEmptyMatrixAcrossLaunches() {
        val tempDir = createTempDirectory("yz_fresh_zero_tasks_").toFile()
        try {
            val dbFile = File(tempDir, "yieldzero.db")

            // Launch 1: Fresh installation
            val driver1 = openDiskDriver(dbFile)
            val service1 = DatabaseService(AppDatabase(driver1), driverFactory = null, activeDriver = driver1)
            service1.seedInitialHabitsIfFresh(SampleData.initialHabits)

            assertEquals(0, service1.tasks.value.size, "Fresh installation must start with 0 tasks in StateFlow")
            assertEquals(0L, service1.database.appDatabaseQueries.countActiveTasks().executeAsOne())
            assertEquals(0L, service1.database.appDatabaseQueries.countAllTasks().executeAsOne())
            assertTrue(service1.database.appDatabaseQueries.selectAllActiveSubtasks().executeAsList().isEmpty())
            assertTrue(service1.database.appDatabaseQueries.selectAllActiveAttachments().executeAsList().isEmpty())

            val harness1 = UiHarness {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = DesktopAppController(),
                    databaseService = service1
                )
            }
            try {
                harness1.pump(10)
                assertEquals(null, harness1.caughtError)
                assertEquals(
                    4,
                    harness1.findAllByExactText("No tasks").size,
                    "All 4 Eisenhower Matrix quadrants must display empty state on fresh install"
                )
                for (sample in SampleData.initialTasks) {
                    assertFalse(
                        sample.title in harness1.allTexts(),
                        "Sample task '${sample.title}' must not appear on fresh install"
                    )
                }
            } finally {
                harness1.close()
            }
            service1.closeConnection()

            // Launch 2: Subsequent app restart
            val driver2 = openDiskDriver(dbFile)
            val service2 = DatabaseService(AppDatabase(driver2), driverFactory = null, activeDriver = driver2)
            service2.seedInitialHabitsIfFresh(SampleData.initialHabits)

            assertEquals(0, service2.tasks.value.size, "Subsequent launch must still have 0 tasks")
            val harness2 = UiHarness {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = DesktopAppController(),
                    databaseService = service2
                )
            }
            try {
                harness2.pump(10)
                assertEquals(4, harness2.findAllByExactText("No tasks").size)
                assertEquals(null, harness2.caughtError)
            } finally {
                harness2.close()
            }
            service2.closeConnection()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testDeleteEveryTaskIndividuallyIncludingLastTaskPersistsAcrossRestartAndAllowsNewCreation() {
        val tempDir = createTempDirectory("yz_delete_all_ui_").toFile()
        try {
            val dbFile = File(tempDir, "yieldzero.db")
            val driver1 = openDiskDriver(dbFile)
            val service1 = DatabaseService(AppDatabase(driver1), driverFactory = null, activeDriver = driver1)
            service1.seedInitialHabitsIfFresh(SampleData.initialHabits)

            // Create diverse tasks across all quadrants, statuses, subtasks, attachments, and recurrence
            val tQ1 = service1.createTask(
                title = "Q1 Subtask & Photo Task",
                description = "Critical deliverable",
                quadrant = Quadrant.Q1,
                deadlineDate = DateTimeUtils.currentLocalDate().toString(),
                deadlineTime = "16:30",
                subtasks = listOf(
                    Subtask("sub_1", "Child item 1", isCompleted = false),
                    Subtask("sub_2", "Child item 2", isCompleted = true)
                ),
                attachments = listOf(
                    TaskAttachment(
                        id = "att_1",
                        taskId = "ignored",
                        fileName = "photo.png",
                        byteSize = 128L,
                        mimeType = "image/png",
                        contentHash = "deadbeef"
                    )
                )
            )
            val tQ2Completed = service1.createTask(
                title = "Q2 Completed Task",
                quadrant = Quadrant.Q2
            ).also { created ->
                service1.toggleTaskComplete(created, isCompleted = true)
            }
            val tQ3Recurring = service1.createTask(
                title = "Q3 Recurring Task",
                quadrant = Quadrant.Q3,
                deadlineDate = "2026-12-10",
                recurrenceRule = RecurrenceRule(RecurrenceInterval.WEEKLY, intervalValue = 1)
            )
            val tQ4Simple = service1.createTask(
                title = "Q4 Final Remaining Task",
                quadrant = Quadrant.Q4
            )

            assertEquals(4, service1.tasks.value.size)

            val controller1 = DesktopAppController()
            val harness1 = UiHarness {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = controller1,
                    databaseService = service1
                )
            }
            try {
                harness1.pump(10)

                // Delete first 3 tasks individually through the UI
                for (title in listOf(tQ1.title, tQ2Completed.title, tQ3Recurring.title)) {
                    harness1.deleteTaskFromUi(title)
                    assertNull(
                        harness1.findByExactText(title),
                        "Deleted task '$title' must disappear immediately from UI"
                    )
                    assertFalse(
                        service1.tasks.value.any { it.title == title },
                        "Deleted task '$title' must be removed from DatabaseService StateFlow"
                    )
                }

                // Only the final task remains
                assertEquals(1, service1.tasks.value.size)
                assertNotNull(harness1.findByExactText(tQ4Simple.title))

                // Delete the FINAL remaining task through the UI
                harness1.deleteTaskFromUi(tQ4Simple.title)

                // Critical assertion: final task MUST disappear immediately from UI and Matrix must be empty
                assertNull(
                    harness1.findByExactText(tQ4Simple.title),
                    "Final remaining task must disappear immediately from UI upon deletion"
                )
                assertEquals(0, service1.tasks.value.size, "DatabaseService StateFlow must be empty")
                assertEquals(0L, service1.database.appDatabaseQueries.countActiveTasks().executeAsOne())
                assertEquals(
                    4,
                    harness1.findAllByExactText("No tasks").size,
                    "All 4 Eisenhower Matrix quadrants must show empty state after deleting final task"
                )

                // Verify zero orphaned active child records remain in DB
                assertTrue(
                    service1.database.appDatabaseQueries.selectAllActiveSubtasks().executeAsList().isEmpty(),
                    "No orphaned active subtasks may remain"
                )
                assertTrue(
                    service1.database.appDatabaseQueries.selectAllActiveAttachments().executeAsList().isEmpty(),
                    "No orphaned active attachments may remain"
                )
                assertTrue(
                    service1.database.appDatabaseQueries.selectAllActiveSeries().executeAsList().isEmpty(),
                    "No orphaned active recurring series may remain"
                )
                assertEquals(null, harness1.caughtError)
            } finally {
                harness1.close()
            }
            service1.closeConnection()

            // Simulate complete app close and reopen
            val driver2 = openDiskDriver(dbFile)
            val service2 = DatabaseService(AppDatabase(driver2), driverFactory = null, activeDriver = driver2)
            service2.seedInitialHabitsIfFresh(SampleData.initialHabits)

            assertEquals(0, service2.tasks.value.size, "Deleted tasks must NEVER reappear after restart")
            assertEquals(0L, service2.database.appDatabaseQueries.countActiveTasks().executeAsOne())

            val controller2 = DesktopAppController()
            val harness2 = UiHarness {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = controller2,
                    databaseService = service2
                )
            }
            try {
                harness2.pump(10)
                assertEquals(4, harness2.findAllByExactText("No tasks").size)

                // Creating a brand-new task after deleting all tasks must work normally
                harness2.addTaskViaQuickAdd(controller2, "First Task After Clearing All")
                assertNotNull(harness2.findByExactText("First Task After Clearing All"))
                assertEquals(1, service2.tasks.value.size)
                assertEquals(null, harness2.caughtError)
            } finally {
                harness2.close()
            }
            service2.closeConnection()

            // Reopen a third time to verify newly created task persists while old deleted ones stay gone
            val driver3 = openDiskDriver(dbFile)
            val service3 = DatabaseService(AppDatabase(driver3), driverFactory = null, activeDriver = driver3)
            service3.seedInitialHabitsIfFresh(SampleData.initialHabits)
            assertEquals(listOf("First Task After Clearing All"), service3.tasks.value.map { it.title })
            service3.closeConnection()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testDeletingTaskFromFocusedQuadrantAndCalendarRemovesItEverywhere() {
        val tempDir = createTempDirectory("yz_surface_delete_").toFile()
        try {
            val dbFile = File(tempDir, "yieldzero.db")
            val driver = openDiskDriver(dbFile)
            val service = DatabaseService(AppDatabase(driver), driverFactory = null, activeDriver = driver)
            val todayIso = DateTimeUtils.currentLocalDate().toString()

            service.createTask(
                title = "Calendar Linked Task",
                quadrant = Quadrant.Q2,
                deadlineDate = todayIso,
                deadlineTime = "11:00"
            )

            val controller = DesktopAppController()
            val harness = UiHarness {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = controller,
                    databaseService = service
                )
            }
            try {
                harness.pump(8)
                // Open Calendar and tap the task chip on today's cell -> Day Details Sheet
                controller.navigateToCalendar()
                harness.pump(8)
                val calChip = harness.findByExactText("Calendar Linked Task")
                assertNotNull(calChip, "Task must appear on Calendar")
                harness.clickNode(calChip)

                // Click task inside Day Details Sheet -> opens TaskDetailsSheet
                assertNotNull(harness.findByExactText("Add Task"), "Calendar Day Details Sheet must be open")
                val sheetTaskRow = harness.findAllByExactText("Calendar Linked Task").lastOrNull()
                assertNotNull(sheetTaskRow, "Task must appear in Calendar Day Details Sheet")
                harness.clickNode(sheetTaskRow)

                val deleteBtn = harness.findByExactText("Delete")
                assertNotNull(deleteBtn, "Task opened from Calendar must expose Delete action")
                harness.clickNode(deleteBtn)
                harness.pump(20, deltaMs = 20L)

                assertNull(harness.findByExactText("Calendar Linked Task"), "Deleted task must disappear from Calendar")
                controller.navigateToHome()
                harness.pump(8)
                assertNull(harness.findByExactText("Calendar Linked Task"), "Deleted task must disappear from Matrix")
                assertEquals(4, harness.findAllByExactText("No tasks").size)

                // Test focused quadrant deletion
                val focusedTask = service.createTask("Focused Q1 Task", quadrant = Quadrant.Q1)
                harness.pump(8)
                val q1Header = harness.findByExactText("Urgent & Important")
                assertNotNull(q1Header)
                harness.clickNode(q1Header)
                harness.deleteTaskFromUi(focusedTask.title)
                assertNull(harness.findByExactText(focusedTask.title))
                assertNotNull(harness.findByExactText("No tasks"))
            } finally {
                harness.close()
            }
            service.closeConnection()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testExistingUserTasksPreservedAndPreviouslyDeletedTasksStayDeletedOnUpgrade() {
        val tempDir = createTempDirectory("yz_existing_user_data_").toFile()
        try {
            val dbFile = File(tempDir, "yieldzero.db")

            // Simulate pre-existing user database with 1 active user task and 1 previously deleted task
            run {
                val driver1 = openDiskDriver(dbFile)
                val service1 = DatabaseService(AppDatabase(driver1), driverFactory = null, activeDriver = driver1)
                val keepTask = service1.createTask(
                    title = "User Created Existing Task",
                    description = "Must remain untouched",
                    quadrant = Quadrant.Q2,
                    subtasks = listOf(Subtask("user_sub_1", "Keep subtask", isCompleted = true))
                )
                val alreadyDeleted = service1.createTask(
                    title = "Previously Deleted Task",
                    quadrant = Quadrant.Q1
                )
                service1.deleteTask(alreadyDeleted.id)
                assertEquals(listOf(keepTask.id), service1.tasks.value.map { it.id })
                service1.closeConnection()
            }

            // Reopen with updated startup flow
            run {
                val driver2 = openDiskDriver(dbFile)
                val service2 = DatabaseService(AppDatabase(driver2), driverFactory = null, activeDriver = driver2)
                service2.seedInitialHabitsIfFresh(SampleData.initialHabits)

                val tasks = service2.tasks.value
                assertEquals(1, tasks.size, "Existing user-created task must remain intact with zero duplicates or sample tasks")
                assertEquals("User Created Existing Task", tasks[0].title)
                assertEquals("Must remain untouched", tasks[0].description)
                assertEquals(Quadrant.Q2, tasks[0].quadrant)
                assertEquals(1, tasks[0].subtasks.size)
                assertTrue(tasks[0].subtasks[0].isCompleted)
                assertFalse(tasks.any { it.title == "Previously Deleted Task" })
                service2.closeConnection()
            }

            // Also verify a user who previously deleted ALL tasks does not get sample tasks inserted on upgrade
            val emptyHistoryDbFile = File(tempDir, "all_deleted_user.db")
            run {
                val d1 = openDiskDriver(emptyHistoryDbFile)
                val s1 = DatabaseService(AppDatabase(d1), driverFactory = null, activeDriver = d1)
                val oldTask = s1.createTask("Old Task", quadrant = Quadrant.Q1)
                s1.deleteTask(oldTask.id)
                s1.closeConnection()
            }
            run {
                val d2 = openDiskDriver(emptyHistoryDbFile)
                val s2 = DatabaseService(AppDatabase(d2), driverFactory = null, activeDriver = d2)
                s2.seedInitialHabitsIfFresh(SampleData.initialHabits)
                s2.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)
                assertEquals(0, s2.tasks.value.size, "Database where user deleted all tasks must stay empty")
                s2.closeConnection()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testEditBeforeImmediateDeleteDoesNotResurrectOrCorruptAndSubtaskRulesHold() {
        val tempDir = createTempDirectory("yz_edit_delete_race_").toFile()
        try {
            val dbFile = File(tempDir, "yieldzero.db")
            val driver = openDiskDriver(dbFile)
            val service = DatabaseService(AppDatabase(driver), driverFactory = null, activeDriver = driver)

            val task = service.createTask(
                title = "Race Check Task",
                quadrant = Quadrant.Q1,
                subtasks = listOf(
                    Subtask("st_keep", "Subtask A"),
                    Subtask("st_del", "Subtask B")
                )
            )

            // 1. Deleting one subtask preserves the parent task and remaining subtask
            val withoutSubB = task.copy(subtasks = task.subtasks.filter { it.id != "st_del" })
            service.updateTask(withoutSubB)
            assertEquals(1, service.tasks.value.size)
            assertEquals(listOf("st_keep"), service.tasks.value.first().subtasks.map { it.id })

            // 2. Editing title inside TaskDetailsSheet and immediately clicking Delete (<250ms debounce)
            val harness = UiHarness {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = DesktopAppController(),
                    databaseService = service
                )
            }
            try {
                harness.pump(8)
                val row = harness.findByExactText("Race Check Task")
                assertNotNull(row)
                harness.clickNode(row)

                val titleField = harness.allNodes().firstOrNull { it.config.getOrNull(SemanticsActions.SetText) != null }
                assertNotNull(titleField)
                titleField.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(
                    AnnotatedString("Edited Just Before Delete")
                )
                harness.pump(2)

                val deleteBtn = harness.findByExactText("Delete")
                assertNotNull(deleteBtn)
                harness.clickNode(deleteBtn)

                // Wait past 250ms auto-save debounce to verify debounced commit does NOT fire post-delete
                Thread.sleep(320)
                harness.pump(12)

                assertEquals(0, service.tasks.value.size, "Deleted task must stay deleted after debounce window")
                assertEquals(4, harness.findAllByExactText("No tasks").size)

                // Direct updateTask on a deleted task must also be a safe no-op
                service.updateTask(task.copy(title = "Should Not Apply"))
                assertEquals(0, service.tasks.value.size)
                val rowInDb = service.database.appDatabaseQueries.selectTaskById(task.id).executeAsOne()
                assertEquals(1L, rowInDb.is_deleted)
                assertEquals("Race Check Task", rowInDb.title)
            } finally {
                harness.close()
            }

            // 3. TaskRepository.deleteTask also cleans up child subtasks cleanly
            val repo = TaskRepository(service.database)
            val repoTask = service.createTask(
                title = "Repo Delete Task",
                quadrant = Quadrant.Q3,
                subtasks = listOf(Subtask("repo_sub_1", "Repo Sub"))
            )
            repo.deleteTask(repoTask.id)
            assertEquals(0L, repo.countTasks())
            assertTrue(service.database.appDatabaseQueries.selectActiveSubtasksForTask(repoTask.id).executeAsList().isEmpty())

            // 4. Undo restoreTask restores task and its subtasks cleanly, and re-deleting works
            val undoTask = service.createTask(
                title = "Undo Restore Task",
                quadrant = Quadrant.Q2,
                subtasks = listOf(Subtask("undo_sub_1", "Undo Sub", isCompleted = true))
            )
            service.deleteTask(undoTask.id)
            assertEquals(0, service.tasks.value.size)
            service.restoreTask(undoTask)
            assertEquals(1, service.tasks.value.size)
            assertEquals(listOf("undo_sub_1"), service.tasks.value.first().subtasks.map { it.id })
            service.deleteTask(undoTask.id)
            assertEquals(0, service.tasks.value.size)

            service.closeConnection()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testInMemoryFallbackModeStartsEmptyAndDeletesFinalTaskCleanly() {
        val controller = DesktopAppController()
        val harness = UiHarness {
            YieldZeroApp(
                driverFactory = null,
                desktopController = controller,
                databaseService = null
            )
        }
        try {
            harness.pump(8)
            assertEquals(4, harness.findAllByExactText("No tasks").size)

            harness.addTaskViaQuickAdd(controller, "Memory Task 1")
            harness.addTaskViaQuickAdd(controller, "Memory Task 2")
            assertNotNull(harness.findByExactText("Memory Task 1"))
            assertNotNull(harness.findByExactText("Memory Task 2"))

            harness.deleteTaskFromUi("Memory Task 1")
            assertNull(harness.findByExactText("Memory Task 1"))
            assertNotNull(harness.findByExactText("Memory Task 2"))

            harness.deleteTaskFromUi("Memory Task 2")
            assertNull(harness.findByExactText("Memory Task 2"))
            assertEquals(4, harness.findAllByExactText("No tasks").size)
            assertEquals(null, harness.caughtError)
        } finally {
            harness.close()
        }
    }

    @Test
    fun testSyncDoesNotResurrectLastDeletedTaskAcrossPeersAndRestarts() {
        val tempDir = createTempDirectory("yz_sync_delete_all_").toFile()
        try {
            val dbFileA = File(tempDir, "peer_a.db")
            val dbFileB = File(tempDir, "peer_b.db")

            val dA1 = openDiskDriver(dbFileA)
            val sA1 = DatabaseService(AppDatabase(dA1), driverFactory = null, activeDriver = dA1)
            val dB1 = openDiskDriver(dbFileB)
            val sB1 = DatabaseService(AppDatabase(dB1), driverFactory = null, activeDriver = dB1)

            val task = sA1.createTask("Synced Task To Delete", quadrant = Quadrant.Q1)
            val engineA1 = SyncEngine(sA1)
            val engineB1 = SyncEngine(sB1)

            // Sync create A -> B
            val deltasCreate = engineA1.getOutboundDeltas(null)
            engineB1.applyInboundDeltas("peer-a", "epoch-a", 1L, deltasCreate)
            assertEquals(1, sB1.tasks.value.size)

            // Delete last task on A and sync deletion A -> B
            sA1.deleteTask(task.id)
            assertEquals(0, sA1.tasks.value.size)
            val deltasDelete = engineA1.getOutboundDeltas(deltasCreate.last().hlc)
            engineB1.applyInboundDeltas("peer-a", "epoch-a", 1L, deltasDelete)
            assertEquals(0, sB1.tasks.value.size)

            // Re-sync B -> A must not resurrect
            val deltasFromB = engineB1.getOutboundDeltas(null)
            engineA1.applyInboundDeltas("peer-b", "epoch-b", 1L, deltasFromB)
            assertEquals(0, sA1.tasks.value.size)
            assertEquals(0, sB1.tasks.value.size)

            sA1.closeConnection()
            sB1.closeConnection()

            // Reopen both DBs on restart
            val dA2 = openDiskDriver(dbFileA)
            val sA2 = DatabaseService(AppDatabase(dA2), driverFactory = null, activeDriver = dA2)
            sA2.seedInitialHabitsIfFresh(SampleData.initialHabits)
            val dB2 = openDiskDriver(dbFileB)
            val sB2 = DatabaseService(AppDatabase(dB2), driverFactory = null, activeDriver = dB2)
            sB2.seedInitialHabitsIfFresh(SampleData.initialHabits)

            assertEquals(0, sA2.tasks.value.size)
            assertEquals(0, sB2.tasks.value.size)
            sA2.closeConnection()
            sB2.closeConnection()
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
