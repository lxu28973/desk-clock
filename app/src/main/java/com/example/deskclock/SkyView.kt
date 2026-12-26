package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.text.format.DateFormat
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import org.shredzone.commons.suncalc.SunPosition
import org.shredzone.commons.suncalc.SunTimes
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Date

class SkyView(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val iconSpace = 31 * dp
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val riseLabel = context.getString(R.string.sunrise)
    private val setLabel = context.getString(R.string.sunset)
    private val timeSize = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, 17f, resources.displayMetrics
    ).coerceAtMost(19 * dp)
    private val secondary = context.getColor(R.color.secondary)
    private val gold = context.getColor(R.color.accent)
    private val track = context.getColor(R.color.sun_track)
    private val horizon = context.getColor(R.color.horizon)
    private val core = context.getColor(R.color.sun_core)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 13 * dp, context.getColor(R.color.sun_halo),
            android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }
    private val curve = Path()
    private val scenery = Horizon()
    private val moon = CelestialMoon()
    private val altitudes = FloatArray(97)
    private var start: ZonedDateTime? = null
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var daySeconds = 86400L
    private var progress = 0f
    private var altitude = 0f
    private var use24h = false
    private var riseTime = ""
    private var setTime = ""
    private var riseProgress: Float? = null
    private var setProgress: Float? = null
    val isDaylight get() = altitude >= 0f

    fun update(now: ZonedDateTime, latitude: Double, longitude: Double) {
        val midnight = now.toLocalDate().atStartOfDay(now.zone)
        val is24h = DateFormat.is24HourFormat(context)
        if (midnight != start || lat != latitude || lon != longitude || is24h != use24h) {
            start = midnight
            lat = latitude
            lon = longitude
            use24h = is24h
            val tomorrow = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            val duration = Duration.between(midnight, tomorrow)
            daySeconds = duration.seconds
            for (i in altitudes.indices) {
                altitudes[i] = elevation(midnight.plusSeconds(daySeconds * i / altitudes.lastIndex))
            }
            val events = SunTimes.compute().on(midnight).at(lat, lon).limit(duration).execute()
            val format = DateFormat.getTimeFormat(context)
            fun label(time: ZonedDateTime?) = time?.let { format.format(Date.from(it.toInstant())) } ?: "—"
            riseTime = label(events.rise)
            setTime = label(events.set)
            riseProgress = events.rise?.let { fraction(midnight, it) }
            setProgress = events.set?.let { fraction(midnight, it) }
            contentDescription = "$riseLabel $riseTime   $setLabel $setTime"
        }
        progress = fraction(midnight, now)
        altitude = elevation(now)
        if (!isDaylight) moon.update(now, latitude)
        invalidate()
    }

    private fun fraction(start: ZonedDateTime, time: ZonedDateTime) =
        Duration.between(start, time).seconds.toFloat() / daySeconds

    // 日出日落指日面上缘穿过地平线，几何太阳中心约在 −0.83°。
    private fun elevation(time: ZonedDateTime) =
        (SunPosition.compute().on(time).at(lat, lon).execute().trueAltitude + 0.83).toFloat()

    private fun drawEvent(canvas: Canvas, x: Float, mid: Float, rising: Boolean, size: Float, icon: Boolean) {
        val direction = if (rising) 1 else -1
        if (icon) {
            canvas.save()
            canvas.translate(x + direction * 11 * dp, mid)
            canvas.scale(dp, dp)
            paint.color = gold
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.35f
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(-10f, 5f, 10f, 5f, paint)
            canvas.drawLine(-6f, 8f, 6f, 8f, paint)
            canvas.drawArc(-6f, -1f, 6f, 11f, 180f, 180f, false, paint)
            canvas.drawLine(-9f, -2f, -7f, 0f, paint)
            canvas.drawLine(9f, -2f, 7f, 0f, paint)
            canvas.translate(0f, -7f)
            canvas.scale(1f, direction.toFloat())
            canvas.drawLine(0f, -3f, 0f, 3f, paint)
            canvas.drawLine(-3f, 0f, 0f, -3f, paint)
            canvas.drawLine(3f, 0f, 0f, -3f, paint)
            canvas.restore()
        }
        val start = if (icon) x + direction * iconSpace else x
        paint.textAlign = if (rising) Paint.Align.LEFT else Paint.Align.RIGHT
        paint.style = Paint.Style.FILL
        paint.color = secondary
        paint.textSize = size * 0.72f
        canvas.drawText(if (rising) riseLabel else setLabel, start, mid - size * 0.27f, paint)
        paint.color = gold
        paint.textSize = size
        canvas.drawText(if (rising) riseTime else setTime, start, mid + size * 0.84f, paint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (start == null) return
        val mid = (height + paddingTop - paddingBottom) * 0.5f
        val available = (width - paddingLeft - paddingRight).toFloat()
        if (available <= 0f) return

        // 长时间格式先收起图标，两端仍保留等宽的文字区域。
        paint.textSize = timeSize * 0.72f
        val captions = maxOf(paint.measureText(riseLabel), paint.measureText(setLabel))
        paint.textSize = timeSize
        val natural = maxOf(captions, paint.measureText(riseTime), paint.measureText(setTime))
        val maxWidth = (available / 2 - minOf(52 * dp, available * 0.17f)).coerceAtLeast(1f)
        val icon = natural + iconSpace <= maxWidth
        val labelEnd = minOf(natural, maxWidth) + if (icon) iconSpace else 0f
        val size = timeSize * minOf(1f, maxWidth / natural)
        drawEvent(canvas, paddingLeft.toFloat(), mid, true, size, icon)
        drawEvent(canvas, (width - paddingRight).toFloat(), mid, false, size, icon)
        val inset = labelEnd + minOf(16 * dp, (available / 2 - labelEnd) / 4)
        val span = available - 2 * inset
        if (span < 56 * dp) return
        val left = paddingLeft + inset
        val amplitude = (height - paddingTop - paddingBottom) / 2f - 8 * dp
        fun x(fraction: Float) = left + span * fraction
        fun y(angle: Float) = mid - amplitude * angle / 90f

        scenery.draw(canvas, left, mid, span, amplitude + 4 * dp, isDaylight, progress, dp)
        if (!isDaylight && span >= 100 * dp) {
            // The moon is a phase icon, separate from the solar altitude marker.
            moon.draw(canvas, x(.16f), mid - amplitude * .77f, 6.8f * dp)
        }
        paint.strokeWidth = 0.75f * dp
        paint.color = horizon
        canvas.drawLine(left, mid, left + span, mid, paint)
        if (span >= 200 * dp) {
            for (hour in 1..23) {
                val tick = x(hour / 24f)
                val h = (if (hour % 6 == 0) 3f else 1.4f) * dp
                canvas.drawLine(tick, mid - h, tick, mid + h, paint)
            }
        }
        curve.rewind()
        curve.moveTo(left, y(altitudes.first()))
        for (i in 1..altitudes.lastIndex) {
            curve.lineTo(x(i.toFloat() / altitudes.lastIndex), y(altitudes[i]))
        }
        paint.style = Paint.Style.STROKE
        paint.color = track
        paint.strokeWidth = 1.25f * dp
        canvas.drawPath(curve, paint)
        // 地平线上方只点亮已经过的白昼，圆点标记当前太阳位置。
        canvas.save()
        canvas.clipRect(left, 0f, x(progress), mid)
        paint.color = gold
        canvas.drawPath(curve, paint)
        canvas.restore()
        paint.style = Paint.Style.FILL
        fun marker(fraction: Float) {
            paint.color = if (fraction <= progress) gold else secondary
            canvas.drawCircle(x(fraction), mid, 1.8f * dp, paint)
        }
        riseProgress?.let { marker(it) }
        setProgress?.let { marker(it) }
        canvas.save()
        canvas.translate(x(progress), y(altitude))
        if (isDaylight) {
            canvas.drawCircle(0f, 0f, 13 * dp, halo)
            paint.color = core
            canvas.drawCircle(0f, 0f, 4.3f * dp, paint)
        } else {
            paint.color = gold
            canvas.drawCircle(0f, 0f, 3.2f * dp, paint)
            paint.color = android.graphics.Color.BLACK
            canvas.drawCircle(0f, 0f, 1.7f * dp, paint)
        }
        canvas.restore()
    }
}
