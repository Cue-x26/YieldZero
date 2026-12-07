package com.yieldzero.prototype.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import com.yieldzero.design.components.YieldZeroModalBottomSheet
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.data.CalendarDayEntryModel
import com.yieldzero.prototype.model.CalendarDay
import com.yieldzero.prototype.model.DateTimeUtils
import com.yieldzero.prototype.model.HabitStreakCalculator
import com.yieldzero.prototype.model.LocalAppSettings
import com.yieldzero.prototype.model.Task
import com.yieldzero.prototype.model.WeekCalendarUtils

/**
 * Dense Monthly Calendar matching Samsung Calendar reference (Calendar2.jpg).
 *
 * Visual Authority:
 * 1. Top bar: Back/menu icon, bold month name ('November'), search icon, and calendar today icon.
 * 2. 7-column weekday row: M T W T F S S (Sunday header is bright red #FF5C5C).
 * 3. 7-column grid filling vertical height with tall rounded dark cells (#121217).
 * 4. Sunday day numbers in red; adjacent month numbers muted; selected date highlighted with white circular pill.
 * 5. Compact green event pills inside cells with task title.
 * 6. Floating bottom pill: 'Add on 24 Nov +' centered at bottom.
 * 7. Day task list presented cleanly in a modal bottom sheet on tap.
 */
