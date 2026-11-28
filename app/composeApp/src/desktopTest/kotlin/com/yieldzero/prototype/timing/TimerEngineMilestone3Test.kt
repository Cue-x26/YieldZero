package com.yieldzero.prototype.timing

import com.yieldzero.prototype.audio.AmbientTrack
import com.yieldzero.prototype.model.PomodoroPhase
import kotlin.test.*

class TimerEngineMilestone3Test {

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
    fun testStopwatchEnterStartsWhenIdleAndResumesWhenPaused() {
        assertEquals(false, TimerEngine.isStopwatchRunning)
        assertEquals(0L, TimerEngine.stopwatchElapsedMs)

        // 1. Enter when idle -> Starts
        val handledStart = TimerEngine.triggerStopwatchPrimaryAction()
        assertTrue(handledStart, "Enter must trigger start when stopwatch is idle")
        assertTrue(TimerEngine.isStopwatchRunning, "Stopwatch must be running after Enter")

        // 2. Enter while already running -> Stops running stopwatch (Milestone 4 spec)
        val handledWhileRunning = TimerEngine.triggerStopwatchPrimaryAction()
        assertTrue(handledWhileRunning, "Enter must stop stopwatch when running")
        assertFalse(TimerEngine.isStopwatchRunning, "Stopwatch must be stopped/paused after Enter")

        // 3. Enter when paused -> Resumes
        val handledResume = TimerEngine.triggerStopwatchPrimaryAction()
        assertTrue(handledResume, "Enter must trigger resume when stopwatch is paused")
        assertTrue(TimerEngine.isStopwatchRunning, "Stopwatch must be running after resume")
    }

    @Test
    fun testCountdownEnterStartsPreparedAndResumesWhenPaused() {
        TimerEngine.setCountdownDuration(600L)
        assertFalse(TimerEngine.isCountdownRunning)
        assertEquals(600L, TimerEngine.countdownRemainingSeconds)

        // 1. Enter when prepared -> Starts
        val handledStart = TimerEngine.triggerCountdownPrimaryAction()
        assertTrue(handledStart, "Enter must start prepared countdown")
        assertTrue(TimerEngine.isCountdownRunning, "Countdown must be running")

        // 2. Enter while running -> Pauses countdown (Milestone 4 spec)
        val handledWhileRunning = TimerEngine.triggerCountdownPrimaryAction()
        assertTrue(handledWhileRunning, "Enter must pause running countdown")
        assertFalse(TimerEngine.isCountdownRunning, "Countdown must be paused after Enter")

        // 3. Enter when paused -> Resumes
        val handledResume = TimerEngine.triggerCountdownPrimaryAction()
        assertTrue(handledResume, "Enter must resume paused countdown")
        assertTrue(TimerEngine.isCountdownRunning, "Countdown must be running after resume")
    }

    @Test
    fun testPomodoroEnterStartsWorkWhenIdleResumesWhenPausedAndConfirmsBoundaries() {
        assertFalse(TimerEngine.isPomodoroRunning)
        assertEquals(PomodoroPhase.IDLE, TimerEngine.pomodoroPhase)

        // 1. Enter when idle -> Starts Work
        val handledStartWork = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(handledStartWork, "Enter must start work phase when idle")
        assertTrue(TimerEngine.isPomodoroRunning, "Pomodoro must be running")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

        // 2. Enter while running -> Pauses Pomodoro
        val handledPause = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(handledPause, "Enter must pause running Pomodoro")
        assertFalse(TimerEngine.isPomodoroRunning, "Pomodoro should be paused after Enter")

        // 3. Enter when paused -> Resumes
        val handledResume = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(handledResume, "Enter must resume paused Pomodoro phase")
        assertTrue(TimerEngine.isPomodoroRunning, "Pomodoro must be running after resume")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

        // 4. Work completes -> Boundary confirmation gate (Never auto-advances)
        TimerEngine.completeWorkPhaseDemo()
        assertFalse(TimerEngine.isPomodoroRunning, "Pomodoro must halt at work boundary")
        assertEquals(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, TimerEngine.pomodoroPhase)

        // 5. Enter at Work Complete boundary -> Explicitly confirms Start Break
        val handledConfirmBreak = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(handledConfirmBreak, "Enter must confirm Start Break at boundary")
        assertTrue(TimerEngine.isPomodoroRunning, "Break must be running")
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)

