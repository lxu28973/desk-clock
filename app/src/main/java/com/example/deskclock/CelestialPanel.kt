package com.example.deskclock

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.withTranslation
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.text.scale
import org.shredzone.commons.suncalc.MoonPhase
import java.text.NumberFormat
import java.time.ZonedDateTime
import java.util.Date
import java.util.TimeZone
import kotlin.math.roundToInt

@android.annotation.SuppressLint("ViewConstructor") // Only created in code with live data.
internal class CelestialPanel @JvmOverloads constructor(
    context: Context,
    private val latitude: Double,
    private val longitude: Double,
    now: ZonedDateTime? = null
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val compact = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private fun dp(value: Int) = (value * density).roundToInt()
    private val gold = context.getColor(R.color.accent)
    private val white = context.getColor(R.color.time)
    private val secondary = context.getColor(R.color.secondary)
    private val moon = CelestialMoon()
    private val live = now == null
    private var day: CelestialDay
    private var progress = 0f
    private val image = MoonPortrait(context, moon)
    private val track = DaylightTrack(context)
    private val phase = label(16, gold)
    private val illumination = label(if (compact) 28 else 33, white).apply {
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val moonRise = label(16)
    private val moonSet = label(16)
    private val next = label(17, white)
    private val remaining = label(19, gold)
    private val sunrise = label(16)
    private val sunset = label(16)
    private val daylight = label(15)
    private val noon = label(15)

    init {
        orientation = VERTICAL
        val caption = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(phase)
            addView(illumination)
            addView(label(13, secondary).apply { setText(R.string.lunar_illuminated) })
        }
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(image, LayoutParams(0, dp(if (compact) 78 else 114), .48f))
            addView(caption, LayoutParams(0, LayoutParams.WRAP_CONTENT, .52f))
        })
        row(moonRise, moonSet, if (compact) 6 else 9)
        addView(View(context).apply { setBackgroundColor(context.getColor(R.color.horizon)) },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(if (compact) 10 else 18) })
        row(next, remaining, if (compact) 8 else 16)
        addView(track, LayoutParams(LayoutParams.MATCH_PARENT, dp(if (compact) 24 else 36)))
        row(sunrise, sunset, 0)
        row(daylight, noon, if (compact) 6 else 10)
        val initial = now ?: ZonedDateTime.now()
        day = CelestialDay(initial, latitude, longitude)
        refresh(initial)
    }

    private fun label(size: Int, tint: Int = white) = TextView(context).apply {
        textSize = size.toFloat()
        setTextColor(tint)
        includeFontPadding = false
    }

    private fun row(left: TextView, right: TextView, gap: Int) {
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(gap), 0, 0)
            right.gravity = Gravity.END
            addView(left, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(right, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        })
    }

    private fun duration(minutes: Long) = if (minutes < 60) context.getString(R.string.solar_minutes, minutes)
        else context.getString(R.string.solar_duration, minutes / 60, minutes % 60)

    private fun refresh(now: ZonedDateTime) {
        if (now !in day) day = CelestialDay(now, latitude, longitude)
        moon.update(now, latitude)
        image.invalidate()
        phase.setText(when (moon.phase) {
            MoonPhase.Phase.NEW_MOON -> R.string.lunar_new
            MoonPhase.Phase.WAXING_CRESCENT -> R.string.lunar_waxing_crescent
            MoonPhase.Phase.FIRST_QUARTER -> R.string.lunar_first_quarter
            MoonPhase.Phase.WAXING_GIBBOUS -> R.string.lunar_waxing_gibbous
            MoonPhase.Phase.FULL_MOON -> R.string.lunar_full
            MoonPhase.Phase.WANING_GIBBOUS -> R.string.lunar_waning_gibbous
            MoonPhase.Phase.LAST_QUARTER -> R.string.lunar_last_quarter
            MoonPhase.Phase.WANING_CRESCENT -> R.string.lunar_waning_crescent
        })
        illumination.text = NumberFormat.getPercentInstance(resources.configuration.locales[0]).apply {
            maximumFractionDigits = 1
        }.format(moon.fraction)
        val clock = DateFormat.getTimeFormat(context).apply { timeZone = TimeZone.getTimeZone(now.zone) }
        fun time(instant: ZonedDateTime?) = instant?.let { clock.format(Date.from(it.toInstant())).replace(' ', ' ') } ?: "—"
        fun stat(title: Int, value: String) = buildSpannedString {
            color(secondary) { scale(.84f) { append(context.getString(title)) } }
            append("  ").append(value)
        }
        val lunar = day.moon
        if (lunar.rise == null && lunar.set == null) {
            moonRise.setText(if (lunar.isAlwaysUp) R.string.lunar_above else R.string.lunar_below)
            moonSet.visibility = GONE
        } else {
            moonRise.text = stat(R.string.lunar_rise, time(lunar.rise))
            moonSet.text = stat(R.string.lunar_set, time(lunar.set))
            moonSet.visibility = VISIBLE
        }
        val event = day.nextEvent(now)
        if (event != null) {
            next.setText(if (event.rising) R.string.solar_until_rise else R.string.solar_until_set)
            val minutes = event.minutesFrom(now)
            remaining.text = if (minutes > 0) duration(minutes) else context.getString(R.string.solar_under_minute)
        } else {
            val above = day.daylight.any { (start, end) -> !now.isBefore(start) && now.isBefore(end) }
            next.setText(if (above) R.string.solar_polar_day else R.string.solar_polar_night)
            remaining.text = ""
        }
        progress = day.progress(now)
        track.invalidate()
        sunrise.text = stat(R.string.sunrise, time(day.sun.rise))
        sunset.text = stat(R.string.sunset, time(day.sun.set))
        daylight.text = stat(R.string.solar_daylight, duration(day.daylightMinutes))
        noon.text = stat(R.string.solar_noon, time(day.sun.noon))
    }

    private val tick = object : Runnable {
        override fun run() {
            refresh(ZonedDateTime.now())
            postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000)
        }
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        removeCallbacks(tick)
        if (isVisible && live) tick.run()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private inner class DaylightTrack(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val night = context.getColor(R.color.dial_track)
        private val future = context.getColor(R.color.sun_track)
        private val core = context.getColor(R.color.sun_core)

        override fun onDraw(canvas: Canvas) {
            val x0 = 6f * density
            val span = width - 2f * x0
            val y = height * .5f
            val current = x0 + span * progress
            paint.strokeWidth = 3 * density
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = night
            canvas.drawLine(x0, y, x0 + span, y, paint)
            day.daylight.forEach { (start, end) ->
                val from = x0 + span * day.progress(start)
                val to = x0 + span * day.progress(end)
                paint.color = future
                canvas.drawLine(from, y, to, y, paint)
                if (current > from) {
                    paint.color = gold
                    canvas.drawLine(from, y, minOf(current, to), y, paint)
                }
            }
            paint.color = 0x35FFD078
            canvas.drawCircle(current, y, 7 * density, paint)
            paint.color = core
            canvas.drawCircle(current, y, 3.8f * density, paint)
        }
    }
}

@android.annotation.SuppressLint("ViewConstructor") // Only created in code with live data.
private class MoonPortrait(context: Context, private val moon: CelestialMoon) : View(context) {
    private val star = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.accent) }
    private val glint = Path().apply {
        moveTo(0f, -125f)
        quadTo(9f, -8f, 100f, 0f)
        quadTo(9f, 8f, 0f, 125f)
        quadTo(-9f, 8f, -100f, 0f)
        quadTo(-9f, -8f, 0f, -125f)
    }
    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) * .36f
        val x = width * .46f
        val y = height * .5f
        moon.draw(canvas, x, y, r)
        fun sparkle(u: Float, v: Float, size: Float) {
            canvas.withTranslation(x + u * r, y + v * r) {
                scale(size * r / 100, size * r / 100)
                drawPath(glint, star)
            }
        }
        sparkle(.99f, -.85f, .115f)
        sparkle(-1.08f, .73f, .09f)
        canvas.drawCircle(x - .89f * r, y - .94f * r, r * .022f, star)
        canvas.drawCircle(x + 1.14f * r, y + .53f * r, r * .025f, star)
    }
}
