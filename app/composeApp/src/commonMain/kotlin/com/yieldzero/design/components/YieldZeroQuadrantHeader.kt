package com.yieldzero.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yieldzero.design.theme.YieldZeroTheme

enum class QuadrantId(val roman: String, val title: String) {
    Q1("I", "Urgent & Important"),
    Q2("II", "Not Urgent & Important"),
    Q3("III", "Urgent & Unimportant"),
    Q4("IV", "Not Urgent & Unimportant")
}

/**
 * Quadrant Header for the Eisenhower Matrix.
 *
 * Design Constraints:
 * 1. Subtlety over loud fills: Quadrant identity is marked by a refined 4dp vertical
 *    color bar and clear Roman numeral typography, not bright background washes.
 * 2. Displays active task count badge.
 * 3. Includes the mandatory toggle to hide/show completed tasks.
 * 4. Ensures 48dp minimum touch target for the completed-tasks toggle.
 */
@Composable
fun YieldZeroQuadrantHeader(
    quadrant: QuadrantId,
    taskCount: Int,
    showCompleted: Boolean,
    onToggleShowCompleted: () -> Unit,
    visibilityIcon: ImageVector,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    val markerColor: Color = when (quadrant) {
        QuadrantId.Q1 -> colors.quadrant1Marker
        QuadrantId.Q2 -> colors.quadrant2Marker
        QuadrantId.Q3 -> colors.quadrant3Marker
        QuadrantId.Q4 -> colors.quadrant4Marker
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = spacing.quadrantHeaderMinHeight)
            .background(colors.surface1)
            .padding(start = spacing.space4, end = spacing.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Marker bar, Quadrant Roman Numeral, Title, Count
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = spacing.space2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Subtle 4dp x 16dp rounded accent marker
            Box(
                modifier = Modifier
                    .size(width = spacing.space1, height = spacing.space4)
                    .clip(shapes.pill)
                    .background(markerColor)
            )

            Spacer(modifier = Modifier.width(spacing.space2))

            Text(
                text = "${quadrant.roman}. ${quadrant.title}",
                style = typography.quadrantTitle,
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.width(spacing.space2))

            // Task count pill badge
            Box(
                modifier = Modifier
                    .clip(shapes.pill)
                    .background(colors.surface3)
                    .padding(horizontal = spacing.badgePaddingHorizontal, vertical = spacing.badgePaddingVertical),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = taskCount.toString(),
                    style = typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        // Right: Hide/Show Completed Tasks Toggle (48dp min touch target)
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false, radius = 20.dp, color = colors.accent),
                    onClick = onToggleShowCompleted
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = spacing.space1)
            ) {
                Icon(
                    imageVector = visibilityIcon,
                    contentDescription = if (showCompleted) "Hide completed tasks" else "Show completed tasks",
                    tint = if (showCompleted) colors.accent else colors.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(spacing.space1))
                Text(
                    text = if (showCompleted) "Hide Done" else "Show Done",
                    style = typography.labelSmall,
                    color = if (showCompleted) colors.accent else colors.textTertiary
                )
            }
        }
    }
}
