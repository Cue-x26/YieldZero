package com.yieldzero.prototype.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.awt.GraphicsEnvironment
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_DESKTOP_ATTACHMENT_BYTES = 50L * 1024L * 1024L
private val ALLOWED_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

@Composable
actual fun rememberPhotoPickerLauncher(
    targetAttachmentsDir: String,
    onOutcome: (PhotoPickOutcome) -> Unit
): PhotoPickerLauncher {
    val coroutineScope = rememberCoroutineScope()
    val currentOnOutcome by rememberUpdatedState(onOutcome)
    val currentTargetDir by rememberUpdatedState(targetAttachmentsDir)

    return remember {
        object : PhotoPickerLauncher {
            override fun launch() {
                if (GraphicsEnvironment.isHeadless()) {
                    currentOnOutcome(PhotoPickOutcome.Error("File picker is unavailable in headless mode."))
                    return
                }
                SwingUtilities.invokeLater {
                    try {
                        val chooser = JFileChooser().apply {
                            dialogTitle = "Select Photo"
                            isMultiSelectionEnabled = false
                            fileSelectionMode = JFileChooser.FILES_ONLY
                            isAcceptAllFileFilterUsed = false
                            fileFilter = FileNameExtensionFilter(
                                "Images (PNG, JPG, JPEG, WEBP, GIF, BMP)",
                                "png", "jpg", "jpeg", "webp", "gif", "bmp"
                            )
                        }
                        val result = chooser.showOpenDialog(null)
                        if (result != JFileChooser.APPROVE_OPTION) {
                            coroutineScope.launch(Dispatchers.Main) {
                                currentOnOutcome(PhotoPickOutcome.Cancelled)
                            }
                            return@invokeLater
                        }
                        val selectedFile = chooser.selectedFile
                        if (selectedFile == null) {
                            coroutineScope.launch(Dispatchers.Main) {
                                currentOnOutcome(PhotoPickOutcome.Cancelled)
                            }
                            return@invokeLater
                        }
                        val destDir = resolveDesktopAttachmentsDir(currentTargetDir)
                        coroutineScope.launch {
                            val outcome = withContext(Dispatchers.IO) {
                                importDesktopImageFile(selectedFile, destDir)
                            }
                            currentOnOutcome(outcome)
                        }
                    } catch (e: Throwable) {
                        coroutineScope.launch(Dispatchers.Main) {
                            currentOnOutcome(
                                PhotoPickOutcome.Error("Unable to open image chooser: ${e.message ?: "unknown error"}")
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun resolveDesktopAttachmentsDir(requestedDir: String): File {
    val dir = if (requestedDir.isNotBlank()) {
        File(requestedDir)
    } else {
        File(System.getProperty("java.io.tmpdir"), "yieldzero_attachments")
    }
    if (!dir.exists()) dir.mkdirs()
    return dir
}

/**
 * Validates, hashes, and copies a local image file into [destDir] using bounded 8 KB streaming I/O.
 */
internal fun importDesktopImageFile(
    sourceFile: File,
    destDir: File
): PhotoPickOutcome {
    if (!sourceFile.exists() || !sourceFile.isFile || !sourceFile.canRead()) {
        return PhotoPickOutcome.Error("Selected image file is unavailable or unreadable.")
    }
    val fileSize = sourceFile.length()
    if (fileSize <= 0L) {
        return PhotoPickOutcome.Error("Selected image file is empty.")
    }
    if (fileSize > MAX_DESKTOP_ATTACHMENT_BYTES) {
        return PhotoPickOutcome.Error("Image exceeds the 50 MB size limit.")
    }

    val extLower = sourceFile.extension.lowercase()
    if (extLower !in ALLOWED_IMAGE_EXTENSIONS) {
        return PhotoPickOutcome.Error("Only image files (PNG, JPG, WEBP, GIF, BMP) are supported.")
    }

    if (!destDir.exists()) destDir.mkdirs()
    val tempFile = File(destDir, ".tmp_import_${System.nanoTime()}")

    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }
        }

        // Validate image header/codec cleanly without decompressing full frame into UI RAM
        val rawBytes = tempFile.readBytes()
        val skiaData = Data.makeFromBytes(rawBytes)
        val codec = try {
            Codec.makeFromData(skiaData)
        } catch (_: Throwable) {
            null
        }
        if (codec == null) {
            skiaData.close()
            tempFile.delete()
            return PhotoPickOutcome.Error("Selected file is not a valid or supported image.")
        }
        val info = codec.imageInfo
        val encodedFmt = codec.encodedImageFormat.name.lowercase()
        codec.close()
        skiaData.close()

        if (info.width <= 0 || info.height <= 0) {
            tempFile.delete()
            return PhotoPickOutcome.Error("Selected image has invalid dimensions.")
        }

        val (mimeType, finalExt) = when (encodedFmt) {
            "png" -> "image/png" to "png"
            "jpeg" -> "image/jpeg" to "jpg"
            "webp" -> "image/webp" to "webp"
            "gif" -> "image/gif" to "gif"
            "bmp" -> "image/bmp" to "bmp"
            else -> when (extLower) {
                "png" -> "image/png" to "png"
                "webp" -> "image/webp" to "webp"
                "gif" -> "image/gif" to "gif"
                "bmp" -> "image/bmp" to "bmp"
                else -> "image/jpeg" to "jpg"
            }
        }

        val contentHash = digest.digest().joinToString("") { "%02x".format(it) }
        val stem = sourceFile.nameWithoutExtension
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(32)
            .ifBlank { "photo" }
        val storedFileName = "att_${contentHash.take(12)}_${stem}.$finalExt"
        val finalFile = File(destDir, storedFileName)

        if (!finalFile.exists() || finalFile.length() != tempFile.length()) {
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
        } else {
            tempFile.delete()
        }

        PhotoPickOutcome.Success(
            storedFileName = storedFileName,
            storedFilePath = finalFile.absolutePath,
            contentHash = contentHash,
            byteSize = finalFile.length(),
            mimeType = mimeType
        )
    } catch (e: SecurityException) {
        tempFile.delete()
        PhotoPickOutcome.Error("Permission denied while accessing selected file.")
    } catch (e: Throwable) {
        tempFile.delete()
        PhotoPickOutcome.Error("Failed to attach image: ${e.message ?: "unknown error"}")
    }
}

actual suspend fun loadAttachmentImageBitmap(
    filePath: String,
    maxDimensionPx: Int
): ImageBitmap? = withContext(Dispatchers.IO) {
    if (filePath.isBlank() || maxDimensionPx <= 0) return@withContext null
    val file = File(filePath)
    if (!file.exists() || !file.isFile || file.length() <= 0L) return@withContext null

    try {
        val rawBytes = file.readBytes()
        val skiaImage = Image.makeFromEncoded(rawBytes)
        try {
            val w = skiaImage.width
            val h = skiaImage.height
            if (w <= 0 || h <= 0) return@withContext null

            val maxDim = max(w, h)
            if (maxDim <= maxDimensionPx) {
                return@withContext skiaImage.toComposeImageBitmap()
            }

            val scale = maxDimensionPx.toFloat() / maxDim.toFloat()
            val targetW = (w * scale).roundToInt().coerceAtLeast(1)
            val targetH = (h * scale).roundToInt().coerceAtLeast(1)
            val surface = Surface.makeRasterN32Premul(targetW, targetH)
            try {
                surface.canvas.drawImageRect(
                    skiaImage,
                    Rect.makeWH(w.toFloat(), h.toFloat()),
                    Rect.makeWH(targetW.toFloat(), targetH.toFloat())
                )
                val scaled = surface.makeImageSnapshot()
                try {
                    return@withContext scaled.toComposeImageBitmap()
                } finally {
                    scaled.close()
                }
            } finally {
                surface.close()
            }
        } finally {
            skiaImage.close()
        }
    } catch (_: Throwable) {
        null
    }
}
