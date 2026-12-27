package com.example.deskclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.random.Random

/** Fixed artwork in a 1000 × 200 frame. The waterline is y = 0. */
internal class Horizon {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sky = light(0x00FCB64C, 0x50B59168, 0x22987754)
    private val night = light(0x00D4B888, 0x323C5264, 0x20415B70)
    private val sunlight = RadialGradient(0f, 0f, 1f,
        intArrayOf(0x7ADBA867, 0x45BC8849, 0x11C89958, 0x00C89958),
        floatArrayOf(0f, .42f, .74f, 1f), Shader.TileMode.CLAMP)
    private val moonlight = RadialGradient(0f, 0f, 1f,
        intArrayOf(0x55FFDE95, 0x2AFCD98F, 0x09F6C976, 0x00F6C976),
        floatArrayOf(0f, .42f, .74f, 1f), Shader.TileMode.CLAMP)
    private val fade = LinearGradient(0f, 0f, 1000f, 0f,
        intArrayOf(-0x1000000, 0, 0, -0x1000000), floatArrayOf(0f, .14f, .86f, 1f), Shader.TileMode.CLAMP)

    private fun light(top: Int, horizon: Int, water: Int) = LinearGradient(0f, -100f, 0f, 100f,
        intArrayOf(top, horizon, water, top), floatArrayOf(0f, .50f, .51f, .94f), Shader.TileMode.CLAMP)

    // A few deliberate peaks and saddles, with the illuminated slopes facing the valley.
    private val ranges = arrayOf(
        Ridge(0xFF45392D.toInt(), 0xFF292936.toInt(),
            0, 21, 82, 45, 106, 37, 143, 30, 208, 55, 228, 49, 257, 68, 276, 54,
            310, 39, 326, 45, 362, 26, 415, 17, 464, 28, 508, 20, 556, 35,
            637, 18, 708, 34, 731, 30, 796, 52, 820, 67, 862, 44, 895, 55, 1000, 22),
        Ridge(0xFF29231D.toInt(), 0xFF161B24.toInt(),
            0, 23, 72, 31, 119, 22, 155, 36, 200, 20, 230, 26, 286, 13, 340, 20,
            412, 7, 492, 17, 526, 10, 595, 26, 620, 22, 657, 39, 720, 16, 787, 27,
            818, 15, 893, 36, 920, 29, 953, 43, 1000, 26),
        Ridge(0xFF0C0C0B.toInt(), 0xFF06090E.toInt(),
            0, 32, 56, 40, 108, 29, 139, 20, 181, 23, 231, 12, 288, 8, 323, 11,
            406, 1, 521, 4, 574, 1, 620, 7, 649, 4, 715, 8, 746, 5, 833, 18,
            881, 14, 952, 30, 1000, 36)
    )

    private class Ridge(val day: Int, val night: Int, vararg points: Int) {
        val silhouette = Path()
        val facets = Path()

        init {
            val random = Random(points[1])
            silhouette.moveTo(0f, 0f)
            for (i in points.indices step 2) {
                val x = points[i].toFloat()
                val y = -points[i + 1].toFloat()
                if (i > 0) {
                    val dx = points[i - 2] - x
                    val dy = -points[i - 1] - y
                    val facesCenter = if (x < 500f) dy < -6f else dy > 6f
                    if (facesCenter) facets.moveTo(x + dx, y + dy)
                    val steps = (-dx / 4).toInt()
                    for (step in 1 until steps) {
                        val t = 1f - step.toFloat() / steps
                        val h = (y + dy * t + random.nextFloat() * 4 - 2).coerceAtMost(0f)
                        silhouette.lineTo(x + dx * t, h)
                        if (facesCenter) facets.lineTo(x + dx * t, h)
                    }
                    if (facesCenter) {
                        facets.lineTo(x, y)
                        facets.lineTo(x + dx * .62f, y + dy * .62f + minOf(9f, -y * .35f))
                        facets.close()
                    }
                }
                silhouette.lineTo(x, y)
            }
            silhouette.lineTo(1000f, 0f)
            silhouette.close()
        }
    }

