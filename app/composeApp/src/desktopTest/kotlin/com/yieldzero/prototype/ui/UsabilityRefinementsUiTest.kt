package com.yieldzero.prototype.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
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
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.model.AppSettingsState
import com.yieldzero.prototype.model.DateTimeUtils
import com.yieldzero.prototype.model.LocalAppSettings
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.model.Task
import com.yieldzero.prototype.model.TimeFormatPreference
import com.yieldzero.prototype.timing.TimerEngine
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Surface
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class UsabilityRefinementsUiTest {

    private inner class SemanticsTestHarness(
        width: Int = 1024,
        height: Int = 780,
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        private val owners = LinkedHashSet<SemanticsOwner>()
        val surface = Surface.makeRasterN32Premul(width, height)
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
            override val platformContext: PlatformContext = this@SemanticsTestHarness.platformContext
        }

        var caughtCoroutineError: Throwable? = null
        private val exceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
            caughtCoroutineError = throwable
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

        fun pump(frames: Int = 6, deltaMs: Long = 16L) {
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

        fun allSemanticsNodes(): List<SemanticsNode> {
            val result = mutableListOf<SemanticsNode>()
            owners.forEach { owner ->
                flattenNodes(owner.unmergedRootSemanticsNode, result)
            }
            return result
        }

        fun findNodeByExactText(text: String): SemanticsNode? =
            allSemanticsNodes().firstOrNull { it.nodeText() == text }

        fun findNodeByTextContains(substring: String): SemanticsNode? =
            allSemanticsNodes().firstOrNull { it.nodeText()?.contains(substring) == true }

        fun findNodeByContentDesc(desc: String): SemanticsNode? =
            allSemanticsNodes().firstOrNull { desc in it.contentDescriptions() }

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
            pump(6)
        }

        fun close() {
            scene.close()
            surface.close()
        }
    }

    private fun SemanticsNode.nodeText(): String? =
        config.getOrNull(SemanticsProperties.Text)?.joinToString("")?.takeIf { it.isNotEmpty() }

    private fun SemanticsNode.editableText(): String? =
        config.getOrNull(SemanticsProperties.EditableText)?.text

    private fun SemanticsNode.contentDescriptions(): List<String> =
        config.getOrNull(SemanticsProperties.ContentDescription) ?: emptyList()

    private fun resetTimers() {
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
        TimerEngine.selectAmbientSound(null)
    }

    @BeforeTest
    fun setup() {
        resetTimers()
    }

    @AfterTest
    fun tearDown() {
        resetTimers()
    }

    @Test
    fun testQuickAddTaskEmitsNoConfirmationPopup() {
        val controller = DesktopAppController()
        val harness = SemanticsTestHarness(width = 1024, height = 768) {
            YieldZeroApp(
                driverFactory = null,
                desktopController = controller,
                onExit = {}
            )
        }
        try {
            harness.pump(8)

            controller.openQuickAdd()
            harness.pump(12)
            Thread.sleep(50)
            harness.pump(12)

            val editNodes = harness.allSemanticsNodes().filter { it.config.getOrNull(SemanticsActions.SetText) != null }
            assertTrue(editNodes.isNotEmpty(), "QuickAddSheet text input should be present")
            val setOk = editNodes.first().config.getOrNull(SemanticsActions.SetText)?.action?.invoke(
                AnnotatedString("Zero Popup Task Check")
            )
            assertEquals(true, setOk, "QuickAdd title SetText must be accepted")
            harness.pump(12)
            Thread.sleep(50)
            harness.pump(12)

            // Invoke IME Done OR click Add button directly
            harness.allSemanticsNodes()
                .firstOrNull { it.config.getOrNull(SemanticsActions.SetText) != null }
                ?.config?.getOrNull(SemanticsActions.OnImeAction)?.action?.invoke()
            harness.pump(12)

            if (harness.allSemanticsNodes().any { it.nodeText() == "What would you like to do?" }) {
                val submitBtn = harness.findNodeByExactText("Add")
                assertNotNull(submitBtn, "Add button should be present while QuickAdd is open")
                harness.clickNode(submitBtn)
                harness.pump(12)
            }

            assertEquals(null, harness.caughtCoroutineError, "QuickAdd must not emit uncaught coroutine errors")

            val allTexts = harness.allSemanticsNodes().mapNotNull { it.nodeText() }
            assertFalse(
                allTexts.any { it.nodeTextContainsQuickAddPrompt() },
                "QuickAddSheet should close immediately after task creation"
            )
            assertTrue(
                allTexts.any { it.contains("Zero Popup Task Check") },
                "Newly added task should appear immediately in the quadrant. Found: $allTexts"
            )
            assertFalse(
                allTexts.any { it.contains("Task added to", ignoreCase = true) },
                "Task-creation confirmation popup must NOT appear. Found texts: $allTexts"
            )
        } finally {
            harness.close()
        }
    }

    private fun String.nodeTextContainsQuickAddPrompt(): Boolean =
        this == "What would you like to do?"

    @Test
    fun testTaskDetailsTitleAndNotesStayOpenAndKeepFocusAcrossContinuousEdits() {
        val controller = DesktopAppController()
        val harness = SemanticsTestHarness(width = 1024, height = 820) {
            YieldZeroApp(
                driverFactory = null,
                desktopController = controller,
                onExit = {}
            )
        }
        try {
            harness.pump(8)

            // Create a task via QuickAdd on an empty Matrix and open it inside YieldZeroApp
            val taskTitle = "Editable Focus Task"
            controller.openQuickAdd()
            harness.pump(8)
            val quickAddTitleInput = harness.allSemanticsNodes()
                .firstOrNull { it.config.getOrNull(SemanticsActions.SetText) != null }
            assertNotNull(quickAddTitleInput, "QuickAdd title input must be mounted")
            quickAddTitleInput.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(
                AnnotatedString(taskTitle)
            )
            harness.pump(8)
            val addBtn = harness.findNodeByExactText("Add")
            assertNotNull(addBtn, "QuickAdd Add button must be present")
            harness.clickNode(addBtn)
            harness.pump(8)

            val taskRow = harness.findNodeByExactText(taskTitle)
            assertNotNull(taskRow, "Created task '$taskTitle' must be rendered on MatrixScreen")
            harness.clickNode(taskRow)
            harness.pump(8)

            assertNotNull(harness.findNodeByTextContains("Quadrant "), "TaskDetailsSheet must open")

            val titleSteps = listOf("Final", "Final Review", "Final Review Specification")
            for (step in titleSteps) {
                val titleNode = harness.allSemanticsNodes()
                    .filter { it.config.getOrNull(SemanticsActions.SetText) != null }
                    .firstOrNull()
                assertNotNull(titleNode, "Title input must remain active and mounted during edit step '$step'")
                titleNode.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString(step))
                harness.pump(4)
            }
            // Wait past 250ms auto-save debounce (previously YieldZeroApp closed TaskDetailsSheet on update!)
            Thread.sleep(340)
            harness.pump(8)

            assertNotNull(harness.findNodeByTextContains("Quadrant "), "TaskDetailsSheet must remain open after title auto-save")

            val noteSteps = listOf("Notes updated", "Notes updated with multi-word continuous input")
            for (step in noteSteps) {
                val editableNodes = harness.allSemanticsNodes().filter { it.config.getOrNull(SemanticsActions.SetText) != null }
                assertTrue(editableNodes.size >= 2, "Title and Notes inputs must both stay mounted")
                editableNodes[1].config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString(step))
                harness.pump(4)
            }
            Thread.sleep(340)
            harness.pump(8)

            assertNotNull(harness.findNodeByTextContains("Quadrant "), "TaskDetailsSheet must remain open after notes auto-save")
            val liveEditableTexts = harness.allSemanticsNodes().mapNotNull { it.editableText() }
            assertTrue("Final Review Specification" in liveEditableTexts, "Typed title lost: $liveEditableTexts")
            assertTrue("Notes updated with multi-word continuous input" in liveEditableTexts, "Typed notes lost: $liveEditableTexts")
        } finally {
            harness.close()
        }
    }

    @Test
    fun testMatrixCompletedTasksOrderedBottomAndGearOpensSettingsDirectly() {
        var showCompleted by mutableStateOf(true)
        var settingsOpened = false
        val tasks = listOf(
            Task(id = "q1_done", title = "Completed Alpha", quadrant = Quadrant.Q1, isCompleted = true, createdAt = 3000L),
            Task(id = "q1_active_1", title = "Active Beta", quadrant = Quadrant.Q1, isCompleted = false, createdAt = 2000L),
            Task(id = "q1_active_2", title = "Active Gamma", quadrant = Quadrant.Q1, isCompleted = false, createdAt = 1000L)
        )

        val harness = SemanticsTestHarness(width = 1024, height = 768) {
            YieldZeroTheme {
                MatrixScreen(
                    tasks = tasks,
                    showCompleted = showCompleted,
                    onToggleShowCompleted = { showCompleted = !showCompleted },
                    onTaskClick = {},
                    onToggleTaskComplete = {},
                    onMoveQuadrant = { _, _ -> },
                    onOpenQuickAdd = {},
                    onOpenSettings = { settingsOpened = true }
                )
            }
        }
        try {
            harness.pump(6)
            val activeBetaNode = harness.findNodeByExactText("Active Beta")
            val activeGammaNode = harness.findNodeByExactText("Active Gamma")
            val completedAlphaNode = harness.findNodeByExactText("Completed Alpha")
            assertNotNull(activeBetaNode)
            assertNotNull(activeGammaNode)
            assertNotNull(completedAlphaNode)

            // Incomplete tasks ordered newest-first above completed task at the bottom
            assertTrue(activeBetaNode.boundsInRoot.top < activeGammaNode.boundsInRoot.top)
            assertTrue(activeGammaNode.boundsInRoot.top < completedAlphaNode.boundsInRoot.top)

            // Hide completed tasks when showCompleted is false
            showCompleted = false
            harness.pump(6)
            assertFalse(harness.allSemanticsNodes().any { it.nodeText() == "Completed Alpha" })
            assertNotNull(harness.findNodeByExactText("Active Beta"))

            // Three-dots Options button is replaced with direct Settings gear button
            assertEquals(null, harness.findNodeByContentDesc("Options"), "Three-dots Options icon must be replaced")
            val settingsBtn = harness.findNodeByContentDesc("Settings")
            assertNotNull(settingsBtn, "Matrix Settings gear icon should exist")
            harness.clickNode(settingsBtn)
            harness.pump(6)

            assertTrue(settingsOpened, "Clicking gear icon must open Settings directly")
            val postClickTexts = harness.allSemanticsNodes().mapNotNull { it.nodeText() }
            assertFalse("Add Task" in postClickTexts)
            assertFalse("Hide Completed" in postClickTexts)
            assertFalse("Show Completed" in postClickTexts)
        } finally {
            harness.close()
        }
    }

    @Test
    fun testTimerWheelsScrollableAndEndsAtReactsToTimeFormat() {
        var settings by mutableStateOf(
            AppSettingsState(savedTimeFormat = TimeFormatPreference.H12, firstDayOfWeek = 1)
        )
        TimerEngine.setCountdownDuration(1320L) // 00h 22m 00s

        val harness = SemanticsTestHarness(width = 900, height = 760) {
            YieldZeroTheme {
                CompositionLocalProvider(LocalAppSettings provides settings) {
                    TimerScreen(onBack = {})
                }
            }
        }
        try {
            harness.pump(8)
            val beforeSecs = TimerEngine.countdownDurationSeconds
            assertEquals(1320L, beforeSecs)

            val minCenter = harness.findNodeByExactText("22")
            assertNotNull(minCenter, "Minutes wheel center value 22 should be rendered")
            harness.scene.sendPointerEvent(
                eventType = PointerEventType.Scroll,
                position = minCenter.boundsInRoot.center,
                scrollDelta = Offset(0f, 3f),
                type = PointerType.Mouse
            )
            harness.pump(15)
            Thread.sleep(50)
            harness.pump(10)

            assertTrue(
                TimerEngine.countdownDurationSeconds != beforeSecs,
                "Scrolling the minutes wheel must update countdown duration (was $beforeSecs, now ${TimerEngine.countdownDurationSeconds})"
            )

            // Start countdown and verify "Ends at" reflects 12h vs 24h dynamically
            TimerEngine.startCountdown(600L)
            harness.pump(6)
            val ends12 = harness.findNodeByTextContains("Ends at")?.nodeText()
            assertNotNull(ends12, "Running countdown should display Ends at indicator")
            assertTrue(
                ends12.endsWith("AM") || ends12.endsWith("PM"),
                "Expected 12-hour Ends at format, got '$ends12'"
            )

            settings = settings.copy(savedTimeFormat = TimeFormatPreference.H24)
            harness.pump(6)
            val ends24 = harness.findNodeByTextContains("Ends at")?.nodeText()
            assertNotNull(ends24)
            assertFalse(
                ends24.endsWith("AM") || ends24.endsWith("PM"),
                "Expected 24-hour Ends at format, got '$ends24'"
            )
        } finally {
            harness.close()
        }
    }

    @Test
    fun testDeadlinePickerShortcutsNoFridayDirectNumericAndAllMinutes() {
        var savedTime: String? = null
        val today = LocalDate.of(2026, 11, 28)
        val todayHuman = DateTimeUtils.formatHumanDate(today)
        val task = Task(
            id = "deadline_ui_task",
            title = "Deadline Editing",
            quadrant = Quadrant.Q1,
            deadlineDate = todayHuman,
            deadlineTime = "15:00"
        )

        val harness = SemanticsTestHarness(width = 960, height = 840) {
            YieldZeroTheme {
                CompositionLocalProvider(
                    LocalAppSettings provides AppSettingsState(
                        savedTimeFormat = TimeFormatPreference.H24,
                        firstDayOfWeek = 1
                    )
                ) {
                    TaskDetailsSheet(
                        task = task,
                        onDismiss = {},
                        onUpdateTask = { updated -> savedTime = updated.deadlineTime },
                        onDeleteTask = {},
                        onPromoteSubtask = { _, _ -> }
                    )
                }
            }
        }
        try {
            harness.pump(6)
            val deadlineRow = harness.findNodeByTextContains("15:00") ?: harness.findNodeByTextContains(todayHuman)
            assertNotNull(deadlineRow, "Deadline row should be displayed in TaskDetailsSheet")
            harness.clickNode(deadlineRow)
            harness.pump(6)

            assertNotNull(harness.findNodeByExactText("Set Task Deadline"))
            val dialogTexts = harness.allSemanticsNodes().mapNotNull { it.nodeText() }
            assertFalse(dialogTexts.any { it.equals("Friday", ignoreCase = true) }, "Friday shortcut must be removed")
            assertTrue("Today" in dialogTexts)
            assertTrue("Tomorrow" in dialogTexts)
            assertTrue("In 3 Days" in dialogTexts)
            assertTrue("Next Week" in dialogTexts)

            val hourInput = harness.allSemanticsNodes().first { it.editableText() == "15" }
            val minInput = harness.allSemanticsNodes().first { it.editableText() == "00" }
            hourInput.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString("7"))
            minInput.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString("75"))
            harness.pump(4)

            val applyBtn = harness.findNodeByExactText("Apply Deadline")
            assertNotNull(applyBtn)
            harness.clickNode(applyBtn)
            harness.pump(4)
            assertNotNull(harness.findNodeByTextContains("00–59"), "Invalid minute 75 must display validation hint")
            assertNotNull(harness.findNodeByExactText("Set Task Deadline"), "Dialog must stay open on invalid minute")

            val liveMinInput = harness.allSemanticsNodes().first { it.editableText() == "75" }
            liveMinInput.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString("42"))
            harness.pump(4)
            harness.clickNode(applyBtn)
            harness.pump(6)

            assertEquals("07:42", savedTime, "Direct numeric deadline entry 07:42 must persist exactly")
        } finally {
            harness.close()
        }
    }

    @Test
    fun testSettingsPreferencesCalendarWeekStartAndHabitsSundayNoRest() {
        var settingsState by mutableStateOf(
            AppSettingsState(savedTimeFormat = TimeFormatPreference.H24, firstDayOfWeek = 1)
        )

        val settingsHarness = SemanticsTestHarness(width = 900, height = 800) {
            YieldZeroTheme {
                CompositionLocalProvider(LocalAppSettings provides settingsState) {
                    SettingsDialog(
                        onDismiss = {},
                        settingsState = settingsState,
                        onTimeFormatChange = { fmt ->
                            settingsState = settingsState.copy(savedTimeFormat = fmt)
                        },
                        onFirstDayOfWeekChange = { dow ->
                            settingsState = settingsState.copy(firstDayOfWeek = dow)
                        }
                    )
                }
            }
        }
        try {
            settingsHarness.pump(8)
            assertNotNull(settingsHarness.findNodeByExactText("PREFERENCES"))
            assertNotNull(settingsHarness.findNodeByExactText("Monday (Default)"))

            val opt12h = settingsHarness.findNodeByExactText("12-hour")
            val optSu = settingsHarness.findNodeByExactText("Su")
            assertNotNull(opt12h)
            assertNotNull(optSu)
            settingsHarness.clickNode(opt12h)
            settingsHarness.clickNode(optSu)
            settingsHarness.pump(4)

            assertEquals(TimeFormatPreference.H12, settingsState.savedTimeFormat)
            assertEquals(7, settingsState.firstDayOfWeek)
            assertNotNull(settingsHarness.findNodeByExactText("Sunday"))
        } finally {
            settingsHarness.close()
        }

        val today = DateTimeUtils.currentLocalDate()
        val calTask = Task(
            id = "cal_t1",
            title = "Evening Sync",
            quadrant = Quadrant.Q2,
            deadlineDate = today.toString(),
            deadlineTime = "17:00"
        )
        val calHarness = SemanticsTestHarness(width = 900, height = 800) {
            YieldZeroTheme {
                CompositionLocalProvider(LocalAppSettings provides settingsState) {
                    CalendarScreen(
                        tasks = listOf(calTask),
                        onBack = {}
                    )
                }
            }
        }
        try {
            calHarness.pump(6)
            val headerNodes = calHarness.allSemanticsNodes()
                .filter { it.nodeText() in listOf("S", "M", "T", "W", "F") }
                .sortedBy { it.boundsInRoot.left }
            assertTrue(headerNodes.isNotEmpty())
            assertEquals(
                "S",
                headerNodes.first().nodeText(),
                "Leftmost calendar weekday header must be Sunday ('S') when Sunday-start is enabled"
            )

            val taskChip = calHarness.findNodeByExactText("Evening Sync")
            assertNotNull(taskChip, "Calendar day cell should render task chip")
            calHarness.clickNode(taskChip)
            calHarness.pump(6)
            assertNotNull(calHarness.findNodeByExactText("5:00 PM"), "Calendar day sheet must format 17:00 as '5:00 PM' under H12")
        } finally {
            calHarness.close()
        }

        val sundayDate = "2026-11-22"
        val habitsHarness = SemanticsTestHarness(width = 900, height = 820) {
            YieldZeroTheme {
                CompositionLocalProvider(LocalAppSettings provides settingsState) {
                    HabitsScreen(
                        habits = SampleData.initialHabits,
                        initialCompletions = mapOf("h1" to setOf(sundayDate)),
                        initialSelectedDateStr = sundayDate,
                        onToggleHabitToday = {},
                        onBack = {}
                    )
                }
            }
        }
        try {
            habitsHarness.pump(6)
            val firstHabit = habitsHarness.findNodeByExactText(SampleData.initialHabits.first().title)
            assertNotNull(firstHabit)
            habitsHarness.clickNode(firstHabit)
            habitsHarness.pump(8)

            val allHabitTexts = habitsHarness.allSemanticsNodes().mapNotNull { it.nodeText() }
            assertTrue(
                allHabitTexts.any { it.contains("52W ACTIVITY (STARTS SUN)") },
                "Heatmap header must indicate Sunday week alignment. Texts: $allHabitTexts"
            )
            assertFalse(
                allHabitTexts.any { it.equals("Rest", ignoreCase = true) },
                "'Rest' habit legend option must be completely removed"
            )
            assertTrue(allHabitTexts.contains("Completed"))
            assertTrue(allHabitTexts.contains("Missed"))
            assertTrue(allHabitTexts.contains("Unrecorded"))
        } finally {
            habitsHarness.close()
        }
    }

    @Test
    fun testAttachmentPreviewRendersProperImageBox() {
        val tempDir = java.nio.file.Files.createTempDirectory("yz_preview_ui_").toFile()
        try {
            val pngFile = java.io.File(tempDir, "sample_photo.png")
            val img = java.awt.image.BufferedImage(480, 320, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            g.color = java.awt.Color(40, 140, 250)
            g.fillRect(0, 0, 240, 320)
            g.color = java.awt.Color(240, 80, 80)
            g.fillRect(240, 0, 240, 320)
            g.color = java.awt.Color(250, 220, 60)
            g.fillOval(140, 60, 200, 200)
            g.dispose()
            javax.imageio.ImageIO.write(img, "png", pngFile)

            val task = Task(
                id = "task_preview_1",
                title = "Photo Task",
                quadrant = Quadrant.Q1,
                attachments = listOf(
                    com.yieldzero.prototype.model.TaskAttachment(
                        id = "att_1",
                        taskId = "task_preview_1",
                        fileName = "sample_photo.png",
                        filePath = pngFile.absolutePath,
                        byteSize = pngFile.length(),
                        mimeType = "image/png",
                        contentHash = "abc123"
                    )
                ),
                hasAttachment = true,
                attachmentName = "sample_photo.png"
            )

            val harness = SemanticsTestHarness(width = 412, height = 880) {
                YieldZeroTheme {
                    TaskDetailsSheet(
                        task = task,
                        onDismiss = {},
                        onUpdateTask = {},
                        onDeleteTask = {},
                        onPromoteSubtask = { _, _ -> }
                    )
                }
            }
            try {
                harness.pump(10)
                Thread.sleep(150)
                harness.pump(8)

                val thumbNode = harness.findNodeByContentDesc("sample_photo.png")
                assertNotNull(thumbNode, "Thumbnail image node should exist")
                harness.clickNode(thumbNode)
                harness.pump(10)
                Thread.sleep(250)
                harness.pump(16)
                assertEquals(null, harness.caughtCoroutineError, "Attachment preview must not throw coroutine errors")

                val snap = harness.surface.makeImageSnapshot()
                try {
                    val previewImgNode = harness.allSemanticsNodes().firstOrNull {
                        "sample_photo.png" in it.contentDescriptions() && it.boundsInRoot.width > 120f
                    }
                    assertNotNull(previewImgNode, "Full image preview node must render inside framed preview box")
                    assertTrue(
                        previewImgNode.boundsInRoot.height > 120f,
                        "Preview image height must preserve aspect ratio cleanly: ${previewImgNode.boundsInRoot}"
                    )

                    val headerTitleNode = harness.allSemanticsNodes().firstOrNull {
                        it.nodeText() == "sample_photo.png" && it.boundsInRoot.top < previewImgNode.boundsInRoot.top
                    }
                    assertNotNull(headerTitleNode, "Filename header must sit cleanly above the image box")
                    assertTrue(
                        headerTitleNode.boundsInRoot.bottom <= previewImgNode.boundsInRoot.top,
                        "Header (${headerTitleNode.boundsInRoot}) must not overlap image preview (${previewImgNode.boundsInRoot})"
                    )

                    assertNotNull(
                        harness.findNodeByTextContains("480 × 320"),
                        "Decoded image dimensions must appear below the image box"
                    )

                    // Verify actual non-black rendered bitmap pixels inside the center of the preview image
                    val pix = org.jetbrains.skia.Bitmap.makeFromImage(snap).use { bmp ->
                        bmp.getColor(
                            previewImgNode.boundsInRoot.center.x.toInt(),
                            previewImgNode.boundsInRoot.center.y.toInt()
                        )
                    }
                    val r = (pix ushr 16) and 0xFF
                    val gChan = (pix ushr 8) and 0xFF
                    val b = pix and 0xFF
                    assertTrue(
                        r > 100 || gChan > 100 || b > 100,
                        "Preview center pixel must render actual image colors instead of black square (rgb=$r,$gChan,$b)"
                    )
                } finally {
                    snap.close()
                }
            } finally {
                harness.close()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
