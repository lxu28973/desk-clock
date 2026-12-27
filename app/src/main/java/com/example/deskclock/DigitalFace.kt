package com.example.deskclock

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.withTranslation

/** The full face and settings thumbnails use the same painters, without their own timers. */
class DigitalFace @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val pearl by lazy { PearlDigits(resources) }
    private val matrixFace by lazy { MatrixDigits() }
    private val amber by lazy { AmberDigits() }
    private val flip by lazy { FlipDigits() }
    internal var hasLandscape = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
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
        when (style) {
            ClockFace.FLIP -> {
                // Keep the portrait sky visible beside the upper leaf, even with seconds hidden.
                val inset = if (hasLandscape && portrait) w * .075f else 0f
                canvas.withTranslation(inset, 0f) {
                    flip.draw(canvas, w - 2 * inset, h, hours, minutes, seconds, period, portrait, protectedMode)
                }
            }
            ClockFace.PEARL -> pearl.draw(canvas, w, h, hours, minutes, seconds, period, portrait, protectedMode)
            ClockFace.MATRIX -> matrixFace.draw(canvas, w, h, hours, minutes, seconds, period, portrait, protectedMode)
            ClockFace.AMBER -> amber.draw(canvas, w, h, hours, minutes, seconds, period, portrait, protectedMode)
            else -> Unit
        }
    }
}
