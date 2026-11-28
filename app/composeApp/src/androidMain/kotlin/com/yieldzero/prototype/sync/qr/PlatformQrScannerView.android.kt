package com.yieldzero.prototype.sync.qr

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "PlatformQrScanner"

@Composable
actual fun PlatformQrScannerView(
    onCodeScanned: (String) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
        if (!granted) {
            mainHandler.post { onError("Camera permission denied") }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF000000)),
        contentAlignment = Alignment.Center
    ) {
        when {
            hasPermission -> {
                AndroidCamera2ScannerView(
                    onCodeScanned = { scanned -> mainHandler.post { onCodeScanned(scanned) } },
                    onError = { err -> mainHandler.post { onError(err) } },
                    onCancel = { mainHandler.post { onCancel() } }
                )
            }
            permissionDenied -> {
                PermissionDeniedRecoveryUi(
                    onRetry = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onCancel = onCancel
                )
            }
            else -> {
                // Initial awaiting permission state
                Text(
                    text = "Requesting camera permission...",
                    color = Color(0xFFCCCCCC),
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun PermissionDeniedRecoveryUi(
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = YieldZeroIconVectors.VideocamOff,
            contentDescription = "Camera disabled",
            tint = Color(0xFFF87171),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Camera Permission Required",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "To scan a peer's pairing QR code, YieldZero needs camera access. You can grant access or enter the code manually.",
            color = Color(0xFFAAAAAA),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(0xFF1E1E1E), shape = RoundedCornerShape(24.dp))
            ) {
                Icon(
                    imageVector = YieldZeroIconVectors.FilledClose,
                    contentDescription = "Cancel",
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onRetry,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(0xFF4F83F5), shape = RoundedCornerShape(24.dp))
            ) {
                Icon(
                    imageVector = YieldZeroIconVectors.Refresh,
                    contentDescription = "Retry",
                    tint = Color.White
                )
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun AndroidCamera2ScannerView(
    onCodeScanned: (String) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit
) {
    val hasScanned = remember { AtomicBoolean(false) }

    // HandlerThread for camera background processing
    val cameraThread = remember {
        HandlerThread("Camera2Background").apply { start() }
    }
    val cameraHandler = remember { Handler(cameraThread.looper) }

    var cameraDevice by remember { mutableStateOf<CameraDevice?>(null) }
    var captureSession by remember { mutableStateOf<CameraCaptureSession?>(null) }
    var imageReader by remember { mutableStateOf<ImageReader?>(null) }
    var previewSize by remember { mutableStateOf<Size?>(null) }

    fun cleanup() {
        try {
            captureSession?.close()
            captureSession = null
        } catch (e: Exception) {
            Log.w(TAG, "Error closing capture session", e)
        }
        try {
            cameraDevice?.close()
            cameraDevice = null
        } catch (e: Exception) {
            Log.w(TAG, "Error closing camera device", e)
        }
        try {
            imageReader?.close()
            imageReader = null
        } catch (e: Exception) {
            Log.w(TAG, "Error closing image reader", e)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cleanup()
            cameraThread.quitSafely()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                            openCamera(
                                context = ctx,
                                textureView = this@apply,
                                surfaceTexture = surface,
                                viewWidth = width,
                                viewHeight = height,
                                cameraHandler = cameraHandler,
                                onSessionCreated = { dev, session, reader, pSize ->
                                    cameraDevice = dev
                                    captureSession = session
                                    imageReader = reader
                                    previewSize = pSize
                                    configureTransform(this@apply, width, height, pSize, ctx)
                                },
                                onQrFound = { scannedText ->
                                    if (hasScanned.compareAndSet(false, true)) {
                                        cleanup()
                                        onCodeScanned(scannedText)
                                    }
                                },
                                onError = onError
                            )
                        }

                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                            previewSize?.let { pSize ->
                                configureTransform(this@apply, width, height, pSize, ctx)
                            }
                        }

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            cleanup()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                    }
                }
            }
        )

        // Viewfinder reticle overlay (scannable target area)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .aspectRatio(1f)
                    .border(2.dp, Color(0xFF4F83F5), RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
            )
        }

        // Cancel button in top corner
        IconButton(
            onClick = {
                cleanup()
                onCancel()
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(48.dp)
                .background(Color(0x88000000), shape = RoundedCornerShape(24.dp))
        ) {
            Icon(
                imageVector = YieldZeroIconVectors.FilledClose,
                contentDescription = "Cancel scanner",
                tint = Color.White
            )
        }
    }
}

/**
 * Applies rotation and aspect-ratio transform to TextureView to avoid preview stretching or wrong orientation.
 */
private fun configureTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    previewSize: Size,
    context: Context
) {
    if (viewWidth == 0 || viewHeight == 0) return
    val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    @Suppress("DEPRECATION")
    val rotation = windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0

    val matrix = Matrix()
    val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
    val bufferRect = RectF(0f, 0f, previewSize.height.toFloat(), previewSize.width.toFloat())
    val centerX = viewRect.centerX()
    val centerY = viewRect.centerY()

    if (Surface.ROTATION_90 == rotation || Surface.ROTATION_270 == rotation) {
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = Math.max(
            viewHeight.toFloat() / previewSize.height,
            viewWidth.toFloat() / previewSize.width
        )
        matrix.postScale(scale, scale, centerX, centerY)
        matrix.postRotate((90 * (rotation - 2)).toFloat(), centerX, centerY)
    } else if (Surface.ROTATION_180 == rotation) {
        matrix.postRotate(180f, centerX, centerY)
    }
    textureView.setTransform(matrix)
}

