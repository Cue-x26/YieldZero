package com.yieldzero.prototype.timing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yieldzero.prototype.audio.AmbientTrack
import com.yieldzero.prototype.audio.PlatformAudioPlayer
import com.yieldzero.prototype.model.LapRecord
import com.yieldzero.prototype.model.PomodoroPhase
import com.yieldzero.prototype.notification.PlatformNotificationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlin.math.max

/**
 * App-level TimerEngine singleton in commonMain.
 *
 * Decouples stopwatch, countdown, and pomodoro timer lifecycles from UI screen lifecycles.
 * State (start timestamps System.currentTimeMillis(), target duration, accumulated elapsed ms,
 * phase, isRunning, laps, ambient track) survives screen navigation, composable disposal,
 * minimizing, and backgrounding.
 *
 * Screen returns reconstruct exact remaining/elapsed time from monotonic wall clock timestamps.
 */
object TimerEngine {

    val audioPlayer = PlatformAudioPlayer()
    val notificationService = PlatformNotificationService()

    private val engineScope = CoroutineScope(Dispatchers.Default)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val chimeScope = CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    private val tickerLock = Any()
    private var tickerJob: Job? = null
    @Volatile
    private var isTickerLoopRunning = false

    private fun playCompletionChimeAsync() {
        chimeScope.launch {
            audioPlayer.playCompletionChime()
        }
    }

    // ========================================================================
    // STOPWATCH SUBSYSTEM
    // ========================================================================
    var isStopwatchRunning by mutableStateOf(false)
        private set
    var stopwatchStartEpochMs by mutableStateOf(0L)
        private set
    var stopwatchAccumulatedMs by mutableStateOf(0L)
        private set
    var stopwatchElapsedMs by mutableStateOf(0L)
        private set
    var stopwatchLaps by mutableStateOf<List<LapRecord>>(emptyList())
        private set

    fun getStopwatchElapsed(): Long {
        return if (isStopwatchRunning) {
            stopwatchAccumulatedMs + (System.currentTimeMillis() - stopwatchStartEpochMs)
        } else {
            stopwatchAccumulatedMs
        }
    }

    fun startStopwatch() {
        if (isStopwatchRunning) return
        stopwatchStartEpochMs = System.currentTimeMillis()
        isStopwatchRunning = true
        startTickerIfNeeded(forceRestart = true)
    }

    fun pauseStopwatch() {
        if (!isStopwatchRunning) return
        val now = System.currentTimeMillis()
        stopwatchAccumulatedMs += (now - stopwatchStartEpochMs)
        stopwatchElapsedMs = stopwatchAccumulatedMs
        isStopwatchRunning = false
        notificationService.showStopwatchNotification(formatStopwatchTime(stopwatchElapsedMs), stopwatchLaps.size, false)
    }

    fun resetStopwatch() {
        isStopwatchRunning = false
        stopwatchStartEpochMs = 0L
        stopwatchAccumulatedMs = 0L
        stopwatchElapsedMs = 0L
        stopwatchLaps = emptyList()
        notificationService.cancelStopwatchNotification()
    }

    fun recordLap() {
        val totalMs = getStopwatchElapsed()
        val previousTotalMs = stopwatchLaps.firstOrNull()?.totalElapsedMs ?: 0L
        val lapDurationMs = totalMs - previousTotalMs
        val newLap = LapRecord(
            lapIndex = stopwatchLaps.size + 1,
            splitDurationMs = lapDurationMs,
            totalElapsedMs = totalMs
        )
        stopwatchLaps = listOf(newLap) + stopwatchLaps
        if (isStopwatchRunning) {
            notificationService.showStopwatchNotification(formatStopwatchTime(totalMs), stopwatchLaps.size, true)
        }
    }

