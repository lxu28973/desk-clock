package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.View
import org.shredzone.commons.suncalc.SunPosition
import org.shredzone.commons.suncalc.SunTimes
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Date

class SkyView(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val curve = Path()
    private val altitudes = FloatArray(97)
    private var start: ZonedDateTime? = null
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var daySeconds = 86400L
    private var progress = 0f
    private var altitude = 0f
    private var riseLabel = ""
    private var setLabel = ""

    fun update(now: ZonedDateTime, latitude: Double, longitude: Double) {
        val midnight = now.toLocalDate().atStartOfDay(now.zone)
        if (midnight != start || lat != latitude || lon != longitude) {
            start = midnight
            lat = latitude
            lon = longitude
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
        val inset = 20 * dp
        fun x(fraction: Float) = inset + (width - 2 * inset) * fraction
        val horizon = height * 0.41f
        fun y(angle: Float) = horizon - height * 0.34f * angle / 90f

        paint.strokeWidth = dp
        paint.color = 0xff383025.toInt()
        canvas.drawLine(inset, horizon, width - inset, horizon, paint)
        curve.rewind()
        curve.moveTo(x(0f), y(altitudes.first()))
        for (i in 1..altitudes.lastIndex) {
            curve.lineTo(x(i.toFloat() / altitudes.lastIndex), y(altitudes[i]))
        }
        paint.color = 0xff55402b.toInt()
        paint.style = Paint.Style.STROKE
        canvas.drawPath(curve, paint)
        paint.style = Paint.Style.FILL

        canvas.save()
        canvas.translate(x(progress), y(altitude))
        paint.color = if (altitude >= 0) 0xffe5a74d.toInt() else 0xff705538.toInt()
        canvas.drawCircle(0f, 0f, 5 * dp, paint)
        repeat(8) {
            canvas.drawLine(0f, 7 * dp, 0f, 10 * dp, paint)
            canvas.rotate(45f)
        }
        canvas.restore()
        paint.textSize = 14 * dp
        paint.color = 0xffc4ac88.toInt()
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(riseLabel, inset, 25 * dp, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(setLabel, width - inset, 25 * dp, paint)
    }
}
