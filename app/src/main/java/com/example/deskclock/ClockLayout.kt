package com.example.deskclock

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.abs

/** Observe drags over the time, leaving clicks, long presses and child controls to Android. */
class ClockLayout(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    internal var selectAdjacent: ((Int) -> Unit)? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val travel = 54f * resources.displayMetrics.density
    private val bounds = Rect()
    private var startX = 0f
    private var startY = 0f
    private enum class Gesture { NATIVE, PRESS, SWIPE, BLOCKED }
    private var gesture = Gesture.NATIVE

    private fun startedOn(id: Int): Boolean {
        val clock = findViewById<View>(id) ?: return false
        if (!clock.isShown) return false
        clock.getDrawingRect(bounds)
        offsetDescendantRectToMyCoords(clock, bounds)
        return bounds.contains(startX.toInt() + scrollX, startY.toInt() + scrollY)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            startX = event.x
            startY = event.y
            gesture = if (startedOn(R.id.content) || startedOn(R.id.side_dial)) Gesture.PRESS else Gesture.NATIVE
        }
        if (gesture == Gesture.NATIVE) return super.dispatchTouchEvent(event)
        if (action == MotionEvent.ACTION_CANCEL) {
            val pending = gesture == Gesture.PRESS
            gesture = Gesture.NATIVE
            return !pending || super.dispatchTouchEvent(event)
        }

        val dx = event.x - startX
        val dy = event.y - startY
        val multi = event.pointerCount > 1
        if (gesture == Gesture.PRESS) {
            if (!multi && abs(dx) <= slop && abs(dy) <= slop) {
                if (action == MotionEvent.ACTION_UP) gesture = Gesture.NATIVE
                return super.dispatchTouchEvent(event)
            }
            // Cancel Android's pending click and long press exactly once, before consuming the drag.
            val cancel = MotionEvent.obtain(event)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            val held = event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
            gesture = if (held || abs(dy) > abs(dx)) Gesture.BLOCKED else Gesture.SWIPE
        }
        if (multi) gesture = Gesture.BLOCKED
        if (action == MotionEvent.ACTION_UP) {
            val swipe = gesture == Gesture.SWIPE && abs(dx) >= travel && abs(dx) > 1.6f * abs(dy)
            gesture = Gesture.NATIVE
            if (swipe) selectAdjacent?.invoke(if (dx < 0f) 1 else -1)
        }
        return true
    }
}
