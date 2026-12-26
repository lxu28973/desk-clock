package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.widget.TextView

/** Slanted warm reflections across an ivory face, with a fine contrasting edge. */
class ClockDigits(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    var showRim = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private var face: Shader? = null
    private var edge: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h <= 0) return
        // Keep the finish independent of the hour (one or two figures in 12-hour mode).
        val left = w * .5f - h * .12f
        face = LinearGradient(left, h * .09f, left + h * .24f, h * .91f,
            intArrayOf(0xfffff7e8.toInt(), 0xfffffdf6.toInt(), 0xffead7bb.toInt(),
                0xfffff1d8.toInt(), 0xffd5b484.toInt()),
            floatArrayOf(0f, .28f, .62f, .77f, 1f), Shader.TileMode.CLAMP)
        edge = LinearGradient(0f, h * .1f, 0f, h * .9f,
            intArrayOf(0xfff6d69e.toInt(), 0xff936e44.toInt(), 0xffedcd94.toInt(),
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

/** Two steady gold dots. The actual colon text still controls spacing and accessibility. */
class ClockColon(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    private val stud = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(-.3f, -.45f, 1.55f, intArrayOf(0xfffff1c6.toInt(),
            0xffefc078.toInt(), 0xffb78042.toInt(), 0xffffdf9e.toInt()),
            floatArrayOf(0f, .55f, .89f, 1f), Shader.TileMode.CLAMP)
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
