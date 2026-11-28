package com.yieldzero.prototype.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.*
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.model.LapRecord
import com.yieldzero.prototype.timing.TimerEngine
import kotlin.math.cos
import kotlin.math.sin

/**
 * Precision Stopwatch matching Samsung dial references (stopwatch2.1.jpg, stopwatch2.2.jpg).
 *
 * Core Fixes & Features:
 * 1. High-precision monotonic elapsed time engine using System.nanoTime().
 *    Advancing visibly in real-time down to hundredths of a second (MM:SS.CC).
 * 2. Samsung-style circular dial with 60 radial ticks, inner charcoal face, and rotating hand.
 * 3. Two circular bottom buttons:
 *    - Left: Lap (disabled in idle, active in running, Reset when paused).
 *    - Right: Start (indigo/lavender in idle) / Stop (dark red in running).
 * 4. Atmospheric indigo/purple central glow on AMOLED #000000.
 * 5. Lap split recording and tabular listing.
 */
@Composable
fun StopwatchScreen(
    onBack: () -> Unit,
    desktopController: DesktopAppController? = null,
    isGlobalModalOpen: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val spacing = YieldZeroTheme.spacing
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val isRunning = TimerEngine.isStopwatchRunning
    val elapsedMs = TimerEngine.stopwatchElapsedMs
    val laps = TimerEngine.stopwatchLaps
    var showMenu by remember { mutableStateOf(false) }

    fun formatElapsed(totalMs: Long): String {
        return TimerEngine.formatStopwatchTime(totalMs)
    }

    val effectiveController = desktopController ?: remember { DesktopAppController() }

    DisposableEffect(effectiveController) {
        effectiveController.isStopwatchActive = true
        effectiveController.onTriggerStopwatchPrimaryAction = {
            TimerEngine.triggerStopwatchPrimaryAction()
        }
        onDispose {
            effectiveController.isStopwatchActive = false
            effectiveController.isStopwatchMenuActive = false
            effectiveController.onTriggerStopwatchPrimaryAction = { false }
            effectiveController.resetEnterKeyState()
        }
    }

    SideEffect {
        effectiveController.isStopwatchMenuActive = showMenu
        if (showMenu) {
            effectiveController.resetEnterKeyState()
        }
    }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(showMenu, isGlobalModalOpen, isRunning) {
        if (!showMenu && !isGlobalModalOpen && !effectiveController.isModalActive) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (showMenu) return@onPreviewKeyEvent false
                effectiveController.handleComposeKeyEventForPrimaryAction(keyEvent)
            }
            .background(colors.background)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val outerHorizontalPadding = if (maxWidth >= 840.dp) spacing.space6 else spacing.space4
            val isCompactHeight = maxHeight < 640.dp
            val isConstrainedWithLaps = laps.isNotEmpty() && maxHeight < 720.dp

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 960.dp)
                    .fillMaxWidth()
                    .padding(horizontal = outerHorizontalPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            Spacer(modifier = Modifier.height(spacing.space2))

            // Minimal Top Bar: Back button on left + 3-Dots on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(spacing.minTouchTarget)) {
                    Icon(
                        imageVector = YieldZeroIconVectors.ArrowBack,
                        contentDescription = "Back to Tools",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(iconSizes.standard)
                    )
                }

                Box {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(spacing.minTouchTarget)) {
                        Icon(
                            imageVector = YieldZeroIconVectors.MoreVert,
                            contentDescription = "Menu",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(colors.surface3)
                    ) {
                        DropdownMenuItem(onClick = {
                            showMenu = false
                            TimerEngine.resetStopwatch()
                        }) {
                            Text("Reset Stopwatch", color = colors.textPrimary, style = typography.bodySecondary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight || laps.isNotEmpty()) spacing.space3 else spacing.space6))

            // -----------------------------------------------------------------
            // Samsung Stopwatch Circular Dial
            // -----------------------------------------------------------------
            val dialSize = if (isConstrainedWithLaps) 216.dp else 280.dp
            val dialTickMajorColor = colors.textPrimary.copy(alpha = 0.85f)
            val dialTickMinorColor = colors.textTertiary.copy(alpha = 0.35f)
            val dialFaceColor = colors.surface2
            val dialAccentColor = colors.accent

            Box(
                modifier = Modifier
                    .size(dialSize)
                    .padding(spacing.space2),
                contentAlignment = Alignment.Center
            ) {
                // Cached static dial background (60 ticks + inner charcoal face), avoiding trig per 20ms frame
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.width / 2f - 4.dp.toPx()
                            val majorLen = 10.dp.toPx()
                            val minorLen = 5.dp.toPx()
                            val majorStroke = 2.dp.toPx()
                            val minorStroke = 1.2.dp.toPx()
                            val innerRadius = radius * 0.74f

                            val starts = Array(60) { i ->
                                val angleRad = Math.toRadians(((i * 6f) - 90f).toDouble())
                                val len = if (i % 5 == 0) majorLen else minorLen
                                Offset(
                                    (center.x + (radius - len) * cos(angleRad)).toFloat(),
                                    (center.y + (radius - len) * sin(angleRad)).toFloat()
                                )
                            }
                            val ends = Array(60) { i ->
                                val angleRad = Math.toRadians(((i * 6f) - 90f).toDouble())
                                Offset(
                                    (center.x + radius * cos(angleRad)).toFloat(),
                                    (center.y + radius * sin(angleRad)).toFloat()
                                )
                            }

                            onDrawBehind {
                                for (i in 0 until 60) {
                                    val isMajor = (i % 5 == 0)
                                    drawLine(
                                        color = if (isMajor) dialTickMajorColor else dialTickMinorColor,
                                        start = starts[i],
                                        end = ends[i],
                                        strokeWidth = if (isMajor) majorStroke else minorStroke,
                                        cap = StrokeCap.Round
                                    )
                                }
                                drawCircle(
                                    color = dialFaceColor,
                                    radius = innerRadius,
                                    center = center
                                )
                            }
                        }
                )

                // Dynamic Rotating Hand + Center Pin only
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.width / 2f - 4.dp.toPx()
                    val handAngleDeg = ((elapsedMs % 60000L) * 360f / 60000f) - 90f
                    val handAngleRad = Math.toRadians(handAngleDeg.toDouble())
                    val handLength = radius - 6.dp.toPx()

                    val handTipX = (center.x + handLength * cos(handAngleRad)).toFloat()
                    val handTipY = (center.y + handLength * sin(handAngleRad)).toFloat()

                    drawLine(
                        color = dialAccentColor,
                        start = center,
                        end = Offset(handTipX, handTipY),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    drawCircle(
                        color = dialAccentColor,
                        radius = 4.dp.toPx(),
                        center = center
                    )
                }

                // Central Large Digital Readout: 00:00.00 (shifted above center pin)
                val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val stopwatchStyle = if (fontScale >= 1.5f) {
                    typography.timerMedium.copy(fontSize = 24.sp, lineHeight = 30.sp)
                } else {
                    typography.timerDial
                }
                Text(
                    text = formatElapsed(elapsedMs),
                    color = colors.textPrimary,
                    style = stopwatchStyle,
                    modifier = Modifier.padding(bottom = if (isConstrainedWithLaps) spacing.space8 else spacing.space12)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // -----------------------------------------------------------------
            // Circular Bottom Buttons (Exact Match to stopwatch2.1 / 2.2)
            // -----------------------------------------------------------------
            Row(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(horizontal = spacing.space6),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Button: Lap / Reset
                val isLapEnabled = isRunning || elapsedMs > 0L
                val leftButtonText = if (isRunning) "Lap" else if (elapsedMs > 0L) "Reset" else "Lap"
                val leftButtonBg = if (isLapEnabled) colors.surface3 else colors.surface2
                val leftButtonTextCol = if (isLapEnabled) colors.textPrimary else colors.textDisabled

                Box(
                    modifier = Modifier
                        .size(spacing.space12 + spacing.space8)
                        .clip(CircleShape)
                        .background(leftButtonBg)
                        .clickable(enabled = isLapEnabled) {
                            if (isRunning) {
                                TimerEngine.recordLap()
                            } else {
                                TimerEngine.resetStopwatch()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = leftButtonText,
                        color = leftButtonTextCol,
                        style = typography.button,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right Button: Start / Stop / Resume
                val rightButtonBg = if (isRunning) {
                    colors.dangerMuted
                } else {
                    colors.accent
                }
                val rightButtonTextCol = if (isRunning) colors.danger else colors.textInverse
                val rightButtonText = if (isRunning) "Stop" else if (elapsedMs > 0L) "Resume" else "Start"

                Box(
                    modifier = Modifier
                        .size(spacing.space12 + spacing.space8)
                        .clip(CircleShape)
                        .background(rightButtonBg)
                        .clickable {
                            if (isRunning) {
                                TimerEngine.pauseStopwatch()
                            } else {
                                TimerEngine.startStopwatch()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = rightButtonText,
                        color = rightButtonTextCol,
                        style = typography.button,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Lap Splits Table (if laps exist)
            if (laps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(spacing.space4))

                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 96.dp, max = 200.dp)
                        .padding(horizontal = spacing.space2),
                    contentPadding = PaddingValues(bottom = spacing.space3),
                    verticalArrangement = Arrangement.spacedBy(spacing.space1)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.space1),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("LAP", color = colors.textTertiary, style = typography.tabularMono.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                            Text("SPLIT DURATION", color = colors.textTertiary, style = typography.tabularMono.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            Text("TOTAL TIME", color = colors.textTertiary, style = typography.tabularMono.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                        }
                    }

                    items(laps, key = { it.lapIndex }) { lap ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.space1),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Lap ${lap.lapIndex}",
                                color = colors.textSecondary,
                                style = typography.tabularMono,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Start
                            )
                            Text(
                                text = formatElapsed(lap.splitDurationMs),
                                color = colors.accent,
                                style = typography.tabularMono,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = formatElapsed(lap.totalElapsedMs),
                                color = colors.textPrimary,
                                style = typography.tabularMono.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(spacing.space8))
            }
        }
        }
    }
}
