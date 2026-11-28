package com.yieldzero.prototype.sync.qr

import java.io.File

actual object PlatformCameraCapability {
    actual fun isCameraAvailable(): Boolean {
        // Check for Linux v4l2 device nodes (/dev/video*) or macOS / Windows availability
        val videoDevices = runCatching {
            File("/dev").listFiles { _, name -> name.startsWith("video") }
        }.getOrNull()

        if (!videoDevices.isNullOrEmpty()) {
            return true
        }

        // Also check if ffmpeg is available
        val hasFfmpeg = runCatching {
            val process = ProcessBuilder("which", "ffmpeg").start()
            process.waitFor() == 0
        }.getOrDefault(false)

        return hasFfmpeg
    }

    actual fun hasCameraPermission(): Boolean {
        // Desktop OS (Linux / CachyOS) does not use Android-style runtime camera permissions;
        // user permissions are governed by user group memberships (e.g. video group or DAC permissions).
        val video0 = File("/dev/video0")
        if (video0.exists()) {
            return video0.canRead()
        }
        return isCameraAvailable()
    }
}
