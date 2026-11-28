package com.yieldzero.design.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * YieldZero 4dp-Based Spacing Tokens.
 *
 * Enforces consistent structural rhythm, predictable paddings, and the
 * mandatory 48dp touch target minimum required by Section 10 and Android A11y.
 */
@Immutable
data class YieldZeroSpacing(
    val space0: Dp = 0.dp,
    val spaceMicro: Dp = 2.dp, // Authorized half-step: dense calendar chips, heatmap gaps, badge V-padding
    val space1: Dp = 4.dp,     // space-1: Tight icon/text gap, micro padding
    val space2: Dp = 8.dp,     // space-2: Compact internal element spacing, mobile 2x2 Matrix gutters
    val space3: Dp = 12.dp,    // space-3: Related controls, inner card padding, compact desktop gutters
    val space4: Dp = 16.dp,    // space-4: Standard screen edge and component padding
    val space5: Dp = 20.dp,    // space-5: Group separation, compact desktop outer margin (800dp)
    val space6: Dp = 24.dp,    // space-6: Section spacing, standard desktop outer margin (1024-1100dp)
    val space8: Dp = 32.dp,    // space-8: Major layout separation, wide desktop outer margin (1440dp)
    val space12: Dp = 48.dp,   // space-12: Primary action height & min touch target

    // ------------------------------------------------------------------------
    // Accessibility Touch Targets & Structural Insets
    // ------------------------------------------------------------------------
    val minTouchTarget: Dp = 48.dp,          // WCAG / Android Accessibility requirement
    val bottomNavHeight: Dp = 56.dp,         // Compact bottom navigation height (DESIGN_DIRECTION §7)
    val taskRowMinHeight: Dp = 48.dp,        // Task row minimum clickable height
    val calendarCellHeight: Dp = 56.dp,      // Compact monthly calendar cell height
    val toolTileMinHeight: Dp = 112.dp,      // Snapped to 4dp grid (replaces 140dp)
    val bottomSheetTopBarHeight: Dp = 56.dp,
    val quadrantHeaderMinHeight: Dp = 48.dp, // Prevents 44dp clipping of 48dp toggle

    // ------------------------------------------------------------------------
    // Standardized Component Padding & Clearances
    // ------------------------------------------------------------------------
    val buttonPaddingHorizontal: Dp = 16.dp,        // space4
    val buttonPaddingVertical: Dp = 12.dp,          // space3
    val buttonIconGap: Dp = 8.dp,                   // space2
    val compactButtonPaddingHorizontal: Dp = 12.dp, // space3
    val compactButtonPaddingVertical: Dp = 8.dp,    // space2
    val compactButtonIconGap: Dp = 4.dp,            // space1
    val badgePaddingHorizontal: Dp = 4.dp,          // space1 (DESIGN_DIRECTION §6.2)
    val badgePaddingVertical: Dp = 2.dp,            // spaceMicro
    val heatmapCellSize: Dp = 8.dp,                 // space2 (snapped to 4dp grid)
    val fabClearanceBottom: Dp = 72.dp,             // space12 + space6: Q4 / focused list bottom contentPadding
    val desktopMaxContentWidth: Dp = 1200.dp        // Prevents edge-to-edge over-stretch at 1440dp
)
