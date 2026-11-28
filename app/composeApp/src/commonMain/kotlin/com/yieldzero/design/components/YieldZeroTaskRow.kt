package com.yieldzero.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yieldzero.design.theme.YieldZeroTheme

/**
 * Compact Task Row for the Eisenhower Matrix.
 *
 * Design Constraints:
 * 1. Compact, information-dense layout (Samsung My Files pattern); NOT an elaborate card.
 * 2. 48dp minimum touch target for both the checkbox and the row tap area.
 * 3. Completed tasks: dimmed with #555555 and strikethrough.
 * 4. Snappy micro-interaction on completion toggle (150ms checkmark scale & text color transition).
 * 5. Inline metadata badges for deadlines, checklists, and attachments.
 * 6. Drag-handle affordance for quadrant reassignment.
 */
@Composable
fun YieldZeroTaskRow(
    title: String,
    isCompleted: Boolean,
    onToggleComplete: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    deadlineText: String? = null,
    checklistProgress: String? = null, // e.g. "2/5"
    hasAttachment: Boolean = false,
    dragHandleIcon: ImageVector? = null,
    attachmentIcon: ImageVector? = null,
    checklistIcon: ImageVector? = null
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val motion = YieldZeroTheme.motion

    // Snappy, instantaneous-feeling text color transition (Phase 9 Motion)
    val textColor by animateColorAsState(
        targetValue = if (isCompleted) colors.textDisabled else colors.textPrimary,
        animationSpec = motion.textColorSpec
    )
    val textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None

    // Subtle instantaneous-feeling checkmark scale micro-interaction (Phase 9 Motion)
    val checkmarkScale by animateFloatAsState(
        targetValue = if (isCompleted) 1f else 0.88f,
        animationSpec = motion.checkboxToggleSpec
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.surfacePressed),
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = spacing.taskRowMinHeight)
                .padding(
                    start = spacing.space1,
                    top = spacing.space2,
                    end = spacing.space3,
                    bottom = spacing.space2
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Accessible Checkbox with dedicated 48dp minimum touch target
            Box(
                modifier = Modifier
                    .size(spacing.minTouchTarget)
                    .clickable(
                        role = Role.Checkbox,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = 20.dp, color = colors.accent),
                        onClick = { onToggleComplete(!isCompleted) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Checkbox(
                    checked = isCompleted,
                    onCheckedChange = null, // Handled by outer Box for precise touch sizing
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.accent,
                        uncheckedColor = colors.textTertiary,
                        checkmarkColor = colors.textInverse
                    ),
                    modifier = Modifier.graphicsLayer {
                        scaleX = checkmarkScale
                        scaleY = checkmarkScale
                    }
                )
            }

            // Task Content & Metadata
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = typography.bodyPrimary,
                    color = textColor,
                    textDecoration = textDecoration,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Inline Metadata (Deadline, Checklist count, Attachment)
                if (deadlineText != null || checklistProgress != null || hasAttachment) {
                    Spacer(modifier = Modifier.height(spacing.space1))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                    ) {
                        if (deadlineText != null) {
                            Text(
                                text = deadlineText,
                                style = typography.labelSmall,
                                color = if (isCompleted) colors.textDisabled else colors.textSecondary
                            )
                        }

                        if (checklistProgress != null && checklistIcon != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = checklistIcon,
                                    contentDescription = "Checklist progress",
                                    tint = if (isCompleted) colors.textDisabled else colors.textTertiary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(spacing.spaceMicro))
                                Text(
                                    text = checklistProgress,
                                    style = typography.labelSmall,
                                    color = if (isCompleted) colors.textDisabled else colors.textTertiary
                                )
                            }
                        }

                        if (hasAttachment && attachmentIcon != null) {
                            Icon(
                                imageVector = attachmentIcon,
                                contentDescription = "Attached image",
                                tint = if (isCompleted) colors.textDisabled else colors.textTertiary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }

            // Drag handle affordance (Optional visual cue)
            if (dragHandleIcon != null) {
                Box(
                    modifier = Modifier
                        .size(spacing.minTouchTarget),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = dragHandleIcon,
                        contentDescription = "Drag to reorder or move quadrant",
                        tint = colors.textDisabled,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Restrained subtle row divider
        Divider(
            color = colors.divider,
            thickness = 0.5.dp,
            modifier = Modifier.padding(start = spacing.space1 + spacing.minTouchTarget)
        )
    }
}
