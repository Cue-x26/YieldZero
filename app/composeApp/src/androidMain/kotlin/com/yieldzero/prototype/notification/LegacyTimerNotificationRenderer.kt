package com.yieldzero.prototype.notification

import android.app.Notification
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.yieldzero.design.preview.R
import com.yieldzero.prototype.model.PomodoroPhase

/**
 * Backward-compatible notification renderer for Android versions below API 36 (Android 8.0–15).
 *
 * Uses `NotificationCompat.DecoratedCustomViewStyle` with lightweight XML `RemoteViews`
 * layouts (`notif_timer_collapsed` <= 48dp, `notif_timer_expanded` <= 252dp) to reconstruct
 * Samsung Clock's visual hierarchy: left rounded squircle badge, prominent tabular
 * native `<Chronometer>` / frozen readout, concise context subtitle, and clean action buttons.
 *
 * Also sets standard `NotificationCompat` metadata (`contentTitle`, `contentText`, `when`,
 * `usesChronometer`, `chronometerCountDown`) with `setShowWhen(false)` so Accessibility,
 * AOD/lockscreen fallbacks, and Samsung One UI devices recognize the live timer cleanly
 * without duplicating the header timestamp.
 */
internal class LegacyTimerNotificationRenderer : TimerNotificationRenderer {

    override fun buildStopwatchNotification(
        context: Context,
        state: StopwatchNotificationState
    ): Notification {
        val openPendingIntent = TimerNotificationIntentFactory.openAppPendingIntent(
            context, "timer://stopwatch/open", 100
        )

        val subtitleText = when {
            state.isRunning && state.lapCount > 0 ->
                "Lap ${state.lapCount}${state.latestLapFormatted?.let { " / $it" } ?: ""}"
            state.isRunning -> "No laps completed"
            state.lapCount > 0 ->
                "Paused · Lap ${state.lapCount}${state.latestLapFormatted?.let { " ($it)" } ?: ""}"
            else -> "No laps completed"
        }

        val nowEpochMs = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val baseElapsed = nowElapsedMs - (nowEpochMs - state.startEpochMs).coerceAtLeast(0L)

        val collapsedView = buildRemoteView(
            context = context,
            layoutRes = R.layout.notif_timer_collapsed,
            isExpanded = false,
            badgeBgRes = R.drawable.bg_notif_squircle_blue,
            badgeIconRes = R.drawable.ic_notif_stopwatch,
            useChronometer = state.isRunning,
            isCountDown = false,
            chronometerBaseElapsed = baseElapsed,
            staticTimeText = state.elapsedFormatted,
            subtitleText = subtitleText,
            isOvertime = false,
            progressPermille = null,
            isBreakProgress = false
        )
        val expandedView = buildRemoteView(
            context = context,
            layoutRes = R.layout.notif_timer_expanded,
            isExpanded = true,
            badgeBgRes = R.drawable.bg_notif_squircle_blue,
            badgeIconRes = R.drawable.ic_notif_stopwatch,
            useChronometer = state.isRunning,
            isCountDown = false,
            chronometerBaseElapsed = baseElapsed,
            staticTimeText = state.elapsedFormatted,
            subtitleText = subtitleText,
            isOvertime = false,
            progressPermille = null,
            isBreakProgress = false
        )

        val builder = NotificationCompat.Builder(context, TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS)
            .setSmallIcon(R.drawable.ic_notif_stopwatch)
            .setColor(TimerNotificationConstants.ACCENT_BLUE)
            .setSubText("Stopwatch")
            .setContentTitle(if (state.isRunning) "Stopwatch" else state.elapsedFormatted)
            .setContentText(subtitleText)
            .setContentIntent(openPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isRunning)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedView)
            .setCustomBigContentView(expandedView)

