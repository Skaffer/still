package com.still.theme.core.codec

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QrCodeRenderer {

    fun renderCard(
        packName: String,
        seedCode: String,
        accentHex: Long = 0x161614,
        cardWidth: Int = 720,
        cardHeight: Int = 920,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(cardWidth, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Minimal matte paper background
        canvas.drawColor(Color.parseColor("#F7F6F3"))

        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCD9D2")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(28f, 28f, cardWidth - 28f, cardHeight - 28f), 28f, 28f, framePaint)

        // Header
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#73706A")
            textSize = 24f
            letterSpacing = 0.22f
            typeface = Typeface.MONOSPACE
        }
        canvas.drawText("DAWNWARD / THEME PACK", 64f, 96f, labelPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#161614")
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(packName, 64f, 158f, titlePaint)

        // QR Matrix
        val qrSize = 540
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        )
        val matrix = QRCodeWriter().encode(seedCode, BarcodeFormat.QR_CODE, qrSize, qrSize, hints)
        val qrBitmap = Bitmap.createBitmap(qrSize, qrSize, Bitmap.Config.ARGB_8888)
        val darkColor = (0xFF000000L or (accentHex and 0xFFFFFFL)).toInt()
        val lightColor = Color.parseColor("#F7F6F3")
        val pixels = IntArray(qrSize * qrSize)
        for (y in 0 until qrSize) {
            val rowOffset = y * qrSize
            for (x in 0 until qrSize) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) darkColor else lightColor
            }
        }
        qrBitmap.setPixels(pixels, 0, qrSize, 0, 0, qrSize, qrSize)
        canvas.drawBitmap(qrBitmap, (cardWidth - qrSize) / 2f, 200f, null)

        // Footer seed snippet
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4F4D48")
            textSize = 21f
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
        val preview = if (seedCode.length > 36) "${seedCode.take(18)}…${seedCode.takeLast(14)}" else seedCode
        canvas.drawText(preview, cardWidth / 2f, 810f, footPaint)

        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A867F")
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Scan or paste code in Dawnward to import", cardWidth / 2f, 854f, hintPaint)

        return bitmap
    }

    fun decodeFromBitmap(bitmap: Bitmap): Result<String> = runCatching {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        QRCodeReader().decode(binaryBitmap, hints).text
    }
}
