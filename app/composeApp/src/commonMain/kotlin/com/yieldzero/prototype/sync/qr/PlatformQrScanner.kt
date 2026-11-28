package com.yieldzero.prototype.sync.qr

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Platform camera capability check.
 * Checks hardware availability and permission without prompting on app startup.
 */
expect object PlatformCameraCapability {
    /**
     * Returns true if a camera device is physically available on the current platform.
     */
    fun isCameraAvailable(): Boolean

    /**
     * Returns true if the app currently holds permission to access the camera.
     */
    fun hasCameraPermission(): Boolean
}

/**
 * Cross-platform QR Scanner View with live camera preview and ZXing barcode decoding.
 *
 * @param onCodeScanned Callback invoked when a QR code is successfully decoded.
 * @param onError Callback invoked when a fatal error or permission denial occurs.
 * @param onCancel Callback invoked when user cancels scanning.
 * @param modifier Composable layout modifier.
 */
@Composable
expect fun PlatformQrScannerView(
    onCodeScanned: (String) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
)
