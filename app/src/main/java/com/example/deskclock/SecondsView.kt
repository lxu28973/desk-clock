package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.TextView
import androidx.core.text.buildSpannedString
import androidx.core.text.scale
import kotlin.math.roundToInt

/** A small seconds dial driven by the same whole-second tick as the time. */
class SecondsView(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val track = context.getColor(R.color.dial_track)
    private val gold = context.getColor(R.color.accent)
    private var sweep = 0f
    private val core = context.getColor(R.color.sun_core)
    private val index = context.getColor(R.color.sun_track)

    fun fit(diameter: Float, use24h: Boolean) {
        val side = diameter.roundToInt().coerceAtLeast(1)
        if (layoutParams.width != side || layoutParams.height != side) {
            layoutParams = layoutParams.apply {
                width = side
                height = side
            }
        }
        setTextSize(TypedValue.COMPLEX_UNIT_PX, diameter * if (use24h) 0.41f else 0.34f)
    }

    fun show(second: Int, digits: String, period: String) {
        sweep = second * 6f
        text = if (period.isEmpty()) digits else buildSpannedString {
            append(digits).append('\n')
            val markerScale = minOf(0.48f, 1.5f * textSize / paint.measureText(period))
            scale(markerScale) { append(period) }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val center = width * 0.5f
        val radius = center * 0.94f
        val inset = center - radius
        ring.style = Paint.Style.STROKE
        ring.strokeWidth = (width * 0.009f).coerceAtLeast(1f)
        ring.color = track
        canvas.drawCircle(center, center, radius, ring)
        ring.color = gold
        canvas.drawArc(inset, inset, width - inset, height - inset, -90f, sweep, false, ring)
        canvas.save()
        canvas.translate(center, center)
        repeat(60) { i ->
            val major = i % 5 == 0
            ring.color = when {
                i * 6 <= sweep -> gold
                major -> index
                else -> track
            }
            ring.strokeWidth = (width * if (major) 0.012f else 0.006f).coerceAtLeast(1f)
            canvas.drawLine(0f, -radius * 0.89f, 0f, -radius * (if (major) 0.77f else 0.84f), ring)
            canvas.rotate(6f)
        }
        canvas.rotate(sweep)
        ring.style = Paint.Style.FILL
        ring.color = core
        canvas.drawCircle(0f, -radius, width * 0.029f, ring)
        canvas.restore()
        super.onDraw(canvas)
    }
}
