package com.yieldzero.design.tokens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * YieldZero Restrained Shape System.
 *
 * Avoids gratuitous roundedness and unnecessary card proliferation.
 * - 8dp: compact controls, chips, input fields.
 * - 12dp: standard buttons, grouped rows, tool tiles.
 * - 16dp: bottom sheets (top only) and dialogs.
 * - Fully rounded (Pill): status chips and toggle pills.
 */
@Immutable
data class YieldZeroShapes(
    val none: Shape = RoundedCornerShape(0.dp),
    val small: Shape = RoundedCornerShape(8.dp),        // Compact controls, tags, inputs
    val medium: Shape = RoundedCornerShape(12.dp),      // Standard buttons, tool tiles, rows
    val large: Shape = RoundedCornerShape(16.dp),       // Modals, dialogs
    val bottomSheet: Shape = RoundedCornerShape(        // Top-rounded modal bottom sheets
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    ),
    val pill: Shape = RoundedCornerShape(50)            // Fully rounded pills, chips
)
