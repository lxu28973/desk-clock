package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelSize = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, 15f, resources.displayMetrics
    )
    private val gold = context.getColor(R.color.accent)
    private val track = context.getColor(R.color.sun_track)
    private val horizon = context.getColor(R.color.horizon)
    private val halo = context.getColor(R.color.sun_halo)
    private val core = context.getColor(R.color.sun_core)
    private val curve = Path()
    private val altitudes = FloatArray(97)
    private var start: ZonedDateTime? = null
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var daySeconds = 86400L
    private var progress = 0f
    private var altitude = 0f
    private var use24h = false
    private var riseLabel = ""
    private var setLabel = ""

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
            riseLabel = context.getString(R.string.sunrise, label(events.rise))
            setLabel = context.getString(R.string.sunset, label(events.set))
            contentDescription = "$riseLabel   $setLabel"
        }
        progress = Duration.between(midnight, now).seconds.toFloat() / daySeconds
        altitude = elevation(now)
        invalidate()
    }

    // 日出日落指日面上缘穿过地平线，几何太阳中心约在 −0.83°。
    private fun elevation(time: ZonedDateTime) =
        (SunPosition.compute().on(time).at(lat, lon).execute().trueAltitude + 0.83).toFloat()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (start == null) return
        val mid = (height + paddingTop - paddingBottom) * 0.5f
        val available = (width - paddingLeft - paddingRight).toFloat()
        if (available <= 0f) return

        // 两侧等宽，长时间格式先缩小标签，极窄时优先保留日出日落时间。
        paint.textSize = minOf(labelSize, 18 * dp)
        val natural = maxOf(paint.measureText(riseLabel), paint.measureText(setLabel))
        val labelWidth = if (available >= 264 * dp) (available - 96 * dp) / 2 else available / 2 - 4 * dp
        paint.textSize *= minOf(1f, labelWidth.coerceAtLeast(1f) / natural)
        val baseline = mid - (paint.ascent() + paint.descent()) / 2
        paint.style = Paint.Style.FILL
        paint.color = gold
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(riseLabel, paddingLeft.toFloat(), baseline, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(setLabel, (width - paddingRight).toFloat(), baseline, paint)

        val labelEnd = maxOf(paint.measureText(riseLabel), paint.measureText(setLabel))
        val inset = labelEnd + minOf(16 * dp, (available / 2 - labelEnd) / 4)
        val span = available - 2 * inset
        if (span < 56 * dp) return
        val left = paddingLeft + inset
        val amplitude = (height - paddingTop - paddingBottom) / 2f - 8 * dp
        fun x(fraction: Float) = left + span * fraction
        fun y(angle: Float) = mid - amplitude * angle / 90f

        paint.strokeWidth = dp
        paint.color = horizon
        canvas.drawLine(left, mid, left + span, mid, paint)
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
        paint.color = halo
        canvas.drawCircle(x(progress), y(altitude), 8f * dp, paint)
        paint.color = core
        canvas.drawCircle(x(progress), y(altitude), 4f * dp, paint)
    }
}