    private val stars = FloatArray(96).also {
        val random = Random(1985)
        for (i in it.indices) it[i] = random.nextFloat()
    }
    private val glint = Path().apply {
        moveTo(0f, -14f)
        quadTo(1f, -1f, 10f, 0f)
        quadTo(1f, 1f, 0f, 14f)
        quadTo(-1f, 1f, -10f, 0f)
        quadTo(-1f, -1f, 0f, -14f)
    }

    // Broken highlights, widening and dimming towards the foreground.
    private val ripples = Array(3) { layer ->
        val random = Random(48 + layer)
        Path().apply {
            repeat(12) { i ->
                val y = 7f + 23 * layer + i * 1.8f
                val x = (random.nextFloat() - .5f) * (56f + y)
                val width = 4 + random.nextFloat() * (7 + y * .18f)
                moveTo(x - width, y)
                lineTo(x, y - 1.3f)
                lineTo(x + width, y)
                lineTo(x, y + 1.3f)
                close()
            }
        }
    }

    fun draw(canvas: Canvas, left: Float, mid: Float, span: Float, halfHeight: Float,
             daylight: Boolean, source: Float, dp: Float) {
        if (halfHeight < 1f) return
        canvas.withTranslation(left, mid) {
            clipRect(0f, -halfHeight, span, halfHeight)
            if (!daylight) {
                val count = (span / (9f * dp)).toInt().coerceIn(0, stars.size / 2)
                repeat(count) { index ->
                    val x = stars[2 * index] * .94f + .03f
                    val y = stars[2 * index + 1] * .53f + .41f
                    ink.color = if (index % 4 == 0) 0xCAFFE7BD.toInt() else 0x80FFEFD1.toInt()
                    drawCircle(x * span, -y * halfHeight, (if (index % 4 == 0) .67f else .4f) * dp, ink)
                }
                for (i in 0..2) {
                    val x = .28f + .22f * i
                    if (abs(x - source) * span < 14 * dp) continue
                    withTranslation(x * span, -(if (i == 1) .45f else .86f) * halfHeight) {
                        scale(.18f * dp, .18f * dp)
                        ink.color = 0xD0FFE0A0.toInt()
                        drawPath(glint, ink)
                    }
                }
            }
            scale(span / 1000f, halfHeight / 100f)
            ink.shader = if (daylight) sky else night
            ink.alpha = 255
            drawRect(0f, -100f, 1000f, 100f, ink)
            withTranslation(1000f * source, -7f) {
                scale(if (daylight) 218f else 158f, 93f)
                ink.shader = if (daylight) sunlight else moonlight
                drawCircle(0f, 0f, 1f, ink)
            }
            ink.shader = null
            // A compressed reflection anchors the mountains to the distant shore.
            withScale(1f, -.36f) {
                ink.color = if (daylight) 0x18D5B789 else 0x1398B3CA
                drawPath(ranges[0].silhouette, ink)
                ink.color = 0x4C000000
                drawPath(ranges[1].silhouette, ink)
            }
            for (i in ranges.indices) {
                val range = ranges[i]
                ink.color = if (daylight) range.day else range.night
                drawPath(range.silhouette, ink)
                if (i != ranges.lastIndex) {
                    ink.color = if (daylight) 0x2FD2B286 else 0x34D3C6A1
                    drawPath(range.facets, ink)
                }
            }
            withTranslation(1000f * source, 0f) {
                val spread = (span * .10f).coerceIn(22f * dp, 44f * dp)
                scale(spread * 10 / span, 1f)
                ink.color = if (daylight) 0xFFFFCF75.toInt() else 0xFFFFE7B0.toInt()
                for (i in ripples.indices) {
                    ink.alpha = (if (daylight) 96 else 68) shr i
                    drawPath(ripples[i], ink)
                }
            }
            ink.shader = fade
            ink.alpha = 255
            drawRect(0f, -100f, 1000f, 100f, ink)
            ink.shader = null
        }
    }
}
