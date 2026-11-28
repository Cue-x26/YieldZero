package com.yieldzero.prototype.notification

import android.app.Notification
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yieldzero.design.preview.R
import com.yieldzero.prototype.model.PomodoroPhase

/**
 * Native Android 16+ (API 36+) Live Update notification renderer.
 *
 * Strictly complies with Android 16 Live Update & Samsung One UI 8/9 Live Notification
 * promotion constraints:
 * - Zero `RemoteViews` / custom views, zero `colorized=true`, non-empty `contentTitle`,
 *   no group summary, silent `IMPORTANCE_DEFAULT` channel, genuine `ongoing=true` while running.
 * - Uses native `NotificationCompat.ProgressStyle` (maps to `android.app.Notification.ProgressStyle`)
 *   ONLY for finite-duration activities (Countdown before overtime, and Pomodoro phases).
 * - Never attaches a fake completed progress bar when Countdown continues into negative overtime,
 *   and never forces the open-ended Stopwatch into a finite progress bar.
 * - Attaches cached Samsung-style rounded-squircle `largeIcon` badges for clear visual anchoring
 *   across notification shade cards, lock screen cards, and Now Bar pills.
 * - Sets `setRequestPromotedOngoing(state.isRunning)` and checks `canPostPromotedNotifications()`
 *   with seamless fallback to standard ongoing notifications if promotion is denied/unsupported.
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
internal class LiveUpdateTimerNotificationRenderer : TimerNotificationRenderer {

    private fun canPromote(context: Context): Boolean {
        return try {
            NotificationManagerCompat.from(context).canPostPromotedNotifications()
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildProgressStyle(permille: Int, segmentColor: Int): NotificationCompat.ProgressStyle {
        return NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(permille.coerceIn(0, 1000))
            .setProgressSegments(
                listOf(NotificationCompat.ProgressStyle.Segment(1000).setColor(segmentColor))
            )
    }

    override fun buildStopwatchNotification(
        context: Context,
        state: StopwatchNotificationState
    ): Notification {
        val openPendingIntent = TimerNotificationIntentFactory.openAppPendingIntent(
            context, "timer://stopwatch/open", 100
        )
        // Query system promotion capability cleanly; request promotion when running so
        // Android 16 / One UI Live Notifications can promote if permitted, and fall back
        // to standard ongoing notification gracefully if denied by OS or user settings.
        val isPromotionPermitted = canPromote(context)
        val requestPromote = state.isRunning
        val largeBadge = TimerNotificationIconCache.getSquircleBadge(
            context, R.drawable.ic_notif_stopwatch, TimerNotificationConstants.ACCENT_BLUE
        )

        val builder = NotificationCompat.Builder(context, TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS)
            .setSmallIcon(R.drawable.ic_notif_stopwatch)
            .setLargeIcon(largeBadge)
            .setColor(TimerNotificationConstants.ACCENT_BLUE)
            .setContentIntent(openPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isRunning)
            .setRequestPromotedOngoing(requestPromote)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)

        if (state.isRunning) {
            val summary = if (state.lapCount > 0) {
                val splitSuffix = state.latestLapFormatted?.let { " · $it" } ?: ""
                "Lap ${state.lapCount}$splitSuffix"
            } else {
                "No laps completed"
            }
            builder.setContentTitle("Stopwatch")
                .setContentText(summary)
                .setShowWhen(true)
                .setUsesChronometer(true)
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

            if (state.lapCount > 0 && state.latestLapFormatted != null) {
                builder.setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("Lap ${state.lapCount} · Split ${state.latestLapFormatted}")
                )
            }
        } else {
            val summary = if (state.lapCount > 0) {
                val splitSuffix = state.latestLapFormatted?.let { " ($it)" } ?: ""
                "Paused · Lap ${state.lapCount}$splitSuffix"
            } else {
                "Paused · No laps completed"
            }
            builder.setSubText("Stopwatch")
                .setContentTitle(state.elapsedFormatted)
                .setContentText(summary)
                .setShowWhen(false)
                .setUsesChronometer(false)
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

        // Keep explicit reference so capability status isn't optimized away in diagnostics
        if (!isPromotionPermitted && state.isRunning) {
            builder.setPriority(NotificationCompat.PRIORITY_DEFAULT)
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
        val isPromotionPermitted = canPromote(context)
        val requestPromote = state.isRunning

        val segmentColor = if (state.isOvertime) {
            TimerNotificationConstants.OVERTIME_DANGER
        } else {
            TimerNotificationConstants.ACCENT_BLUE
        }
        val largeBadge = TimerNotificationIconCache.getSquircleBadge(
            context, R.drawable.ic_notif_timer, segmentColor
        )

        val builder = NotificationCompat.Builder(context, TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS)
            .setSmallIcon(R.drawable.ic_notif_timer)
            .setLargeIcon(largeBadge)
            .setColor(segmentColor)
            .setContentIntent(openPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isRunning)
            .setRequestPromotedOngoing(requestPromote)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(
                if (state.isOvertime) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_PROGRESS
            )

        // Attach ProgressStyle only for finite positive countdown; never display a
        // completed progress bar when the timer continues counting negatively in overtime.
        if (!state.isOvertime) {
            builder.setStyle(buildProgressStyle(state.progressPermille, segmentColor))
        }

        if (state.isRunning) {
            if (state.isOvertime) {
                val overtimeText = "Exceeded $durationClock · Counting overtime"
                builder.setContentTitle("$displayTitle · Overtime")
                    .setContentText("Exceeded $durationClock")
                    .setStyle(NotificationCompat.BigTextStyle().bigText(overtimeText))
                    .setShortCriticalText("00:00+")
            } else {
                val endClock = formatEndClockTime(context, state.targetEndMs)
                val subtitle = if (endClock.isNotBlank()) "$durationClock / $endClock" else durationClock
                builder.setContentTitle(displayTitle)
                    .setContentText(subtitle)
                // Omit shortCriticalText during positive countdown so status bar chip and
                // Now Bar render the live system countdown chronometer automatically.
            }
            builder.setShowWhen(true)
                .setUsesChronometer(true)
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
            val statusText = if (state.isOvertime) {
                "Overtime · Paused"
            } else {
                "Paused · $durationClock"
            }
            builder.setSubText(displayTitle)
                .setContentTitle(state.remainingFormatted)
                .setContentText(statusText)
                .setShowWhen(false)
                .setUsesChronometer(false)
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

        if (!isPromotionPermitted && state.isRunning) {
            builder.setPriority(NotificationCompat.PRIORITY_DEFAULT)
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

        val phaseColor = if (isBreakPhase) {
            TimerNotificationConstants.BREAK_GREEN
        } else {
            TimerNotificationConstants.ACCENT_BLUE
        }
        val largeBadge = TimerNotificationIconCache.getSquircleBadge(
            context, R.drawable.ic_notif_pomodoro, phaseColor
        )
        val isPromotionPermitted = canPromote(context)
        val requestPromote = state.isRunning

        val builder = NotificationCompat.Builder(context, TimerNotificationConstants.CHANNEL_ID_LIVE_TIMERS)
            .setSmallIcon(R.drawable.ic_notif_pomodoro)
            .setLargeIcon(largeBadge)
            .setColor(phaseColor)
            .setSubText("Pomodoro")
            .setContentIntent(openPendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isRunning)
            .setRequestPromotedOngoing(requestPromote)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setStyle(buildProgressStyle(state.progressPermille, phaseColor))

        when {
            state.isRunning -> {
                val durationClock = formatClockDuration(state.totalDurationSeconds)
                val endClock = formatEndClockTime(context, state.targetEndMs)
                val subtitle = if (endClock.isNotBlank()) "$durationClock / $endClock" else durationClock
                builder.setContentTitle(state.phaseType)
                    .setContentText(subtitle)
                    .setShowWhen(true)
                    .setUsesChronometer(true)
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
                builder.setShowWhen(false)
                    .setUsesChronometer(false)

                if (isBreakComplete) {
                    builder.setContentTitle("Break Complete")
                        .setContentText("Ready for focus session")
                        .addAction(
                            R.drawable.ic_action_stop,
                            "Stop",
                            TimerNotificationIntentFactory.broadcastActionPendingIntent(
                                context,
                                YieldZeroTimerService.ACTION_POMODORO_STOP,
                                "timer://pomodoro/stop_break_complete",
                                304
                            )
                        )
                        .addAction(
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
                    builder.setContentTitle("Focus Complete")
                        .setContentText("Time for a break")
                        .addAction(
                            R.drawable.ic_action_stop,
                            "Stop",
                            TimerNotificationIntentFactory.broadcastActionPendingIntent(
                                context,
                                YieldZeroTimerService.ACTION_POMODORO_STOP,
                                "timer://pomodoro/stop_focus_complete",
                                306
                            )
                        )
                        .addAction(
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
                builder.setContentTitle(state.remainingFormatted)
                    .setContentText("${state.phaseType} · Paused")
                    .setShowWhen(false)
                    .setUsesChronometer(false)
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

        if (!isPromotionPermitted && state.isRunning) {
            builder.setPriority(NotificationCompat.PRIORITY_DEFAULT)
        }

        return builder.build()
    }
}
