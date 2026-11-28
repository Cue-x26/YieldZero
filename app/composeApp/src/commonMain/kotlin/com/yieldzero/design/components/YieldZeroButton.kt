package com.yieldzero.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yieldzero.design.theme.YieldZeroTheme

enum class ButtonVariant {
    Primary,    // Accent blue fill (#4F83F5), Inverse text (#000000)
    Secondary,  // Raised surface fill (#1A1A1A), Primary text (#F5F5F5)
    Outlined,   // Transparent fill, 1dp border (#252525), Primary text (#F5F5F5)
    Danger      // Destructive tint (#301515), Danger text (#F06A65)
}

/**
 * YieldZero Standard Action Button.
 *
 * Strict Design Rules:
 * 1. Enforces the non-negotiable 48dp minimum touch target.
 * 2. Primary button uses restrained blue accent #4F83F5 with high-contrast text.
 * 3. Never uses purple or neon glow effects.
 * 4. Content descriptions and accessibility roles are built-in.
 */
@Composable
fun YieldZeroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Primary,
    enabled: Boolean = true,
    compact: Boolean = false,
    contentPadding: PaddingValues? = null,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val shapes = YieldZeroTheme.shapes

    val backgroundColor: Color
    val contentColor: Color
    val border: BorderStroke?

    when (variant) {
        ButtonVariant.Primary -> {
            backgroundColor = if (enabled) colors.accent else colors.surface2
            contentColor = if (enabled) colors.textInverse else colors.textDisabled
            border = null
        }
        ButtonVariant.Secondary -> {
            backgroundColor = if (enabled) colors.surface3 else colors.surface1
            contentColor = if (enabled) colors.textPrimary else colors.textDisabled
            border = null
        }
        ButtonVariant.Outlined -> {
            backgroundColor = Color.Transparent
            contentColor = if (enabled) colors.textPrimary else colors.textDisabled
            border = BorderStroke(1.dp, if (enabled) colors.divider else colors.surface1)
        }
        ButtonVariant.Danger -> {
            backgroundColor = if (enabled) colors.dangerMuted else colors.surface1
            contentColor = if (enabled) colors.danger else colors.textDisabled
            border = null
        }
    }

    val resolvedPadding = contentPadding ?: if (compact) {
        PaddingValues(horizontal = spacing.space3, vertical = spacing.space2)
    } else {
        PaddingValues(horizontal = spacing.space4, vertical = spacing.space3)
    }

    Surface(
        modifier = modifier
            .defaultMinSize(
                minWidth = spacing.minTouchTarget,
                minHeight = spacing.minTouchTarget
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (variant == ButtonVariant.Primary) colors.surfacePressed else colors.accent),
                onClick = onClick
            ),
        shape = shapes.medium,
        color = backgroundColor,
        contentColor = contentColor,
        border = border
    ) {
        Box(
            modifier = Modifier.padding(resolvedPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(if (compact) spacing.space1 else spacing.space2))
                }
                Text(
                    text = text,
                    style = typography.button,
                    color = contentColor
                )
            }
        }
    }
}
