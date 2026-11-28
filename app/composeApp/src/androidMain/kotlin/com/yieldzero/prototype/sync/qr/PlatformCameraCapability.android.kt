package com.yieldzero.prototype.sync.qr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.yieldzero.design.preview.MainActivity

actual object PlatformCameraCapability {
    actual fun isCameraAvailable(): Boolean {
        val context = MainActivity.appContext ?: return false
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }

    actual fun hasCameraPermission(): Boolean {
        val context = MainActivity.appContext ?: return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }
}
