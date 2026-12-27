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
import java.time.Instant
import java.time.ZoneOffset

/** A miniature daylight map. Equal intervals represent elapsed time, even on 23- and 25-hour days. */
internal class DayScale(
    private val density: Float, start: Long, end: Long, latitude: Double, longitude: Double
) : Drawable() {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ticks = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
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
        for (i in 0..24) {
            val x = bounds.left + i * bounds.width() / 24f
            ticks.color = if (i % 6 == 0) 0xffaa9c84.toInt() else 0xff575657.toInt()
            canvas.drawLine(x, y + density * 6, x, y + density * (if (i % 6 == 0) 11 else 8), ticks)
        }
    }

    override fun setAlpha(alpha: Int) { track.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { track.colorFilter = filter }
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
