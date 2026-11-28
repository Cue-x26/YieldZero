package com.yieldzero.prototype.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.design.tokens.YieldZeroIconVectors

enum class ToolScreenDestination {
    CALENDAR,
    TIMER,
    STOPWATCH,
    HABITS
}

@Composable
fun ToolsScreen(
    onSelectTool: (ToolScreenDestination) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        val isDesktop = maxWidth >= 840.dp
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .padding(horizontal = spacing.space4),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(spacing.space3))

            // Header with Settings action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tools",
                    color = colors.textPrimary,
                    style = typography.screenTitle,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(spacing.minTouchTarget)
                ) {
                    Icon(
                        imageVector = YieldZeroIconVectors.Settings,
                        contentDescription = "Settings",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(iconSizes.standard)
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.space4))

            // 2x2 Tools Grid (Calendar, Timer/Pomo, Stopwatch, Habits)
            // On desktop (>= 840.dp) bounded cleanly to max 520dp height and centered vertically; full height on mobile/compact
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = if (isDesktop) Alignment.Center else Alignment.TopCenter
            ) {
                Column(
                    modifier = if (isDesktop) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .fillMaxHeight()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                    },
                    verticalArrangement = Arrangement.spacedBy(if (isDesktop) spacing.space4 else spacing.space3)
                ) {
                    // Row 1: Calendar & Timer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(if (isDesktop) spacing.space4 else spacing.space3)
                    ) {
                        ToolGridCard(
                            title = "Calendar",
                            icon = YieldZeroIconVectors.ToolCalendar,
                            onClick = { onSelectTool(ToolScreenDestination.CALENDAR) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        ToolGridCard(
                            title = "Countdown & Pomodoro",
                            icon = YieldZeroIconVectors.ToolTimer,
                            onClick = { onSelectTool(ToolScreenDestination.TIMER) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }

                    // Row 2: Stopwatch & Habits
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(if (isDesktop) spacing.space4 else spacing.space3)
                    ) {
                        ToolGridCard(
                            title = "Stopwatch",
                            icon = YieldZeroIconVectors.ToolStopwatch,
                            onClick = { onSelectTool(ToolScreenDestination.STOPWATCH) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        ToolGridCard(
                            title = "Habits",
                            icon = YieldZeroIconVectors.ToolHabits,
                            onClick = { onSelectTool(ToolScreenDestination.HABITS) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space4))
        }
    }
}

@Composable
private fun ToolGridCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    Box(
        modifier = modifier
            .clip(shapes.medium)
            .background(colors.surface2)
            .border(1.dp, colors.borderSubtle, shapes.medium)
            .clickable { onClick() }
            .padding(spacing.space5),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(shapes.medium)
                    .background(colors.accentMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = colors.accent,
                    modifier = Modifier.size(iconSizes.standard)
                )
            }

            Spacer(modifier = Modifier.height(spacing.space3))

            Text(
                text = title,
                color = colors.textPrimary,
                style = typography.quadrantTitle,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}