@Composable
fun CalendarScreen(
    calendarDays: List<CalendarDay> = emptyList(),
    calendarDayEntries: Map<String, CalendarDayEntryModel> = emptyMap(),
    tasks: List<Task> = emptyList(),
    onBack: () -> Unit,
    onToggleTaskComplete: ((Task) -> Unit)? = null,
    onTaskClick: ((Task) -> Unit)? = null,
    onAddTaskForDate: ((String) -> Unit)? = null,
    onSetDayEntry: ((String, Boolean, String?) -> Unit)? = null,
    desktopController: DesktopAppController? = null,
    modifier: Modifier = Modifier
) {
    val appSettings = LocalAppSettings.current
    val firstDayOfWeek = WeekCalendarUtils.normalizeFirstDayOfWeek(appSettings.firstDayOfWeek)
    val is24Hour = appSettings.is24Hour
    val todayDate = remember { DateTimeUtils.currentLocalDate() }

    var currentYear by remember { mutableStateOf(todayDate.year) }
    var currentMonth by remember { mutableStateOf(todayDate.monthValue) }
    var selectedDateStr by remember { mutableStateOf(todayDate.toString()) }
    var showDayDetailsSheet by remember { mutableStateOf(false) }

    // Intercept back gesture when Day Details bottom sheet is open
    YieldZeroBackHandler(enabled = showDayDetailsSheet) {
        showDayDetailsSheet = false
    }

    val monthNames = DateTimeUtils.fullMonthNames
    val monthShortNames = DateTimeUtils.shortMonthNames
    val currentMonthTitle = monthNames[currentMonth - 1]

    fun navigateToPreviousMonth() {
        if (currentMonth > 1) {
            currentMonth--
        } else {
            currentMonth = 12
            currentYear--
        }
        val parsed = HabitStreakCalculator.parseIsoDate(selectedDateStr)
        val targetDay = parsed?.third ?: 1
        val maxDays = HabitStreakCalculator.daysInMonth(currentYear, currentMonth)
        val clampedDay = targetDay.coerceIn(1, maxDays)
        selectedDateStr = HabitStreakCalculator.formatIsoDate(currentYear, currentMonth, clampedDay)
    }

    fun navigateToNextMonth() {
        if (currentMonth < 12) {
            currentMonth++
        } else {
            currentMonth = 1
            currentYear++
        }
        val parsed = HabitStreakCalculator.parseIsoDate(selectedDateStr)
        val targetDay = parsed?.third ?: 1
        val maxDays = HabitStreakCalculator.daysInMonth(currentYear, currentMonth)
        val clampedDay = targetDay.coerceIn(1, maxDays)
        selectedDateStr = HabitStreakCalculator.formatIsoDate(currentYear, currentMonth, clampedDay)
    }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    // Desktop keyboard arrow navigation & modal handling
    DisposableEffect(desktopController, showDayDetailsSheet, currentYear, currentMonth) {
        desktopController?.let { controller ->
            controller.isCalendarActive = true
            controller.isCalendarSheetActive = showDayDetailsSheet
            controller.onNavigatePreviousMonth = {
                if (!showDayDetailsSheet) {
                    navigateToPreviousMonth()
                }
            }
            controller.onNavigateNextMonth = {
                if (!showDayDetailsSheet) {
                    navigateToNextMonth()
                }
            }
            if (showDayDetailsSheet) {
                controller.dismissActiveModal = {
                    showDayDetailsSheet = false
                    true
                }
            }
        }
        onDispose {
            desktopController?.let { controller ->
                controller.isCalendarSheetActive = false
            }
        }
    }

    // Calculate grid cells for current month ordered by configured firstDayOfWeek
    val displayDays = remember(currentYear, currentMonth, tasks, calendarDayEntries, firstDayOfWeek, todayDate) {
        val days = mutableListOf<CalendarDay>()

        val daysInCurrentMonth = HabitStreakCalculator.daysInMonth(currentYear, currentMonth)
        val leadingCount = WeekCalendarUtils.leadingBlanksForMonth(currentYear, currentMonth, firstDayOfWeek)

        val prevMonth = if (currentMonth > 1) currentMonth - 1 else 12
        val prevYear = if (currentMonth > 1) currentYear else currentYear - 1
        val prevDaysInMonth = HabitStreakCalculator.daysInMonth(prevYear, prevMonth)

        // Leading days from previous month
        if (leadingCount > 0) {
            for (d in (prevDaysInMonth - leadingCount + 1)..prevDaysInMonth) {
                val dateStr = HabitStreakCalculator.formatIsoDate(prevYear, prevMonth, d)
                days.add(
                    CalendarDay(
                        dayNumber = d,
                        dateString = dateStr,
                        isCurrentMonth = false,
                        isToday = false
                    )
                )
            }
        }

        // Current month days
        val shortMonth = monthShortNames[currentMonth - 1]
        for (d in 1..daysInCurrentMonth) {
            val dateStr = HabitStreakCalculator.formatIsoDate(currentYear, currentMonth, d)
            val humanStr = "$shortMonth " + (if (d < 10) "0$d" else "$d") + ", $currentYear"
            val humanStr2 = "$shortMonth $d, $currentYear"
            val cellLocalDate = java.time.LocalDate.of(currentYear, currentMonth, d)
            val isToday = (cellLocalDate == todayDate)
            val isTomorrow = (cellLocalDate == todayDate.plusDays(1))

            // Matching tasks with deadline on this day
            val matchingTasks = tasks.filter { task ->
                !task.isCompleted && task.deadlineDate != null && (
                    task.deadlineDate == dateStr ||
                    task.deadlineDate == humanStr ||
                    task.deadlineDate == humanStr2 ||
                    (isToday && task.deadlineDate.equals("Today", ignoreCase = true)) ||
                    (isTomorrow && task.deadlineDate.equals("Tomorrow", ignoreCase = true)) ||
                    DateTimeUtils.parseDeadlineDate(task.deadlineDate, todayDate) == cellLocalDate
                )
            }

            val entry = calendarDayEntries[dateStr]

            days.add(
                CalendarDay(
                    dayNumber = d,
                    dateString = dateStr,
                    isCurrentMonth = true,
                    isToday = isToday,
                    isHoliday = entry?.isHoliday ?: false,
                    moodEmoji = entry?.moodEmoji,
                    tasks = matchingTasks
                )
            )
        }

        // Trailing days from next month to complete standard 35 or 42 grid cells
        val totalCells = if (days.size <= 35) 35 else 42
        val trailingCount = totalCells - days.size
        val nextMonth = if (currentMonth < 12) currentMonth + 1 else 1
        val nextYear = if (currentMonth < 12) currentYear else currentYear + 1

        for (d in 1..trailingCount) {
            val dateStr = HabitStreakCalculator.formatIsoDate(nextYear, nextMonth, d)
            days.add(
                CalendarDay(
                    dayNumber = d,
                    dateString = dateStr,
                    isCurrentMonth = false,
                    isToday = false
                )
            )
        }

        days
    }

    // Tasks for the currently selected date
    val selectedDayTasks = remember(selectedDateStr, tasks, todayDate) {
        val parsed = HabitStreakCalculator.parseIsoDate(selectedDateStr)
        if (parsed != null) {
            val (y, m, d) = parsed
            val selectedLocal = java.time.LocalDate.of(y, m, d)
            val shortMonth = monthShortNames[m - 1]
            val humanStr = "$shortMonth " + (if (d < 10) "0$d" else "$d") + ", $y"
            val humanStr2 = "$shortMonth $d, $y"
            val isToday = (selectedLocal == todayDate)
            val isTomorrow = (selectedLocal == todayDate.plusDays(1))

            tasks.filter { task ->
                task.deadlineDate != null && (
                    task.deadlineDate == selectedDateStr ||
                    task.deadlineDate == humanStr ||
                    task.deadlineDate == humanStr2 ||
                    (isToday && task.deadlineDate.equals("Today", ignoreCase = true)) ||
                    (isTomorrow && task.deadlineDate.equals("Tomorrow", ignoreCase = true)) ||
                    DateTimeUtils.parseDeadlineDate(task.deadlineDate, todayDate) == selectedLocal
                )
            }
        } else emptyList()
    }

    // Selected date formatted for bottom add button: e.g. '24 Nov'
    val bottomAddLabel = remember(selectedDateStr) {
        val parsed = HabitStreakCalculator.parseIsoDate(selectedDateStr)
        if (parsed != null) {
            val (_, m, d) = parsed
            val shortM = monthShortNames[m - 1]
            "Add on $d $shortM"
        } else "Add task"
    }

    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && !showDayDetailsSheet &&
                    !keyEvent.isCtrlPressed && !keyEvent.isAltPressed && !keyEvent.isMetaPressed && !keyEvent.isShiftPressed
                ) {
                    when (keyEvent.key) {
                        Key.DirectionLeft -> {
                            navigateToPreviousMonth()
                            true
                        }
                        Key.DirectionRight -> {
                            navigateToNextMonth()
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .background(colors.background)
    ) {
        val outerHorizontalPadding = when {
            maxWidth < 400.dp -> spacing.space1
            maxWidth < 600.dp -> spacing.space4
            maxWidth < 840.dp -> spacing.space5
            maxWidth < 1200.dp -> spacing.space6
            else -> spacing.space8
        }
        val cellGutter = if (maxWidth < 400.dp) spacing.spaceMicro else spacing.space1
        val cellInnerHorizontalPadding = if (maxWidth < 600.dp) spacing.spaceMicro else spacing.space1

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = outerHorizontalPadding)
        ) {
            Spacer(modifier = Modifier.height(spacing.space2))

            // 1. Top Bar matching Calendar2.jpg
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

                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                    ) {
                        Text(
                            text = currentMonthTitle,
                            color = colors.textPrimary,
                            style = typography.screenTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alignByBaseline()
                        )
                        Text(
                            text = "$currentYear",
                            color = colors.textSecondary,
                            style = typography.bodyPrimary.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space0)
                ) {
                    // Month Navigation Chevrons
                    IconButton(
                        onClick = { navigateToPreviousMonth() },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            YieldZeroIconVectors.ChevronLeft,
                            contentDescription = "Prev",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }

                    IconButton(
                        onClick = { navigateToNextMonth() },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            YieldZeroIconVectors.ChevronRight,
                            contentDescription = "Next",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }

                    // Calendar Today Quick Jump Icon
                    IconButton(
                        onClick = {
                            val now = DateTimeUtils.currentLocalDate()
                            currentYear = now.year
                            currentMonth = now.monthValue
                            selectedDateStr = now.toString()
                        },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = YieldZeroIconVectors.Today,
                            contentDescription = "Today",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space3))

            // 2. Weekday Row aligned to configured firstDayOfWeek (Sunday in Danger Red)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(cellGutter)
            ) {
                val weekdays = WeekCalendarUtils.orderedWeekdays(firstDayOfWeek).map { dow ->
                    WeekCalendarUtils.weekdayInitial(dow) to (if (dow == 7) colors.danger else colors.textTertiary)
                }

                weekdays.forEach { (label, col) ->
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = col,
                            style = typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space2))

            // 3. Dense 7-Column Calendar Grid filling available height with Horizontal Swipe Navigation
            val rows = displayDays.chunked(7)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(currentYear, currentMonth) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var totalX = 0f
                                var totalY = 0f
                                var isDrag = false
                                val pointerId = down.id
                                val touchSlop = viewConfiguration.touchSlop

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        val threshold = 40.dp.toPx()
                                        if (isDrag && kotlin.math.abs(totalX) > kotlin.math.abs(totalY) * 1.5f && kotlin.math.abs(totalX) > threshold) {
                                            if (totalX < 0) {
                                                // Swipe Left -> Next Month
                                                navigateToNextMonth()
                                            } else {
                                                // Swipe Right -> Previous Month
                                                navigateToPreviousMonth()
                                            }
                                        }
                                        break
                                    }
                                    val dragAmount = change.position - change.previousPosition
                                    totalX += dragAmount.x
                                    totalY += dragAmount.y
                                    if (!isDrag && (kotlin.math.abs(totalX) > touchSlop || kotlin.math.abs(totalY) > touchSlop)) {
                                        if (kotlin.math.abs(totalX) > kotlin.math.abs(totalY)) {
                                            isDrag = true
                                        } else {
                                            // Vertical scrolling dominates, cancel horizontal swipe
                                            break
                                        }
                                    }
                                    if (isDrag) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(spacing.space1)
            ) {
                rows.forEach { weekDays ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(cellGutter)
                    ) {
                        weekDays.forEachIndexed { colIdx, day ->
                            val colDow = ((firstDayOfWeek - 1 + colIdx) % 7) + 1
                            val isSunday = (colDow == 7)
                            val isSelected = (day.dateString == selectedDateStr)

                            // Cell Container
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .defaultMinSize(minHeight = spacing.minTouchTarget)
                                    .clip(shapes.small)
                                    .background(if (isSelected) colors.surface2 else colors.surface1)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) colors.accent else colors.divider,
                                        shape = shapes.small
                                    )
                                    .clickable {
                                        selectedDateStr = day.dateString
                                        if (day.tasks.isNotEmpty()) {
                                            showDayDetailsSheet = true
                                        }
                                    }
                                    .padding(horizontal = cellInnerHorizontalPadding, vertical = spacing.space1)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    // Day Number (uniform 20dp slot so chips align horizontally across all columns)
                                    val numColor = when {
                                        !day.isCurrentMonth -> colors.textDisabled
                                        isSunday -> colors.danger
                                        else -> colors.textPrimary
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(spacing.space5)
                                            .then(
                                                if (isSelected && day.isCurrentMonth) {
                                                    Modifier
                                                        .clip(CircleShape)
                                                        .background(colors.textPrimary)
                                                } else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${day.dayNumber}",
                                            color = if (isSelected && day.isCurrentMonth) colors.background else numColor,
                                            style = typography.calendarDate.copy(
                                                fontWeight = if ((isSelected && day.isCurrentMonth) || day.isToday) FontWeight.Bold else FontWeight.Medium
                                            )
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(spacing.spaceMicro))

                                    // Compact Event Chips inside cell
                                    if (day.tasks.isNotEmpty() && day.isCurrentMonth) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(spacing.spaceMicro),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            for (task in day.tasks.take(2)) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .background(colors.accentMuted)
                                                        .padding(horizontal = spacing.spaceMicro, vertical = spacing.spaceMicro)
                                                ) {
                                                    Text(
                                                        text = task.title,
                                                        color = colors.textPrimary,
                                                        style = typography.calendarTaskChip,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            if (day.tasks.size > 2) {
                                                Text(
                                                    text = "+${day.tasks.size - 2} more",
                                                    color = colors.textSecondary,
                                                    style = typography.calendarTaskChip.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space2))

            // 4. Floating Bottom Add Pill ('Add on 24 Nov +')
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = spacing.space3),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = spacing.minTouchTarget)
                        .clip(shapes.pill)
                        .background(colors.surface3)
                        .border(1.dp, colors.divider, shapes.pill)
                        .clickable {
                            if (onAddTaskForDate != null) {
                                onAddTaskForDate(selectedDateStr)
                            } else {
                                showDayDetailsSheet = true
                            }
                        }
                        .padding(horizontal = spacing.space5, vertical = spacing.space3),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                    ) {
                        Text(
                            text = bottomAddLabel,
                            color = colors.textPrimary,
                            style = typography.buttonCompact.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = YieldZeroIconVectors.Add,
                            contentDescription = "Add Task",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(iconSizes.small)
                        )
                    }
                }
            }
        }

        // 5. Modal Day Task Details Bottom Sheet (Smooth slide-in/slide-out with scrim fade - Phase 9 Motion)
        YieldZeroModalBottomSheet(
            visible = showDayDetailsSheet,
            onDismiss = { showDayDetailsSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .clip(shapes.large)
                        .background(colors.surface2)
                        .clickable(enabled = false) {}
                        .padding(
                            start = spacing.space4,
                            end = spacing.space4,
                            top = spacing.space4,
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
                        val parsedDate = HabitStreakCalculator.parseIsoDate(selectedDateStr)
                        val formattedHeading = if (parsedDate != null) {
                            val (_, m, d) = parsedDate
                            val mStr = monthNames[m - 1].take(3)
                            "Tasks • $mStr $d"
                        } else "Tasks"

                        Text(
                            text = formattedHeading,
                            color = colors.textPrimary,
                            style = typography.dialogTitle.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showDayDetailsSheet = false },
                            modifier = Modifier.size(spacing.minTouchTarget)
                        ) {
                            Icon(YieldZeroIconVectors.Close, contentDescription = "Close", tint = colors.textPrimary, modifier = Modifier.size(iconSizes.standard))
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space3))

                    if (selectedDayTasks.isEmpty()) {
                        Text(
                            text = "No tasks for this day",
                            color = colors.textSecondary,
                            style = typography.bodySecondary,
                            modifier = Modifier.padding(vertical = spacing.space4)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(spacing.space2)
                        ) {
                            items(selectedDayTasks, key = { it.id }) { task ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shapes.small)
                                        .background(colors.surface3)
                                        .then(
                                            if (onTaskClick != null) {
                                                Modifier.clickable {
                                                    showDayDetailsSheet = false
                                                    onTaskClick(task)
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = spacing.space3, vertical = spacing.space1),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                                ) {
                                    Checkbox(
                                        checked = task.isCompleted,
                                        onCheckedChange = { onToggleTaskComplete?.invoke(task) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.accent,
                                            uncheckedColor = colors.textTertiary
                                        )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            color = if (task.isCompleted) colors.textDisabled else colors.textPrimary,
                                            style = typography.bodySecondaryMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        task.deadlineTime?.let { time ->
                                            Text(
                                                text = DateTimeUtils.formatTimeForDisplay(time, is24Hour),
                                                color = colors.accent,
                                                style = typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space4))

                    // Quick Add for this day
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(spacing.space12)
                            .clip(shapes.pill)
                            .background(colors.accent)
                            .clickable {
                                onAddTaskForDate?.invoke(selectedDateStr)
                                showDayDetailsSheet = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Add Task",
                            color = colors.textInverse,
                            style = typography.button,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
