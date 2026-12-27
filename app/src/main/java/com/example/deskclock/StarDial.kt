package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withRotation
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A matte night dial. Only the phase is astronomical, the thin orbit is decorative. */
internal class StarDial {
    private val moon = CelestialMoon()
    private var moonHour = Long.MIN_VALUE
    private var south = false

    fun update(now: ZonedDateTime, latitude: Double) {
        val hour = now.toEpochSecond() / 3600
        if (moonHour == hour && south == (latitude < 0)) return
        moon.update(now, latitude)
        moonHour = hour
        south = latitude < 0
    }

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val secondsTrack = FloatArray(60 * 4)
    private val minuteMarks = FloatArray(48 * 4)
    private val hourMarks = FloatArray(11 * 4)
    private val noon = floatArrayOf(-2.4f, -147f, -2.4f, -127f, 2.4f, -147f, 2.4f, -127f)
    private val dust = floatArrayOf(
        -86f, -62f, -55f, -51f, -37f, -92f, -28f, -42f, 27f, -102f,
        42f, -63f, 48f, -87f, 65f, -32f, 85f, -53f, -44f, 82f, 37f, 61f
    )
    // Android 8 can rasterize a tiny path before scaling it. Build the hands in
    // dial coordinates so the renderer never has to stretch a one-pixel mask.
    private class Hand(length: Float, width: Float) {
        private fun shape(h: Float, w: Float) = Path().apply {
            moveTo(-w, 0f)
            lineTo(-.28f * w, -h)
            lineTo(.28f * w, -h)
            lineTo(w, 0f)
            close()
        }
        val outline = shape(length + 1f, width + 1.45f)
        val face = shape(length, width)
    }
    private val hour = Hand(89f, 4.6f)
    private val minute = Hand(136f, 2.8f)
    private val previewHour = Hand(89f, 7f)
    private val previewMinute = Hand(136f, 4.8f)

    init {
        // Group by stroke width so a complete 120-division scale takes four draws.
        var minute = 0
        for (i in 1 until 120) {
            val x = sin(i * PI / 60).toFloat()
            val y = -cos(i * PI / 60).toFloat()
            fun mark(lines: FloatArray, index: Int, inner: Float) {
                val p = index * 4
                lines[p] = 147f * x
                lines[p + 1] = 147f * y
                lines[p + 2] = inner * x
                lines[p + 3] = inner * y
            }
            when {
                i % 10 == 0 -> mark(hourMarks, i / 10 - 1, if (i % 30 == 0) 127f else 132f)
                i % 2 == 0 -> mark(minuteMarks, minute++, 141f)
                else -> mark(secondsTrack, i / 2, 144f)
            }
        }
    }

    fun draw(canvas: Canvas, minutes: Int, seconds: Int, compact: Boolean, protectedMode: Boolean) {
        ink.style = Paint.Style.FILL
        ink.color = if (protectedMode) 0xff010307.toInt() else 0xff060f1c.toInt()
        canvas.drawCircle(0f, 0f, 155f, ink)
        ink.style = Paint.Style.STROKE
        ink.color = 0xff364658.toInt()
        ink.strokeWidth = if (compact) 2.5f else .65f
        canvas.drawCircle(0f, 0f, 154.5f, ink)
        if (!compact && !protectedMode) {
            ink.color = 0xff41546b.toInt()
            canvas.drawLines(secondsTrack, ink)
            // The orbit stops just short of either side of the phase window.
            ink.color = 0xff2b3c51.toInt()
            canvas.drawArc(-75f, -75f, 75f, 75f, -66f, 312f, false, ink)
            ink.strokeWidth = 1.35f
            ink.strokeCap = Paint.Cap.ROUND
            ink.color = 0xff8ba1b9.toInt()
            canvas.drawPoints(dust, ink)
            ink.strokeCap = Paint.Cap.BUTT
        }
        if (!compact) {
            ink.strokeWidth = 1.05f
            ink.color = 0xff788ea3.toInt()
            canvas.drawLines(minuteMarks, ink)
        }
        ink.color = 0xffc3d5e4.toInt()
        ink.strokeWidth = if (compact) 4.6f else 2.3f
        canvas.drawLines(hourMarks, ink)
        ink.color = 0xffdec69d.toInt()
        ink.strokeWidth = if (compact) 3f else 1.8f
        canvas.drawLines(noon, ink)

        val radius = when {
            compact -> 30f
            protectedMode -> 16f
            else -> 24f
        }
        moon.draw(canvas, 0f, -75f, radius)
        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        ink.style = Paint.Style.FILL
        drawHand(canvas, elapsed * .5f, if (compact) previewHour else hour, 0xffb8ccde.toInt())
        drawHand(canvas, (elapsed % 60) * 6f, if (compact) previewMinute else minute, 0xffedf5fa.toInt())
        if (seconds >= 0) {
            canvas.withRotation(seconds * 6f) {
                ink.color = 0xffdebc83.toInt()
                ink.strokeWidth = if (compact) 2.7f else 1.1f
                canvas.drawLine(0f, -147f, 0f, 29f, ink)
                canvas.drawRect(-1.3f, 20f, 1.3f, 33f, ink)
            }
        }
        ink.color = 0xff0b1724.toInt()
        canvas.drawCircle(0f, 0f, 5.4f, ink)
        ink.color = 0xffdec69d.toInt()
        canvas.drawCircle(0f, 0f, 2.5f, ink)
    }

    private fun drawHand(canvas: Canvas, angle: Float, hand: Hand, color: Int) {
        canvas.withRotation(angle) {
            // Narrow dark keyline against a bright moon or the other hand.
            ink.color = 0xff030913.toInt()
            canvas.drawPath(hand.outline, ink)
            ink.color = color
            canvas.drawPath(hand.face, ink)
        }
    }
}