    // ========================================================================
    // COUNTDOWN TIMER SUBSYSTEM
    // ========================================================================
    var isCountdownRunning by mutableStateOf(false)
        private set
    var countdownDurationSeconds by mutableStateOf(1320L) // 22 min default
        private set
    var countdownRemainingSeconds by mutableStateOf(1320L)
        private set
    var countdownTargetEndTimeMs by mutableStateOf(0L)
        internal set
    var countdownRemainingMsWhenPaused by mutableStateOf(1320L * 1000L)
        internal set
    var isCountdownOvertime by mutableStateOf(false)
        internal set
    var countdownOvertimeSeconds by mutableStateOf(0L)
        internal set
    private var hasPlayedCountdownCompletionChime = false

    fun setCountdownDuration(seconds: Long) {
        if (isCountdownRunning) return
        countdownDurationSeconds = seconds
        countdownRemainingSeconds = seconds
        countdownRemainingMsWhenPaused = seconds * 1000L
        isCountdownOvertime = false
        countdownOvertimeSeconds = 0L
        hasPlayedCountdownCompletionChime = false
    }

    fun startCountdown(durationSecs: Long? = null) {
        if (durationSecs == null && isCountdownRunning) return
        if (durationSecs != null) {
            countdownDurationSeconds = durationSecs
            countdownRemainingMsWhenPaused = durationSecs * 1000L
            isCountdownOvertime = false
            countdownOvertimeSeconds = 0L
            hasPlayedCountdownCompletionChime = false
        }
        val durationMs = if (countdownRemainingMsWhenPaused > 0L) {
            countdownRemainingMsWhenPaused
        } else {
            countdownDurationSeconds * 1000L
        }
        countdownRemainingMsWhenPaused = durationMs
        countdownRemainingSeconds = (durationMs + 999L) / 1000L
        countdownTargetEndTimeMs = System.currentTimeMillis() + durationMs
        isCountdownOvertime = false
        countdownOvertimeSeconds = 0L
        hasPlayedCountdownCompletionChime = false
        isCountdownRunning = true
        startTickerIfNeeded()
    }

    fun pauseCountdown() {
        if (!isCountdownRunning) return
        val now = System.currentTimeMillis()
        val diffMs = countdownTargetEndTimeMs - now
        if (diffMs <= 0L) {
            isCountdownOvertime = true
            val overtimeMs = now - countdownTargetEndTimeMs
            countdownOvertimeSeconds = overtimeMs / 1000L
            countdownRemainingSeconds = 0L
            countdownRemainingMsWhenPaused = diffMs
        } else {
            isCountdownOvertime = false
            countdownOvertimeSeconds = 0L
            countdownRemainingMsWhenPaused = diffMs
            countdownRemainingSeconds = (diffMs + 999L) / 1000L
        }
        isCountdownRunning = false
        val displayTime = if (isCountdownOvertime) {
            formatCountdownOvertime(countdownOvertimeSeconds)
        } else {
            formatTimerTime(countdownRemainingSeconds)
        }
        notificationService.showTimerNotification("Countdown", displayTime, false)
    }

    fun resumeCountdown() {
        if (isCountdownRunning) return
        val now = System.currentTimeMillis()
        if (isCountdownOvertime) {
            countdownTargetEndTimeMs = if (countdownRemainingMsWhenPaused < 0L) {
                now + countdownRemainingMsWhenPaused
            } else {
                now - (countdownOvertimeSeconds * 1000L)
            }
        } else {
            if (countdownRemainingMsWhenPaused <= 0L) {
                countdownRemainingMsWhenPaused = countdownDurationSeconds * 1000L
                hasPlayedCountdownCompletionChime = false
            }
            countdownRemainingSeconds = (countdownRemainingMsWhenPaused + 999L) / 1000L
            countdownTargetEndTimeMs = now + countdownRemainingMsWhenPaused
        }
        isCountdownRunning = true
        startTickerIfNeeded()
    }

    fun resetCountdown() {
        isCountdownRunning = false
        countdownTargetEndTimeMs = 0L
        countdownRemainingMsWhenPaused = countdownDurationSeconds * 1000L
        countdownRemainingSeconds = countdownDurationSeconds
        isCountdownOvertime = false
        countdownOvertimeSeconds = 0L
        hasPlayedCountdownCompletionChime = false
        notificationService.cancelTimerNotification()
    }

