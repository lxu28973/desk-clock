package com.example.deskclock

import android.animation.ValueAnimator
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.core.graphics.withTranslation
import java.time.ZonedDateTime
import kotlin.math.sin

// The studio and the clock share an offline backdrop. Never use it for the weather report.
internal fun sceneIcon(selection: WeatherIcon?, observed: WeatherIcon?) =
    selection ?: observed ?: WeatherIcon.CLEAR

/** The clock supplies the wall time. Uptime advances the sky between clock ticks, including
 * when the seconds display is off. Weather, lighting and particles share one animation. */
internal class WeatherLandscape @JvmOverloads constructor(
    resources: Resources, icon: WeatherIcon, now: ZonedDateTime,
    private var latitude: Double, private var longitude: Double,
    preview: Boolean = false
) : Drawable(), Runnable {
    private val lake = LakeScenery(resources, icon, preview)
    private var shade = 0
    var brightness = 100
        set(value) {
            if (field == value) return
            field = value.coerceIn(25, 100)
            shade = ((100 - field) * 255 / 100) shl 24
            invalidateSelf()
        }
    private val light = LakeLight(resources)
    var split: Boolean
        get() = light.split
        set(value) {
            if (light.split != value) {
                light.split = value
                invalidateSelf()
            }
        }
    private var sky = SkyMotion(latitude, longitude)
    private val viewport = RectF()
    private val layer = Paint()
    private val veil = Paint()
    private val contrast = Paint()
    private val start = SystemClock.uptimeMillis()
    private var anchor = start
    private var wallTime = now.toInstant().toEpochMilli()
    private var epoch = wallTime
    private var running = false
    private var started = false
    private var lastFrame = start
    private var elapsed = 0L
    // A Float loses entire 32 ms frames after several days of continuous use.
    private var seconds = 0.0

    fun update(icon: WeatherIcon, now: ZonedDateTime, lat: Double, lon: Double) {
        if (lat != latitude || lon != longitude) {
            latitude = lat
            longitude = lon
            sky = SkyMotion(lat, lon)
        }
        anchor = SystemClock.uptimeMillis()
        wallTime = now.toInstant().toEpochMilli()
        epoch = wallTime
        if (running) advanceTo(anchor)
        lake.change(icon, elapsed, started && ValueAnimator.areAnimatorsEnabled())
        invalidateSelf()
    }

    fun coverImage() = lake.cover(sky.sample(epoch))

    /** A still frame at any instant, independent of the system's animation speed. */
    fun seek(now: ZonedDateTime, elapsed: Float) {
        epoch = now.toInstant().toEpochMilli()
        seconds = elapsed.toDouble()
        lake.settle()
        invalidateSelf()
    }

    // In the editor only the sky follows the slider. Ripples, rain and fades use real elapsed time.
    fun previewTime(icon: WeatherIcon, instant: Long, uptime: Long, animate: Boolean) {
        epoch = instant
        seconds = (uptime - start) / 1000.0
        lake.change(icon, uptime, animate)
        if (animate) lake.advance(uptime)
        invalidateSelf()
    }

    fun animate(active: Boolean) {
        if (!ValueAnimator.areAnimatorsEnabled()) return stop()
        if (running == active) return
        running = active
        if (running) {
            started = true
            lastFrame = SystemClock.uptimeMillis()
            run()
        } else unscheduleSelf(this)
    }

    // A dialog pauses the visible blend. A stopped activity can start fresh on return.
    fun stop() {
        if (!started) return
        running = false
        started = false
        unscheduleSelf(this)
        lake.settle()
        invalidateSelf()
    }

    private fun advanceTo(uptime: Long) {
        elapsed += uptime - lastFrame
        lastFrame = uptime
        seconds = elapsed / 1000.0
        lake.advance(elapsed)
    }

    override fun run() {
        if (!running) return
        if (!ValueAnimator.areAnimatorsEnabled()) return stop()
        val now = SystemClock.uptimeMillis()
        epoch = wallTime + (now - anchor)
        advanceTo(now)
        invalidateSelf()
        scheduleSelf(this, now + lake.frameDelay)
    }

    override fun onBoundsChange(bounds: Rect) {
        viewport.set(0f, 0f, bounds.width().toFloat(), bounds.height().toFloat())
        if (viewport.isEmpty) return
        val h = viewport.height()
        light.resize(viewport.width(), h)
        val portrait = h > viewport.width()
        // Protect the sun chart and bottom labels, leaving a band of sky for the moving lights.
        veil.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(0x87000000.toInt(), 0x42000000, 0x02000000, 0x12000000, 0x19000000,
                0x10000000, 0x50000000, 0xb0000000.toInt(), 0xc9000000.toInt()),
            if (portrait) floatArrayOf(0f, .07f, .107f, .30f, .52f, .65f, .76f, .87f, 1f)
            else floatArrayOf(0f, .115f, .18f, .34f, .51f, .65f, .71f, .82f, 1f),
            Shader.TileMode.CLAMP)
        contrast.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(0, 0xff000000.toInt(), 0xff000000.toInt(), 0),
            if (portrait) floatArrayOf(.124f, .18f, .53f, .67f)
            else floatArrayOf(.226f, .328f, .52f, .654f), Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (viewport.isEmpty) return
        val w = viewport.width()
        val h = viewport.height()
        val frame = sky.sample(epoch)
        canvas.withTranslation(bounds.left.toFloat(), bounds.top.toFloat()) {
            clipRect(viewport)
            if (layer.alpha != 255 || layer.colorFilter != null) saveLayer(viewport, layer)
            // Small, slow drift for the shoreline and stationary details.
            withTranslation(w * (.006f * sin(.006 * seconds).toFloat() - .007f),
                h * (.006f * sin(.009 * seconds).toFloat() - .007f)) {
                scale(1.014f, 1.014f)
                if (!lake.draw(canvas, viewport, frame)) light.drawSilhouette(canvas)
                val pale = lake[WeatherIcon.SNOW] + lake[WeatherIcon.FOG]
                contrast.alpha = (25f + 62f * (1f - frame.night) + 43f * pale).toInt()
                drawRect(viewport, contrast)
                light.draw(canvas, frame, lake, seconds)
            }
            lake.weather(canvas, w, h, seconds, frame)
            drawRect(viewport, veil)
            if (shade != 0) drawColor(shade)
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
