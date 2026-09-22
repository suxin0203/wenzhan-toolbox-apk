package com.wenzhan.toolbox.core.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * 二维码转换核心（生成 + 解析），基于 ZXing core（纯 Java，可单测）。
 * UI 层负责 BitMatrix ↔ Bitmap 的渲染。
 */
object QrTool {

    /** 文本 → 二维码矩阵（内容过长会抛 IllegalArgumentException）。 */
    fun encodeMatrix(text: String, size: Int): com.google.zxing.common.BitMatrix {
        require(text.isNotEmpty()) { "内容不能为空" }
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
        )
        return QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    }

    /** 从 Bitmap 像素解析二维码文本，识别失败返回 null。 */
    fun decodeBitmap(bmp: android.graphics.Bitmap): String? = try {
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val source = RGBLuminanceSource(bmp.width, bmp.height, pixels)
        MultiFormatReader().decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (t: Throwable) {
        null
    }
}
