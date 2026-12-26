package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Geometric hour figures, a mint hour hand and an orange seconds hand. */
internal class BauhausDial {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val graphite = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader = RadialGradient(-36f, -47f, 197f,
            0xff101d1c.toInt(), 0xff040808.toInt(), Shader.TileMode.CLAMP)
    }
    private val minutesTrack = FloatArray(48 * 4)
    private val hoursTrack = FloatArray(8 * 4)
    private val quarters = floatArrayOf(
        -145f, 0f, -125f, 0f, 125f, 0f, 145f, 0f, 0f, 125f, 0f, 145f
    )
    private val twelve = Path().apply {
        moveTo(-10f, -145f)
        lineTo(10f, -145f)
        lineTo(0f, -125f)
        close()
    }

    init {
        var hour = 0
        var minute = 0
        for (i in 1 until 60) {
            if (i % 15 == 0) continue
            val major = i % 5 == 0
            val track = if (major) hoursTrack else minutesTrack
            val start = (if (major) hour++ else minute++) * 4
            val angle = Math.toRadians(i * 6.0)
            val x = sin(angle).toFloat()
            val y = -cos(angle).toFloat()
            val inner = if (major) 128f else 138f
            track[start] = inner * x
            track[start + 1] = inner * y
            track[start + 2] = 145f * x
            track[start + 3] = 145f * y
        }
    }

    // Draw all four cardinal labels in one pass, using circles of the same radius
    // for the bowls of the six and nine and a shared angle for their stems.
    private val figures = Path().apply {
        moveTo(-20f, -102f)
        lineTo(-12.5f, -109f)
        lineTo(-12.5f, -76.7f)
        moveTo(-2f, -99.5f)
        cubicTo(-2f, -105f, 2.2f, -109f, 7.8f, -109f)
        cubicTo(13.6f, -109f, 17.5f, -105f, 17.5f, -100f)
        cubicTo(17.5f, -96f, 15.4f, -93f, 12f, -90f)
        lineTo(-1f, -78.5f)
        lineTo(19f, -78.5f)

        moveTo(84.5f, -15f)
        lineTo(102.5f, -15f)
        lineTo(92f, -3.5f)
        cubicTo(99f, -4.5f, 104f, 0f, 104f, 5.5f)
        cubicTo(104f, 11.2f, 99.4f, 15.5f, 94f, 15.5f)
        cubicTo(89f, 15.5f, 85.5f, 12.8f, 84f, 8.5f)

        addCircle(0f, 100f, 9.6f, Path.Direction.CW)
        moveTo(-8f, 94.7f)
        lineTo(2.8f, 78.5f)
        addCircle(-94f, -5.7f, 9.6f, Path.Direction.CW)
        moveTo(-86f, -.4f)
        lineTo(-96.8f, 15.8f)
    }

    fun draw(canvas: Canvas, minutes: Int, seconds: Int, compact: Boolean, protectedMode: Boolean) {
        val mint = if (protectedMode) 0xff53baa6.toInt() else 0xff61ebc8.toInt()
        val ivory = if (protectedMode) 0xffc9d6cf.toInt() else 0xfff4f1e7.toInt()
        if (!protectedMode) {
            canvas.drawCircle(0f, 0f, 155f, graphite)
            stroke(0xff30504b.toInt(), if (compact) 3f else 1.1f)
            canvas.drawCircle(0f, 0f, 154f, ink)
        }
        if (!compact) {
            stroke(if (protectedMode) 0xff53635f.toInt() else 0xff8b9b98.toInt(), 1.8f)
            canvas.drawLines(minutesTrack, ink)
            stroke(if (protectedMode) 0xff8eaaa2.toInt() else 0xffe4eee7.toInt(),
                if (protectedMode) 2.7f else 3.9f)
            canvas.drawPath(figures, ink)
        }
        val weight = if (compact) 10f else if (protectedMode) 3.8f else 6f
        stroke(mint, weight)
        canvas.drawLines(hoursTrack, ink)
        ink.strokeWidth = weight * 1.42f
        canvas.drawLines(quarters, ink)
        ink.style = if (protectedMode && !compact) Paint.Style.STROKE else Paint.Style.FILL
        ink.strokeWidth = 2.6f
        canvas.drawPath(twelve, ink)

        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        hand(canvas, elapsed * .5f, 75f, if (compact) 10f else 8.5f, mint)
        hand(canvas, elapsed % 60f * 6f, 122f, if (compact) 6f else 4f, ivory)
        val orange = if (protectedMode) 0xffc76442.toInt() else 0xffff623d.toInt()
        if (seconds >= 0) {
            canvas.save()
            canvas.rotate(seconds * 6f)
            stroke(orange, if (compact) 4f else 2f)
            canvas.drawLine(0f, -145f, 0f, 32f, ink)
            ink.style = Paint.Style.FILL
            canvas.drawCircle(0f, -119f, if (compact) 10f else 7.5f, ink)
            canvas.restore()
        }
        ink.style = Paint.Style.FILL
        ink.color = 0xff080d0d.toInt()
        canvas.drawCircle(0f, 0f, 10f, ink)
        ink.color = orange
        canvas.drawCircle(0f, 0f, 7.4f, ink)
        ink.color = 0xff281d18.toInt()
        canvas.drawCircle(0f, 0f, 2.8f, ink)
    }

    private fun stroke(color: Int, width: Float) {
        ink.color = color
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = width
    }

    private fun hand(canvas: Canvas, angle: Float, length: Float, halfWidth: Float, color: Int) {
        canvas.save()
        canvas.rotate(angle)
        // The dark inset keeps the light minute hand readable across a numeral or the hour hand.
        ink.style = Paint.Style.FILL
        ink.color = 0xff030505.toInt()
        canvas.drawRoundRect(-halfWidth - 1.6f, -length - 1.6f, halfWidth + 1.6f, 3f, 3f, 3f, ink)
        ink.color = color
        canvas.drawRoundRect(-halfWidth, -length, halfWidth, 1f, 1.5f, 1.5f, ink)
        canvas.restore()
    }
}
