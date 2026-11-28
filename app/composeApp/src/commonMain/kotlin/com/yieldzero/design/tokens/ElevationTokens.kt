package com.yieldzero.design.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * YieldZero AMOLED Elevation Philosophy.
 *
 * Traditional drop shadows on pure black (#000000) are either invisible or cause
 * washed-out muddy halos. In YieldZero:
 * 1. Elevation is communicated through Surface Luminance Ramps:
 *    - Level 0 (Canvas): #000000
 *    - Level 1 (Grouping / Low Emphasis): #0A0A0A
 *    - Level 2 (Cards, Bottom Sheets, Tiles): #121212
 *    - Level 3 (Menus, Popups, Overlays): #181818
 * 2. Physical shadow elevation is kept to 0dp for in-canvas components,
 *    and reserved strictly for Floating Modals/Bottom Sheets (4dp - 8dp) where
 *    the OS compositor renders scrim dimming (#000000 with 65% alpha).
 */
@Immutable
data class YieldZeroElevation(
    val level0: Dp = 0.dp,   // In-canvas background
    val level1: Dp = 0.dp,   // Surface 1 (Surface-only separation)
    val level2: Dp = 2.dp,   // Surface 2 (Subtle modal separation)
    val level3: Dp = 4.dp,   // Surface 3 (Menus, active dropdowns)
    val bottomSheet: Dp = 8.dp // Bottom sheets with backdrop scrim
)
