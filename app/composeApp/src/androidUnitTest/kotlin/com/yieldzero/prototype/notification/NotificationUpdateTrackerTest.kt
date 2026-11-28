package com.yieldzero.prototype.notification

import com.yieldzero.prototype.model.PomodoroPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NotificationUpdateTrackerTest {

    @Test
    fun testNotificationIdsAreDistinctAndIndependent() {
        val ids = setOf(
            TimerNotificationConstants.NOTIF_ID_STOPWATCH,
            TimerNotificationConstants.NOTIF_ID_TIMER,
            TimerNotificationConstants.NOTIF_ID_POMODORO
        )
        assertEquals(3, ids.size)
        assertNotEquals(TimerNotificationConstants.NOTIF_ID_STOPWATCH.toLong(), TimerNotificationConstants.NOTIF_ID_DEADLINE_BASE)
        assertTrue(TimerNotificationConstants.NOTIF_ID_DEADLINE_BASE > TimerNotificationConstants.NOTIF_ID_POMODORO)
    }

    @Test
    fun testStopwatchAntiSpamDeduplicatesIdenticalRunningTicks() {
        val tracker = NotificationUpdateTracker(isApi36Plus = true)
        val base = 1_000_000L

        assertTrue(
            tracker.shouldPostStopwatch(
                StopwatchNotificationState(1000L, "00:01.00", base, 0, null, true)
            )
        )
        // Same lap count and base within 1500ms -> skipped (chronometer handles ticking)
        assertFalse(
            tracker.shouldPostStopwatch(
                StopwatchNotificationState(2000L, "00:02.00", base + 10L, 0, null, true)
            )
        )
        // Recording a lap triggers immediate update
        assertTrue(
            tracker.shouldPostStopwatch(
                StopwatchNotificationState(3000L, "00:03.00", base, 1, "00:03.00", true)
            )
        )
        // Pausing triggers immediate update, duplicate pause is skipped
        assertTrue(
            tracker.shouldPostStopwatch(
                StopwatchNotificationState(3500L, "00:03.50", 0L, 1, "00:03.00", false)
            )
        )
        assertFalse(
            tracker.shouldPostStopwatch(
                StopwatchNotificationState(3500L, "00:03.50", 0L, 1, "00:03.00", false)
            )
        )
    }

    @Test
    fun testLegacyCountdownDoesNotRepostDuringRunningTicks() {
        val tracker = NotificationUpdateTracker(isApi36Plus = false)
        val t0 = 5_000_000L
        val targetEnd = t0 + 100_000L

        // Initial post succeeds
        assertTrue(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 100L, "01:40", targetEnd, false, 0L, 0, true),
                t0
            )
        )
        // Legacy path uses pure native Chronometer without progress bar: zero periodic reposts
        assertFalse(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 90L, "01:30", targetEnd, false, 0L, 100, true),
                t0 + 10_000L
            )
        )
        // Transition to overtime posts once, then never spams
        assertTrue(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 0L, "-00:00:01", targetEnd, true, 1L, 0, true),
                t0 + 101_000L
            )
        )
        assertFalse(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 0L, "-00:00:02", targetEnd, true, 2L, 0, true),
                t0 + 102_000L
            )
        )
    }

    @Test
    fun testCountdownThrottlesProgressUpdatesAndAvoidsOvertimeSpam() {
        val tracker = NotificationUpdateTracker(isApi36Plus = true)
        val t0 = 5_000_000L
        val targetEnd = t0 + 100_000L

        // Initial post succeeds
        assertTrue(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 100L, "01:40", targetEnd, false, 0L, 0, true),
                t0
            )
        )
        // 1 second later (1% change, < 2000ms cooldown) -> skipped
        assertFalse(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 99L, "01:39", targetEnd, false, 0L, 10, true),
                t0 + 1000L
            )
        )
        // 2 seconds later (2% change, >= 2000ms cooldown) -> posted
        assertTrue(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 98L, "01:38", targetEnd, false, 0L, 20, true),
                t0 + 2000L
            )
        )
        // Transition to overtime -> posted once
        assertTrue(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 0L, "-00:00:01", targetEnd, true, 1L, 0, true),
                t0 + 101_000L
            )
        )
        // Subsequent overtime seconds -> skipped (native chronometer continues counting negative)
        assertFalse(
            tracker.shouldPostCountdown(
                CountdownNotificationState("Countdown", 100L, 0L, "-00:00:02", targetEnd, true, 2L, 0, true),
                t0 + 102_000L
            )
        )
    }

    @Test
    fun testPomodoroPhaseTransitionsAlwaysUpdate() {
        val tracker = NotificationUpdateTracker(isApi36Plus = false)
        val t0 = 8_000_000L
        val targetEnd = t0 + 1500_000L

        assertTrue(
            tracker.shouldPostPomodoro(
                PomodoroNotificationState(PomodoroPhase.WORK, "Focus", 1500L, 1500L, "25:00", targetEnd, 0, true, false),
                t0
            )
        )
        // 1% change on legacy uses 2% buckets + 2s cooldown -> skipped
        assertFalse(
            tracker.shouldPostPomodoro(
                PomodoroNotificationState(PomodoroPhase.WORK, "Focus", 1500L, 1485L, "24:45", targetEnd, 10, true, false),
                t0 + 15_000L
            )
        )
        // Completion waiting gate -> immediate update
        assertTrue(
            tracker.shouldPostPomodoro(
                PomodoroNotificationState(PomodoroPhase.WORK_COMPLETE_WAITING_BREAK, "Focus", 1500L, 0L, "00:00", 0L, 1000, false, true),
                t0 + 1500_000L
            )
        )
        // Starting Break phase -> immediate update
        assertTrue(
            tracker.shouldPostPomodoro(
                PomodoroNotificationState(PomodoroPhase.BREAK, "Short Break", 300L, 300L, "05:00", t0 + 1800_000L, 0, true, false),
                t0 + 1501_000L
            )
        )
    }

    @Test
    fun testResettingOneTrackerDoesNotAffectOthers() {
        val tracker = NotificationUpdateTracker(isApi36Plus = true)
        val now = 10_000_000L

        assertTrue(tracker.shouldPostStopwatch(StopwatchNotificationState(1000L, "00:01.00", now - 1000L, 0, null, true)))
        assertTrue(tracker.shouldPostCountdown(CountdownNotificationState("Countdown", 60L, 60L, "01:00", now + 60_000L, false, 0L, 0, true), now))
        assertTrue(tracker.shouldPostPomodoro(PomodoroNotificationState(PomodoroPhase.WORK, "Focus", 1500L, 1500L, "25:00", now + 1500_000L, 0, true, false), now))

        // Cancel only Countdown
        tracker.resetCountdown()

        // Stopwatch and Pomodoro remain tracked and deduplicated
        assertFalse(tracker.shouldPostStopwatch(StopwatchNotificationState(2000L, "00:02.00", now - 1000L, 0, null, true)))
        assertFalse(tracker.shouldPostPomodoro(PomodoroNotificationState(PomodoroPhase.WORK, "Focus", 1500L, 1499L, "24:59", now + 1500_000L, 0, true, false), now + 1000L))
        // Countdown can immediately post again when restarted
        assertTrue(tracker.shouldPostCountdown(CountdownNotificationState("Countdown", 60L, 60L, "01:00", now + 61_000L, false, 0L, 0, true), now + 1000L))
    }

    @Test
    fun testFormatHelpers() {
        assertEquals("45s", formatDurationSummary(45L))
        assertEquals("25m", formatDurationSummary(1500L))
        assertEquals("1m 30s", formatDurationSummary(90L))
        assertEquals("1h", formatDurationSummary(3600L))
        assertEquals("1h 15m", formatDurationSummary(4500L))

        assertEquals("00:45", formatClockDuration(45L))
        assertEquals("22:00", formatClockDuration(1320L))
        assertEquals("25:00", formatClockDuration(1500L))
        assertEquals("01:00:00", formatClockDuration(3600L))
        assertEquals("01:15:05", formatClockDuration(4505L))
    }
}
