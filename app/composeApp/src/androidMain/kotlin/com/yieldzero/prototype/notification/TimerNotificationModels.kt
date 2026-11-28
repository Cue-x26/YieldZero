package com.yieldzero.prototype.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.yieldzero.design.preview.MainActivity
import com.yieldzero.prototype.model.PomodoroPhase
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Shared constants, notification state models, PendingIntent factory, cached squircle
 * badge icon factory, and progress-update throttling policy used across both legacy (< API 36)
 * and native Live Update (API 36+) Android notification renderers.
 */
internal object TimerNotificationConstants {
    const val CHANNEL_ID_LIVE_TIMERS = "yieldzero_live_timers"
    const val LEGACY_CHANNEL_ID_TIMERS = "yieldzero_timers"
    const val CHANNEL_ID_DEADLINES = "yieldzero_deadlines"

    const val NOTIF_ID_STOPWATCH = 1001
    const val NOTIF_ID_TIMER = 1002
    const val NOTIF_ID_POMODORO = 1003
    const val NOTIF_ID_DEADLINE_BASE = 2000L

    // YieldZero AMOLED color tokens (ColorTokens.kt — zero purple accents)
    const val ACCENT_BLUE = 0xFF4F83F5.toInt()
    const val BREAK_GREEN = 0xFF35C98A.toInt()
    const val OVERTIME_DANGER = 0xFFF06A65.toInt()
}

/**
 * Thread-safe application Context holder ensuring background timer notifications
 * and action intents remain operational even when MainActivity is destroyed or recreated.
 */
internal object NotificationContextHolder {
    @Volatile
    private var applicationCtx: Context? = null

    fun init(context: Context?) {
        val app = context?.applicationContext ?: return
        applicationCtx = app
    }

    fun get(): Context? = applicationCtx ?: MainActivity.appContext?.applicationContext
}

internal data class StopwatchNotificationState(
    val elapsedMs: Long,
    val elapsedFormatted: String,
    val startEpochMs: Long,
    val lapCount: Int,
    val latestLapFormatted: String?,
    val isRunning: Boolean
)

internal data class CountdownNotificationState(
    val title: String,
    val totalDurationSeconds: Long,
    val remainingSeconds: Long,
    val remainingFormatted: String,
    val targetEndMs: Long,
    val isOvertime: Boolean,
    val overtimeSeconds: Long,
    val progressPermille: Int,
    val isRunning: Boolean
)

internal data class PomodoroNotificationState(
    val phase: PomodoroPhase,
    val phaseType: String,
    val totalDurationSeconds: Long,
    val secondsRemaining: Long,
    val remainingFormatted: String,
    val targetEndMs: Long,
    val progressPermille: Int,
    val isRunning: Boolean,
    val isCompleteWaiting: Boolean
)

/**
 * In-memory cache of crisp Samsung-inspired rounded-squircle activity badges for
 * `NotificationCompat.Builder.setLargeIcon`. Corner radius `0.26 * size` keeps the
 * squircle silhouette intact in shade cards while filling circular Now Bar crops cleanly.
 */
internal object TimerNotificationIconCache {
    private const val BADGE_SIZE_PX = 96
    private val cache = ConcurrentHashMap<Long, Bitmap>()

    fun getSquircleBadge(context: Context, iconRes: Int, bgColor: Int): Bitmap {
        val cacheKey = (iconRes.toLong() shl 32) or (bgColor.toLong() and 0xFFFFFFFFL)
        cache[cacheKey]?.let { existing ->
            if (!existing.isRecycled) return existing
        }

        val bitmap = Bitmap.createBitmap(BADGE_SIZE_PX, BADGE_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        val radius = BADGE_SIZE_PX * 0.26f
        val rect = RectF(0f, 0f, BADGE_SIZE_PX.toFloat(), BADGE_SIZE_PX.toFloat())
        canvas.drawRoundRect(rect, radius, radius, paint)

        val drawable = ContextCompat.getDrawable(context, iconRes)?.mutate()
        if (drawable != null) {
            DrawableCompat.setTint(drawable, 0xFFFFFFFF.toInt())
            val inset = (BADGE_SIZE_PX * 0.22f).toInt()
            drawable.setBounds(inset, inset, BADGE_SIZE_PX - inset, BADGE_SIZE_PX - inset)
            drawable.draw(canvas)
        }

        cache[cacheKey] = bitmap
        return bitmap
    }
}

/**
 * Shared PendingIntent builder ensuring identical tap and action routing
 * across both API < 36 and API 36+ notification renderers.
 */
internal object TimerNotificationIntentFactory {

