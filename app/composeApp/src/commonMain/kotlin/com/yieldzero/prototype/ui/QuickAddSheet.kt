package com.yieldzero.prototype.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.*
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.components.YieldZeroInsets.yieldZeroModalInsets
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.model.Quadrant

/**
 * Compact Quick-Add Sheet:
 * - Android: Bottom-anchored sheet directly above keyboard
 * - Desktop: Centered floating card
 * Exactly 3 fields: Title ("What would you like to do?"), Description ("Description"), Quadrant.
 */
@Composable
fun QuickAddSheet(
    onDismiss: () -> Unit,
    onAddTask: (String, String, Quadrant) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedQuadrant by remember { mutableStateOf(Quadrant.Q1) }
    var showQuadrantMenu by remember { mutableStateOf(false) }

    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    val elevation = YieldZeroTheme.elevation
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(focusRequester) {
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
    }

    val activeColor = when (selectedQuadrant) {
        Quadrant.Q1 -> colors.quadrant1Marker
        Quadrant.Q2 -> colors.quadrant2Marker
        Quadrant.Q3 -> colors.quadrant3Marker
        Quadrant.Q4 -> colors.quadrant4Marker
    }

    var isSubmitted by remember { mutableStateOf(false) }
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        isVisible = true
    }
    val motion = YieldZeroTheme.motion

    // Slide-in for mobile bottom sheet (Phase 9 Motion)
    val mobileSlideProgress by animateFloatAsState(
        targetValue = if (isVisible) 0f else 1f,
        animationSpec = motion.sheetSlideFloatSpec
    )

    // Scale & fade for desktop centered modal (Phase 9 Motion)
    val desktopScale by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0.95f,
        animationSpec = motion.dialogScaleInSpec
    )
    val desktopAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = motion.dialogFadeInSpec
    )

    fun submitTask() {
        if (isSubmitted) return
        val trimmedTitle = title.trim()
        if (trimmedTitle.isNotBlank()) {
            isSubmitted = true
            onAddTask(trimmedTitle, description.trim(), selectedQuadrant)
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val isDesktop = maxWidth > 600.dp

        if (isDesktop) {
            // -----------------------------------------------------------------
            // Desktop Layout: Centered Floating Modal (addtasklinuxticktick.png)
            // -----------------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .padding(horizontal = spacing.space4, vertical = spacing.space8),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .widthIn(min = 440.dp, max = 500.dp)
                        .graphicsLayer {
                            scaleX = desktopScale
                            scaleY = desktopScale
                            alpha = desktopAlpha
                        }
                        .clip(shapes.medium)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    backgroundColor = colors.surface2,
                    shape = shapes.medium,
                    elevation = elevation.level2
                ) {
                    Column(
                        modifier = Modifier
                            .border(1.dp, colors.divider, shapes.medium)
                            .padding(spacing.space4)
                    ) {
                        // Field 1: Title Input (Clean natural borderless prompt, 15sp)
                        TextField(
                            value = title,
                            onValueChange = { title = it },
                            textStyle = typography.bodyPrimary.copy(color = colors.textPrimary),
                            placeholder = {
                                Text(
                                    text = "What would you like to do?",
                                    color = colors.textTertiary,
                                    style = typography.bodyPrimary
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) {
                                        if (keyEvent.type == KeyEventType.KeyDown) {
                                            submitTask()
                                        }
                                        true // Consume Enter in title field (submits valid, ignores empty, prevents newline)
                                    } else {
                                        false
                                    }
                                },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitTask() }),
                            colors = TextFieldDefaults.textFieldColors(
                                textColor = colors.textPrimary,
                                placeholderColor = colors.textTertiary,
                                cursorColor = colors.accent,
                                backgroundColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )

                        // Field 2: Description Input (Multiline, Enter inserts newline)
                        TextField(
                            value = description,
                            onValueChange = { description = it },
                            textStyle = typography.bodySecondary.copy(color = colors.textPrimary),
                            placeholder = {
                                Text(
                                    text = "Description",
                                    color = colors.textTertiary,
                                    style = typography.bodySecondary
                                )
                            },
                            singleLine = false,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp, max = 80.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                            colors = TextFieldDefaults.textFieldColors(
                                textColor = colors.textSecondary,
                                placeholderColor = colors.textTertiary,
                                cursorColor = colors.accent,
                                backgroundColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )

                        Spacer(modifier = Modifier.height(spacing.space3))

                        // Field 3 & Actions: Bottom Action Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Field 3: Quadrant Selector Pill with Dropdown
                            Box(
                                modifier = Modifier.defaultMinSize(minHeight = spacing.minTouchTarget),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(shapes.small)
                                        .background(activeColor.copy(alpha = 0.16f))
                                        .border(1.dp, activeColor.copy(alpha = 0.5f), shapes.small)
                                        .clickable { showQuadrantMenu = true }
                                        .padding(horizontal = spacing.space3, vertical = spacing.space1),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(activeColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = selectedQuadrant.roman,
                                            color = colors.textInverse,
                                            style = typography.calendarTaskChip.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Text(
                                        text = selectedQuadrant.title,
                                        color = activeColor,
                                        style = typography.quadrantCompactTitle
                                    )
                                    val iconSizes = YieldZeroTheme.iconSizes
                                    Icon(
                                        YieldZeroIconVectors.ArrowDropDown,
                                        contentDescription = "Select quadrant",
                                        tint = activeColor,
                                        modifier = Modifier.size(iconSizes.small)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showQuadrantMenu,
                                    onDismissRequest = { showQuadrantMenu = false },
                                    modifier = Modifier.background(colors.surface3)
                                ) {
                                    Quadrant.entries.forEach { q ->
                                        val qColor = when (q) {
                                            Quadrant.Q1 -> colors.quadrant1Marker
                                            Quadrant.Q2 -> colors.quadrant2Marker
                                            Quadrant.Q3 -> colors.quadrant3Marker
                                            Quadrant.Q4 -> colors.quadrant4Marker
                                        }
                                        DropdownMenuItem(onClick = {
                                            selectedQuadrant = q
                                            showQuadrantMenu = false
                                        }) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(spacing.space4)
                                                        .clip(CircleShape)
                                                        .background(qColor),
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
                                                    color = if (q == selectedQuadrant) qColor else colors.textPrimary,
                                                    style = typography.quadrantCompactTitle
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Actions: Cancel & Blue Add Button (matching addtasklinuxticktick.png)
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.space2)) {
                                Button(
                                    onClick = onDismiss,
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = colors.surface3,
                                        contentColor = colors.textSecondary
                                    ),
                                    shape = shapes.small,
                                    elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = spacing.minTouchTarget)
                                        .onPreviewKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
                                ) {
                                    Text(
                                        "Cancel",
                                        color = colors.textSecondary,
                                        style = typography.buttonCompact
                                    )
                                }

                                Button(
                                    onClick = { submitTask() },
                                    enabled = title.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = colors.accent,
                                        disabledBackgroundColor = colors.surface3
                                    ),
                                    shape = shapes.small,
                                    elevation = ButtonDefaults.elevation(0.dp, 0.dp, 0.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = spacing.minTouchTarget)
                                        .onPreviewKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
                                ) {
                                    Text(
                                        text = "Add",
                                        color = if (title.isNotBlank()) colors.textInverse else colors.textDisabled,
                                        style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // -----------------------------------------------------------------
            // Android Layout: Anchored to bottom directly above keyboard
            // -----------------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .yieldZeroModalInsets()
                        .graphicsLayer {
                            translationY = size.height * mobileSlideProgress
                        }
                        .clip(shapes.large)
                        .background(colors.surface2)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {} // consume click inside sheet
                        )
                        .padding(horizontal = spacing.space4, vertical = spacing.space3)
                ) {
                    // Field 1: Title Input ("What would you like to do?", borderless, 16sp)
                    TextField(
                        value = title,
                        onValueChange = { title = it },
                        textStyle = typography.bodyPrimary.copy(color = colors.textPrimary),
                        placeholder = {
                            Text(
                                text = "What would you like to do?",
                                color = colors.textTertiary,
                                style = typography.bodyPrimary
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) {
                                    if (keyEvent.type == KeyEventType.KeyDown) {
                                        submitTask()
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitTask() }),
                        colors = TextFieldDefaults.textFieldColors(
                            textColor = colors.textPrimary,
                            placeholderColor = colors.textTertiary,
                            cursorColor = colors.accent,
                            backgroundColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )

                    // Field 2: Description Input (Multiline, Enter inserts newline)
                    TextField(
                        value = description,
                        onValueChange = { description = it },
                        textStyle = typography.bodySecondary.copy(color = colors.textPrimary),
                        placeholder = {
                            Text(
                                text = "Description",
                                color = colors.textTertiary,
                                style = typography.bodySecondary
                            )
                        },
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 36.dp, max = 88.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                        colors = TextFieldDefaults.textFieldColors(
                            textColor = colors.textSecondary,
                            placeholderColor = colors.textTertiary,
                            cursorColor = colors.accent,
                            backgroundColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )

                    Spacer(modifier = Modifier.height(spacing.space2))

                    // Field 3: Bottom Row with Quadrant Pill + Submit
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // TickTick Quadrant Pill: circular badge + colored title + subtle 3-dots
                        Box(
                            modifier = Modifier.defaultMinSize(minHeight = spacing.minTouchTarget),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(shapes.small)
                                    .background(activeColor.copy(alpha = 0.16f))
                                    .border(1.dp, activeColor.copy(alpha = 0.5f), shapes.small)
                                    .clickable { showQuadrantMenu = true }
                                    .padding(horizontal = spacing.space3, vertical = spacing.space1),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.space1)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(activeColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = selectedQuadrant.roman,
                                        color = colors.textInverse,
                                        style = typography.calendarTaskChip.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    text = selectedQuadrant.title,
                                    color = activeColor,
                                    style = typography.quadrantCompactTitle
                                )
                                val iconSizes = YieldZeroTheme.iconSizes
                                Icon(
                                    YieldZeroIconVectors.ArrowDropDown,
                                    contentDescription = "Select quadrant",
                                    tint = activeColor,
                                    modifier = Modifier.size(iconSizes.small)
                                )
                            }

                            DropdownMenu(
                                expanded = showQuadrantMenu,
                                onDismissRequest = { showQuadrantMenu = false },
                                modifier = Modifier.background(colors.surface3)
                            ) {
                                Quadrant.entries.forEach { q ->
                                    val qColor = when (q) {
                                        Quadrant.Q1 -> colors.quadrant1Marker
                                        Quadrant.Q2 -> colors.quadrant2Marker
                                        Quadrant.Q3 -> colors.quadrant3Marker
                                        Quadrant.Q4 -> colors.quadrant4Marker
                                    }
                                    DropdownMenuItem(onClick = {
                                        selectedQuadrant = q
                                        showQuadrantMenu = false
                                    }) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(qColor),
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
                                                color = if (q == selectedQuadrant) qColor else colors.textPrimary,
                                                style = typography.quadrantCompactTitle
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Submit Button: Blue circular Add button with upward arrow (48dp touch target)
                        IconButton(
                            onClick = { submitTask() },
                            enabled = title.isNotBlank(),
                            modifier = Modifier
                                .size(spacing.minTouchTarget)
                                .onPreviewKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (title.isNotBlank()) colors.accent else colors.surface3),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    YieldZeroIconVectors.ArrowUpward,
                                    contentDescription = "Add Task",
                                    tint = if (title.isNotBlank()) colors.textInverse else colors.textDisabled,
                                    modifier = Modifier.size(YieldZeroTheme.iconSizes.small)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
