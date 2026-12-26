package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** A 320-unit dial, scaled about its centre. The activity supplies the only clock tick. */
class AnalogFace @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val gold = context.getColor(R.color.accent)
    private val ivory = context.getColor(R.color.time)
    private val face = RadialGradient(0f, -46f, 196f,
        intArrayOf(0xff211e19.toInt(), 0xff100f0d.toInt(), 0xff050504.toInt()),
        floatArrayOf(0f, 0.68f, 1f), Shader.TileMode.CLAMP)
    private val bezel = LinearGradient(-112f, -112f, 112f, 112f,
        intArrayOf(0xff856947.toInt(), 0xffffe3b5.toInt(), 0xff725434.toInt(),
            0xff362b1f.toInt(), 0xffd2a568.toInt(), 0xff513820.toInt()),
        null, Shader.TileMode.CLAMP)
    private val cap = RadialGradient(-2.3f, -2.8f, 10f,
        intArrayOf(0xfffff9dd.toInt(), gold, 0xff6d4929.toInt()), null, Shader.TileMode.CLAMP)
    private val numerals = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        color = ivory
    }
    private val labels = Array(12) { if (it == 0) "12" else it.toString() }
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
                numerals.textSize = numeralSize(index)
                numerals.getTextBounds("0", 0, 1, bounds)
                positions[index * 2] = x * 105f
                positions[index * 2 + 1] = y * 105f - bounds.exactCenterY()
            } else {
                ticks[pos++] = x * 136f
                ticks[pos++] = y * 136f
                ticks[pos++] = x * 142f
                ticks[pos++] = y * 142f
            }
        }
    }

    private fun numeralSize(index: Int) = if (index % 3 == 0) 33f else 27f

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
        drawDial(canvas)
        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        drawHand(canvas, shortHand, elapsed * 0.5f)
        drawHand(canvas, longHand, (elapsed % 60f) * 6f)
        if (seconds >= 0) drawNeedle(canvas)
        brush.style = Paint.Style.FILL
        brush.color = 0xff372a1b.toInt()
        canvas.drawCircle(0f, 0f, 8.2f, brush)
        brush.shader = cap
        canvas.drawCircle(0f, 0f, 6.9f, brush)
        brush.shader = null
        brush.color = 0xff51361b.toInt()
        canvas.drawCircle(0f, 0f, 2.2f, brush)
        canvas.restore()
    }

    private fun drawDial(canvas: Canvas) {
        brush.style = Paint.Style.FILL
        brush.shader = face
        canvas.drawCircle(0f, 0f, 155f, brush)
        brush.style = Paint.Style.STROKE
        brush.shader = bezel
        brush.strokeWidth = 1.7f
        canvas.drawCircle(0f, 0f, 154f, brush)
        brush.shader = null
        brush.color = 0xff554631.toInt()
        brush.strokeWidth = 0.9f
        canvas.drawCircle(0f, 0f, 149f, brush)
        brush.color = 0xffa09482.toInt()
        brush.strokeWidth = 1.6f
        canvas.drawLines(ticks, brush)

        drawMarks(canvas, hours)
        drawMarks(canvas, quarters)
        brush.style = Paint.Style.FILL
        brush.color = gold
        canvas.drawRect(-4.5f, -142f, -1.3f, -126f, brush)
        canvas.drawRect(1.3f, -142f, 4.5f, -126f, brush)
        for (i in labels.indices) {
            numerals.textSize = numeralSize(i)
            canvas.drawText(labels[i], positions[2 * i], positions[2 * i + 1], numerals)
        }
    }

    private fun drawMarks(canvas: Canvas, marks: HourMarks) {
        brush.strokeWidth = marks.half * 2f
        brush.color = gold
        canvas.drawLines(marks.bars, brush)
        brush.strokeWidth = marks.half
        brush.color = 0xffffeaca.toInt()
        canvas.drawLines(marks.edges, brush)
    }

    private fun drawHand(canvas: Canvas, hand: Hand, angle: Float) {
        canvas.save()
        canvas.rotate(angle)
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 2.5f
        brush.color = 0xff090805.toInt()
        canvas.drawPath(hand.outline, brush)
        brush.style = Paint.Style.FILL
        brush.color = ivory
        canvas.drawPath(hand.outline, brush)
        brush.color = 0xffc7a675.toInt()
        canvas.drawPath(hand.facet, brush)
        canvas.restore()
    }

    private fun drawNeedle(canvas: Canvas) {
        canvas.save()
        canvas.rotate(seconds * 6f)
        brush.color = 0xfff5ae47.toInt()
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 1.8f
        canvas.drawLine(0f, -143f, 0f, 29f, brush)
        brush.strokeWidth = 2.7f
        canvas.drawCircle(0f, 35f, 6f, brush)
        canvas.restore()
    }
}
