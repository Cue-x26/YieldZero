package com.yieldzero.prototype.notification

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yieldzero.prototype.model.PomodoroPhase
import com.yieldzero.prototype.timing.TimerEngine
import kotlin.math.max

/**
 * Android Notification Service for YieldZero.
 *
 * Selects the notification rendering strategy strictly by runtime Android API level:
 * - API 36+ (Android 16+): [LiveUpdateTimerNotificationRenderer] with native `ProgressStyle`,
 *   promoted ongoing notification eligibility (`POST_PROMOTED_NOTIFICATIONS`,
 *   `setRequestPromotedOngoing`, `canPostPromotedNotifications()`), status-chip support,
 *   and native chronometers.
 * - Below API 36 (Android 8.0–15): [LegacyTimerNotificationRenderer] using `NotificationCompat`,
 *   native chronometers, clean progress, and Samsung One UI 7+ Live Notification / Now Bar
 *   compatible ongoing configurations.
 *
 * Both paths share identical [TimerEngine] state, independent notification IDs (1001/1002/1003),
 * shared [TimerNotificationIntentFactory] actions, and 1-second anti-spam throttling.
 */
actual class PlatformNotificationService actual constructor() {

    private val context: Context?
        get() = NotificationContextHolder.get()

    private val notificationManager: NotificationManager?
        get() = context?.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private val isApi36Plus: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

    private val renderer: TimerNotificationRenderer = if (isApi36Plus) {
        LiveUpdateTimerNotificationRenderer()
    } else {
        LegacyTimerNotificationRenderer()
    }

    private val tracker = NotificationUpdateTracker(isApi36Plus = isApi36Plus)

    init {
        context?.let { initNotificationChannels(it) }
    }

    private fun postOrUpdateNotification(
        ctx: Context,
        notifId: Int,
        notification: Notification,
        isRunning: Boolean
    ) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        NotificationHub.setNotificationForId(notifId, notification)

        if (isApi36Plus) {
            logPromotionDiagnostics(nm, notifId, notification, isRunning)
        }

        if (isRunning) {
            val currentFg = NotificationHub.activeForegroundId
            if (currentFg == null) {
                NotificationHub.activeForegroundId = notifId
                if (!YieldZeroTimerService.promoteIfRunningInService(notifId, notification, forcePromote = false)) {
                    YieldZeroTimerService.ensureForegroundService(ctx, notifId, notification)
                }
            } else if (currentFg == notifId) {
                nm.notify(notifId, notification)
            } else {
                // Another timer holds the foreground slot; post independently without collision.
                nm.notify(notifId, notification)
            }
        } else {
            if (NotificationHub.activeForegroundId == notifId) {
                handoffOrStopForeground(ctx, pausedOrCancelledId = notifId)
            }
            nm.notify(notifId, notification)
        }
    }

    private fun handoffOrStopForeground(ctx: Context, pausedOrCancelledId: Int) {
        val nextRunningId = when {
            TimerEngine.isStopwatchRunning && pausedOrCancelledId != NOTIF_ID_STOPWATCH -> NOTIF_ID_STOPWATCH
            TimerEngine.isCountdownRunning && pausedOrCancelledId != NOTIF_ID_TIMER -> NOTIF_ID_TIMER
            TimerEngine.isPomodoroRunning && pausedOrCancelledId != NOTIF_ID_POMODORO -> NOTIF_ID_POMODORO
            else -> null
        }
        if (nextRunningId != null) {
            val nextNotif = NotificationHub.getNotificationForId(nextRunningId)
            if (nextNotif != null) {
                NotificationHub.activeForegroundId = nextRunningId
                if (!YieldZeroTimerService.promoteIfRunningInService(nextRunningId, nextNotif, forcePromote = true)) {
                    YieldZeroTimerService.ensureForegroundService(ctx, nextRunningId, nextNotif, forcePromote = true)
                }
                return
            }
        }
        NotificationHub.activeForegroundId = null
        YieldZeroTimerService.stopForegroundService(ctx)
    }

    private fun logPromotionDiagnostics(
        nm: NotificationManager,
        notifId: Int,
        notification: Notification,
        isRunning: Boolean
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return
        val canPostPromoted = try {
            nm.canPostPromotedNotifications()
        } catch (_: Throwable) {
            false
        }
        val hasPromotableChars = try {
            NotificationCompat.hasPromotableCharacteristics(notification)
        } catch (_: Throwable) {
            false
        }
        Log.d(
            TAG,
            "notifId=$notifId api=${Build.VERSION.SDK_INT} running=$isRunning " +
                "canPostPromoted=$canPostPromoted hasPromotableChars=$hasPromotableChars"
        )
    }

    private fun cancelNotification(notifId: Int) {
        val ctx = context ?: return
        val nm = notificationManager ?: return

        NotificationHub.setNotificationForId(notifId, null)
        when (notifId) {
            NOTIF_ID_STOPWATCH -> tracker.resetStopwatch()
            NOTIF_ID_TIMER -> tracker.resetCountdown()
            NOTIF_ID_POMODORO -> tracker.resetPomodoro()
        }

        if (NotificationHub.activeForegroundId == notifId) {
            handoffOrStopForeground(ctx, pausedOrCancelledId = notifId)
        }

        nm.cancel(notifId)
        TimerStateSnapshotStore.saveFromEngine(ctx)
    }

    actual fun showStopwatchNotification(elapsedFormatted: String, lapCount: Int, isRunning: Boolean) {
        val ctx = context ?: return
        initNotificationChannels(ctx)

        val nowMs = System.currentTimeMillis()
        val currentElapsed = TimerEngine.getStopwatchElapsed()
        val startTimeMs = if (isRunning && TimerEngine.stopwatchStartEpochMs > 0L) {
            TimerEngine.stopwatchStartEpochMs - TimerEngine.stopwatchAccumulatedMs
        } else {
            nowMs - currentElapsed
        }
        val latestLapFormatted = TimerEngine.stopwatchLaps.firstOrNull()?.let {
            TimerEngine.formatStopwatchTime(it.splitDurationMs)
        }

        val state = StopwatchNotificationState(
            elapsedMs = currentElapsed,
            elapsedFormatted = elapsedFormatted,
            startEpochMs = startTimeMs,
            lapCount = lapCount,
            latestLapFormatted = latestLapFormatted,
            isRunning = isRunning
        )

        if (!tracker.shouldPostStopwatch(state)) return

        val notification = renderer.buildStopwatchNotification(ctx, state)
        postOrUpdateNotification(ctx, NOTIF_ID_STOPWATCH, notification, isRunning)
        TimerStateSnapshotStore.saveFromEngine(ctx)
    }

    actual fun showTimerNotification(title: String, remainingFormatted: String, isRunning: Boolean) {
        val ctx = context ?: return
        initNotificationChannels(ctx)

        val nowMs = System.currentTimeMillis()
        val totalDurationSec = TimerEngine.countdownDurationSeconds.coerceAtLeast(1L)
        val totalMs = totalDurationSec * 1000L
        val isOvertime = remainingFormatted.startsWith("-") || TimerEngine.isCountdownOvertime

        val targetEndMs = when {
            isRunning && TimerEngine.countdownTargetEndTimeMs > 0L -> TimerEngine.countdownTargetEndTimeMs
            isOvertime -> nowMs - (TimerEngine.countdownOvertimeSeconds * 1000L)
            else -> nowMs + max(0L, TimerEngine.countdownRemainingMsWhenPaused)
        }

        val remainingMs = if (isOvertime) {
            0L
        } else if (isRunning) {
            max(0L, targetEndMs - nowMs)
        } else {
            max(0L, TimerEngine.countdownRemainingMsWhenPaused)
        }

        val progressPermille = if (isOvertime) {
            0
        } else {
            TimerEngine.calculateProgressPermille(totalMs - remainingMs, totalMs)
        }

        val state = CountdownNotificationState(
            title = title,
            totalDurationSeconds = totalDurationSec,
            remainingSeconds = TimerEngine.countdownRemainingSeconds,
            remainingFormatted = remainingFormatted,
            targetEndMs = targetEndMs,
            isOvertime = isOvertime,
            overtimeSeconds = TimerEngine.countdownOvertimeSeconds,
            progressPermille = progressPermille,
            isRunning = isRunning
        )

        if (!tracker.shouldPostCountdown(state, nowMs)) return

        val notification = renderer.buildCountdownNotification(ctx, state)
        postOrUpdateNotification(ctx, NOTIF_ID_TIMER, notification, isRunning)
        TimerStateSnapshotStore.saveFromEngine(ctx)
    }

    actual fun showPomodoroNotification(phaseTitle: String, remainingFormatted: String, isRunning: Boolean) {
        val ctx = context ?: return
        initNotificationChannels(ctx)

        val nowMs = System.currentTimeMillis()
        val phase = TimerEngine.pomodoroPhase
        val isComplete = remainingFormatted == "00:00" ||
            phase == PomodoroPhase.WORK_COMPLETE_WAITING_BREAK ||
            phase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK

        val totalSec = TimerEngine.pomodoroTargetSeconds.coerceAtLeast(1L)
        val totalMs = totalSec * 1000L

        val targetEndMs = if (isRunning && TimerEngine.pomodoroTargetEndTimeMs > 0L) {
            TimerEngine.pomodoroTargetEndTimeMs
        } else {
            nowMs + max(0L, TimerEngine.pomodoroRemainingMsWhenPaused)
        }

        val remainingMs = when {
            isComplete -> 0L
            isRunning -> max(0L, targetEndMs - nowMs)
            else -> max(0L, TimerEngine.pomodoroRemainingMsWhenPaused)
        }

        val progressPermille = if (isComplete) {
            1000
        } else {
            TimerEngine.calculateProgressPermille(totalMs - remainingMs, totalMs)
        }

        val state = PomodoroNotificationState(
            phase = phase,
            phaseType = phaseTitle,
            totalDurationSeconds = totalSec,
            secondsRemaining = TimerEngine.pomodoroSecondsRemaining,
            remainingFormatted = remainingFormatted,
            targetEndMs = targetEndMs,
            progressPermille = progressPermille,
            isRunning = isRunning,
            isCompleteWaiting = isComplete
        )

        if (!tracker.shouldPostPomodoro(state, nowMs)) return

        val notification = renderer.buildPomodoroNotification(ctx, state)
        postOrUpdateNotification(ctx, NOTIF_ID_POMODORO, notification, isRunning)
        TimerStateSnapshotStore.saveFromEngine(ctx)
    }

    actual fun cancelStopwatchNotification() {
        cancelNotification(NOTIF_ID_STOPWATCH)
    }

    actual fun cancelTimerNotification() {
        cancelNotification(NOTIF_ID_TIMER)
    }

    actual fun cancelPomodoroNotification() {
        cancelNotification(NOTIF_ID_POMODORO)
    }

    actual fun cancelAll() {
        val ctx = context ?: return
        val nm = notificationManager ?: return

        NotificationHub.clearAll()
        tracker.resetAll()

        nm.cancel(NOTIF_ID_STOPWATCH)
        nm.cancel(NOTIF_ID_TIMER)
        nm.cancel(NOTIF_ID_POMODORO)

        YieldZeroTimerService.stopForegroundService(ctx)
        TimerStateSnapshotStore.clearAll(ctx)
    }

    /**
     * Reconciles and posts notifications for any active/paused timers restored
     * across process recreation or service restart. Never starts notifications for idle timers.
     */
    fun syncNotificationsFromEngine(ctx: Context) {
        NotificationContextHolder.init(ctx)
        initNotificationChannels(ctx)

        if (TimerEngine.isStopwatchRunning ||
            TimerEngine.stopwatchAccumulatedMs > 0L ||
            TimerEngine.stopwatchLaps.isNotEmpty()
        ) {
            val elapsed = TimerEngine.getStopwatchElapsed()
            showStopwatchNotification(
                TimerEngine.formatStopwatchTime(elapsed),
                TimerEngine.stopwatchLaps.size,
                TimerEngine.isStopwatchRunning
            )
        }

        if (!TimerEngine.isCountdownIdle()) {
            val display = if (TimerEngine.isCountdownOvertime) {
                TimerEngine.formatCountdownOvertime(TimerEngine.countdownOvertimeSeconds)
            } else {
                TimerEngine.formatTimerTime(TimerEngine.countdownRemainingSeconds)
            }
            showTimerNotification("Countdown", display, TimerEngine.isCountdownRunning)
        }

        val pomoActive = TimerEngine.isPomodoroSessionActiveOrPaused() ||
            TimerEngine.pomodoroPhase == PomodoroPhase.WORK_COMPLETE_WAITING_BREAK ||
            TimerEngine.pomodoroPhase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK
        if (pomoActive) {
            val display = if (TimerEngine.pomodoroPhase == PomodoroPhase.WORK_COMPLETE_WAITING_BREAK ||
                TimerEngine.pomodoroPhase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK
            ) {
                "00:00"
            } else {
                TimerEngine.formatTimerTime(TimerEngine.pomodoroSecondsRemaining)
            }
            showPomodoroNotification(TimerEngine.pomodoroPhaseType, display, TimerEngine.isPomodoroRunning)
        }
    }

    actual fun scheduleDeadlineNotification(
        taskId: Long,
        title: String,
        deadlineTimeStr: String,
        deadlineTimestampMs: Long
    ) {
        val ctx = context ?: return
        val alarmManager = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        initNotificationChannels(ctx)

        val intent = Intent(ctx, DeadlineAlarmReceiver::class.java).apply {
            putExtra(DeadlineAlarmReceiver.EXTRA_TASK_ID, taskId)
            putExtra(DeadlineAlarmReceiver.EXTRA_TASK_TITLE, title)
            putExtra(DeadlineAlarmReceiver.EXTRA_TASK_DEADLINE, deadlineTimeStr)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            ctx,
            (NOTIF_ID_DEADLINE_BASE + taskId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadlineTimestampMs, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadlineTimestampMs, pendingIntent)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, deadlineTimestampMs, pendingIntent)
            }
        } catch (_: Exception) {}
    }

    actual fun cancelDeadlineNotification(taskId: Long) {
        val ctx = context ?: return
        val alarmManager = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val nm = notificationManager ?: return

        val intent = Intent(ctx, DeadlineAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            ctx,
            (NOTIF_ID_DEADLINE_BASE + taskId).toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
        nm.cancel((NOTIF_ID_DEADLINE_BASE + (taskId % 100000L)).toInt())
    }

    companion object {
        private const val TAG = "YieldZeroNotif"

        const val CHANNEL_ID_TIMERS = TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS
        const val CHANNEL_ID_DEADLINES = TimerNotificationConstants.CHANNEL_ID_DEADLINES

        const val NOTIF_ID_STOPWATCH = TimerNotificationConstants.NOTIF_ID_STOPWATCH
        const val NOTIF_ID_TIMER = TimerNotificationConstants.NOTIF_ID_TIMER
        const val NOTIF_ID_POMODORO = TimerNotificationConstants.NOTIF_ID_POMODORO
        const val NOTIF_ID_DEADLINE_BASE = TimerNotificationConstants.NOTIF_ID_DEADLINE_BASE

        fun initNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return

                // Cleanly retire legacy IMPORTANCE_LOW channel on upgrade so Live Updates
                // & status chips receive the silent IMPORTANCE_DEFAULT channel.
                if (nm.getNotificationChannel(TimerNotificationConstants.LEGACY_CHANNEL_ID_TIMERS) != null) {
                    try {
                        nm.deleteNotificationChannel(TimerNotificationConstants.LEGACY_CHANNEL_ID_TIMERS)
                    } catch (_: Exception) {}
                }

                // 1. Live Timers & Stopwatch Channel (Silent IMPORTANCE_DEFAULT: eligible for
                //    Android 16 promoted Live Updates, status bar chips, and Samsung Now Bar
                //    without sound or vibration spam).
                val timersChannel = NotificationChannel(
                    TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS,
                    "Active Timers & Stopwatch",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Ongoing notifications for active countdown timer, pomodoro, and stopwatch"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(timersChannel)

                // 2. Task Deadlines & Reminders Channel (High importance = heads-up sound & vibration)
                val deadlinesChannel = NotificationChannel(
                    CHANNEL_ID_DEADLINES,
                    "Task Deadlines & Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Urgent notifications for scheduled task deadlines and reminders"
                    setShowBadge(true)
                    enableVibration(true)
                }
                nm.createNotificationChannel(deadlinesChannel)
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun canPostPromotedNotifications(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
            return try {
                NotificationManagerCompat.from(context).canPostPromotedNotifications()
            } catch (_: Throwable) {
                false
            }
        }

        fun openPromotedNotificationSettings(context: Context) {
            val targetIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            }
            try {
                targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(targetIntent)
            } catch (_: Exception) {
                try {
                    val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallback)
                } catch (_: Exception) {}
            }
        }
    }
}
