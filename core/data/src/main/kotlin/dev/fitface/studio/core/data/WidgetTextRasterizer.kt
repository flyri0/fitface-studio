package dev.fitface.studio.core.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import dev.fitface.studio.core.format.WidgetText
import dev.fitface.studio.core.model.FirmwareFont
import dev.fitface.studio.core.model.PreviewFrame

/** Font size, colour and strings are from the package; Android substitutes the ROM glyphs. */
internal object WidgetTextRasterizer {
    fun render(text: WidgetText, width: Int, height: Int): PreviewFrame {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            // Left transparent at every angle: the rotated Comp canvas is RGB565 + alpha,
            // cleared to opacity 0 before each draw, so only the glyphs cover the face.
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text.color
                textSize = text.font.pixelSize.toFloat()
                letterSpacing = text.letterSpacing / textSize
                typeface = when (text.font.family) {
                    2 -> Typeface.create("sans-serif", Typeface.BOLD)
                    3 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    15 -> Typeface.MONOSPACE
                    else -> Typeface.create("sans-serif", Typeface.NORMAL)
                }
            }
            val canvas = Canvas(bitmap)
            var baseline = -paint.fontMetrics.ascent
            val segmented = text.font.family == FirmwareFont.LED_DIGITAL.selector &&
                text.font.pixelSize in FirmwareFont.LED_DIGITAL.sizes
            // Shape whole runs, preserving kerning and joined scripts. Android spacing is
            // measured in em; the firmware's signed spacing above is measured in pixels.
            for (line in text.text.split('\n')) {
                val lineWidth = paint.measureText(line)
                val left = when (text.alignment) {
                    1 -> (width - lineWidth) / 2f
                    2 -> width - lineWidth
                    else -> 0f
                }
                if (segmented) drawSegmentedLine(canvas, line, left, baseline, paint)
                else canvas.drawText(line, left, baseline, paint)
                baseline += paint.fontSpacing
            }
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            return PreviewFrame(width, height, pixels)
        } finally {
            bitmap.recycle()
        }
    }

    // Draw a seven-segment approximation without copying or embedding any firmware artwork.
    // Non-digits use the preview's monospace fallback. The watch decides actual glyph coverage.
    private fun drawSegmentedLine(canvas: Canvas, line: String, left: Float, baseline: Float, paint: Paint) {
        val digitWidth = paint.measureText("0")
        val digitHeight = paint.textSize * 0.74f
        val top = baseline - digitHeight
        val thickness = digitHeight * 0.11f
        val bevel = thickness / 3f
        val gap = thickness / 3f
        canvas.drawText(line.map { if (it in '0'..'9') ' ' else it }.joinToString(""), left, baseline, paint)
        line.forEachIndexed { index, character ->
            if (character !in '0'..'9') return@forEachIndexed
            val x = left + paint.measureText(line, 0, index) + digitWidth * 0.08f
            val right = x + digitWidth * 0.84f
            val middle = top + (digitHeight - thickness) / 2f
            val bottom = baseline - thickness
            val segments = digitSegments[character - '0']
            fun segment(bit: Int, x1: Float, y1: Float, x2: Float, y2: Float) {
                if (segments and (1 shl bit) != 0) canvas.drawRoundRect(x1, y1, x2, y2, bevel, bevel, paint)
            }
            segment(0, x + thickness, top, right - thickness, top + thickness)
            segment(1, right - thickness, top + thickness + gap, right, middle - gap)
            segment(2, right - thickness, middle + thickness + gap, right, bottom - gap)
            segment(3, x + thickness, bottom, right - thickness, baseline)
            segment(4, x, middle + thickness + gap, x + thickness, bottom - gap)
            segment(5, x, top + thickness + gap, x + thickness, middle - gap)
            segment(6, x + thickness, middle, right - thickness, middle + thickness)
        }
    }

    private val digitSegments = intArrayOf(0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F)
}
