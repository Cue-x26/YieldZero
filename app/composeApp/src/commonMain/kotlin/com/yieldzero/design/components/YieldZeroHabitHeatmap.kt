package com.yieldzero.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yieldzero.design.theme.YieldZeroTheme

enum class HeatmapCellStatus {
    Missed,      // 0 completions on past day
    Level0,      // 0 completions (unrecorded/empty)
    Level1,      // 1-2 completions (low)
    Level2,      // 3-4 completions (medium)
    Level3       // 5+ completions (high / all targets met)
}

/**
 * GitHub-Style Contribution Heatmap Grid.
 *
 * Design Constraints:
 * 1. Restrained blue scale (#14244A -> #2653B8 -> #4F83F5).
 * 2. Compact 10dp x 10dp cell geometry with 2dp grid gaps.
 * 3. Zero XP, levels, leaderboards, or celebration animations.
 */
@Composable
fun YieldZeroHabitHeatmap(
    weeks: List<List<HeatmapCellStatus>>, // List of 7-day columns (Monday through Sunday)
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface1)
            .padding(spacing.space3)
    ) {
        Text(
            text = "Activity Heatmap",
            style = typography.sectionHeading,
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(spacing.space3))

        // Heatmap Grid: Columns = Weeks, Rows = Days of Week (Mon-Sun)
        val scrollState = rememberScrollState()
        androidx.compose.runtime.LaunchedEffect(weeks.size) {
            if (weeks.isNotEmpty()) {
                scrollState.scrollTo(scrollState.maxValue)
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.spaceMicro),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
        ) {
            weeks.forEach { week ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(spacing.spaceMicro)
                ) {
                    week.forEach { status ->
                        HeatmapCell(status = status)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space3))

        // Heatmap Legend (Minimal & Unobtrusive)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Less",
                style = typography.labelSmall,
                color = colors.textTertiary
            )
            Spacer(modifier = Modifier.width(spacing.space1))

            HeatmapCell(status = HeatmapCellStatus.Level0)
            Spacer(modifier = Modifier.width(spacing.spaceMicro))
            HeatmapCell(status = HeatmapCellStatus.Level1)
            Spacer(modifier = Modifier.width(spacing.spaceMicro))
            HeatmapCell(status = HeatmapCellStatus.Level2)
            Spacer(modifier = Modifier.width(spacing.spaceMicro))
            HeatmapCell(status = HeatmapCellStatus.Level3)

            Spacer(modifier = Modifier.width(spacing.space1))
            Text(
                text = "More",
                style = typography.labelSmall,
                color = colors.textTertiary
            )
        }
    }
}

@Composable
private fun HeatmapCell(status: HeatmapCellStatus) {
    val colors = YieldZeroTheme.colors
    val spacing = YieldZeroTheme.spacing

    val cellColor: Color = when (status) {
        HeatmapCellStatus.Missed -> colors.heatmapMissedDay
        HeatmapCellStatus.Level0 -> colors.heatmapEmpty
        HeatmapCellStatus.Level1 -> colors.heatmapLevel1
        HeatmapCellStatus.Level2 -> colors.heatmapLevel2
        HeatmapCellStatus.Level3 -> colors.heatmapLevel3
    }

    val borderModifier = if (status == HeatmapCellStatus.Missed) {
        Modifier.border(0.5.dp, colors.dangerMuted, RoundedCornerShape(2.dp))
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .size(spacing.heatmapCellSize)
            .clip(RoundedCornerShape(2.dp))
            .background(cellColor)
            .then(borderModifier)
    )
}
