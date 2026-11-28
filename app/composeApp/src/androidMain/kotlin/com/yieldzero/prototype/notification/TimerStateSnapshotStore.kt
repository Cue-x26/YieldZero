package com.yieldzero.prototype.notification

import android.content.Context
import com.yieldzero.prototype.model.LapRecord
import com.yieldzero.prototype.model.PomodoroPhase
import com.yieldzero.prototype.timing.TimerEngine

/**
 * Lightweight Android-only SharedPreferences snapshot store for active/paused
 * timers so wall-clock timer state & notifications survive Activity destruction
 * and OS process recreation without altering SQLite schema or TimerEngine logic.
 */
internal object TimerStateSnapshotStore {
    private const val PREFS_NAME = "yieldzero_timer_state"

    private const val KEY_SW_ACTIVE = "sw_active"
    private const val KEY_SW_RUNNING = "sw_running"
    private const val KEY_SW_START_EPOCH = "sw_start_epoch"
    private const val KEY_SW_ACCUMULATED = "sw_accumulated"
    private const val KEY_SW_LAPS = "sw_laps"

    private const val KEY_CD_ACTIVE = "cd_active"
    private const val KEY_CD_RUNNING = "cd_running"
    private const val KEY_CD_DURATION_SEC = "cd_duration_sec"
    private const val KEY_CD_TARGET_END = "cd_target_end"
    private const val KEY_CD_PAUSED_REM_MS = "cd_paused_rem_ms"
    private const val KEY_CD_OVERTIME = "cd_overtime"
    private const val KEY_CD_OVERTIME_SEC = "cd_overtime_sec"

    private const val KEY_PM_ACTIVE = "pm_active"
    private const val KEY_PM_RUNNING = "pm_running"
    private const val KEY_PM_PHASE = "pm_phase"
    private const val KEY_PM_PHASE_TYPE = "pm_phase_type"
    private const val KEY_PM_TARGET_SEC = "pm_target_sec"
    private const val KEY_PM_TARGET_END = "pm_target_end"
    private const val KEY_PM_PAUSED_REM_MS = "pm_paused_rem_ms"

    @Volatile
    private var hasCheckedRestore = false

    fun saveFromEngine(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()

        // 1. Stopwatch snapshot
        val swActive = TimerEngine.isStopwatchRunning ||
            TimerEngine.stopwatchAccumulatedMs > 0L ||
            TimerEngine.stopwatchLaps.isNotEmpty()
        editor.putBoolean(KEY_SW_ACTIVE, swActive)
        if (swActive) {
            editor.putBoolean(KEY_SW_RUNNING, TimerEngine.isStopwatchRunning)
            editor.putLong(KEY_SW_START_EPOCH, TimerEngine.stopwatchStartEpochMs)
            editor.putLong(KEY_SW_ACCUMULATED, TimerEngine.stopwatchAccumulatedMs)
            val serializedLaps = TimerEngine.stopwatchLaps.joinToString(";") {
                "${it.lapIndex}:${it.splitDurationMs}:${it.totalElapsedMs}"
            }
            editor.putString(KEY_SW_LAPS, serializedLaps)
        } else {
            editor.remove(KEY_SW_RUNNING)
                .remove(KEY_SW_START_EPOCH)
                .remove(KEY_SW_ACCUMULATED)
                .remove(KEY_SW_LAPS)
        }

        // 2. Countdown snapshot
        val cdActive = !TimerEngine.isCountdownIdle()
        editor.putBoolean(KEY_CD_ACTIVE, cdActive)
        if (cdActive) {
            editor.putBoolean(KEY_CD_RUNNING, TimerEngine.isCountdownRunning)
            editor.putLong(KEY_CD_DURATION_SEC, TimerEngine.countdownDurationSeconds)
            editor.putLong(KEY_CD_TARGET_END, TimerEngine.countdownTargetEndTimeMs)
            editor.putLong(KEY_CD_PAUSED_REM_MS, TimerEngine.countdownRemainingMsWhenPaused)
            editor.putBoolean(KEY_CD_OVERTIME, TimerEngine.isCountdownOvertime)
            editor.putLong(KEY_CD_OVERTIME_SEC, TimerEngine.countdownOvertimeSeconds)
        } else {
            editor.remove(KEY_CD_RUNNING)
                .remove(KEY_CD_DURATION_SEC)
                .remove(KEY_CD_TARGET_END)
                .remove(KEY_CD_PAUSED_REM_MS)
                .remove(KEY_CD_OVERTIME)
                .remove(KEY_CD_OVERTIME_SEC)
        }

        // 3. Pomodoro snapshot
        val pmActive = TimerEngine.isPomodoroSessionActiveOrPaused() ||
            TimerEngine.pomodoroPhase == PomodoroPhase.WORK_COMPLETE_WAITING_BREAK ||
            TimerEngine.pomodoroPhase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK
        editor.putBoolean(KEY_PM_ACTIVE, pmActive)
        if (pmActive) {
            editor.putBoolean(KEY_PM_RUNNING, TimerEngine.isPomodoroRunning)
            editor.putString(KEY_PM_PHASE, TimerEngine.pomodoroPhase.name)
            editor.putString(KEY_PM_PHASE_TYPE, TimerEngine.pomodoroPhaseType)
            editor.putLong(KEY_PM_TARGET_SEC, TimerEngine.pomodoroTargetSeconds)
            editor.putLong(KEY_PM_TARGET_END, TimerEngine.pomodoroTargetEndTimeMs)
            editor.putLong(KEY_PM_PAUSED_REM_MS, TimerEngine.pomodoroRemainingMsWhenPaused)
        } else {
            editor.remove(KEY_PM_RUNNING)
                .remove(KEY_PM_PHASE)
                .remove(KEY_PM_PHASE_TYPE)
                .remove(KEY_PM_TARGET_SEC)
                .remove(KEY_PM_TARGET_END)
                .remove(KEY_PM_PAUSED_REM_MS)
        }

        editor.apply()
    }

