package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.widget.LinearLayout

/** Fade the date rules into the black margin. They take no space from translated text. */
class DateRow(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 1f, 0f, 0x99cda36a.toInt(), 0x00cda36a, Shader.TileMode.CLAMP)
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val inset = minOf(getChildAt(0).left, getChildAt(childCount - 1).left) - 14 * dp
        val length = minOf(inset - paddingLeft, 102 * dp)
        if (length < 18 * dp) return
        val y = height * .5f
        val thickness = (dp * .6f).coerceAtLeast(1f)
        for (side in 0..1) {
            canvas.save()
            canvas.translate(if (side == 0) inset else width - inset, y)
            canvas.scale(if (side == 0) -length else length, thickness)
            canvas.drawRect(0f, -.5f, 1f, .5f, ink)
            canvas.restore()
        }
    }
}
