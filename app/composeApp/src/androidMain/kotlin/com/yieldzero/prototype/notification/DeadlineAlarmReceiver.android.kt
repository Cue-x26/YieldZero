package com.yieldzero.prototype.notification

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.yieldzero.design.preview.MainActivity

/**
 * BroadcastReceiver for scheduled task deadline alerts on Android.
 *
 * Triggered by AlarmManager (setExactAndAllowWhileIdle / setAndAllowWhileIdle)
 * at the exact or inexact deadline time under SCHEDULE_EXACT_ALARM.
 * Posts a high-priority heads-up notification with sound and vibration on the
 * `yieldzero_deadlines` channel.
 */
class DeadlineAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        NotificationContextHolder.init(ctx)
        val taskId = intent?.getLongExtra(EXTRA_TASK_ID, -1L) ?: -1L
        val taskTitle = intent?.getStringExtra(EXTRA_TASK_TITLE) ?: "Task Deadline"
        val taskDeadline = intent?.getStringExtra(EXTRA_TASK_DEADLINE) ?: "Due now"

        if (taskId == -1L) return

        val notificationManager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        PlatformNotificationService.initNotificationChannels(ctx)

        val launchIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TASK_ID, taskId)
        }
        val pendingIntent = PendingIntent.getActivity(
            ctx, (2000L + taskId).toInt(), launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(ctx, PlatformNotificationService.CHANNEL_ID_DEADLINES)
        } else {
            Notification.Builder(ctx)
                .setDefaults(Notification.DEFAULT_ALL)
                .setPriority(Notification.PRIORITY_HIGH)
        }
            .setSubText("Deadline")
            .setContentTitle(taskTitle)
            .setContentText("Due $taskDeadline")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        val notifId = (2000L + (taskId % 100000L)).toInt()
        notificationManager.notify(notifId, builder.build())
    }

    companion object {
        const val EXTRA_TASK_ID = "com.yieldzero.extra.TASK_ID"
        const val EXTRA_TASK_TITLE = "com.yieldzero.extra.TASK_TITLE"
        const val EXTRA_TASK_DEADLINE = "com.yieldzero.extra.TASK_DEADLINE"
    }
}