        // 6. Break completes -> Boundary confirmation gate (Never auto-advances)
        TimerEngine.completeBreakPhaseDemo()
        assertFalse(TimerEngine.isPomodoroRunning, "Pomodoro must halt at break boundary")
        assertEquals(PomodoroPhase.BREAK_COMPLETE_WAITING_WORK, TimerEngine.pomodoroPhase)

        // 7. Enter at Break Complete boundary -> Explicitly confirms Start Work
        val handledConfirmWork = TimerEngine.triggerPomodoroPrimaryAction()
        assertTrue(handledConfirmWork, "Enter must confirm Start Work at boundary")
        assertTrue(TimerEngine.isPomodoroRunning, "Work must be running")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)
    }

    @Test
    fun testAmbientAudioThreeOptionsAndSeamlessSwitching() {
        // Default is Sound Off (null)
        assertNull(TimerEngine.activeAmbientTrack, "Default ambient track must be Sound Off (null)")

        // Option 1: Select Clock
        TimerEngine.selectAmbientSound(AmbientTrack.CLOCK)
        assertEquals(AmbientTrack.CLOCK, TimerEngine.activeAmbientTrack, "Clock must be active")

        // Option 2: Seamless switch from Clock to Storm
        TimerEngine.selectAmbientSound(AmbientTrack.STORM)
        assertEquals(AmbientTrack.STORM, TimerEngine.activeAmbientTrack, "Storm must replace Clock seamlessly")

        // Option 3: Sound Off (null) stops audio and clears selection
        TimerEngine.selectAmbientSound(null)
        assertNull(TimerEngine.activeAmbientTrack, "Sound Off must clear active track to null")

        // Continuity across Pomodoro phases
        TimerEngine.selectAmbientSound(AmbientTrack.CLOCK)
        TimerEngine.startPomodoroWork(1500L)
        assertEquals(AmbientTrack.CLOCK, TimerEngine.activeAmbientTrack, "Ambient sound continues during Work")

        TimerEngine.completeWorkPhaseDemo()
        assertEquals(AmbientTrack.CLOCK, TimerEngine.activeAmbientTrack, "Ambient sound continues waiting for Break")

        TimerEngine.startPomodoroBreak(300L)
        assertEquals(AmbientTrack.CLOCK, TimerEngine.activeAmbientTrack, "Ambient sound continues into Break")
    }

    @Test
    fun testCountdownPrimaryActionStatesDuplicateStartAndZeroRestart() {
        TimerEngine.setCountdownDuration(1L)
        assertTrue(TimerEngine.isCountdownIdle())
        assertEquals(TimerEngine.CountdownPrimaryAction.START, TimerEngine.getCountdownPrimaryAction())

        // Start from idle
        assertTrue(TimerEngine.triggerCountdownPrimaryAction())
        assertTrue(TimerEngine.isCountdownRunning)
        assertFalse(TimerEngine.isCountdownIdle())
        assertEquals(TimerEngine.CountdownPrimaryAction.PAUSE, TimerEngine.getCountdownPrimaryAction())

        // Duplicate startCountdown() while running must be a no-op
        val originalEndTime = TimerEngine.countdownTargetEndTimeMs
        TimerEngine.startCountdown()
        assertEquals(originalEndTime, TimerEngine.countdownTargetEndTimeMs, "Duplicate startCountdown() must not reset active target end time")

        // Wait for 1-second countdown to reach 00:00 and transition into Milestone 5 negative overtime
        Thread.sleep(1150L)
        assertTrue(TimerEngine.isCountdownRunning, "Countdown continues running into negative overtime")
        assertTrue(TimerEngine.isCountdownOvertime, "Countdown enters overtime state")
        assertEquals(0L, TimerEngine.countdownRemainingSeconds)
        assertEquals(TimerEngine.CountdownPrimaryAction.PAUSE, TimerEngine.getCountdownPrimaryAction())

        // Pause overtime
        TimerEngine.pauseCountdown()
        assertFalse(TimerEngine.isCountdownRunning)
        assertTrue(TimerEngine.isCountdownOvertime)
        assertEquals(TimerEngine.CountdownPrimaryAction.RESUME, TimerEngine.getCountdownPrimaryAction())

        // Reset restores configured duration
        TimerEngine.resetCountdown()
        assertFalse(TimerEngine.isCountdownRunning)
        assertFalse(TimerEngine.isCountdownOvertime)
        assertEquals(TimerEngine.CountdownPrimaryAction.START, TimerEngine.getCountdownPrimaryAction())

        // Triggering primary action restarts from configured duration
        assertTrue(TimerEngine.triggerCountdownPrimaryAction())
        assertTrue(TimerEngine.isCountdownRunning)
        assertEquals(1L, TimerEngine.countdownRemainingSeconds)
    }

    @Test
    fun testPomodoroPrimaryActionStatesAndSelectedPhaseParity() {
        assertEquals(TimerEngine.PomodoroPrimaryAction.START_WORK, TimerEngine.getPomodoroPrimaryAction())
        assertFalse(TimerEngine.isPomodoroSessionActiveOrPaused())

        // User switches phase pill to Short Break before starting -> primary action must start Short Break, not override to Focus
        TimerEngine.setPomodoroPhase("Short Break", 300L)
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)
        assertFalse(TimerEngine.isPomodoroSessionActiveOrPaused())
        assertEquals(TimerEngine.PomodoroPrimaryAction.RESUME, TimerEngine.getPomodoroPrimaryAction())

        assertTrue(TimerEngine.triggerPomodoroPrimaryAction())
        assertTrue(TimerEngine.isPomodoroRunning)
        assertEquals("Short Break", TimerEngine.pomodoroPhaseType)
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)
        assertTrue(TimerEngine.isPomodoroSessionActiveOrPaused())
        assertEquals(TimerEngine.PomodoroPrimaryAction.PAUSE, TimerEngine.getPomodoroPrimaryAction())

        // Sub-second pause keeps isPomodoroSessionActiveOrPaused() true
        assertTrue(TimerEngine.triggerPomodoroPrimaryAction())
        assertFalse(TimerEngine.isPomodoroRunning)
        assertEquals(TimerEngine.PomodoroPrimaryAction.RESUME, TimerEngine.getPomodoroPrimaryAction())

        // Work completion gate never auto-advances and requires explicit confirmation
        TimerEngine.stopPomodoro()
        TimerEngine.startPomodoroWork(1L)
        Thread.sleep(1150L)
        assertFalse(
            TimerEngine.isPomodoroRunning,
            "Pomodoro 1s work phase should have completed (remaining=${TimerEngine.pomodoroSecondsRemaining}, phase=${TimerEngine.pomodoroPhase}, deltaMs=${System.currentTimeMillis() - TimerEngine.pomodoroTargetEndTimeMs})"
        )
        assertEquals(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, TimerEngine.pomodoroPhase)
        assertEquals(TimerEngine.PomodoroPrimaryAction.START_BREAK, TimerEngine.getPomodoroPrimaryAction())

        Thread.sleep(150L)
        assertEquals(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, TimerEngine.pomodoroPhase, "Pomodoro must never auto-advance into Break")
        assertFalse(TimerEngine.isPomodoroRunning)
    }

    @Test
    fun testEnterKeyPressGuardBlocksHoldRepeatUntilKeyUpOrReset() {
        val guard = EnterKeyPressGuard()
        assertFalse(guard.isPressed)

        assertTrue(guard.onKeyDown(), "First KeyDown must be accepted")
        assertTrue(guard.isPressed)

        // Repeated KeyDown events while held must be rejected
        assertFalse(guard.onKeyDown(), "Second KeyDown while held must be blocked")
        assertFalse(guard.onKeyDown(), "Third KeyDown while held must be blocked")
        assertTrue(guard.isPressed)

        // KeyUp releases the guard
        guard.onKeyUp()
        assertFalse(guard.isPressed)
        assertTrue(guard.onKeyDown(), "Next KeyDown after KeyUp must be accepted")

        // Reset also clears pressed state (e.g. window focus loss or modal open)
        guard.reset()
        assertFalse(guard.isPressed)
        assertTrue(guard.onKeyDown(), "KeyDown after reset must be accepted")
    }
}
