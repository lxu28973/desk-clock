package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.text.format.DateFormat
import android.view.View
import androidx.core.graphics.ColorUtils
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@android.annotation.SuppressLint("ViewConstructor") // Only created in code with live data.
internal class ForecastChart(context: Context, hours: List<ForecastHour>) : View(context) {
    private val density = resources.displayMetrics.density
    private val gold = context.getColor(R.color.accent)
    private val white = context.getColor(R.color.time)
    private val muted = context.getColor(R.color.secondary)
    private val backgroundColor = context.getColor(R.color.dialog_background)
    private val track = context.getColor(R.color.dial_track)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val title = context.getString(R.string.forecast_title)
    private val legend = context.getString(R.string.forecast_chance)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val curve = Path()
    private val area = Path()
    private val wash = LinearGradient(0f, 100f, 0f, 150f,
        ColorUtils.setAlphaComponent(gold, 78), ColorUtils.setAlphaComponent(gold, 0), Shader.TileMode.CLAMP)
    private var fadeEdges: LinearGradient? = null
    private val drop = Path().apply {
        moveTo(0f, -6f)
        cubicTo(-2f, -3f, -4f, -1f, -4f, 1.5f)
        cubicTo(-4f, 7f, 4f, 7f, 4f, 1.5f)
        cubicTo(4f, -1f, 2f, -3f, 0f, -6f)
        close()
    }
    private val times: List<String>
    private val degrees = hours.map { "${it.temperature}°" }
    private val probabilities = hours.map { it.probability }
    private val chances = probabilities.map { chance -> chance?.let { "$it%" } ?: "—" }
    private val icons = hours.map { hour ->
        weatherCondition(hour.code).second?.let { WeatherIconSpan(context, it, hour.daylight) }
    }
    private val x = FloatArray(hours.size)
    private val y: FloatArray

    init {
        val fullHours = hours.all { it.time.minute == 0 }
        val pattern = when {
            DateFormat.is24HourFormat(context) -> "HH:mm"
            resources.configuration.locales[0].language == "zh" -> if (fullHours) "ah" else "ah:mm"
            else -> if (fullHours) "ha" else "h:mma"
        }
        val format = DateTimeFormatter.ofPattern(pattern, resources.configuration.locales[0])
        times = hours.map { it.time.format(format) }
        contentDescription = title + "\n" + hours.indices.joinToString("\n") { i ->
            val hour = hours[i]
            listOfNotNull(
                times[i],
                weatherCondition(hour.code).first?.let { context.getString(it) },
                context.getString(R.string.short_temperature, hour.temperature),
                hour.probability?.let { context.getString(R.string.forecast_probability, it) }
            ).joinToString(" ")
        }
        val low = hours.minOf { it.temperature }
        val high = hours.maxOf { it.temperature }
        val middle = (low + high) / 2f
        // A single degree should not look like a sudden plunge on a mild day.
        val step = 32f / maxOf(high - low, 4)
        y = FloatArray(hours.size) { 120f - (hours[it].temperature - middle) * step }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize((300 * density).roundToInt(), widthMeasureSpec),
            resolveSize((176 * density).roundToInt(), heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val column = w / density / x.size
        curve.rewind()
        for (i in x.indices) {
            x[i] = (i + 0.5f) * column
            if (i == 0) curve.moveTo(x[i], y[i]) else {
                val mid = x[i] - column / 2
                curve.cubicTo(mid, y[i - 1], mid, y[i], x[i], y[i])
            }
        }
        area.set(curve)
        area.lineTo(w / density, y.last())
        area.lineTo(w / density, 150f)
        area.lineTo(0f, 150f)
        area.lineTo(0f, y.first())
        area.close()
        val clear = ColorUtils.setAlphaComponent(backgroundColor, 0)
        val inset = 0.5f / x.size
        fadeEdges = LinearGradient(0f, 0f, w / density, 0f,
            intArrayOf(backgroundColor, clear, clear, backgroundColor),
            floatArrayOf(0f, inset, 1f - inset, 1f), Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(density, density)
        val w = width / density
        val column = w / x.size
        paint.style = Paint.Style.FILL
        paint.color = gold
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 14f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(title, 0f, baseline(11f), paint)
        paint.color = muted
        paint.textSize = 12f
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(legend, w, baseline(11f), paint)
        canvas.save()
        canvas.translate(w - paint.measureText(legend) - 10f, 11f)
        paint.color = gold
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.3f
        canvas.drawPath(drop, paint)
        canvas.restore()
        paint.style = Paint.Style.FILL
        paint.shader = wash
        canvas.drawPath(area, paint)
        paint.shader = fadeEdges
        canvas.drawPath(area, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.65f
        canvas.drawPath(curve, paint)
        paint.style = Paint.Style.FILL
        val meterWidth = minOf(column * 0.68f, 34f)
        for (i in x.indices) {
            paint.color = gold
            canvas.drawCircle(x[i], y[i], 3.2f, paint)
            paint.color = backgroundColor
            canvas.drawCircle(x[i], y[i], 1.7f, paint)
            paint.textSize = 14f
            val halfIcon = 15f * paint.textSize / 20f
            icons[i]?.draw(canvas, "", 0, 0, x[i] - halfIcon, 0, baseline(62f).roundToInt(), 0, paint)
            val chance = probabilities[i] ?: continue
            val start = x[i] - meterWidth / 2
            paint.color = track
            canvas.drawRoundRect(start, 167f, start + meterWidth, 169f, 1f, 1f, paint)
            paint.color = gold
            canvas.drawRoundRect(start, 167f, start + meterWidth * chance / 100f, 169f, 1f, 1f, paint)
        }
        paint.textAlign = Paint.Align.CENTER
        fun row(text: List<String>, size: Float, color: Int, center: (Int) -> Float) {
            paint.color = color
            paint.textSize = size
            val widest = text.maxOf { paint.measureText(it) }
            if (widest > column - 4f) paint.textSize *= (column - 4f).coerceAtLeast(1f) / widest
            for (i in x.indices) canvas.drawText(text[i], x[i], baseline(center(i)), paint)
        }
        row(times, 12f, muted) { 38f }
        row(chances, 12f, muted) { 155f }
        paint.typeface = medium
        row(degrees, 16f, white) { y[it] - 16f }
        canvas.restore()
    }

    private fun baseline(center: Float) = center - (paint.ascent() + paint.descent()) / 2
}
