package com.yieldzero.prototype.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.design.tokens.YieldZeroColorScheme
import com.yieldzero.prototype.model.DateTimeUtils
import com.yieldzero.prototype.model.LocalAppSettings
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.model.Task
import com.yieldzero.prototype.model.TaskOrdering

/**
 * Eisenhower Matrix Screen matching TickTick reference (eisenhowermatrix2.jpg).
 *
 * Core Visual & Interaction Specifications:
 * 1. Screen Title: strictly "Eisenhower Matrix", bold white, top-right 3-dots overflow menu.
 * 2. Zero AI bloat: no "YieldZero" brand text, no "2x2 Matrix" subtitle, no "Stacked" toggle, no eye toggle.
 * 3. Exact 2x2 grid with 16dp rounded charcoal cards (#1C1C1E).
 * 4. Quadrant branding:
 *    - Top-Left (I): Red circular badge, "Urgent & Important" (#E54D54)
 *    - Top-Right (II): Amber/Yellow circular badge, "Not Urgent & Important" (#F5A623)
 *    - Bottom-Left (III): Blue circular badge, "Urgent & Unimportant" (#4A90E2)
 *    - Bottom-Right (IV): Teal circular badge, "Not Urgent & Not Important" (#2DD4BF)
 * 5. Task rows: Compact rows directly inside quadrants (no nested cards).
 * 6. Completed tasks: ALWAYS visible in-place, checked dark grey checkbox, muted grey text (#7C7C80), NO strikethrough.
 * 7. Circular blue FAB at bottom-right (#4F86F7).
 */
@Composable
fun MatrixScreen(
    tasks: List<Task>,
    showCompleted: Boolean = true, // Maintained for backward-compatible call-sites, always displays all tasks
    onToggleShowCompleted: () -> Unit = {},
    onToggleTaskComplete: (Task) -> Unit,
    onTaskClick: (Task) -> Unit,
    onMoveQuadrant: (Task, Quadrant) -> Unit,
    onOpenQuickAdd: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var focusedQuadrant by remember { mutableStateOf<Quadrant?>(null) }
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography

    Scaffold(
        backgroundColor = colors.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenQuickAdd,
                backgroundColor = colors.accent,
                contentColor = colors.textInverse,
                modifier = Modifier
                    .padding(bottom = spacing.space2)
                    .size(56.dp)
            ) {
                Icon(
                    imageVector = YieldZeroIconVectors.Add,
                    contentDescription = "Add Task",
                    modifier = Modifier.size(iconSizes.standard)
                )
            }
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter
        ) {
            val isCompact = maxWidth < 600.dp
            val isMedium = maxWidth in 600.dp..1023.dp
            val outerHorizontal = when {
                isCompact -> spacing.space4
                isMedium -> spacing.space5
                else -> spacing.space6
            }
            val gridGutter = when {
                isCompact -> spacing.space2
                isMedium -> spacing.space3
                else -> spacing.space4
            }
            val cardPadding = if (maxWidth >= 1024.dp) spacing.space4 else spacing.space3
            val topSpacer = if (isCompact) spacing.space3 else spacing.space4
            val headerBottomSpacer = if (isCompact) spacing.space2 else spacing.space3
            val bottomMargin = if (isCompact) spacing.space3 else spacing.space4

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = spacing.desktopMaxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = outerHorizontal)
            ) {
                // -----------------------------------------------------------------
                // Top Bar: Clean "Eisenhower Matrix" + Direct Settings Action
                // -----------------------------------------------------------------
                Spacer(modifier = Modifier.height(topSpacer))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = spacing.minTouchTarget),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (focusedQuadrant != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                        ) {
                            IconButton(
                                onClick = { focusedQuadrant = null },
                                modifier = Modifier.size(spacing.minTouchTarget)
                            ) {
                                Icon(
                                    imageVector = YieldZeroIconVectors.ArrowBack,
                                    contentDescription = "Back to Matrix",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(iconSizes.standard)
                                )
                            }
                            Text(
                                text = when (focusedQuadrant) {
                                    Quadrant.Q1 -> "Urgent & Important"
                                    Quadrant.Q2 -> "Not Urgent & Important"
                                    Quadrant.Q3 -> "Urgent & Unimportant"
                                    Quadrant.Q4 -> Quadrant.Q4.title
                                    null -> "Eisenhower Matrix"
                                },
                                color = colors.textPrimary,
                                style = typography.screenTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "Eisenhower Matrix",
                            color = colors.textPrimary,
                            style = typography.screenTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = YieldZeroIconVectors.Settings,
                            contentDescription = "Settings",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(iconSizes.standard)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(headerBottomSpacer))

                // -----------------------------------------------------------------
                // Quadrant Content (Single Focus or Full 2x2 Grid)
                // -----------------------------------------------------------------
                if (focusedQuadrant != null) {
                    val q = focusedQuadrant!!
                    val qTasks = remember(tasks, q, showCompleted) {
                        TaskOrdering.sortTasks(tasks.filter { it.quadrant == q && (showCompleted || !it.isCompleted) })
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomMargin)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface2)
                            .padding(vertical = cardPadding)
                    ) {
                        if (qTasks.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No tasks", color = colors.textTertiary, style = typography.bodyPrimary)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = spacing.fabClearanceBottom),
                                verticalArrangement = Arrangement.spacedBy(spacing.space2)
                            ) {
                                items(qTasks, key = { it.id }, contentType = { "task_row" }) { task ->
                                    ReferenceTaskRow(
                                        task = task,
                                        markerColor = getQuadrantColor(task.quadrant, colors),
                                        endPadding = cardPadding,
                                        onToggleComplete = { onToggleTaskComplete(task) },
                                        onClick = { onTaskClick(task) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Exact 2x2 Layout matching eisenhowermatrix2.jpg
                    TickTick2x2MatrixGrid(
                        tasks = tasks,
                        showCompleted = showCompleted,
                        gridGutter = gridGutter,
                        cardPadding = cardPadding,
                        bottomMargin = bottomMargin,
                        onToggleTaskComplete = onToggleTaskComplete,
                        onTaskClick = onTaskClick,
                        onQuadrantClick = { q -> focusedQuadrant = q },
                        onMoveQuadrant = onMoveQuadrant
                    )
                }
            }
        }
    }
}

