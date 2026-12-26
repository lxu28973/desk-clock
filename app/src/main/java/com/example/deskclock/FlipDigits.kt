package com.example.deskclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface

/** Fixed 268 × 184 mechanical leaves. Only the supplied time changes, never the layout or lighting. */
internal class FlipDigits {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val figures = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 14f
        color = 0xffe2b878.toInt()
    }

    private fun gradient(top: Float, bottom: Float, vararg colors: Int) =
        LinearGradient(0f, top, 0f, bottom, colors, null, Shader.TileMode.CLAMP)

    private val surface = LinearGradient(0f, 0f, 0f, HEIGHT, intArrayOf(
        0xff322f2b.toInt(), 0xff262522.toInt(), 0xff1b1a18.toInt(),
        0xff11100f.toInt(), 0xff2a2825.toInt(), 0xff1d1c1a.toInt(), 0xff141311.toInt()),
        floatArrayOf(0f, .18f, .47f, .50f, .51f, .73f, 1f), Shader.TileMode.CLAMP)
    private val rim = gradient(0f, HEIGHT, 0xff676057.toInt(), 0xff24221e.toInt(), 0xff3e3933.toInt())
    private val ivory = gradient(0f, 144f, 0xfffffbef.toInt(), 0xffeee7d7.toInt(), 0xffd4c9b6.toInt(),
        0xfff8efdd.toInt(), 0xfffffbf1.toInt())
    private val brass = gradient(0f, 144f, 0xffffe6ad.toInt(), 0xffdaaa66.toInt(), 0xfff3c981.toInt())
    private val hinge = gradient(82f, 102f, 0xff40352a.toInt(), 0xffc59c60.toInt(), 0xff5d4930.toInt(),
        0xff211d17.toInt(), 0xff937347.toInt())
    private val fold = gradient(87f, 92f, 0x00000000, 0x55000000)

    // Monoline figures keep the counters open when the protected dial uses a lighter stroke.
    private val glyphs = Array(10) { digit ->
        Path().apply {
            when (digit) {
                0 -> addRoundRect(10f, 10f, 90f, 134f, 40f, 40f, Path.Direction.CW)
                1 -> {
                    moveTo(16f, 43f)
                    lineTo(57f, 10f)
                    lineTo(57f, 143f)
                }
                2 -> {
                    moveTo(10f, 46f)
                    cubicTo(10f, 22f, 27f, 10f, 51f, 10f)
                    cubicTo(74f, 10f, 89f, 23f, 89f, 44f)
                    cubicTo(89f, 77f, 29f, 94f, 10f, 134f)
                    lineTo(98f, 134f)
                }
                3 -> {
                    moveTo(11f, 41f)
                    cubicTo(14f, 21f, 27f, 10f, 50f, 10f)
                    cubicTo(98f, 10f, 100f, 68f, 54f, 68f)
                    lineTo(38f, 68f)
                    moveTo(51f, 68f)
                    cubicTo(105f, 68f, 102f, 134f, 49f, 134f)
                    cubicTo(26f, 134f, 12f, 122f, 9f, 102f)
                }
                4 -> {
                    moveTo(72f, 144f)
                    lineTo(72f, 10f)
                    lineTo(68f, 10f)
                    lineTo(9f, 97f)
                    lineTo(100f, 97f)
                }
                5 -> {
                    moveTo(90f, 10f)
                    lineTo(21f, 10f)
                    lineTo(15f, 70f)
                    cubicTo(42f, 46f, 90f, 55f, 90f, 96f)
                    cubicTo(90f, 142f, 22f, 148f, 10f, 107f)
                }
                6, 9 -> {
                    moveTo(88f, 36f)
                    cubicTo(80f, 2f, 29f, 0f, 16f, 39f)
                    cubicTo(9f, 59f, 10f, 78f, 10f, 96f)
                    addOval(10f, 58f, 90f, 134f, Path.Direction.CW)
                    if (digit == 9) transform(Matrix().apply { setRotate(180f, 50f, 72f) })
                }
                7 -> {
                    moveTo(1f, 10f)
                    lineTo(92f, 10f)
                    lineTo(30f, 140f)
                }
                8 -> {
                    addOval(14f, 10f, 86f, 68f, Path.Direction.CW)
                    addOval(10f, 68f, 90f, 134f, Path.Direction.CW)
                }
            }
        }
    }

    fun draw(canvas: Canvas, width: Float, height: Float, hours: String, minutes: String,
             seconds: String, period: String, portrait: Boolean, protectedMode: Boolean) {
        if (width <= 0f || height <= 0f) return
        val hasSeconds = seconds.isNotEmpty() && !protectedMode
        val small = if (hasSeconds) .45f else 0f
        val gap = if (hasSeconds) 14f else 0f
        val w = if (portrait) WIDTH else WIDTH * (2 + small) + 34f + gap
        val h = if (portrait) HEIGHT * (2 + small) + 14f + gap else HEIGHT
        val scale = minOf(width / (w + 8f), height / (h + 20f))
        canvas.save()
        canvas.translate((width - w * scale) / 2, (height - h * scale) / 2)
        canvas.scale(scale, scale)
        val crease = if (scale < .38f) 2.4f else 1f
        figures.strokeWidth = if (protectedMode) 11f else 19f
        leaf(canvas, hours, period, protectedMode, crease)
        if (portrait) {
            canvas.translate(0f, HEIGHT + 14f)
        } else {
            ink.color = 0xffedbd74.toInt()
            canvas.drawCircle(WIDTH + 17f, 67f, 5.4f, ink)
            canvas.drawCircle(WIDTH + 17f, 117f, 5.4f, ink)
            canvas.translate(WIDTH + 34f, 0f)
        }
        leaf(canvas, minutes, "", protectedMode, crease)
        if (hasSeconds) {
            if (portrait) canvas.translate(WIDTH * (1 - small) / 2, HEIGHT + gap)
            else canvas.translate(WIDTH + gap, HEIGHT * (1 - small) / 2)
            canvas.scale(small, small)
            leaf(canvas, seconds, "", false, crease, true)
        }
        canvas.restore()
    }

    private fun leaf(canvas: Canvas, value: String, period: String, simple: Boolean, crease: Float,
                     accent: Boolean = false) {
        if (!simple) {
            ink.color = 0xff23201c.toInt()
            canvas.drawRoundRect(2f, 5f, WIDTH - 2f, HEIGHT + 4f, 13f, 13f, ink)
            ink.shader = rim
            canvas.drawRoundRect(0f, 0f, WIDTH, HEIGHT, 13f, 13f, ink)
            ink.shader = surface
        } else ink.color = 0xff100f0e.toInt()
        canvas.drawRoundRect(1f, 1f, WIDTH - 1f, HEIGHT - 1f, 12f, 12f, ink)
        ink.shader = null

        if (period.isNotEmpty()) {
            label.textScaleX = 1f
            label.textScaleX = minOf(1f, 37f / label.measureText(period))
            canvas.drawText(period, 11f, 22f, label)
        }
        figures.shader = if (accent) brass else ivory
        val left = if (value.length == 1) 84f else 23f
        for (i in value.indices) {
            val number = Character.digit(value[i], 10)
            if (number < 0) continue
            canvas.save()
            canvas.translate(left + i * 122f, 20f)
            canvas.drawPath(glyphs[number], figures)
            canvas.restore()
        }
        if (!simple) {
            ink.shader = fold
            canvas.drawRect(1f, 87f, WIDTH - 1f, 92f, ink)
            ink.shader = null
            ink.color = 0x3cfff5df
            canvas.drawRect(1f, 93f, WIDTH - 1f, 94f, ink)
        }
        ink.color = 0xff000000.toInt()
        canvas.drawRect(0f, 92f - crease, WIDTH, 92f + crease, ink)
        if (simple) return
        for (x in 0..1) {
            val start = if (x == 0) 5f else WIDTH - 14f
            ink.color = 0xff080706.toInt()
            canvas.drawRoundRect(start - 1f, 79f, start + 10f, 105f, 3f, 3f, ink)
            ink.shader = hinge
            canvas.drawRoundRect(start, 82f, start + 9f, 102f, 2f, 2f, ink)
            ink.shader = null
        }
    }

    private companion object {
        const val WIDTH = 268f
        const val HEIGHT = 184f
    }
}
