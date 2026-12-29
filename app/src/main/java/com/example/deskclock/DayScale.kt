package com.example.deskclock

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils
import org.shredzone.commons.suncalc.SunPosition
import org.shredzone.commons.suncalc.SunTimes
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.ceil

/** A miniature daylight map. Equal intervals represent elapsed time, even on 23- and 25-hour days. */
internal class DayScale(
    private val density: Float, private val start: Long, private val end: Long, latitude: Double, longitude: Double
) : Drawable() {
    private val sun = SunTimes.compute().on(Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC))
        .at(latitude, longitude).limit(Duration.ofMillis(end - start)).execute()
    val sunrise = sun.rise?.toInstant()?.toEpochMilli()?.takeIf { it in start until end }
    val sunset = sun.set?.toInstant()?.toEpochMilli()?.takeIf { it in start until end }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ticks = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val hours = (end - start) / 3_600_000f
    private val lastTick = ceil(hours).toInt()
    private val colors = IntArray(49) { step ->
        val time = Instant.ofEpochMilli(start + (end - start) * step / 48).atZone(ZoneOffset.UTC)
        val altitude = SunPosition.compute().on(time).at(latitude, longitude).execute().trueAltitude.toFloat()
        val blue = ColorUtils.blendARGB(0xff404470.toInt(), 0xffa781a7.toInt(), smooth(-14f, -4f, altitude))
        val dawn = ColorUtils.blendARGB(blue, 0xffffaf6c.toInt(), smooth(-5f, 1f, altitude))
        ColorUtils.blendARGB(dawn, 0xffffe1a9.toInt(), smooth(1f, 22f, altitude))
    }

    override fun onBoundsChange(bounds: Rect) {
        if (!bounds.isEmpty) track.shader = LinearGradient(bounds.left.toFloat(), 0f, bounds.right.toFloat(),
            0f, colors, null, Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        val y = bounds.exactCenterY()
        val radius = density * 2f
        canvas.drawRoundRect(bounds.left.toFloat(), y - radius, bounds.right.toFloat(), y + radius,
            radius, radius, track)
        ticks.strokeWidth = density
        for (i in 0..lastTick) {
            // Finish at local midnight, including zones with a half-hour DST change.
            val x = bounds.left + (i / hours).coerceAtMost(1f) * bounds.width()
            val major = i % 6 == 0 || i == lastTick
            ticks.color = if (major) 0xffaa9c84.toInt() else 0xff575657.toInt()
            canvas.drawLine(x, y + density * 6, x, y + density * (if (major) 11 else 8), ticks)
        }
        sunrise?.let { mark(canvas, it, y) }
        sunset?.let { mark(canvas, it, y) }
    }

    private fun mark(canvas: Canvas, instant: Long, y: Float) {
        val x = bounds.left + bounds.width() * ((instant - start).toFloat() / (end - start))
        ticks.color = 0xff392a23.toInt()
        canvas.drawCircle(x, y, density * 4, ticks)
        ticks.color = 0xffffdfa7.toInt()
        canvas.drawCircle(x, y, density * 2.5f, ticks)
    }

    override fun setAlpha(alpha: Int) { track.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { track.colorFilter = filter }
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
