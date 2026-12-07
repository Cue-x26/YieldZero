package com.yieldzero.prototype.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.media.PhotoPickOutcome
import com.yieldzero.prototype.media.loadAttachmentImageBitmap
import com.yieldzero.prototype.media.rememberPhotoPickerLauncher
import com.yieldzero.prototype.model.*
import com.yieldzero.prototype.notification.PlatformNotificationService
import kotlinx.coroutines.delay

/**
 * Elegant, compact Task Details Editor matching TickTick reference aesthetics.
 * - Natural borderless editable text fields (no giant black outlined boxes)
 * - Compact deadline row with calendar icon, date, optional time, and edit/remove actions
 * - Compact recurrence row with repeat icon, rule summary, and edit/remove actions
 * - Compact checklist rows with contextual overflow menu (...) for promote/delete
 * - Compact attachment thumbnail gallery with full-screen viewer
 * - Compact bottom actions respecting system insets and not covering scrollable content
 */
@Composable
fun TaskDetailsSheet(
    task: Task,
    onDismiss: () -> Unit,
    onUpdateTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    onPromoteSubtask: (Subtask, Quadrant) -> Unit,
    desktopController: DesktopAppController? = null
) {
    var title by remember(task.id) { mutableStateOf(task.title) }
    var description by remember(task.id) { mutableStateOf(task.description) }
    var quadrant by remember(task.id) { mutableStateOf(task.quadrant) }
    var isCompleted by remember(task.id) { mutableStateOf(task.isCompleted) }
    var subtasks by remember(task.id) { mutableStateOf(task.subtasks) }
    var newSubtaskText by remember(task.id) { mutableStateOf("") }
    var deadlineDate by remember(task.id) { mutableStateOf(task.deadlineDate) }
    var deadlineTime by remember(task.id) { mutableStateOf(task.deadlineTime) }
    var notifyAtDeadline by remember(task.id) { mutableStateOf(task.notifyAtDeadline) }
    var recurrenceRule by remember(task.id) { mutableStateOf(task.recurrenceRule) }
    var attachments by remember(task.id) { mutableStateOf(task.attachments) }
    var attachmentMessage by remember(task.id) { mutableStateOf<String?>(null) }
    var attachmentMessageIsError by remember(task.id) { mutableStateOf(false) }
    var promotingSubtask by remember(task.id) { mutableStateOf<Subtask?>(null) }
    var showDeadlinePicker by remember(task.id) { mutableStateOf(false) }
    var showRecurrencePicker by remember(task.id) { mutableStateOf(false) }
    var previewAttachment by remember(task.id) { mutableStateOf<TaskAttachment?>(null) }

    val appSettings = LocalAppSettings.current
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    val notificationService = remember { PlatformNotificationService() }

    fun buildUpdatedTask(): Task = task.copy(
        title = title.trim().ifEmpty { task.title },
        description = description.trim(),
        quadrant = quadrant,
        isCompleted = isCompleted,
        subtasks = subtasks,
        deadlineDate = deadlineDate,
        deadlineTime = deadlineTime,
        notifyAtDeadline = notifyAtDeadline,
        recurrenceRule = recurrenceRule,
        attachments = attachments,
        hasAttachment = attachments.isNotEmpty(),
        attachmentName = attachments.firstOrNull()?.fileName
    )

    var lastCommittedSnapshot by remember(task.id) { mutableStateOf(task) }
    var isDeletingTask by remember(task.id) { mutableStateOf(false) }
    var localItemSeq by remember(task.id) { mutableStateOf(0) }

    fun syncDeadlines(updated: Task) {
        val numericId = (updated.id.filter { it.isDigit() }.take(9).toLongOrNull()
            ?: (updated.id.hashCode().toLong() and 0x7FFFFFFFL))
        if (updated.notifyAtDeadline && !updated.isCompleted && updated.deadlineDate != null) {
            val deadlineMs = DateTimeUtils.calculateDeadlineTimestampMillis(updated.deadlineDate, updated.deadlineTime)
            val timeLabel = updated.deadlineTime?.let {
                DateTimeUtils.formatTimeForDisplay(it, appSettings.is24Hour)
            } ?: "all day"
            notificationService.scheduleDeadlineNotification(
                taskId = numericId,
                title = updated.title,
                deadlineTimeStr = "${updated.deadlineDate} ($timeLabel)",
                deadlineTimestampMs = deadlineMs
            )
        } else {
            notificationService.cancelDeadlineNotification(numericId)
        }
    }

    fun commitChanges(syncAlarm: Boolean = true) {
        if (isDeletingTask) return
        val updated = buildUpdatedTask()
        if (updated != lastCommittedSnapshot) {
            lastCommittedSnapshot = updated
            onUpdateTask(updated)
            if (syncAlarm) {
                syncDeadlines(updated)
            }
        } else if (syncAlarm && updated.notifyAtDeadline != lastCommittedSnapshot.notifyAtDeadline) {
            syncDeadlines(updated)
        }
    }

    // Debounced auto-save for typing in title / notes so focus and soft keyboard never hitch or reset
    LaunchedEffect(task.id, title, description) {
        delay(250)
        if (!isDeletingTask) {
            commitChanges(syncAlarm = false)
        }
    }

    // Flush any pending unsaved text edits cleanly if sheet is dismissed via scrim tap or Back gesture
    val currentCommit by rememberUpdatedState(::commitChanges)
    DisposableEffect(task.id) {
        onDispose {
            desktopController?.isTextInputActive = false
            if (!isDeletingTask) {
                currentCommit(true)
            }
        }
    }

    val targetAttachmentsDir = remember(task.id) {
        DatabaseService.getInstance()?.getAttachmentDirectoryPath() ?: ""
    }
    val photoPickerLauncher = rememberPhotoPickerLauncher(targetAttachmentsDir = targetAttachmentsDir) { outcome ->
        when (outcome) {
            is PhotoPickOutcome.Cancelled -> {
                // Leave existing task state untouched
            }
            is PhotoPickOutcome.Error -> {
                attachmentMessage = outcome.message
                attachmentMessageIsError = true
            }
            is PhotoPickOutcome.Success -> {
                val isDuplicate = attachments.any { existing ->
                    (existing.contentHash.isNotBlank() && existing.contentHash == outcome.contentHash) ||
                        (existing.fileName == outcome.storedFileName && existing.byteSize == outcome.byteSize)
                }
                if (isDuplicate) {
                    attachmentMessage = "Photo already attached."
                    attachmentMessageIsError = true
                } else {
                    val now = System.currentTimeMillis()
                    val newAtt = TaskAttachment(
                        id = "att_${now}_${++localItemSeq}",
                        taskId = task.id,
                        fileName = outcome.storedFileName,
                        filePath = outcome.storedFilePath,
                        byteSize = outcome.byteSize,
                        mimeType = outcome.mimeType,
                        contentHash = outcome.contentHash
                    )
                    attachments = attachments + newAtt
                    attachmentMessage = null
                    attachmentMessageIsError = false
                    commitChanges()
                }
            }
        }
    }

    val quadrantMarkerColor = when (quadrant) {
        Quadrant.Q1 -> colors.quadrant1Marker
        Quadrant.Q2 -> colors.quadrant2Marker
        Quadrant.Q3 -> colors.quadrant3Marker
        Quadrant.Q4 -> colors.quadrant4Marker
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.large)
            .background(colors.surface2)
            .padding(horizontal = spacing.space4, vertical = spacing.space3)
    ) {
        // Grab Handle
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(spacing.space8)
                .height(spacing.space1)
                .clip(shapes.pill)
                .background(colors.surface3)
        )

        Spacer(modifier = Modifier.height(spacing.space3))

        // Top Header: Quadrant Selector & Close Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Quadrant Switcher Pill
            var showQuadrantMenu by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier.defaultMinSize(minHeight = spacing.minTouchTarget),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .clip(shapes.small)
                        .background(quadrantMarkerColor.copy(alpha = 0.16f))
                        .border(1.dp, quadrantMarkerColor.copy(alpha = 0.6f), shapes.small)
                        .clickable { showQuadrantMenu = true }
                        .padding(horizontal = spacing.space3, vertical = spacing.space1),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(quadrantMarkerColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = quadrant.roman,
                            color = colors.textInverse,
                            style = typography.calendarTaskChip.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Text(
                        text = "Quadrant ${quadrant.roman}: ${quadrant.title}",
                        color = quadrantMarkerColor,
                        style = typography.quadrantCompactTitle
                    )

                    Icon(
                        YieldZeroIconVectors.ArrowDropDown,
                        contentDescription = "Change Quadrant",
                        tint = quadrantMarkerColor,
                        modifier = Modifier.size(iconSizes.small)
                    )
                }

                DropdownMenu(
                    expanded = showQuadrantMenu,
                    onDismissRequest = { showQuadrantMenu = false },
                    modifier = Modifier.background(colors.surface2)
                ) {
                    Quadrant.entries.forEach { q ->
                        val itemColor = when (q) {
                            Quadrant.Q1 -> colors.quadrant1Marker
                            Quadrant.Q2 -> colors.quadrant2Marker
                            Quadrant.Q3 -> colors.quadrant3Marker
                            Quadrant.Q4 -> colors.quadrant4Marker
                        }
                        DropdownMenuItem(onClick = {
                            quadrant = q
                            showQuadrantMenu = false
                            commitChanges()
                        }) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(itemColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = q.roman,
                                        color = colors.textInverse,
                                        style = typography.calendarTaskChip.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    text = "${q.roman} — ${q.title}",
                                    color = if (q == quadrant) itemColor else colors.textPrimary,
                                    style = typography.quadrantCompactTitle.copy(
                                        fontWeight = if (q == quadrant) FontWeight.Bold else FontWeight.Normal
                                    )
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    commitChanges()
                    onDismiss()
                },
                modifier = Modifier.size(spacing.minTouchTarget)
            ) {
                Icon(
                    YieldZeroIconVectors.Close,
                    contentDescription = "Close",
                    tint = colors.textTertiary,
                    modifier = Modifier.size(iconSizes.small)
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.space2))

        // Scrollable Body Content
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            // Field 1: Natural Editable Title (18sp Bold White, borderless)
            item(key = "field_title") {
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = {
                        Text(
                            text = "Task title",
                            color = colors.textTertiary,
                            style = typography.sectionHeading
                        )
                    },
                    textStyle = typography.sectionHeading.copy(color = colors.textPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.small)
                        .background(colors.surface2)
                        .onFocusChanged { desktopController?.isTextInputActive = it.isFocused },
                    colors = TextFieldDefaults.textFieldColors(
                        textColor = colors.textPrimary,
                        placeholderColor = colors.textTertiary,
                        cursorColor = colors.accent,
                        backgroundColor = colors.surface2,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
            }

            // Field 2: Natural Editable Description (14sp TextSecondary, borderless)
            item(key = "field_description") {
                TextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = {
                        Text(
                            text = "Add notes...",
                            color = colors.textTertiary,
                            style = typography.bodySecondary
                        )
                    },
                    textStyle = typography.bodySecondary.copy(color = colors.textSecondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .clip(shapes.small)
                        .background(colors.surface2)
                        .onFocusChanged { desktopController?.isTextInputActive = it.isFocused },
                    colors = TextFieldDefaults.textFieldColors(
                        textColor = colors.textSecondary,
                        placeholderColor = colors.textTertiary,
                        cursorColor = colors.accent,
                        backgroundColor = colors.surface2,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
            }

            // Compact Deadline Row (No loud headers)
            item(key = "row_deadline") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.small)
                        .background(colors.surface2)
                        .clickable { showDeadlinePicker = true }
                        .padding(horizontal = spacing.space3, vertical = spacing.space2),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = YieldZeroIconVectors.DateRange,
                            contentDescription = "Deadline",
                            tint = if (deadlineDate != null) colors.accent else colors.textTertiary,
                            modifier = Modifier.size(iconSizes.small)
                        )
                        Column {
                            Text(
                                text = deadlineDate ?: "No deadline",
                                color = if (deadlineDate != null) colors.textPrimary else colors.textTertiary,
                                style = typography.bodySecondary.copy(
                                    fontWeight = if (deadlineDate != null) FontWeight.Medium else FontWeight.Normal,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            deadlineTime?.let { time ->
                                val displayTime = DateTimeUtils.formatTimeForDisplay(time, appSettings.is24Hour)
                                Text(
                                    text = "at $displayTime",
                                    color = colors.textTertiary,
                                    style = typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                    ) {
                        Button(
                            onClick = { showDeadlinePicker = true },
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.surface3,
                                contentColor = colors.accent
                            ),
                            elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                            shape = shapes.small,
                            contentPadding = PaddingValues(horizontal = spacing.space3, vertical = spacing.space1),
                            modifier = Modifier.defaultMinSize(minHeight = spacing.minTouchTarget)
                        ) {
                            Text(
                                text = if (deadlineDate == null) "Set" else "Edit",
                                style = typography.buttonCompact,
                                color = colors.accent
                            )
                        }

                        if (deadlineDate != null) {
                            IconButton(
                                onClick = {
                                    deadlineDate = null
                                    deadlineTime = null
                                    notifyAtDeadline = false
                                    commitChanges()
                                },
                                modifier = Modifier.size(spacing.minTouchTarget)
                            ) {
                                Icon(
                                    YieldZeroIconVectors.Clear,
                                    contentDescription = "Remove Deadline",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(iconSizes.micro)
                                )
                            }
                        }
                    }
                }
            }

            // Compact Deadline Notification Toggle (when deadline is set)
            if (deadlineDate != null) {
                item(key = "row_notify") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.small)
                            .background(colors.surface2)
                            .padding(horizontal = spacing.space3, vertical = spacing.space2),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                        ) {
                            Icon(
                                imageVector = if (notifyAtDeadline) YieldZeroIconVectors.NotificationsActive else YieldZeroIconVectors.NotificationsNone,
                                contentDescription = "Notify at deadline",
                                tint = if (notifyAtDeadline) colors.accent else colors.textTertiary,
                                modifier = Modifier.size(iconSizes.small)
                            )
                            Column {
                                Text(
                                    text = "Notify at deadline",
                                    color = colors.textPrimary,
                                    style = typography.bodySecondary.copy(fontWeight = FontWeight.Medium)
                                )
                                val formattedAlertTime = deadlineTime?.let {
                                    DateTimeUtils.formatTimeForDisplay(it, appSettings.is24Hour)
                                }
                                Text(
                                    text = if (formattedAlertTime != null) "Alert when due ($formattedAlertTime)" else "Alert on deadline date",
                                    color = colors.textTertiary,
                                    style = typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                        Switch(
                            checked = notifyAtDeadline,
                            onCheckedChange = {
                                notifyAtDeadline = it
                                commitChanges()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.accent,
                                checkedTrackColor = colors.accentMuted,
                                uncheckedThumbColor = colors.textTertiary,
                                uncheckedTrackColor = colors.surface3
                            )
                        )
                    }
                }
            }

            // Compact Recurrence Row (No loud headers)
            item(key = "row_recurrence") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.small)
                        .background(colors.surface2)
                        .clickable { showRecurrencePicker = true }
                        .padding(horizontal = spacing.space3, vertical = spacing.space2),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = YieldZeroIconVectors.Repeat,
                            contentDescription = "Recurrence",
                            tint = if (recurrenceRule != null) colors.accent else colors.textTertiary,
                            modifier = Modifier.size(iconSizes.small)
                        )
                        Text(
                            text = recurrenceRule?.toDisplayString() ?: "Does not repeat",
                            color = if (recurrenceRule != null) colors.textPrimary else colors.textTertiary,
                            style = typography.bodySecondary.copy(
                                fontWeight = if (recurrenceRule != null) FontWeight.Medium else FontWeight.Normal
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                    ) {
                        Button(
                            onClick = { showRecurrencePicker = true },
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.surface3,
                                contentColor = colors.accent
                            ),
                            elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                            shape = shapes.small,
                            contentPadding = PaddingValues(horizontal = spacing.space3, vertical = spacing.space1),
                            modifier = Modifier.defaultMinSize(minHeight = spacing.minTouchTarget)
                        ) {
                            Text(
                                text = if (recurrenceRule == null) "Set" else "Edit",
                                style = typography.buttonCompact,
                                color = colors.accent
                            )
                        }

                        if (recurrenceRule != null) {
                            IconButton(
                                onClick = {
                                    recurrenceRule = null
                                    commitChanges()
                                },
                                modifier = Modifier.size(spacing.minTouchTarget)
                            ) {
                                Icon(
                                    YieldZeroIconVectors.Clear,
                                    contentDescription = "Remove Recurrence",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(iconSizes.micro)
                                )
                            }
                        }
                    }
                }
            }

            // Compact Checklist / Subtasks Section
            item(key = "section_subtasks") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.small)
                        .background(colors.surface2)
                        .padding(spacing.space3)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val completedCount = subtasks.count { it.isCompleted }
                        Text(
                            text = if (subtasks.isEmpty()) "Checklist" else "Checklist ($completedCount/${subtasks.size})",
                            color = colors.textTertiary,
                            style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.space2))

                    if (subtasks.isEmpty()) {
                        Text(
                            text = "No items",
                            color = colors.textTertiary,
                            style = typography.labelMedium,
                            modifier = Modifier.padding(vertical = spacing.space1)
                        )
                    } else {
                        subtasks.forEach { subtask ->
                            var showItemMenu by remember { mutableStateOf(false) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = spacing.spaceMicro),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.size(spacing.minTouchTarget),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Checkbox(
                                            checked = subtask.isCompleted,
                                            onCheckedChange = { checked ->
                                                subtasks = subtasks.map {
                                                    if (it.id == subtask.id) it.copy(isCompleted = checked, wasCompletedBeforeParent = checked) else it
                                                }
                                                commitChanges()
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = colors.accent,
                                                uncheckedColor = colors.textTertiary,
                                                checkmarkColor = colors.textInverse
                                            ),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Text(
                                        text = subtask.title,
                                        color = if (subtask.isCompleted) colors.textTertiary else colors.textPrimary,
                                        style = typography.bodySecondary,
                                        textDecoration = if (subtask.isCompleted) TextDecoration.LineThrough else null,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Contextual 3-Dot Overflow Menu for Subtask
                                Box {
                                    IconButton(
                                        onClick = { showItemMenu = true },
                                        modifier = Modifier.size(spacing.minTouchTarget)
                                    ) {
                                        Icon(
                                            YieldZeroIconVectors.MoreVert,
                                            contentDescription = "Options",
                                            tint = colors.textTertiary,
                                            modifier = Modifier.size(iconSizes.micro)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showItemMenu,
                                        onDismissRequest = { showItemMenu = false },
                                        modifier = Modifier.background(colors.surface3)
                                    ) {
                                        DropdownMenuItem(onClick = {
                                            showItemMenu = false
                                            promotingSubtask = subtask
                                        }) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    YieldZeroIconVectors.ArrowUpward,
                                                    contentDescription = "Move to Matrix",
                                                    tint = colors.accent,
                                                    modifier = Modifier.size(iconSizes.micro)
                                                )
                                                Text(
                                                    text = "Move to Matrix",
                                                    color = colors.textPrimary,
                                                    style = typography.bodySecondary
                                                )
                                            }
                                        }

                                        DropdownMenuItem(onClick = {
                                            showItemMenu = false
                                            subtasks = subtasks.filter { it.id != subtask.id }
                                            commitChanges()
                                        }) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    YieldZeroIconVectors.DeleteOutline,
                                                    contentDescription = "Delete Subtask",
                                                    tint = colors.danger,
                                                    modifier = Modifier.size(iconSizes.micro)
                                                )
                                                Text(
                                                    text = "Delete Subtask",
                                                    color = colors.danger,
                                                    style = typography.bodySecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space2))

                    // Compact Add Subtask Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                    ) {
                        TextField(
                            value = newSubtaskText,
                            onValueChange = { newSubtaskText = it },
                            placeholder = {
                                Text(
                                    text = "Add checklist item...",
                                    color = colors.textTertiary,
                                    style = typography.labelMedium
                                )
                            },
                            singleLine = true,
                            textStyle = typography.bodySecondary.copy(color = colors.textPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = spacing.minTouchTarget)
                                .clip(shapes.small)
                                .background(colors.surface2)
                                .onFocusChanged { desktopController?.isTextInputActive = it.isFocused },
                            colors = TextFieldDefaults.textFieldColors(
                                textColor = colors.textPrimary,
                                placeholderColor = colors.textTertiary,
                                cursorColor = colors.accent,
                                backgroundColor = colors.surface2,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )

                        Button(
                            onClick = {
                                if (newSubtaskText.isNotBlank()) {
                                    val newId = "s_${System.currentTimeMillis()}_${++localItemSeq}"
                                    subtasks = subtasks + Subtask(newId, newSubtaskText.trim())
                                    newSubtaskText = ""
                                    commitChanges()
                                }
                            },
                            enabled = newSubtaskText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.accent,
                                disabledBackgroundColor = colors.surface3
                            ),
                            shape = shapes.small,
                            elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                            contentPadding = PaddingValues(horizontal = spacing.space3),
                            modifier = Modifier.defaultMinSize(minHeight = spacing.minTouchTarget)
                        ) {
                            Text(
                                text = "Add",
                                color = if (newSubtaskText.isNotBlank()) colors.textInverse else colors.textTertiary,
                                style = typography.buttonCompact
                            )
                        }
                    }
                }
            }

            // Compact Attachments Section
            item(key = "section_attachments") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.small)
                        .background(colors.surface2)
                        .padding(spacing.space3)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (attachments.isEmpty()) "Attachments" else "Attachments (${attachments.size})",
                            color = colors.textTertiary,
                            style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
                        )

                        Button(
                            onClick = {
                                attachmentMessage = null
                                attachmentMessageIsError = false
                                photoPickerLauncher.launch()
                            },
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.surface3,
                                contentColor = colors.accent
                            ),
                            elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                            shape = shapes.small,
                            contentPadding = PaddingValues(horizontal = spacing.space2, vertical = spacing.space1),
                            modifier = Modifier.defaultMinSize(minHeight = spacing.minTouchTarget)
                        ) {
                            Icon(
                                YieldZeroIconVectors.AddAPhoto,
                                contentDescription = "Add Photo",
                                tint = colors.accent,
                                modifier = Modifier.size(iconSizes.micro)
                            )
                            Spacer(modifier = Modifier.width(spacing.space1))
                            Text(
                                text = "Add Photo",
                                style = typography.buttonCompact,
                                color = colors.accent
                            )
                        }
                    }

                    attachmentMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(spacing.space1))
                        Text(
                            text = msg,
                            color = if (attachmentMessageIsError) colors.danger else colors.textSecondary,
                            style = typography.labelSmall
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.space2))

                    if (attachments.isEmpty()) {
                        Text(
                            text = "No photos",
                            color = colors.textTertiary,
                            style = typography.labelSmall
                        )
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(attachments, key = { it.id }) { att ->
                                val resolvedPath = remember(att.filePath, att.fileName) {
                                    resolveAttachmentPath(att)
                                }
                                val thumbnailBitmap by produceState<ImageBitmap?>(
                                    initialValue = null,
                                    key1 = resolvedPath
                                ) {
                                    value = loadAttachmentImageBitmap(resolvedPath, maxDimensionPx = 192)
                                }

                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(shapes.small)
                                        .background(colors.surface3)
                                        .border(1.dp, colors.borderSubtle, shapes.small)
                                        .clickable { previewAttachment = att }
                                ) {
                                    if (thumbnailBitmap != null) {
                                        Image(
                                            bitmap = thumbnailBitmap!!,
                                            contentDescription = att.fileName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxSize().padding(4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                YieldZeroIconVectors.Image,
                                                contentDescription = "Thumbnail",
                                                tint = colors.accent,
                                                modifier = Modifier.size(iconSizes.standard)
                                            )
                                            Text(
                                                text = att.fileName.takeLast(8),
                                                color = colors.textTertiary,
                                                style = typography.calendarTaskChip,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Compact Delete Badge
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(colors.background.copy(alpha = 0.78f))
                                            .clickable {
                                                attachments = attachments.filter { it.id != att.id }
                                                attachmentMessage = null
                                                commitChanges()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            YieldZeroIconVectors.Close,
                                            contentDescription = "Remove",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(iconSizes.micro)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space3))

        // Compact Bottom Actions: Complete/Reopen & Immediate Delete
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            Button(
                onClick = {
                    val newCompleted = !isCompleted
                    isCompleted = newCompleted
                    // Subtask Parent Completion Snapshot & Restoration (PRODUCT_SPEC §6)
                    subtasks = if (newCompleted) {
                        subtasks.map { sub ->
                            sub.copy(
                                isCompleted = true,
                                wasCompletedBeforeParent = sub.isCompleted
                            )
                        }
                    } else {
                        subtasks.map { sub ->
                            sub.copy(
                                isCompleted = sub.wasCompletedBeforeParent,
                                wasCompletedBeforeParent = false
                            )
                        }
                    }
                    commitChanges()
                },
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = if (isCompleted) colors.surface3 else colors.accent
                ),
                shape = shapes.small,
                elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(spacing.space12)
            ) {
                Text(
                    text = if (isCompleted) "Reopen Task" else "Mark Complete",
                    color = if (isCompleted) colors.textPrimary else colors.textInverse,
                    style = typography.button,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = {
                    if (isDeletingTask) return@Button
                    isDeletingTask = true
                    val numericId = (task.id.filter { it.isDigit() }.take(9).toLongOrNull()
                        ?: (task.id.hashCode().toLong() and 0x7FFFFFFFL))
                    notificationService.cancelDeadlineNotification(numericId)
                    onDeleteTask(task)
                    onDismiss()
                },
                enabled = !isDeletingTask,
                colors = ButtonDefaults.buttonColors(backgroundColor = colors.dangerMuted),
                shape = shapes.small,
                elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .width(96.dp)
                    .height(spacing.space12)
            ) {
                Text(
                    text = "Delete",
                    color = colors.danger,
                    style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Subtask Promotion Dialog
        promotingSubtask?.let { sub ->
            AlertDialog(
                onDismissRequest = { promotingSubtask = null },
                backgroundColor = colors.surface2,
                title = {
                    Text(
                        text = "Move to Matrix",
                        color = colors.textPrimary,
                        style = typography.dialogTitle
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Choose a quadrant for \"${sub.title}\":",
                            color = colors.textTertiary,
                            style = typography.bodySecondary
                        )
                        Spacer(modifier = Modifier.height(spacing.space2))
                        Quadrant.entries.forEach { q ->
                            val markerCol = when (q) {
                                Quadrant.Q1 -> colors.quadrant1Marker
                                Quadrant.Q2 -> colors.quadrant2Marker
                                Quadrant.Q3 -> colors.quadrant3Marker
                                Quadrant.Q4 -> colors.quadrant4Marker
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = spacing.minTouchTarget)
                                    .clickable {
                                        // Detach from parent and promote
                                        subtasks = subtasks.filter { it.id != sub.id }
                                        commitChanges()
                                        onPromoteSubtask(sub, q)
                                        promotingSubtask = null
                                    }
                                    .padding(vertical = spacing.space2),
                                horizontalArrangement = Arrangement.spacedBy(spacing.space2),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(markerCol),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = q.roman,
                                        color = colors.textInverse,
                                        style = typography.calendarTaskChip.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(q.title, color = colors.textPrimary, style = typography.bodySecondary)
                            }
                        }
                    }
                },
                buttons = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { promotingSubtask = null }) {
                            Text("Cancel", color = colors.textTertiary, style = typography.buttonCompact)
                        }
                    }
                }
            )
        }

        // Dedicated Deadline Picker Dialog (Cross-Platform Compose)
        if (showDeadlinePicker) {
            DeadlinePickerDialog(
                currentDate = deadlineDate,
                currentTime = deadlineTime,
                currentNotify = notifyAtDeadline,
                onDismiss = { showDeadlinePicker = false },
                onSave = { date, time, notify ->
                    deadlineDate = date
                    deadlineTime = time
                    notifyAtDeadline = notify
                    commitChanges()
                    showDeadlinePicker = false
                }
            )
        }

        // Dedicated Recurrence Picker Dialog
        if (showRecurrencePicker) {
            RecurrencePickerDialog(
                currentRule = recurrenceRule,
                onDismiss = { showRecurrencePicker = false },
                onSave = { rule ->
                    recurrenceRule = rule
                    commitChanges()
                    showRecurrencePicker = false
                }
            )
        }

        // Framed Image Attachment Preview Dialog
        previewAttachment?.let { att ->
            AttachmentPreviewDialog(
                attachment = att,
                onDismiss = { previewAttachment = null },
                onRemove = {
                    attachments = attachments.filter { it.id != att.id }
                    previewAttachment = null
                    commitChanges()
                }
            )
        }
    }
}

