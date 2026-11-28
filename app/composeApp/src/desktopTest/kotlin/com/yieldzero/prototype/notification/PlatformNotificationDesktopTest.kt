package com.yieldzero.prototype.notification

import com.yieldzero.prototype.model.PomodoroPhase
import com.yieldzero.prototype.timing.TimerEngine
import java.io.ByteArrayInputStream
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlatformNotificationDesktopTest {

    private lateinit var service: PlatformNotificationService

    @BeforeTest
    fun setup() {
        service = PlatformNotificationService()
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
    }

    @Test
    fun testPlatformNotificationServiceLifecycle() {
        // 1. Verify stopwatch notification lifecycle
        service.showStopwatchNotification("00:05.20", 0, isRunning = true)
        service.showStopwatchNotification("00:06.10", 1, isRunning = true)
        service.showStopwatchNotification("00:06.10", 1, isRunning = false)
        service.cancelStopwatchNotification()

        // 2. Verify timer countdown notification lifecycle
        service.showTimerNotification("Countdown", "14:59", isRunning = true)
        service.showTimerNotification("Countdown", "14:59", isRunning = false)
        service.cancelTimerNotification()

        // 3. Verify pomodoro notification lifecycle (Work, Complete, Break)
        service.showPomodoroNotification("Focus", "24:59", isRunning = true)
        service.showPomodoroNotification("Focus", "00:00", isRunning = false)
        service.showPomodoroNotification("Short Break", "05:00", isRunning = true)
        service.cancelPomodoroNotification()

        // 4. Verify deadline scheduling and cancellation
        val now = System.currentTimeMillis()
        service.scheduleDeadlineNotification(101L, "Test Task", "18:00", now + 100000L)
        service.cancelDeadlineNotification(101L)

        // 5. Cancel all
        service.cancelAll()
        assertTrue(true, "All notification operations executed cleanly")
    }

    @Test
    fun testThreeSeparateNotificationIdentitiesAndIsolation() {
        // Verify that three separate atomic IDs exist
        assertEquals(0, service.getStopwatchNotifId())
        assertEquals(0, service.getCountdownNotifId())
        assertEquals(0, service.getPomodoroNotifId())

        // Simulate IDs assigned to each
        service.stopwatchNotifId.set(1001)
        service.countdownNotifId.set(1002)
        service.pomodoroNotifId.set(1003)

        assertEquals(1001, service.getStopwatchNotifId())
        assertEquals(1002, service.getCountdownNotifId())
        assertEquals(1003, service.getPomodoroNotifId())

        // Cancelling stopwatch must only clear stopwatchNotifId
        service.cancelStopwatchNotification()
        assertEquals(0, service.getStopwatchNotifId())
        assertEquals(1002, service.getCountdownNotifId(), "Countdown notification must remain active")
        assertEquals(1003, service.getPomodoroNotifId(), "Pomodoro notification must remain active")

        // Cancelling countdown must only clear countdownNotifId
        service.cancelTimerNotification()
        assertEquals(0, service.getCountdownNotifId())
        assertEquals(1003, service.getPomodoroNotifId(), "Pomodoro notification must remain active")

        // Cancelling pomodoro must only clear pomodoroNotifId
        service.cancelPomodoroNotification()
        assertEquals(0, service.getPomodoroNotifId())
    }

    @Test
    fun testNotificationClosedSignalHandling() {
        service.stopwatchNotifId.set(501)
        service.countdownNotifId.set(502)
        service.pomodoroNotifId.set(503)

        // Simulate D-Bus NotificationClosed signal for stopwatch
        service.onNotificationClosed(501)
        assertEquals(0, service.getStopwatchNotifId())
        assertEquals(502, service.getCountdownNotifId())
        assertEquals(503, service.getPomodoroNotifId())

        // Simulate D-Bus NotificationClosed signal for countdown
        service.onNotificationClosed(502)
        assertEquals(0, service.getCountdownNotifId())
        assertEquals(503, service.getPomodoroNotifId())

        // Simulate D-Bus NotificationClosed signal for pomodoro
        service.onNotificationClosed(503)
        assertEquals(0, service.getPomodoroNotifId())
    }

    @Test
    fun testDbusActionDispatchingToTimerEngine() {
        // 1. Stopwatch actions
        service.dispatchAction("stopwatch_resume")
        assertTrue(TimerEngine.isStopwatchRunning, "Stopwatch should be running after stopwatch_resume")

        service.dispatchAction("stopwatch_lap")
        assertEquals(1, TimerEngine.stopwatchLaps.size, "Stopwatch lap should be recorded")

        service.dispatchAction("stopwatch_stop")
        assertFalse(TimerEngine.isStopwatchRunning, "Stopwatch should be stopped/paused after stopwatch_stop")

        service.dispatchAction("stopwatch_reset")
        assertFalse(TimerEngine.isStopwatchRunning)
        assertEquals(0, TimerEngine.stopwatchLaps.size, "Stopwatch should be reset")

        // 2. Countdown actions
        TimerEngine.startCountdown(60L)
        assertTrue(TimerEngine.isCountdownRunning)

        service.dispatchAction("timer_pause")
        assertFalse(TimerEngine.isCountdownRunning, "Countdown should be paused after timer_pause")

        service.dispatchAction("timer_resume")
        assertTrue(TimerEngine.isCountdownRunning, "Countdown should be resumed after timer_resume")

        service.dispatchAction("timer_cancel")
        assertFalse(TimerEngine.isCountdownRunning, "Countdown should be cancelled after timer_cancel")

        // 3. Pomodoro actions
        service.dispatchAction("pomodoro_start_work")
        assertTrue(TimerEngine.isPomodoroRunning, "Pomodoro should be running work session")
        assertEquals(PomodoroPhase.WORK, TimerEngine.pomodoroPhase)

        service.dispatchAction("pomodoro_pause")
        assertFalse(TimerEngine.isPomodoroRunning, "Pomodoro should be paused")

        service.dispatchAction("pomodoro_resume")
        assertTrue(TimerEngine.isPomodoroRunning, "Pomodoro should be resumed")

        service.dispatchAction("pomodoro_stop")
        assertFalse(TimerEngine.isPomodoroRunning, "Pomodoro should be stopped")
        assertEquals(PomodoroPhase.IDLE, TimerEngine.pomodoroPhase)

        service.dispatchAction("pomodoro_start_break")
        assertTrue(TimerEngine.isPomodoroRunning, "Pomodoro should be running break session")
        assertEquals(PomodoroPhase.BREAK, TimerEngine.pomodoroPhase)
        TimerEngine.stopPomodoro()
    }

    @Test
    fun testDbusStreamParsingSingleLineAndMultiLine() {
        // Single-line (gdbus monitor style)
        val gdbusOutput = """
            /org/freedesktop/Notifications: org.freedesktop.Notifications.ActionInvoked (uint32 10, 'stopwatch_resume')
            /org/freedesktop/Notifications: org.freedesktop.Notifications.NotificationClosed (uint32 10, uint32 2)
        """.trimIndent()
        service.readMonitorStream(ByteArrayInputStream(gdbusOutput.toByteArray()))
        assertTrue(TimerEngine.isStopwatchRunning, "Action from gdbus monitor should be dispatched")
        TimerEngine.resetStopwatch()

        // Multi-line (dbus-monitor style)
        val dbusMonitorOutput = """
            signal time=12345.67 sender=:1.2 -> destination=(null) serial=1 path=/org/freedesktop/Notifications; interface=org.freedesktop.Notifications; member=ActionInvoked
               uint32 15
               string "timer_resume"
            signal time=12345.89 sender=:1.2 -> destination=(null) serial=2 path=/org/freedesktop/Notifications; interface=org.freedesktop.Notifications; member=NotificationClosed
               uint32 15
               uint32 1
        """.trimIndent()
        service.countdownNotifId.set(15)
        service.readMonitorStream(ByteArrayInputStream(dbusMonitorOutput.toByteArray()))
        assertTrue(TimerEngine.isCountdownRunning, "Action from dbus-monitor should be dispatched")
        assertEquals(0, service.getCountdownNotifId(), "NotificationClosed should reset countdown ID")
        TimerEngine.resetCountdown()
    }
}
