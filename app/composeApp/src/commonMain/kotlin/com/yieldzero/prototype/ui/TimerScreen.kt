package com.yieldzero.prototype.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import com.yieldzero.design.components.ScrollableWheelPickerColumn
import com.yieldzero.design.components.YieldZeroModalBottomSheet
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.audio.AmbientTrack
import com.yieldzero.prototype.model.DateTimeUtils
import com.yieldzero.prototype.model.LocalAppSettings
import com.yieldzero.prototype.model.PomodoroPhase
import com.yieldzero.prototype.timing.TimerEngine

enum class TimerMode {
    COUNTDOWN,
    POMODORO
}

@Composable
fun TimerScreen(
    onBack: () -> Unit,
    desktopController: DesktopAppController? = null,
    isGlobalModalOpen: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val spacing = YieldZeroTheme.spacing
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    val motion = YieldZeroTheme.motion
    val appSettings = LocalAppSettings.current
    var timerMode by remember { mutableStateOf(TimerMode.COUNTDOWN) }

    fun toggleTimerMode() {
        timerMode = if (timerMode == TimerMode.COUNTDOWN) TimerMode.POMODORO else TimerMode.COUNTDOWN
    }

    val effectiveController = desktopController ?: remember { DesktopAppController() }

    DisposableEffect(effectiveController) {
        effectiveController.isTimerActive = true
        effectiveController.onToggleTimerMode = {
            toggleTimerMode()
        }
        effectiveController.onTriggerTimerPrimaryAction = {
            if (timerMode == TimerMode.COUNTDOWN) {
                TimerEngine.triggerCountdownPrimaryAction()
            } else {
                TimerEngine.triggerPomodoroPrimaryAction()
            }
        }
        onDispose {
            effectiveController.isTimerActive = false
            effectiveController.isSoundModalActive = false
            effectiveController.onTriggerTimerPrimaryAction = { false }
            effectiveController.resetEnterKeyState()
        }
    }

    // Countdown State bound to app-level TimerEngine singleton
    val countdownDurationSeconds = TimerEngine.countdownDurationSeconds
    val countdownRemainingSeconds = TimerEngine.countdownRemainingSeconds
    val isCountdownRunning = TimerEngine.isCountdownRunning
    val isCountdownOvertime = TimerEngine.isCountdownOvertime
    val countdownOvertimeSeconds = TimerEngine.countdownOvertimeSeconds

    // Pomodoro State bound to app-level TimerEngine singleton
    val pomodoroTargetSeconds = TimerEngine.pomodoroTargetSeconds
    val pomodoroSecondsRemaining = TimerEngine.pomodoroSecondsRemaining
    val pomodoroPhase = TimerEngine.pomodoroPhase
    val isPomodoroRunning = TimerEngine.isPomodoroRunning
    val pomodoroPhaseType = TimerEngine.pomodoroPhaseType

    // Sound State bound to app-level TimerEngine singleton
    val activeSoundTrack = TimerEngine.activeAmbientTrack
    var showSoundModal by remember { mutableStateOf(false) }

    SideEffect {
        effectiveController.isSoundModalActive = showSoundModal
        if (showSoundModal) {
            effectiveController.resetEnterKeyState()
        }
    }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(showSoundModal, isGlobalModalOpen, timerMode, isCountdownRunning, isPomodoroRunning, pomodoroPhase) {
        if (!showSoundModal && !isGlobalModalOpen && !effectiveController.isModalActive) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (showSoundModal) return@onPreviewKeyEvent false
                if (keyEvent.type == KeyEventType.KeyDown) {
                    val isAltTab = keyEvent.isAltPressed && keyEvent.key == Key.Tab
                    val isCtrlTab = (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.Tab
                    val isPlainTab = !keyEvent.isAltPressed && !keyEvent.isCtrlPressed && !keyEvent.isMetaPressed && !keyEvent.isShiftPressed && keyEvent.key == Key.Tab
                    if (isAltTab || isCtrlTab || isPlainTab) {
                        toggleTimerMode()
                        return@onPreviewKeyEvent true
                    }
                }
                effectiveController.handleComposeKeyEventForPrimaryAction(keyEvent)
            }
            .background(colors.background)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val outerHorizontalPadding = if (maxWidth >= 840.dp) spacing.space6 else spacing.space4
            val isCompactHeight = maxHeight < 620.dp
            val dialSize = if (isCompactHeight) 200.dp else 240.dp

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 960.dp)
                    .fillMaxWidth()
                    .padding(horizontal = outerHorizontalPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            Spacer(modifier = Modifier.height(spacing.space2))

            // Top Header: Back button + Mode Switcher Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(spacing.minTouchTarget)) {
                    Icon(
                        imageVector = YieldZeroIconVectors.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(iconSizes.standard)
                    )
                }

                // Two Mode Switcher Pills
                Row(
                    modifier = Modifier
                        .clip(shapes.pill)
                        .background(colors.surface2)
                        .padding(spacing.spaceMicro)
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = spacing.minTouchTarget, minHeight = 44.dp)
                            .clip(shapes.pill)
                            .background(if (timerMode == TimerMode.COUNTDOWN) colors.surface3 else Color.Transparent)
                            .clickable { timerMode = TimerMode.COUNTDOWN }
                            .padding(horizontal = spacing.space3, vertical = spacing.space2),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Timer",
                            color = if (timerMode == TimerMode.COUNTDOWN) colors.textPrimary else colors.textSecondary,
                            style = typography.buttonCompact,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = spacing.minTouchTarget, minHeight = 44.dp)
                            .clip(shapes.pill)
                            .background(if (timerMode == TimerMode.POMODORO) colors.surface3 else Color.Transparent)
                            .clickable { timerMode = TimerMode.POMODORO }
                            .padding(horizontal = spacing.space3, vertical = spacing.space2),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Pomodoro",
                            color = if (timerMode == TimerMode.POMODORO) colors.textPrimary else colors.textSecondary,
                            style = typography.buttonCompact,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Ambient Sound Shortcut Icon
                IconButton(
                    onClick = { showSoundModal = true },
                    modifier = Modifier.size(spacing.minTouchTarget)
                ) {
                    Icon(
                        imageVector = if (activeSoundTrack != null) YieldZeroIconVectors.VolumeUp else YieldZeroIconVectors.VolumeOff,
                        contentDescription = "Sound Library",
                        tint = if (activeSoundTrack != null) colors.accent else colors.textTertiary,
                        modifier = Modifier.size(iconSizes.standard)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) spacing.space4 else spacing.space6))

            if (timerMode == TimerMode.COUNTDOWN) {
                // -------------------------------------------------------------
                // COUNTDOWN MODE (cooldown2.jpg)
                // -------------------------------------------------------------
                val hours = (countdownDurationSeconds / 3600).toInt()
                val minutes = ((countdownDurationSeconds % 3600) / 60).toInt()
                val seconds = (countdownDurationSeconds % 60).toInt()

                if (TimerEngine.isCountdownIdle()) {
                    // Samsung-style 3-Column Time Wheel Picker
                    SamsungTimeWheelPicker(
                        hours = hours,
                        minutes = minutes,
                        seconds = seconds,
                        onTimeChange = { h, m, s ->
                            val total = (h * 3600L) + (m * 60L) + s.toLong()
                            TimerEngine.setCountdownDuration(total.coerceAtLeast(1L))
                        }
                    )

                    Spacer(modifier = Modifier.height(spacing.space6))

                    // Preset Chips Row (cooldown2.jpg)
                    val presets = listOf(
                        "Power Nap" to 1200L,
                        "Work" to 1500L,
                        "Break" to 300L,
                        "Quick" to 600L
                    )

                    Row(
                        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                    ) {
                        presets.forEach { (label, secs) ->
                            val isSelected = (countdownDurationSeconds == secs)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = spacing.minTouchTarget)
                                    .clip(shapes.small)
                                    .background(if (isSelected) colors.accentMuted else colors.surface1)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) colors.accent else colors.divider,
                                        shape = shapes.small
                                    )
                                    .clickable {
                                        TimerEngine.setCountdownDuration(secs)
                                    }
                                    .padding(horizontal = spacing.space2, vertical = spacing.space2),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) colors.textPrimary else colors.textSecondary,
                                    style = typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    // Active Running Countdown Ring View (or Overtime View)
                    val displayStr: String
                    val progress: Float

                    if (isCountdownOvertime) {
                        displayStr = TimerEngine.formatCountdownOvertime(countdownOvertimeSeconds)
                        progress = 1f
                    } else {
                        val remH = (countdownRemainingSeconds / 3600).toInt()
                        val remM = ((countdownRemainingSeconds % 3600) / 60).toInt()
                        val remS = (countdownRemainingSeconds % 60).toInt()

                        displayStr = if (remH > 0) {
                            val hStr = if (remH < 10) "0$remH" else "$remH"
                            val mStr = if (remM < 10) "0$remM" else "$remM"
                            val sStr = if (remS < 10) "0$remS" else "$remS"
                            "$hStr:$mStr:$sStr"
                        } else {
                            val mStr = if (remM < 10) "0$remM" else "$remM"
                            val sStr = if (remS < 10) "0$remS" else "$remS"
                            "$mStr:$sStr"
                        }

                        progress = if (countdownDurationSeconds > 0) {
                            countdownRemainingSeconds.toFloat() / countdownDurationSeconds.toFloat()
                        } else 0f
                    }

                    val motion = YieldZeroTheme.motion
                    val animatedProgress by animateFloatAsState(
                        targetValue = progress,
                        animationSpec = motion.progressSweepSpec
                    )

                    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                    val countdownStyle = if (fontScale >= 1.5f) {
                        typography.timerMedium
                    } else if (isCountdownOvertime) {
                        typography.timerLarge.copy(fontSize = 38.sp, lineHeight = 46.sp)
                    } else {
                        typography.timerLarge.copy(fontSize = 48.sp, lineHeight = 56.sp)
                    }

                    Box(
                        modifier = Modifier.size(dialSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 5.dp.toPx()
                            val diameter = size.minDimension - strokeWidth
                            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)

                            // Track Ring
                            drawArc(
                                color = colors.surface3,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = strokeWidth)
                            )

                            // Active Progress Arc (Overtime shows warning/accent colored ring)
                            drawArc(
                                color = if (isCountdownOvertime) colors.danger else colors.accent,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (isCountdownOvertime) {
                                Text(
                                    text = "OVERTIME",
                                    color = colors.danger,
                                    style = typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(spacing.space1))
                            }
                            Text(
                                text = displayStr,
                                color = if (isCountdownOvertime) colors.danger else colors.textPrimary,
                                style = countdownStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isCountdownRunning && !isCountdownOvertime && TimerEngine.countdownTargetEndTimeMs > 0L) {
                                Spacer(modifier = Modifier.height(spacing.space1))
                                Text(
                                    text = "Ends at ${DateTimeUtils.formatEpochTimeForDisplay(TimerEngine.countdownTargetEndTimeMs, appSettings.is24Hour)}",
                                    color = colors.textTertiary,
                                    style = typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Circular Bottom Action Buttons (cooldown2.jpg)
                if (TimerEngine.isCountdownIdle()) {
                    // Single Centered Start Button
                    Box(
                        modifier = Modifier
                            .size(spacing.space12 + spacing.space8)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable { TimerEngine.triggerCountdownPrimaryAction() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Start",
                            color = colors.textInverse,
                            style = typography.button,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    // Cancel & Pause / Resume Button Pair
                    Row(
                        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Cancel Button
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(colors.surface3)
                                .clickable {
                                    TimerEngine.resetCountdown()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                color = colors.textPrimary,
                                style = typography.buttonCompact,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Pause / Resume Button
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(if (isCountdownRunning) colors.dangerMuted else colors.accent)
                                .clickable {
                                    TimerEngine.triggerCountdownPrimaryAction()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCountdownRunning) "Pause" else "Resume",
                                color = if (isCountdownRunning) colors.danger else colors.textInverse,
                                style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) spacing.space6 else spacing.space8))

            } else {
                // -------------------------------------------------------------
                // POMODORO MODE (Pomodoro2.jpg)
                // -------------------------------------------------------------
                // Phase Selector Trigger: "Focus >"
                Row(
                    modifier = Modifier
                        .defaultMinSize(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                        .clip(shapes.small)
                        .clickable {
                            if (!isPomodoroRunning) {
                                when (pomodoroPhaseType) {
                                    "Focus" -> TimerEngine.setPomodoroPhase("Short Break", 300L)
                                    "Short Break" -> TimerEngine.setPomodoroPhase("Long Break", 900L)
                                    else -> TimerEngine.setPomodoroPhase("Focus", 1500L)
                                }
                            }
                        }
                        .padding(horizontal = spacing.space3, vertical = spacing.space2),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                ) {
                    Text(
                        text = pomodoroPhaseType,
                        color = colors.textPrimary,
                        style = typography.screenTitle.copy(fontSize = 20.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = YieldZeroIconVectors.ChevronRight,
                        contentDescription = "Switch Phase",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(iconSizes.small)
                    )
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) spacing.space3 else spacing.space6))

                // Large Thin Circular Progress Ring (Pomodoro2.jpg)
                val mins = pomodoroSecondsRemaining / 60
                val secs = pomodoroSecondsRemaining % 60
                val timeFormatted = (if (mins < 10) "0$mins" else "$mins") + ":" + (if (secs < 10) "0$secs" else "$secs")

                val pomoProgress = if (pomodoroTargetSeconds > 0) {
                    pomodoroSecondsRemaining.toFloat() / pomodoroTargetSeconds.toFloat()
                } else 0f

                val animatedPomoProgress by animateFloatAsState(
                    targetValue = pomoProgress,
                    animationSpec = motion.progressSweepSpec
                )

                val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val pomoStyle = if (fontScale >= 1.5f) {
                    typography.timerMedium
                } else {
                    typography.timerLarge.copy(fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier.size(dialSize),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 3.dp.toPx()
                        val diameter = size.minDimension - strokeWidth
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)

                        // Thin White / Track Circle
                        drawArc(
                            color = colors.surface3,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokeWidth)
                        )

                        // Dynamic Arc (Buttery smooth continuous sweep animation - Phase 9 Motion)
                        drawArc(
                            color = colors.accent,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedPomoProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = timeFormatted,
                            color = colors.textPrimary,
                            style = pomoStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isPomodoroRunning && TimerEngine.pomodoroTargetEndTimeMs > 0L) {
                            Spacer(modifier = Modifier.height(spacing.space1))
                            Text(
                                text = "Ends at ${DateTimeUtils.formatEpochTimeForDisplay(TimerEngine.pomodoroTargetEndTimeMs, appSettings.is24Hour)}",
                                color = colors.textTertiary,
                                style = typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) spacing.space3 else spacing.space4))

                // Ambient Sound Indicator Pill (48dp touch target wrapper)
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                        .clickable { showSoundModal = true },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(shapes.medium)
                            .background(colors.surface2)
                            .border(1.dp, colors.borderSubtle, shapes.medium)
                            .padding(horizontal = spacing.space3, vertical = spacing.space2)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                        ) {
                            Icon(
                                imageVector = if (activeSoundTrack != null) YieldZeroIconVectors.VolumeUp else YieldZeroIconVectors.VolumeOff,
                                contentDescription = "Sound",
                                tint = if (activeSoundTrack != null) colors.accent else colors.textTertiary,
                                modifier = Modifier.size(iconSizes.micro)
                            )
                            Text(
                                text = when (activeSoundTrack) {
                                    AmbientTrack.CLOCK -> "Clock"
                                    AmbientTrack.STORM -> "Storm"
                                    else -> "Sound Off"
                                },
                                color = if (activeSoundTrack != null) colors.textPrimary else colors.textTertiary,
                                style = typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Manual Phase Confirmation Dialog / Banner when expired
                if (pomodoroPhase == PomodoroPhase.WORK_COMPLETE_WAITING_BREAK) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 480.dp)
                            .fillMaxWidth()
                            .clip(shapes.medium)
                            .background(colors.surface2)
                            .border(1.dp, colors.accent, shapes.medium)
                            .padding(spacing.space4),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Focus Complete",
                            color = colors.textPrimary,
                            style = typography.quadrantTitle.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(spacing.space3))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(spacing.minTouchTarget)
                                .clip(shapes.pill)
                                .background(colors.accent)
                                .clickable {
                                    TimerEngine.startPomodoroBreak(300L)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Start Break",
                                color = colors.textInverse,
                                style = typography.button,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(if (isCompactHeight) spacing.space6 else spacing.space8))
                } else if (pomodoroPhase == PomodoroPhase.BREAK_COMPLETE_WAITING_WORK) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 480.dp)
                            .fillMaxWidth()
                            .clip(shapes.medium)
                            .background(colors.surface2)
                            .border(1.dp, colors.accent, shapes.medium)
                            .padding(spacing.space4),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Break Complete",
                            color = colors.textPrimary,
                            style = typography.quadrantTitle.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(spacing.space3))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(spacing.minTouchTarget)
                                .clip(shapes.pill)
                                .background(colors.accent)
                                .clickable {
                                    TimerEngine.startPomodoroWork(1500L)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Start Focus",
                                color = colors.textInverse,
                                style = typography.button,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(if (isCompactHeight) spacing.space6 else spacing.space8))
                } else {
                    if (TimerEngine.isPomodoroSessionActiveOrPaused()) {
                        Row(
                            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Stop Button
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(colors.surface3)
                                    .clickable { TimerEngine.stopPomodoro() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Stop",
                                    color = colors.textPrimary,
                                    style = typography.buttonCompact,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Pause / Resume Button
                            Box(
                                modifier = Modifier
                                    .width(160.dp)
                                    .height(52.dp)
                                    .clip(shapes.pill)
                                    .background(if (isPomodoroRunning) colors.dangerMuted else colors.accent)
                                    .clickable {
                                        TimerEngine.triggerPomodoroPrimaryAction()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isPomodoroRunning) "Pause" else "Resume",
                                    color = if (isPomodoroRunning) colors.danger else colors.textInverse,
                                    style = typography.button,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        // Single Centered Start Button (Pomodoro2.jpg)
                        Box(
                            modifier = Modifier
                                .width(200.dp)
                                .height(52.dp)
                                .clip(shapes.pill)
                                .background(colors.accent)
                                .clickable {
                                    TimerEngine.triggerPomodoroPrimaryAction()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Start",
                                color = colors.textInverse,
                                style = typography.button,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) spacing.space6 else spacing.space8))
                }
            }
        }
        }

        // Ambient Sound Selection Modal (Smooth slide-in/slide-out with scrim fade - Phase 9 Motion)
        YieldZeroModalBottomSheet(
            visible = showSoundModal,
            onDismiss = { showSoundModal = false },
            scrimAlpha = 0.75f
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .clip(shapes.large)
                        .background(colors.surface2)
                        .clickable(enabled = false) {}
                        .padding(
                            start = spacing.space4,
                            top = spacing.space4,
                            end = spacing.space4,
                            bottom = spacing.space6
                        )
                ) {
                    // Consistent grab handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(spacing.space8)
                            .height(spacing.space1)
                            .clip(shapes.pill)
                            .background(colors.surface3)
                    )

                    Spacer(modifier = Modifier.height(spacing.space3))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ambient Sound",
                            color = colors.textPrimary,
                            style = typography.sectionHeading,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showSoundModal = false }) {
                            Icon(YieldZeroIconVectors.Close, contentDescription = "Close", tint = colors.textPrimary, modifier = Modifier.size(iconSizes.standard))
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space3))

                    // Option 1: Clock (realistic ticking)
                    val isClockSelected = (activeSoundTrack == AmbientTrack.CLOCK)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = spacing.minTouchTarget)
                            .clip(shapes.medium)
                            .background(if (isClockSelected) colors.accentMuted else colors.surface1)
                            .border(
                                width = 1.dp,
                                color = if (isClockSelected) colors.accent else colors.divider,
                                shape = shapes.medium
                            )
                            .clickable {
                                TimerEngine.selectAmbientSound(AmbientTrack.CLOCK)
                                showSoundModal = false
                            }
                            .padding(horizontal = spacing.space4, vertical = spacing.space3)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space3)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Clock",
                                    color = if (isClockSelected) colors.accent else colors.textPrimary,
                                    style = typography.bodyPrimaryMedium
                                )
                                Spacer(modifier = Modifier.height(spacing.spaceMicro))
                                Text(
                                    text = "Mechanical clock tick",
                                    color = colors.textSecondary,
                                    style = typography.labelMedium
                                )
                            }
                            if (isClockSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(spacing.space2)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space2))

                    // Option 2: Storm (convincing rain/thunder)
                    val isStormSelected = (activeSoundTrack == AmbientTrack.STORM)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = spacing.minTouchTarget)
                            .clip(shapes.medium)
                            .background(if (isStormSelected) colors.accentMuted else colors.surface1)
                            .border(
                                width = 1.dp,
                                color = if (isStormSelected) colors.accent else colors.divider,
                                shape = shapes.medium
                            )
                            .clickable {
                                TimerEngine.selectAmbientSound(AmbientTrack.STORM)
                                showSoundModal = false
                            }
                            .padding(horizontal = spacing.space4, vertical = spacing.space3)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space3)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Storm",
                                    color = if (isStormSelected) colors.accent else colors.textPrimary,
                                    style = typography.bodyPrimaryMedium
                                )
                                Spacer(modifier = Modifier.height(spacing.spaceMicro))
                                Text(
                                    text = "Thunder and heavy rain",
                                    color = colors.textSecondary,
                                    style = typography.labelMedium
                                )
                            }
                            if (isStormSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(spacing.space2)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space2))

                    // Option 3: Sound Off (stops audio, clears selection, silence)
                    val isSoundOffSelected = (activeSoundTrack == null)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = spacing.minTouchTarget)
                            .clip(shapes.medium)
                            .background(if (isSoundOffSelected) colors.accentMuted else colors.surface1)
                            .border(
                                width = 1.dp,
                                color = if (isSoundOffSelected) colors.accent else colors.divider,
                                shape = shapes.medium
                            )
                            .clickable {
                                TimerEngine.selectAmbientSound(null)
                                showSoundModal = false
                            }
                            .padding(horizontal = spacing.space4, vertical = spacing.space3)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space3)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sound Off",
                                    color = if (isSoundOffSelected) colors.accent else colors.textPrimary,
                                    style = typography.bodyPrimaryMedium
                                )
                                Spacer(modifier = Modifier.height(spacing.spaceMicro))
                                Text(
                                    text = "Sound Off",
                                    color = colors.textSecondary,
                                    style = typography.labelMedium
                                )
                            }
                            if (isSoundOffSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(spacing.space2)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

/**
 * 3-Column Time Wheel Picker matching cooldown2.jpg
 * Above: Muted grey previous numbers
 * Middle: Large white bold digits with lavender 'h', 'm', 's' indicators and subtle horizontal dividers
 * Below: Muted grey next numbers
 */
@Composable
private fun SamsungTimeWheelPicker(
    hours: Int,
    minutes: Int,
    seconds: Int,
    onTimeChange: (h: Int, m: Int, s: Int) -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    Row(
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.space4, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SamsungWheelColumn(
            value = hours,
            range = 0..23,
            unit = "h",
            onValueSelected = { onTimeChange(it, minutes, seconds) }
        )

        SamsungWheelColumn(
            value = minutes,
            range = 0..59,
            unit = "m",
            onValueSelected = { onTimeChange(hours, it, seconds) }
        )

        SamsungWheelColumn(
            value = seconds,
            range = 0..59,
            unit = "s",
            onValueSelected = { onTimeChange(hours, minutes, it) }
        )
    }
}

@Composable
private fun SamsungWheelColumn(
    value: Int,
    range: IntRange,
    unit: String,
    onValueSelected: (Int) -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale

    ScrollableWheelPickerColumn(
        value = value,
        range = range,
        onValueSelected = onValueSelected,
        itemHeight = spacing.calendarCellHeight,
        unitLabel = unit,
        selectedTextStyle = if (fontScale >= 1.5f) {
            typography.timerDial.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")
        } else {
            typography.timerMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
        },
        adjacentTextStyle = (if (fontScale >= 1.5f) typography.sectionHeading else typography.timerDial).copy(
            fontWeight = FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
            fontFeatureSettings = "tnum"
        ),
        unitTextStyle = typography.dialogTitle,
        selectedTextColor = colors.textPrimary,
        adjacentTextColor = colors.textTertiary,
        unitTextColor = colors.accent,
        centerHighlightColor = colors.surface2,
        centerHighlightBorderColor = colors.borderSubtle,
        centerHighlightShape = shapes.small,
        modifier = Modifier.width(88.dp)
    )
}
