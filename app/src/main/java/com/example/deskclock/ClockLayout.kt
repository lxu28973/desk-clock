package com.example.deskclock

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.abs

/** Only handle touches left to the clock itself. The chart, date and weather keep their own gestures. */
class ClockLayout(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    internal var selectAdjacent: ((Int) -> Unit)? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val travel = 54f * resources.displayMetrics.density
    private var startX = 0f
    private var startY = 0f
    private var swiping = false
    private var blocked = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            startX = event.x
            startY = event.y
            blocked = false
            swiping = false
        }
        val x = event.x - startX
        val y = event.y - startY
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                blocked = true
                cancelLongPress()
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                if (!swiping && (blocked || abs(x) > slop || abs(y) > slop)) {
                    if (abs(y) > abs(x) || event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()) {
                        blocked = true
                    }
                    // Cancel the normal tap/long press as soon as the finger starts dragging.
                    val cancel = MotionEvent.obtain(event)
                    cancel.action = MotionEvent.ACTION_CANCEL
                    super.onTouchEvent(cancel)
                    cancel.recycle()
                    swiping = true
                }
                if (swiping) {
                    if (!blocked && event.actionMasked == MotionEvent.ACTION_UP &&
                        abs(x) >= travel && abs(x) > 1.6f * abs(y)) {
                        selectAdjacent?.invoke(if (x < 0f) 1 else -1)
                    }
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()
}
