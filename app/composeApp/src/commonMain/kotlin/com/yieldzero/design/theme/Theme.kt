package com.yieldzero.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.yieldzero.design.tokens.YieldZeroColorScheme
import com.yieldzero.design.tokens.YieldZeroElevation
import com.yieldzero.design.tokens.YieldZeroIconSizes
import com.yieldzero.design.tokens.YieldZeroMotion
import com.yieldzero.design.tokens.YieldZeroShapes
import com.yieldzero.design.tokens.YieldZeroSpacing
import com.yieldzero.design.tokens.YieldZeroTypography

// ----------------------------------------------------------------------------
// CompositionLocals (Static to optimize recomposition in fixed AMOLED mode)
// ----------------------------------------------------------------------------
val LocalYieldZeroColors = staticCompositionLocalOf { YieldZeroColorScheme() }
val LocalYieldZeroTypography = staticCompositionLocalOf { YieldZeroTypography() }
val LocalYieldZeroSpacing = staticCompositionLocalOf { YieldZeroSpacing() }
val LocalYieldZeroShapes = staticCompositionLocalOf { YieldZeroShapes() }
val LocalYieldZeroElevation = staticCompositionLocalOf { YieldZeroElevation() }
val LocalYieldZeroIconSizes = staticCompositionLocalOf { YieldZeroIconSizes() }
val LocalYieldZeroMotion = staticCompositionLocalOf { YieldZeroMotion() }

/**
 * YieldZero Unified AMOLED Dark Theme.
 *
 * Implements the mandatory single-theme architecture:
 * - Permanent AMOLED dark mode: canvas #000000.
 * - No light mode, no dynamic system-theme switching.
 * - Restrained blue accent (#4F83F5).
 * - 4dp spacing grid with 48dp minimum touch targets.
 * - Purposeful & restrained motion (100ms–250ms snappy transitions).
 */
@Composable
fun YieldZeroTheme(
    isReducedMotion: Boolean? = null,
    content: @Composable () -> Unit
) {
    val colorScheme = YieldZeroColorScheme()
    val typography = YieldZeroTypography()
    val spacing = YieldZeroSpacing()
    val shapes = YieldZeroShapes()
    val elevation = YieldZeroElevation()
    val iconSizes = YieldZeroIconSizes()
    val motion = if (isReducedMotion != null) YieldZeroMotion(isReducedMotion) else YieldZeroMotion()

    CompositionLocalProvider(
        LocalYieldZeroColors provides colorScheme,
        LocalYieldZeroTypography provides typography,
        LocalYieldZeroSpacing provides spacing,
        LocalYieldZeroShapes provides shapes,
        LocalYieldZeroElevation provides elevation,
        LocalYieldZeroIconSizes provides iconSizes,
        LocalYieldZeroMotion provides motion,
        content = content
    )
}

/**
 * Convenient accessor object for YieldZero design tokens.
 */
object YieldZeroTheme {
    val colors: YieldZeroColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalYieldZeroColors.current

    val typography: YieldZeroTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalYieldZeroTypography.current

    val spacing: YieldZeroSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalYieldZeroSpacing.current

    val shapes: YieldZeroShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalYieldZeroShapes.current

    val elevation: YieldZeroElevation
        @Composable
        @ReadOnlyComposable
        get() = LocalYieldZeroElevation.current

    val iconSizes: YieldZeroIconSizes
        @Composable
        @ReadOnlyComposable
        get() = LocalYieldZeroIconSizes.current

    val motion: YieldZeroMotion
        @Composable
        @ReadOnlyComposable
        get() = LocalYieldZeroMotion.current
}
