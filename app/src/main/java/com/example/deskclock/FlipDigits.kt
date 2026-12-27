package com.example.deskclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.withTranslation

/** Two matte leaves, set in tabular figures. The seconds share the minute baseline in landscape. */
internal class FlipDigits {
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = halves(0xff262729.toInt(), 0xff1e1f21.toInt())
    }
    private val darkPanel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff101011.toInt() }
    private val seam = Paint(Paint.ANTI_ALIAS_FLAG)
    private val time = Figures("sans-serif-medium", 146f, 222f).apply {
        paint.shader = halves(0xfff7f6f2.toInt(), 0xffe9e8e4.toInt())
    }
    private val lightTime = Figures("sans-serif-light", 146f, 222f).apply {
        paint.color = 0xffdeddd9.toInt()
    }
    private val secondsType = Figures("sans-serif", 36f, 56f).apply {
        paint.color = 0xffd6c4a5.toInt()
    }
    private val dayPeriod = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 15f
        color = 0xffc9c2b5.toInt()
    }

    // Measure once against round figures so a change like 11 → 12 never moves the baseline.
    private class Figures(family: String, height: Float, width: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create(family, Typeface.NORMAL)
            fontFeatureSettings = "'tnum'"
            textSize = 200f
            textAlign = Paint.Align.CENTER
        }
        val baseline: Float

        init {
            val bounds = Rect()
            paint.getTextBounds("00", 0, 2, bounds)
            paint.textSize *= height / bounds.height().coerceAtLeast(1)
            paint.textScaleX = width / paint.measureText("00").coerceAtLeast(1f)
            paint.getTextBounds("00", 0, 2, bounds)
            baseline = -bounds.exactCenterY()
        }
    }

    private fun halves(top: Int, bottom: Int) = LinearGradient(
        0f, HEIGHT / 2 - 1f, 0f, HEIGHT / 2 + 1f, top, bottom, Shader.TileMode.CLAMP
    )

    fun draw(canvas: Canvas, width: Float, height: Float, hours: String, minutes: String,
             seconds: String, period: String, portrait: Boolean, protectedMode: Boolean) {
        if (width <= 0f || height <= 0f) return
        val showSeconds = seconds.isNotEmpty() && !protectedMode
        val w = if (portrait) WIDTH else WIDTH * 2 + GAP + if (showSeconds) 72f else 0f
        val h = if (!portrait) HEIGHT else HEIGHT * 2 + GAP + if (showSeconds) 54f else 0f
        val scale = minOf(width / (w + 8f), height / (h + 20f))
        val digits = if (protectedMode) lightTime else time
        val surface = if (protectedMode) darkPanel else panel
        // Preserve a visible split in settings thumbnails.
        val split = (.5f / scale).coerceIn(.9f, 3f)
        canvas.withTranslation((width - w * scale) / 2, (height - h * scale) / 2) {
            canvas.scale(scale, scale)
            leaf(canvas, hours, digits, surface, split)
            if (period.isNotEmpty()) {
                dayPeriod.textScaleX = 1f
                dayPeriod.textScaleX = minOf(1f, 34f / dayPeriod.measureText(period))
                canvas.drawText(period, 12f, 23f, dayPeriod)
            }
            if (portrait) canvas.translate(0f, HEIGHT + GAP) else canvas.translate(WIDTH + GAP, 0f)
            leaf(canvas, minutes, digits, surface, split)
            if (showSeconds) {
                val x = if (portrait) WIDTH / 2 else WIDTH + 44f
                val y = if (portrait) HEIGHT + 36f + secondsType.baseline else HEIGHT / 2 + digits.baseline
                canvas.drawText(seconds, x, y, secondsType.paint)
            }
        }
    }

    private fun leaf(canvas: Canvas, value: String, digits: Figures, surface: Paint, split: Float) {
        canvas.drawRoundRect(0f, 0f, WIDTH, HEIGHT, 9f, 9f, surface)
        canvas.drawText(value, WIDTH / 2, HEIGHT / 2 + digits.baseline, digits.paint)
        canvas.drawRect(0f, HEIGHT / 2 - split, WIDTH, HEIGHT / 2 + split, seam)
    }

    private companion object {
        const val WIDTH = 258f
        const val HEIGHT = 184f
        const val GAP = 12f
    }
}
