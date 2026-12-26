package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.widget.TextView

/** Match the time beside a landscape dial to its hands and hour markers. */
class ClockDigits(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    var showRim = true
        private set
    private var style = ClockFace.DIGITAL
    private var face: Shader? = null
    private var edge: Shader? = null

    internal fun configure(clock: ClockFace, protect: Boolean) {
        val rim = !protect && clock != ClockFace.MINT
        if (style == clock && showRim == rim) return
        showRim = rim
        if (style != clock) {
            style = clock
            updateFinish(width, height)
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateFinish(w, h)
    }

    private fun updateFinish(w: Int, h: Int) {
        if (h <= 0) return
        if (style == ClockFace.MINT) {
            face = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xffedf9f3.toInt(),
                0xff9ae8d7.toInt(), Shader.TileMode.CLAMP)
            edge = null
            return
        }
        val silver = style == ClockFace.STAR
        // Keep the finish independent of the hour (one or two figures in 12-hour mode).
        val left = w * .5f - h * .12f
        face = LinearGradient(left, h * .09f, left + h * .24f, h * .91f,
            if (silver) intArrayOf(0xffdfedff.toInt(), 0xfff6fcff.toInt(), 0xffb7cee9.toInt(),
                0xffe6f3ff.toInt(), 0xff8ca9d0.toInt())
            else intArrayOf(0xfffff7e8.toInt(), 0xfffffdf6.toInt(), 0xffead7bb.toInt(),
                0xfffff1d8.toInt(), 0xffd5b484.toInt()),
            floatArrayOf(0f, .28f, .62f, .77f, 1f), Shader.TileMode.CLAMP)
        edge = LinearGradient(0f, h * .1f, 0f, h * .9f,
            if (silver) intArrayOf(0xffd4eaff.toInt(), 0xff7091bc.toInt(), 0xffc1deff.toInt(),
                0xff6681a5.toInt())
            else intArrayOf(0xfff6d69e.toInt(), 0xff936e44.toInt(), 0xffedcd94.toInt(),
                0xff866444.toInt()), null, Shader.TileMode.CLAMP)
        paint.strokeWidth = (h * .006f).coerceAtLeast(1f)
        paint.strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        // Power saving only draws the filled text, skipping the extra pass and lit rim.
        if (showRim) {
            paint.shader = edge
            paint.style = Paint.Style.STROKE
            super.onDraw(canvas)
            paint.style = Paint.Style.FILL
        }
        paint.shader = face
        super.onDraw(canvas)
    }
}

/** Two steady dots. The actual colon text still controls spacing and accessibility. */
class ClockColon(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    private val gold = RadialGradient(-.3f, -.45f, 1.55f, intArrayOf(0xfffff1c6.toInt(),
            0xffefc078.toInt(), 0xffb78042.toInt(), 0xffffdf9e.toInt()),
            floatArrayOf(0f, .55f, .89f, 1f), Shader.TileMode.CLAMP)
    private val stud = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gold }

    internal fun configure(clock: ClockFace) {
        stud.shader = if (clock == ClockFace.MINT || clock == ClockFace.STAR) null else gold
        stud.color = if (clock == ClockFace.MINT) 0xff60e4c6.toInt() else 0xff96dfff.toInt()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = textSize * .032f
        canvas.save()
        canvas.translate(width * .5f, height * .5f - textSize * .122f)
        canvas.scale(radius, radius)
        canvas.drawCircle(0f, 0f, 1f, stud)
        canvas.translate(0f, .244f / .032f)
        canvas.drawCircle(0f, 0f, 1f, stud)
        canvas.restore()
    }
}