/**
 * 2x2 Matrix Layout matching eisenhowermatrix2.jpg with Root-Level Drag-and-Drop Overlay.
 * The dragged item is rendered in a root-level overlay layer so it is NEVER clipped
 * by the 16dp rounded corners or bounds of individual quadrant cards.
 */
@Composable
private fun TickTick2x2MatrixGrid(
    tasks: List<Task>,
    showCompleted: Boolean,
    gridGutter: Dp,
    cardPadding: Dp,
    bottomMargin: Dp,
    onToggleTaskComplete: (Task) -> Unit,
    onTaskClick: (Task) -> Unit,
    onQuadrantClick: (Quadrant) -> Unit,
    onMoveQuadrant: (Task, Quadrant) -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val shapes = YieldZeroTheme.shapes
    // Active unfinished tasks always appear first (newest-first), completed tasks automatically move to bottom
    val q1Tasks = remember(tasks, showCompleted) { TaskOrdering.sortTasks(tasks.filter { it.quadrant == Quadrant.Q1 && (showCompleted || !it.isCompleted) }) }
    val q2Tasks = remember(tasks, showCompleted) { TaskOrdering.sortTasks(tasks.filter { it.quadrant == Quadrant.Q2 && (showCompleted || !it.isCompleted) }) }
    val q3Tasks = remember(tasks, showCompleted) { TaskOrdering.sortTasks(tasks.filter { it.quadrant == Quadrant.Q3 && (showCompleted || !it.isCompleted) }) }
    val q4Tasks = remember(tasks, showCompleted) { TaskOrdering.sortTasks(tasks.filter { it.quadrant == Quadrant.Q4 && (showCompleted || !it.isCompleted) }) }
    val quadrantScrollStates = remember { Quadrant.entries.associateWith { androidx.compose.foundation.lazy.LazyListState() } }

    // Pointer Drag-and-Drop Coordinate Tracking
    var draggingTask by remember { mutableStateOf<Task?>(null) }
    var dragItemInitialRect by remember { mutableStateOf(Rect.Zero) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragGlobalPosition by remember { mutableStateOf(Offset.Zero) }
    var activeDropQuadrant by remember { mutableStateOf<Quadrant?>(null) }
    val quadrantBounds = remember { HashMap<Quadrant, Rect>(4) }
    var gridRootBounds by remember { mutableStateOf(Rect.Zero) }

    val handleStartDrag: (Task, Rect, Offset) -> Unit = { task, itemRect, rootPos ->
        draggingTask = task
        dragItemInitialRect = itemRect
        dragOffset = Offset.Zero
        dragGlobalPosition = rootPos
        activeDropQuadrant = null
    }

    val handleDrag: (Offset) -> Unit = { dragDelta ->
        dragOffset += dragDelta
        dragGlobalPosition += dragDelta
        activeDropQuadrant = quadrantBounds.entries.firstOrNull { (_, rect) ->
            rect.contains(dragGlobalPosition)
        }?.key
    }

    val handleDragEnd: () -> Unit = {
        activeDropQuadrant?.let { targetQ ->
            draggingTask?.let { task ->
                if (targetQ != task.quadrant) onMoveQuadrant(task, targetQ)
            }
        }
        draggingTask = null
        dragItemInitialRect = Rect.Zero
        dragOffset = Offset.Zero
        activeDropQuadrant = null
    }

    val handleDragCancel: () -> Unit = {
        draggingTask = null
        dragItemInitialRect = Rect.Zero
        dragOffset = Offset.Zero
        activeDropQuadrant = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> gridRootBounds = coords.boundsInRoot() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomMargin)
        ) {
            // Top Row: Quadrant I (Top-Left) & Quadrant II (Top-Right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gridGutter)
            ) {
                TickTickQuadrantCard(
                    quadrant = Quadrant.Q1,
                    title = "Urgent & Important",
                    markerColor = colors.quadrant1Marker,
                    tasks = q1Tasks,
                    cardPadding = cardPadding,
                    bottomContentPadding = spacing.space1,
                    isDropTarget = (activeDropQuadrant == Quadrant.Q1 && draggingTask?.quadrant != Quadrant.Q1),
                    draggingTaskId = draggingTask?.id,
                    lazyListState = quadrantScrollStates.getValue(Quadrant.Q1),
                    onToggleTaskComplete = onToggleTaskComplete,
                    onTaskClick = onTaskClick,
                    onQuadrantClick = { onQuadrantClick(Quadrant.Q1) },
                    onStartDrag = handleStartDrag,
                    onDrag = handleDrag,
                    onDragEnd = handleDragEnd,
                    onDragCancel = handleDragCancel,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords -> quadrantBounds[Quadrant.Q1] = coords.boundsInRoot() }
                )

                TickTickQuadrantCard(
                    quadrant = Quadrant.Q2,
                    title = "Not Urgent & Important",
                    markerColor = colors.quadrant2Marker,
                    tasks = q2Tasks,
                    cardPadding = cardPadding,
                    bottomContentPadding = spacing.space1,
                    isDropTarget = (activeDropQuadrant == Quadrant.Q2 && draggingTask?.quadrant != Quadrant.Q2),
                    draggingTaskId = draggingTask?.id,
                    lazyListState = quadrantScrollStates.getValue(Quadrant.Q2),
                    onToggleTaskComplete = onToggleTaskComplete,
                    onTaskClick = onTaskClick,
                    onQuadrantClick = { onQuadrantClick(Quadrant.Q2) },
                    onStartDrag = handleStartDrag,
                    onDrag = handleDrag,
                    onDragEnd = handleDragEnd,
                    onDragCancel = handleDragCancel,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords -> quadrantBounds[Quadrant.Q2] = coords.boundsInRoot() }
                )
            }

            Spacer(modifier = Modifier.height(gridGutter))

            // Bottom Row: Quadrant III (Bottom-Left) & Quadrant IV (Bottom-Right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gridGutter)
            ) {
                TickTickQuadrantCard(
                    quadrant = Quadrant.Q3,
                    title = "Urgent & Unimportant",
                    markerColor = colors.quadrant3Marker,
                    tasks = q3Tasks,
                    cardPadding = cardPadding,
                    bottomContentPadding = spacing.space1,
                    isDropTarget = (activeDropQuadrant == Quadrant.Q3 && draggingTask?.quadrant != Quadrant.Q3),
                    draggingTaskId = draggingTask?.id,
                    lazyListState = quadrantScrollStates.getValue(Quadrant.Q3),
                    onToggleTaskComplete = onToggleTaskComplete,
                    onTaskClick = onTaskClick,
                    onQuadrantClick = { onQuadrantClick(Quadrant.Q3) },
                    onStartDrag = handleStartDrag,
                    onDrag = handleDrag,
                    onDragEnd = handleDragEnd,
                    onDragCancel = handleDragCancel,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords -> quadrantBounds[Quadrant.Q3] = coords.boundsInRoot() }
                )

                TickTickQuadrantCard(
                    quadrant = Quadrant.Q4,
                    title = Quadrant.Q4.title,
                    markerColor = colors.quadrant4Marker,
                    tasks = q4Tasks,
                    cardPadding = cardPadding,
                    bottomContentPadding = spacing.fabClearanceBottom,
                    isDropTarget = (activeDropQuadrant == Quadrant.Q4 && draggingTask?.quadrant != Quadrant.Q4),
                    draggingTaskId = draggingTask?.id,
                    lazyListState = quadrantScrollStates.getValue(Quadrant.Q4),
                    onToggleTaskComplete = onToggleTaskComplete,
                    onTaskClick = onTaskClick,
                    onQuadrantClick = { onQuadrantClick(Quadrant.Q4) },
                    onStartDrag = handleStartDrag,
                    onDrag = handleDrag,
                    onDragEnd = handleDragEnd,
                    onDragCancel = handleDragCancel,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onGloballyPositioned { coords -> quadrantBounds[Quadrant.Q4] = coords.boundsInRoot() }
                )
            }
        }

        // Root-Level Floating Drag Overlay Layer (Above all quadrants, never clipped by card boundaries)
        if (draggingTask != null && dragItemInitialRect != Rect.Zero && gridRootBounds != Rect.Zero) {
            val draggedTask = draggingTask!!
            val markerColor = getQuadrantColor(draggedTask.quadrant, colors)
            val density = LocalDensity.current
            val typography = YieldZeroTheme.typography

            val currentLeft = dragItemInitialRect.left - gridRootBounds.left + dragOffset.x
            val currentTop = dragItemInitialRect.top - gridRootBounds.top + dragOffset.y

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = currentLeft.roundToInt(),
                            y = currentTop.roundToInt()
                        )
                    }
                    .width(with(density) { dragItemInitialRect.width.toDp() })
                    .zIndex(1000f)
                    .graphicsLayer {
                        scaleX = 1.05f
                        scaleY = 1.05f
                        shadowElevation = 24f
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface3)
                    .border(1.5.dp, markerColor.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                    .padding(spacing.space2)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.5.dp, markerColor, RoundedCornerShape(4.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = draggedTask.title,
                            color = colors.textPrimary,
                            style = typography.taskRowCompact,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        draggedTask.deadlineDate?.let { date ->
                            Text(
                                text = date,
                                color = colors.textTertiary,
                                style = typography.calendarTaskChip
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Individual Quadrant Card in the 2x2 Grid matching eisenhowermatrix2.jpg.
 */
@Composable
private fun TickTickQuadrantCard(
    quadrant: Quadrant,
    title: String,
    markerColor: Color,
    tasks: List<Task>,
    cardPadding: Dp,
    bottomContentPadding: Dp,
    isDropTarget: Boolean,
    draggingTaskId: String?,
    lazyListState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    onToggleTaskComplete: (Task) -> Unit,
    onTaskClick: (Task) -> Unit,
    onQuadrantClick: () -> Unit,
    onStartDrag: (Task, Rect, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isDropTarget) markerColor.copy(alpha = 0.18f) else colors.surface2)
            .border(
                width = if (isDropTarget) 2.dp else 0.dp,
                color = if (isDropTarget) markerColor else Color.Transparent,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(vertical = cardPadding)
    ) {
        // Quadrant Header: Circular badge with Roman Numeral + Coloured Title
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = spacing.quadrantHeaderMinHeight)
                .clickable { onQuadrantClick() }
                .padding(horizontal = cardPadding, vertical = spacing.space1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            // Circular Roman Numeral Badge (Exact match to reference)
            Box(
                modifier = Modifier
                    .size(spacing.space5)
                    .clip(CircleShape)
                    .background(markerColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = quadrant.roman,
                    color = colors.textInverse,
                    style = typography.calendarTaskChip.copy(fontWeight = FontWeight.Bold)
                )
            }

            Text(
                text = title,
                color = markerColor,
                style = typography.quadrantCompactTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Task Items list (Direct rows, no nested cards)
        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onQuadrantClick() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isDropTarget) "Drop here" else "No tasks",
                    color = if (isDropTarget) markerColor else colors.textTertiary,
                    style = typography.bodySecondary
                )
            }
        } else {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.space1)
            ) {
                items(tasks, key = { it.id }, contentType = { "task_row" }) { task ->
                    val isBeingDragged = (task.id == draggingTaskId)
                    ReferenceTaskRow(
                        task = task,
                        markerColor = markerColor,
                        endPadding = cardPadding,
                        isBeingDragged = isBeingDragged,
                        onToggleComplete = { onToggleTaskComplete(task) },
                        onClick = { onTaskClick(task) },
                        onStartDrag = onStartDrag,
                        onDrag = onDrag,
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragCancel
                    )
                }
            }
        }
    }
}

