package com.yieldzero.prototype.media

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

private const val MAX_ATTACHMENT_BYTES = 50L * 1024L * 1024L // 50 MB safety cap

@Composable
actual fun rememberPhotoPickerLauncher(
    targetAttachmentsDir: String,
    onOutcome: (PhotoPickOutcome) -> Unit
): PhotoPickerLauncher {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnOutcome by rememberUpdatedState(onOutcome)
    val currentTargetDir by rememberUpdatedState(targetAttachmentsDir)

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) {
            currentOnOutcome(PhotoPickOutcome.Cancelled)
            return@rememberLauncherForActivityResult
        }
        val destDir = resolveAttachmentsDir(context, currentTargetDir)
        coroutineScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                importAndroidPhotoUri(context, uri, destDir)
            }
            currentOnOutcome(outcome)
        }
    }

    return remember(pickVisualMediaLauncher) {
        object : PhotoPickerLauncher {
            override fun launch() {
                try {
                    pickVisualMediaLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                } catch (e: Throwable) {
                    currentOnOutcome(PhotoPickOutcome.Error("Unable to open photo picker: ${e.message ?: "unknown error"}"))
                }
            }
        }
    }
}

private fun resolveAttachmentsDir(context: Context, requestedDir: String): File {
    val dir = if (requestedDir.isNotBlank()) {
        File(requestedDir)
    } else {
        File(context.filesDir, "attachments")
    }
    if (!dir.exists()) dir.mkdirs()
    return dir
}

private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
    return try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    } catch (_: Exception) {
        null
    }
}

private fun importAndroidPhotoUri(
    context: Context,
    uri: Uri,
    destDir: File
): PhotoPickOutcome {
    val resolver = context.contentResolver
    val declaredMime = resolver.getType(uri)?.lowercase()
    if (declaredMime != null && !declaredMime.startsWith("image/")) {
        return PhotoPickOutcome.Error("Only image files are supported.")
    }

    val rawDisplayName = queryDisplayName(resolver, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
    val tempFile = File(destDir, ".tmp_import_${System.nanoTime()}")

    return try {
        var totalBytes = 0L
        val digest = MessageDigest.getInstance("SHA-256")

        val openedStream = resolver.openInputStream(uri)
            ?: return PhotoPickOutcome.Error("Selected image file could not be opened.")

        openedStream.use { input ->
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    totalBytes += read
                    if (totalBytes > MAX_ATTACHMENT_BYTES) {
                        tempFile.delete()
                        return PhotoPickOutcome.Error("Image exceeds the 50 MB size limit.")
                    }
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }
        }

        if (totalBytes <= 0L) {
            tempFile.delete()
            return PhotoPickOutcome.Error("Selected image file is empty.")
        }

        // Validate image header without allocating pixel buffer
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            tempFile.delete()
            return PhotoPickOutcome.Error("Selected file is not a valid image.")
        }

        val resolvedMime = boundsOpts.outMimeType?.lowercase()
            ?.takeIf { it.startsWith("image/") }
            ?: declaredMime
            ?: "image/jpeg"

        val contentHash = digest.digest().joinToString("") { "%02x".format(it) }
        val ext = when {
            resolvedMime.contains("png") -> "png"
            resolvedMime.contains("webp") -> "webp"
            resolvedMime.contains("gif") -> "gif"
            resolvedMime.contains("bmp") -> "bmp"
            else -> "jpg"
        }
        val stem = rawDisplayName
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(32)
            .ifBlank { "photo" }
        val storedFileName = "att_${contentHash.take(12)}_${stem}.$ext"
        val finalFile = File(destDir, storedFileName)

        if (!finalFile.exists() || finalFile.length() != totalBytes) {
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
            mimeType = resolvedMime
        )
    } catch (e: SecurityException) {
        tempFile.delete()
        PhotoPickOutcome.Error("Permission denied while accessing selected photo.")
    } catch (e: Exception) {
        tempFile.delete()
        PhotoPickOutcome.Error("Failed to attach photo: ${e.message ?: "unreadable file"}")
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
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return@withContext null

        var sampleSize = 1
        while ((rawW / sampleSize) > maxDimensionPx || (rawH / sampleSize) > maxDimensionPx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@withContext null
        val rotated = applyExifRotationIfNeeded(file.absolutePath, decoded)
        if (rotated !== decoded) {
            decoded.recycle()
        }
        rotated.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

private fun applyExifRotationIfNeeded(filePath: String, bitmap: Bitmap): Bitmap {
    return try {
        val exif = ExifInterface(filePath)
        val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    } catch (_: Throwable) {
        bitmap
    }
}
