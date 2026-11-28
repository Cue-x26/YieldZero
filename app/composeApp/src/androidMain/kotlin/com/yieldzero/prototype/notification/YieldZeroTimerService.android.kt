package com.yieldzero.prototype.notification

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.yieldzero.design.preview.R
import com.yieldzero.prototype.timing.TimerEngine

/**
 * Ongoing Foreground Timer Service & Action Handler for YieldZero on Android.
 *
 * Guarantees continuous background timing and ambient audio playback across navigation,
 * backgrounding, and Activity destruction. Handles direct foreground-service action
 * PendingIntents (start/resume) and broadcast action PendingIntents (pause/lap/stop/reset/cancel),
 * and coordinates 3 simultaneous independent notifications (Stopwatch 1001, Countdown 1002,
 * Pomodoro 1003) without mutual collisions or ForegroundServiceDidNotStartInTimeException.
 */
class YieldZeroTimerService : Service() {

    override fun onCreate() {
        super.onCreate()
        NotificationContextHolder.init(applicationContext)
        activeServiceInstance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationContextHolder.init(applicationContext)
        activeServiceInstance = this

        val restored = TimerStateSnapshotStore.restoreIfNeeded(applicationContext)

        if (intent == null) {
            // Sticky restart after OS process kill: rebuild notifications & promote foreground if running
            if (restored) {
                TimerEngine.notificationService.syncNotificationsFromEngine(applicationContext)
            }
            val fgId = NotificationHub.activeForegroundId ?: findRunningTimerId()
            val fgNotif = fgId?.let { NotificationHub.getNotificationForId(it) }
            if (fgId != null && fgNotif != null) {
                promoteServiceForeground(fgId, fgNotif, forcePromote = true)
                return START_STICKY
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val action = intent.action

        if (action == ACTION_START_FOREGROUND) {
            val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, PlatformNotificationService.NOTIF_ID_STOPWATCH)
            val forcePromote = intent.getBooleanExtra(EXTRA_FORCE_PROMOTE, false)
            val notification: Notification? = NotificationHub.getNotificationForId(notifId) ?: run {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_NOTIFICATION, Notification::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_NOTIFICATION)
                }
            }

            if (notification != null) {
                val currentFgId = NotificationHub.activeForegroundId
                if (currentFgId == null || currentFgId == notifId || forcePromote) {
                    promoteServiceForeground(notifId, notification, forcePromote = true)
                } else {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.notify(notifId, notification)
                }
            } else {
                ensureForegroundContractFallback()
            }
            return START_STICKY
        }

