package com.yieldzero.prototype.notification

import android.app.Notification
import android.content.Context

/**
 * Platform-specific Android timer notification builder abstraction.
 *
 * Selected strictly at runtime by Android API level (`Build.VERSION.SDK_INT`):
 * - API 36+ (Android 16+): [LiveUpdateTimerNotificationRenderer]
 * - Below API 36 (Android 8–15): [LegacyTimerNotificationRenderer]
 */
internal interface TimerNotificationRenderer {
    fun buildStopwatchNotification(context: Context, state: StopwatchNotificationState): Notification
    fun buildCountdownNotification(context: Context, state: CountdownNotificationState): Notification
    fun buildPomodoroNotification(context: Context, state: PomodoroNotificationState): Notification
}
