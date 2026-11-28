package com.yieldzero.prototype.timing

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.yieldzero.prototype.model.PomodoroPhase
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.ui.DesktopAppController
import com.yieldzero.prototype.ui.TimerScreen
import com.yieldzero.prototype.ui.YieldZeroApp
import kotlin.test.*

class EnterKeyScopeRestrictionMilestone4Test {

    @BeforeTest
    fun setup() {
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
        TimerEngine.selectAmbientSound(null)
    }

    @AfterTest
    fun tearDown() {
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
        TimerEngine.selectAmbientSound(null)
    }

    @Test
    fun testStopwatchEnterStartsWhenIdleStopsWhenRunningResumesWhenPaused() {
        // Idle state: not running, 0 elapsed
        assertFalse(TimerEngine.isStopwatchRunning)
        assertEquals(0L, TimerEngine.stopwatchElapsedMs)

        // 1. Enter when idle -> Starts
        val started = TimerEngine.triggerStopwatchPrimaryAction()
        assertTrue(started, "Enter must start idle stopwatch")
        assertTrue(TimerEngine.isStopwatchRunning, "Stopwatch must be running")

        // 2. Enter when running -> Stops (pauses)
        val stopped = TimerEngine.triggerStopwatchPrimaryAction()
        assertTrue(stopped, "Enter must stop running stopwatch")
        assertFalse(TimerEngine.isStopwatchRunning, "Stopwatch must be stopped/paused")

        // 3. Enter when paused -> Resumes
        val resumed = TimerEngine.triggerStopwatchPrimaryAction()
        assertTrue(resumed, "Enter must resume paused stopwatch")
        assertTrue(TimerEngine.isStopwatchRunning, "Stopwatch must be running again")

        // 4. Enter while running -> Stops again
        val stoppedAgain = TimerEngine.triggerStopwatchPrimaryAction()
        assertTrue(stoppedAgain, "Enter must stop running stopwatch again")
        assertFalse(TimerEngine.isStopwatchRunning, "Stopwatch must be paused again")
    }

    @Test
    fun testCountdownEnterStartsIdlePausesRunningResumesPaused() {
        TimerEngine.setCountdownDuration(900L) // 15 mins
        assertFalse(TimerEngine.isCountdownRunning)
        assertEquals(900L, TimerEngine.countdownRemainingSeconds)

        // 1. Enter when idle -> Starts
        val started = TimerEngine.triggerCountdownPrimaryAction()
        assertTrue(started, "Enter must start idle countdown")
        assertTrue(TimerEngine.isCountdownRunning, "Countdown must be running")

        // 2. Enter when running -> Pauses
        val paused = TimerEngine.triggerCountdownPrimaryAction()
        assertTrue(paused, "Enter must pause running countdown")
        assertFalse(TimerEngine.isCountdownRunning, "Countdown must be paused")

        // 3. Enter when paused -> Resumes
        val resumed = TimerEngine.triggerCountdownPrimaryAction()
        assertTrue(resumed, "Enter must resume paused countdown")
        assertTrue(TimerEngine.isCountdownRunning, "Countdown must be running again")

        // 4. Enter when running -> Pauses again
        val pausedAgain = TimerEngine.triggerCountdownPrimaryAction()
        assertTrue(pausedAgain, "Enter must pause running countdown again")
        assertFalse(TimerEngine.isCountdownRunning, "Countdown must be paused again")
    }

    @Test
    fun testPomodoroEnterStrictLifecycleAndNoAutoAdvance() {
        assertFalse(TimerEngine.isPomodoroRunning)
        assertEquals(PomodoroPhase.IDLE, TimerEngine.pomodoroPhase)

        // 1. Enter when idle -> Starts Work
        val startedWork = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(startedWork, "Enter must start work phase when idle")
        assertTrue(TimerEngine.isPomodoroRunning, "Pomodoro must be running")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

        // 2. Enter when running -> Pauses
        val pausedWork = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(pausedWork, "Enter must pause running Pomodoro")
        assertFalse(TimerEngine.isPomodoroRunning, "Pomodoro must be paused")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

        // 3. Enter when paused -> Resumes
        val resumedWork = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(resumedWork, "Enter must resume paused Pomodoro")
        assertTrue(TimerEngine.isPomodoroRunning, "Pomodoro must be running again")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

        // 4. Work completes -> Boundary confirmation gate (Strictly never auto-advances)
        TimerEngine.completeWorkPhaseDemo()
        assertFalse(TimerEngine.isPomodoroRunning, "Must halt at work complete boundary")
        assertEquals(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, TimerEngine.pomodoroPhase)

        // 5. Enter at boundary -> Explicitly confirms Start Break
        val confirmedBreak = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(confirmedBreak, "Enter must confirm Start Break at boundary")
        assertTrue(TimerEngine.isPomodoroRunning, "Break must be running")
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)

