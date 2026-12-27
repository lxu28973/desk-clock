package com.example.deskclock

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import kotlin.math.roundToInt

/** Crossfade the terrain and weather effects on the same timeline, even if a report changes
 * again mid-fade. The clock keeps only active layers. The editor also reuses small
 * day, dusk and night pictures as the user scrubs back and forth across twilight. */
internal class LakeScenery @JvmOverloads constructor(private val resources: Resources, initial: WeatherIcon, preview: Boolean = false) {
    private val decodeOptions = BitmapFactory.Options().apply { inSampleSize = if (preview) 2 else 1 }
    private val recent = if (preview) LruCache<Int, Bitmap>(3) else null
    private val fadeMillis = if (preview) 650f else 8_000f
    private class Plate(val id: Int) {
        var bitmap: Bitmap? = null
        var weight = 0f
    }

    private class Scene(val icon: WeatherIcon, day: Int, night: Int) {
        val daylight = Plate(day)
        val darkness = Plate(night)
        var weight = 0f
        var previous = 0f
    }

    private val scenes = arrayOf(
        Scene(WeatherIcon.CLEAR, R.drawable.lake_clear, R.drawable.lake_stars),
        Scene(WeatherIcon.PARTLY_CLOUDY, R.drawable.lake_partly, R.drawable.lake_veil),
        Scene(WeatherIcon.CLOUD, R.drawable.lake_cloud, R.drawable.lake_overcast),
        Scene(WeatherIcon.FOG, R.drawable.lake_fog, R.drawable.lake_mist),
        Scene(WeatherIcon.RAIN, R.drawable.lake_rain, R.drawable.lake_shower),
        Scene(WeatherIcon.SNOW, R.drawable.lake_snow, R.drawable.lake_winter),
        Scene(WeatherIcon.STORM, R.drawable.lake_storm, R.drawable.lake_thunder)
    )
    private val twilight = Plate(R.drawable.lake_dusk)
    private val plates = (scenes.flatMap { listOf(it.daylight, it.darkness) } + twilight).toTypedArray()
    private val brush = Paint(Paint.FILTER_BITMAP_FLAG)
    private val precipitation by lazy { Precipitation() }
    private var target = initial
    private var changed: Long? = null

    init { settle() }

    fun settle() {
        changed = null
        for (scene in scenes) scene.weight = if (scene.icon == target) 1f else 0f
    }

    fun change(icon: WeatherIcon, uptime: Long, animated: Boolean) {
        if (icon == target) return
        target = icon
        if (!animated) {
            settle()
            return
        }
        for (scene in scenes) scene.previous = scene.weight
        changed = uptime
    }

    fun advance(uptime: Long) {
        val start = changed ?: return
        val t = smooth(0f, fadeMillis, (uptime - start).toFloat())
        if (t >= 1f) return settle()
        for (scene in scenes) {
            scene.weight = scene.previous * (1f - t) + if (scene.icon == target) t else 0f
        }
    }

    operator fun get(icon: WeatherIcon) = scenes.first { it.icon == icon }.weight
    val clearSky get() = get(WeatherIcon.CLEAR) + .66f * get(WeatherIcon.PARTLY_CLOUDY)
    // Cloud cover has no moving particles or direct reflections. Keep the full
    // animation cadence while weather is blending, and for every wet scene.
    val frameDelay get() = when {
        wet > 0f -> 32L
        changed != null || clearSky > 0f -> 50L
        target == WeatherIcon.FOG -> 100L
        else -> 200L
    }
    val wet get() = get(WeatherIcon.RAIN) + get(WeatherIcon.STORM) + get(WeatherIcon.SNOW)

    private fun weigh(sky: SkyFrame) {
        twilight.weight = 0f
        for (scene in scenes) {
            val open = scene.icon == WeatherIcon.CLEAR || scene.icon == WeatherIcon.PARTLY_CLOUDY
            scene.daylight.weight = scene.weight * if (open) sky.day else sky.daylight
            scene.darkness.weight = scene.weight * if (open) sky.night else 1f - sky.daylight
            if (open) twilight.weight += scene.weight * sky.dusk
        }
    }

    fun cover(sky: SkyFrame): Int {
        weigh(sky)
        return plates.maxBy { it.weight }.id
    }

    fun draw(canvas: Canvas, viewport: RectF, sky: SkyFrame) {
        weigh(sky)
        // Source-over needs the new contribution relative to everything drawn so far.
        var sum = 0f
        for (plate in plates) {
            val weight = plate.weight
            if (weight < .0001f) {
                plate.bitmap = null
                continue
            }
            val bitmap = plate.bitmap ?: (recent?.get(plate.id)
                ?: BitmapFactory.decodeResource(resources, plate.id, decodeOptions)?.also { recent?.put(plate.id, it) })
                ?.also { plate.bitmap = it } ?: continue
            sum += weight
            brush.alpha = (255f * weight / sum).roundToInt()
            canvas.drawBitmap(bitmap, null, viewport, brush)
        }
    }

    fun weather(canvas: Canvas, w: Float, h: Float, t: Double, sky: SkyFrame) {
        if (wet <= 0f) return
        for (scene in scenes) {
            if (scene.weight > 0f) precipitation.draw(canvas, w, h, scene.icon, t,
                scene.weight * (.76f + .24f * sky.daylight))
        }
    }
}
