package com.example.deskclock

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.core.graphics.withTranslation

/**
 * Tabular lining figures from Bodoni Moda (wght 400, opsz 12). The digits have a
 * .58 em advance and the baseline sits .375 em below their optical centre.
 * Source: https://github.com/google/fonts/tree/main/ofl/bodonimoda
 * Subset and renamed for this app. See assets/BodoniModa-OFL.txt.
 */
internal class PearlDigits(resources: Resources) {
    private val numerals = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = resources.getFont(R.font.pearl_digits)
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
    }
    private val counter = Paint(numerals).apply {
        color = 0xfff4d39e.toInt()
        style = Paint.Style.FILL_AND_STROKE
    }
    private val meridiem = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = 0xfff4d39e.toInt()
        letterSpacing = .07f
    }
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xffe9c48e.toInt() }
    private val jewel = Path()
    private val pair = CharArray(2)
    private val previewSize = 36f * resources.displayMetrics.density
    private var lastPeriod = ""
    private var periodLimit = 0f
    private var saving = false

    private fun resize(size: Float, protect: Boolean) {
        if (size == numerals.textSize && saving == protect && !jewel.isEmpty) return
        val preview = size < previewSize
        lastPeriod = ""
        saving = protect
        numerals.apply {
            textSize = size
            style = if (protect) Paint.Style.FILL else Paint.Style.FILL_AND_STROKE
            strokeWidth = if (preview) 1f else size * .003f
            shader = if (protect) null else LinearGradient(0f, -.4f * size, 0f, .4f * size,
                0xfffffaf2.toInt(), 0xffe4d9ca.toInt(), Shader.TileMode.CLAMP)
            color = if (protect) 0xffded8cc.toInt() else 0xffffffff.toInt()
            setShadowLayer(size * .022f, 0f, size * .008f, 0x83000000.toInt())
        }
        counter.apply {
            textSize = size * if (preview) .23f else .186f
            strokeWidth = textSize * .012f
            setShadowLayer(size * .015f, 0f, 0f, 0xcc000000.toInt())
        }
        meridiem.setShadowLayer(size * .014f, 0f, 0f, 0xcc000000.toInt())
        // Size the silhouette here, not with a large canvas scale on Android 8.
        val x = size * if (preview) .04f else .024f
        val y = x * 1.65f
        jewel.rewind()
        jewel.moveTo(0f, -y)
        jewel.quadTo(.18f * x, -.2f * y, x, 0f)
        jewel.quadTo(.18f * x, .2f * y, 0f, y)
        jewel.quadTo(-.18f * x, .2f * y, -x, 0f)
        jewel.quadTo(-.18f * x, -.2f * y, 0f, -y)
        jewel.close()
    }

    private fun fitPeriod(period: String, size: Float, seconds: Boolean, stacked: Boolean) {
        // In portrait the label shares a row with seconds and a central jewel.
        val limit = if (!seconds) .32f else if (stacked) .24f else .30f
        if (period == lastPeriod && periodLimit == limit) return
        lastPeriod = period
        periodLimit = limit
        meridiem.textSize = size * if (seconds) .093f else .12f
        val advance = meridiem.measureText(period)
        if (advance > size * limit) meridiem.textSize *= size * limit / advance
    }

    // Locale-formatted digits (e.g. ١٢) use the same ten glyphs as the other
    // custom faces, so a system fallback font cannot change the cell width.
    private fun figure(canvas: Canvas, digits: String, x: Float, y: Float, paint: Paint = numerals) {
        for (i in digits.indices) pair[i] = '0' + (digits[i].digitToIntOrNull() ?: 0)
        canvas.withTranslation(x, y) {
            canvas.drawText(pair, 0, digits.length, 0f, paint.textSize * .375f, paint)
        }
    }

    private fun sparkle(canvas: Canvas, x: Float, y: Float) {
        canvas.withTranslation(x, y) {
            canvas.drawPath(jewel, gold)
        }
    }

    fun draw(canvas: Canvas, width: Float, height: Float, hours: String, minutes: String,
             seconds: String, period: String, portrait: Boolean, protectedMode: Boolean) {
        val hasPeriod = period.isNotEmpty()
        val hasSeconds = seconds.isNotEmpty() && !protectedMode
        val hourWidth = .58f * hours.length
        val gap = if (hasSeconds || hasPeriod) .40f else .22f
        val size = if (portrait) minOf(width / 1.21f, height / 1.99f)
            else minOf(width / (hourWidth + gap + 1.22f), height / .91f)
        if (size <= 0f) return
        resize(size, protectedMode)
        canvas.withTranslation(width * .5f, height * .5f) {
            if (hasPeriod) fitPeriod(period, size, hasSeconds, portrait)

            if (portrait) {
                figure(canvas, hours, 0f, -.556f * size)
                figure(canvas, minutes, 0f, .556f * size)
                val both = hasPeriod && hasSeconds
                val shift = if (both) .16f * size else 0f
                val ornament = size * if (both) .38f else .218f
                if (hasSeconds) figure(canvas, seconds, -shift, 0f, counter)
                if (hasPeriod) canvas.drawText(period, shift, .36f * meridiem.textSize, meridiem)
                if (both || !hasPeriod && !hasSeconds) sparkle(canvas, 0f, 0f)
                if (!protectedMode) {
                    val inner = if (hasPeriod || hasSeconds) ornament else .083f * size
                    val outer = .50f * size
                    gold.strokeWidth = maxOf(1f, size * .0025f)
                    canvas.drawLine(-outer, 0f, -inner, 0f, gold)
                    canvas.drawLine(inner, 0f, outer, 0f, gold)
                }
            } else {
                // The seconds sit between the two points of the colon. The hours and
                // minutes stay centred as a group even with a single hour digit.
                val cx = (hourWidth - 1.16f) * .5f * size
                figure(canvas, hours, cx - (hourWidth + gap) * .5f * size, 0f)
                figure(canvas, minutes, cx + (1.16f + gap) * .5f * size, 0f)
                val distance = size * if (hasSeconds && hasPeriod) .261f else .194f
                sparkle(canvas, cx, -distance)
                sparkle(canvas, cx, distance)
                if (hasSeconds) {
                    val dy = if (hasPeriod) -.067f * size else 0f
                    figure(canvas, seconds, cx, dy, counter)
                }
                if (hasPeriod) {
                    val dy = if (hasSeconds) .103f * size else 0f
                    canvas.drawText(period, cx, dy + meridiem.textSize * .36f, meridiem)
                }
            }
        }
    }
}
