package com.yieldzero.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yieldzero.design.components.YieldZeroInsets.yieldZeroNavigationBarPadding
import com.yieldzero.design.theme.YieldZeroTheme

enum class NavDestination {
    Home,   // Eisenhower Matrix (Primary default)
    Tools   // Tools Hub (Calendar, Timer, Stopwatch, Habits)
}

/**
 * YieldZero Bottom Navigation Bar.
 *
 * Strict Architectural Constraints:
 * 1. Exactly TWO primary destinations: Home (Eisenhower Matrix) and Tools.
 * 2. Permanent AMOLED dark background (#000000).
 * 3. 48dp minimum touch target hit areas per tab.
 * 4. Active tab indicator pill transitions smoothly between tabs (150ms FastOutSlowInEasing).
 * 5. Active tab icon & label colors interpolate smoothly between #808080 and #4F83F5.
 * 6. Zero decorative emojis.
 * 7. Complies with Android gesture navigation insets.
 */
@Composable
fun YieldZeroNavigationBar(
    currentDestination: NavDestination,
    onDestinationSelected: (NavDestination) -> Unit,
    homeIcon: ImageVector,
    toolsIcon: ImageVector,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val spacing = YieldZeroTheme.spacing
    val motion = YieldZeroTheme.motion

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .yieldZeroNavigationBarPadding()
    ) {
        // 1dp subtle top separator line
        Divider(
            color = colors.divider,
            thickness = 1.dp
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(spacing.bottomNavHeight),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
            ) {
                val totalWidth = maxWidth
                val tabWidth = totalWidth / 2
                val pillWidth = 32.dp
                val selectedIndex = if (currentDestination == NavDestination.Home) 0 else 1
                val targetOffset = (tabWidth * selectedIndex) + ((tabWidth - pillWidth) / 2)

                val animatedPillOffset by animateDpAsState(
                    targetValue = targetOffset,
                    animationSpec = motion.tabIndicatorSpec
                )

                // Smooth sliding active tab indicator pill (Phase 9 Motion)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = animatedPillOffset, y = 0.dp)
                        .width(pillWidth)
                        .height(2.dp)
                        .clip(YieldZeroTheme.shapes.pill)
                        .background(colors.accent)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Destination 1: Home (Eisenhower Matrix)
                    YieldZeroNavItem(
                        label = "Home",
                        icon = homeIcon,
                        isSelected = currentDestination == NavDestination.Home,
                        onClick = { onDestinationSelected(NavDestination.Home) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )

                    // Destination 2: Tools (Tools Hub)
                    YieldZeroNavItem(
                        label = "Tools",
                        icon = toolsIcon,
                        isSelected = currentDestination == NavDestination.Tools,
                        onClick = { onDestinationSelected(NavDestination.Tools) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun YieldZeroNavItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val spacing = YieldZeroTheme.spacing
    val motion = YieldZeroTheme.motion

    // Smooth color interpolation between inactive #808080 and active #4F83F5 (Phase 9 Motion)
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) colors.accent else colors.textTertiary,
        animationSpec = motion.tabContentColorSpec
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = spacing.minTouchTarget)
            .clickable(
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = colors.accentMuted),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = spacing.space1)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
            )
            Spacer(modifier = Modifier.height(spacing.space1))
            Text(
                text = label,
                style = typography.navLabel,
                color = contentColor
            )
        }
    }
}
