package com.example.deskclock

import android.animation.ValueAnimator
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import java.time.ZonedDateTime
import kotlin.math.sin
import kotlin.random.Random

/** One landscape is resident at a time. Portrait has its own composition and light positions. */
internal class WeatherLandscape(
    resources: Resources,
    val picture: Int,
    private val icon: WeatherIcon,
    private val night: Boolean
) : Drawable(), Runnable {
    companion object {
        fun pictureFor(icon: WeatherIcon, daylight: Boolean, twilight: Boolean): Int = when (icon) {
            WeatherIcon.CLEAR -> when {
                twilight -> R.drawable.lake_dusk
                daylight -> R.drawable.lake_clear
                else -> R.drawable.lake_stars
            }
            WeatherIcon.PARTLY_CLOUDY -> when {
                twilight -> R.drawable.lake_dusk
                daylight -> R.drawable.lake_partly
                else -> R.drawable.lake_veil
            }
            WeatherIcon.CLOUD -> if (daylight) R.drawable.lake_cloud else R.drawable.lake_overcast
            WeatherIcon.FOG -> if (daylight) R.drawable.lake_fog else R.drawable.lake_mist
            WeatherIcon.RAIN -> if (daylight) R.drawable.lake_rain else R.drawable.lake_shower
            WeatherIcon.SNOW -> if (daylight) R.drawable.lake_snow else R.drawable.lake_winter
            WeatherIcon.STORM -> if (daylight) R.drawable.lake_storm else R.drawable.lake_thunder
        }
    }

    private val bitmap = BitmapFactory.decodeResource(resources, picture)
    private val portrait = bitmap.height > bitmap.width
    private val dusk = picture == R.drawable.lake_dusk
    private val sunny = icon == WeatherIcon.CLEAR || icon == WeatherIcon.PARTLY_CLOUDY
    private val moon = if (night && sunny && !dusk) CelestialMoon() else null
    private val lightX = if (portrait) .918f else if (dusk) .902f else .871f
    private val lightY = if (portrait) (if (dusk) .267f else .205f) else (if (dusk) .272f else .245f)
    private val cabinX = if (portrait) .086f else .07f
    private val precipitation = when (icon) {
        WeatherIcon.RAIN, WeatherIcon.SNOW, WeatherIcon.STORM -> Precipitation()
        else -> null
    }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val layer = Paint()
    private var moonInDial = false
    private val veil = Paint()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val mist = RadialGradient(0f, 0f, 1f, 0xffd5deea.toInt(), 0x00c7d7e4, Shader.TileMode.CLAMP)
    private val viewport = RectF()
    private val start = SystemClock.uptimeMillis()
    private var running = false
    private var seconds = 0f

    fun updateMoon(now: ZonedDateTime, latitude: Double, inDial: Boolean) {
        moonInDial = inDial
        moon?.update(now, latitude) ?: return
        invalidateSelf()
    }

    fun animate(active: Boolean) {
        val enabled = active && ValueAnimator.areAnimatorsEnabled()
        if (running == enabled) return
        running = enabled
        if (running) run() else unscheduleSelf(this)
    }

    override fun run() {
        if (!running) return
        val now = SystemClock.uptimeMillis()
        seconds = (now - start) / 1000f
        invalidateSelf()
        scheduleSelf(this, now + if (precipitation == null) 50L else 32L)
    }

    override fun onBoundsChange(bounds: Rect) {
        viewport.set(0f, 0f, bounds.width().toFloat(), bounds.height().toFloat())
        if (viewport.isEmpty) return
        // Preserve the light on the lakeshore while shading the sun chart, time and weather strip.
        val middle = when {
            night && !dusk -> 0x26000000
            icon == WeatherIcon.SNOW || icon == WeatherIcon.FOG -> 0x87000000.toInt()
            else -> 0x5c000000
        }
        veil.shader = LinearGradient(0f, 0f, 0f, viewport.height(),
            intArrayOf(0x87000000.toInt(), 0x48000000, 0x0c000000, middle, middle, 0x19000000,
                0x55000000, 0xb0000000.toInt(), 0xc9000000.toInt()),
            if (portrait) floatArrayOf(0f, .08f, .135f, .30f, .52f, .65f, .76f, .87f, 1f)
            else floatArrayOf(0f, .12f, .22f, .34f, .51f, .65f, .71f, .82f, 1f),
            Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (viewport.isEmpty) return
        val w = viewport.width()
        val h = viewport.height()
        val unit = minOf(w, h) / 720f
        val t = seconds
        val save = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.clipRect(viewport)
        if (layer.alpha != 255 || layer.colorFilter != null) canvas.saveLayer(viewport, layer)
        canvas.save()
        // A very slow pan keeps bright details moving with respect to the screen.
        canvas.translate(w * (.011f * sin(.014f * t) - .012f), h * (.011f * sin(.021f * t) - .012f))
        canvas.scale(1.024f, 1.024f)
        canvas.drawBitmap(bitmap, null, viewport, paint)
        if (moon != null) {
            stars(canvas, w, h, unit, t)
            if (!moonInDial) moon.draw(canvas, w * lightX, h * lightY, unit * 24f)
        } else if (sunny) {
            ink.color = if (dusk) 0xffffe3a9.toInt() else 0xfffff3d5.toInt()
            canvas.drawCircle(w * lightX, h * lightY, unit * 18f, ink)
        }
        haze(canvas, w, h, t)
        reflections(canvas, w, h, unit, t)
        canvas.restore()
        precipitation?.draw(canvas, w, h, icon, t, night)
        canvas.drawRect(viewport, veil)
        canvas.restoreToCount(save)
    }

    private fun haze(canvas: Canvas, w: Float, h: Float, t: Float) {
        ink.shader = mist
        val fog = icon == WeatherIcon.FOG
        for (i in 0..6) {
            ink.alpha = if (fog) 78 else if (night) 14 else 23
            val x = w * (.12f + i * .135f + .105f * sin(.072f * t + i * 1.53f))
            val y = h * (.455f + i * .025f + .015f * sin(.11f * t + i))
            canvas.save()
            canvas.translate(x, y)
            canvas.scale(.28f * w, h * (if (fog) .048f else .019f))
            canvas.drawCircle(0f, 0f, 1f, ink)
            canvas.restore()
        }
        ink.shader = null
    }

    private val seeds = Random(311).let { random -> FloatArray(360) { random.nextFloat() } }

    private fun stars(canvas: Canvas, w: Float, h: Float, u: Float, t: Float) {
        ink.color = 0xffe3edff.toInt()
        val count = if (icon == WeatherIcon.CLEAR) 270 else 90
        for (i in 0 until count step 3) {
            val k = seeds[i + 2]
            val x = (.02f + seeds[i] * .96f) * w
            val y = (.02f + seeds[i + 1] * .245f) * h
            ink.alpha = (125 + 108 * sin(t * (.53f + k) + i)).toInt()
            canvas.drawCircle(x, y, u * (.52f + k * .88f), ink)
            if (k > .93f) {
                ink.strokeWidth = u * .72f
                ink.alpha /= 2
                canvas.drawLine(x - 4f * u, y, x + 4f * u, y, ink)
                canvas.drawLine(x, y - 4f * u, x, y + 4f * u, ink)
            }
        }
    }

    private fun reflections(canvas: Canvas, w: Float, h: Float, u: Float, t: Float) {
        for (i in seeds.indices step 3) {
            val cabin = i < 57
            val depth = seeds[i]
            val phase = t * (1.1f + seeds[i + 1]) + i
            val light = sin(phase)
            if (light <= 0f) continue
            val x0 = if (cabin) cabinX else lightX
            val width = if (cabin) .032f else .085f + .10f * depth
            val x = w * (x0 + width * (seeds[i + 2] - .5f) + .004f * sin(phase * .59f))
            val y = h * (.656f + (if (cabin) .086f else .156f) * depth + .002f * sin(phase * .73f))
            val span = u * (1f + 7f * depth) * light
            ink.color = when {
                cabin || dusk -> 0xffffbf76.toInt()
                sunny && moon == null -> 0xffffe3a2.toInt()
                else -> 0xffb1d6ff.toInt()
            }
            ink.alpha = ((if (sunny || cabin) 154 else 62) * light * light).toInt()
            ink.strokeWidth = u * (1f + depth)
            canvas.drawLine(x - span, y, x + span, y, ink)
        }
    }

    override fun setAlpha(alpha: Int) {
        layer.alpha = alpha
        invalidateSelf()
    }

    override fun getAlpha() = layer.alpha
    override fun setColorFilter(filter: ColorFilter?) {
        layer.colorFilter = filter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
