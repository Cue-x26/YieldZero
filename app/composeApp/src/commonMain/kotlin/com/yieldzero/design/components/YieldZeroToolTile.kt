package com.yieldzero.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yieldzero.design.theme.YieldZeroTheme

/**
 * Tools Hub Grid Tile.
 *
 * Used for the 4 primary tools: Calendar, Timer, Stopwatch, Habits.
 *
 * Design Constraints:
 * 1. Samsung My Files inspired category tile: clear, scan-friendly, restrained contrast.
 * 2. Surface #121212 with subtle #1E1E1E border, 12dp corner radius.
 * 3. 24dp outline icon in blue accent #4F83F5.
 * 4. Zero decorative emojis or AI gradient fills.
 * 5. Generous touch area exceeding the 48dp minimum.
 */
@Composable
fun YieldZeroToolTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 110.dp)
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.surfacePressed),
                onClick = onClick
            ),
        shape = shapes.medium,
        color = colors.surface2,
        border = BorderStroke(1.dp, colors.borderSubtle)
    ) {
        Column(
            modifier = Modifier
                .padding(spacing.space4)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            // Top: 24dp Outline Icon in subtle accent container
            Box(
                modifier = Modifier
                    .size(40.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = "$title Tool",
                    tint = colors.accent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(spacing.space3))

            // Bottom: Title & Functional Subtitle
            Column {
                Text(
                    text = title,
                    style = typography.bodyPrimaryMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(spacing.space1))
                Text(
                    text = subtitle,
                    style = typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}
