package com.yieldzero.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.theme.YieldZeroTheme

/**
 * Eisenhower Matrix Layout Modes.
 */
enum class MatrixLayoutMode {
    Grid2x2, // Authentic 2x2 two-column two-row Eisenhower Matrix
    Stacked  // Focused 1-column vertical list
}

/**
 * Generic item representation for tasks rendered in the Matrix Grid.
 */
data class MatrixTaskItem(
    val id: String,
    val title: String,
    val quadrant: QuadrantId,
    val isCompleted: Boolean,
    val deadlineText: String? = null,
    val checklistProgress: String? = null,
    val hasAttachment: Boolean = false
)

/**
 * Genuine 2x2 Two-Column Two-Row Eisenhower Matrix Composable.
 *
 * Visual Architecture:
 *                 URGENT                  NOT URGENT
 *        +------------------------+------------------------+
 *  IMP   |  QUADRANT I            |  QUADRANT II           |
 *        |  Urgent & Important    |  Not Urgent & Important|
 *        +------------------------+------------------------+
 *  NOT   |  QUADRANT III          |  QUADRANT IV           |
 *  IMP   |  Urgent & Unimportant  |  Not Urgent & Unimport |
 *        +------------------------+------------------------+
 *
 * Design Constraints:
 * 1. AMOLED `#000000` canvas background with `#0A0A0A` (Surface 1) quadrant panels.
 * 2. 4dp spacing grid with 1dp subtle separators (`#1E1E1E`).
 * 3. 48dp minimum touch target bounding boxes on all interactive elements.
 * 4. Distinct Roman numeral badges (`I`, `II`, `III`, `IV`) with restrained semantic markers.
 * 5. Tabular task counters.
 */
@Composable
fun YieldZeroMatrixGrid(
    tasks: List<MatrixTaskItem>,
    showCompleted: Boolean,
    onToggleTaskComplete: (MatrixTaskItem) -> Unit,
    onTaskClick: (MatrixTaskItem) -> Unit,
    onQuadrantExpand: ((QuadrantId) -> Unit)? = null,
    onMoveQuadrant: ((taskId: String, targetQuadrant: QuadrantId) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    val q1Tasks = tasks.filter { it.quadrant == QuadrantId.Q1 && (showCompleted || !it.isCompleted) }.sortedBy { it.isCompleted }
    val q2Tasks = tasks.filter { it.quadrant == QuadrantId.Q2 && (showCompleted || !it.isCompleted) }.sortedBy { it.isCompleted }
    val q3Tasks = tasks.filter { it.quadrant == QuadrantId.Q3 && (showCompleted || !it.isCompleted) }.sortedBy { it.isCompleted }
    val q4Tasks = tasks.filter { it.quadrant == QuadrantId.Q4 && (showCompleted || !it.isCompleted) }.sortedBy { it.isCompleted }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // ---------------------------------------------------------------------
        // Horizontal Axis Labels: URGENT vs NOT URGENT
        // ---------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.space3, vertical = spacing.space2),
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "URGENT",
                    style = typography.labelSmall,
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "NOT URGENT",
                    style = typography.labelSmall,
                    color = colors.textTertiary,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.space2))

        // ---------------------------------------------------------------------
        // Row 1: IMPORTANT (Q1: Urgent & Important | Q2: Not Urgent & Important)
        // ---------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = spacing.space3),
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            // Quadrant I (Top-Left)
            QuadrantGridCell(
                quadrant = QuadrantId.Q1,
                markerColor = colors.quadrant1Marker,
                axisLabel = "IMPORTANT",
                tasks = q1Tasks,
                onToggleTaskComplete = onToggleTaskComplete,
                onTaskClick = onTaskClick,
                onExpand = { onQuadrantExpand?.invoke(QuadrantId.Q1) },
                modifier = Modifier.weight(1f)
            )

            // Quadrant II (Top-Right)
            QuadrantGridCell(
                quadrant = QuadrantId.Q2,
                markerColor = colors.quadrant2Marker,
                axisLabel = null,
                tasks = q2Tasks,
                onToggleTaskComplete = onToggleTaskComplete,
                onTaskClick = onTaskClick,
                onExpand = { onQuadrantExpand?.invoke(QuadrantId.Q2) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(spacing.space2))

        // ---------------------------------------------------------------------
        // Row 2: NOT IMPORTANT (Q3: Urgent & Not Important | Q4: Not Urgent & Not Important)
        // ---------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = spacing.space3),
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            // Quadrant III (Bottom-Left)
            QuadrantGridCell(
                quadrant = QuadrantId.Q3,
                markerColor = colors.quadrant3Marker,
                axisLabel = "NOT IMPORTANT",
                tasks = q3Tasks,
                onToggleTaskComplete = onToggleTaskComplete,
                onTaskClick = onTaskClick,
                onExpand = { onQuadrantExpand?.invoke(QuadrantId.Q3) },
                modifier = Modifier.weight(1f)
            )

            // Quadrant IV (Bottom-Right)
            QuadrantGridCell(
                quadrant = QuadrantId.Q4,
                markerColor = colors.quadrant4Marker,
                axisLabel = null,
                tasks = q4Tasks,
                onToggleTaskComplete = onToggleTaskComplete,
                onTaskClick = onTaskClick,
                onExpand = { onQuadrantExpand?.invoke(QuadrantId.Q4) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(spacing.space2))
    }
}

