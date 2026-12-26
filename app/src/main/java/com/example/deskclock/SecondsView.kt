package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A small seconds dial driven by the same whole-second tick as the time. */
class SecondsView(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val track = context.getColor(R.color.dial_track)
    private val gold = context.getColor(R.color.accent)
    private var second = 0
    private val core = context.getColor(R.color.sun_core)
    private val disk = Paint(Paint.ANTI_ALIAS_FLAG)
    private val progress = Paint(ring).apply { style = Paint.Style.STROKE }
    private val markerLight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(core, 0x80efb058.toInt(), 0x00efb058),
            floatArrayOf(.32f, .43f, 1f), Shader.TileMode.CLAMP)
    }
    private val index = context.getColor(R.color.sun_track)
    private val majorTicks = FloatArray(12 * 4)
    private val minorTicks = FloatArray(48 * 4)
    private var periodLabel = ""
    private var periodSize = 0f
    private lateinit var marker: RelativeSizeSpan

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
        this.second = second
        if (period.isEmpty()) {
            text = digits
            return
        }
        if (period != periodLabel || periodSize != textSize) {
            periodLabel = period
            periodSize = textSize
            marker = RelativeSizeSpan(minOf(0.48f, 1.5f * textSize / paint.measureText(period)))
        }
        text = SpannableString("$digits\n$period").apply {
            setSpan(marker, digits.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    // Keep both sets in chronological order so the lit and dim sections are contiguous.
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val center = w * 0.5f
        val radius = center * .88f
        if (radius <= 0f) return
        disk.shader = RadialGradient(center, center, radius,
            intArrayOf(0xff0d0b09.toInt(), 0xff1d1811.toInt(), 0xff443523.toInt(), 0xff0a0907.toInt()),
            floatArrayOf(.10f, .72f, .735f, .751f), Shader.TileMode.CLAMP)
        progress.strokeWidth = (w * .012f).coerceAtLeast(1f)
        progress.shader = SweepGradient(center, center, intArrayOf(0xffa57b42.toInt(),
            gold, 0xffeab056.toInt(), core), floatArrayOf(0f, .66f, .88f, 1f))
        paint.shader = LinearGradient(0f, center * .62f, 0f, center * 1.38f,
            0xffffedc3.toInt(), gold, Shader.TileMode.CLAMP)
        var major = 0
        var minor = 0
        for (i in 0 until 60) {
            val angle = Math.toRadians(i * 6.0)
            val x = sin(angle).toFloat() * radius
            val y = -cos(angle).toFloat() * radius
            val large = i % 5 == 0
            val points = if (large) majorTicks else minorTicks
            val offset = (if (large) major++ else minor++) * 4
            val inner = if (large) .82f else .89f
            points[offset] = center + x * .947f
            points[offset + 1] = center + y * .947f
            points[offset + 2] = center + x * inner
            points[offset + 3] = center + y * inner
        }
    }

    private fun drawTicks(canvas: Canvas, points: FloatArray, lit: Int, weight: Float, dim: Int) {
        val split = lit * 4
        ring.strokeWidth = (width * weight).coerceAtLeast(1f)
        if (split > 0) {
            ring.color = gold
            canvas.drawLines(points, 0, split, ring)
        }
        if (split < points.size) {
            ring.color = dim
            canvas.drawLines(points, split, points.size - split, ring)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val center = width * 0.5f
        val radius = center * .88f
        val inset = center - radius
        canvas.drawCircle(center, center, radius, disk)
        ring.style = Paint.Style.STROKE
        ring.strokeWidth = (width * 0.008f).coerceAtLeast(1f)
        ring.color = track
        canvas.drawCircle(center, center, radius, ring)
        val sweep = second * 6f
        // The marker at 12 o'clock is already lit at second zero.
        val litMajor = second / 5 + 1
        drawTicks(canvas, majorTicks, litMajor, 0.012f, index)
        drawTicks(canvas, minorTicks, second + 1 - litMajor, 0.006f, track)
        canvas.save()
        // Rotate the sweep with the tip, keeping the brightest part at the current second.
        canvas.rotate(sweep - 90f, center, center)
        canvas.drawArc(inset, inset, width - inset, height - inset, -sweep, sweep, false, progress)
        // Reserve the outer six percent for the halo, even at the cardinal marks.
        val lightRadius = width * .06f
        canvas.translate(center + radius, center)
        canvas.scale(lightRadius, lightRadius)
        canvas.drawCircle(0f, 0f, 1f, markerLight)
        ring.style = Paint.Style.FILL
        ring.color = core
        canvas.drawCircle(0f, 0f, .43f, ring)
        canvas.restore()
        super.onDraw(canvas)
    }
}
