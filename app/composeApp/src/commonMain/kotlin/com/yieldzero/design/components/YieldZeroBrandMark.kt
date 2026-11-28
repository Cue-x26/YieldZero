package com.yieldzero.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yieldzero.design.tokens.YieldZeroMotionDefaults
import com.yieldzero.design.tokens.YieldZeroPalette
import kotlinx.coroutines.launch

/**
 * Process-level state tracking cold splash completion.
 *
 * Ensures warm starts, orientation changes, and Activity recreations resume
 * instantaneously with zero splash re-execution and zero white flash.
 */
object SplashState {
    @Volatile
    var hasCompletedColdSplash: Boolean = false

    fun resetForTest() {
        hasCompletedColdSplash = false
    }
}

/**
 * Shared extension function to draw the YieldZero brand mark onto any DrawScope
 * (used by Canvas composable, Painters, and custom graphics).
 *
 * Visual geometry precisely matches ic_launcher.xml and builds/desktop/yieldzero.svg:
 * - Pure AMOLED Black (#000000) background
 * - Outer charcoal focus ring (#1A1A1A, stroke = 2dp at 108dp base)
 * - Restrained blue inner focus ring (#4F83F5, stroke = 3.5dp at 108dp base)
 * - Central #4F83F5 Zero core dot (r = 6dp at 108dp base)
 */
fun DrawScope.drawYieldZeroBrandMark(
    outerRingColor: Color = Color(0xFF1A1A1A),
    innerRingColor: Color = YieldZeroPalette.Accent,
    coreDotColor: Color = YieldZeroPalette.Accent
) {
    val w = this.size.width
    val h = this.size.height
    val minDim = minOf(w, h)
    val center = Offset(w / 2f, h / 2f)
    val scale = minDim / 108f

    // Outer charcoal focus ring (r=40 at 108dp base, stroke=2)
    drawCircle(
        color = outerRingColor,
        radius = 40f * scale,
        center = center,
        style = Stroke(width = 2f * scale)
    )

    // Inner restrained blue focus ring (r=28 at 108dp base, stroke=3.5)
    drawCircle(
        color = innerRingColor,
        radius = 28f * scale,
        center = center,
        style = Stroke(
            width = 3.5f * scale,
            cap = StrokeCap.Round
        )
    )

    // Stylized Zero Core Center Dot (r=6 at 108dp base)
    drawCircle(
        color = coreDotColor,
        radius = 6f * scale,
        center = center
    )
}

/**
 * Pure lightweight Compose Canvas brand mark.
 *
 * Strictly zero marketing text, zero headings, zero AI gradients, zero progress indicators.
 */
@Composable
fun YieldZeroBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 108.dp,
    outerRingColor: Color = Color(0xFF1A1A1A),
    innerRingColor: Color = YieldZeroPalette.Accent,
    coreDotColor: Color = YieldZeroPalette.Accent
) {
    Canvas(modifier = modifier.size(size)) {
        drawYieldZeroBrandMark(
            outerRingColor = outerRingColor,
            innerRingColor = innerRingColor,
            coreDotColor = coreDotColor
        )
    }
}

/**
 * YieldZero Splash Host Container.
 *
 * Mounts [content] (YieldZeroApp) immediately from frame 0 underneath, ensuring
 * DatabaseService, TimerEngine, and audio playback initialize without any artificial delay.
 *
 * Overlays an AMOLED #000000 splash layer on frame 1 with the centered YieldZeroBrandMark.
 * After the first frame composes (via withFrameNanos), initiates a crisp ~200ms fade-out
 * and 1.0f -> 1.04f scale glide revealing the Eisenhower Matrix smoothly.
 *
 * Supports [forceShowSplashForTest] and [forceTransitionForTest] for visual verification.
 */
@Composable
fun YieldZeroSplashHost(
    isDesktop: Boolean,
    forceShowSplashForTest: Boolean = false,
    forceTransitionForTest: Boolean = false,
    isContentReady: Boolean = true,
    onFirstAppFrame: () -> Unit = {},
    content: @Composable () -> Unit
) {
    // Determine whether splash overlay should be active
    val shouldDisplaySplash = forceShowSplashForTest || forceTransitionForTest || !SplashState.hasCompletedColdSplash

    var splashVisible by remember { mutableStateOf(shouldDisplaySplash) }
    val initialAlpha = when {
        forceTransitionForTest -> 0.5f
        shouldDisplaySplash -> 1f
        else -> 0f
    }
    val initialScale = when {
        forceTransitionForTest -> 1.02f
        else -> 1f
    }
    val alphaAnim = remember { Animatable(initialAlpha) }
    val scaleAnim = remember { Animatable(initialScale) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Frame 0: Underlying application mounts immediately
        content()

        // Splash overlay layer
        if (splashVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = alphaAnim.value
                    }
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                YieldZeroBrandMark(
                    modifier = Modifier.graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                    },
                    size = 108.dp
                )
            }
        }
    }

    LaunchedEffect(forceShowSplashForTest, forceTransitionForTest, isContentReady) {
        if (!shouldDisplaySplash) {
            splashVisible = false
            return@LaunchedEffect
        }

        if (!forceShowSplashForTest && !forceTransitionForTest && !isContentReady) {
            return@LaunchedEffect
        }

        // Wait for first frame with ready content to compose
        withFrameNanos { /* first frame rendered */ }
        onFirstAppFrame()

        if (forceShowSplashForTest) {
            alphaAnim.snapTo(1f)
            scaleAnim.snapTo(1f)
            return@LaunchedEffect
        }

        if (forceTransitionForTest) {
            alphaAnim.snapTo(0.5f)
            scaleAnim.snapTo(1.02f)
            return@LaunchedEffect
        }

        if (YieldZeroMotionDefaults.isReducedMotion) {
            alphaAnim.snapTo(0f)
            scaleAnim.snapTo(1f)
            splashVisible = false
            SplashState.hasCompletedColdSplash = true
        } else {
            val durationMs = 200
            launch {
                scaleAnim.animateTo(
                    targetValue = 1.04f,
                    animationSpec = tween(
                        durationMillis = durationMs,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            launch {
                alphaAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = durationMs,
                        easing = LinearOutSlowInEasing
                    )
                )
                splashVisible = false
                SplashState.hasCompletedColdSplash = true
            }
        }
    }
}
