package com.yieldzero.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yieldzero.design.theme.YieldZeroTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Scroll-Wheel Selection Component for Hours, Minutes, and Seconds.
 *
 * Strict Design Constraints:
 * 1. AMOLED #000000 Canvas with Surface 2/3 selection indicator.
 * 2. Tabular numerals with zero horizontal digit jitter.
 * 3. Minimum 48dp touch target for touch and desktop accessibility.
 * 4. Supports direct tap on adjacent numbers and up/down steppers.
 */
@Composable
fun YieldZeroTimeWheelPicker(
    hours: Int,
    minutes: Int,
    seconds: Int,
    onTimeChange: (h: Int, m: Int, s: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.medium)
            .background(colors.surface2)
            .border(1.dp, colors.divider, shapes.medium)
            .padding(vertical = spacing.space4, horizontal = spacing.space3),
        horizontalArrangement = Arrangement.spacedBy(spacing.space2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Hours Column (0..23)
        SingleWheelColumn(
            label = "HOURS",
            value = hours,
            range = 0..23,
            onValueSelected = { onTimeChange(it, minutes, seconds) }
        )

        Text(
            text = ":",
            style = typography.timerDial,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = spacing.space4)
        )

        // Minutes Column (0..59)
        SingleWheelColumn(
            label = "MINUTES",
            value = minutes,
            range = 0..59,
            onValueSelected = { onTimeChange(hours, it, seconds) }
        )

        Text(
            text = ":",
            style = typography.timerDial,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = spacing.space4)
        )

        // Seconds Column (0..59)
        SingleWheelColumn(
            label = "SECONDS",
            value = seconds,
            range = 0..59,
            onValueSelected = { onTimeChange(hours, minutes, it) }
        )
    }
}

/**
 * Reusable circular scrollable snap-wheel column for timer durations (Hours / Minutes / Seconds).
 * Supports touch drag/fling, trackpad/mouse-wheel scroll, mouse vertical drag on desktop,
 * and tapping above/below adjacent items with smooth snapping.
 */
