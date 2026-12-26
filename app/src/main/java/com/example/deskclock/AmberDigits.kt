package com.example.deskclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** Seven bevelled amber segments, on a 100 by 180 grid per character. */
internal class AmberDigits {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        textAlign = Paint.Align.CENTER
    }
    private val light = LinearGradient(0f, 0f, 0f, 180f,
        intArrayOf(0xffff983d.toInt(), 0xffffd07a.toInt(), 0xffffae46.toInt(),
            0xfff37929.toInt()), null, Shader.TileMode.CLAMP)

    private class Lamps(half: Float) {
        val all = Path()
        val numerals: Array<Path>

        init {
            fun bar(x: Float, y: Float, vertical: Boolean = false) = Path().apply {
                fun point(u: Float, v: Float, first: Boolean = false) {
                    val px = x + if (vertical) -v else u
                    val py = y + if (vertical) u else v
                    if (first) moveTo(px, py) else lineTo(px, py)
                }
                val shoulder = 37f - half
                point(-37f, 0f, true)
                point(-shoulder, -half)
                point(shoulder, -half)
                point(37f, 0f)
                point(shoulder, half)
                point(-shoulder, half)
                close()
            }
            val parts = arrayOf(bar(50f, 10f), bar(90f, 50f, true), bar(90f, 130f, true),
                bar(50f, 170f), bar(10f, 130f, true), bar(10f, 50f, true), bar(50f, 90f))
            for (part in parts) all.addPath(part)
            // Bits go clockwise from the top bar, then the central crossbar.
            val masks = intArrayOf(0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f)
            numerals = Array(10) { number ->
                Path().apply {
                    for (i in parts.indices) if ((masks[number] and (1 shl i)) != 0) addPath(parts[i])
                }
            }
        }
    }

    private val normal = Lamps(7f)
    private val fine by lazy { Lamps(4f) }

    private fun group(canvas: Canvas, value: String, x: Float, y: Float, size: Float, protect: Boolean) {
        val lamps = if (protect) fine else normal
        canvas.save()
        canvas.translate(x + 4f * size, y)
        canvas.scale(size, size)
        canvas.skew(-.045f, 0f)
        for (i in value.indices) {
            val numeral = lamps.numerals[value[i].digitToIntOrNull() ?: 0]
            if (!protect) {
                ink.color = 0xff21130c.toInt()
                canvas.drawPath(lamps.all, ink)
                ink.style = Paint.Style.STROKE
                ink.strokeWidth = 5.5f
                ink.color = 0x24ff7618
                canvas.drawPath(numeral, ink)
                ink.strokeWidth = 1.4f
                ink.color = 0xffed641d.toInt()
                canvas.drawPath(numeral, ink)
                ink.style = Paint.Style.FILL
            }
            ink.shader = light
            ink.alpha = 255
            canvas.drawPath(numeral, ink)
            ink.shader = null
            canvas.translate(118f, 0f)
        }
        canvas.restore()
    }

    private fun label(canvas: Canvas, period: String, cx: Float, cy: Float, maxWidth: Float) {
        ink.textSize = 22f
        ink.textSize *= minOf(1f, maxWidth / ink.measureText(period))
        ink.color = 0xffffb760.toInt()
        canvas.drawText(period, cx, cy - (ink.ascent() + ink.descent()) * .5f, ink)
    }

    fun draw(canvas: Canvas, width: Float, height: Float, hours: String, minutes: String,
             seconds: String, period: String, portrait: Boolean, protectedMode: Boolean) {
        val hasSeconds = seconds.isNotEmpty()
        val hasPeriod = period.isNotEmpty()
        val hourWidth = if (hours.length == 1) 100f else 218f
        val mainWidth = if (portrait) 218f else hourWidth + 56 + 218
        val extraWidth = if (!portrait && (hasSeconds || hasPeriod)) 109f else 0f
        val extraHeight = if (!portrait) 0f else if (hasSeconds) 88f else if (hasPeriod) 45f else 0f
        val w = mainWidth + extraWidth
        val h = if (portrait) 388 + extraHeight else 180f
        val scale = minOf(width / (w + 21), height / (h + 16))
        canvas.save()
        canvas.translate((width - w * scale) * .5f, (height - h * scale) * .5f)
        canvas.scale(scale, scale)
        group(canvas, hours, if (portrait) (218f - hourWidth) * .5f else 0f, 0f, 1f, protectedMode)
        if (portrait) {
            group(canvas, minutes, 0f, 208f, 1f, protectedMode)
        } else {
            ink.color = 0xffffad48.toInt()
            val dot = if (protectedMode) 4.5f else 7.5f
            canvas.drawCircle(hourWidth + 30f, 52f, dot, ink)
            canvas.drawCircle(hourWidth + 26f, 128f, dot, ink)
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
                    ink.color = if (i * 5 <= second) 0xffe78131.toInt() else 0xff452612.toInt()
                    val x = cx - 38f + i * 6.5f
                    canvas.drawRect(x, cy + 42f, x + 3.5f, cy + 47f, ink)
                }
            }
        }
        if (hasPeriod) {
            val x = if (portrait && hasSeconds) 31f else cx
            val y = if (portrait) h - 27f else if (hasSeconds) 44f else 90f
            label(canvas, period, x, y, if (portrait && hasSeconds) 56f else 84f)
        }
        canvas.restore()
    }
}