@SuppressLint("MissingPermission")
private fun openCamera(
    context: Context,
    textureView: TextureView,
    surfaceTexture: SurfaceTexture,
    viewWidth: Int,
    viewHeight: Int,
    cameraHandler: Handler,
    onSessionCreated: (CameraDevice, CameraCaptureSession, ImageReader, Size) -> Unit,
    onQrFound: (String) -> Unit,
    onError: (String) -> Unit
) {
    val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    if (cameraManager == null) {
        onError("CameraManager not available")
        return
    }

    val cameraId = try {
        cameraManager.cameraIdList.firstOrNull { id ->
            val characteristics = cameraManager.getCameraCharacteristics(id)
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
            facing == CameraCharacteristics.LENS_FACING_BACK
        } ?: cameraManager.cameraIdList.firstOrNull()
    } catch (e: Exception) {
        onError("Failed to query camera devices: ${e.message}")
        return
    }

    if (cameraId == null) {
        onError("No camera device found")
        return
    }

    val characteristics = cameraManager.getCameraCharacteristics(cameraId)
    val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
    val previewSize = map?.getOutputSizes(SurfaceTexture::class.java)?.firstOrNull() ?: Size(1280, 720)
    surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)

    // ImageReader for YUV_420_888 frame decoding
    val readerSize = map?.getOutputSizes(ImageFormat.YUV_420_888)
        ?.filter { it.width <= 1280 && it.height <= 720 }
        ?.maxByOrNull { it.width * it.height }
        ?: Size(640, 480)

    val imageReader = ImageReader.newInstance(
        readerSize.width,
        readerSize.height,
        ImageFormat.YUV_420_888,
        2
    )

    val qrReader = QRCodeReader()
    val decodeBuffers = YuvDecodeBuffers()

    imageReader.setOnImageAvailableListener({ reader ->
        val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
        try {
            decodeYuvImage(image, qrReader, decodeBuffers, onQrFound)
        } catch (e: Exception) {
            // Ignore frame decode exceptions; normal when QR not present in frame
        } finally {
            image.close()
        }
    }, cameraHandler)

    try {
        cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                val previewSurface = Surface(surfaceTexture)
                val readerSurface = imageReader.surface

                val captureRequestBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(previewSurface)
                    addTarget(readerSurface)
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                }

                camera.createCaptureSession(
                    listOf(previewSurface, readerSurface),
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            try {
                                session.setRepeatingRequest(captureRequestBuilder.build(), null, cameraHandler)
                                onSessionCreated(camera, session, imageReader, previewSize)
                            } catch (e: Exception) {
                                onError("Failed to start preview: ${e.message}")
                            }
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            onError("Camera configuration failed")
                        }
                    },
                    cameraHandler
                )
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                onError("Camera device error: $error")
            }
        }, cameraHandler)
    } catch (e: Exception) {
        onError("Failed to open camera: ${e.message}")
    }
}

private class YuvDecodeBuffers {
    var packedY: ByteArray = ByteArray(0)
    var row: ByteArray = ByteArray(0)
}

private val QR_DECODE_HINTS = mapOf(
    DecodeHintType.TRY_HARDER to true,
    DecodeHintType.CHARACTER_SET to "UTF-8"
)

/**
 * Extracts luminance data row-by-row into a reusable tightly packed array to avoid buffer-overread
 * crashes and per-frame GC allocations while decoding with ZXing.
 */
private fun decodeYuvImage(
    image: Image,
    qrReader: QRCodeReader,
    buffers: YuvDecodeBuffers,
    onQrFound: (String) -> Unit
) {
    val planes = image.planes
    val yPlane = planes[0]
    val yBuffer = yPlane.buffer
    val rowStride = yPlane.rowStride
    val width = image.width
    val height = image.height

    val requiredYSize = width * height
    if (buffers.packedY.size < requiredYSize) {
        buffers.packedY = ByteArray(requiredYSize)
    }
    if (buffers.row.size < rowStride) {
        buffers.row = ByteArray(rowStride)
    }
    val tightlyPackedY = buffers.packedY
    val rowBuffer = buffers.row

    yBuffer.rewind()
    for (row in 0 until height) {
        val remainingInPlane = yBuffer.remaining()
        if (remainingInPlane <= 0) break
        val bytesToRead = Math.min(rowStride, remainingInPlane)
        yBuffer.get(rowBuffer, 0, bytesToRead)
        val copyCount = Math.min(width, bytesToRead)
        System.arraycopy(rowBuffer, 0, tightlyPackedY, row * width, copyCount)
    }

    val source = PlanarYUVLuminanceSource(
        tightlyPackedY,
        width,
        height,
        0,
        0,
        width,
        height,
        false
    )

    val bitmap = BinaryBitmap(HybridBinarizer(source))
    try {
        val result = qrReader.decode(bitmap, QR_DECODE_HINTS)
        if (result != null && !result.text.isNullOrBlank()) {
            onQrFound(result.text)
        }
    } catch (e: Exception) {
        // QR not in current frame
    }
}
