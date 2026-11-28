package com.yieldzero.prototype.ui

import androidx.compose.runtime.Composable

/**
 * Multiplatform system back button / back gesture handler.
 * On Android, intercepts system back gestures and back button presses via AndroidX BackHandler.
 * On Desktop, acts as a passive container as desktop keys are dispatched via DesktopAppController.
 */
@Composable
expect fun YieldZeroBackHandler(enabled: Boolean = true, onBack: () -> Unit)