/**
 * Compact task row matching TickTick reference (eisenhowermatrix2.jpg).
 * - Active: rounded checkbox outline in quadrant markerColor, clean white title.
 * - Completed: checked dark grey checkbox (#3A3A3C), subdued grey title (#7C7C80), NO strikethrough.
 * - When dragged: dimmed in source list (alpha 0.2f); rendered in root drag overlay across all quadrants.
 */
@Composable
private fun ReferenceTaskRow(
    task: Task,
    markerColor: Color,
    endPadding: Dp = 12.dp,
    isBeingDragged: Boolean = false,
    onToggleComplete: () -> Unit,
    onClick: () -> Unit,
    onStartDrag: ((Task, Rect, Offset) -> Unit)? = null,
    onDrag: ((Offset) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onDragCancel: (() -> Unit)? = null
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    var itemCoordinates by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val currentTask by rememberUpdatedState(task)
    val currentOnStartDrag by rememberUpdatedState(onStartDrag)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = spacing.taskRowMinHeight)
            .onGloballyPositioned { itemCoordinates = it }
            .then(
                if (isBeingDragged) {
                    Modifier.alpha(0.2f)
                } else {
                    Modifier
                }
            )
            .then(
                if (onStartDrag != null) {
                    Modifier.pointerInput(task.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { localOffset ->
                                val rootPos = itemCoordinates?.localToRoot(localOffset) ?: localOffset
                                val itemRect = itemCoordinates?.boundsInRoot() ?: Rect.Zero
                                currentOnStartDrag?.invoke(currentTask, itemRect, rootPos)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                currentOnDrag?.invoke(dragAmount)
                            },
                            onDragEnd = { currentOnDragEnd?.invoke() },
                            onDragCancel = { currentOnDragCancel?.invoke() }
                        )
                    }
                } else Modifier
            )
            .clickable { onClick() }
            .padding(start = spacing.space0, end = endPadding, top = spacing.spaceMicro, bottom = spacing.spaceMicro),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.space0)
    ) {
        // Dedicated 48dp Checkbox Bounding Target
        Box(
            modifier = Modifier
                .size(spacing.minTouchTarget)
                .clickable { onToggleComplete() },
            contentAlignment = Alignment.Center
        ) {
            if (task.isCompleted) {
                // Completed: Checked dark grey filled box (matches reference)
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surface3),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = YieldZeroIconVectors.Check,
                        contentDescription = "Completed",
                        tint = colors.textTertiary,
                        modifier = Modifier.size(iconSizes.micro)
                    )
                }
            } else {
                // Active: Rounded rectangle outline in quadrant's markerColor
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.5.dp, markerColor, RoundedCornerShape(4.dp))
                )
            }
        }

        // Title and Optional Deadline (Multiline wrap, no strikethrough)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                color = if (task.isCompleted) colors.textDisabled else colors.textPrimary,
                style = typography.taskRowCompact,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            task.deadlineDate?.let { date ->
                val is24Hour = LocalAppSettings.current.is24Hour
                val isToday = date.contains("Today", ignoreCase = true)
                val dateLabel = if (isToday) "Today" else date
                val formattedTime = task.deadlineTime?.let { DateTimeUtils.formatTimeForDisplay(it, is24Hour) }
                val combined = if (formattedTime != null) "$dateLabel · $formattedTime" else dateLabel
                Text(
                    text = combined,
                    color = if (isToday) colors.accent else colors.textTertiary,
                    style = typography.calendarTaskChip.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun getQuadrantColor(quadrant: Quadrant, colors: YieldZeroColorScheme): Color {
    return when (quadrant) {
        Quadrant.Q1 -> colors.quadrant1Marker
        Quadrant.Q2 -> colors.quadrant2Marker
        Quadrant.Q3 -> colors.quadrant3Marker
        Quadrant.Q4 -> colors.quadrant4Marker
    }
}
