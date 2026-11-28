package com.yieldzero.design.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * YieldZero Window-Insets Architecture & Defense Modifiers.
 *
 * Problem Addressed:
 * In Android 15 (API 35+) and modern Android edge-to-edge environments, content renders behind
 * system bars unless strictly guarded. Without explicit insets architecture:
 * 1. Top screen headers collide with the status bar clock, battery icon, and camera punch hole.
 * 2. Bottom navigation bars, FABs, and bottom actions collide with the 3-button or gesture navigation pill.
 * 3. Software keyboard (IME) expands and completely covers active text input fields and modal action buttons.
 *
 * On Desktop (CachyOS Wayland / Linux JVM), these standard Compose insets evaluate safely to 0.dp,
 * enabling 100% shared common code without platform-specific forks or layout regressions.
 */
object YieldZeroInsets {
    /**
     * Top-level app bar / header padding ensuring content begins safely below the physical status bar
     * and display camera cutout.
     */
    fun Modifier.yieldZeroStatusBarPadding(): Modifier = this.statusBarsPadding()

    /**
     * Bottom-level navigation bar and docked action padding ensuring controls sit safely above the
     * Android gesture navigation pill or 3-button navigation bar.
     */
    fun Modifier.yieldZeroNavigationBarPadding(): Modifier = this.navigationBarsPadding()

    /**
     * IME defense modifier ensuring text fields and scrollable containers move smoothly upward
     * when the virtual software keyboard opens.
     */
    fun Modifier.yieldZeroImePadding(): Modifier = this.imePadding()

    /**
     * Standard modal bottom sheet insets defense: guards against both gesture navigation bar at the
     * bottom and software keyboard expansion during text input without double-counting their heights.
     */
    @Composable
    fun Modifier.yieldZeroModalInsets(): Modifier =
        this.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
}
