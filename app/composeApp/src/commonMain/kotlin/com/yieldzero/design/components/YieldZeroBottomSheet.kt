package com.yieldzero.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yieldzero.design.components.YieldZeroInsets.yieldZeroModalInsets
import com.yieldzero.design.theme.YieldZeroTheme

/**
 * YieldZero Standard Modal Bottom Sheet Container.
 *
 * Design Constraints:
 * 1. Surface #121212 with 16dp top-rounded corners.
 * 2. Visual Drag Handle: 32dp x 4dp with accessible touch area.
 * 3. Preserves underlying Eisenhower Matrix context without navigating to a separate screen.
 * 4. Close icon button enforces the 48dp touch target minimum.
 */
@Composable
fun YieldZeroBottomSheetContainer(
    title: String,
    onClose: () -> Unit,
    closeIcon: ImageVector,
    modifier: Modifier = Modifier,
    actionButton: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.bottomSheet,
        color = colors.surface2,
        elevation = YieldZeroTheme.elevation.bottomSheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .yieldZeroModalInsets()
                .padding(bottom = spacing.space6)
        ) {
            // Drag Handle Indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(spacing.space6),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = spacing.space8, height = spacing.space1)
                        .clip(shapes.pill)
                        .background(colors.textDisabled)
                )
            }

            // Sheet Header (Title, Close Button, Optional Action)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.space4, vertical = spacing.space1),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = typography.sectionHeading,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )

                if (actionButton != null) {
                    actionButton()
                    Spacer(modifier = Modifier.width(spacing.space2))
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(spacing.minTouchTarget)
                ) {
                    Icon(
                        imageVector = closeIcon,
                        contentDescription = "Close sheet",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.space2))

            // Sheet Body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.space4)
            ) {
                content()
            }
        }
    }
}

/**
 * YieldZero Animated Modal Bottom Sheet Wrapper (Phase 9).
 *
 * Provides purposeful, restrained slide-in/slide-out with scrim alpha fade (150ms-250ms),
 * natural easing (FastOutSlowInEasing / LinearOutSlowInEasing), and clean fallback/snap
 * when reduced motion is preferred or under headless tests.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun YieldZeroModalBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.65f,
    isCenteredDialog: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = YieldZeroTheme.colors
    val motion = YieldZeroTheme.motion

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = motion.scrimFadeInSpec),
        exit = fadeOut(animationSpec = motion.scrimFadeOutSpec)
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = if (isCenteredDialog) Alignment.Center else Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .animateEnterExit(
                        enter = if (isCenteredDialog) {
                            scaleIn(initialScale = 0.95f, animationSpec = motion.dialogScaleInSpec) +
                                fadeIn(animationSpec = motion.dialogFadeInSpec)
                        } else {
                            slideInVertically(
                                initialOffsetY = { it },
                                animationSpec = motion.sheetSlideInSpec
                            )
                        },
                        exit = if (isCenteredDialog) {
                            scaleOut(targetScale = 0.95f, animationSpec = motion.dialogScaleInSpec) +
                                fadeOut(animationSpec = motion.dialogFadeInSpec)
                        } else {
                            slideOutVertically(
                                targetOffsetY = { it },
                                animationSpec = motion.sheetSlideOutSpec
                            )
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {} // Consume clicks inside sheet content to prevent backdrop dismiss
                    )
            ) {
                content()
            }
        }
    }
}
