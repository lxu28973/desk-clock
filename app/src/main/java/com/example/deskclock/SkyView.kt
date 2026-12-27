package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.format.DateFormat
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import org.shredzone.commons.suncalc.SunPosition
import org.shredzone.commons.suncalc.SunTimes
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Date
import kotlin.math.roundToInt

class SkyView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val iconSpace = 26 * dp
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val riseLabel = context.getString(R.string.sunrise)
    private val setLabel = context.getString(R.string.sunset)
    private val timeSize = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, 16f, resources.displayMetrics
    ).coerceAtMost(19 * dp)
    private val secondary = context.getColor(R.color.secondary)
    private val gold = context.getColor(R.color.accent)
    private val track = context.getColor(R.color.sun_track)
    private val horizon = context.getColor(R.color.horizon)
    private val core = context.getColor(R.color.sun_core)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 15 * dp,
            intArrayOf(0xEEFFE2A4.toInt(), 0x73E9B460, 0x2EE89437, 0x00E48A24),
            floatArrayOf(0f, .26f, .60f, 1f), Shader.TileMode.CLAMP)
    }
    private val sunlight = RadialGradient(-dp, -1.5f * dp, 6f * dp,
        intArrayOf(0xFFFFFCE3.toInt(), core, gold), null, Shader.TileMode.CLAMP)
    private val edges = Matrix()
    private val bounds = RectF()
    private val ticks = FloatArray(23 * 4)
    private fun softened(color: Int) = LinearGradient(0f, 0f, 1f, 0f,
        intArrayOf(color and 0xffffff, color, color, color and 0xffffff),
        floatArrayOf(0f, .095f, .905f, 1f), Shader.TileMode.CLAMP)
    private val pathInk = softened(ColorUtils.blendARGB(track, gold, .30f))
    private val horizonInk = softened(horizon)
    private val lakePath = softened(0xffbca98e.toInt())
    private val lakeHorizon = softened(0x99baa98e.toInt())
    private val daylightInk = LinearGradient(0f, 0f, 0f, 1f,
        0x46ffce83, 0x00ffce83, Shader.TileMode.CLAMP)
    private val curve = Path()
    private val daylight = Path()
    private val scenery by lazy { Horizon() }
    var hasLandscape = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var powerSaving = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private val moon = CelestialMoon()
    private val altitudes = FloatArray(97)
    private var start: ZonedDateTime? = null
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var daySeconds = 86400L
    private var progress = 0f
    private var altitude = 0f
    private var moonX = .16f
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
            bounds.setEmpty()
            // Keep the phase icon clear of the solar arc even for a site in another time zone.
            val side = (.16f * altitudes.lastIndex).roundToInt()
            moonX = if (altitudes[side] > 15f && altitudes[altitudes.lastIndex - side] < altitudes[side]) .84f else .16f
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
            canvas.withTranslation(x + direction * 9 * dp, mid) {
                scale(.83f * dp, .83f * dp)
                paint.style = Paint.Style.FILL
                paint.color = 0x1CEEC795
                drawArc(-6f, -1f, 6f, 11f, 180f, 180f, true, paint)
                paint.color = if (hasLandscape) gold else 0xffb7a080.toInt()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.35f
                paint.strokeCap = Paint.Cap.ROUND
                drawLine(-10f, 5f, 10f, 5f, paint)
                paint.strokeWidth = 1f
                drawLine(-6f, 8f, 6f, 8f, paint)
                paint.strokeWidth = 1.35f
                drawArc(-6f, -1f, 6f, 11f, 180f, 180f, false, paint)
                drawLine(-9f, -2f, -7f, 0f, paint)
                drawLine(9f, -2f, 7f, 0f, paint)
                translate(0f, -7f)
                scale(1f, direction.toFloat())
                drawLine(0f, -3f, 0f, 3f, paint)
                drawLine(-3f, 0f, 0f, -3f, paint)
                drawLine(3f, 0f, 0f, -3f, paint)
            }
        }
        val start = if (icon) x + direction * iconSpace else x
        paint.textAlign = if (rising) Paint.Align.LEFT else Paint.Align.RIGHT
        paint.style = Paint.Style.FILL
        if (hasLandscape) paint.setShadowLayer(1.7f * dp, 0f, .6f * dp, 0xdd000000.toInt())
        paint.color = if (hasLandscape) 0xffd2c7b7.toInt() else secondary
        paint.textSize = size * 0.72f
        canvas.drawText(if (rising) riseLabel else setLabel, start, mid - size * 0.27f, paint)
        paint.color = 0xffe1dcd2.toInt()
        paint.textSize = size
        canvas.drawText(if (rising) riseTime else setTime, start, mid + size * 0.84f, paint)
        if (hasLandscape) paint.clearShadowLayer()
    }

    // Only the marker and the illuminated portion move on a minute tick.
    private fun prepareChart(left: Float, mid: Float, span: Float, amplitude: Float) {
        if (bounds.left == left && bounds.right == left + span &&
            bounds.top == mid - amplitude && bounds.bottom == mid + amplitude) return
        bounds.set(left, mid - amplitude, left + span, mid + amplitude)
        edges.setScale(span, 1f)
        edges.postTranslate(left, 0f)
        pathInk.setLocalMatrix(edges)
        horizonInk.setLocalMatrix(edges)
        lakePath.setLocalMatrix(edges)
        lakeHorizon.setLocalMatrix(edges)
        edges.setScale(1f, amplitude)
        edges.postTranslate(0f, mid - amplitude)
        daylightInk.setLocalMatrix(edges)
        curve.rewind()
        curve.moveTo(left, mid - amplitude * altitudes.first() / 90f)
        for (i in 1..altitudes.lastIndex) {
            curve.lineTo(left + span * i / altitudes.lastIndex, mid - amplitude * altitudes[i] / 90f)
        }
        // Close on the horizon, including days when the sun is already up at midnight.
        daylight.set(curve)
        daylight.lineTo(left + span, mid)
        daylight.lineTo(left, mid)
        daylight.close()
        for (hour in 1..23) {
            val x = left + span * hour / 24f
            val h = (if (hour % 6 == 0) 3f else 1.4f) * dp
            val i = (hour - 1) * 4
            ticks[i] = x
            ticks[i + 1] = mid - h
            ticks[i + 2] = x
            ticks[i + 3] = mid + h
        }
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
        val icon = !powerSaving && available >= 420 * dp && natural + iconSpace <= maxWidth
        val labelEnd = minOf(natural, maxWidth) + if (icon) iconSpace else 0f
        val size = timeSize * minOf(1f, maxWidth / natural)
        drawEvent(canvas, paddingLeft.toFloat(), mid, true, size, icon)
        drawEvent(canvas, (width - paddingRight).toFloat(), mid, false, size, icon)
        val inset = labelEnd + minOf(16 * dp, (available / 2 - labelEnd) / 4)
        val span = available - 2 * inset
        if (span < 56 * dp) return
        val left = paddingLeft + inset
        val amplitude = (height - paddingTop - paddingBottom) / 2f - 8 * dp
        if (amplitude <= 0f) return
        fun x(fraction: Float) = left + span * fraction
        fun y(angle: Float) = mid - amplitude * angle / 90f

        prepareChart(left, mid, span, amplitude)
        if (!hasLandscape && !powerSaving && span >= 145 * dp) {
            scenery.draw(canvas, left, mid, span, amplitude + 4 * dp, isDaylight, if (isDaylight) progress else moonX, dp)
        }
        if (!hasLandscape && !isDaylight) {
            // The moon is a phase icon, separate from the solar altitude marker.
            moon.draw(canvas, x(moonX), mid - amplitude * .77f, minOf(6.8f * dp, span * .068f))
        }
        if (hasLandscape && !powerSaving) {
            canvas.withClip(left, 0f, x(progress), mid) {
                paint.shader = daylightInk
                drawPath(daylight, paint)
            }
        }
        paint.strokeWidth = (if (hasLandscape) .8f else .6f) * dp
        paint.shader = if (hasLandscape) lakeHorizon else horizonInk
        canvas.drawLine(left, mid, left + span, mid, paint)
        if (span >= 200 * dp) canvas.drawLines(ticks, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.color = 0x82000000.toInt()
        paint.strokeWidth = 2.4f * dp
        canvas.drawPath(curve, paint)
        paint.shader = if (hasLandscape) lakePath else pathInk
        paint.alpha = 255
        paint.strokeWidth = (if (hasLandscape) 1.15f else 1f) * dp
        canvas.drawPath(curve, paint)
        // 地平线上方只点亮已经过的白昼，圆点标记当前太阳位置。
        canvas.withClip(left, 0f, x(progress), mid) {
            paint.shader = null
            paint.color = gold
            drawPath(curve, paint)
        }
        paint.style = Paint.Style.FILL
        fun marker(fraction: Float) {
            paint.color = 0xAA110D07.toInt()
            canvas.drawCircle(x(fraction), mid, (if (hasLandscape) 3.4f else 2.7f) * dp, paint)
            paint.color = if (fraction <= progress) gold else secondary
            canvas.drawCircle(x(fraction), mid, (if (hasLandscape) 2.3f else 1.8f) * dp, paint)
            if (hasLandscape && fraction > progress) {
                paint.color = 0xff201b19.toInt()
                canvas.drawCircle(x(fraction), mid, 1.15f * dp, paint)
            }
        }
        riseProgress?.let { marker(it) }
        setProgress?.let { marker(it) }
        canvas.withTranslation(x(progress), y(altitude)) {
            val light = smooth(-1.2f, 1.2f, altitude)
            if (!powerSaving && light > 0f) {
                halo.alpha = (255 * light).toInt()
                drawCircle(0f, 0f, 15 * dp, halo)
            }
            paint.color = gold
            drawCircle(0f, 0f, (3.2f + .8f * light) * dp, paint)
            paint.color = android.graphics.Color.BLACK
            drawCircle(0f, 0f, 1.7f * dp * (1f - light), paint)
            paint.shader = sunlight
            paint.alpha = (255 * light).toInt()
            drawCircle(0f, 0f, 4f * dp, paint)
            paint.alpha = 255
            paint.shader = null
        }
    }
}