        if (state.isRunning) {
            builder.setUsesChronometer(true)
                .setChronometerCountDown(false)
                .setWhen(state.startEpochMs)
                .addAction(
                    R.drawable.ic_action_lap,
                    "Lap",
                    TimerNotificationIntentFactory.broadcastActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_STOPWATCH_LAP, "timer://stopwatch/lap", 101
                    )
                )
                .addAction(
                    R.drawable.ic_action_stop,
                    "Stop",
                    TimerNotificationIntentFactory.broadcastActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_STOPWATCH_STOP, "timer://stopwatch/stop", 102
                    )
                )
        } else {
            builder.setUsesChronometer(false)
                .addAction(
                    R.drawable.ic_action_reset,
                    "Cancel",
                    TimerNotificationIntentFactory.broadcastActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_STOPWATCH_RESET, "timer://stopwatch/reset", 103
                    )
                )
                .addAction(
                    R.drawable.ic_action_play,
                    "Resume",
                    TimerNotificationIntentFactory.foregroundServiceActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_STOPWATCH_RESUME, "timer://stopwatch/resume", 104
                    )
                )
        }

        return builder.build()
    }

    override fun buildCountdownNotification(
        context: Context,
        state: CountdownNotificationState
    ): Notification {
        val openPendingIntent = TimerNotificationIntentFactory.openAppPendingIntent(
            context, "timer://countdown/open", 200
        )
        val displayTitle = state.title.takeIf { it.isNotBlank() } ?: "Countdown"
        val durationClock = formatClockDuration(state.totalDurationSeconds)

        val subtitleText = when {
            state.isRunning && state.isOvertime -> "Overtime / $durationClock"
            state.isRunning -> {
                val endClock = formatEndClockTime(context, state.targetEndMs)
                if (endClock.isNotBlank()) "$displayTitle / $endClock" else "$displayTitle / $durationClock"
            }
            state.isOvertime -> "Overtime · Paused"
            else -> "Paused / $durationClock"
        }

        val badgeBgRes = if (state.isOvertime) {
            R.drawable.bg_notif_squircle_danger
        } else {
            R.drawable.bg_notif_squircle_blue
        }
        val accentColor = if (state.isOvertime) {
            TimerNotificationConstants.OVERTIME_DANGER
        } else {
            TimerNotificationConstants.ACCENT_BLUE
        }

        val nowEpochMs = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val baseElapsed = nowElapsedMs + (state.targetEndMs - nowEpochMs)

        // Match Samsung Clock reference (livenotificationtimer.jpg): clean readout without
        // progress bar clutter, and never emit a fake completed bar during negative overtime.
        val collapsedView = buildRemoteView(
            context = context,
            layoutRes = R.layout.notif_timer_collapsed,
            isExpanded = false,
            badgeBgRes = badgeBgRes,
            badgeIconRes = R.drawable.ic_notif_timer,
            useChronometer = state.isRunning,
            isCountDown = true,
            chronometerBaseElapsed = baseElapsed,
            staticTimeText = state.remainingFormatted,
            subtitleText = subtitleText,
            isOvertime = state.isOvertime,
            progressPermille = null,
            isBreakProgress = false
        )
        val expandedView = buildRemoteView(
            context = context,
            layoutRes = R.layout.notif_timer_expanded,
            isExpanded = true,
            badgeBgRes = badgeBgRes,
            badgeIconRes = R.drawable.ic_notif_timer,
            useChronometer = state.isRunning,
            isCountDown = true,
            chronometerBaseElapsed = baseElapsed,
            staticTimeText = state.remainingFormatted,
            subtitleText = subtitleText,
            isOvertime = state.isOvertime,
            progressPermille = null,
            isBreakProgress = false
        )

        val builder = NotificationCompat.Builder(context, TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS)
            .setSmallIcon(R.drawable.ic_notif_timer)
            .setColor(accentColor)
            .setSubText("Timer")
            .setContentTitle(if (state.isRunning) displayTitle else state.remainingFormatted)
            .setContentText(subtitleText)
            .setContentIntent(openPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isRunning)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedView)
            .setCustomBigContentView(expandedView)

        if (state.isRunning) {
            builder.setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(state.targetEndMs)
                .addAction(
                    R.drawable.ic_action_stop,
                    "Cancel",
                    TimerNotificationIntentFactory.broadcastActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_COUNTDOWN_CANCEL, "timer://countdown/cancel", 202
                    )
                )
                .addAction(
                    R.drawable.ic_action_pause,
                    "Pause",
                    TimerNotificationIntentFactory.broadcastActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_COUNTDOWN_PAUSE, "timer://countdown/pause", 201
                    )
                )
        } else {
            builder.setUsesChronometer(false)
                .addAction(
                    R.drawable.ic_action_stop,
                    "Cancel",
                    TimerNotificationIntentFactory.broadcastActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_COUNTDOWN_CANCEL, "timer://countdown/cancel_paused", 204
                    )
                )
                .addAction(
                    R.drawable.ic_action_play,
                    "Resume",
                    TimerNotificationIntentFactory.foregroundServiceActionPendingIntent(
                        context, YieldZeroTimerService.ACTION_COUNTDOWN_RESUME, "timer://countdown/resume", 203
                    )
                )
        }

        return builder.build()
    }

    override fun buildPomodoroNotification(
        context: Context,
        state: PomodoroNotificationState
    ): Notification {
        val openPendingIntent = TimerNotificationIntentFactory.openAppPendingIntent(
            context, "timer://pomodoro/open", 300
        )
        val isBreakPhase = state.phase == PomodoroPhase.BREAK ||
            state.phase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK ||
            state.phaseType.contains("Break", ignoreCase = true)
        val isBreakComplete = state.phase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK ||
            (state.isCompleteWaiting && isBreakPhase)

        val badgeBgRes = if (isBreakPhase) {
            R.drawable.bg_notif_squircle_green
        } else {
            R.drawable.bg_notif_squircle_blue
        }
        val accentColor = if (isBreakPhase) {
            TimerNotificationConstants.BREAK_GREEN
        } else {
            TimerNotificationConstants.ACCENT_BLUE
        }

        val durationClock = formatClockDuration(state.totalDurationSeconds)
        val primaryStaticText: String
        val subtitleText: String
        val progressValue: Int?

        when {
            state.isRunning -> {
                val endClock = formatEndClockTime(context, state.targetEndMs)
                primaryStaticText = state.remainingFormatted
                subtitleText = if (endClock.isNotBlank()) {
                    "${state.phaseType} / $endClock"
                } else {
                    "${state.phaseType} / $durationClock"
                }
                progressValue = state.progressPermille.coerceIn(0, 1000)
            }
            state.isCompleteWaiting -> {
                primaryStaticText = if (isBreakComplete) "Break Complete" else "Focus Complete"
                subtitleText = if (isBreakComplete) "Ready for focus session" else "Time for a break"
                progressValue = 1000
            }
            else -> {
                primaryStaticText = state.remainingFormatted
                subtitleText = "${state.phaseType} · Paused"
                progressValue = state.progressPermille.coerceIn(0, 1000)
            }
        }

        val nowEpochMs = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val baseElapsed = nowElapsedMs + (state.targetEndMs - nowEpochMs)

        val collapsedView = buildRemoteView(
            context = context,
            layoutRes = R.layout.notif_timer_collapsed,
            isExpanded = false,
            badgeBgRes = badgeBgRes,
            badgeIconRes = R.drawable.ic_notif_pomodoro,
            useChronometer = state.isRunning,
            isCountDown = true,
            chronometerBaseElapsed = baseElapsed,
            staticTimeText = primaryStaticText,
            subtitleText = subtitleText,
            isOvertime = false,
            progressPermille = null,
            isBreakProgress = isBreakPhase
        )
        val expandedView = buildRemoteView(
            context = context,
            layoutRes = R.layout.notif_timer_expanded,
            isExpanded = true,
            badgeBgRes = badgeBgRes,
            badgeIconRes = R.drawable.ic_notif_pomodoro,
            useChronometer = state.isRunning,
            isCountDown = true,
            chronometerBaseElapsed = baseElapsed,
            staticTimeText = primaryStaticText,
            subtitleText = subtitleText,
            isOvertime = false,
            progressPermille = progressValue,
            isBreakProgress = isBreakPhase
        )

        val builder = NotificationCompat.Builder(context, TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS)
            .setSmallIcon(R.drawable.ic_notif_pomodoro)
            .setColor(accentColor)
            .setSubText("Pomodoro")
            .setContentTitle(if (state.isRunning) state.phaseType else primaryStaticText)
            .setContentText(subtitleText)
            .setContentIntent(openPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isRunning)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedView)
            .setCustomBigContentView(expandedView)

        when {
            state.isRunning -> {
                builder.setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(state.targetEndMs)
                    .addAction(
                        R.drawable.ic_action_stop,
                        "Stop",
                        TimerNotificationIntentFactory.broadcastActionPendingIntent(
                            context, YieldZeroTimerService.ACTION_POMODORO_STOP, "timer://pomodoro/stop", 302
                        )
                    )
                    .addAction(
                        R.drawable.ic_action_pause,
                        "Pause",
                        TimerNotificationIntentFactory.broadcastActionPendingIntent(
                            context, YieldZeroTimerService.ACTION_POMODORO_PAUSE, "timer://pomodoro/pause", 301
                        )
                    )
            }
            state.isCompleteWaiting -> {
                builder.setUsesChronometer(false)
                if (isBreakComplete) {
                    builder.addAction(
                        R.drawable.ic_action_stop,
                        "Stop",
                        TimerNotificationIntentFactory.broadcastActionPendingIntent(
                            context,
                            YieldZeroTimerService.ACTION_POMODORO_STOP,
                            "timer://pomodoro/stop_break_complete",
                            304
                        )
                    ).addAction(
                        R.drawable.ic_action_play,
                        "Start Focus",
                        TimerNotificationIntentFactory.foregroundServiceActionPendingIntent(
                            context,
                            YieldZeroTimerService.ACTION_POMODORO_START_WORK,
                            "timer://pomodoro/start_work",
                            303
                        )
                    )
                } else {
                    builder.addAction(
                        R.drawable.ic_action_stop,
                        "Stop",
                        TimerNotificationIntentFactory.broadcastActionPendingIntent(
                            context,
                            YieldZeroTimerService.ACTION_POMODORO_STOP,
                            "timer://pomodoro/stop_focus_complete",
                            306
                        )
                    ).addAction(
                        R.drawable.ic_action_play,
                        "Start Break",
                        TimerNotificationIntentFactory.foregroundServiceActionPendingIntent(
                            context,
                            YieldZeroTimerService.ACTION_POMODORO_START_BREAK,
                            "timer://pomodoro/start_break",
                            305
                        )
                    )
                }
            }
            else -> {
                builder.setUsesChronometer(false)
                    .addAction(
                        R.drawable.ic_action_stop,
                        "Stop",
                        TimerNotificationIntentFactory.broadcastActionPendingIntent(
                            context, YieldZeroTimerService.ACTION_POMODORO_STOP, "timer://pomodoro/stop_paused", 308
                        )
                    )
                    .addAction(
                        R.drawable.ic_action_play,
                        "Resume",
                        TimerNotificationIntentFactory.foregroundServiceActionPendingIntent(
                            context, YieldZeroTimerService.ACTION_POMODORO_RESUME, "timer://pomodoro/resume", 307
                        )
                    )
            }
        }

        return builder.build()
    }

    private fun buildRemoteView(
        context: Context,
        layoutRes: Int,
        isExpanded: Boolean,
        badgeBgRes: Int,
        badgeIconRes: Int,
        useChronometer: Boolean,
        isCountDown: Boolean,
        chronometerBaseElapsed: Long,
        staticTimeText: String,
        subtitleText: String,
        isOvertime: Boolean,
        progressPermille: Int?,
        isBreakProgress: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes)
        views.setImageViewResource(R.id.notif_badge_bg, badgeBgRes)
        views.setImageViewResource(R.id.notif_badge_icon, badgeIconRes)

        val primaryColor = ContextCompat.getColor(
            context,
            if (isOvertime) R.color.notif_text_overtime else R.color.notif_text_primary
        )

        if (useChronometer) {
            views.setViewVisibility(R.id.notif_chronometer, View.VISIBLE)
            views.setViewVisibility(R.id.notif_time_static, View.GONE)
            views.setTextColor(R.id.notif_chronometer, primaryColor)
            views.setChronometerCountDown(R.id.notif_chronometer, isCountDown)
            views.setChronometer(R.id.notif_chronometer, chronometerBaseElapsed, null, true)
        } else {
            views.setChronometer(R.id.notif_chronometer, SystemClock.elapsedRealtime(), null, false)
            views.setViewVisibility(R.id.notif_chronometer, View.GONE)
            views.setViewVisibility(R.id.notif_time_static, View.VISIBLE)
            views.setTextColor(R.id.notif_time_static, primaryColor)
            views.setTextViewText(R.id.notif_time_static, staticTimeText)
        }

        views.setTextViewText(R.id.notif_subtitle, subtitleText)

        if (isExpanded) {
            if (progressPermille != null) {
                val activeId = if (isBreakProgress) R.id.notif_progress_green else R.id.notif_progress_blue
                val inactiveId = if (isBreakProgress) R.id.notif_progress_blue else R.id.notif_progress_green
                views.setViewVisibility(activeId, View.VISIBLE)
                views.setViewVisibility(inactiveId, View.GONE)
                views.setProgressBar(activeId, 1000, progressPermille.coerceIn(0, 1000), false)
            } else {
                views.setViewVisibility(R.id.notif_progress_blue, View.GONE)
                views.setViewVisibility(R.id.notif_progress_green, View.GONE)
            }
        }

        return views
    }
}
