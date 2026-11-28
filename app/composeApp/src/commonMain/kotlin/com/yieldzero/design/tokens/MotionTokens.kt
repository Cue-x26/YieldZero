package com.yieldzero.design.tokens

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * YieldZero Motion Design System Tokens (Phase 9).
 *
 * Core Design Philosophy:
 * 1. Purposeful & Restrained: Durations strictly short (100ms–250ms) with natural easing.
 * 2. Snappy Curves: FastOutSlowInEasing (Cubic(0.4, 0, 0.2, 1)) and LinearOutSlowInEasing.
 * 3. Zero Playful Physics: Strictly zero gratuitous bouncy effects, slow floats, or playful animations.
 * 4. Accessibility & Reduced Motion Defense: Clean fallback / instant snap transitions when reduced motion
 *    is preferred or under headless test environments (ImageComposeScene / JUnit).
 */
object YieldZeroMotionDefaults {
    /**
     * Explicit override flag for testing or user accessibility preference.
     * When null, auto-detects test/headless environments.
     */
    var forceReducedMotion: Boolean? = null

    val isReducedMotion: Boolean
        get() = forceReducedMotion ?: isRunningInTestEnvironment()

    fun isRunningInTestEnvironment(): Boolean {
        return try {
            System.getProperty("yieldzero.reduced_motion") == "true" ||
            System.getProperty("test.reduced_motion") == "true" ||
            Thread.currentThread().stackTrace.any { elem ->
                elem.className.contains("Test") ||
                elem.className.contains("junit") ||
                elem.className.contains("ImageComposeScene")
            }
        } catch (_: Throwable) {
            false
        }
    }
}

data class YieldZeroMotion(
    val isReducedMotion: Boolean = YieldZeroMotionDefaults.isReducedMotion
) {
    // -------------------------------------------------------------------------
    // Standard Durations (ms)
    // -------------------------------------------------------------------------
    val durationInstant: Int = 0
    val durationMicro: Int = if (isReducedMotion) 0 else 100
    val durationShort: Int = if (isReducedMotion) 0 else 150
    val durationMedium: Int = if (isReducedMotion) 0 else 200
    val durationModerate: Int = if (isReducedMotion) 0 else 250

    // -------------------------------------------------------------------------
    // Natural Easing Curves
    // -------------------------------------------------------------------------
    val snappyEasing = FastOutSlowInEasing
    val enterEasing = LinearOutSlowInEasing
    val exitEasing = FastOutLinearInEasing

    // -------------------------------------------------------------------------
    // Modal Sheets & Dialog Presentations
    // -------------------------------------------------------------------------
    val sheetSlideInSpec: FiniteAnimationSpec<IntOffset> = if (isReducedMotion) snap() else tween(
        durationMillis = durationModerate,
        easing = snappyEasing
    )

    val sheetSlideOutSpec: FiniteAnimationSpec<IntOffset> = if (isReducedMotion) snap() else tween(
        durationMillis = durationMedium,
        easing = exitEasing
    )

    val sheetSlideFloatSpec: FiniteAnimationSpec<Float> = if (isReducedMotion) snap() else tween(
        durationMillis = durationModerate,
        easing = snappyEasing
    )

    val scrimFadeInSpec: FiniteAnimationSpec<Float> = if (isReducedMotion) snap() else tween(
        durationMillis = durationMedium,
        easing = enterEasing
    )

    val scrimFadeOutSpec: FiniteAnimationSpec<Float> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = exitEasing
    )

    val dialogScaleInSpec: FiniteAnimationSpec<Float> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = enterEasing
    )

    val dialogFadeInSpec: FiniteAnimationSpec<Float> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = enterEasing
    )

    // -------------------------------------------------------------------------
    // Navigation & Tab Indicators
    // -------------------------------------------------------------------------
    val tabIndicatorSpec: FiniteAnimationSpec<Dp> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = snappyEasing
    )

    val tabContentColorSpec: FiniteAnimationSpec<Color> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = snappyEasing
    )

    // -------------------------------------------------------------------------
    // Checkbox & Toggle Micro-Interactions
    // -------------------------------------------------------------------------
    val checkboxToggleSpec: FiniteAnimationSpec<Float> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = snappyEasing
    )

    val checkboxColorSpec: FiniteAnimationSpec<Color> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = snappyEasing
    )

    val textColorSpec: FiniteAnimationSpec<Color> = if (isReducedMotion) snap() else tween(
        durationMillis = durationShort,
        easing = snappyEasing
    )

    // -------------------------------------------------------------------------
    // Dynamic Timer Sweep Animations
    // -------------------------------------------------------------------------
    val progressSweepSpec: FiniteAnimationSpec<Float> = if (isReducedMotion) snap() else tween(
        durationMillis = durationModerate,
        easing = snappyEasing
    )
}
