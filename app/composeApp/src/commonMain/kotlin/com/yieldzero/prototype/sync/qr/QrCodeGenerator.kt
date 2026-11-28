package com.yieldzero.prototype.sync.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Encodes string payloads (e.g. pairing JSON) into a 2D Boolean matrix using ZXing.
 */
object QrCodeGenerator {

    /**
     * Generates a square Boolean matrix representing the QR code for [payload].
     * Returns true for dark modules (black) and false for light modules (white/quiet zone).
     *
     * @param payload String data to encode
     * @param errorCorrection ZXing ErrorCorrectionLevel (defaults to M ~ 15% recovery)
     * @param margin Quiet zone margin in modules (defaults to 1 for compact display within styled frame)
     */
    fun generateMatrix(
        payload: String,
        errorCorrection: ErrorCorrectionLevel = ErrorCorrectionLevel.M,
        margin: Int = 1
    ): Array<BooleanArray> {
        require(payload.isNotBlank()) { "QR code payload must not be blank" }

        val hints = mapOf<EncodeHintType, Any>(
            EncodeHintType.ERROR_CORRECTION to errorCorrection,
            EncodeHintType.MARGIN to margin,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )

        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
        val width = bitMatrix.width
        val height = bitMatrix.height

        val matrix = Array(height) { y ->
            BooleanArray(width) { x ->
                bitMatrix.get(x, y)
            }
        }
        return matrix
    }
}
