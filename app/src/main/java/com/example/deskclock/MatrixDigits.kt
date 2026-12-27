package com.example.deskclock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.withTranslation

/** Eleven by seventeen emitters per figure. Each digit is submitted in a single batch. */
internal class MatrixDigits {
    private val ice = LinearGradient(0f, 0f, 0f, HEIGHT, 0xfff4fbff.toInt(), 0xffb8d9ee.toInt(),
        Shader.TileMode.CLAMP)
    private val points = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        color = 0xffffac94.toInt()
    }

    fun draw(canvas: Canvas, width: Float, height: Float, hours: String, minutes: String,
             seconds: String, period: String, portrait: Boolean, protectedMode: Boolean) {
        if (width <= 0f || height <= 0f || hours.isEmpty()) return
        val secondsOn = seconds.isNotEmpty() && !protectedMode
        val periodOn = period.isNotEmpty()
        val auxiliary = secondsOn || periodOn
        val hourWidth = if (hours.length == 1) 11f else PAIR
        val main = if (portrait) PAIR else hourWidth + 6f + PAIR
        val w = if (!portrait && auxiliary) main + 13f else main
        val h = when {
            !portrait -> HEIGHT
            secondsOn -> 46f
            periodOn -> 43f
            else -> 37f
        }
        val pitch = minOf(width / (w + 2f), height / (h + 1.7f))
        val compact = pitch < 4f
        val diameter = when {
            compact -> .94f
            protectedMode -> .65f
            else -> .79f
        }
        val left = (width - w * pitch) * .5f
        val top = (height - h * pitch) * .5f
        val cx = if (portrait) 12f else main + 8f
        canvas.withTranslation(left, top) {
            canvas.scale(pitch, pitch)
            group(canvas, hours, if (portrait) (PAIR - hourWidth) * .5f else 0f, 0f, 1f, diameter)
            if (portrait) {
                group(canvas, minutes, 0f, 20f, 1f, diameter)
            } else {
                points.color = CORAL
                canvas.withTranslation(hourWidth + 3f, 0f) {
                    canvas.drawPoints(SEPARATOR, points)
                }
                group(canvas, minutes, hourWidth + 6f, 0f, 1f, diameter)
            }

            if (secondsOn) {
                val y = if (portrait) 39.5f else if (periodOn) 7.6f else 5.1f
                val x = if (portrait && periodOn) cx + 4.5f else cx
                val size = if (portrait) .36f else .4f
                group(canvas, seconds, x - PAIR * size * .5f, y, size, if (compact) 1f else .87f)
                if (portrait && !periodOn) {
                    points.color = CORAL
                    points.strokeWidth = .58f
                    canvas.drawPoints(FLANKS, points)
                }
            }
        }

        // Lay out text at its final size. At a three-pixel em Android rounds the
        // glyph advances before scaling and the two characters can overlap.
        if (periodOn) {
            val x = if (portrait && secondsOn) cx - 5.7f else cx
            val y = if (portrait) h - 3.4f else if (secondsOn) 4.5f else HEIGHT * .5f
            marker.textSize = 2.55f * pitch
            marker.textSize *= minOf(1f, 7.2f * pitch / marker.measureText(period))
            val baseline = top + y * pitch - (marker.ascent() + marker.descent()) * .5f
            canvas.drawText(period, left + x * pitch, baseline, marker)
        }
    }

    private fun group(canvas: Canvas, value: String, x: Float, y: Float, scale: Float, diameter: Float) {
        canvas.withTranslation(x, y) {
            canvas.scale(scale, scale)
            points.strokeWidth = diameter
            points.color = if (scale == 1f) 0xffffffff.toInt() else 0xffa2d2eb.toInt()
            if (scale == 1f) points.shader = ice
            for (i in value.indices) {
                canvas.drawPoints(DIGITS[value[i].digitToIntOrNull() ?: 0], points)
                canvas.translate(13f, 0f)
            }
            points.shader = null
        }
    }

    private companion object {
        const val HEIGHT = 17f
        const val PAIR = 24f
        val CORAL = 0xffff977a.toInt()
        val SEPARATOR = floatArrayOf(-.5f, 4.5f, .5f, 4.5f, -.5f, 5.5f, .5f, 5.5f,
            -.5f, 11.5f, .5f, 11.5f, -.5f, 12.5f, .5f, 12.5f)
        val FLANKS = floatArrayOf(4.5f, 42.56f, 5.5f, 42.56f, 18.5f, 42.56f, 19.5f, 42.56f)

        // Compile the masks just once, shared by the clock and every settings thumbnail.
        fun glyph(vararg rows: String): FloatArray {
            val dots = FloatArray(rows.size * 11 * 2)
            var count = 0
            for (y in rows.indices) {
                val row = rows[y]
                for (x in row.indices) if (row[x] == '#') {
                    dots[count++] = x + .5f
                    dots[count++] = y + .5f
                }
            }
            return dots.copyOf(count)
        }

        val DIGITS = arrayOf(
            glyph( // 0
                "...#####...", "..#######..", ".###...###.", "###.....###", "##.......##",
                "##.......##", "##.......##", "##.......##", "##.......##", "##.......##",
                "##.......##", "##.......##", "##.......##", "###.....###", ".###...###.",
                "..#######..", "...#####..."),
            glyph( // 1
                ".....##....", "....###....", "...####....", "..#####....", ".###.##....",
                ".....##....", ".....##....", ".....##....", ".....##....", ".....##....",
                ".....##....", ".....##....", ".....##....", ".....##....", ".....##....",
                "..########.", "..########."),
            glyph( // 2
                "...#####...", "..#######..", ".###...###.", "###.....###", "##.......##",
                ".........##", "........###", ".......###.", "......###..", ".....###...",
                "....###....", "...###.....", "..###......", ".###.......", "###........",
                "###########", "###########"),
            glyph( // 3
                "...#####...", "..#######..", ".###...###.", "###.....###", "##.......##",
                ".........##", "........###", "....######.", "....#####..", ".......###.",
                "........###", ".........##", "##.......##", "###.....###", ".###...###.",
                "..#######..", "...#####..."),
            glyph( // 4
                ".......##..", "......###..", "......###..", ".....####..", "....#####..",
                "....##.##..", "...###.##..", "..###..##..", "..##...##..", ".###...##..",
                "###....##..", "###########", "###########", ".......##..", ".......##..",
                ".......##..", ".......##.."),
            glyph( // 5
                ".##########", ".##########", ".##........", ".##........", "###........",
                "##.........", "##.#####...", "#########..", "####...###.", "###.....###",
                ".........##", ".........##", "##.......##", "###.....###", ".###...###.",
                "..#######..", "...#####..."),
            glyph( // 6
                "...#####...", "..#######..", ".###...###.", "###.....###", "##.......##",
                "##.........", "##..####...", "##.######..", "####...###.", "###.....###",
                "##.......##", "##.......##", "##.......##", "###.....###", ".###...###.",
                "..#######..", "...#####..."),
            glyph( // 7
                "###########", "###########", ".........##", "........###", "........##.",
                ".......###.", ".......##..", "......###..", "......##...", ".....###...",
                ".....##....", "....###....", "....##.....", "...###.....", "...##......",
                "..###......", "..##......."),
            glyph( // 8
                "...#####...", "..#######..", ".###...###.", ".##.....##.", ".##.....##.",
                ".##.....##.", ".###...###.", "..#######..", "...#####...", "..#######..",
                ".###...###.", "###.....###", "##.......##", "###.....###", ".###...###.",
                "..#######..", "...#####..."),
            glyph( // 9
                "...#####...", "..#######..", ".###...###.", "###.....###", "##.......##",
                "##.......##", "##.......##", "###.....###", ".###...####", "..######.##",
                "...####..##", ".........##", "##.......##", "###.....###", ".###...###.",
                "..#######..", "...#####...")
        )
    }
}
