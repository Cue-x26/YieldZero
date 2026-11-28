package com.yieldzero.prototype.notification

import com.yieldzero.prototype.timing.TimerEngine
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

/**
 * CachyOS / Linux Desktop Notification Service for YieldZero.
 *
 * Implements native Freedesktop D-Bus notification integration (org.freedesktop.Notifications).
 *
 * Features:
 * 1. Three completely independent, simultaneously visible notifications:
 *    - YieldZero Stopwatch (stable replacement ID `stopwatchNotifId`)
 *    - YieldZero Countdown (stable replacement ID `countdownNotifId`)
 *    - YieldZero Pomodoro (stable replacement ID `pomodoroNotifId`)
 *    Updating or cancelling one never overwrites or dismisses the others.
 * 2. In-place replacement via D-Bus `replaces_id` eliminating notification popup flood and spam.
 * 3. Non-blocking D-Bus invocation via `gdbus call` / native D-Bus with fallback to `notify-send`.
 * 4. Interactive D-Bus action buttons (Lap, Stop, Resume, Reset, Pause, Cancel, Start Break, Start Work)
 *    captured via `dbus-monitor` / `gdbus monitor` for `ActionInvoked` signals and dispatched to `TimerEngine`.
 * 5. Automatic tracking of `NotificationClosed` signals to cleanly reset replacement IDs when notifications are dismissed.
 * 6. Scheduled task deadline reminders with exact delay execution and cancellation.
 */