    // ========================================================================
    // POMODORO SUBSYSTEM (Strict confirmation gates + ambient audio)
    // ========================================================================
    var isPomodoroRunning by mutableStateOf(false)
        private set
    var pomodoroPhase by mutableStateOf(PomodoroPhase.IDLE)
        private set
    var pomodoroPhaseType by mutableStateOf("Focus") // "Focus", "Short Break", "Long Break"
        private set
    var pomodoroTargetSeconds by mutableStateOf(1500L) // 25 min default
        private set
    var pomodoroSecondsRemaining by mutableStateOf(1500L)
        private set
    var pomodoroTargetEndTimeMs by mutableStateOf(0L)
        private set
    var pomodoroRemainingMsWhenPaused by mutableStateOf(1500L * 1000L)
        private set

    var activeAmbientTrack by mutableStateOf<AmbientTrack?>(null)
        private set

    fun selectAmbientSound(track: AmbientTrack?) {
        activeAmbientTrack = track
        if (track != null) {
            audioPlayer.playAmbient(track)
        } else {
            audioPlayer.stopAmbient()
        }
    }

    enum class StopwatchPrimaryAction { START, STOP, RESUME }
    enum class CountdownPrimaryAction { START, PAUSE, RESUME, RESTART }
    enum class PomodoroPrimaryAction { START_WORK, START_BREAK, PAUSE, RESUME }

    fun getStopwatchPrimaryAction(): StopwatchPrimaryAction = when {
        isStopwatchRunning -> StopwatchPrimaryAction.STOP
        stopwatchElapsedMs > 0L -> StopwatchPrimaryAction.RESUME
        else -> StopwatchPrimaryAction.START
    }

    fun isCountdownIdle(): Boolean =
        !isCountdownRunning &&
            !isCountdownOvertime &&
            countdownRemainingSeconds == countdownDurationSeconds &&
            countdownRemainingMsWhenPaused >= countdownDurationSeconds * 1000L

    fun getCountdownPrimaryAction(): CountdownPrimaryAction = when {
        isCountdownRunning -> CountdownPrimaryAction.PAUSE
        isCountdownIdle() -> CountdownPrimaryAction.START
        isCountdownOvertime -> CountdownPrimaryAction.RESUME
        countdownRemainingSeconds > 0L && countdownRemainingMsWhenPaused > 0L -> CountdownPrimaryAction.RESUME
        else -> CountdownPrimaryAction.RESTART
    }

    fun isPomodoroSessionActiveOrPaused(): Boolean =
        isPomodoroRunning ||
            pomodoroRemainingMsWhenPaused < pomodoroTargetSeconds * 1000L ||
            pomodoroSecondsRemaining < pomodoroTargetSeconds

    fun getPomodoroPrimaryAction(): PomodoroPrimaryAction = when {
        pomodoroPhase == PomodoroPhase.WORK_COMPLETE_WAITING_BREAK -> PomodoroPrimaryAction.START_BREAK
        pomodoroPhase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK -> PomodoroPrimaryAction.START_WORK
        isPomodoroRunning -> PomodoroPrimaryAction.PAUSE
        pomodoroPhase == PomodoroPhase.IDLE -> PomodoroPrimaryAction.START_WORK
        else -> PomodoroPrimaryAction.RESUME
    }

    /**
     * Contextual Enter Primary Action for Stopwatch:
     * Enter starts when idle, stops when running, resumes when paused.
     */
    fun triggerStopwatchPrimaryAction(): Boolean {
        return when (getStopwatchPrimaryAction()) {
            StopwatchPrimaryAction.STOP -> {
                pauseStopwatch()
                true
            }
            StopwatchPrimaryAction.START,
            StopwatchPrimaryAction.RESUME -> {
                startStopwatch()
                true
            }
        }
    }

