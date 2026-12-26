package com.example.deskclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A small landscape in normalized coordinates. Its display list changes only on a minute tick. */
internal class Horizon {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = RadialGradient(0f, 0f, 1f, 0x68EE9F36, 0x00D07C20, Shader.TileMode.CLAMP)
    private val dusk = LinearGradient(0f, -1f, 0f, 0.9f,
        intArrayOf(0x00DC9629, 0x42EFA440, 0x09CF882F, 0x00CC893D),
        floatArrayOf(0f, .5f, .58f, 1f), Shader.TileMode.CLAMP)
    private val ridges = Array(3) { layer ->
        val random = Random(layer * 234 + 15)
        Path().apply {
            moveTo(0f, 0.01f)
            for (i in 0..400) {
                val x = i / 400.0
                val height = 0.11 + 0.38 * abs(cos(x * PI)) +
                    0.12 * cos(x * 26 + layer * 2.0) + 0.055 * sin(x * 91 + layer) +
                    0.03 * sin(x * 162 + layer) + random.nextDouble() * 0.042
                lineTo(x.toFloat(), (-height * (1 - 0.24 * layer)).toFloat())
            }
            lineTo(1f, .01f)
            close()
        }
    }
    private val stars = FloatArray(96).also {
        val random = Random(1985)
        for (i in it.indices) it[i] = random.nextFloat()
    }
    private val fade = LinearGradient(0f, 0f, 1f, 0f,
        intArrayOf(-0x1000000, 0, 0, -0x1000000), floatArrayOf(0f, .15f, .85f, 1f), Shader.TileMode.CLAMP)

    fun draw(canvas: Canvas, left: Float, mid: Float, span: Float, halfHeight: Float,
             daylight: Boolean, progress: Float, dp: Float) {
        if (halfHeight < 1f) return
        canvas.save()
        canvas.translate(left, mid)
        canvas.save()
        canvas.clipRect(0f, -halfHeight, span, halfHeight)
        canvas.scale(span, halfHeight)
        ink.shader = dusk
        ink.alpha = if (daylight) 215 else 105
        canvas.drawRect(0f, -1f, 1f, 1f, ink)
        if (daylight) {
            canvas.save()
            canvas.translate(progress, -.04f)
            canvas.scale(.23f, 1.2f)
            ink.shader = glow
            canvas.drawCircle(0f, 0f, 1f, ink)
            canvas.restore()
        }
        ink.shader = null
        for ((i, hill) in ridges.withIndex()) {
            ink.color = when (i) {
                0 -> 0x7055391F
                1 -> 0x981F140B.toInt()
                else -> 0xD1080603.toInt()
            }
            canvas.drawPath(hill, ink)
        }
        ink.shader = fade
        ink.alpha = 255
        canvas.drawRect(0f, -1f, 1f, 1f, ink)
        ink.shader = null
        canvas.restore()
        if (!daylight) {
            val count = (span / (9f * dp)).toInt().coerceIn(0, stars.size / 2)
            repeat(count) { index ->
                val x = stars[2 * index]
                val y = stars[2 * index + 1]
                ink.color = if (index % 4 == 0) 0xA9FFE7BD.toInt() else 0x65FFEFD1
                canvas.drawCircle((x * .94f + .03f) * span, -(y * .57f + .43f) * halfHeight,
                    (if (index % 4 == 0) .67f else .38f) * dp, ink)
            }
        }
        canvas.restore()
    }
}
