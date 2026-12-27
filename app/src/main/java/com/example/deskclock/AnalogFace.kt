package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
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
    private val numerals = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.clock_digits)
        textSize = 23.5f
        isSubpixelText = true
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = 0.3f
        color = 0xffdedad0.toInt()
    }
    private val cardinal = Paint(numerals).apply {
        textSize = 27f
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
    private val hours = FloatArray(12 * 4)

    init {
        val bounds = Rect()
        var pos = 0
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0)
            val x = sin(a).toFloat()
            val y = -cos(a).toFloat()
            if (i % 5 == 0) {
                val index = i / 5
                val inner = if (index % 3 == 0) 126f else 129f
                hours[index * 4] = x * 143f
                hours[index * 4 + 1] = y * 143f
                hours[index * 4 + 2] = x * inner
                hours[index * 4 + 3] = y * inner
                val label = labels[index]
                val ink = lettering[index]
                ink.getTextBounds(label, 0, label.length, bounds)
                // Balance the half-spacing at the leading edge when aligning the visible digits.
                positions[index * 2] = x * 106f - bounds.exactCenterX() + ink.letterSpacing * ink.textSize * 0.5f
                positions[index * 2 + 1] = y * 106f - bounds.exactCenterY()
            } else {
                ticks[pos++] = x * 136f
                ticks[pos++] = y * 136f
                ticks[pos++] = x * 143f
                ticks[pos++] = y * 143f
            }
        }
    }

    // Champagne hands with a narrow satin facet. Reuse the silhouettes on every tick.
    private class Hand(length: Float, half: Float, val top: Int, val shade: Int) {
        val outline = Path().apply {
            moveTo(0f, -length)
            lineTo(half, -length + 20f)
            lineTo(half * .54f, 7f)
            lineTo(-half * .54f, 7f)
            lineTo(-half, -length + 20f)
            close()
        }
        val facet = Path().apply {
            moveTo(0f, -length)
            lineTo(half, -length + 20f)
            lineTo(half * .54f, 7f)
            lineTo(0f, 7f)
            close()
        }
    }

    private val stars by lazy { StarDial() }
    private val orbit by lazy { OrbitDial() }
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

    private val shortHand = Hand(81f, 5.3f, 0xfff2deba.toInt(), 0xffc6a576.toInt())
    private val longHand = Hand(129f, 3.4f, ivory, 0xffcebe9f.toInt())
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
        canvas.withTranslation((width + paddingLeft - paddingRight) / 2f, (height + paddingTop - paddingBottom) / 2f) {
            canvas.scale(scale, scale)
            val compact = scale * 320f < 120f * resources.displayMetrics.density
            when (style) {
                ClockFace.STAR -> stars.draw(canvas, minutes, seconds, compact, protectedMode)
                ClockFace.ORBIT -> orbit.draw(canvas, minutes, seconds, compact, protectedMode)
                ClockFace.MINT -> mint.draw(canvas, minutes, seconds, compact, protectedMode)
                else -> drawClassic(canvas, compact)
            }
        }
    }

    private fun drawClassic(canvas: Canvas, compact: Boolean) {
        drawDial(canvas, compact)
        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        drawHand(canvas, shortHand, elapsed * 0.5f)
        drawHand(canvas, longHand, (elapsed % 60f) * 6f)
        if (seconds >= 0) drawNeedle(canvas)
        brush.style = Paint.Style.FILL
        brush.color = 0xff080706.toInt()
        canvas.drawCircle(0f, 0f, 7.5f, brush)
        brush.color = gold
        canvas.drawCircle(0f, 0f, 5.6f, brush)
        brush.color = 0xff382c21.toInt()
        canvas.drawCircle(0f, 0f, 2.1f, brush)
    }

    private fun drawDial(canvas: Canvas, compact: Boolean) {
        brush.style = Paint.Style.FILL
        brush.color = if (protectedMode) 0xff000000.toInt() else 0xff0e0d0c.toInt()
        canvas.drawCircle(0f, 0f, 155f, brush)
        brush.style = Paint.Style.STROKE
        if (!protectedMode) {
            brush.color = 0xff887457.toInt()
            brush.strokeWidth = if (compact) 2.8f else 1f
            canvas.drawCircle(0f, 0f, 154f, brush)
        }
        if (!compact) {
            brush.color = if (protectedMode) 0xff706b61.toInt() else 0xffa9a295.toInt()
            brush.strokeWidth = 1.05f
            canvas.drawLines(ticks, brush)
        }
        brush.color = gold
        brush.strokeWidth = when {
            compact -> 5f
            protectedMode -> 1.9f
            else -> 3f
        }
        canvas.drawLines(hours, brush)
        for (i in labels.indices) {
            if (compact && i % 3 != 0) continue
            val text = lettering[i]
            text.alpha = if (protectedMode) 204 else 255
            canvas.drawText(labels[i], positions[2 * i], positions[2 * i + 1], text)
        }
    }

    private fun drawHand(canvas: Canvas, hand: Hand, angle: Float) {
        canvas.withRotation(angle) {
            brush.style = Paint.Style.STROKE
            brush.strokeWidth = 3f
            brush.color = 0xff070604.toInt()
            canvas.drawPath(hand.outline, brush)
            brush.style = Paint.Style.FILL
            brush.color = hand.top
            canvas.drawPath(hand.outline, brush)
            brush.color = hand.shade
            canvas.drawPath(hand.facet, brush)
        }
    }

    private fun drawNeedle(canvas: Canvas) {
        canvas.withRotation(seconds * 6f) {
            brush.style = Paint.Style.STROKE
            brush.color = 0x99050201.toInt()
            brush.strokeWidth = 3.5f
            canvas.drawLine(0f, -143f, 0f, 29f, brush)
            brush.color = 0xffe4b263.toInt()
            brush.strokeWidth = 1.25f
            canvas.drawLine(0f, -143f, 0f, 29f, brush)
            brush.strokeWidth = 1.8f
            canvas.drawCircle(0f, 34f, 5f, brush)
        }
    }
}
