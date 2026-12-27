package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.ReplacementSpan
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import androidx.core.graphics.withTranslation
import androidx.core.text.color
import androidx.core.text.scale
import kotlin.math.ceil

/** Decorative inline symbols. Keep the actual labels and values available to screen readers. */
internal class MetricIconSpan private constructor(pathData: String) : ReplacementSpan() {
    private val shape = PathParser.createPathFromPathData(pathData)

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?) =
        ceil(paint.textSize * 1.39f).toInt()

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int,
                      y: Int, bottom: Int, paint: Paint) {
        val unit = paint.textSize / 24f
        canvas.withTranslation(x, y + (paint.ascent() + paint.descent()) / 2 - 12 * unit) {
            scale(unit, unit)
            drawPath(shape, ink)
        }
    }

    companion object {
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xff949690.toInt()
            strokeWidth = 1.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        val wind = MetricIconSpan("M2,8 H10 C14,8 14,2.5 10.5,2.5 Q8.7,2.5 8,4 " +
            "M1,12 H18 C23.5,12 23.5,4.5 19,4.5 Q16.5,4.5 16,7 " +
            "M4,16 H14 C18.5,16 18.5,22 14.5,22 Q12.6,22 12,20.5")
        val uv = MetricIconSpan("M17,12 A5,5 0 1,1 7,12 A5,5 0 1,1 17,12 Z " +
            "M12,1 V4 M12,20 V23 M1,12 H4 M20,12 H23 " +
            "M4.3,4.3 L6.3,6.3 M17.7,17.7 L19.7,19.7 M4.3,19.7 L6.3,17.7 M17.7,6.3 L19.7,4.3")
        val air = MetricIconSpan("M5,17 Q1,6 13,5 Q18,4.5 21,2 C23,17 15,22 7,18 " +
            "M2,22 Q6,15 15,10")
    }
}

/** Observation times can change without changing any of the readings on the clock. */
internal class WeatherBar(private val label: TextView) {
    private data class Content(
        val headline: String, val apparent: String?, val icon: WeatherIcon?,
        val wind: String?, val uv: String?, val air: String,
        val daylight: Boolean, val wide: Boolean, val powerSaving: Boolean,
        val width: Int, val textSize: Float
    )
    private var shown: Content? = null

    fun message(@StringRes id: Int) {
        shown = null
        val message = label.context.getString(id)
        if (label.text != message) label.text = message
    }

    fun show(forecast: ConditionsText, air: ConditionsText, daylight: Boolean, wide: Boolean, powerSaving: Boolean) {
        val next = Content(forecast.headline, forecast.apparent, forecast.icon, forecast.wind, forecast.uv,
            air.headline, daylight, wide, powerSaving, label.width, label.textSize)
        if (next == shown) return
        shown = next
        label.showConditions(forecast, air, daylight, wide, powerSaving)
    }
}

// Match the localized digits and decimal separator, leaving labels, units and cache notices muted.
private val metricNumber = Regex("""[+−-]?\p{Nd}+(?:[.,٫]\p{Nd}+)?""")

/** Keep one line on wide screens. Drop optional ornaments before wrapping readings. */
private fun TextView.showConditions(forecast: ConditionsText, air: ConditionsText,
                                    daylight: Boolean, wide: Boolean, powerSaving: Boolean) {
    fun fits(label: CharSequence) = width > 0 && Layout.getDesiredWidth(label, paint) <= width
    val primary = SpannableStringBuilder()
    forecast.icon?.let {
        primary.append("\u00a0", WeatherIconSpan(context, it, daylight), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val cached = context.getString(R.string.short_cached, "")
    val headline = forecast.headline.removeSuffix(cached)
    primary.scale(1.13f) {
        color(context.getColor(R.color.time)) { append(headline) }
        if (headline != forecast.headline) append(cached)
    }
    forecast.apparent?.let {
        val start = primary.indexOf(it)
        if (start >= 0) primary.setSpan(ForegroundColorSpan(context.getColor(R.color.accent)),
            start, start + it.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    if (forecast.icon != null && !fits(primary)) primary.delete(0, 1)

    val readings = SpannableStringBuilder()
    fun reading(icon: MetricIconSpan, value: String) {
        if (readings.isNotEmpty()) readings.append("\u2003")
        readings.append("\u00a0", icon, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        readings.append(value)
    }
    forecast.wind?.let { reading(MetricIconSpan.wind, it) }
    forecast.uv?.let { reading(MetricIconSpan.uv, it) }
    reading(MetricIconSpan.air, air.headline)

    val row = SpannableStringBuilder(primary)
    row.color(context.getColor(R.color.sun_track)) { append("\u2003│\u2003") }
    val split = row.length
    val available = if (wide) width - Layout.getDesiredWidth(row, paint) else 0f
    val plain by lazy { (forecast.metrics + air.headline).joinToString("  ·  ") }
    val symbolsWidth = Layout.getDesiredWidth(readings, paint)
    when {
        symbolsWidth <= available -> row.append(readings)
        wide && Layout.getDesiredWidth(plain, paint) <= available -> row.append(plain)
        else -> {
            row.replace(primary.length, split, "\n")
            when {
                symbolsWidth <= width -> row.append(readings)
                fits(plain) -> row.append(plain)
                forecast.metrics.isEmpty() -> row.append(air.headline)
                else -> row.append(forecast.metrics.joinToString("  ·  ")).append("\n").append(air.headline)
            }
        }
    }
    // Style the final line breaks, including the narrow layout without icons.
    if (!powerSaving) {
        val warm = ColorUtils.blendARGB(context.getColor(R.color.secondary), context.getColor(R.color.time), .5f)
        for (number in metricNumber.findAll(row, primary.length)) {
            row.setSpan(ForegroundColorSpan(warm), number.range.first, number.range.last + 1,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    text = row
}
