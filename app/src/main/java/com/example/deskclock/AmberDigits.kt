package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withTranslation

/** Rounded light tubes, split at the corners and at the waist on a 100 × 180 grid. */
internal class AmberDigits {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        textAlign = Paint.Align.CENTER
    }
    private val tube = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val unlit = Path()
    private val numerals: Array<Path>

    init {
        val top = Path().apply {
            arcTo(10f, 10f, 58f, 58f, 245f, 25f, true)
            lineTo(66f, 10f)
            arcTo(42f, 10f, 90f, 58f, 270f, 25f, false)
        }
        val right = Path().apply {
            arcTo(42f, 10f, 90f, 58f, -25f, 25f, true)
            lineTo(90f, 81f)
        }
        fun Path.reflect(x: Float, y: Float) = Path(this).apply {
            transform(Matrix().apply { setScale(x, y, 50f, 90f) })
        }
        val segments = arrayOf(top, right, right.reflect(1f, -1f), top.reflect(1f, -1f),
            right.reflect(-1f, -1f), right.reflect(-1f, 1f),
            Path().apply { moveTo(21f, 90f); lineTo(79f, 90f) })
        for (segment in segments) unlit.addPath(segment)
        // Bits go clockwise from the top tube, then the central crossbar.
        val masks = intArrayOf(0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f)
        numerals = Array(10) { number ->
            Path().apply {
                for (i in segments.indices) if ((masks[number] and (1 shl i)) != 0) addPath(segments[i])
            }
        }
    }

    private fun group(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
                      protect: Boolean, trimLeading: Boolean = false) {
        val small = size < 1f
        tube.strokeWidth = if (protect) 7.25f else if (small) 12f else 11f
        canvas.withTranslation(x, y) {
            canvas.scale(size, size)
            for (i in value.indices) {
                val number = value[i].digitToIntOrNull() ?: 0
                if (!protect && !small && !(trimLeading && i == 0)) {
                    tube.color = 0xff130f09.toInt()
                    canvas.drawPath(unlit, tube)
                }
                tube.color = if (small) 0xffce9e66.toInt() else 0xfff5ba72.toInt()
                canvas.drawPath(numerals[number], tube)
                canvas.translate(118f, 0f)
            }
        }
    }

    private fun label(canvas: Canvas, period: String, cx: Float, cy: Float, maxWidth: Float) {
        ink.textSize = 22f
        ink.textSize *= minOf(1f, maxWidth / ink.measureText(period))
        ink.color = 0xffd9aa70.toInt()
        canvas.drawText(period, cx, cy - (ink.ascent() + ink.descent()) * .5f, ink)
    }

    fun draw(canvas: Canvas, width: Float, height: Float, hours: String, minutes: String,
             seconds: String, period: String, portrait: Boolean, protectedMode: Boolean) {
        val hasSeconds = seconds.isNotEmpty()
        val hasPeriod = period.isNotEmpty()
        // The two tubes of a leading 1 occupy only the right edge of its cell.
        val trim = if (hours.firstOrNull()?.digitToIntOrNull() == 1) 80f else 0f
        val hourWidth = (if (hours.length == 1) 100f else 218f) - trim
        val mainWidth = if (portrait) 218f else hourWidth + 56 + 218
        val extraWidth = if (!portrait && (hasSeconds || hasPeriod)) 109f else 0f
        val extraHeight = if (!portrait) 0f else if (hasSeconds) 88f else if (hasPeriod) 45f else 0f
        val w = mainWidth + extraWidth
        val h = if (portrait) 388 + extraHeight else 180f
        // Keep figure height stable as the hour changes.
        val scale = minOf(width / (w + 21 + if (portrait) 0f else trim), height / (h + 16))
        canvas.withTranslation((width - w * scale) * .5f, (height - h * scale) * .5f) {
            canvas.scale(scale, scale)
            val hourX = if (portrait) (218f - hourWidth) * .5f else 0f
            group(canvas, hours, hourX - trim, 0f, 1f, protectedMode, trimLeading = trim > 0f)
            if (portrait) {
                group(canvas, minutes, 0f, 208f, 1f, protectedMode)
            } else {
                ink.color = 0xffebaf66.toInt()
                val dot = if (protectedMode) 3.5f else 5.75f
                canvas.drawCircle(hourWidth + 28f, 52f, dot, ink)
                canvas.drawCircle(hourWidth + 28f, 128f, dot, ink)
                group(canvas, minutes, hourWidth + 56f, 0f, 1f, protectedMode)
            }
            val cx = if (portrait) 109f else w - 42f
            if (hasSeconds) {
                val cy = if (portrait) 441f else if (hasPeriod) 105f else 86f
                group(canvas, seconds, cx - 39.24f, cy - 32.4f, .36f, false)
                if (!portrait) {
                    // One index per five seconds, updated on the existing clock tick.
                    val second = seconds.toIntOrNull() ?: 0
                    for (i in 0..11) {
                        ink.color = if (i * 5 <= second) 0xffce9e66.toInt() else 0xff382f22.toInt()
                        val x = cx - 33f + i * 6f
                        canvas.drawCircle(x, cy + 42f, 1.1f, ink)
                    }
                }
            }
            if (hasPeriod) {
                val x = if (portrait && hasSeconds) 31f else cx
                val y = if (portrait) h - 27f else if (hasSeconds) 44f else 90f
                label(canvas, period, x, y, if (portrait && hasSeconds) 56f else 84f)
            }
        }
    }
}
