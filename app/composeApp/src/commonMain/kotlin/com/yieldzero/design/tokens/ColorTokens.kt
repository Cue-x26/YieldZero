package com.yieldzero.design.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * YieldZero AMOLED Design System Color Palette.
 *
 * Strictly adheres to the Non-Negotiable Visual Rules:
 * 1. AMOLED dark mode ONLY: canvas is pure #000000.
 * 2. Surfaces use subtle charcoal ramps (#0A0A0A, #121212, #181818).
 * 3. Restrained blue accent #4F83F5 (general interactive accent across the app).
 * 4. High-contrast typography (#F5F5F5, #B3B3B3, #808080).
 * 5. Semantic colors must never be the only indicator of state.
 */
object YieldZeroPalette {
    // ------------------------------------------------------------------------
    // Canvas & Surfaces (AMOLED Pure Black & Charcoal Ramps)
    // ------------------------------------------------------------------------
    val Background: Color = Color(0xFF000000)      // Pure black canvas
    val Surface1: Color = Color(0xFF0A0A0A)        // Subtle grouping & low-emphasis panels
    val Surface2: Color = Color(0xFF121212)        // Cards, bottom sheets, tool tiles
    val Surface3: Color = Color(0xFF181818)        // Raised/active controls, menus, dialogs
    val SurfacePressed: Color = Color(0xFF242424)  // Active press indication on dark surfaces
    val SurfaceFocused: Color = Color(0xFF142038)  // Subtle blue-tinted focus state for desktop
    val Divider: Color = Color(0xFF252525)         // Subtle separator lines (use sparingly)
    val BorderSubtle: Color = Color(0xFF1E1E1E)    // Border for cards when needed against #000000

    // ------------------------------------------------------------------------
    // Typography & Content Hierarchies
    // ------------------------------------------------------------------------
    val TextPrimary: Color = Color(0xFFF5F5F5)     // Headings, task titles, primary content (19.26:1 on #000000)
    val TextSecondary: Color = Color(0xFFB3B3B3)   // Descriptions, supporting metadata (10.02:1 on #000000)
    val TextTertiary: Color = Color(0xFF808080)    // Timestamps, hints, inactive metadata (5.32:1 on #000000)
    val TextDisabled: Color = Color(0xFF555555)    // Inactive controls & completed dimmed tasks (2.82:1 on #000000)
    val TextInverse: Color = Color(0xFF000000)     // High-contrast text on bright accent buttons / badges (5.90:1 on #4F83F5)

    // ------------------------------------------------------------------------
    // Accent Tokens (Restrained Blue #4F83F5)
    // ------------------------------------------------------------------------
    val Accent: Color = Color(0xFF4F83F5)          // Primary interactive focus, selected tabs, FAB, primary actions
    val AccentPressed: Color = Color(0xFF3872E5)   // Pressed primary action
    val AccentMuted: Color = Color(0xFF162544)     // Selected row highlight, active container tint
    val AccentSubtle: Color = Color(0xFF0F1B33)    // Subtle accent indicator
    val FocusRing: Color = Color(0xFF4F83F5)       // Wayland/Desktop accessibility keyboard focus outline

    // ------------------------------------------------------------------------
    // Semantic States
    // ------------------------------------------------------------------------
    val Success: Color = Color(0xFF35C98A)         // Completed positive status (9.87:1 on #000000)
    val Warning: Color = Color(0xFFE5A34B)         // Cautionary prompts, non-critical warnings (9.67:1 on #000000)
    val Danger: Color = Color(0xFFF06A65)          // Destructive actions, errors, holiday indicator (6.95:1 on #000000)
    val DangerMuted: Color = Color(0xFF301515)     // Destructive container tint / undo toast background

    // ------------------------------------------------------------------------
    // Matrix Quadrant Sub-Markers: Q1 Red, Q2 Amber, Q3 Blue, Q4 Teal
    // ------------------------------------------------------------------------
    val Quadrant1Marker: Color = Color(0xFFF06A65) // Q1: Urgent & Important (Red Accent)
    val Quadrant2Marker: Color = Color(0xFFE5A34B) // Q2: Not Urgent & Important (Amber Accent)
    val Quadrant3Marker: Color = Color(0xFF4F83F5) // Q3: Urgent & Not Important (Blue Accent)
    val Quadrant4Marker: Color = Color(0xFF2DD4BF) // Q4: Not Urgent & Not Important (Teal Accent)

    // ------------------------------------------------------------------------
    // Habit Contribution Heatmap Scale (Blue Tonal Palette matching Accent)
    // ------------------------------------------------------------------------
    val HeatmapEmpty: Color = Color(0xFF141414)    // 0 completions
    val HeatmapLevel1: Color = Color(0xFF14244A)   // Low contribution (deep blue)
    val HeatmapLevel2: Color = Color(0xFF2653B8)   // Medium contribution (mid blue)
    val HeatmapLevel3: Color = Color(0xFF4F83F5)   // High / Target completed (vibrant accent blue)
    val HeatmapRestDay: Color = Color(0xFF0E0E0E)  // Unscheduled rest day (distinct from missed day)
    val HeatmapMissedDay: Color = Color(0xFF261616)// Scheduled but missed day
}

/**
 * Immutable Compose Multiplatform ColorScheme for YieldZero.
 *
 * Ensures static type safety and fast recomposition when injected via CompositionLocal.
 */
@Immutable
data class YieldZeroColorScheme(
    val background: Color = YieldZeroPalette.Background,
    val surface1: Color = YieldZeroPalette.Surface1,
    val surface2: Color = YieldZeroPalette.Surface2,
    val surface3: Color = YieldZeroPalette.Surface3,
    val surfacePressed: Color = YieldZeroPalette.SurfacePressed,
    val surfaceFocused: Color = YieldZeroPalette.SurfaceFocused,
    val divider: Color = YieldZeroPalette.Divider,
    val borderSubtle: Color = YieldZeroPalette.BorderSubtle,

    val textPrimary: Color = YieldZeroPalette.TextPrimary,
    val textSecondary: Color = YieldZeroPalette.TextSecondary,
    val textTertiary: Color = YieldZeroPalette.TextTertiary,
    val textDisabled: Color = YieldZeroPalette.TextDisabled,
    val textInverse: Color = YieldZeroPalette.TextInverse,

    val accent: Color = YieldZeroPalette.Accent,
    val accentPressed: Color = YieldZeroPalette.AccentPressed,
    val accentMuted: Color = YieldZeroPalette.AccentMuted,
    val accentSubtle: Color = YieldZeroPalette.AccentSubtle,
    val focusRing: Color = YieldZeroPalette.FocusRing,

    val success: Color = YieldZeroPalette.Success,
    val warning: Color = YieldZeroPalette.Warning,
    val danger: Color = YieldZeroPalette.Danger,
    val dangerMuted: Color = YieldZeroPalette.DangerMuted,

    val quadrant1Marker: Color = YieldZeroPalette.Quadrant1Marker,
    val quadrant2Marker: Color = YieldZeroPalette.Quadrant2Marker,
    val quadrant3Marker: Color = YieldZeroPalette.Quadrant3Marker,
    val quadrant4Marker: Color = YieldZeroPalette.Quadrant4Marker,

    val heatmapEmpty: Color = YieldZeroPalette.HeatmapEmpty,
    val heatmapLevel1: Color = YieldZeroPalette.HeatmapLevel1,
    val heatmapLevel2: Color = YieldZeroPalette.HeatmapLevel2,
    val heatmapLevel3: Color = YieldZeroPalette.HeatmapLevel3,
    val heatmapRestDay: Color = YieldZeroPalette.HeatmapRestDay,
    val heatmapMissedDay: Color = YieldZeroPalette.HeatmapMissedDay
)
