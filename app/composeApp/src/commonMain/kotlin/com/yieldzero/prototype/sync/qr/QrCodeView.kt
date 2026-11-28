package com.yieldzero.prototype.sync.qr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.min

private val FrameBackground = Color(0xFF121212)
private val FrameBorder = Color(0xFF4F83F5).copy(alpha = 0.35f)
private val QuietZoneBackground = Color(0xFFF5F5F5)
private val ModuleDarkColor = Color(0xFF000000)

/**
 * Crisp scannable QR code renderer using AMOLED dark card frame (#121212, #4F83F5 subtle border)
 * around a high-contrast #F5F5F5 quiet-zone container with pure #000000 modules so phone cameras
 * and webcams scan reliably.
 */
@Composable
fun QrCodeView(
    payload: String,
    modifier: Modifier = Modifier
) {
    val matrix = remember(payload) {
        if (payload.isBlank()) null else runCatching { QrCodeGenerator.generateMatrix(payload) }.getOrNull()
    }

    Box(
        modifier = modifier
            .background(FrameBackground, shape = RoundedCornerShape(12.dp))
            .border(width = 1.dp, color = FrameBorder, shape = RoundedCornerShape(12.dp))
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(QuietZoneBackground)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (matrix != null && matrix.isNotEmpty()) {
                val rowCount = matrix.size
                val colCount = matrix[0].size

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val side = min(size.width, size.height)
                    val moduleSize = floor(side / colCount)
                    val qrWidth = moduleSize * colCount
                    val qrHeight = moduleSize * rowCount
                    val startX = (size.width - qrWidth) / 2f
                    val startY = (size.height - qrHeight) / 2f

                    for (y in 0 until rowCount) {
                        for (x in 0 until colCount) {
                            if (matrix[y][x]) {
                                drawRect(
                                    color = ModuleDarkColor,
                                    topLeft = Offset(startX + x * moduleSize, startY + y * moduleSize),
                                    size = Size(moduleSize, moduleSize)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
