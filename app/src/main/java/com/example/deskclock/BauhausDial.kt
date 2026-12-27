package com.example.deskclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withRotation
import kotlin.math.cos
import kotlin.math.sin

/** A matte, geometric dial with a mint hour hand and coral seconds hand. */
internal class BauhausDial {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val graphite = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader = RadialGradient(-30f, -48f, 202f,
            0xff0e1918.toInt(), 0xff030706.toInt(), Shader.TileMode.CLAMP)
    }
    private val rim = LinearGradient(-108f, -108f, 108f, 108f,
        0xff4b6861.toInt(), 0xff1f302d.toInt(), Shader.TileMode.CLAMP)
    private val minutesTrack = FloatArray(48 * 4)
    private val hoursTrack = FloatArray(8 * 4)
    private val quarters = floatArrayOf(
        -144f, 0f, -126f, 0f, 126f, 0f, 144f, 0f, 0f, 126f, 0f, 144f
    )
    private val twelve = Path().apply {
        moveTo(-7.5f, -144f)
        lineTo(7.5f, -144f)
        quadTo(9.4f, -144f, 8.5f, -142.3f)
        lineTo(1f, -127.5f)
        quadTo(0f, -125.5f, -1f, -127.5f)
        lineTo(-8.5f, -142.3f)
        quadTo(-9.4f, -144f, -7.5f, -144f)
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
            val inner = if (major) 129f else 137.5f
            track[start] = inner * x
            track[start + 1] = inner * y
            track[start + 2] = 144f * x
            track[start + 3] = 144f * y
        }
    }

    // Cardinal figures share a 30-unit cap height on a 96-unit radius.
    // The stems of the six and nine meet the bowls on a 3:4 tangent.
    private val figures = Path().apply {
        moveTo(-19f, -105f)
        lineTo(-12f, -111f)
        lineTo(-12f, -81f)
        moveTo(-2f, -102.5f)
        cubicTo(-1.7f, -107.4f, 2.3f, -111f, 7.5f, -111f)
        cubicTo(13f, -111f, 17f, -107.2f, 17f, -102.4f)
        cubicTo(17f, -99f, 15.2f, -96.5f, 12f, -93.6f)
        lineTo(-2f, -81f)
        lineTo(18f, -81f)

        moveTo(87f, -10f)
        cubicTo(88.5f, -13.3f, 91.8f, -15f, 96f, -15f)
        cubicTo(101.1f, -15f, 104.8f, -12.1f, 104.8f, -8f)
        cubicTo(104.8f, -3.8f, 101.3f, -1f, 96f, -1f)
        lineTo(94f, -1f)
        moveTo(96f, -1f)
        cubicTo(102.1f, -1f, 106f, 2.1f, 106f, 7f)
        cubicTo(106f, 11.7f, 101.7f, 15f, 96f, 15f)
        cubicTo(91.1f, 15f, 87.7f, 12.8f, 86f, 9f)

        addCircle(0f, 101f, 10f, Path.Direction.CW)
        moveTo(-8f, 95f)
        lineTo(2.5f, 81f)
        addCircle(-96f, -5f, 10f, Path.Direction.CW)
        moveTo(-88f, 1f)
        lineTo(-98.5f, 15f)
    }

    fun draw(canvas: Canvas, minutes: Int, seconds: Int, compact: Boolean, protectedMode: Boolean) {
        if (!protectedMode) {
            canvas.drawCircle(0f, 0f, 155f, graphite)
            stroke(0xff000000.toInt(), if (compact) 3f else .9f)
            ink.shader = rim
            canvas.drawCircle(0f, 0f, 154.5f, ink)
            ink.shader = null
        }
        if (!compact) {
            stroke(if (protectedMode) 0xff465652.toInt() else 0xff788e87.toInt(), 1.55f)
            canvas.drawLines(minutesTrack, ink)
            stroke(if (protectedMode) 0xff8da29a.toInt() else 0xffdbe3db.toInt(),
                if (protectedMode) 2.55f else 3.45f)
            ink.strokeCap = Paint.Cap.ROUND
            canvas.drawPath(figures, ink)
            ink.strokeCap = Paint.Cap.BUTT
        }
        val weight = if (compact) 10f else if (protectedMode) 3.4f else 5f
        stroke(if (protectedMode) 0xff658f85.toInt() else 0xff84bfaf.toInt(), weight)
        canvas.drawLines(hoursTrack, ink)
        ink.color = if (protectedMode) 0xff709e90.toInt() else 0xff9fd5c3.toInt()
        ink.strokeWidth = weight * 1.36f
        canvas.drawLines(quarters, ink)
        ink.style = if (protectedMode && !compact) Paint.Style.STROKE else Paint.Style.FILL
        ink.strokeWidth = 2f
        canvas.drawPath(twelve, ink)

        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        val mint = if (protectedMode) 0xff78ac9e.toInt() else 0xff94d9c4.toInt()
        val ivory = if (protectedMode) 0xffc4cec6.toInt() else 0xfff6f1e5.toInt()
        hand(canvas, elapsed * .5f, 74f, if (compact) 10f else 7.2f, mint)
        hand(canvas, elapsed % 60f * 6f, 121f, if (compact) 6f else 3.6f, ivory)
        val coral = if (protectedMode) 0xffae7768.toInt() else 0xfff3937c.toInt()
        if (seconds >= 0) {
            canvas.withRotation(seconds * 6f) {
                ink.strokeCap = Paint.Cap.ROUND
                // Separate the fine seconds hand from the ivory hand when they align.
                if (!compact) {
                    stroke(0x80030706.toInt(), 3f)
                    canvas.drawLine(0f, -143f, 0f, 26f, ink)
                }
                stroke(coral, if (compact) 4f else 1.65f)
                canvas.drawLine(0f, -143f, 0f, 26f, ink)
                ink.strokeCap = Paint.Cap.BUTT
                ink.style = Paint.Style.FILL
                canvas.drawCircle(0f, -119f, if (compact) 10f else 5.5f, ink)
            }
        }
        ink.style = Paint.Style.FILL
        ink.color = 0xff070d0c.toInt()
        canvas.drawCircle(0f, 0f, if (compact) 11f else 8.6f, ink)
        ink.color = coral
        canvas.drawCircle(0f, 0f, if (compact) 7.5f else 5.8f, ink)
        ink.color = 0xff192322.toInt()
        canvas.drawCircle(0f, 0f, 2.4f, ink)
    }

    private fun stroke(color: Int, width: Float) {
        ink.color = color
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = width
    }

    private fun hand(canvas: Canvas, angle: Float, length: Float, halfWidth: Float, color: Int) {
        canvas.withRotation(angle) {
            // Rounded corners retain a constant dark gap where the two hands cross.
            val corner = halfWidth * .58f
            val edge = halfWidth + 1.4f
            ink.style = Paint.Style.FILL
            ink.color = 0xff040807.toInt()
            canvas.drawRoundRect(-edge, -length - 1.4f, edge, 3f, corner + 1.4f, corner + 1.4f, ink)
            ink.color = color
            canvas.drawRoundRect(-halfWidth, -length, halfWidth, 1.6f, corner, corner, ink)
        }
    }
}