        // 6. Enter when Break running -> Pauses Break
        val pausedBreak = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(pausedBreak, "Enter must pause running Break")
        assertFalse(TimerEngine.isPomodoroRunning, "Break must be paused")
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)

        // 7. Enter when Break paused -> Resumes Break
        val resumedBreak = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(resumedBreak, "Enter must resume paused Break")
        assertTrue(TimerEngine.isPomodoroRunning, "Break must be running again")
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)

        // 8. Break completes -> Boundary confirmation gate (Strictly never auto-advances)
        TimerEngine.completeBreakPhaseDemo()
        assertFalse(TimerEngine.isPomodoroRunning, "Must halt at break complete boundary")
        assertEquals(PomodoroPhase.BREAK_COMPLETE_WAITING_WORK, TimerEngine.pomodoroPhase)

        // 9. Enter at boundary -> Explicitly confirms Start Work
        val confirmedWork = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(confirmedWork, "Enter must confirm Start Work at boundary")
        assertTrue(TimerEngine.isPomodoroRunning, "Work must be running")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)
    }

    @Test
    fun testTaskCreationEnterScopeAndDeduplication() {
        var submittedCount = 0
        var submittedTitle = ""
        var submittedDesc = ""
        var submittedQuadrant: Quadrant? = null

        val onSubmit: (String, String, Quadrant) -> Unit = { t, d, q ->
            submittedCount++
            submittedTitle = t
            submittedDesc = d
            submittedQuadrant = q
        }

        // Helper logic mimicking QuickAddSheet submitTask()
        var isSubmitted = false
        fun submitTask(rawTitle: String, rawDesc: String, quadrant: Quadrant) {
            if (isSubmitted) return
            val trimmedTitle = rawTitle.trim()
            if (trimmedTitle.isNotBlank()) {
                isSubmitted = true
                onSubmit(trimmedTitle, rawDesc.trim(), quadrant)
            }
        }

        // Test 1: Empty title cannot submit
        submitTask("", "Description here", Quadrant.Q1)
        assertEquals(0, submittedCount, "Empty title must not submit task")
        assertFalse(isSubmitted, "isSubmitted flag must remain false after empty title attempt")

        // Test 2: Whitespace-only title cannot submit
        submitTask("   \t  \n  ", "Description here", Quadrant.Q1)
        assertEquals(0, submittedCount, "Whitespace-only title must not submit task")
        assertFalse(isSubmitted, "isSubmitted flag must remain false after whitespace-only title attempt")

        // Test 3: Valid title submits successfully
        submitTask("Complete Milestone 4", "Line 1\nLine 2 multiline description", Quadrant.Q2)
        assertEquals(1, submittedCount, "Valid title must submit task exactly once")
        assertEquals("Complete Milestone 4", submittedTitle)
        assertEquals("Line 1\nLine 2 multiline description", submittedDesc)
        assertEquals(Quadrant.Q2, submittedQuadrant)
        assertTrue(isSubmitted)

        // Test 4: Duplicate execution (e.g. native IME onDone racing with hardware KeyEvent) is eliminated
        submitTask("Complete Milestone 4", "Line 1\nLine 2 multiline description", Quadrant.Q2)
        assertEquals(1, submittedCount, "Duplicate submission must be completely eliminated by guard")
    }

    @OptIn(InternalComposeUiApi::class)
    private fun pressEnter(
        controller: DesktopAppController,
        key: Key = Key.Enter,
        holdRepeats: Int = 0,
        ctrl: Boolean = false,
        alt: Boolean = false,
        meta: Boolean = false
    ): Boolean {
        val downHandled = controller.handleComposeKeyEventForPrimaryAction(
            KeyEvent(
                key = key,
                type = KeyEventType.KeyDown,
                isCtrlPressed = ctrl,
                isAltPressed = alt,
                isMetaPressed = meta
            )
        )
        repeat(holdRepeats) {
            controller.handleComposeKeyEventForPrimaryAction(
                KeyEvent(
                    key = key,
                    type = KeyEventType.KeyDown,
                    isCtrlPressed = ctrl,
                    isAltPressed = alt,
                    isMetaPressed = meta
                )
            )
        }
        controller.handleComposeKeyEventForPrimaryAction(
            KeyEvent(
                key = key,
                type = KeyEventType.KeyUp,
                isCtrlPressed = ctrl,
                isAltPressed = alt,
                isMetaPressed = meta
            )
        )
        return downHandled
    }

    @OptIn(InternalComposeUiApi::class)
    @Test
    fun testControllerEnterHeldKeyRepeatProtectionAndSingleExecutionAcrossNestedHandlers() {
        val controller = DesktopAppController()
        controller.isTimerActive = true
        var isCountdownMode = true
        controller.onTriggerTimerPrimaryAction = {
            if (isCountdownMode) TimerEngine.triggerCountdownPrimaryAction()
            else TimerEngine.triggerPomodoroPrimaryAction()
        }

        TimerEngine.setCountdownDuration(300L)
        assertFalse(TimerEngine.isCountdownRunning)

        // 1. Holding Enter down across multiple KeyDown events triggers ONCE (Idle -> Running), never toggles back
        val firstDown = controller.handleComposeKeyEventForPrimaryAction(
            KeyEvent(key = Key.Enter, type = KeyEventType.KeyDown)
        )
        assertTrue(firstDown)
        assertTrue(TimerEngine.isCountdownRunning, "Initial KeyDown must start countdown")

        // Simulate nested handler (e.g. parent Window + child Box) AND OS auto-repeat KeyDowns while held
        repeat(5) {
            val repeatDown = controller.handleComposeKeyEventForPrimaryAction(
                KeyEvent(key = Key.Enter, type = KeyEventType.KeyDown)
            )
            assertTrue(repeatDown, "Repeated KeyDown must be consumed without re-triggering")
            assertTrue(TimerEngine.isCountdownRunning, "Held Enter must NOT pause/toggle countdown while still held")
        }

        // Android-style isRepeat=true on direct controller path also must not fire
        assertTrue(
            controller.handleTimerOrStopwatchEnterKey(
                isEnterKey = true,
                isKeyDown = true,
                isKeyUp = false,
                isRepeat = true
            )
        )
        assertTrue(TimerEngine.isCountdownRunning)

        // KeyUp releases guard and consumes KeyUp (preventing child clickable activation)
        val upHandled = controller.handleComposeKeyEventForPrimaryAction(
            KeyEvent(key = Key.Enter, type = KeyEventType.KeyUp)
        )
        assertTrue(upHandled, "KeyUp must be consumed on active timer screen")
        assertFalse(controller.isEnterKeyPressed)
        assertTrue(TimerEngine.isCountdownRunning, "KeyUp itself must not toggle state")

        // 2. Next distinct physical press (NumPadEnter) pauses Running -> Paused
        assertTrue(pressEnter(controller, key = Key.NumPadEnter, holdRepeats = 3))
        assertFalse(TimerEngine.isCountdownRunning, "Second physical press must pause countdown")

        // 3. Next physical press resumes Paused -> Running
        assertTrue(pressEnter(controller, key = Key.Enter))
        assertTrue(TimerEngine.isCountdownRunning, "Third physical press must resume countdown")

        // 4. Modifiers (Ctrl+Enter, Alt+Enter, Meta+Enter) are NOT intercepted
        assertFalse(pressEnter(controller, key = Key.Enter, ctrl = true))
        assertFalse(pressEnter(controller, key = Key.Enter, alt = true))
        assertFalse(pressEnter(controller, key = Key.Enter, meta = true))
        assertTrue(TimerEngine.isCountdownRunning, "Modified Enter keys must not toggle countdown")

        // 5. Switch to Pomodoro mode -> Enter starts, pauses, resumes, confirms boundaries
        isCountdownMode = false
        assertTrue(pressEnter(controller, key = Key.Enter, holdRepeats = 2))
        assertTrue(TimerEngine.isPomodoroRunning)
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

        assertTrue(pressEnter(controller, key = Key.Enter))
        assertFalse(TimerEngine.isPomodoroRunning)

        assertTrue(pressEnter(controller, key = Key.Enter))
        assertTrue(TimerEngine.isPomodoroRunning)

        TimerEngine.completeWorkPhaseDemo()
        assertEquals(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, TimerEngine.pomodoroPhase)
        assertTrue(pressEnter(controller, key = Key.Enter))
        assertTrue(TimerEngine.isPomodoroRunning)
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)

        TimerEngine.completeBreakPhaseDemo()
        assertEquals(PomodoroPhase.BREAK_COMPLETE_WAITING_WORK, TimerEngine.pomodoroPhase)
        assertTrue(pressEnter(controller, key = Key.Enter))
        assertTrue(TimerEngine.isPomodoroRunning)
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)
    }

    @OptIn(InternalComposeUiApi::class)
    @Test
    fun testEnterSuppressedWhenModalOrTextInputActiveOrScreenInactive() {
        val controller = DesktopAppController()
        controller.onTriggerTimerPrimaryAction = { TimerEngine.triggerCountdownPrimaryAction() }
        TimerEngine.setCountdownDuration(300L)

        // Inactive screen (Home/Tools/Calendar/Habits): Enter must not fire and returns false
        controller.isTimerActive = false
        controller.isStopwatchActive = false
        assertFalse(pressEnter(controller))
        assertFalse(TimerEngine.isCountdownRunning)

        // Active timer, but global modal open -> suppressed
        controller.isTimerActive = true
        controller.isModalActive = true
        assertFalse(pressEnter(controller))
        assertFalse(TimerEngine.isCountdownRunning)
        controller.isModalActive = false

        // Sound modal open -> suppressed
        controller.isSoundModalActive = true
        assertFalse(pressEnter(controller))
        assertFalse(TimerEngine.isCountdownRunning)
        controller.isSoundModalActive = false

        // Text input active -> suppressed
        controller.isTextInputActive = true
        assertFalse(pressEnter(controller))
        assertFalse(TimerEngine.isCountdownRunning)
        controller.isTextInputActive = false

        // Stopwatch menu open -> suppressed
        controller.isTimerActive = false
        controller.isStopwatchActive = true
        controller.onTriggerStopwatchPrimaryAction = { TimerEngine.triggerStopwatchPrimaryAction() }
        controller.isStopwatchMenuActive = true
        assertFalse(pressEnter(controller))
        assertFalse(TimerEngine.isStopwatchRunning)
    }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test
    fun testComposeTimerScreenKeyPropagationCountdownAndPomodoroWithButtonParity() {
        val controller = DesktopAppController()
        TimerEngine.setCountdownDuration(600L)
        var isGlobalModalOpen = false

        val scene = ImageComposeScene(
            width = 800,
            height = 1000,
            density = Density(1f),
            content = {
                TimerScreen(
                    onBack = {},
                    desktopController = controller,
                    isGlobalModalOpen = isGlobalModalOpen
                )
            }
        )
        try {
            scene.render()
            assertTrue(controller.isTimerActive, "TimerScreen must activate controller.isTimerActive")

            // 1. Countdown: Enter starts (Idle -> Running), hold-repeats blocked, pauses, resumes
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))) // held repeat
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertTrue(TimerEngine.isCountdownRunning, "Compose Enter must start idle Countdown")

            // Pause via Enter
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertFalse(TimerEngine.isCountdownRunning, "Compose Enter must pause running Countdown")

            // Resume via Enter
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertTrue(TimerEngine.isCountdownRunning, "Compose Enter must resume paused Countdown")

            // Parity check with visible Countdown Pause/Resume button action
            assertTrue(TimerEngine.triggerCountdownPrimaryAction())
            assertFalse(TimerEngine.isCountdownRunning, "Visible button action must pause symmetrically")

            // 2. Switch to Pomodoro mode via Tab (focus-independent mode switch)
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyDown)))
            assertFalse(scene.sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyUp)))
            Snapshot.sendApplyNotifications()
            scene.render(16_000_000L)

            // Start Work via Enter after mode switch
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))) // held repeat
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertTrue(TimerEngine.isPomodoroRunning, "Compose Enter must start Pomodoro Work after mode switch")
            assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

            // Pause Work via Enter
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertFalse(TimerEngine.isPomodoroRunning, "Compose Enter must pause Pomodoro Work")

            // Resume Work via Enter
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertTrue(TimerEngine.isPomodoroRunning, "Compose Enter must resume Pomodoro Work")

            // Work completes -> never auto-advances; Enter explicitly starts Break
            TimerEngine.completeWorkPhaseDemo()
            scene.render()
            assertEquals(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, TimerEngine.pomodoroPhase)
            assertFalse(TimerEngine.isPomodoroRunning)

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertTrue(TimerEngine.isPomodoroRunning, "Compose Enter must start Break at Work Complete boundary")
            assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)

            // Break completes -> never auto-advances; Enter explicitly starts Work
            TimerEngine.completeBreakPhaseDemo()
            scene.render()
            assertEquals(PomodoroPhase.BREAK_COMPLETE_WAITING_WORK, TimerEngine.pomodoroPhase)
            assertFalse(TimerEngine.isPomodoroRunning)

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            scene.render()
            assertTrue(TimerEngine.isPomodoroRunning, "Compose Enter must start Work at Break Complete boundary")
            assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)
        } finally {
            scene.close()
        }
        assertFalse(controller.isTimerActive, "Disposing TimerScreen must clear isTimerActive")
    }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test
    fun testComposeYieldZeroAppRootEnterPropagationFocusIndependenceAndModalSuppression() {
        val controller = DesktopAppController()
        TimerEngine.setCountdownDuration(300L)

        val scene = ImageComposeScene(
            width = 900,
            height = 1000,
            density = Density(1f),
            content = {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = controller,
                    onExit = {}
                )
            }
        )
        var frameNs = 0L
        fun pump() {
            Snapshot.sendApplyNotifications()
            frameNs += 16_000_000L
            scene.render(frameNs)
        }
        try {
            pump()

            // On Home/Matrix: Enter must NOT start any timer
            assertFalse(controller.isTimerActive)
            assertFalse(controller.isStopwatchActive)
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            pump()
            assertFalse(TimerEngine.isCountdownRunning)
            assertFalse(TimerEngine.isPomodoroRunning)
            assertFalse(TimerEngine.isStopwatchRunning)

            // Navigate to Timer via controller
            controller.navigateToTimer()
            pump()
            assertTrue(controller.isTimerActive)

            // Dispatch Enter through YieldZeroApp root -> starts Countdown
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            pump()
            assertTrue(TimerEngine.isCountdownRunning, "Root Enter propagation must start Countdown")

            // Open Settings modal -> Enter must be suppressed (must NOT pause running Countdown)
            controller.openSettings()
            pump()
            assertTrue(controller.isModalActive)
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            pump()
            assertTrue(TimerEngine.isCountdownRunning, "Enter while Settings modal is open must NOT toggle Countdown")

            // Dismiss modal via Esc/controller -> Enter pauses Countdown again
            assertTrue(controller.dismissActiveModal())
            pump()
            pump()
            assertFalse(controller.isModalActive, "Modal flag must clear after dismissing Settings")
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            pump()
            assertFalse(TimerEngine.isCountdownRunning, "Enter after dismissing modal must pause Countdown")

            // Navigate to Stopwatch -> Enter starts, stops, resumes Stopwatch
            controller.navigateToStopwatch()
            pump()
            assertTrue(controller.isStopwatchActive)
            assertFalse(controller.isTimerActive)

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            pump()
            assertTrue(TimerEngine.isStopwatchRunning, "Root Enter propagation must start Stopwatch")

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            pump()
            assertFalse(TimerEngine.isStopwatchRunning, "Root Enter propagation must stop Stopwatch")

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown)))
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp)))
            pump()
            assertTrue(TimerEngine.isStopwatchRunning, "Root Enter propagation must resume Stopwatch")
        } finally {
            scene.close()
        }
    }
}
