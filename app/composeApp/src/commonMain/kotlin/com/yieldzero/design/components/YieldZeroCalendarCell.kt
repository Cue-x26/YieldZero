package com.yieldzero.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.theme.YieldZeroTheme

/**
 * Compact Calendar Date Cell.
 *
 * Strict Design Constraints:
 * 1. Information-Dense & Compact: Fixed height (~56dp); never balloons cell height.
 * 2. Overflow Rule: Maximum 1-2 task chips; remaining tasks collapse into "+N more".
 * 3. Holiday State: Turns the date numeral red (#F06A65) without altering cell background.
 * 4. User Mood Emoji: Displayed in the bottom-right corner. This user-selected emoji
 *    is the SOLE authorized emoji exception in the YieldZero design system.
 * 5. Minimum 48dp touch target for date selection.
 */
@Composable
fun YieldZeroCalendarCell(
    dayNumber: Int,
    isCurrentMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    isHoliday: Boolean,
    tasks: List<String>, // Pending tasks with deadlines
    userMoodEmoji: String?, // User-selected mood emoji (nullable)
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    // Date numeral color logic
    val dateNumColor = when {
        isHoliday -> colors.danger // Red holiday numeral
        !isCurrentMonth -> colors.textDisabled
        isToday -> colors.accent
        else -> colors.textPrimary
    }

    val cellBackground = when {
        isSelected -> colors.surface2
        else -> colors.background
    }

    val cellBorder = when {
        isSelected -> BorderStroke(1.dp, colors.accent)
        isToday -> BorderStroke(1.dp, colors.borderSubtle)
        else -> BorderStroke(0.5.dp, colors.divider)
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = spacing.calendarCellHeight)
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.surfacePressed),
                onClick = onClick
            ),
        shape = shapes.none,
        color = cellBackground,
        border = cellBorder
    ) {
        Box(
            modifier = Modifier
                .padding(spacing.spaceMicro)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Top row: Date numeral and Today dot
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dayNumber.toString(),
                        style = typography.calendarDate,
                        color = dateNumColor
                    )

                    if (isToday) {
                        Box(
                            modifier = Modifier
                                .size(spacing.space1)
                                .clip(shapes.pill)
                                .background(colors.accent)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(spacing.spaceMicro))

                // Compact Task Chips (Max 1 visible + overflow "+N more" to fit dense 56dp grid)
                if (tasks.isNotEmpty()) {
                    val firstTask = tasks.first()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surface3)
                            .padding(horizontal = spacing.spaceMicro, vertical = spacing.spaceMicro)
                    ) {
                        Text(
                            text = firstTask,
                            style = typography.calendarTaskChip,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (tasks.size > 1) {
                        val overflowCount = tasks.size - 1
                        Text(
                            text = "+$overflowCount more",
                            style = typography.calendarTaskChip,
                            color = colors.textTertiary,
                            modifier = Modifier.padding(
                                top = spacing.spaceMicro,
                                end = if (!userMoodEmoji.isNullOrBlank()) spacing.space5 else spacing.space0
                            )
                        )
                    }
                }
            }

            // Functional Exception: User's selected mood emoji anchored at bottom-right
            if (!userMoodEmoji.isNullOrBlank()) {
                Text(
                    text = userMoodEmoji,
                    style = typography.labelSmall,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = spacing.spaceMicro, end = spacing.spaceMicro)
                )
            }
        }
    }
}
