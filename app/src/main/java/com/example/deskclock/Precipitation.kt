package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Positions depend only on elapsed time, so a paused scene can resume without a physics loop. */
internal class Precipitation {
    private class Drop(random: Random) {
        val x = random.nextFloat()
        val y = random.nextFloat()
        val depth = random.nextFloat().let { it * it }
        val phase = random.nextFloat() * 6.283185f
        val speed = .8f + random.nextFloat() * .4f
    }

    private val drops = Random(741).let { rng -> Array(282) { Drop(rng) } }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val softSnow = RadialGradient(0f, 0f, 1f,
        intArrayOf(0xfff0f7ff.toInt(), 0x9feaf4ff.toInt(), 0x00d8eaff),
        floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
    private val cloudLight = RadialGradient(0f, 0f, 1f,
        0xffb6c6ff.toInt(), 0x008697ee, Shader.TileMode.CLAMP)

    fun draw(canvas: Canvas, width: Float, height: Float, icon: WeatherIcon, seconds: Double, light: Float) {
        val unit = minOf(width, height) / 720f
        if (unit <= 0f) return
        if (light <= 0f) return
        when (icon) {
            WeatherIcon.SNOW -> snow(canvas, width, height, seconds, unit, light)
            WeatherIcon.RAIN, WeatherIcon.STORM ->
                rain(canvas, width, height, seconds, unit, light, icon == WeatherIcon.STORM)
            else -> Unit
        }
    }

    // Leave a quiet area for the large digits and the smaller labels at the top and bottom.
    private fun visibility(x: Float, y: Float): Float {
        val edge = ((abs(x - .5f) - .26f) * 4.5f).coerceIn(0f, 1f)
        val mid = (1f - abs(y - .45f) * 3.4f).coerceIn(0f, 1f)
        val veil = (minOf(y, 1f - y) * 6f).coerceIn(0f, 1f)
        return (.36f + .64f * veil) * (1f - .65f * mid * (1f - edge))
    }

    // Narrow only after wrapping the accumulated travel to screen coordinates.
    private fun wrap(value: Double, period: Float): Float {
        val remainder = value % period
        return (if (remainder < 0.0) remainder + period else remainder).toFloat()
    }

    private fun snow(canvas: Canvas, w: Float, h: Float, t: Double, u: Float, light: Float) {
        val gust = 18.0 * sin(t * .61)
        val margin = 10f * u
        ink.style = Paint.Style.FILL
        ink.color = 0xffe9f4ff.toInt()
        for (p in drops) {
            val d = p.depth
            val fall = (23f + 74f * d) * p.speed
            val sway = (6f + 19f * d) * sin(t * p.speed + p.phase) + gust * d
            val x = wrap(w * p.x + u * (sway - .34 * t * fall), w + 2 * margin) - margin
            val y = wrap(h * p.y + u * t * fall, h + 2 * margin) - margin
            val alpha = light * visibility(x / w, y / h) * (.82f + .18f * sin(p.phase + 1.6 * t).toFloat())
            if (d < .76f) {
                ink.alpha = ((75f + 132f * d) * alpha).toInt()
                canvas.drawCircle(x, y, u * (.8f + d * 2.4f), ink)
            } else {
                // The nearest flakes fall just outside the focal plane.
                ink.shader = softSnow
                ink.alpha = (122f * alpha).toInt()
                val r = u * (3.5f + (d - .76f) * 21f)
                canvas.withTranslation(x, y) {
                    scale(r, r)
                    drawCircle(0f, 0f, 1f, ink)
                }
                ink.shader = null
            }
        }
    }

    private fun rain(canvas: Canvas, w: Float, h: Float, t: Double, u: Float, light: Float, storm: Boolean) {
        if (storm) {
            // A slow, local glow in the cloud bank, without full-screen flashes.
            ink.style = Paint.Style.FILL
            ink.shader = cloudLight
            ink.alpha = ((17.0 + 9.0 * sin(.78 * t) + 5.0 * sin(1.39 * t)) * light).toInt()
            canvas.withTranslation(.76f * w, .23f * h) {
                scale(.31f * w, .18f * h)
                drawCircle(0f, 0f, 1f, ink)
            }
            ink.shader = null
        }
        ink.style = Paint.Style.STROKE
        ink.color = 0xffc8e1fa.toInt()
        val count = if (storm) drops.size else 184
        val slope = if (storm) .44f else .17f
        for (i in 0 until count) {
            val p = drops[i]
            val speed = u * (425f + 545f * p.depth) * p.speed * if (storm) 1.23f else 1f
            val dy = speed * (.024f + .017f * p.depth)
            val dx = dy * slope
            val x = wrap(w * p.x - t * speed * slope, w + dx) - dx
            val y = wrap(h * p.y + t * speed, h + dy)
            val alpha = (43f + p.depth * 45f) * light * visibility(x / w, y / h)
            ink.strokeWidth = u * (.78f + .81f * p.depth)
            ink.alpha = alpha.toInt()
            canvas.drawLine(x, y, x + .38f * dx, y - .38f * dy, ink)
            ink.alpha = (alpha * .42f).toInt()
            canvas.drawLine(x + .38f * dx, y - .38f * dy, x + dx, y - dy, ink)
        }
        // Expanding ellipses are flatter and finer near the far shore.
        ink.strokeWidth = u
        for (i in 0 until count step 6) {
            val p = drops[i]
            val age = wrap(t * p.speed + p.phase, 1f)
            val level = .676f + p.depth * .20f
            val inset = maxOf(.12f, shoreInset(level, h > w) + .055f)
            val x = w * (inset + p.x * (1f - 2f * inset))
            val y = h * level
            val rx = u * (7f + 18f * p.depth) * (.1f + age)
            val ry = rx * (.10f + .11f * p.depth)
            ink.alpha = (94f * light * (1f - age) * (.52f + p.depth * .48f)).toInt()
            canvas.drawArc(x - rx, y - ry, x + rx, y + ry, 14f, 152f, false, ink)
            ink.alpha /= 2
            canvas.drawArc(x - rx, y - ry, x + rx, y + ry, 191f, 158f, false, ink)
        }
    }
}