        if (action == ACTION_STOP_FOREGROUND) {
            val anyRunning = TimerEngine.isStopwatchRunning ||
                TimerEngine.isCountdownRunning ||
                TimerEngine.isPomodoroRunning
            if (!anyRunning) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_DETACH)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(false)
                }
                NotificationHub.activeForegroundId = null
                stopSelf()
                return START_NOT_STICKY
            }
            // Another timer is still running; ensure foreground slot stays held by a running timer
            val activeId = NotificationHub.activeForegroundId ?: findRunningTimerId()
            val activeNotif = activeId?.let { NotificationHub.getNotificationForId(it) }
            if (activeId != null && activeNotif != null) {
                promoteServiceForeground(activeId, activeNotif, forcePromote = true)
            }
            return START_STICKY
        }

        // Foreground action PendingIntent (Resume / Start Break / Start Focus)
        handleTimerAction(action)
        val activeId = NotificationHub.activeForegroundId ?: findRunningTimerId()
        val activeNotif = activeId?.let { NotificationHub.getNotificationForId(it) }
        if (activeId != null && activeNotif != null) {
            promoteServiceForeground(activeId, activeNotif, forcePromote = false)
            return START_STICKY
        }

        // Safety fallback: if launched via startForegroundService, satisfy contract cleanly
        ensureForegroundContractFallback()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (activeServiceInstance === this) {
            activeServiceInstance = null
        }
        super.onDestroy()
    }

    internal fun promoteServiceForeground(notifId: Int, notification: Notification, forcePromote: Boolean) {
        val currentFgId = NotificationHub.activeForegroundId
        if (currentFgId == null || currentFgId == notifId || forcePromote || !isInForeground) {
            NotificationHub.activeForegroundId = notifId
            isInForeground = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(notifId, notification)
            }
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(notifId, notification)
        }
    }

    private fun ensureForegroundContractFallback() {
        if (isInForeground) return
        PlatformNotificationService.initNotificationChannels(applicationContext)
        val fallback = NotificationCompat.Builder(applicationContext, TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS)
            .setSmallIcon(R.drawable.ic_notif_timer)
            .setContentTitle("YieldZero")
            .setContentText("Syncing timer state")
            .setSilent(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(FALLBACK_TEMP_NOTIF_ID, fallback, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(FALLBACK_TEMP_NOTIF_ID, fallback)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun findRunningTimerId(): Int? = when {
        TimerEngine.isStopwatchRunning -> PlatformNotificationService.NOTIF_ID_STOPWATCH
        TimerEngine.isCountdownRunning -> PlatformNotificationService.NOTIF_ID_TIMER
        TimerEngine.isPomodoroRunning -> PlatformNotificationService.NOTIF_ID_POMODORO
        else -> null
    }

    companion object {
        @Volatile
        private var activeServiceInstance: YieldZeroTimerService? = null

        @Volatile
        private var isInForeground: Boolean = false

        private const val FALLBACK_TEMP_NOTIF_ID = 1099

        const val ACTION_START_FOREGROUND = "com.yieldzero.action.START_FOREGROUND"
        const val ACTION_STOP_FOREGROUND = "com.yieldzero.action.STOP_FOREGROUND"
        const val EXTRA_NOTIFICATION_ID = "com.yieldzero.extra.NOTIFICATION_ID"
        const val EXTRA_NOTIFICATION = "com.yieldzero.extra.NOTIFICATION"
        const val EXTRA_FORCE_PROMOTE = "com.yieldzero.extra.FORCE_PROMOTE"

        const val ACTION_STOPWATCH_LAP = "com.yieldzero.action.STOPWATCH_LAP"
        const val ACTION_STOPWATCH_STOP = "com.yieldzero.action.STOPWATCH_STOP"
        const val ACTION_STOPWATCH_RESUME = "com.yieldzero.action.STOPWATCH_RESUME"
        const val ACTION_STOPWATCH_RESET = "com.yieldzero.action.STOPWATCH_RESET"

        const val ACTION_COUNTDOWN_PAUSE = "com.yieldzero.action.COUNTDOWN_PAUSE"
        const val ACTION_COUNTDOWN_RESUME = "com.yieldzero.action.COUNTDOWN_RESUME"
        const val ACTION_COUNTDOWN_CANCEL = "com.yieldzero.action.COUNTDOWN_CANCEL"

        const val ACTION_POMODORO_PAUSE = "com.yieldzero.action.POMODORO_PAUSE"
        const val ACTION_POMODORO_RESUME = "com.yieldzero.action.POMODORO_RESUME"
        const val ACTION_POMODORO_STOP = "com.yieldzero.action.POMODORO_STOP"
        const val ACTION_POMODORO_START_BREAK = "com.yieldzero.action.POMODORO_START_BREAK"
        const val ACTION_POMODORO_START_WORK = "com.yieldzero.action.POMODORO_START_WORK"

        fun handleTimerAction(action: String?) {
            when (action) {
                ACTION_STOPWATCH_LAP -> TimerEngine.recordLap()
                ACTION_STOPWATCH_STOP -> TimerEngine.pauseStopwatch()
                ACTION_STOPWATCH_RESUME -> {
                    TimerEngine.startStopwatch()
                    TimerEngine.notificationService.showStopwatchNotification(
                        TimerEngine.formatStopwatchTime(TimerEngine.getStopwatchElapsed()),
                        TimerEngine.stopwatchLaps.size,
                        true
                    )
                }
                ACTION_STOPWATCH_RESET -> TimerEngine.resetStopwatch()

                ACTION_COUNTDOWN_PAUSE -> TimerEngine.pauseCountdown()
                ACTION_COUNTDOWN_RESUME -> {
                    TimerEngine.resumeCountdown()
                    val displayTime = if (TimerEngine.isCountdownOvertime) {
                        TimerEngine.formatCountdownOvertime(TimerEngine.countdownOvertimeSeconds)
                    } else {
                        TimerEngine.formatTimerTime(TimerEngine.countdownRemainingSeconds)
                    }
                    TimerEngine.notificationService.showTimerNotification(
                        "Countdown",
                        displayTime,
                        true
                    )
                }
                ACTION_COUNTDOWN_CANCEL -> TimerEngine.resetCountdown()

                ACTION_POMODORO_PAUSE -> TimerEngine.pausePomodoro()
                ACTION_POMODORO_RESUME -> {
                    TimerEngine.resumePomodoro()
                    TimerEngine.notificationService.showPomodoroNotification(
                        TimerEngine.pomodoroPhaseType,
                        TimerEngine.formatTimerTime(TimerEngine.pomodoroSecondsRemaining),
                        true
                    )
                }
                ACTION_POMODORO_STOP -> TimerEngine.stopPomodoro()
                ACTION_POMODORO_START_BREAK -> {
                    TimerEngine.startPomodoroBreak()
                    TimerEngine.notificationService.showPomodoroNotification(
                        TimerEngine.pomodoroPhaseType,
                        TimerEngine.formatTimerTime(TimerEngine.pomodoroSecondsRemaining),
                        true
                    )
                }
                ACTION_POMODORO_START_WORK -> {
                    TimerEngine.startPomodoroWork()
                    TimerEngine.notificationService.showPomodoroNotification(
                        TimerEngine.pomodoroPhaseType,
                        TimerEngine.formatTimerTime(TimerEngine.pomodoroSecondsRemaining),
                        true
                    )
                }
            }
        }

        internal fun promoteIfRunningInService(
            notifId: Int,
            notification: Notification,
            forcePromote: Boolean
        ): Boolean {
            val svc = activeServiceInstance ?: return false
            svc.promoteServiceForeground(notifId, notification, forcePromote)
            return true
        }

        fun ensureForegroundService(
            context: Context,
            notifId: Int,
            notification: Notification,
            forcePromote: Boolean = false
        ) {
            try {
                val intent = Intent(context, YieldZeroTimerService::class.java).apply {
                    action = ACTION_START_FOREGROUND
                    putExtra(EXTRA_NOTIFICATION_ID, notifId)
                    putExtra(EXTRA_NOTIFICATION, notification)
                    putExtra(EXTRA_FORCE_PROMOTE, forcePromote)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun stopForegroundService(context: Context) {
            try {
                isInForeground = false
                val intent = Intent(context, YieldZeroTimerService::class.java).apply {
                    action = ACTION_STOP_FOREGROUND
                }
                context.startService(intent)
            } catch (_: Exception) {}
        }
    }
}

/**
 * Shared state hub coordinating multi-timer notification instances and active foreground identity.
 */
internal object NotificationHub {
    @Volatile
    var activeForegroundId: Int? = null

    @Volatile
    var lastStopwatchNotif: Notification? = null

    @Volatile
    var lastTimerNotif: Notification? = null

    @Volatile
    var lastPomodoroNotif: Notification? = null

    fun getNotificationForId(notifId: Int): Notification? = when (notifId) {
        PlatformNotificationService.NOTIF_ID_STOPWATCH -> lastStopwatchNotif
        PlatformNotificationService.NOTIF_ID_TIMER -> lastTimerNotif
        PlatformNotificationService.NOTIF_ID_POMODORO -> lastPomodoroNotif
        else -> null
    }

    fun setNotificationForId(notifId: Int, notification: Notification?) {
        when (notifId) {
            PlatformNotificationService.NOTIF_ID_STOPWATCH -> lastStopwatchNotif = notification
            PlatformNotificationService.NOTIF_ID_TIMER -> lastTimerNotif = notification
            PlatformNotificationService.NOTIF_ID_POMODORO -> lastPomodoroNotif = notification
        }
    }

    fun clearAll() {
        activeForegroundId = null
        lastStopwatchNotif = null
        lastTimerNotif = null
        lastPomodoroNotif = null
    }
}

/**
 * BroadcastReceiver for notification actions that pause, record a lap, reset, cancel, or stop.
 */
class YieldZeroTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val appCtx = context?.applicationContext ?: return
        NotificationContextHolder.init(appCtx)
        if (TimerStateSnapshotStore.restoreIfNeeded(appCtx)) {
            TimerEngine.notificationService.syncNotificationsFromEngine(appCtx)
        }
        YieldZeroTimerService.handleTimerAction(intent?.action)
    }
}