    /**
     * Contextual Enter Primary Action for Countdown:
     * Enter starts idle countdown, pauses running countdown, resumes paused countdown,
     * and restarts from configured duration when at 00:00 completed state.
     */
    fun triggerCountdownPrimaryAction(): Boolean {
        return when (getCountdownPrimaryAction()) {
            CountdownPrimaryAction.PAUSE -> {
                pauseCountdown()
                true
            }
            CountdownPrimaryAction.START -> {
                startCountdown()
                true
            }
            CountdownPrimaryAction.RESUME -> {
                resumeCountdown()
                true
            }
            CountdownPrimaryAction.RESTART -> {
                resetCountdown()
                startCountdown()
                true
            }
        }
    }

    /**
     * Contextual Enter Primary Action for Pomodoro:
     * Enter starts Work when idle, pauses when running, resumes when paused, confirms explicit next phase
     * (Start Break / Start Work) at completed phase boundary. Strictly never auto-advances.
     */
    fun triggerPomodoroPrimaryAction(): Boolean {
        return when (getPomodoroPrimaryAction()) {
            PomodoroPrimaryAction.START_BREAK -> {
                startPomodoroBreak(300L)
                true
            }
            PomodoroPrimaryAction.START_WORK -> {
                val targetSecs = if (pomodoroPhase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK) {
                    1500L
                } else {
                    pomodoroTargetSeconds
                }
                startPomodoroWork(targetSecs)
                true
            }
            PomodoroPrimaryAction.PAUSE -> {
                pausePomodoro()
                true
            }
            PomodoroPrimaryAction.RESUME -> {
                resumePomodoro()
                true
            }
        }
    }

    fun setPomodoroPhase(phaseType: String, durationSeconds: Long) {
        if (isPomodoroRunning) return
        pomodoroPhaseType = phaseType
        pomodoroTargetSeconds = durationSeconds
        pomodoroSecondsRemaining = durationSeconds
        pomodoroRemainingMsWhenPaused = durationSeconds * 1000L
        pomodoroPhase = if (phaseType == "Focus") PomodoroPhase.IDLE else PomodoroPhase.BREAK
    }

    fun switchPomodoroPhaseType(type: String) {
        if (isPomodoroRunning) return
        pomodoroPhaseType = type
        val secs = when (type) {
            "Focus" -> 1500L
            "Short Break" -> 300L
            "Long Break" -> 900L
            else -> 1500L
        }
        pomodoroTargetSeconds = secs
        pomodoroSecondsRemaining = secs
        pomodoroRemainingMsWhenPaused = secs * 1000L
        pomodoroPhase = if (type == "Focus") PomodoroPhase.IDLE else PomodoroPhase.BREAK
    }

    fun cyclePomodoroPhaseType() {
        if (isPomodoroRunning) return
        when (pomodoroPhaseType) {
            "Focus" -> switchPomodoroPhaseType("Short Break")
            "Short Break" -> switchPomodoroPhaseType("Long Break")
            else -> switchPomodoroPhaseType("Focus")
        }
    }

    fun startPomodoroWork(seconds: Long = 1500L) {
        pomodoroTargetSeconds = seconds
        pomodoroSecondsRemaining = seconds
        pomodoroPhaseType = "Focus"
        pomodoroPhase = PomodoroPhase.WORK
        pomodoroRemainingMsWhenPaused = seconds * 1000L
        pomodoroTargetEndTimeMs = System.currentTimeMillis() + (seconds * 1000L)
        isPomodoroRunning = true
        activeAmbientTrack?.let { audioPlayer.playAmbient(it) }
        startTickerIfNeeded()
    }

    fun pausePomodoro() {
        if (!isPomodoroRunning) return
        val now = System.currentTimeMillis()
        pomodoroRemainingMsWhenPaused = max(0L, pomodoroTargetEndTimeMs - now)
        pomodoroSecondsRemaining = (pomodoroRemainingMsWhenPaused + 999L) / 1000L
        isPomodoroRunning = false
        notificationService.showPomodoroNotification(pomodoroPhaseType, formatTimerTime(pomodoroSecondsRemaining), false)
    }

