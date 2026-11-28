package com.yieldzero.prototype.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

sealed class PhotoPickOutcome {
    data class Success(
        val storedFileName: String,
        val storedFilePath: String,
        val contentHash: String,
        val byteSize: Long,
        val mimeType: String
    ) : PhotoPickOutcome()

    data object Cancelled : PhotoPickOutcome()
    data class Error(val message: String) : PhotoPickOutcome()
}

interface PhotoPickerLauncher {
    fun launch()
}

/**
 * Opens the platform native image selector (Android System Photo Picker / Linux desktop image chooser),
 * validates image integrity, streams bytes into [targetAttachmentsDir] without holding full files in RAM,
 * and returns [PhotoPickOutcome].
 */
@Composable
expect fun rememberPhotoPickerLauncher(
    targetAttachmentsDir: String,
    onOutcome: (PhotoPickOutcome) -> Unit
): PhotoPickerLauncher

/**
 * Decodes a downsampled [ImageBitmap] off the main thread for thumbnail or full preview rendering.
 * Returns null gracefully if the file is missing, corrupt, or not a valid image.
 */
expect suspend fun loadAttachmentImageBitmap(
    filePath: String,
    maxDimensionPx: Int
): ImageBitmap?