    fun openAppPendingIntent(ctx: Context, dataUri: String, requestCode: Int): PendingIntent {
        val launchIntent = Intent(ctx, MainActivity::class.java).apply {
            data = Uri.parse(dataUri)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            ctx,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Used for actions that start or resume an active foreground timer from any state
     * (including when the app is backgrounded and all timers were previously paused).
     */
    fun foregroundServiceActionPendingIntent(
        ctx: Context,
        action: String,
        dataUri: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(ctx, YieldZeroTimerService::class.java).apply {
            this.action = action
            data = Uri.parse(dataUri)
        }
        return PendingIntent.getForegroundService(
            ctx,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Used for actions that pause, lap, reset, cancel, or stop an already active/paused timer.
     */
    fun broadcastActionPendingIntent(
        ctx: Context,
        action: String,
        dataUri: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(ctx, YieldZeroTimerReceiver::class.java).apply {
            this.action = action
            data = Uri.parse(dataUri)
        }
        return PendingIntent.getBroadcast(
            ctx,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/**
 * Deduplicates and throttles notification updates so SystemUI chronometers handle
 * 1-second display updates without waking or spamming NotificationManager every second.
 */
internal class NotificationUpdateTracker(
    private val isApi36Plus: Boolean
) {
    private var lastStopwatchRunning: Boolean? = null
    private var lastStopwatchLapCount: Int? = null
    private var lastStopwatchBaseWhen: Long? = null
    private var lastStopwatchElapsedFormatted: String? = null

    private var lastCountdownRunning: Boolean? = null
    private var lastCountdownTargetEndMs: Long? = null
    private var lastCountdownOvertime: Boolean? = null
    private var lastCountdownProgressBucket: Int? = null
    private var lastCountdownPostedAtMs: Long = 0L
    private var lastCountdownRemainingFormatted: String? = null

    private var lastPomodoroRunning: Boolean? = null
    private var lastPomodoroPhaseTitle: String? = null
    private var lastPomodoroTargetEndMs: Long? = null
    private var lastPomodoroIsComplete: Boolean? = null
    private var lastPomodoroProgressBucket: Int? = null
    private var lastPomodoroPostedAtMs: Long = 0L
    private var lastPomodoroRemainingFormatted: String? = null

    fun shouldPostStopwatch(state: StopwatchNotificationState): Boolean {
        if (state.isRunning) {
            val baseDiff = abs(state.startEpochMs - (lastStopwatchBaseWhen ?: 0L))
            if (lastStopwatchRunning == true && lastStopwatchLapCount == state.lapCount && baseDiff < 1500L) {
                return false
            }
            lastStopwatchRunning = true
            lastStopwatchLapCount = state.lapCount
            lastStopwatchBaseWhen = state.startEpochMs
            lastStopwatchElapsedFormatted = null
            return true
        } else {
            if (lastStopwatchRunning == false &&
                lastStopwatchLapCount == state.lapCount &&
                lastStopwatchElapsedFormatted == state.elapsedFormatted
            ) {
                return false
            }
            lastStopwatchRunning = false
            lastStopwatchLapCount = state.lapCount
            lastStopwatchBaseWhen = null
            lastStopwatchElapsedFormatted = state.elapsedFormatted
            return true
        }
    }

    fun shouldPostCountdown(state: CountdownNotificationState, nowMs: Long): Boolean {
        val progressPercent = (state.progressPermille / 10).coerceIn(0, 100)
        val bucket = if (isApi36Plus) progressPercent else (progressPercent / 2) * 2

        if (state.isRunning) {
            val targetDiff = abs(state.targetEndMs - (lastCountdownTargetEndMs ?: 0L))
            val stateUnchanged = lastCountdownRunning == true &&
                lastCountdownOvertime == state.isOvertime &&
                targetDiff < 1500L

            if (stateUnchanged) {
                if (!isApi36Plus || state.isOvertime) {
                    // Legacy path renders pure native Chronometer without progress bar;
                    // overtime never renders a progress bar. Zero periodic reposts needed.
                    return false
                }
                val progressChanged = lastCountdownProgressBucket != bucket
                val cooldownElapsed = (nowMs - lastCountdownPostedAtMs) >= PROGRESS_MIN_INTERVAL_MS
                if (!progressChanged || !cooldownElapsed) {
                    return false
                }
            }
            lastCountdownRunning = true
            lastCountdownTargetEndMs = state.targetEndMs
            lastCountdownOvertime = state.isOvertime
            lastCountdownProgressBucket = bucket
            lastCountdownPostedAtMs = nowMs
            lastCountdownRemainingFormatted = state.remainingFormatted
            return true
        } else {
            if (lastCountdownRunning == false &&
                lastCountdownOvertime == state.isOvertime &&
                lastCountdownRemainingFormatted == state.remainingFormatted
            ) {
                return false
            }
            lastCountdownRunning = false
            lastCountdownTargetEndMs = null
            lastCountdownOvertime = state.isOvertime
            lastCountdownProgressBucket = bucket
            lastCountdownPostedAtMs = nowMs
            lastCountdownRemainingFormatted = state.remainingFormatted
            return true
        }
    }

    fun shouldPostPomodoro(state: PomodoroNotificationState, nowMs: Long): Boolean {
        val progressPercent = (state.progressPermille / 10).coerceIn(0, 100)
        val bucket = if (isApi36Plus) progressPercent else (progressPercent / 2) * 2

        if (state.isRunning) {
            val targetDiff = abs(state.targetEndMs - (lastPomodoroTargetEndMs ?: 0L))
            val stateUnchanged = lastPomodoroRunning == true &&
                lastPomodoroPhaseTitle == state.phaseType &&
                lastPomodoroIsComplete == false &&
                targetDiff < 1500L

            if (stateUnchanged) {
                val progressChanged = lastPomodoroProgressBucket != bucket
                val cooldownElapsed = (nowMs - lastPomodoroPostedAtMs) >= PROGRESS_MIN_INTERVAL_MS
                if (!progressChanged || !cooldownElapsed) {
                    return false
                }
            }
            lastPomodoroRunning = true
            lastPomodoroPhaseTitle = state.phaseType
            lastPomodoroTargetEndMs = state.targetEndMs
            lastPomodoroIsComplete = false
            lastPomodoroProgressBucket = bucket
            lastPomodoroPostedAtMs = nowMs
            lastPomodoroRemainingFormatted = state.remainingFormatted
            return true
        } else {
            if (lastPomodoroRunning == false &&
                lastPomodoroPhaseTitle == state.phaseType &&
                lastPomodoroIsComplete == state.isCompleteWaiting &&
                lastPomodoroRemainingFormatted == state.remainingFormatted
            ) {
                return false
            }
            lastPomodoroRunning = false
            lastPomodoroPhaseTitle = state.phaseType
            lastPomodoroTargetEndMs = null
            lastPomodoroIsComplete = state.isCompleteWaiting
            lastPomodoroProgressBucket = bucket
            lastPomodoroPostedAtMs = nowMs
            lastPomodoroRemainingFormatted = state.remainingFormatted
            return true
        }
    }

    fun resetStopwatch() {
        lastStopwatchRunning = null
        lastStopwatchLapCount = null
        lastStopwatchBaseWhen = null
        lastStopwatchElapsedFormatted = null
    }

    fun resetCountdown() {
        lastCountdownRunning = null
        lastCountdownTargetEndMs = null
        lastCountdownOvertime = null
        lastCountdownProgressBucket = null
        lastCountdownPostedAtMs = 0L
        lastCountdownRemainingFormatted = null
    }

    fun resetPomodoro() {
        lastPomodoroRunning = null
        lastPomodoroPhaseTitle = null
        lastPomodoroTargetEndMs = null
        lastPomodoroIsComplete = null
        lastPomodoroProgressBucket = null
        lastPomodoroPostedAtMs = 0L
        lastPomodoroRemainingFormatted = null
    }

    fun resetAll() {
        resetStopwatch()
        resetCountdown()
        resetPomodoro()
    }

    companion object {
        private const val PROGRESS_MIN_INTERVAL_MS = 2000L
    }
}

internal fun formatDurationSummary(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return when {
        h > 0L && m > 0L -> "${h}h ${m}m"
        h > 0L -> "${h}h"
        m > 0L && s > 0L -> "${m}m ${s}s"
        m > 0L -> "${m}m"
        else -> "${s}s"
    }
}

internal fun formatClockDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    val mStr = if (m < 10L) "0$m" else "$m"
    val sStr = if (s < 10L) "0$s" else "$s"
    return if (h > 0L) {
        val hStr = if (h < 10L) "0$h" else "$h"
        "$hStr:$mStr:$sStr"
    } else {
        "$mStr:$sStr"
    }
}

internal fun formatEndClockTime(context: Context, targetEndMs: Long): String {
    return try {
        DateFormat.getTimeFormat(context).format(Date(targetEndMs))
    } catch (_: Throwable) {
        ""
    }
}