    fun resumePomodoro() {
        if (isPomodoroRunning) return
        if (pomodoroRemainingMsWhenPaused <= 0L) {
            pomodoroRemainingMsWhenPaused = pomodoroTargetSeconds * 1000L
        }
        pomodoroSecondsRemaining = (pomodoroRemainingMsWhenPaused + 999L) / 1000L
        pomodoroTargetEndTimeMs = System.currentTimeMillis() + pomodoroRemainingMsWhenPaused
        isPomodoroRunning = true
        pomodoroPhase = if (pomodoroPhaseType == "Focus") PomodoroPhase.WORK else PomodoroPhase.BREAK
        activeAmbientTrack?.let { audioPlayer.playAmbient(it) }
        startTickerIfNeeded()
    }

    fun stopPomodoro() {
        isPomodoroRunning = false
        pomodoroPhase = PomodoroPhase.IDLE
        pomodoroPhaseType = "Focus"
        pomodoroTargetEndTimeMs = 0L
        pomodoroRemainingMsWhenPaused = 1500L * 1000L
        pomodoroSecondsRemaining = 1500L
        pomodoroTargetSeconds = 1500L
        audioPlayer.stopAmbient()
        notificationService.cancelPomodoroNotification()
    }

    fun startPomodoroBreak(seconds: Long = 300L) {
        pomodoroTargetSeconds = seconds
        pomodoroSecondsRemaining = seconds
        pomodoroPhaseType = "Short Break"
        pomodoroPhase = PomodoroPhase.BREAK
        pomodoroRemainingMsWhenPaused = seconds * 1000L
        pomodoroTargetEndTimeMs = System.currentTimeMillis() + (seconds * 1000L)
        isPomodoroRunning = true
        activeAmbientTrack?.let { audioPlayer.playAmbient(it) }
        startTickerIfNeeded()
    }

    fun completeWorkPhaseDemo() {
        // Immediate test trigger for Work -> Waiting Break confirmation gate
        pomodoroSecondsRemaining = 0L
        pomodoroRemainingMsWhenPaused = 0L
        pomodoroPhase = PomodoroPhase.WORK_COMPLETE_WAITING_BREAK
        isPomodoroRunning = false
        audioPlayer.playCompletionChime()
        notificationService.showPomodoroNotification("Focus", "00:00", false)
    }

    fun completeBreakPhaseDemo() {
        // Immediate test trigger for Break -> Waiting Work confirmation gate
        pomodoroSecondsRemaining = 0L
        pomodoroRemainingMsWhenPaused = 0L
        pomodoroPhase = PomodoroPhase.BREAK_COMPLETE_WAITING_WORK
        isPomodoroRunning = false
        audioPlayer.playCompletionChime()
        notificationService.showPomodoroNotification("Short Break", "00:00", false)
    }

