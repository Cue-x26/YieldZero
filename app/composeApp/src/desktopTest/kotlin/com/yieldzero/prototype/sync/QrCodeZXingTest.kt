package com.yieldzero.prototype.sync

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.awt.Color
import java.awt.image.BufferedImage
import java.util.EnumMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Early ZXing QR encoding & decoding test.
 * Verifies that QR codes generated with ZXing can be rendered into images and decoded back
 * deterministically on desktop JVM.
 */
class QrCodeZXingTest {

    @Test
    fun testQrEncodingAndDecoding() {
        val payload = "yieldzero://pair?v=1&dev=YZ-DESKTOP-01&code=YZ-7B9A-4M2K-9X&tok=a1b2c3d4e5f6"

        val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
            put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
            put(EncodeHintType.MARGIN, 2)
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
        }

        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(payload, BarcodeFormat.QR_CODE, 256, 256, hints)

        val width = bitMatrix.width
        val height = bitMatrix.height
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val rgbArray = IntArray(width * height)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val isBlack = bitMatrix.get(x, y)
                val rgb = if (isBlack) Color.BLACK.rgb else Color.WHITE.rgb
                image.setRGB(x, y, rgb)
                rgbArray[y * width + x] = rgb
            }
        }

        // Decode from RGB array
        val source = RGBLuminanceSource(width, height, rgbArray)
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))

        val decodeHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }

        val reader = QRCodeReader()
        val result = reader.decode(binaryBitmap, decodeHints)

        assertEquals(payload, result.text, "Decoded QR code text must match original payload")
    }
}
