package com.yieldzero.prototype.ui

import androidx.compose.runtime.Composable

@Composable
actual fun YieldZeroBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop keyboard back/dismiss navigation is dispatched through DesktopAppController / Window.onKeyEvent
}
