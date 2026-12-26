package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View

/** The full face and settings thumbnails use the same painters, without their own timers. */
class DigitalFace @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val amber by lazy { AmberDigits() }
    private val flip by lazy { FlipDigits() }
    private var style = ClockFace.FLIP
    private var portrait = false
    private var protectedMode = false
    private var hours = ""
    private var minutes = ""
    private var seconds = ""
    private var period = ""

    internal fun configure(face: ClockFace, stacked: Boolean, protect: Boolean) {
        style = face
        portrait = stacked
        protectedMode = protect
        invalidate()
    }

    fun show(hour: String, minute: String, second: String, dayPeriod: String) {
        if (hours == hour && minutes == minute && seconds == second && period == dayPeriod) return
        hours = hour
        minutes = minute
        seconds = second
        period = dayPeriod
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (hours.isEmpty() || width <= 0 || height <= 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (style == ClockFace.FLIP) {
            flip.draw(canvas, w, h, hours, minutes, seconds, period, portrait, protectedMode)
        } else {
            amber.draw(canvas, w, h, hours, minutes, seconds, period, portrait, protectedMode)
        }
    }
}