    // ========================================================================
    // CENTRAL TICKER COROUTINE (INDEPENDENT OF UI LIFECYCLE)
    // ========================================================================
    private fun startTickerIfNeeded(forceRestart: Boolean = false) {
        synchronized(tickerLock) {
            if (!forceRestart && isTickerLoopRunning && tickerJob?.isActive == true) return
            if (!isStopwatchRunning && !isCountdownRunning && !isPomodoroRunning) return
            if (forceRestart) {
                tickerJob?.cancel()
            }

            isTickerLoopRunning = true
            lateinit var createdJob: Job
            createdJob = engineScope.launch(start = CoroutineStart.LAZY) {
                try {
                    var lastNotifSecond = 0L
                    while (isActive) {
                        val shouldContinue = synchronized(tickerLock) {
                            if (tickerJob !== createdJob) {
                                false
                            } else if (isStopwatchRunning || isCountdownRunning || isPomodoroRunning) {
                                true
                            } else {
                                isTickerLoopRunning = false
                                false
                            }
                        }
                        if (!shouldContinue) break

                        val now = System.currentTimeMillis()

                        // 1. Tick Stopwatch
                        if (isStopwatchRunning) {
                            stopwatchElapsedMs = stopwatchAccumulatedMs + (now - stopwatchStartEpochMs)
                        }

                        // 2. Tick Countdown (Continues into negative overtime after 0)
                        if (isCountdownRunning) {
                            val diffMs = countdownTargetEndTimeMs - now
                            if (diffMs <= 0L) {
                                isCountdownOvertime = true
                                val overtimeMs = now - countdownTargetEndTimeMs
                                countdownOvertimeSeconds = overtimeMs / 1000L
                                countdownRemainingSeconds = 0L
                                if (!hasPlayedCountdownCompletionChime) {
                                    hasPlayedCountdownCompletionChime = true
                                    playCompletionChimeAsync()
                                }
                            } else {
                                isCountdownOvertime = false
                                countdownOvertimeSeconds = 0L
                                countdownRemainingSeconds = (diffMs + 999L) / 1000L
                            }
                        }

                        // 3. Tick Pomodoro
                        if (isPomodoroRunning) {
                            val remMs = max(0L, pomodoroTargetEndTimeMs - now)
                            pomodoroSecondsRemaining = (remMs + 999L) / 1000L
                            if (remMs <= 0L) {
                                pomodoroSecondsRemaining = 0L
                                pomodoroRemainingMsWhenPaused = 0L
                                pomodoroPhase = if (pomodoroPhaseType == "Focus") {
                                    PomodoroPhase.WORK_COMPLETE_WAITING_BREAK
                                } else {
                                    PomodoroPhase.BREAK_COMPLETE_WAITING_WORK
                                }
                                isPomodoroRunning = false
                                playCompletionChimeAsync()
                                notificationService.showPomodoroNotification(pomodoroPhaseType, "00:00", false)
                            }
                        }

                        // 4. Update Notifications once per second
                        val currentSecond = now / 1000L
                        if (currentSecond != lastNotifSecond) {
                            lastNotifSecond = currentSecond
                            if (isStopwatchRunning) {
                                notificationService.showStopwatchNotification(formatStopwatchTime(stopwatchElapsedMs), stopwatchLaps.size, true)
                            }
                            if (isCountdownRunning) {
                                val displayTime = if (isCountdownOvertime) {
                                    formatCountdownOvertime(countdownOvertimeSeconds)
                                } else {
                                    formatTimerTime(countdownRemainingSeconds)
                                }
                                notificationService.showTimerNotification("Countdown", displayTime, true)
                            }
                            if (isPomodoroRunning) {
                                notificationService.showPomodoroNotification(pomodoroPhaseType, formatTimerTime(pomodoroSecondsRemaining), true)
                            }
                        }

                        val nextDelayMs = if (isStopwatchRunning) {
                            20L // 50 Hz needed for centisecond stopwatch display
                        } else {
                            // Align 1-second Countdown/Pomodoro ticks cleanly to second boundaries
                            var minBoundaryMs = 1000L
                            if (isCountdownRunning) {
                                val diffMs = countdownTargetEndTimeMs - now
                                val remToBoundary = if (diffMs > 0L) {
                                    ((diffMs - 1L) % 1000L) + 1L
                                } else {
                                    val overtimeMs = now - countdownTargetEndTimeMs
                                    1000L - (overtimeMs % 1000L)
                                }
                                if (remToBoundary < minBoundaryMs) minBoundaryMs = remToBoundary
                            }
                            if (isPomodoroRunning) {
                                val remMs = max(0L, pomodoroTargetEndTimeMs - now)
                                if (remMs > 0L) {
                                    val remToBoundary = ((remMs - 1L) % 1000L) + 1L
                                    if (remToBoundary < minBoundaryMs) minBoundaryMs = remToBoundary
                                }
                            }
                            minBoundaryMs.coerceIn(25L, 1000L)
                        }
                        delay(nextDelayMs)
                    }
                } finally {
                    synchronized(tickerLock) {
                        if (tickerJob === createdJob) {
                            isTickerLoopRunning = false
                            if (isStopwatchRunning || isCountdownRunning || isPomodoroRunning) {
                                startTickerIfNeeded()
                            }
                        }
                    }
                }
            }
            tickerJob = createdJob
            createdJob.start()
        }
    }

