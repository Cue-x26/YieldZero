package com.yieldzero.prototype.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.model.DateTimeUtils
import com.yieldzero.prototype.model.Habit
import com.yieldzero.prototype.model.HabitStreakCalculator
import com.yieldzero.prototype.model.HeatmapDay
import com.yieldzero.prototype.model.LocalAppSettings
import com.yieldzero.prototype.model.WeekCalendarUtils
import kotlinx.coroutines.launch

/**
 * Habits Screen with real date-bound completion records, dynamic streak calculations,
 * and infinitely scrollable calendar context selector.
 *
 * Clean, modern productivity UI matching app-wide design principles. Zero AI bloat.
 */
@Composable
fun HabitsScreen(
    habits: List<Habit>,
    heatmapDays: List<HeatmapDay> = emptyList(),
    initialCompletions: Map<String, Set<String>> = emptyMap(),
    initialSelectedDateStr: String? = null,
    onSelectedDateChange: ((String) -> Unit)? = null,
    onToggleHabitToday: (Habit) -> Unit,
    onToggleHabitForDate: ((Habit, String, Boolean) -> Unit)? = null,
    onAddHabit: ((String) -> Unit)? = null,
    onDeleteHabit: ((Habit) -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appSettings = LocalAppSettings.current
    val firstDayOfWeek = WeekCalendarUtils.normalizeFirstDayOfWeek(appSettings.firstDayOfWeek)
    val is24Hour = appSettings.is24Hour

    val todayStr = remember { HabitStreakCalculator.todayIsoDate() }
    val todayTriple = remember(todayStr) {
        HabitStreakCalculator.parseIsoDate(todayStr) ?: run {
            val now = DateTimeUtils.currentLocalDate()
            Triple(now.year, now.monthValue, now.dayOfMonth)
        }
    }
    val todayLocal = remember(todayTriple) {
        java.time.LocalDate.of(todayTriple.first, todayTriple.second, todayTriple.third)
    }

    // Dynamic completion history per habit ID: habitId -> Set of 'YYYY-MM-DD' dates
    var completionMap by remember(initialCompletions, todayStr) {
        mutableStateOf(
            if (initialCompletions.isNotEmpty()) initialCompletions else {
                val pastDates = (0..9).map { offset ->
                    val d = HabitStreakCalculator.addDays(todayTriple.first, todayTriple.second, todayTriple.third, -offset)
                    HabitStreakCalculator.formatIsoDate(d.first, d.second, d.third)
                }
                mapOf(
                    "h1" to pastDates.toSet(),
                    "h2" to pastDates.drop(1).toSet(),
                    "h3" to pastDates.take(5).toSet(),
                    "h4" to pastDates.drop(1).take(5).toSet()
                )
            }
        )
    }

    // Selected Date Context for toggling habit completions (defaults to initialSelectedDateStr or today)
    val effectiveInitialDate = remember(initialSelectedDateStr, todayStr) {
        initialSelectedDateStr?.takeIf { HabitStreakCalculator.parseIsoDate(it) != null } ?: todayStr
    }
    var selectedDateStr by remember(effectiveInitialDate) { mutableStateOf(effectiveInitialDate) }
    var expandedHabitId by remember { mutableStateOf<String?>(null) }
    var showAddHabitDialog by remember { mutableStateOf(false) }
    var habitToDelete by remember { mutableStateOf<Habit?>(null) }
    var newHabitTitle by remember { mutableStateOf("") }

    // Dynamically extending virtualized date window:
    // Window starts with [-90, +90] days relative to today, aligned so each week column strip starts on firstDayOfWeek.
    fun weekStartOffsetFor(dateStr: String, weekStartDow: Int): Int {
        val parsed = HabitStreakCalculator.parseIsoDate(dateStr) ?: todayTriple
        val targetLocal = java.time.LocalDate.of(parsed.first, parsed.second, parsed.third)
        val weekStart = WeekCalendarUtils.weekStartDate(targetLocal, weekStartDow)
        return java.time.temporal.ChronoUnit.DAYS.between(todayLocal, weekStart).toInt()
    }

    val initialOffsetFromToday = remember(effectiveInitialDate, todayLocal) {
        val selParsed = HabitStreakCalculator.parseIsoDate(effectiveInitialDate)
        if (selParsed != null) {
            val selLocal = java.time.LocalDate.of(selParsed.first, selParsed.second, selParsed.third)
            java.time.temporal.ChronoUnit.DAYS.between(todayLocal, selLocal).toInt()
        } else 0
    }
    val initialWeekStartOffset = remember(effectiveInitialDate, firstDayOfWeek) {
        weekStartOffsetFor(effectiveInitialDate, firstDayOfWeek)
    }

    var minOffsetDays by remember { mutableStateOf(minOf(-90, initialOffsetFromToday - 60, initialWeekStartOffset - 60)) }
    var maxOffsetDays by remember { mutableStateOf(maxOf(90, initialOffsetFromToday + 60, initialWeekStartOffset + 60)) }

    // LazyList index 0 corresponds to offset minOffsetDays.
    // Item at offset D has index D - minOffsetDays.
    val initialScrollIndex = remember {
        (initialWeekStartOffset - minOffsetDays).coerceAtLeast(0)
    }
    val lazyListState = rememberLazyListState(initialFirstVisibleItemIndex = initialScrollIndex)

    val coroutineScope = rememberCoroutineScope()

    var appliedFirstDayOfWeek by remember { mutableStateOf(firstDayOfWeek) }
    LaunchedEffect(firstDayOfWeek) {
        if (appliedFirstDayOfWeek != firstDayOfWeek) {
            appliedFirstDayOfWeek = firstDayOfWeek
            val targetWeekStart = weekStartOffsetFor(selectedDateStr, firstDayOfWeek)
            if (targetWeekStart < minOffsetDays + 30) {
                minOffsetDays = targetWeekStart - 60
            }
            if (targetWeekStart > maxOffsetDays - 30) {
                maxOffsetDays = targetWeekStart + 60
            }
            lazyListState.scrollToItem((targetWeekStart - minOffsetDays).coerceAtLeast(0))
        }
    }

    // Watch lazyListState and dynamically extend strip boundaries seamlessly
    LaunchedEffect(lazyListState, minOffsetDays, maxOffsetDays) {
        snapshotFlow { lazyListState.firstVisibleItemIndex to lazyListState.layoutInfo.visibleItemsInfo.size }
            .collect { (firstVisible, visibleCount) ->
                val totalItems = maxOffsetDays - minOffsetDays + 1
                // Check near upper edge (within 30 items)
                if (firstVisible + visibleCount >= totalItems - 30) {
                    maxOffsetDays += 180
                }
                // Check near lower edge (within 30 items)
                if (firstVisible <= 30) {
                    val expandBy = 180
                    minOffsetDays -= expandBy
                    // Atomically compensate scroll position so viewport does not jump
                    lazyListState.scrollToItem(
                        firstVisible + expandBy,
                        lazyListState.firstVisibleItemScrollOffset
                    )
                }
            }
    }

    fun selectDate(newDate: String) {
        selectedDateStr = newDate
        onSelectedDateChange?.invoke(newDate)
    }

    fun jumpToDate(targetDateStr: String) {
        selectDate(targetDateStr)
        val targetParsed = HabitStreakCalculator.parseIsoDate(targetDateStr) ?: return
        val targetLocal = java.time.LocalDate.of(targetParsed.first, targetParsed.second, targetParsed.third)
        val targetOffset = java.time.temporal.ChronoUnit.DAYS.between(todayLocal, targetLocal).toInt()
        val weekStartOffset = weekStartOffsetFor(targetDateStr, firstDayOfWeek)

        if (minOf(targetOffset, weekStartOffset) < minOffsetDays + 30) {
            minOffsetDays = minOf(targetOffset, weekStartOffset) - 60
        }
        if (maxOf(targetOffset, weekStartOffset) > maxOffsetDays - 30) {
            maxOffsetDays = maxOf(targetOffset, weekStartOffset) + 60
        }
        val targetIndex = (weekStartOffset - minOffsetDays).coerceAtLeast(0)
        coroutineScope.launch {
            lazyListState.animateScrollToItem(targetIndex)
        }
    }

    fun stepWeek(offsetWeeks: Int) {
        val currParsed = HabitStreakCalculator.parseIsoDate(selectedDateStr) ?: todayTriple
        val newDate = HabitStreakCalculator.addDays(currParsed.first, currParsed.second, currParsed.third, offsetWeeks * 7)
        val newDateStr = HabitStreakCalculator.formatIsoDate(newDate.first, newDate.second, newDate.third)
        jumpToDate(newDateStr)
    }

    fun toggleCompletion(habit: Habit, dateStr: String) {
        val currentDates = completionMap[habit.id] ?: emptySet()
        val isNowCompleted = !currentDates.contains(dateStr)
        val updatedDates = if (isNowCompleted) {
            currentDates + dateStr
        } else {
            currentDates - dateStr
        }
        completionMap = completionMap + (habit.id to updatedDates)

        if (dateStr == todayStr) {
            onToggleHabitToday(habit)
        }
        onToggleHabitForDate?.invoke(habit, dateStr, isNowCompleted)
    }

    val colors = YieldZeroTheme.colors
    val spacing = YieldZeroTheme.spacing
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .padding(horizontal = spacing.space4)
        ) {
            Spacer(modifier = Modifier.height(spacing.space3))

            // 1. Clean Top Bar: Back Arrow + Bold Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(spacing.minTouchTarget)) {
                        Icon(
                            imageVector = YieldZeroIconVectors.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }
                    Text(
                        text = "Habits",
                        color = colors.textPrimary,
                        style = typography.screenTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showAddHabitDialog = true },
                    modifier = Modifier.size(spacing.minTouchTarget)
                ) {
                    Icon(
                        imageVector = YieldZeroIconVectors.Add,
                        contentDescription = "Add Habit",
                        tint = colors.accent,
                        modifier = Modifier.size(iconSizes.standard)
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.space2))

            // Active Month & Year Header + Week Chevrons & Today Button
            val selectedParsed = remember(selectedDateStr) {
                HabitStreakCalculator.parseIsoDate(selectedDateStr) ?: todayTriple
            }
            val monthNames = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
            val monthTitle = "${monthNames[selectedParsed.second - 1]} ${selectedParsed.first}"

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                ) {
                    Text(
                        text = monthTitle,
                        color = colors.textPrimary,
                        style = typography.sectionHeading,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (selectedDateStr != todayStr) {
                        Box(
                            modifier = Modifier
                                .clip(shapes.pill)
                                .background(colors.surface3)
                                .clickable { jumpToDate(todayStr) }
                                .padding(horizontal = spacing.space2, vertical = spacing.spaceMicro),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Today",
                                color = colors.accent,
                                style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space0)
                ) {
                    IconButton(
                        onClick = { stepWeek(-1) },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = YieldZeroIconVectors.ChevronLeft,
                            contentDescription = "Previous Week",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }

                    IconButton(
                        onClick = { stepWeek(1) },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = YieldZeroIconVectors.ChevronRight,
                            contentDescription = "Next Week",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space2))

            // 2. Infinitely Scrollable Date Context Strip (7 columns visible in viewport)
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
            ) {
                val itemWidth = (maxWidth - (spacing.space1 * 6)) / 7
                val totalItems = maxOffsetDays - minOffsetDays + 1

                LazyRow(
                    state = lazyListState,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                ) {
                    items(
                        count = totalItems,
                        key = { index -> minOffsetDays + index },
                        contentType = { "habit_day" }
                    ) { index ->
                        val offsetFromToday = minOffsetDays + index
                        val dayDate = HabitStreakCalculator.addDays(
                            todayTriple.first,
                            todayTriple.second,
                            todayTriple.third,
                            offsetFromToday
                        )
                        val dateStr = HabitStreakCalculator.formatIsoDate(dayDate.first, dayDate.second, dayDate.third)
                        val dowNum = HabitStreakCalculator.getDayOfWeek(dayDate.first, dayDate.second, dayDate.third)
                        val dowLetter = when (dowNum) {
                            1 -> "M"
                            2 -> "T"
                            3 -> "W"
                            4 -> "T"
                            5 -> "F"
                            6 -> "S"
                            else -> "S"
                        }
                        val isSunday = (dowNum == 7)
                        val isSelected = (dateStr == selectedDateStr)
                        val isToday = (dateStr == todayStr)

                        Box(
                            modifier = Modifier
                                .width(itemWidth)
                                .defaultMinSize(minHeight = spacing.minTouchTarget)
                                .clip(shapes.small)
                                .background(if (isSelected) colors.surface3 else colors.surface1)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) colors.accent else colors.divider,
                                    shape = shapes.small
                                )
                                .clickable { selectDate(dateStr) }
                                .padding(vertical = spacing.space2),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = dowLetter,
                                    color = if (isSunday) colors.danger else colors.textTertiary,
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Spacer(modifier = Modifier.height(spacing.space1))
                                Text(
                                    text = "${dayDate.third}",
                                    color = if (isSelected) colors.textPrimary else colors.textSecondary,
                                    style = typography.bodySecondary.copy(
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space4))

            // 3. Habits List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = spacing.space4),
                verticalArrangement = Arrangement.spacedBy(spacing.space3)
            ) {
                items(habits, key = { it.id }) { habit ->
                    val completions = completionMap[habit.id] ?: emptySet()
                    val isCompletedOnSelectedDate = completions.contains(selectedDateStr)

                    val streak = remember(completions, habit.scheduledDays, todayStr) {
                        HabitStreakCalculator.calculateStreak(
                            scheduledDays = habit.scheduledDays,
                            completionDates = completions,
                            anchorDateStr = todayStr
                        )
                    }

                    val completionRate = if (completions.isNotEmpty()) {
                        val count30d = completions.count { it <= todayStr }
                        ((count30d * 100) / 30).coerceIn(0, 100)
                    } else 0

                    val isExpanded = (expandedHabitId == habit.id)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.medium)
                            .background(colors.surface2)
                            .border(1.dp, colors.borderSubtle, shapes.medium)
                            .clickable { expandedHabitId = if (isExpanded) null else habit.id }
                            .padding(horizontal = spacing.space4, vertical = spacing.space3)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space3)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = habit.title,
                                    color = colors.textPrimary,
                                    style = typography.bodyPrimaryMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(spacing.space1))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                                ) {
                                    // Streak badge
                                    Text(
                                        text = "${streak}d streak",
                                        color = colors.accent,
                                        style = typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )

                                    Text(
                                        text = "•",
                                        color = colors.textDisabled,
                                        style = typography.labelMedium
                                    )

                                    // Completion rate
                                    Text(
                                        text = "$completionRate% (30d)",
                                        color = colors.textSecondary,
                                        style = typography.labelMedium.copy(fontFeatureSettings = "tnum")
                                    )

                                    habit.reminderTime?.let { rTime ->
                                        Text(
                                            text = "•",
                                            color = colors.textDisabled,
                                            style = typography.labelMedium
                                        )
                                        Text(
                                            text = DateTimeUtils.formatTimeForDisplay(rTime, is24Hour),
                                            color = colors.textTertiary,
                                            style = typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }

                            // Circular Completion Checkbox for Selected Date (48dp touch target)
                            val motion = YieldZeroTheme.motion
                            val checkmarkScale by animateFloatAsState(
                                targetValue = if (isCompletedOnSelectedDate) 1f else 0.5f,
                                animationSpec = motion.checkboxToggleSpec
                            )
                            val checkmarkAlpha by animateFloatAsState(
                                targetValue = if (isCompletedOnSelectedDate) 1f else 0f,
                                animationSpec = motion.checkboxToggleSpec
                            )
                            val boxBgColor by animateColorAsState(
                                targetValue = if (isCompletedOnSelectedDate) colors.accent else colors.surface3,
                                animationSpec = motion.checkboxColorSpec
                            )
                            val boxBorderColor by animateColorAsState(
                                targetValue = if (isCompletedOnSelectedDate) colors.accent else colors.divider,
                                animationSpec = motion.checkboxColorSpec
                            )

                            Box(
                                modifier = Modifier
                                    .size(spacing.minTouchTarget)
                                    .clip(CircleShape)
                                    .clickable { toggleCompletion(habit, selectedDateStr) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(boxBgColor)
                                        .border(
                                            width = 1.dp,
                                            color = boxBorderColor,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (checkmarkAlpha > 0.01f) {
                                        Icon(
                                            imageVector = YieldZeroIconVectors.Check,
                                            contentDescription = "Completed",
                                            tint = colors.textInverse,
                                            modifier = Modifier
                                                .size(iconSizes.small)
                                                .graphicsLayer {
                                                    alpha = checkmarkAlpha
                                                    scaleX = checkmarkScale
                                                    scaleY = checkmarkScale
                                                }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(spacing.space2))

                        // Mini 7-Day Dots Row aligned to configured week start
                        val miniDotsDates = remember(todayLocal, firstDayOfWeek) {
                            WeekCalendarUtils.weekDatesContaining(todayLocal, firstDayOfWeek)
                                .map { it.toString() }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            miniDotsDates.forEach { dateStr ->
                                val isDone = completions.contains(dateStr)
                                Box(
                                    modifier = Modifier
                                        .size(spacing.space2)
                                        .clip(CircleShape)
                                        .background(if (isDone) colors.accent else colors.surface3)
                                )
                            }
                        }

                        // Expandable 52-Week Heatmap History ending on today's week
                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = spacing.space3)
                                ) {
                                Divider(color = colors.divider, thickness = 0.5.dp)
                                Spacer(modifier = Modifier.height(spacing.space3))

                                Text(
                                    text = "52-Week Completion History",
                                    color = colors.textTertiary,
                                    style = typography.labelSmall
                                )
                                Spacer(modifier = Modifier.height(spacing.space2))

                                // Horizontal scrolling 52-week grid (364 days) anchored on todayStr (rendered via single Canvas)
                                val heatmapScrollState = rememberScrollState()
                                LaunchedEffect(isExpanded) {
                                    if (isExpanded) {
                                        heatmapScrollState.scrollTo(heatmapScrollState.maxValue)
                                    }
                                }

                                val heatmapGridCells = remember(todayStr, completions, firstDayOfWeek) {
                                    val endTriple = WeekCalendarUtils.heatmapEndDateForWeek(
                                        todayTriple.first,
                                        todayTriple.second,
                                        todayTriple.third,
                                        firstDayOfWeek
                                    )
                                    val startTriple = HabitStreakCalculator.addDays(
                                        endTriple.first,
                                        endTriple.second,
                                        endTriple.third,
                                        -(52 * 7 - 1)
                                    )
                                    // Status codes: 1=completed, 2=missed, 3=empty/future (no rest days; all days incl. Sundays update heatmap)
                                    IntArray(52 * 7) { idx ->
                                        val week = idx / 7
                                        val day = idx % 7
                                        val dayDate = HabitStreakCalculator.addDays(
                                            startTriple.first,
                                            startTriple.second,
                                            startTriple.third,
                                            week * 7 + day
                                        )
                                        val dateStr = HabitStreakCalculator.formatIsoDate(dayDate.first, dayDate.second, dayDate.third)
                                        val isDone = completions.contains(dateStr)
                                        val isPast = dateStr < todayStr
                                        when {
                                            isDone -> 1
                                            isPast -> 2
                                            else -> 3
                                        }
                                    }
                                }
                                val gridWidth = spacing.heatmapCellSize * 52 + spacing.spaceMicro * 51
                                val gridHeight = spacing.heatmapCellSize * 7 + spacing.spaceMicro * 6
                                val doneColor = colors.heatmapLevel3
                                val missedColor = colors.heatmapMissedDay
                                val emptyColor = colors.heatmapEmpty
                                val missedBorderColor = colors.dangerMuted

                                Text(
                                    text = "52W ACTIVITY (STARTS ${WeekCalendarUtils.weekdayShort3(firstDayOfWeek).uppercase()})",
                                    color = colors.textTertiary,
                                    style = typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Spacer(modifier = Modifier.height(spacing.space1))

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(heatmapScrollState)
                                ) {
                                    Canvas(
                                        modifier = Modifier.size(width = gridWidth, height = gridHeight)
                                    ) {
                                        val cellPx = spacing.heatmapCellSize.toPx()
                                        val gapPx = spacing.spaceMicro.toPx()
                                        val cornerPx = 2.dp.toPx()
                                        val radius = CornerRadius(cornerPx, cornerPx)
                                        val cellSize = Size(cellPx, cellPx)
                                        val strokeWidth = 0.5.dp.toPx()
                                        val halfStroke = strokeWidth / 2f
                                        val borderSize = Size(cellPx - strokeWidth, cellPx - strokeWidth)
                                        val borderRadius = CornerRadius((cornerPx - halfStroke).coerceAtLeast(0f))
                                        val borderStyle = Stroke(width = strokeWidth)

                                        for (week in 0 until 52) {
                                            val x = week * (cellPx + gapPx)
                                            val baseIdx = week * 7
                                            for (day in 0 until 7) {
                                                val y = day * (cellPx + gapPx)
                                                val status = heatmapGridCells[baseIdx + day]
                                                val fillColor = when (status) {
                                                    1 -> doneColor
                                                    2 -> missedColor
                                                    else -> emptyColor
                                                }
                                                drawRoundRect(
                                                    color = fillColor,
                                                    topLeft = Offset(x, y),
                                                    size = cellSize,
                                                    cornerRadius = radius
                                                )
                                                if (status == 2) {
                                                    drawRoundRect(
                                                        color = missedBorderColor,
                                                        topLeft = Offset(x + halfStroke, y + halfStroke),
                                                        size = borderSize,
                                                        cornerRadius = borderRadius,
                                                        style = borderStyle
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(spacing.space2))

                                // History Status Legend (no Rest option)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HistoryLegendItem(color = colors.heatmapLevel3, label = "Completed")
                                    HistoryLegendItem(color = colors.heatmapMissedDay, label = "Missed")
                                    HistoryLegendItem(color = colors.heatmapEmpty, label = "Unrecorded")
                                }

                                Spacer(modifier = Modifier.height(spacing.space2))

                                // Delete Habit Action
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = { habitToDelete = habit },
                                        modifier = Modifier.defaultMinSize(
                                            minWidth = spacing.minTouchTarget,
                                            minHeight = spacing.minTouchTarget
                                        ),
                                        colors = ButtonDefaults.textButtonColors(contentColor = colors.danger)
                                    ) {
                                        Icon(
                                            imageVector = YieldZeroIconVectors.DeleteOutline,
                                            contentDescription = "Delete Habit",
                                            tint = colors.danger,
                                            modifier = Modifier.size(iconSizes.small)
                                        )
                                        Spacer(modifier = Modifier.width(spacing.space1))
                                        Text(
                                            text = "Delete Habit",
                                            color = colors.danger,
                                            style = typography.buttonCompact
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Add Habit Dialog
        if (showAddHabitDialog) {
            AlertDialog(
                onDismissRequest = { showAddHabitDialog = false },
                title = {
                    Text(
                        text = "New Habit",
                        color = colors.textPrimary,
                        style = typography.dialogTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    Column {
                        OutlinedTextField(
                            value = newHabitTitle,
                            onValueChange = { newHabitTitle = it },
                            placeholder = { Text("e.g. Daily Meditation", color = colors.textTertiary, style = typography.bodySecondary) },
                            colors = TextFieldDefaults.outlinedTextFieldColors(
                                textColor = colors.textPrimary,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.divider
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newHabitTitle.isNotBlank()) {
                                onAddHabit?.invoke(newHabitTitle)
                                showAddHabitDialog = false
                                newHabitTitle = ""
                            }
                        },
                        modifier = Modifier.defaultMinSize(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget
                        ),
                        colors = ButtonDefaults.buttonColors(backgroundColor = colors.accent)
                    ) {
                        Text("Add", color = colors.textInverse, style = typography.buttonCompact)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showAddHabitDialog = false },
                        modifier = Modifier.defaultMinSize(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget
                        )
                    ) {
                        Text("Cancel", color = colors.textSecondary, style = typography.buttonCompact)
                    }
                },
                backgroundColor = colors.surface3
            )
        }

        // Delete Habit Confirmation Dialog
        habitToDelete?.let { habit ->
            AlertDialog(
                onDismissRequest = { habitToDelete = null },
                title = {
                    Text(
                        text = "Delete Habit",
                        color = colors.textPrimary,
                        style = typography.dialogTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                text = {
                    Text(
                        text = "Delete \"${habit.title}\"? This removes its streak and history.",
                        color = colors.textSecondary,
                        style = typography.bodySecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteHabit?.invoke(habit)
                            habitToDelete = null
                        },
                        modifier = Modifier.defaultMinSize(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget
                        ),
                        colors = ButtonDefaults.buttonColors(backgroundColor = colors.danger)
                    ) {
                        Text("Delete", color = colors.textInverse, style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { habitToDelete = null },
                        modifier = Modifier.defaultMinSize(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget
                        )
                    ) {
                        Text("Cancel", color = colors.textSecondary, style = typography.buttonCompact)
                    }
                },
                backgroundColor = colors.surface3
            )
        }
    }
}

@Composable
private fun HistoryLegendItem(color: Color, label: String) {
    val colors = YieldZeroTheme.colors
    val spacing = YieldZeroTheme.spacing
    val typography = YieldZeroTheme.typography
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(spacing.heatmapCellSize)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
                .border(0.5.dp, colors.divider, RoundedCornerShape(2.dp))
        )
        Spacer(modifier = Modifier.width(spacing.space1))
        Text(
            text = label,
            color = colors.textTertiary,
            style = typography.calendarTaskChip
        )
    }
}
