package com.yieldzero.prototype.sync.qr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

@Composable
actual fun PlatformQrScannerView(
    onCodeScanned: (String) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier
) {
    val isAvailable = remember { PlatformCameraCapability.isCameraAvailable() }
    var currentBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(if (!isAvailable) "No camera device detected" else null) }
    val hasScanned = remember { AtomicBoolean(false) }

    // Start background capture if camera is available
    if (isAvailable && errorMessage == null) {
        DisposableEffect(Unit) {
            val processHolder = arrayOfNulls<Process>(1)
            val isCancelled = AtomicBoolean(false)
            val framesDecoded = AtomicInteger(0)

            val thread = Thread({
                try {
                    // Probe capture-capable video device (/dev/video*)
                    val videoDevice = findVideoCaptureDevice() ?: run {
                        SwingUtilities.invokeLater {
                            errorMessage = "No video capture device found (/dev/video*)"
                            onError("No video capture device found")
                        }
                        return@Thread
                    }

                    // Launch ffmpeg process streaming MJPEG to stdout
                    val pb = ProcessBuilder(
                        "ffmpeg",
                        "-f", "v4l2",
                        "-video_size", "640x480",
                        "-framerate", "15",
                        "-i", videoDevice,
                        "-f", "mjpeg",
                        "-q:v", "5",
                        "pipe:1"
                    )
                    pb.redirectError(ProcessBuilder.Redirect.DISCARD)
                    val process = pb.start()
                    processHolder[0] = process

                    val inputStream = process.inputStream
                    val qrReader = QRCodeReader()
                    val decodeHints = mapOf(
                        DecodeHintType.TRY_HARDER to true,
                        DecodeHintType.CHARACTER_SET to "UTF-8"
                    )
                    var rgbArray = IntArray(0)

                    // Parse multipart MJPEG stream from stdout
                    readMjpegStream(inputStream, isCancelled) { jpegBytes ->
                        if (isCancelled.get() || hasScanned.get()) return@readMjpegStream

                        try {
                            val bais = ByteArrayInputStream(jpegBytes)
                            val bufferedImage = ImageIO.read(bais) ?: return@readMjpegStream
                            val width = bufferedImage.width
                            val height = bufferedImage.height

                            framesDecoded.incrementAndGet()

                            // 1. Update preview bitmap on UI thread
                            val composeBitmap = bufferedImage.toComposeImageBitmap()
                            SwingUtilities.invokeLater {
                                currentBitmap = composeBitmap
                            }

                            // 2. Scan frame for QR code (reusing pixel buffer across frames)
                            val neededPixels = width * height
                            if (rgbArray.size < neededPixels) {
                                rgbArray = IntArray(neededPixels)
                            }
                            bufferedImage.getRGB(0, 0, width, height, rgbArray, 0, width)
                            val source = RGBLuminanceSource(width, height, rgbArray)
                            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))

                            try {
                                val result = qrReader.decode(binaryBitmap, decodeHints)
                                if (result != null && !result.text.isNullOrBlank()) {
                                    if (hasScanned.compareAndSet(false, true)) {
                                        process.destroyForcibly()
                                        SwingUtilities.invokeLater {
                                            onCodeScanned(result.text)
                                        }
                                    }
                                }
                            } catch (_: Exception) {
                                // Frame does not contain QR code, continue stream
                            }
                        } catch (_: Exception) {
                            // Decode error on partial frame, ignore
                        }
                    }

                    // Check if ffmpeg exited without delivering frames
                    val exitCode = runCatching { process.waitFor() }.getOrDefault(-1)
                    if (!isCancelled.get() && !hasScanned.get() && framesDecoded.get() == 0) {
                        SwingUtilities.invokeLater {
                            errorMessage = "Camera stream exited unexpectedly (code $exitCode)"
                            onError("Camera stream exited unexpectedly (code $exitCode)")
                        }
                    }
                } catch (e: Exception) {
                    if (!isCancelled.get()) {
                        val msg = e.message ?: "Failed to open camera stream"
                        SwingUtilities.invokeLater {
                            errorMessage = msg
                            onError(msg)
                        }
                    }
                } finally {
                    processHolder[0]?.destroyForcibly()
                }
            }, "DesktopCameraScannerThread")

            thread.isDaemon = true
            thread.start()

            onDispose {
                isCancelled.set(true)
                try {
                    processHolder[0]?.destroyForcibly()
                } catch (_: Exception) {}
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF000000)),
        contentAlignment = Alignment.Center
    ) {
        val err = errorMessage
        if (err != null) {
            // Graceful fallback UI when camera is unavailable
            DesktopNoCameraFallbackUi(
                errorMessage = err,
                onCancel = {
                    SwingUtilities.invokeLater { onCancel() }
                }
            )
        } else {
            val bmp = currentBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Camera live preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    text = "Starting camera preview...",
                    color = Color(0xFFCCCCCC),
                    fontSize = 14.sp
                )
            }

            // Viewfinder reticle
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .aspectRatio(1f)
                        .border(2.dp, Color(0xFF4F83F5), RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            // Close button
            IconButton(
                onClick = {
                    SwingUtilities.invokeLater { onCancel() }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(40.dp)
                    .background(Color(0x88000000), shape = RoundedCornerShape(20.dp))
            ) {
                Icon(
                    imageVector = YieldZeroIconVectors.FilledClose,
                    contentDescription = "Close scanner",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun DesktopNoCameraFallbackUi(
    errorMessage: String,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = YieldZeroIconVectors.VideocamOff,
            contentDescription = "No Camera",
            tint = Color(0xFFF87171),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No Camera Available",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage,
            color = Color(0xFFAAAAAA),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "You can pair using manual code entry instead.",
            color = Color(0xFF71717A),
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        IconButton(
            onClick = onCancel,
            modifier = Modifier
                .size(48.dp)
                .background(Color(0xFF1E1E1E), shape = RoundedCornerShape(24.dp))
        ) {
            Icon(
                imageVector = YieldZeroIconVectors.FilledClose,
                contentDescription = "Close",
                tint = Color.White
            )
        }
    }
}

/**
 * Probes available /dev/video* devices and returns the path of a device that supports Video Capture.
 * Filters out metadata-only nodes (e.g. /dev/video1 with Device Caps 0x04a00000 Metadata Capture).
 */
private fun findVideoCaptureDevice(): String? {
    val dev = File("/dev")
    val list = dev.listFiles { _, name -> name.startsWith("video") } ?: return null
    val sorted = list.sortedBy { it.name }

    for (file in sorted) {
        val path = file.absolutePath
        // Check with v4l2-ctl if available
        val isCapture = runCatching {
            val p = ProcessBuilder("v4l2-ctl", "--device=$path", "--info").start()
            val text = p.inputStream.bufferedReader().readText()
            p.waitFor()
            // Check that Device Caps contains Video Capture (not just Metadata Capture)
            val devCapsSection = text.substringAfter("Device Caps", "").substringBefore("Media Driver Info", "")
            devCapsSection.contains("Video Capture")
        }.getOrNull()

        if (isCapture == true) {
            return path
        }
    }

    // Fallback to first readable /dev/video* if v4l2-ctl check was not conclusive
    return sorted.firstOrNull { it.canRead() }?.absolutePath ?: sorted.firstOrNull()?.absolutePath
}

/**
 * Reads JPEG frames delimited by SOI (0xFF, 0xD8) and EOI (0xFF, 0xD9) from an MJPEG byte stream.
 */
private fun readMjpegStream(
    input: InputStream,
    isCancelled: AtomicBoolean,
    onFrame: (ByteArray) -> Unit
) {
    var inFrame = false
    val buffer = ByteArrayOutputStream(64 * 1024)
    var prevByte = -1

    while (!isCancelled.get()) {
        val b = input.read()
        if (b == -1) break

        if (!inFrame) {
            if (prevByte == 0xFF && b == 0xD8) {
                inFrame = true
                buffer.reset()
                buffer.write(0xFF)
                buffer.write(0xD8)
            }
        } else {
            buffer.write(b)
            if (prevByte == 0xFF && b == 0xD9) {
                inFrame = false
                val jpegBytes = buffer.toByteArray()
                onFrame(jpegBytes)
            }
        }
        prevByte = b
    }
}