    fun formatStopwatchTime(totalMs: Long): String {
        val minutes = totalMs / 60000
        val seconds = (totalMs % 60000) / 1000
        val centis = (totalMs % 1000) / 10
        val mStr = if (minutes < 10) "0$minutes" else "$minutes"
        val sStr = if (seconds < 10) "0$seconds" else "$seconds"
        val cStr = if (centis < 10) "0$centis" else "$centis"
        return "$mStr:$sStr.$cStr"
    }

    fun formatTimerTime(secondsRemaining: Long): String {
        val mins = secondsRemaining / 60
        val secs = secondsRemaining % 60
        val mStr = if (mins < 10) "0$mins" else "$mins"
        val sStr = if (secs < 10) "0$secs" else "$secs"
        return "$mStr:$sStr"
    }

    fun formatCountdownOvertime(overtimeSeconds: Long): String {
        val hrs = overtimeSeconds / 3600
        val mins = (overtimeSeconds % 3600) / 60
        val secs = overtimeSeconds % 60
        val hStr = if (hrs < 10) "0$hrs" else "$hrs"
        val mStr = if (mins < 10) "0$mins" else "$mins"
        val sStr = if (secs < 10) "0$secs" else "$secs"
        return "-$hStr:$mStr:$sStr"
    }

    fun calculateProgressPermille(elapsedMs: Long, totalMs: Long): Int {
        if (totalMs <= 0L) return 0
        val clamped = elapsedMs.coerceIn(0L, totalMs)
        return ((clamped * 1000L) / totalMs).toInt().coerceIn(0, 1000)
    }

    internal fun isStopwatchUntouched(): Boolean =
        !isStopwatchRunning && stopwatchStartEpochMs == 0L && stopwatchAccumulatedMs == 0L &&
            stopwatchElapsedMs == 0L && stopwatchLaps.isEmpty()

    internal fun isPomodoroUntouched(): Boolean =
        !isPomodoroRunning && pomodoroPhase == PomodoroPhase.IDLE && pomodoroPhaseType == "Focus" &&
            pomodoroTargetSeconds == 1500L && pomodoroSecondsRemaining == 1500L &&
            pomodoroTargetEndTimeMs == 0L && pomodoroRemainingMsWhenPaused == 1500L * 1000L

    internal fun restoreStopwatchSnapshot(
        wasRunning: Boolean,
        startEpochMs: Long,
        accumulatedMs: Long,
        laps: List<LapRecord>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (!isStopwatchUntouched()) return
        stopwatchLaps = laps
        stopwatchAccumulatedMs = accumulatedMs.coerceAtLeast(0L)
        if (wasRunning && startEpochMs > 0L) {
            stopwatchStartEpochMs = startEpochMs
            stopwatchElapsedMs = max(0L, stopwatchAccumulatedMs + (nowMs - startEpochMs))
            isStopwatchRunning = true
            startTickerIfNeeded(forceRestart = true)
        } else {
            stopwatchStartEpochMs = 0L
            stopwatchElapsedMs = stopwatchAccumulatedMs
            isStopwatchRunning = false
        }
    }

