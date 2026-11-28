package com.yieldzero.prototype.notification

expect class PlatformNotificationService() {
    fun showStopwatchNotification(elapsedFormatted: String, lapCount: Int, isRunning: Boolean)
    fun showTimerNotification(title: String, remainingFormatted: String, isRunning: Boolean)
    fun showPomodoroNotification(phaseTitle: String, remainingFormatted: String, isRunning: Boolean)
    fun cancelStopwatchNotification()
    fun cancelTimerNotification()
    fun cancelPomodoroNotification()
    fun cancelAll()

    fun scheduleDeadlineNotification(taskId: Long, title: String, deadlineTimeStr: String, deadlineTimestampMs: Long)
    fun cancelDeadlineNotification(taskId: Long)
}