/**
 * Individual Quadrant Cell in the 2x2 Matrix.
 */
@Composable
private fun QuadrantGridCell(
    quadrant: QuadrantId,
    markerColor: Color,
    axisLabel: String?,
    tasks: List<MatrixTaskItem>,
    onToggleTaskComplete: (MatrixTaskItem) -> Unit,
    onTaskClick: (MatrixTaskItem) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(shapes.small)
            .background(colors.surface1)
            .border(1.dp, colors.divider, shapes.small)
            .padding(spacing.space2)
    ) {
        // Cell Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = spacing.minTouchTarget)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = colors.surfacePressed),
                    onClick = onExpand
                )
                .padding(bottom = spacing.space1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.space1)
            ) {
                // Roman Numeral Tag
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(markerColor.copy(alpha = 0.2f))
                        .padding(horizontal = spacing.badgePaddingHorizontal, vertical = spacing.badgePaddingVertical)
                ) {
                    Text(
                        text = quadrant.roman,
                        color = markerColor,
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Text(
                    text = when (quadrant) {
                        QuadrantId.Q1 -> "Do First"
                        QuadrantId.Q2 -> "Schedule"
                        QuadrantId.Q3 -> "Delegate"
                        QuadrantId.Q4 -> "Eliminate"
                    },
                    style = typography.labelSmall,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Task count badge (tabular numbers)
            Box(
                modifier = Modifier
                    .clip(shapes.pill)
                    .background(colors.surface3)
                    .padding(horizontal = spacing.badgePaddingHorizontal, vertical = spacing.badgePaddingVertical)
            ) {
                Text(
                    text = tasks.size.toString(),
                    style = typography.labelSmall,
                    color = colors.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Subtitle / Meaning
        Text(
            text = quadrant.title,
            style = typography.calendarTaskChip,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(spacing.space1))

        // Task Items (Compact scrollable list)
        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(spacing.space2),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Empty",
                    style = typography.labelSmall,
                    color = colors.textDisabled,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(spacing.space1)
            ) {
                items(tasks, key = { it.id }) { task ->
                    CompactGridTaskRow(
                        task = task,
                        onToggleComplete = { onToggleTaskComplete(task) },
                        onClick = { onTaskClick(task) }
                    )
                }
            }
        }
    }
}

/**
 * High-density task row optimized for 2x2 grid column width (~170dp - 200dp).
 * Ensures 48dp minimum touch target invariant.
 */
@Composable
private fun CompactGridTaskRow(
    task: MatrixTaskItem,
    onToggleComplete: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    val textColor = if (task.isCompleted) colors.textDisabled else colors.textPrimary
    val textDecoration = if (task.isCompleted) androidx.compose.ui.text.style.TextDecoration.LineThrough else androidx.compose.ui.text.style.TextDecoration.None

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = spacing.minTouchTarget)
            .clip(shapes.small)
            .background(if (task.isCompleted) colors.surface1 else colors.surface2)
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.surfacePressed),
                onClick = onClick
            )
            .padding(start = spacing.space0, end = spacing.space2),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Dedicated 48dp touch target checkbox
        Box(
            modifier = Modifier
                .size(spacing.minTouchTarget)
                .clickable(
                    role = Role.Checkbox,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false, radius = 18.dp, color = colors.accent),
                    onClick = onToggleComplete
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (task.isCompleted) colors.accent else Color.Transparent)
                    .border(
                        1.5.dp,
                        if (task.isCompleted) colors.accent else colors.textTertiary,
                        RoundedCornerShape(3.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Icon(
                        imageVector = YieldZeroIconVectors.Check,
                        contentDescription = "Completed",
                        tint = colors.textInverse,
                        modifier = Modifier.size(YieldZeroTheme.iconSizes.micro)
                    )
                }
            }
        }

        // Title & metadata
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = spacing.space1)
        ) {
            Text(
                text = task.title,
                style = typography.bodySecondary,
                color = textColor,
                textDecoration = textDecoration,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (task.deadlineText != null || task.checklistProgress != null) {
                Spacer(modifier = Modifier.height(spacing.spaceMicro))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.space1),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (task.deadlineText != null) {
                        Text(
                            text = task.deadlineText,
                            style = typography.calendarTaskChip,
                            color = colors.accent,
                            maxLines = 1
                        )
                    }
                    if (task.checklistProgress != null) {
                        Text(
                            text = task.checklistProgress,
                            style = typography.calendarTaskChip,
                            color = colors.textTertiary,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
