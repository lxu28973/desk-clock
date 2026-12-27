package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.widget.TextView

/** A subtle vertical fade keeps the same tone across all four figures. */
class ClockDigits(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    var showRim = true
        private set
    private var style = ClockFace.DIGITAL

    internal fun configure(clock: ClockFace, protect: Boolean) {
        val rim = !protect && clock != ClockFace.MINT
        if (style == clock && showRim == rim) return
        style = clock
        showRim = rim
        updateFinish()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateFinish()
    }

    private fun updateFinish() {
        if (height <= 0) return
        val top = when (style) {
            ClockFace.ORBIT -> 0xfff2f0fd.toInt()
            ClockFace.STAR -> 0xffe8eff6.toInt()
            ClockFace.MINT -> 0xffe4efeb.toInt()
            else -> context.getColor(R.color.time)
        }
        val bottom = when (style) {
            ClockFace.ORBIT -> 0xffcbc6ed.toInt()
            ClockFace.STAR -> 0xffb7cbdd.toInt()
            ClockFace.MINT -> 0xffb4d9cf.toInt()
            else -> 0xffe4dac9.toInt()
        }
        paint.shader = LinearGradient(0f, height * .13f, 0f, height * .87f,
            top, bottom, Shader.TileMode.CLAMP)
        paint.style = if (showRim) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
        paint.strokeWidth = (height * .0035f).coerceAtLeast(1f)
        paint.strokeJoin = Paint.Join.ROUND
        setShadowLayer(height * .021f, 0f, height * .007f, 0x59000000)
    }
}

/** The text still handles colon spacing and accessibility. */
class ClockColon(context: Context, attrs: AttributeSet) : TextView(context, attrs) {
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)

    internal fun configure(clock: ClockFace) {
        dot.color = when (clock) {
            ClockFace.MINT -> 0xff89c9b9.toInt()
            ClockFace.ORBIT -> 0xffb1a9e0.toInt()
            ClockFace.STAR -> 0xffa0b7cc.toInt()
            else -> context.getColor(R.color.accent)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = textSize * .026f
        val offset = textSize * .127f
        canvas.drawCircle(width * .5f, height * .5f - offset, radius, dot)
        canvas.drawCircle(width * .5f, height * .5f + offset, radius, dot)
    }
}
