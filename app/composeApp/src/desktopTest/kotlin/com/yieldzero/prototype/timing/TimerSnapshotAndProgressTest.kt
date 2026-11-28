package com.yieldzero.prototype.timing

import com.yieldzero.prototype.model.LapRecord
import com.yieldzero.prototype.model.PomodoroPhase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimerSnapshotAndProgressTest {

    @BeforeTest
    fun setup() {
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
    }

    @AfterTest
    fun tearDown() {
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
    }

    @Test
    fun testCalculateProgressPermilleBoundaries() {
        assertEquals(0, TimerEngine.calculateProgressPermille(0L, 1000L))
        assertEquals(500, TimerEngine.calculateProgressPermille(500L, 1000L))
        assertEquals(1000, TimerEngine.calculateProgressPermille(1000L, 1000L))
        assertEquals(1000, TimerEngine.calculateProgressPermille(1500L, 1000L))
        assertEquals(0, TimerEngine.calculateProgressPermille(-100L, 1000L))
        assertEquals(0, TimerEngine.calculateProgressPermille(500L, 0L))
    }

    @Test
    fun testRestoreStopwatchSnapshotRunningAndPaused() {
        val now = 1_000_000L
        val laps = listOf(LapRecord(1, 3000L, 3000L))
        TimerEngine.restoreStopwatchSnapshot(
            wasRunning = true,
            startEpochMs = now - 5000L,
            accumulatedMs = 10_000L,
            laps = laps,
            nowMs = now
        )
        assertTrue(TimerEngine.isStopwatchRunning)
        assertEquals(10_000L, TimerEngine.stopwatchAccumulatedMs)
        assertEquals(1, TimerEngine.stopwatchLaps.size)
        assertTrue(TimerEngine.getStopwatchElapsed() >= 15_000L)

        // Guard prevents overwriting an active stopwatch
        TimerEngine.restoreStopwatchSnapshot(
            wasRunning = false,
            startEpochMs = 0L,
            accumulatedMs = 0L,
            laps = emptyList(),
            nowMs = now
        )
        assertTrue(TimerEngine.isStopwatchRunning)
    }

    @Test
    fun testRestoreCountdownSnapshotEntersOvertimeWhenTargetPassed() {
        val now = 2_000_000L
        TimerEngine.restoreCountdownSnapshot(
            wasRunning = true,
            durationSeconds = 60L,
            targetEndTimeMs = now - 7000L,
            remainingMsWhenPaused = 60_000L,
            wasOvertime = false,
            overtimeSeconds = 0L,
            nowMs = now
        )
        assertTrue(TimerEngine.isCountdownRunning)
        assertTrue(TimerEngine.isCountdownOvertime)
        assertEquals(0L, TimerEngine.countdownRemainingSeconds)
        assertTrue(TimerEngine.countdownOvertimeSeconds >= 7L)
    }

    @Test
    fun testRestorePomodoroSnapshotHaltsAtPhaseBoundaryWithoutAutoAdvance() {
        val now = 3_000_000L
        TimerEngine.restorePomodoroSnapshot(
            wasRunning = true,
            phase = PomodoroPhase.WORK,
            phaseType = "Focus",
            targetSeconds = 1500L,
            targetEndTimeMs = now - 2000L,
            remainingMsWhenPaused = 1500_000L,
            nowMs = now
        )
        assertFalse(TimerEngine.isPomodoroRunning)
        assertEquals(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, TimerEngine.pomodoroPhase)
        assertEquals(0L, TimerEngine.pomodoroSecondsRemaining)
    }
}
