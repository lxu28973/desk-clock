package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.core.graphics.withRotation
import kotlin.math.cos
import kotlin.math.sin

/** All three hands trace their own orbits on the 320-unit dial. */
internal class OrbitDial {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val face = Paint(ink).apply {
        shader = RadialGradient(-46f, -80f, 224f, intArrayOf(
            0xff1d1c30.toInt(), 0xff0e0e1a.toInt(), 0xff06060c.toInt()
        ), null, Shader.TileMode.CLAMP)
    }

    // The bright end of the sweep is at twelve o'clock. Rotate the sweep and
    // the matching hand together, keeping their alignment through midnight.
    private class Orbit(val radius: Float, val color: Int, val size: Float, shade: Int) {
        val highlight = RadialGradient(-.45f * size, -.56f * size, 1.65f * size,
            intArrayOf(0xfffffbff.toInt(), color, shade), floatArrayOf(0f, .52f, 1f),
            Shader.TileMode.CLAMP)
        val wake = SweepGradient(0f, 0f,
            intArrayOf(color and 0xffffff, color, color), floatArrayOf(.44f, .75f, 1f))
    }

    private val hour = Orbit(76f, 0xffbba8fa.toInt(), 11f, 0xff8166c1.toInt())
    private val minute = Orbit(114f, 0xffedf2ff.toInt(), 6.9f, 0xff8582ac.toInt())
    private val second = Orbit(151f, 0xfff5ae83.toInt(), 4.1f, 0xffdb6724.toInt())
    private val minutesTrack = FloatArray(48 * 4)
    private val hoursTrack = FloatArray(8 * 4)
    private val quarters = floatArrayOf(
        -3.5f, -140f, -3.5f, -126f, 3.5f, -140f, 3.5f, -126f,
        140f, 0f, 126f, 0f, 0f, 140f, 0f, 126f, -140f, 0f, -126f, 0f
    )

    init {
        var major = 0
        var minor = 0
        for (i in 1 until 60) {
            if (i % 15 == 0) continue
            val hourMark = i % 5 == 0
            val marks = if (hourMark) hoursTrack else minutesTrack
            val offset = 4 * if (hourMark) major++ else minor++
            val angle = Math.toRadians(i * 6.0)
            val x = sin(angle).toFloat()
            val y = -cos(angle).toFloat()
            val inner = if (hourMark) 130f else 136f
            marks[offset] = x * inner
            marks[offset + 1] = y * inner
            marks[offset + 2] = x * 140f
            marks[offset + 3] = y * 140f
        }
    }

    fun draw(canvas: Canvas, minutes: Int, seconds: Int, compact: Boolean, protectedMode: Boolean) {
        if (!protectedMode) canvas.drawCircle(0f, 0f, 155f, face)
        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        val hourAngle = elapsed * .5f
        val minuteAngle = elapsed % 60f * 6f
        val secondAngle = seconds * 6f
        ink.strokeCap = Paint.Cap.ROUND
        if (!protectedMode) {
            if (!compact) {
                track(canvas, hour, hourAngle, 1.75f)
                track(canvas, minute, minuteAngle, 1.35f)
            }
            if (seconds >= 0) track(canvas, second, secondAngle, if (compact) 3f else 1.25f)
        }

        if (!compact) {
            stroke(if (protectedMode) 0xff514f61.toInt() else 0xff79778e.toInt(), 1.45f)
            canvas.drawLines(minutesTrack, ink)
        }
        stroke(if (protectedMode) 0xff827f98.toInt() else 0xffb7b3cf.toInt(),
            if (compact) 7f else if (protectedMode) 2.3f else 3.5f)
        canvas.drawLines(hoursTrack, ink)
        stroke(if (protectedMode) 0xffa39ebe.toInt() else minute.color,
            if (compact) 8f else if (protectedMode) 3f else 4.7f)
        canvas.drawLines(quarters, ink)

        hand(canvas, hour, hourAngle, if (compact) 12f else 8.5f, compact)
        hand(canvas, minute, minuteAngle, if (compact) 7f else 4.6f, compact)
        if (seconds >= 0) hand(canvas, second, secondAngle, if (compact) 3.3f else 1.2f, compact)

        disk(canvas, if (compact) 13f else 8.2f, BLACK)
        disk(canvas, if (compact) 8f else 5.6f, minute.color)
        disk(canvas, if (compact) 4f else 3.7f, BLACK)
    }

    private fun track(canvas: Canvas, orbit: Orbit, angle: Float, weight: Float) {
        val r = orbit.radius
        stroke(0xff343244.toInt(), weight * .66f)
        canvas.drawCircle(0f, 0f, r, ink)
        canvas.withRotation(angle) {
            ink.shader = orbit.wake
            ink.strokeWidth = weight
            canvas.drawArc(-r, -r, r, r, -201f, 111f, false, ink)
            ink.shader = null
        }
    }

    private fun hand(canvas: Canvas, orbit: Orbit, angle: Float, weight: Float, compact: Boolean) {
        val radius = if (compact) orbit.size + 3.5f else orbit.size
        val end = -orbit.radius
        canvas.withRotation(angle) {
            // Keep adjacent hands legible when they pass each other.
            stroke(BLACK, weight + 1.3f)
            canvas.drawLine(0f, 0f, 0f, end, ink)
            stroke(orbit.color, weight)
            canvas.drawLine(0f, 0f, 0f, end, ink)
            // Light each satellite from the top left, independent of the hand angle.
            canvas.translate(0f, end)
            canvas.rotate(-angle)
            disk(canvas, radius + 1f, BLACK)
            if (!compact) ink.shader = orbit.highlight
            disk(canvas, radius, orbit.color)
            ink.shader = null
            if (orbit === hour) disk(canvas, radius * .56f, BLACK)
        }
    }

    private fun stroke(color: Int, width: Float) {
        ink.color = color
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = width
    }

    private fun disk(canvas: Canvas, r: Float, color: Int) {
        ink.color = color
        ink.style = Paint.Style.FILL
        canvas.drawCircle(0f, 0f, r, ink)
    }

    private companion object {
        const val BLACK = 0xff070710.toInt()
    }
}