actual class PlatformNotificationService actual constructor() {

    internal val stopwatchNotifId = AtomicInteger(0)
    internal val countdownNotifId = AtomicInteger(0)
    internal val pomodoroNotifId = AtomicInteger(0)

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "YieldZero-DesktopNotification").apply { isDaemon = true }
    }

    private val scheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "YieldZero-DesktopDeadlineScheduler").apply { isDaemon = true }
    }

    private val scheduledDeadlines = ConcurrentHashMap<Long, ScheduledFuture<*>>()

    init {
        startDbusActionMonitor()
    }

    internal fun getStopwatchNotifId(): Int = stopwatchNotifId.get()
    internal fun getCountdownNotifId(): Int = countdownNotifId.get()
    internal fun getPomodoroNotifId(): Int = pomodoroNotifId.get()

    // ========================================================================
    // 1. STOPWATCH NOTIFICATION
    // ========================================================================
    actual fun showStopwatchNotification(elapsedFormatted: String, lapCount: Int, isRunning: Boolean) {
        val summary = if (isRunning) {
            "Stopwatch: $elapsedFormatted"
        } else {
            "Stopwatch: $elapsedFormatted (Paused)"
        }
        val body = "Laps: $lapCount"
        val actions = if (isRunning) {
            listOf("stopwatch_lap", "Lap", "stopwatch_stop", "Stop")
        } else {
            listOf("stopwatch_resume", "Resume", "stopwatch_reset", "Reset")
        }

        sendOrUpdateNotification(
            idHolder = stopwatchNotifId,
            summary = summary,
            body = body,
            syncTag = "yieldzero-stopwatch",
            actions = actions
        )
    }

    actual fun cancelStopwatchNotification() {
        closeNotification(stopwatchNotifId)
    }

    // ========================================================================
    // 2. COUNTDOWN TIMER NOTIFICATION
    // ========================================================================
    actual fun showTimerNotification(title: String, remainingFormatted: String, isRunning: Boolean) {
        val isOvertime = remainingFormatted.startsWith("-") || TimerEngine.isCountdownOvertime
        val summary = if (isRunning) {
            if (isOvertime) "Countdown Overtime: $remainingFormatted" else "Countdown: $remainingFormatted"
        } else {
            if (isOvertime) "Countdown Overtime: $remainingFormatted (Paused)" else "Countdown: $remainingFormatted (Paused)"
        }
        val body = if (title.isNotBlank() && !title.equals("Countdown", ignoreCase = true)) {
            if (isRunning) {
                if (isOvertime) "$title • Overtime: $remainingFormatted" else "$title • Remaining: $remainingFormatted"
            } else {
                if (isOvertime) "$title • Overtime Paused" else "$title • Paused"
            }
        } else {
            if (isRunning) {
                if (isOvertime) "Overtime" else "Running"
            } else {
                if (isOvertime) "Overtime Paused" else "Paused"
            }
        }
        val actions = if (isRunning) {
            listOf("timer_pause", "Pause", "timer_cancel", "Cancel")
        } else {
            listOf("timer_resume", "Resume", "timer_cancel", "Cancel")
        }

        sendOrUpdateNotification(
            idHolder = countdownNotifId,
            summary = summary,
            body = body,
            syncTag = "yieldzero-countdown",
            actions = actions
        )
    }

    actual fun cancelTimerNotification() {
        closeNotification(countdownNotifId)
    }

    // ========================================================================
    // 3. POMODORO NOTIFICATION
    // ========================================================================
    actual fun showPomodoroNotification(phaseTitle: String, remainingFormatted: String, isRunning: Boolean) {
        val isComplete = remainingFormatted == "00:00" || remainingFormatted == "0:00"
        val isBreak = phaseTitle.contains("Break", ignoreCase = true)
        val phaseDisplay = when {
            phaseTitle.equals("Focus", ignoreCase = true) || phaseTitle.equals("Work", ignoreCase = true) -> "Focus"
            isBreak -> "Break"
            else -> phaseTitle
        }

        val summary: String
        val body: String
        val actions: List<String>

        when {
            isComplete -> {
                if (isBreak) {
                    summary = "Pomodoro: Break Complete"
                    body = "Ready for focus session"
                    actions = listOf("pomodoro_start_work", "Start Focus", "pomodoro_stop", "Stop")
                } else {
                    summary = "Pomodoro: Focus Complete"
                    body = "Time for a break"
                    actions = listOf("pomodoro_start_break", "Start Break", "pomodoro_stop", "Stop")
                }
            }
            isRunning -> {
                summary = "Pomodoro: $remainingFormatted ($phaseDisplay)"
                body = "$phaseDisplay in progress"
                actions = listOf("pomodoro_pause", "Pause", "pomodoro_stop", "Stop")
            }
            else -> {
                summary = "Pomodoro: $remainingFormatted ($phaseDisplay) (Paused)"
                body = "$phaseDisplay paused"
                actions = listOf("pomodoro_resume", "Resume", "pomodoro_stop", "Stop")
            }
        }

        sendOrUpdateNotification(
            idHolder = pomodoroNotifId,
            summary = summary,
            body = body,
            syncTag = "yieldzero-pomodoro",
            actions = actions
        )
    }

    actual fun cancelPomodoroNotification() {
        closeNotification(pomodoroNotifId)
    }

    // ========================================================================
    // CANCEL ALL
    // ========================================================================
    actual fun cancelAll() {
        closeNotification(stopwatchNotifId)
        closeNotification(countdownNotifId)
        closeNotification(pomodoroNotifId)
    }

    // ========================================================================
    // TASK DEADLINE NOTIFICATIONS
    // ========================================================================
    actual fun scheduleDeadlineNotification(
        taskId: Long,
        title: String,
        deadlineTimeStr: String,
        deadlineTimestampMs: Long
    ) {
        cancelDeadlineNotification(taskId)
        val delayMs = max(0L, deadlineTimestampMs - System.currentTimeMillis())
        val future = scheduler.schedule({
            sendOneTimeNotification(
                summary = "Task Deadline: $title",
                body = "Due $deadlineTimeStr"
            )
            scheduledDeadlines.remove(taskId)
        }, delayMs, TimeUnit.MILLISECONDS)
        scheduledDeadlines[taskId] = future
    }

    actual fun cancelDeadlineNotification(taskId: Long) {
        scheduledDeadlines.remove(taskId)?.cancel(false)
    }

    // ========================================================================
    // D-BUS IN-PLACE NOTIFICATION DISPATCH
    // ========================================================================
    private fun sendOrUpdateNotification(
        idHolder: AtomicInteger,
        summary: String,
        body: String,
        syncTag: String,
        actions: List<String>
    ) {
        executor.execute {
            try {
                val currentId = idHolder.get()
                val actionsGdbusString = "[" + actions.joinToString(", ") { "'${it.replace("'", "\\'")}'" } + "]"
                val hintsGdbusString = "{'synchronous': <'$syncTag'>, 'resident': <true>}"

                // Primary mechanism: direct non-blocking D-Bus call via gdbus
                val cmd = listOf(
                    "gdbus", "call",
                    "--session",
                    "--dest", "org.freedesktop.Notifications",
                    "--object-path", "/org/freedesktop/Notifications",
                    "--method", "org.freedesktop.Notifications.Notify",
                    "YieldZero",
                    currentId.toString(),
                    "alarm-symbolic",
                    summary,
                    body,
                    actionsGdbusString,
                    hintsGdbusString,
                    "0"
                )

                val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().readText()
                process.waitFor(3, TimeUnit.SECONDS)

                val match = Regex("""\(uint32\s+(\d+),?\)""").find(output)
                val newId = match?.groupValues?.get(1)?.toIntOrNull()
                if (newId != null && newId > 0) {
                    idHolder.set(newId)
                } else if (process.exitValue() != 0) {
                    // Fallback to notify-send if gdbus encountered an error
                    fallbackNotifySend(idHolder, summary, body, syncTag, actions)
                }
            } catch (_: Exception) {
                fallbackNotifySend(idHolder, summary, body, syncTag, actions)
            }
        }
    }

    private fun fallbackNotifySend(
        idHolder: AtomicInteger,
        summary: String,
        body: String,
        syncTag: String,
        actions: List<String>
    ) {
        try {
            val currentId = idHolder.get()
            val cmd = mutableListOf(
                "notify-send",
                "-p",
                "-a", "YieldZero",
                "-h", "string:synchronous:$syncTag",
                "-i", "alarm-symbolic"
            )
            if (currentId > 0) {
                cmd.add("-r")
                cmd.add(currentId.toString())
            }
            for (i in 0 until actions.size step 2) {
                if (i + 1 < actions.size) {
                    cmd.add("-A")
                    cmd.add("${actions[i]}=${actions[i + 1]}")
                }
            }
            cmd.add(summary)
            cmd.add(body)

            val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val firstLine = reader.readLine()?.trim()
            val newId = firstLine?.toIntOrNull()
            if (newId != null && newId > 0) {
                idHolder.set(newId)
            }
        } catch (_: Exception) {}
    }

    private fun sendOneTimeNotification(summary: String, body: String) {
        executor.execute {
            try {
                val hints = "{'urgency': <byte 2>}"
                val cmd = listOf(
                    "gdbus", "call",
                    "--session",
                    "--dest", "org.freedesktop.Notifications",
                    "--object-path", "/org/freedesktop/Notifications",
                    "--method", "org.freedesktop.Notifications.Notify",
                    "YieldZero",
                    "0",
                    "appointment-soon",
                    summary,
                    body,
                    "[]",
                    hints,
                    "0"
                )
                val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
                process.waitFor(3, TimeUnit.SECONDS)
                if (process.exitValue() != 0) {
                    fallbackOneTimeNotifySend(summary, body)
                }
            } catch (_: Exception) {
                fallbackOneTimeNotifySend(summary, body)
            }
        }
    }

    private fun fallbackOneTimeNotifySend(summary: String, body: String) {
        try {
            ProcessBuilder(
                "notify-send",
                "-a", "YieldZero",
                "-u", "critical",
                "-i", "appointment-soon",
                summary,
                body
            ).start().waitFor(3, TimeUnit.SECONDS)
        } catch (_: Exception) {}
    }

    private fun closeNotification(idHolder: AtomicInteger) {
        val currentId = idHolder.getAndSet(0)
        if (currentId > 0) {
            executor.execute {
                try {
                    ProcessBuilder(
                        "gdbus", "call",
                        "--session",
                        "--dest", "org.freedesktop.Notifications",
                        "--object-path", "/org/freedesktop/Notifications",
                        "--method", "org.freedesktop.Notifications.CloseNotification",
                        currentId.toString()
                    ).redirectErrorStream(true).start().waitFor(2, TimeUnit.SECONDS)
                } catch (_: Exception) {}
            }
        }
    }

    internal fun onNotificationClosed(closedId: Int) {
        if (stopwatchNotifId.get() == closedId) {
            stopwatchNotifId.compareAndSet(closedId, 0)
        }
        if (countdownNotifId.get() == closedId) {
            countdownNotifId.compareAndSet(closedId, 0)
        }
        if (pomodoroNotifId.get() == closedId) {
            pomodoroNotifId.compareAndSet(closedId, 0)
        }
    }

    // ========================================================================
    // D-BUS SIGNAL MONITORING FOR USER ACTIONS & NOTIFICATION CLOSURES
    // ========================================================================
    private fun startDbusActionMonitor() {
        Thread({
            var startedWithDbusMonitor = false
            try {
                val dbusMonProcess = ProcessBuilder(
                    "dbus-monitor",
                    "--session",
                    "type='signal',interface='org.freedesktop.Notifications',member='ActionInvoked'",
                    "type='signal',interface='org.freedesktop.Notifications',member='NotificationClosed'"
                ).redirectErrorStream(true).start()
                startedWithDbusMonitor = true
                readMonitorStream(dbusMonProcess.inputStream)
            } catch (_: Exception) {
                startedWithDbusMonitor = false
            }

            if (!startedWithDbusMonitor) {
                try {
                    val gdbusMonProcess = ProcessBuilder(
                        "gdbus", "monitor",
                        "--session",
                        "--dest", "org.freedesktop.Notifications"
                    ).redirectErrorStream(true).start()
                    readMonitorStream(gdbusMonProcess.inputStream)
                } catch (_: Exception) {}
            }
        }, "YieldZero-DbusActionMonitor").apply {
            isDaemon = true
            start()
        }
    }

    internal fun readMonitorStream(inputStream: java.io.InputStream) {
        val reader = BufferedReader(InputStreamReader(inputStream))
        var pendingSignal: String? = null // "ActionInvoked" or "NotificationClosed"
        var line: String?

        while (reader.readLine().also { line = it } != null) {
            val l = line?.trim() ?: continue

            // 1. Check for ActionInvoked
            if (l.contains("ActionInvoked") && !l.contains("string \"")) {
                // Check if single-line gdbus output: ... ActionInvoked (uint32 ..., 'action_key')
                val q1 = l.indexOf('\'').let { if (it >= 0) it else l.indexOf('"') }
                val q2 = l.lastIndexOf('\'').let { if (it > q1) it else l.lastIndexOf('"') }
                if (q1 != -1 && q2 > q1) {
                    val actionKey = l.substring(q1 + 1, q2)
                    dispatchAction(actionKey)
                    pendingSignal = null
                } else {
                    pendingSignal = "ActionInvoked"
                }
            } else if (l.contains("NotificationClosed") && !l.contains("uint32")) {
                val match = Regex("""NotificationClosed\s*\(uint32\s+(\d+)""").find(l)
                val closedId = match?.groupValues?.get(1)?.toIntOrNull()
                if (closedId != null && closedId > 0) {
                    onNotificationClosed(closedId)
                    pendingSignal = null
                } else {
                    pendingSignal = "NotificationClosed"
                }
            } else if (pendingSignal == "ActionInvoked") {
                if (l.startsWith("string \"") && l.endsWith("\"")) {
                    val actionKey = l.substring(8, l.length - 1)
                    dispatchAction(actionKey)
                    pendingSignal = null
                } else if (!l.startsWith("uint32")) {
                    pendingSignal = null
                }
            } else if (pendingSignal == "NotificationClosed") {
                if (l.startsWith("uint32")) {
                    val closedId = l.substringAfter("uint32").trim().toIntOrNull()
                    if (closedId != null && closedId > 0) {
                        onNotificationClosed(closedId)
                    }
                    pendingSignal = null
                }
            }
        }
    }

    internal fun dispatchAction(actionKey: String) {
        when (actionKey) {
            "stopwatch_lap" -> TimerEngine.recordLap()
            "stopwatch_stop" -> TimerEngine.pauseStopwatch()
            "stopwatch_resume" -> TimerEngine.startStopwatch()
            "stopwatch_reset" -> TimerEngine.resetStopwatch()

            "timer_pause" -> TimerEngine.pauseCountdown()
            "timer_resume" -> TimerEngine.resumeCountdown()
            "timer_cancel" -> TimerEngine.resetCountdown()

            "pomodoro_pause" -> TimerEngine.pausePomodoro()
            "pomodoro_resume" -> TimerEngine.resumePomodoro()
            "pomodoro_stop" -> TimerEngine.stopPomodoro()
            "pomodoro_start_break" -> TimerEngine.startPomodoroBreak()
            "pomodoro_start_work" -> TimerEngine.startPomodoroWork()
        }
    }
}
