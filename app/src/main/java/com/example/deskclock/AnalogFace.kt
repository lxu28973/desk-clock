package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** A 320-unit dial, scaled about its centre. The activity supplies the only clock tick. */
class AnalogFace @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
    }
    private val gold = context.getColor(R.color.accent)
    private val ivory = context.getColor(R.color.time)
    private val face = RadialGradient(0f, 0f, 155f,
        intArrayOf(0xff0c0b0a.toInt(), 0xff181613.toInt(), 0xff0f0e0c.toInt(), 0xff040302.toInt()),
        floatArrayOf(0.50f, 0.58f, 0.80f, 0.98f), Shader.TileMode.CLAMP)
    // The inner dial and polished rim catch the same light from the upper left.
    private val sunburst = SweepGradient(0f, 0f, intArrayOf(
        0xff0a0908.toInt(), 0xff16130f.toInt(), 0xff28231d.toInt(), 0xff14120f.toInt(),
        0xff0d0c0a.toInt(), 0xff090807.toInt(), 0xff13120f.toInt(), 0xff0a0908.toInt(),
        0xff11100e.toInt(), 0xff1d1915.toInt(), 0xff2c2721.toInt(), 0xff1b1814.toInt(),
        0xff100f0c.toInt(), 0xff0a0908.toInt(), 0xff171411.toInt(), 0xff0c0b09.toInt(),
        0xff0a0908.toInt()), null)
    private val bezel = SweepGradient(0f, 0f, intArrayOf(
        0xff543c24.toInt(), 0xffbe9255.toInt(), 0xffffe7af.toInt(), 0xff916737.toInt(),
        0xff483320.toInt(), 0xffa88253.toInt(), 0xff503921.toInt(), 0xff9d7849.toInt(),
        0xff694b2a.toInt(), 0xffce9d61.toInt(), 0xfffff1c8.toInt(), 0xffceab75.toInt(),
        0xff725430.toInt(), 0xff392a1e.toInt(), 0xffa37a48.toInt(), 0xff674825.toInt(),
        0xff543c24.toInt()), null)
    private val indices = RadialGradient(0f, 0f, 142f,
        intArrayOf(0xff835b33.toInt(), gold, 0xffe0b479.toInt(), 0xffffdfa0.toInt(), 0xff936236.toInt()),
        floatArrayOf(0.89f, 0.90f, 0.94f, 0.99f, 1f), Shader.TileMode.CLAMP)
    private val cap = RadialGradient(-2.3f, -2.8f, 10f,
        intArrayOf(0xfffff9dd.toInt(), gold, 0xff6d4929.toInt()), null, Shader.TileMode.CLAMP)
    private val numerals = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.clock_digits)
        textSize = 26.5f
        isSubpixelText = true
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = 0.3f
        color = 0xffe4d9c5.toInt()
    }
    private val cardinal = Paint(numerals).apply {
        textSize = 32f
        strokeWidth = 0.55f
        color = ivory
    }
    private val labels = Array(12) { if (it == 0) "12" else it.toString() }
    // The digital face uses tabular digits. Tighten the extra space beside the narrow ones.
    private val lettering = Array(12) { index ->
        when (index) {
            0 -> Paint(cardinal).apply { letterSpacing = -0.08f }
            11 -> Paint(numerals).apply { letterSpacing = -0.17f }
            3, 6, 9 -> cardinal
            else -> numerals
        }
    }
    private val positions = FloatArray(24)
    private val ticks = FloatArray(48 * 4)
    private val hours = HourMarks(8, 1.9f)
    private val quarters = HourMarks(3, 2.8f)

    init {
        val bounds = Rect()
        var pos = 0
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0)
            val x = sin(a).toFloat()
            val y = -cos(a).toFloat()
            if (i % 5 == 0) {
                val index = i / 5
                if (index != 0) {
                    val marks = if (index % 3 == 0) quarters else hours
                    marks.add(x, y)
                }
                val label = labels[index]
                val ink = lettering[index]
                ink.getTextBounds(label, 0, label.length, bounds)
                // Balance the half-spacing at the leading edge when aligning the visible digits.
                positions[index * 2] = x * 104f - bounds.exactCenterX() + ink.letterSpacing * ink.textSize * 0.5f
                positions[index * 2 + 1] = y * 104f - bounds.exactCenterY()
            } else {
                ticks[pos++] = x * 134f
                ticks[pos++] = y * 134f
                ticks[pos++] = x * 142f
                ticks[pos++] = y * 142f
            }
        }
    }

    // Batch the gold indices and their bevels. Rotating the canvas is only needed for hands.
    private class HourMarks(count: Int, val half: Float) {
        val bars = FloatArray(count * 4)
        val edges = FloatArray(count * 4)
        private var pos = 0

        fun add(x: Float, y: Float) {
            bars[pos] = x * 142f
            bars[pos + 1] = y * 142f
            bars[pos + 2] = x * 127f
            bars[pos + 3] = y * 127f
            // Move the highlight half a bevel towards the left edge of the rotated index.
            for (i in pos..pos + 2 step 2) {
                edges[i] = bars[i] + y * half * 0.5f
                edges[i + 1] = bars[i + 1] - x * half * 0.5f
            }
            pos += 4
        }
    }

    // Each hand has two separately lit facets and an edge visible over the numerals.
    private class Hand(length: Float, halfWidth: Float) {
        val light = LinearGradient(0f, -length, 0f, 0f,
            intArrayOf(0xffffdfa6.toInt(), 0xfffffbee.toInt(), 0xffe4c292.toInt(),
                0xfffff9e9.toInt(), 0xffd6ad70.toInt()), null, Shader.TileMode.CLAMP)
        val shade = LinearGradient(0f, -length, 0f, 0f,
            intArrayOf(0xffa8753a.toInt(), 0xffd6b079.toInt(), 0xff966735.toInt(),
                0xffd5ad73.toInt(), 0xff865c31.toInt()), null, Shader.TileMode.CLAMP)
        val outline = Path().apply {
            moveTo(0f, -length)
            lineTo(halfWidth, -13f)
            lineTo(0f, 6f)
            lineTo(-halfWidth, -13f)
            close()
        }
        val facet = Path().apply {
            moveTo(0f, -length)
            lineTo(halfWidth, -13f)
            lineTo(0f, 6f)
            close()
        }
    }

    private val stars by lazy { StarDial() }
    private val mint by lazy { BauhausDial() }
    private var style = ClockFace.ANALOG
    private var protectedMode = false

    internal fun configure(face: ClockFace, protect: Boolean) {
        if (style == face && protectedMode == protect) return
        style = face
        protectedMode = protect
        invalidate()
    }

    internal fun updateMoon(now: java.time.ZonedDateTime, latitude: Double) {
        if (style == ClockFace.STAR) {
            stars.update(now, latitude)
            invalidate()
        }
    }

    private val shortHand = Hand(80f, 7.5f)
    private val longHand = Hand(126f, 5f)
    private var minutes = -1
    private var seconds = -1

    fun show(hour: Int, minute: Int, second: Int, showSeconds: Boolean) {
        val newMinutes = hour % 12 * 60 + minute
        val newSeconds = if (showSeconds) second else -1
        if (minutes == newMinutes && seconds == newSeconds) return
        minutes = newMinutes
        seconds = newSeconds
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val scale = minOf(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom) / 320f
        if (scale <= 0f || minutes < 0) return
        canvas.save()
        canvas.translate((width + paddingLeft - paddingRight) / 2f, (height + paddingTop - paddingBottom) / 2f)
        canvas.scale(scale, scale)
        val compact = scale * 320f < 120f * resources.displayMetrics.density
        when (style) {
            ClockFace.STAR -> stars.draw(canvas, minutes, seconds, compact, protectedMode)
            ClockFace.MINT -> mint.draw(canvas, minutes, seconds, compact, protectedMode)
            else -> drawClassic(canvas, compact)
        }
        canvas.restore()
    }

    private fun drawClassic(canvas: Canvas, compact: Boolean) {
        drawDial(canvas, compact)
        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        drawHand(canvas, shortHand, elapsed * 0.5f)
        drawHand(canvas, longHand, (elapsed % 60f) * 6f)
        if (seconds >= 0) drawNeedle(canvas)
        brush.style = Paint.Style.FILL
        brush.color = 0xff21160c.toInt()
        canvas.drawCircle(0f, 0f, 9f, brush)
        brush.shader = bezel
        canvas.drawCircle(0f, 0f, 8.2f, brush)
        brush.shader = cap
        canvas.drawCircle(0f, 0f, 6.6f, brush)
        brush.shader = null
        brush.color = 0xff51361b.toInt()
        canvas.drawCircle(0f, 0f, 2.2f, brush)
    }

    private fun drawDial(canvas: Canvas, compact: Boolean) {
        brush.style = Paint.Style.FILL
        brush.shader = face
        canvas.drawCircle(0f, 0f, 155f, brush)
        if (!compact) {
            brush.shader = sunburst
            canvas.drawCircle(0f, 0f, 81f, brush)
        }
        brush.style = Paint.Style.STROKE
        brush.shader = bezel
        brush.strokeWidth = if (compact) 4f else 2.8f
        canvas.drawCircle(0f, 0f, 153.5f, brush)
        if (!compact) {
            brush.alpha = 150
            brush.strokeWidth = 0.85f
            canvas.drawCircle(0f, 0f, 149.5f, brush)
            brush.alpha = 65
            canvas.drawCircle(0f, 0f, 81.5f, brush)
        }
        brush.shader = null
        brush.color = 0xffa09482.toInt()
        if (!compact) {
            brush.strokeWidth = 1.4f
            canvas.drawLines(ticks, brush)
        }
        drawMarks(canvas, hours)
        drawMarks(canvas, quarters)
        brush.style = Paint.Style.FILL
        brush.alpha = 255
        brush.shader = indices
        canvas.drawRect(-4.5f, -142f, -1.3f, -126f, brush)
        canvas.drawRect(1.3f, -142f, 4.5f, -126f, brush)
        brush.shader = null
        for (i in labels.indices) {
            if (compact && i % 3 != 0) continue
            canvas.drawText(labels[i], positions[2 * i], positions[2 * i + 1], lettering[i])
        }
    }

    private fun drawMarks(canvas: Canvas, marks: HourMarks) {
        brush.strokeWidth = marks.half * 2f
        brush.alpha = 255
        brush.shader = indices
        canvas.drawLines(marks.bars, brush)
        brush.strokeWidth = marks.half
        brush.shader = null
        brush.color = 0x99fff5d5.toInt()
        canvas.drawLines(marks.edges, brush)
    }

    private fun drawHand(canvas: Canvas, hand: Hand, angle: Float) {
        canvas.save()
        canvas.rotate(angle)
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 3f
        brush.color = 0xff070604.toInt()
        canvas.drawPath(hand.outline, brush)
        brush.style = Paint.Style.FILL
        brush.shader = hand.light
        canvas.drawPath(hand.outline, brush)
        brush.shader = hand.shade
        canvas.drawPath(hand.facet, brush)
        brush.shader = null
        canvas.restore()
    }

    private fun drawNeedle(canvas: Canvas) {
        canvas.save()
        canvas.rotate(seconds * 6f)
        brush.style = Paint.Style.STROKE
        brush.color = 0x99050201.toInt()
        brush.strokeWidth = 3.5f
        canvas.drawLine(0f, -143f, 0f, 29f, brush)
        brush.color = 0xfff5ae47.toInt()
        brush.strokeWidth = 1.8f
        canvas.drawLine(0f, -143f, 0f, 29f, brush)
        brush.strokeWidth = 2.7f
        canvas.drawCircle(0f, 35f, 6f, brush)
        canvas.restore()
    }
}
