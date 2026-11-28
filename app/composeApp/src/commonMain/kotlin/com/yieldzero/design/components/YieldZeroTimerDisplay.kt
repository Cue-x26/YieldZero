package com.yieldzero.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yieldzero.design.theme.YieldZeroTheme

/**
 * Tabular Numerals Timer & Stopwatch Time Display.
 *
 * Design Constraints:
 * 1. Prominent Visual Center: 56sp tabular numbers ensure zero horizontal jitter.
 * 2. AMOLED Minimalist Chrome: No neon dials, rotating gauge rings, or distracting glows.
 * 3. Shows phase indicator (e.g., "Work Session (25m)", "Break (5m)") with high contrast.
 */
@Composable
fun YieldZeroTimerDisplay(
    formattedTime: String, // "24:59" or "01:23:45.67"
    phaseLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.space4, vertical = spacing.space6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!phaseLabel.isNullOrBlank()) {
            Text(
                text = phaseLabel.uppercase(),
                style = typography.labelMedium,
                color = colors.accent
            )
            Spacer(modifier = Modifier.height(spacing.space2))
        }

        // Tabular Numerals Time Display (Supports negative overtime e.g. -00:00:01)
        val isOvertime = formattedTime.startsWith("-")
        Text(
            text = formattedTime,
            style = typography.timerLarge,
            color = if (isOvertime) colors.danger else colors.textPrimary
        )
    }
}