    fun clearAll(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    fun restoreIfNeeded(context: Context): Boolean {
        if (hasCheckedRestore) return false
        synchronized(this) {
            if (hasCheckedRestore) return false
            hasCheckedRestore = true

            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val nowMs = System.currentTimeMillis()
            var restoredAny = false

            if (prefs.getBoolean(KEY_SW_ACTIVE, false) && TimerEngine.isStopwatchUntouched()) {
                val lapsRaw = prefs.getString(KEY_SW_LAPS, "").orEmpty()
                val laps = if (lapsRaw.isBlank()) {
                    emptyList()
                } else {
                    lapsRaw.split(";").mapNotNull { entry ->
                        val parts = entry.split(":")
                        if (parts.size == 3) {
                            val idx = parts[0].toIntOrNull()
                            val split = parts[1].toLongOrNull()
                            val total = parts[2].toLongOrNull()
                            if (idx != null && split != null && total != null) {
                                LapRecord(idx, split, total)
                            } else null
                        } else null
                    }
                }
                TimerEngine.restoreStopwatchSnapshot(
                    wasRunning = prefs.getBoolean(KEY_SW_RUNNING, false),
                    startEpochMs = prefs.getLong(KEY_SW_START_EPOCH, 0L),
                    accumulatedMs = prefs.getLong(KEY_SW_ACCUMULATED, 0L),
                    laps = laps,
                    nowMs = nowMs
                )
                restoredAny = true
            }

            if (prefs.getBoolean(KEY_CD_ACTIVE, false) && TimerEngine.isCountdownIdle()) {
                TimerEngine.restoreCountdownSnapshot(
                    wasRunning = prefs.getBoolean(KEY_CD_RUNNING, false),
                    durationSeconds = prefs.getLong(KEY_CD_DURATION_SEC, 1320L),
                    targetEndTimeMs = prefs.getLong(KEY_CD_TARGET_END, 0L),
                    remainingMsWhenPaused = prefs.getLong(KEY_CD_PAUSED_REM_MS, 1320L * 1000L),
                    wasOvertime = prefs.getBoolean(KEY_CD_OVERTIME, false),
                    overtimeSeconds = prefs.getLong(KEY_CD_OVERTIME_SEC, 0L),
                    nowMs = nowMs
                )
                restoredAny = true
            }

            if (prefs.getBoolean(KEY_PM_ACTIVE, false) && TimerEngine.isPomodoroUntouched()) {
                val phaseName = prefs.getString(KEY_PM_PHASE, PomodoroPhase.IDLE.name)
                val phase = PomodoroPhase.entries.firstOrNull { it.name == phaseName } ?: PomodoroPhase.IDLE
                TimerEngine.restorePomodoroSnapshot(
                    wasRunning = prefs.getBoolean(KEY_PM_RUNNING, false),
                    phase = phase,
                    phaseType = prefs.getString(KEY_PM_PHASE_TYPE, "Focus") ?: "Focus",
                    targetSeconds = prefs.getLong(KEY_PM_TARGET_SEC, 1500L),
                    targetEndTimeMs = prefs.getLong(KEY_PM_TARGET_END, 0L),
                    remainingMsWhenPaused = prefs.getLong(KEY_PM_PAUSED_REM_MS, 1500L * 1000L),
                    nowMs = nowMs
                )
                restoredAny = true
            }

            return restoredAny
        }
    }
}
