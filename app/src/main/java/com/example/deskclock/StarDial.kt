package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A midnight-blue dial with a real phase window and decorative star charts. */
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

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.SERIF
        textAlign = Paint.Align.CENTER
        textSize = 22f
        color = 0xffddecff.toInt()
    }
    private val silver = SweepGradient(0f, 0f, intArrayOf(
        0xff374865.toInt(), 0xffeff5fc.toInt(), 0xff7a93b8.toInt(), 0xff233757.toInt(),
        0xffb9cfe8.toInt(), 0xff425678.toInt(), 0xfff0faff.toInt(), 0xff6986a8.toInt(),
        0xff253c61.toInt(), 0xff91aac9.toInt(), 0xff374865.toInt()), null)
    private val enamel = RadialGradient(-15f, -39f, 178f, intArrayOf(
        0xff142b4e.toInt(), 0xff0b1831.toInt(), 0xff060e21.toInt(), 0xff01040c.toInt()),
        floatArrayOf(0f, .5f, .8f, 1f), Shader.TileMode.CLAMP)
    private val glow = RadialGradient(0f, -62f, 64f,
        0x577fb8ff, 0x007fb8ff, Shader.TileMode.CLAMP)
    private val minutesTrack = FloatArray(48 * 2)
    private val hourMarks = Path()
    private val highlights = Path()
    private val dust = FloatArray(168 * 2)
    private val stars = Path()
    private val chart = Path()
    private val diamonds = Path()

    init {
        val random = Random(138)
        for (i in dust.indices step 2) {
            val a = random.nextDouble() * PI * 2
            val r = kotlin.math.sqrt(random.nextDouble()) * 99
            dust[i] = (cos(a) * r).toFloat()
            dust[i + 1] = (sin(a) * r).toFloat()
        }
        var index = 0
        for (i in 0 until 60) {
            val x = sin(i * PI / 30).toFloat()
            val y = -cos(i * PI / 30).toFloat()
            if (i % 5 != 0) {
                minutesTrack[index++] = x * 143f
                minutesTrack[index++] = y * 143f
                continue
            }
            val w = if (i % 15 == 0) 4f else 2.6f
            val tip = if (i % 15 == 0) 122f else 127f
            hourMarks.moveTo(x * 147f, y * 147f)
            hourMarks.lineTo(x * 139f - y * w, y * 139f + x * w)
            hourMarks.lineTo(x * tip, y * tip)
            hourMarks.lineTo(x * 139f + y * w, y * 139f - x * w)
            hourMarks.close()
            highlights.moveTo(x * 147f, y * 147f)
            highlights.lineTo(x * 139f + y * w, y * 139f - x * w)
            highlights.lineTo(x * tip, y * tip)
            highlights.close()
        }

        // Stylised Big Dipper, Cassiopeia and Orion. Each star is baked into a shared path.
        fun connect(vararg points: Int) {
            for (i in points.indices step 2) {
                val x = points[i].toFloat()
                val y = points[i + 1].toFloat()
                if (i == 0) chart.moveTo(x, y) else chart.lineTo(x, y)
                stars.addCircle(x, y, if (i % 6 == 0) 1.6f else 1.1f, Path.Direction.CW)
            }
        }
        connect(-85, -39, -68, -33, -63, -20, -56, -9, -32, -4, -39, 14, -60, 7, -56, -9)
        connect(34, -22, 44, 1, 62, -11, 74, 9, 92, -14)
        connect(-26, 42, 10, 37, 6, 52, -1, 55, -8, 58, -26, 42)
        connect(-8, 58, -22, 83, 28, 78, 6, 52)
        sparkle(-85f, -39f, 4.6f)
        sparkle(74f, 9f, 4.2f)
        sparkle(-22f, 83f, 3.8f)
        sparkle(-73f, 49f, 3.3f)
        sparkle(54f, -59f, 4f)
        sparkle(62f, 53f, 3.4f)
    }

    private fun sparkle(x: Float, y: Float, r: Float) {
        diamonds.moveTo(x, y - r * 1.5f)
        diamonds.quadTo(x + .5f, y - .5f, x + r, y)
        diamonds.quadTo(x + .5f, y + .5f, x, y + r * 1.5f)
        diamonds.quadTo(x - .5f, y + .5f, x - r, y)
        diamonds.quadTo(x - .5f, y - .5f, x, y - r * 1.5f)
    }

    fun draw(canvas: Canvas, minutes: Int, seconds: Int, compact: Boolean, protectedMode: Boolean) {
        ink.style = Paint.Style.FILL
        ink.color = 0xff02050c.toInt()
        if (!protectedMode) ink.shader = enamel
        canvas.drawCircle(0f, 0f, 155f, ink)
        ink.shader = null
        if (!compact) {
            if (!protectedMode) {
                ink.color = 0xff7997c6.toInt()
                ink.strokeWidth = 1f
                canvas.drawPoints(dust, ink)
                ink.strokeWidth = 1.65f
                canvas.drawPoints(dust, 0, 64, ink)
                ink.shader = glow
                canvas.drawCircle(0f, -62f, 64f, ink)
                ink.shader = null
            }
            ink.color = 0xff486991.toInt()
            ink.strokeWidth = .7f
            ink.style = Paint.Style.STROKE
            canvas.drawPath(chart, ink)
            ink.style = Paint.Style.FILL
            ink.color = 0xffc6e3ff.toInt()
            canvas.drawPath(stars, ink)
            canvas.drawText("XII", 0f, -98f, type)
            canvas.drawText("III", 105f, 7.5f, type)
            canvas.drawText("VI", 0f, 113f, type)
            canvas.drawText("IX", -105f, 7.5f, type)
        }
        ink.color = 0xffffe1a3.toInt()
        canvas.drawPath(diamonds, ink)
        ink.style = Paint.Style.STROKE
        ink.shader = silver
        ink.strokeWidth = if (compact) 5f else 2.7f
        ink.alpha = if (protectedMode) 110 else 255
        canvas.drawCircle(0f, 0f, 153f, ink)
        ink.shader = null
        if (!compact) {
            ink.color = 0xff899ab6.toInt()
            ink.strokeWidth = 2.1f
            canvas.drawPoints(minutesTrack, ink)
            ink.strokeWidth = .65f
            ink.color = 0xff425575.toInt()
            canvas.drawCircle(0f, 0f, 123f, ink)
            canvas.drawCircle(0f, 0f, 149f, ink)
        }
        ink.style = Paint.Style.FILL
        ink.color = 0xff7c9cc7.toInt()
        canvas.drawPath(hourMarks, ink)
        ink.color = 0xffedf8ff.toInt()
        canvas.drawPath(highlights, ink)
        val moonRadius = if (compact) 29f else if (protectedMode) 17f else 23f
        ink.color = 0xff050916.toInt()
        canvas.drawCircle(0f, -62f, moonRadius + 4f, ink)
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = if (compact) 2f else .9f
        ink.color = 0xffac9265.toInt()
        canvas.drawCircle(0f, -62f, moonRadius + 4f, ink)
        moon.draw(canvas, 0f, -62f, moonRadius)

        val elapsed = minutes + seconds.coerceAtLeast(0) / 60f
        hand(canvas, elapsed * .5f, 83f, if (compact) 8f else 5.7f, 0xffffdf9f.toInt(), 0xffb68748.toInt())
        hand(canvas, (elapsed % 60) * 6f, 125f, if (compact) 6f else 3.8f, 0xfff5fcff.toInt(), 0xff8cadd9.toInt())
        if (seconds >= 0) {
            canvas.save()
            canvas.rotate(seconds * 6f)
            ink.color = 0xd0040915.toInt()
            ink.strokeWidth = if (compact) 4f else 2.6f
            canvas.drawLine(0f, -143f, 0f, 26f, ink)
            ink.strokeWidth = if (compact) 2f else 1.2f
            ink.color = 0xff8cddff.toInt()
            canvas.drawLine(0f, -143f, 0f, 26f, ink)
            canvas.drawCircle(0f, 26f, 3f, ink)
            canvas.restore()
        }
        ink.color = 0xff080f1d.toInt()
        canvas.drawCircle(0f, 0f, 7.8f, ink)
        ink.color = 0xffdfedff.toInt()
        canvas.drawCircle(0f, 0f, 6f, ink)
        ink.color = 0xff415984.toInt()
        canvas.drawCircle(0f, 0f, 3.5f, ink)
    }

    private fun hand(canvas: Canvas, angle: Float, length: Float, width: Float, light: Int, shade: Int) {
        canvas.save()
        canvas.rotate(angle)
        ink.style = Paint.Style.FILL
        // Keep the pale hands legible when crossing the moon, numerals or one another.
        canvas.save()
        canvas.scale(width + 1.7f, length + 3f)
        ink.color = 0xff050916.toInt()
        canvas.drawPath(blade, ink)
        canvas.restore()
        canvas.scale(width, length)
        ink.color = shade
        canvas.drawPath(blade, ink)
        ink.color = light
        canvas.drawPath(facet, ink)
        canvas.restore()
    }

    private val blade = Path().apply {
        moveTo(0f, -1f)
        lineTo(1f, -.67f)
        lineTo(.55f, 0f)
        lineTo(-.55f, 0f)
        lineTo(-1f, -.67f)
        close()
    }
    private val facet = Path().apply {
        moveTo(0f, -1f)
        lineTo(0f, 0f)
        lineTo(-.55f, 0f)
        lineTo(-1f, -.67f)
        close()
    }
}