@Composable
fun ScrollableWheelPickerColumn(
    value: Int,
    range: IntRange,
    onValueSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 52.dp,
    unitLabel: String? = null,
    selectedTextStyle: TextStyle = YieldZeroTheme.typography.timerMedium.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    ),
    adjacentTextStyle: TextStyle = YieldZeroTheme.typography.timerDial.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum"
    ),
    unitTextStyle: TextStyle = YieldZeroTheme.typography.dialogTitle,
    selectedTextColor: Color = YieldZeroTheme.colors.textPrimary,
    adjacentTextColor: Color = YieldZeroTheme.colors.textTertiary,
    unitTextColor: Color = YieldZeroTheme.colors.accent,
    centerHighlightColor: Color = YieldZeroTheme.colors.surface2,
    centerHighlightBorderColor: Color = YieldZeroTheme.colors.borderSubtle,
    centerHighlightShape: Shape = YieldZeroTheme.shapes.small
) {
    val count = (range.last - range.first + 1).coerceAtLeast(1)
    val repeatCycles = 400
    val virtualCount = count * repeatCycles
    val midCycleStart = (repeatCycles / 2) * count

    fun modIndex(idx: Int): Int = ((idx % count) + count) % count
    fun valueAt(idx: Int): Int = range.first + modIndex(idx)
    fun targetOffsetFor(v: Int): Int = (v - range.first).coerceIn(0, count - 1)

    val initialCenterIdx = midCycleStart + targetOffsetFor(value)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (initialCenterIdx - 1).coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = 0
    )
    val snapFlingBehavior = rememberSnapFlingBehavior(
        lazyListState = listState,
        snapPosition = SnapPosition.Center
    )
    val coroutineScope = rememberCoroutineScope()

    val latestValue by rememberUpdatedState(value)
    val latestOnValueSelected by rememberUpdatedState(onValueSelected)
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    val centeredVirtualIndex by remember(virtualCount) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                (listState.firstVisibleItemIndex + 1).coerceIn(0, virtualCount - 1)
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visibleItems.minByOrNull { info ->
                    abs((info.offset + info.size / 2) - viewportCenter)
                }?.index ?: (listState.firstVisibleItemIndex + 1).coerceIn(0, virtualCount - 1)
            }
        }
    }

    // Report scrolled selection changes to caller; recenter virtual index when near edges & idle
    LaunchedEffect(listState, range) {
        snapshotFlow {
            Triple(
                valueAt(centeredVirtualIndex),
                listState.isScrollInProgress,
                isProgrammaticScroll
            )
        }
            .distinctUntilChanged()
            .collect { (centeredVal, scrolling, programmatic) ->
                if (!programmatic && centeredVal != latestValue) {
                    latestOnValueSelected(centeredVal)
                }
                if (!scrolling && !programmatic) {
                    val idx = centeredVirtualIndex
                    if (idx < count * 2 || idx > virtualCount - count * 2) {
                        val recentered = midCycleStart + modIndex(idx)
                        isProgrammaticScroll = true
                        try {
                            listState.scrollToItem((recentered - 1).coerceAtLeast(0), 0)
                        } finally {
                            isProgrammaticScroll = false
                        }
                    }
                }
            }
    }

    // Sync external value changes (presets, reset, tap-to-step) smoothly when user isn't dragging
    LaunchedEffect(value, range) {
        if (!listState.isScrollInProgress) {
            val currentIdx = centeredVirtualIndex
            val currentMod = modIndex(currentIdx)
            val targetMod = targetOffsetFor(value)
            if (currentMod != targetMod) {
                var delta = targetMod - currentMod
                if (delta > count / 2) delta -= count
                if (delta < -count / 2) delta += count
                val targetCenterIdx = (currentIdx + delta).coerceIn(1, virtualCount - 2)
                isProgrammaticScroll = true
                try {
                    listState.animateScrollToItem((targetCenterIdx - 1).coerceAtLeast(0), 0)
                } finally {
                    isProgrammaticScroll = false
                }
            }
        }
    }

    Box(
        modifier = modifier.height(itemHeight * 3),
        contentAlignment = Alignment.Center
    ) {
        // Fixed centered selection band behind the scrolling numbers
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .clip(centerHighlightShape)
                .background(centerHighlightColor)
                .border(1.dp, centerHighlightBorderColor, centerHighlightShape)
        )

        LazyColumn(
            state = listState,
            flingBehavior = snapFlingBehavior,
            contentPadding = PaddingValues(0.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier
                .fillMaxSize()
                // Enable click-and-drag scrolling with a mouse on desktop without affecting touch fling
                .pointerInput(listState, itemHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.type != PointerType.Mouse) return@awaitEachGesture
                        var totalY = 0f
                        var dragging = false
                        val touchSlop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    val snapTarget = (centeredVirtualIndex - 1).coerceAtLeast(0)
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(snapTarget, 0)
                                    }
                                }
                                break
                            }
                            val dy = change.position.y - change.previousPosition.y
                            totalY += dy
                            if (!dragging && abs(totalY) > touchSlop) {
                                dragging = true
                            }
                            if (dragging && dy != 0f) {
                                change.consume()
                                listState.dispatchRawDelta(-dy)
                            }
                        }
                    }
                }
        ) {
            items(
                count = virtualCount,
                key = { it }
            ) { index ->
                val itemVal = valueAt(index)
                val formatted = itemVal.toString().padStart(2, '0')
                val distance = abs(index - centeredVirtualIndex)
                val isCenter = distance == 0
                val rowAlpha = when (distance) {
                    0 -> 1f
                    1 -> 0.72f
                    else -> 0.35f
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .then(
                            if (!isCenter) {
                                Modifier.clickable {
                                    latestOnValueSelected(itemVal)
                                    coroutineScope.launch {
                                        isProgrammaticScroll = true
                                        try {
                                            listState.animateScrollToItem((index - 1).coerceAtLeast(0), 0)
                                        } finally {
                                            isProgrammaticScroll = false
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.alpha(rowAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = formatted,
                            color = if (isCenter) selectedTextColor else adjacentTextColor,
                            style = if (isCenter) selectedTextStyle else adjacentTextStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.alignByBaseline()
                        )
                        if (isCenter && !unitLabel.isNullOrEmpty()) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = unitLabel,
                                color = unitTextColor,
                                style = unitTextStyle,
                                maxLines = 1,
                                modifier = Modifier.alignByBaseline()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleWheelColumn(
    label: String,
    value: Int,
    range: IntRange,
    onValueSelected: (Int) -> Unit
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(spacing.space12 + spacing.space8)
    ) {
        Text(
            text = label,
            style = typography.labelSmall,
            color = colors.textTertiary,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(spacing.space1))

        // Up Stepper
        IconButton(
            onClick = {
                val next = if (value > range.first) value - 1 else range.last
                onValueSelected(next)
            },
            modifier = Modifier.size(spacing.minTouchTarget)
        ) {
            Icon(
                imageVector = YieldZeroIconVectors.KeyboardArrowUp,
                contentDescription = "Increment $label",
                tint = colors.textSecondary,
                modifier = Modifier.size(24.dp)
            )
        }

        // Scrollable 3-slot snapping wheel
        ScrollableWheelPickerColumn(
            value = value,
            range = range,
            onValueSelected = onValueSelected,
            itemHeight = spacing.minTouchTarget,
            selectedTextStyle = typography.timerDial.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            adjacentTextStyle = typography.sectionHeading.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
            selectedTextColor = colors.accent,
            adjacentTextColor = colors.textDisabled,
            centerHighlightColor = colors.surface3,
            centerHighlightBorderColor = colors.accent.copy(alpha = 0.5f),
            centerHighlightShape = shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shapes.small)
                .background(colors.surface1)
                .border(1.dp, colors.borderSubtle, shapes.small)
                .padding(vertical = spacing.space1)
        )

        // Down Stepper
        IconButton(
            onClick = {
                val next = if (value < range.last) value + 1 else range.first
                onValueSelected(next)
            },
            modifier = Modifier.size(spacing.minTouchTarget)
        ) {
            Icon(
                imageVector = YieldZeroIconVectors.KeyboardArrowDown,
                contentDescription = "Decrement $label",
                tint = colors.textSecondary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
