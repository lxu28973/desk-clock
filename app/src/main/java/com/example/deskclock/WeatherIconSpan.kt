package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.style.ReplacementSpan
import kotlin.math.ceil

internal enum class WeatherIcon { CLEAR, PARTLY_CLOUDY, CLOUD, FOG, RAIN, SNOW, STORM }

/** Inline line art. The adjacent text carries the weather description for accessibility. */
internal class WeatherIconSpan(
    context: Context,
    private val icon: WeatherIcon,
    private val daylight: Boolean
) : ReplacementSpan() {
    private val gold = context.getColor(R.color.accent)
    private val white = context.getColor(R.color.time)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.65f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val cloud = Path().apply {
        moveTo(8f, 23f)
        cubicTo(1f, 23f, 1f, 13f, 8f, 13f)
        cubicTo(10f, 4f, 23f, 5f, 24f, 14f)
        cubicTo(30f, 14f, 30f, 23f, 23f, 23f)
        close()
    }
    private val star = Path().apply {
        moveTo(0f, -9f)
        quadTo(1.2f, -1.2f, 8f, 0f)
        quadTo(1.2f, 1.2f, 0f, 9f)
        quadTo(-1.2f, 1.2f, -8f, 0f)
        quadTo(-1.2f, -1.2f, 0f, -9f)
        close()
    }

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?) =
        ceil(paint.textSize * 1.85f).toInt()

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int,
                      y: Int, bottom: Int, paint: Paint) {
        canvas.save()
        val scale = paint.textSize / 20f
        canvas.translate(x, y + (paint.ascent() + paint.descent()) / 2 - 15 * scale)
        canvas.scale(scale, scale)
        if (icon == WeatherIcon.CLEAR || icon == WeatherIcon.PARTLY_CLOUDY) {
            canvas.save()
            if (icon == WeatherIcon.CLEAR) canvas.translate(15f, 15f) else {
                canvas.translate(10f, 10f)
                canvas.scale(0.72f, 0.72f)
            }
            ink.color = gold
            ink.style = Paint.Style.STROKE
            if (daylight) {
                canvas.drawCircle(0f, 0f, 6.5f, ink)
                repeat(8) {
                    canvas.drawLine(0f, -10f, 0f, -13f, ink)
                    canvas.rotate(45f)
                }
            } else {
                ink.style = Paint.Style.FILL
                canvas.drawCircle(9f, -9f, 1.4f, ink)
                canvas.translate(-3f, -3f)
                canvas.drawPath(star, ink)
                canvas.translate(11f, 10f)
                canvas.scale(0.58f, 0.58f)
                canvas.drawPath(star, ink)
            }
            canvas.restore()
        }
        if (icon != WeatherIcon.CLEAR) {
            val offset = when (icon) {
                WeatherIcon.CLOUD -> 0f
                WeatherIcon.PARTLY_CLOUDY -> 3f
                else -> -4f
            }
            canvas.translate(0f, offset)
            ink.style = Paint.Style.FILL
            ink.color = android.graphics.Color.BLACK
            canvas.drawPath(cloud, ink)
            ink.style = Paint.Style.STROKE
            ink.color = white
            canvas.drawPath(cloud, ink)
            canvas.translate(0f, -offset)
        }
        ink.color = gold
        when (icon) {
            WeatherIcon.RAIN -> repeat(3) { canvas.drawLine(10f + 6 * it, 23f, 8f + 6 * it, 27f, ink) }
            WeatherIcon.SNOW -> repeat(3) { canvas.drawCircle(9f + 6 * it, 24f + 2 * (it % 2), 0.6f, ink) }
            WeatherIcon.FOG -> {
                canvas.drawLine(4f, 23f, 22f, 23f, ink)
                canvas.drawLine(9f, 27f, 26f, 27f, ink)
            }
            WeatherIcon.STORM -> {
                canvas.drawLine(17f, 21f, 13f, 25f, ink)
                canvas.drawLine(13f, 25f, 18f, 25f, ink)
                canvas.drawLine(18f, 25f, 14f, 29f, ink)
            }
            else -> Unit
        }
        canvas.restore()
    }
}