    internal fun restoreCountdownSnapshot(
        wasRunning: Boolean,
        durationSeconds: Long,
        targetEndTimeMs: Long,
        remainingMsWhenPaused: Long,
        wasOvertime: Boolean,
        overtimeSeconds: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (!isCountdownIdle()) return
        val safeDuration = durationSeconds.coerceAtLeast(1L)
        countdownDurationSeconds = safeDuration
        if (wasRunning && targetEndTimeMs > 0L) {
            val diffMs = targetEndTimeMs - nowMs
            if (diffMs <= 0L) {
                isCountdownOvertime = true
                countdownOvertimeSeconds = (nowMs - targetEndTimeMs) / 1000L
                countdownRemainingSeconds = 0L
                hasPlayedCountdownCompletionChime = true
            } else {
                isCountdownOvertime = false
                countdownOvertimeSeconds = 0L
                countdownRemainingSeconds = (diffMs + 999L) / 1000L
                hasPlayedCountdownCompletionChime = false
            }
            countdownTargetEndTimeMs = targetEndTimeMs
            countdownRemainingMsWhenPaused = safeDuration * 1000L
            isCountdownRunning = true
            startTickerIfNeeded()
        } else {
            countdownTargetEndTimeMs = 0L
            countdownRemainingMsWhenPaused = remainingMsWhenPaused
            isCountdownOvertime = wasOvertime
            countdownOvertimeSeconds = if (wasOvertime) overtimeSeconds.coerceAtLeast(0L) else 0L
            countdownRemainingSeconds = if (wasOvertime) {
                0L
            } else {
                (max(0L, remainingMsWhenPaused) + 999L) / 1000L
            }
            hasPlayedCountdownCompletionChime = wasOvertime
            isCountdownRunning = false
        }
    }

    internal fun restorePomodoroSnapshot(
        wasRunning: Boolean,
        phase: PomodoroPhase,
        phaseType: String,
        targetSeconds: Long,
        targetEndTimeMs: Long,
        remainingMsWhenPaused: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (!isPomodoroUntouched()) return
        val safeTarget = targetSeconds.coerceAtLeast(1L)
        pomodoroPhaseType = phaseType
        pomodoroTargetSeconds = safeTarget
        if (wasRunning && targetEndTimeMs > 0L) {
            val remMs = max(0L, targetEndTimeMs - nowMs)
            if (remMs <= 0L) {
                pomodoroSecondsRemaining = 0L
                pomodoroRemainingMsWhenPaused = 0L
                pomodoroTargetEndTimeMs = 0L
                pomodoroPhase = if (phaseType == "Focus") {
                    PomodoroPhase.WORK_COMPLETE_WAITING_BREAK
                } else {
                    PomodoroPhase.BREAK_COMPLETE_WAITING_WORK
                }
                isPomodoroRunning = false
            } else {
                pomodoroPhase = phase
                pomodoroTargetEndTimeMs = targetEndTimeMs
                pomodoroSecondsRemaining = (remMs + 999L) / 1000L
                pomodoroRemainingMsWhenPaused = safeTarget * 1000L
                isPomodoroRunning = true
                startTickerIfNeeded()
            }
        } else {
            pomodoroPhase = phase
            pomodoroTargetEndTimeMs = 0L
            pomodoroRemainingMsWhenPaused = remainingMsWhenPaused.coerceAtLeast(0L)
            pomodoroSecondsRemaining = if (phase == PomodoroPhase.WORK_COMPLETE_WAITING_BREAK ||
                phase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK
            ) {
                0L
            } else {
                (max(0L, remainingMsWhenPaused) + 999L) / 1000L
            }
            isPomodoroRunning = false
        }
    }
}

/**
 * Multiplatform KeyDown/KeyUp anti-repeat guard for primary keyboard actions (e.g. Enter).
 * Ensures holding a physical key triggers at most once until the corresponding KeyUp (or reset)
 * is observed, and prevents duplicate execution across nested handlers sharing a guard instance.
 */
class EnterKeyPressGuard {
    var isPressed: Boolean = false
        private set

    /**
     * Records a KeyDown event. Returns true only on the initial physical press (edge transition
     * from released -> pressed); returns false for OS key-repeat events while held.
     */
    fun onKeyDown(): Boolean {
        if (isPressed) return false
        isPressed = true
        return true
    }

    /**
     * Records a KeyUp event, releasing the guard so the next physical press can trigger.
     */
    fun onKeyUp() {
        isPressed = false
    }

    /**
     * Resets the guard state (e.g., when a modal opens or focus/destination changes).
     */
    fun reset() {
        isPressed = false
    }
}