private fun resolveAttachmentPath(att: TaskAttachment): String {
    val explicit = att.filePath.takeIf { it.isNotBlank() }
    if (explicit != null && java.io.File(explicit).let { it.exists() && it.isFile }) {
        return explicit
    }
    return DatabaseService.getInstance()?.getAttachmentFile(att.fileName)?.absolutePath
        ?: explicit
        ?: ""
}

@Composable
private fun AttachmentPreviewDialog(
    attachment: TaskAttachment,
    onDismiss: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes
    val iconSizes = YieldZeroTheme.iconSizes

    val resolvedPath = remember(attachment.filePath, attachment.fileName) {
        resolveAttachmentPath(attachment)
    }
    var isLoading by remember(resolvedPath) { mutableStateOf(true) }
    var fullImageBitmap by remember(resolvedPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(resolvedPath) {
        isLoading = true
        fullImageBitmap = loadAttachmentImageBitmap(resolvedPath, maxDimensionPx = 1600)
        isLoading = false
    }

    val currentLoading = isLoading
    val currentBitmap = fullImageBitmap

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.space4)
                .widthIn(max = 520.dp),
            shape = shapes.medium,
            color = colors.surface2,
            border = BorderStroke(1.dp, colors.divider),
            elevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.space4),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.space3)
            ) {
                // Header row cleanly separated from preview container
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = attachment.fileName,
                        color = colors.textPrimary,
                        style = typography.dialogTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            YieldZeroIconVectors.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(iconSizes.small)
                        )
                    }
                }

                // Framed Image Box
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 420.dp)
                        .clip(shapes.small)
                        .background(colors.surface1)
                        .border(1.dp, colors.divider, shapes.small)
                        .padding(spacing.space2),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        currentLoading -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.height(spacing.space2))
                                Text(
                                    text = "Loading preview...",
                                    color = colors.textTertiary,
                                    style = typography.bodySecondary
                                )
                            }
                        }

                        currentBitmap != null -> {
                            val maxFrameH = 400.dp
                            val aspect = currentBitmap.width.toFloat() / currentBitmap.height.toFloat().coerceAtLeast(1f)
                            val heightAtMaxWidth = maxWidth / aspect
                            val (targetW, targetH) = if (heightAtMaxWidth <= maxFrameH) {
                                maxWidth to heightAtMaxWidth
                            } else {
                                (maxFrameH * aspect).coerceAtMost(maxWidth) to maxFrameH
                            }
                            Image(
                                bitmap = currentBitmap,
                                contentDescription = attachment.fileName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(width = targetW, height = targetH)
                            )
                        }

                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    YieldZeroIconVectors.Image,
                                    contentDescription = "Attachment Preview",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(iconSizes.large)
                                )
                                Spacer(modifier = Modifier.height(spacing.space2))
                                Text(
                                    text = "Image preview unavailable",
                                    color = colors.textSecondary,
                                    style = typography.bodySecondaryMedium
                                )
                            }
                        }
                    }
                }

                // File metadata line
                val formatDisplay = when {
                    attachment.mimeType.contains("png", ignoreCase = true) -> "PNG"
                    attachment.mimeType.contains("webp", ignoreCase = true) -> "WEBP"
                    attachment.mimeType.contains("gif", ignoreCase = true) -> "GIF"
                    attachment.mimeType.contains("jpeg", ignoreCase = true) ||
                        attachment.mimeType.contains("jpg", ignoreCase = true) -> "JPEG"
                    else -> attachment.mimeType.substringAfterLast('/').uppercase()
                }
                val sizeText = if (attachment.byteSize >= 1024L) {
                    "${attachment.byteSize / 1024L} KB"
                } else {
                    "${attachment.byteSize} B"
                }
                val dimsText = currentBitmap?.let { " • ${it.width} × ${it.height}" }.orEmpty()
                Text(
                    text = "$sizeText • $formatDisplay$dimsText",
                    color = colors.textTertiary,
                    style = typography.labelSmall.copy(fontFeatureSettings = "tnum")
                )

                // Footer actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onRemove) {
                        Text("Remove", color = colors.danger, style = typography.buttonCompact)
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.surface3,
                            contentColor = colors.accent
                        ),
                        shape = shapes.small,
                        elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp)
                    ) {
                        Text("Close", color = colors.accent, style = typography.buttonCompact)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurrencePickerDialog(
    currentRule: RecurrenceRule?,
    onDismiss: () -> Unit,
    onSave: (RecurrenceRule?) -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    val appSettings = LocalAppSettings.current
    var selectedInterval by remember { mutableStateOf(currentRule?.interval ?: RecurrenceInterval.DAILY) }
    var intervalValue by remember { mutableStateOf(currentRule?.intervalValue ?: 1) }
    var selectedDays by remember { mutableStateOf(currentRule?.daysOfWeek ?: setOf(1, 3, 5)) }
    var isEnabled by remember { mutableStateOf(currentRule != null) }

    val daysOfWeekLabels = remember(appSettings.firstDayOfWeek) {
        WeekCalendarUtils.orderedWeekdays(appSettings.firstDayOfWeek).map { dow ->
            dow to WeekCalendarUtils.weekdayInitial(dow)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        backgroundColor = colors.surface2,
        shape = shapes.medium,
        title = {
            Text(
                text = "Repeat",
                color = colors.textPrimary,
                style = typography.dialogTitle
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Enable/Disable Recurrence
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Repeat this task", color = colors.textPrimary, style = typography.bodySecondary)
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { isEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.accent,
                            checkedTrackColor = colors.accentMuted,
                            uncheckedThumbColor = colors.textTertiary,
                            uncheckedTrackColor = colors.surface3
                        )
                    )
                }

                if (isEnabled) {
                    // Interval Selection Chips
                    Text("FREQUENCY:", color = colors.textTertiary, style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.space1)) {
                        RecurrenceInterval.values().forEach { interval ->
                            val isSelected = (selectedInterval == interval)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(shapes.small)
                                    .background(if (isSelected) colors.accentMuted else colors.surface3)
                                    .border(1.dp, if (isSelected) colors.accent else Color.Transparent, shapes.small)
                                    .clickable { selectedInterval = interval }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = interval.displayName,
                                    color = if (isSelected) colors.accent else colors.textTertiary,
                                    style = typography.labelSmall.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                )
                            }
                        }
                    }

                    // Stepper for intervalValue (Every N periods)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Every:", color = colors.textTertiary, style = typography.labelMedium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.space2)) {
                            IconButton(
                                onClick = { if (intervalValue > 1) intervalValue-- },
                                modifier = Modifier.size(spacing.minTouchTarget).background(colors.surface3, RoundedCornerShape(4.dp))
                            ) {
                                Icon(
                                    imageVector = YieldZeroIconVectors.Remove,
                                    contentDescription = "Decrease Interval",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(iconSizes.small)
                                )
                            }
                            val unitName = when (selectedInterval) {
                                RecurrenceInterval.DAILY -> if (intervalValue > 1) "days" else "day"
                                RecurrenceInterval.WEEKLY -> if (intervalValue > 1) "weeks" else "week"
                                RecurrenceInterval.MONTHLY -> if (intervalValue > 1) "months" else "month"
                                RecurrenceInterval.YEARLY -> if (intervalValue > 1) "years" else "year"
                            }
                            Text(
                                text = "$intervalValue $unitName",
                                color = colors.textPrimary,
                                style = typography.tabularMono.copy(fontWeight = FontWeight.Bold)
                            )
                            IconButton(
                                onClick = { if (intervalValue < 30) intervalValue++ },
                                modifier = Modifier.size(spacing.minTouchTarget).background(colors.surface3, RoundedCornerShape(4.dp))
                            ) {
                                Icon(
                                    imageVector = YieldZeroIconVectors.Add,
                                    contentDescription = "Increase Interval",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(iconSizes.small)
                                )
                            }
                        }
                    }

                    // Weekday matching (Weekly only)
                    if (selectedInterval == RecurrenceInterval.WEEKLY) {
                        Text("ON DAYS:", color = colors.textTertiary, style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            daysOfWeekLabels.forEach { (dow, label) ->
                                val isSelected = selectedDays.contains(dow)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (isSelected) colors.accent else colors.surface3)
                                        .clickable {
                                            selectedDays = if (isSelected) {
                                                if (selectedDays.size > 1) selectedDays - dow else selectedDays
                                            } else {
                                                selectedDays + dow
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) colors.textInverse else colors.textTertiary,
                                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.space4, vertical = spacing.space2),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textTertiary, style = typography.buttonCompact)
                }
                Button(
                    onClick = {
                        if (isEnabled) {
                            val rule = RecurrenceRule(
                                interval = selectedInterval,
                                intervalValue = intervalValue,
                                daysOfWeek = if (selectedInterval == RecurrenceInterval.WEEKLY) selectedDays else emptySet()
                            )
                            onSave(rule)
                        } else {
                            onSave(null)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(backgroundColor = colors.accent),
                    shape = shapes.small
                ) {
                    Text("Apply Rule", color = colors.textInverse, style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    )
}

@Composable
private fun DeadlinePickerDialog(
    currentDate: String?,
    currentTime: String?,
    currentNotify: Boolean,
    onDismiss: () -> Unit,
    onSave: (date: String?, time: String?, notify: Boolean) -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    val appSettings = LocalAppSettings.current
    val focusManager = LocalFocusManager.current
    val today = remember { DateTimeUtils.currentLocalDate() }
    var mode by remember {
        mutableStateOf(
            when {
                currentDate == null -> DeadlineDialogMode.NONE
                currentTime != null -> DeadlineDialogMode.DATE_TIME
                else -> DeadlineDialogMode.DATE_ONLY
            }
        )
    }

    var selectedDate by remember {
        mutableStateOf(
            currentDate?.let { raw ->
                DateTimeUtils.parseDeadlineDate(raw, today)?.let { DateTimeUtils.formatHumanDate(it) } ?: raw
            } ?: DateTimeUtils.formatHumanDate(today)
        )
    }
    val initialParsedTime = remember(currentTime) { DateTimeUtils.parseClockTime24(currentTime) ?: (15 to 0) }
    var selectedTime by remember {
        mutableStateOf(DateTimeUtils.formatClockTime24(initialParsedTime.first, initialParsedTime.second))
    }
    var notify by remember { mutableStateOf(currentNotify) }

    val initialParsed = remember(currentDate, today) {
        DateTimeUtils.parseDeadlineDate(selectedDate, today) ?: today
    }
    var calYear by remember { mutableStateOf(initialParsed.year) }
    var calMonth by remember { mutableStateOf(initialParsed.monthValue) }

    val quickPresets = remember(today) { DateTimeUtils.buildDeadlineShortcuts(today) }
    val timePresets = listOf("09:00", "12:00", "15:00", "18:00", "21:00")

    var hourValue by remember { mutableStateOf(initialParsedTime.first) }
    var minuteValue by remember { mutableStateOf(initialParsedTime.second) }

    fun displayedHourText(h24: Int, is24Hour: Boolean): String {
        val h = if (is24Hour) h24 else DateTimeUtils.to12HourParts(h24).first
        return h.toString().padStart(2, '0')
    }

    var hourField by remember {
        mutableStateOf(TextFieldValue(displayedHourText(initialParsedTime.first, appSettings.is24Hour)))
    }
    var minuteField by remember {
        mutableStateOf(TextFieldValue(initialParsedTime.second.toString().padStart(2, '0')))
    }
    var hourFocused by remember { mutableStateOf(false) }
    var minuteFocused by remember { mutableStateOf(false) }
    var timeInputError by remember { mutableStateOf<String?>(null) }

    // Keep text fields synchronized if global 12h/24h preference toggles while dialog is open
    LaunchedEffect(appSettings.is24Hour) {
        hourField = TextFieldValue(displayedHourText(hourValue, appSettings.is24Hour))
        timeInputError = null
    }

    fun updateTime(h24: Int, m: Int, syncFields: Boolean = true) {
        hourValue = h24.coerceIn(0, 23)
        minuteValue = m.coerceIn(0, 59)
        selectedTime = DateTimeUtils.formatClockTime24(hourValue, minuteValue)
        if (syncFields) {
            hourField = TextFieldValue(displayedHourText(hourValue, appSettings.is24Hour))
            minuteField = TextFieldValue(minuteValue.toString().padStart(2, '0'))
            timeInputError = null
        }
    }

    fun commitAndValidateTimeInputs(): Boolean {
        val hText = hourField.text.trim()
        val mText = minuteField.text.trim()
        val parsedH = if (hText.isEmpty()) {
            if (appSettings.is24Hour) hourValue else DateTimeUtils.to12HourParts(hourValue).first
        } else {
            DateTimeUtils.validateHourInput(hText, appSettings.is24Hour)
        }
        if (parsedH == null) {
            timeInputError = if (appSettings.is24Hour) "Hour must be 00–23" else "Hour must be 01–12"
            return false
        }
        val parsedM = if (mText.isEmpty()) {
            minuteValue
        } else {
            DateTimeUtils.validateMinuteInput(mText)
        }
        if (parsedM == null) {
            timeInputError = "Minute must be 00–59"
            return false
        }
        val isPmNow = DateTimeUtils.to12HourParts(hourValue).second
        val finalH24 = if (appSettings.is24Hour) parsedH else DateTimeUtils.from12HourParts(parsedH, isPmNow)
        updateTime(finalH24, parsedM, syncFields = true)
        return true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        backgroundColor = colors.surface2,
        shape = shapes.medium,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    YieldZeroIconVectors.DateRange,
                    contentDescription = "Set Task Deadline",
                    tint = colors.accent,
                    modifier = Modifier.size(iconSizes.standard)
                )
                Text(
                    text = "Set Task Deadline",
                    color = colors.textPrimary,
                    style = typography.dialogTitle
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Mode Selector Chips: No Deadline | Date-only | Date & Time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                ) {
                    val modes = listOf(
                        DeadlineDialogMode.NONE to "No Deadline",
                        DeadlineDialogMode.DATE_ONLY to "Date-only",
                        DeadlineDialogMode.DATE_TIME to "Date & Time"
                    )
                    modes.forEach { (m, label) ->
                        val isSel = (mode == m)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shapes.small)
                                .background(if (isSel) colors.accentMuted else colors.surface3)
                                .border(
                                    1.dp,
                                    if (isSel) colors.accent else Color.Transparent,
                                    shapes.small
                                )
                                .clickable {
                                    mode = m
                                    if (m == DeadlineDialogMode.DATE_TIME && !notify) {
                                        notify = true
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSel) colors.accent else colors.textTertiary,
                                style = typography.labelSmall.copy(fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                            )
                        }
                    }
                }

                if (mode != DeadlineDialogMode.NONE) {
                    // Quick Presets (dynamically anchored to today; Friday shortcut removed)
                    val selectedLocalDate = DateTimeUtils.parseDeadlineDate(selectedDate, today)
                    Text(
                        text = "QUICK PRESETS",
                        color = colors.textTertiary,
                        style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickPresets.chunked(2).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowPresets.forEach { shortcut ->
                                    val shortcutDate = DateTimeUtils.parseDeadlineDate(shortcut.isoDate, today)
                                    val isSel = (selectedLocalDate != null && selectedLocalDate == shortcutDate) ||
                                        selectedDate == shortcut.formattedDate || selectedDate == shortcut.isoDate
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isSel) colors.accentMuted else colors.surface3)
                                            .border(
                                                1.dp,
                                                if (isSel) colors.accent else Color.Transparent,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .clickable {
                                                selectedDate = shortcut.formattedDate
                                                DateTimeUtils.parseDeadlineDate(shortcut.isoDate, today)?.let { parsed ->
                                                    calYear = parsed.year
                                                    calMonth = parsed.monthValue
                                                }
                                            }
                                            .padding(vertical = 8.dp, horizontal = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = shortcut.label,
                                            color = if (isSel) colors.accent else colors.textPrimary,
                                            style = typography.labelSmall.copy(
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Interactive Calendar Month Grid
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.small)
                            .background(colors.surface1)
                            .padding(spacing.space2)
                    ) {
                        // Month Stepper Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (calMonth == 1) {
                                        calMonth = 12
                                        calYear -= 1
                                    } else {
                                        calMonth -= 1
                                    }
                                },
                                modifier = Modifier.size(spacing.minTouchTarget)
                            ) {
                                Icon(
                                    YieldZeroIconVectors.ChevronLeft,
                                    contentDescription = "Previous Month",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(iconSizes.small)
                                )
                            }

                            Text(
                                text = "${DateTimeUtils.fullMonthNames.getOrElse(calMonth - 1) { "Month" }} $calYear",
                                color = colors.textPrimary,
                                style = typography.bodySecondaryMedium.copy(fontWeight = FontWeight.Bold)
                            )

                            IconButton(
                                onClick = {
                                    if (calMonth == 12) {
                                        calMonth = 1
                                        calYear += 1
                                    } else {
                                        calMonth += 1
                                    }
                                },
                                modifier = Modifier.size(spacing.minTouchTarget)
                            ) {
                                Icon(
                                    YieldZeroIconVectors.ChevronRight,
                                    contentDescription = "Next Month",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(iconSizes.small)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Weekdays Row aligned to global firstDayOfWeek
                        val orderedWeekdays = WeekCalendarUtils.orderedWeekdays(appSettings.firstDayOfWeek)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            orderedWeekdays.forEach { dow ->
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = WeekCalendarUtils.weekdayShort2(dow),
                                        color = if (dow == 7) colors.danger else colors.textTertiary,
                                        style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Calendar Day Cells
                        val daysCount = HabitStreakCalculator.daysInMonth(calYear, calMonth)
                        val leadBlanks = WeekCalendarUtils.leadingBlanksForMonth(
                            calYear,
                            calMonth,
                            appSettings.firstDayOfWeek
                        )
                        val totalCells = leadBlanks + daysCount
                        val totalRows = (totalCells + 6) / 7
                        val selectedParsedDate = DateTimeUtils.parseDeadlineDate(selectedDate, today)

                        for (r in 0 until totalRows) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                for (c in 0 until 7) {
                                    val cellIndex = r * 7 + c
                                    val dayNum = cellIndex - leadBlanks + 1
                                    if (dayNum in 1..daysCount) {
                                        val dayHuman = DateTimeUtils.formatHumanDate(calYear, calMonth, dayNum)
                                        val isSel = selectedParsedDate?.let {
                                            it.year == calYear && it.monthValue == calMonth && it.dayOfMonth == dayNum
                                        } ?: false
                                        val isTodayCell = (calYear == today.year &&
                                            calMonth == today.monthValue &&
                                            dayNum == today.dayOfMonth)

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(if (isSel) colors.accent else Color.Transparent)
                                                .then(
                                                    if (isTodayCell && !isSel) {
                                                        Modifier.border(1.dp, colors.accent.copy(alpha = 0.6f), CircleShape)
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .clickable {
                                                    selectedDate = dayHuman
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$dayNum",
                                                color = if (isSel) colors.textInverse else colors.textPrimary,
                                                style = typography.calendarDate.copy(fontWeight = if (isSel || isTodayCell) FontWeight.Bold else FontWeight.Normal)
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // Time Picker & Presets (when Date & Time mode)
                    if (mode == DeadlineDialogMode.DATE_TIME) {
                        Text(
                            text = "TIME PRESETS & CUSTOM TIME",
                            color = colors.textTertiary,
                            style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        )

                        // Presets (formatted cleanly according to 12h / 24h setting)
                        val presetRows = if (appSettings.is24Hour) {
                            listOf(timePresets)
                        } else {
                            timePresets.chunked(3)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            presetRows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    rowItems.forEach { tp ->
                                        val isSel = (selectedTime == tp)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (isSel) colors.accentMuted else colors.surface3)
                                                .border(
                                                    1.dp,
                                                    if (isSel) colors.accent else Color.Transparent,
                                                    RoundedCornerShape(4.dp)
                                                )
                                                .clickable {
                                                    val parsed = DateTimeUtils.parseClockTime24(tp) ?: (15 to 0)
                                                    updateTime(parsed.first, parsed.second, syncFields = true)
                                                }
                                                .padding(vertical = 6.dp, horizontal = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = DateTimeUtils.formatTimeForDisplay(tp, appSettings.is24Hour),
                                                color = if (isSel) colors.accent else colors.textPrimary,
                                                style = typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (!appSettings.is24Hour && rowItems.size < 3) {
                                        repeat(3 - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        // Custom Steppers + Direct Numeric Editing (1-minute granularity, 12h/24h aware)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.small)
                                .background(colors.surface1)
                                .padding(horizontal = spacing.space2, vertical = spacing.space2),
                            verticalArrangement = Arrangement.spacedBy(spacing.space2)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // HOUR: [-] [editable numeric box] [+]
                                IconButton(
                                    onClick = {
                                        val newH = if (hourValue == 0) 23 else hourValue - 1
                                        updateTime(newH, minuteValue, syncFields = true)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = YieldZeroIconVectors.Remove,
                                        contentDescription = "Decrease Hour",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(iconSizes.micro)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(46.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.surface3)
                                        .border(
                                            1.dp,
                                            if (hourFocused) colors.accent else colors.divider,
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicTextField(
                                        value = hourField,
                                        onValueChange = { tfv ->
                                            val digits = tfv.text.filter { it.isDigit() }.take(2)
                                            hourField = tfv.copy(
                                                text = digits,
                                                selection = TextRange(digits.length.coerceAtMost(tfv.selection.end))
                                            )
                                            if (digits.isEmpty()) {
                                                timeInputError = null
                                            } else {
                                                val parsedH = DateTimeUtils.validateHourInput(digits, appSettings.is24Hour)
                                                if (parsedH != null) {
                                                    timeInputError = null
                                                    val isPmNow = DateTimeUtils.to12HourParts(hourValue).second
                                                    val newH24 = if (appSettings.is24Hour) {
                                                        parsedH
                                                    } else {
                                                        DateTimeUtils.from12HourParts(parsedH, isPmNow)
                                                    }
                                                    updateTime(newH24, minuteValue, syncFields = false)
                                                } else {
                                                    timeInputError = if (appSettings.is24Hour) {
                                                        "Enter hour 00–23"
                                                    } else {
                                                        "Enter hour 01–12"
                                                    }
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Next
                                        ),
                                        textStyle = typography.tabularMono.copy(
                                            color = colors.accent,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        ),
                                        cursorBrush = SolidColor(colors.accent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { fs ->
                                                if (!hourFocused && fs.isFocused) {
                                                    hourField = hourField.copy(
                                                        selection = TextRange(0, hourField.text.length)
                                                    )
                                                } else if (hourFocused && !fs.isFocused) {
                                                    val raw = hourField.text.trim()
                                                    if (raw.isEmpty()) {
                                                        hourField = TextFieldValue(
                                                            displayedHourText(hourValue, appSettings.is24Hour)
                                                        )
                                                        timeInputError = null
                                                    } else {
                                                        val parsedH = DateTimeUtils.validateHourInput(raw, appSettings.is24Hour)
                                                        if (parsedH != null) {
                                                            val isPmNow = DateTimeUtils.to12HourParts(hourValue).second
                                                            val newH24 = if (appSettings.is24Hour) {
                                                                parsedH
                                                            } else {
                                                                DateTimeUtils.from12HourParts(parsedH, isPmNow)
                                                            }
                                                            updateTime(newH24, minuteValue, syncFields = true)
                                                        } else {
                                                            timeInputError = if (appSettings.is24Hour) {
                                                                "Enter hour 00–23"
                                                            } else {
                                                                "Enter hour 01–12"
                                                            }
                                                        }
                                                    }
                                                }
                                                hourFocused = fs.isFocused
                                            }
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val newH = if (hourValue == 23) 0 else hourValue + 1
                                        updateTime(newH, minuteValue, syncFields = true)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = YieldZeroIconVectors.Add,
                                        contentDescription = "Increase Hour",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(iconSizes.micro)
                                    )
                                }

                                Text(
                                    text = ":",
                                    color = colors.textTertiary,
                                    style = typography.tabularMono.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )

                                // MINUTE: [-] [editable numeric box, 00..59 in 1-minute steps] [+]
                                IconButton(
                                    onClick = {
                                        val newM = if (minuteValue <= 0) 59 else minuteValue - 1
                                        updateTime(hourValue, newM, syncFields = true)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = YieldZeroIconVectors.Remove,
                                        contentDescription = "Decrease Minute",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(iconSizes.micro)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(46.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.surface3)
                                        .border(
                                            1.dp,
                                            if (minuteFocused) colors.accent else colors.divider,
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicTextField(
                                        value = minuteField,
                                        onValueChange = { tfv ->
                                            val digits = tfv.text.filter { it.isDigit() }.take(2)
                                            minuteField = tfv.copy(
                                                text = digits,
                                                selection = TextRange(digits.length.coerceAtMost(tfv.selection.end))
                                            )
                                            if (digits.isEmpty()) {
                                                timeInputError = null
                                            } else {
                                                val parsedM = DateTimeUtils.validateMinuteInput(digits)
                                                if (parsedM != null) {
                                                    timeInputError = null
                                                    updateTime(hourValue, parsedM, syncFields = false)
                                                } else {
                                                    timeInputError = "Enter minute 00–59"
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                commitAndValidateTimeInputs()
                                                focusManager.clearFocus()
                                            }
                                        ),
                                        textStyle = typography.tabularMono.copy(
                                            color = colors.accent,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        ),
                                        cursorBrush = SolidColor(colors.accent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { fs ->
                                                if (!minuteFocused && fs.isFocused) {
                                                    minuteField = minuteField.copy(
                                                        selection = TextRange(0, minuteField.text.length)
                                                    )
                                                } else if (minuteFocused && !fs.isFocused) {
                                                    val raw = minuteField.text.trim()
                                                    if (raw.isEmpty()) {
                                                        minuteField = TextFieldValue(
                                                            minuteValue.toString().padStart(2, '0')
                                                        )
                                                        timeInputError = null
                                                    } else {
                                                        val parsedM = DateTimeUtils.validateMinuteInput(raw)
                                                        if (parsedM != null) {
                                                            updateTime(hourValue, parsedM, syncFields = true)
                                                        } else {
                                                            timeInputError = "Enter minute 00–59"
                                                        }
                                                    }
                                                }
                                                minuteFocused = fs.isFocused
                                            }
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val newM = if (minuteValue >= 59) 0 else minuteValue + 1
                                        updateTime(hourValue, newM, syncFields = true)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = YieldZeroIconVectors.Add,
                                        contentDescription = "Increase Minute",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(iconSizes.micro)
                                    )
                                }
                            }

                            if (!appSettings.is24Hour) {
                                val (_, isPmNow) = DateTimeUtils.to12HourParts(hourValue)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(false to "AM", true to "PM").forEach { (pmTarget, periodLabel) ->
                                        val selectedPeriod = isPmNow == pmTarget
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (selectedPeriod) colors.accentMuted else colors.surface3)
                                                .border(
                                                    1.dp,
                                                    if (selectedPeriod) colors.accent else Color.Transparent,
                                                    RoundedCornerShape(4.dp)
                                                )
                                                .clickable {
                                                    val (h12, _) = DateTimeUtils.to12HourParts(hourValue)
                                                    val newH24 = DateTimeUtils.from12HourParts(h12, pmTarget)
                                                    updateTime(newH24, minuteValue, syncFields = true)
                                                }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = periodLabel,
                                                color = if (selectedPeriod) colors.accent else colors.textSecondary,
                                                style = typography.labelSmall.copy(
                                                    fontWeight = if (selectedPeriod) FontWeight.Bold else FontWeight.Medium
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            timeInputError?.let { errMsg ->
                                Text(
                                    text = errMsg,
                                    color = colors.danger,
                                    style = typography.labelSmall,
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                )
                            }
                        }
                    }

                    // Deadline Notification Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.small)
                            .background(colors.surface3)
                            .padding(horizontal = spacing.space2, vertical = spacing.space1),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (notify) YieldZeroIconVectors.NotificationsActive else YieldZeroIconVectors.NotificationsNone,
                                contentDescription = "Notify at deadline",
                                tint = if (notify) colors.accent else colors.textTertiary,
                                modifier = Modifier.size(iconSizes.micro)
                            )
                            Text(
                                text = "Notify at deadline",
                                color = colors.textPrimary,
                                style = typography.bodySecondary
                            )
                        }

                        Switch(
                            checked = notify,
                            onCheckedChange = { notify = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.accent,
                                checkedTrackColor = colors.accentMuted,
                                uncheckedThumbColor = colors.textTertiary,
                                uncheckedTrackColor = colors.surface2
                            )
                        )
                    }
                }
            }
        },
        buttons = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.space4, vertical = spacing.space2),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textTertiary, style = typography.buttonCompact)
                }

                if (mode == DeadlineDialogMode.NONE) {
                    Button(
                        onClick = { onSave(null, null, false) },
                        colors = ButtonDefaults.buttonColors(backgroundColor = colors.surface3),
                        shape = shapes.small
                    ) {
                        Text("Clear Deadline", color = colors.danger, style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold))
                    }
                } else {
                    Button(
                        onClick = {
                            if (mode == DeadlineDialogMode.DATE_TIME) {
                                if (!commitAndValidateTimeInputs()) return@Button
                            }
                            val timeVal = if (mode == DeadlineDialogMode.DATE_TIME) selectedTime else null
                            onSave(selectedDate, timeVal, notify)
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = colors.accent),
                        shape = shapes.small
                    ) {
                        Text("Apply Deadline", color = colors.textInverse, style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    )
}

private enum class DeadlineDialogMode {
    NONE, DATE_ONLY, DATE_TIME
}
