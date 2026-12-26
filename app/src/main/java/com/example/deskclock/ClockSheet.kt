package com.example.deskclock

import android.app.Activity
import android.app.Dialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import kotlin.math.roundToInt

/** Shared sheet chrome with a fixed close button and a scrollable, bounded body. */
internal class ClockSheet(activity: Activity, private val titleId: Int) : Dialog(activity, R.style.ClockDialog) {
    private fun dp(value: Int) = (context.resources.displayMetrics.density * value).roundToInt()
    private val gold = context.getColor(R.color.accent)
    private val ivory = context.getColor(R.color.time)
    private val secondary = context.getColor(R.color.secondary)
    private val available = (activity.window.decorView.width.takeIf { it > 0 }
        ?: context.resources.displayMetrics.widthPixels) - dp(28)
    val wide = available >= dp(540) && titleId != R.string.sky_details
    private val width = minOf(dp(if (wide) 676 else 492), available)
    private val first = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val second = if (wide) LinearLayout(context).apply { orientation = LinearLayout.VERTICAL } else first
    private val body = LinearLayout(context).apply {
        setPadding(dp(20), 0, dp(20), dp(16))
        addView(first, LayoutParams(0, WRAP_CONTENT, 1f))
        if (wide) {
            addView(View(context).apply { setBackgroundColor(0x25f2c783) },
                LayoutParams(dp(1), MATCH_PARENT).apply { marginStart = dp(14); marginEnd = dp(14) })
            addView(second, LayoutParams(0, WRAP_CONTENT, 1f))
        }
    }
    private var column = first

    private fun panel(color: Int, radius: Int, border: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (border != 0) setStroke(dp(1), border)
    }

    private fun label(value: String, size: Float, color: Int = ivory) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCanceledOnTouchOutside(true)
        val header = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(6), dp(6), dp(6))
            addView(label(context.getString(titleId), 21f).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(ImageButton(context).apply {
                id = R.id.panel_close
                contentDescription = context.getString(R.string.dismiss_panel)
                setImageResource(R.drawable.ic_close)
                background = RippleDrawable(android.content.res.ColorStateList.valueOf(0x30ffffff),
                    null, panel(Color.WHITE, 24))
                setOnClickListener { dismiss() }
            }, dp(48), dp(48))
        }
        setContentView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, MATCH_PARENT, WRAP_CONTENT)
            addView(ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                addView(body, MATCH_PARENT, WRAP_CONTENT)
            }, MATCH_PARENT, WRAP_CONTENT)
        })
        window?.apply {
            setBackgroundDrawable(panel(context.getColor(R.color.dialog_background), 24, 0xff393329.toInt()))
            setDimAmount(0.82f)
            setLayout(width, WRAP_CONTENT)
            setTitle(context.getString(titleId))
        }
    }

    fun add(view: View, top: Int = 0) {
        column.addView(view, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) })
    }

    fun divider() {
        if (wide) {
            column = second
            return
        }
        column.addView(View(context).apply { setBackgroundColor(0x25f2c783) },
            LayoutParams(MATCH_PARENT, dp(1)).apply { topMargin = dp(14); bottomMargin = dp(12) })
    }

    fun caption(res: Int) = add(label(context.getString(res), 14f, gold))

    fun placeButton(onClick: () -> Unit) {
        column = if (wide && titleId == R.string.appearance) second else first
        add(label(context.getString(R.string.place_option), 15f, gold).apply {
            id = R.id.change_place
            gravity = Gravity.CENTER
            minHeight = dp(48)
            background = panel(0x12f2c783, 14)
            setOnClickListener { dismiss(); onClick() }
        }, 14)
    }

    private fun switchRow(res: Int, viewId: Int, checked: Boolean, change: (Boolean) -> Unit) {
        add(Switch(context).apply {
            id = viewId
            text = context.getString(res)
            textSize = 16f
            setTextColor(ivory)
            minHeight = dp(48)
            switchPadding = dp(12)
            isChecked = checked
            setOnCheckedChangeListener { _, value -> change(value) }
        })
    }

    private var picker: TimePickerDialog? = null
    override fun dismiss() {
        picker?.dismiss()
        super.dismiss()
    }

    fun controls(options: DisplayOptions, refresh: () -> Unit) {
        val faces = LinearLayout(context)
        val previews = listOf(false, true).map { analog ->
            val face = LinearLayout(context).apply {
                id = if (analog) R.id.face_analog else R.id.face_digital
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(10), dp(2), dp(10))
                val image = if (analog) AnalogFace(context).apply { show(10, 8, 36, true) }
                    else label("10:08", 30f).apply {
                        typeface = resources.getFont(R.font.clock_digits)
                        gravity = Gravity.CENTER
                        setAutoSizeTextTypeUniformWithConfiguration(10, 31, 1, android.util.TypedValue.COMPLEX_UNIT_DIP)
                    }
                image.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(image, MATCH_PARENT, dp(52))
                addView(label(context.getString(if (analog) R.string.hands else R.string.digital), 14f),
                    LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(6) })
            }
            faces.addView(face, LayoutParams(0, WRAP_CONTENT, 1f).apply { if (analog) marginStart = dp(12) })
            face
        }
        fun highlightFaces() = previews.forEachIndexed { index, face ->
            val chosen = (index == 1) == options.analog
            face.isSelected = chosen
            face.background = panel(if (chosen) 0xff2b241b.toInt() else 0xff0b0b0a.toInt(),
                16, if (chosen) gold else 0xff35322b.toInt())
            (face.getChildAt(1) as TextView).setTextColor(if (chosen) gold else secondary)
        }
        fun select() {
            highlightFaces()
            body.findViewById<Switch>(R.id.show_seconds).setText(
                if (options.analog) R.string.second_hand_option else R.string.seconds_option
            )
        }
        previews.forEachIndexed { index, face ->
            face.setOnClickListener {
                options.analog = index == 1
                select()
                refresh()
            }
        }
        add(faces)
        fun syncSeconds() {
            body.findViewById<Switch>(R.id.show_seconds).apply {
                isEnabled = !options.powerSaving
                setTextColor(if (isEnabled) ivory else secondary)
                isChecked = options.showSeconds
            }
        }
        switchRow(R.string.power_saving, R.id.power_saving, options.powerSaving) {
            options.powerSaving = it
            syncSeconds()
            refresh()
        }
        add(label(context.getString(R.string.power_hint), 13f, secondary))
        divider()
        switchRow(R.string.seconds_option, R.id.show_seconds, options.showSeconds) {
            if (options.showSeconds != it) {
                options.seconds = it
                refresh()
            }
        }
        syncSeconds()
        select()
        switchRow(R.string.minimal, R.id.clock_only, options.minimal) {
            options.minimal = it
            refresh()
        }
        val times = LinearLayout(context)
        val hint = label("", 13f, secondary).apply { setLineSpacing(dp(3).toFloat(), 1f) }
        fun updateHint() {
            times.visibility = if (options.automatic) View.VISIBLE else View.GONE
            val gestures = context.getString(R.string.gesture_hint)
            hint.text = if (options.automatic) context.getString(R.string.auto_hint, gestures) else gestures
        }
        switchRow(R.string.night_option, R.id.auto_dim, options.automatic) {
            options.automatic = it
            updateHint()
            refresh()
        }
        for (start in listOf(true, false)) {
            val button = label("", 15f, gold).apply {
                id = if (start) R.id.dim_start else R.id.dim_end
                gravity = Gravity.CENTER
                minHeight = dp(48)
                background = panel(0x12f2c783, 12)
            }
            fun value() = if (start) options.hours.start else options.hours.end
            fun updateText() {
                val date = Calendar.getInstance().apply { set(2000, 0, 1, value() / 60, value() % 60) }
                val label = if (start) R.string.from_time else R.string.until_time
                button.text = context.getString(label, DateFormat.getTimeFormat(context).format(date.time))
            }
            updateText()
            button.setOnClickListener {
                picker = TimePickerDialog(context, { _, h, m ->
                    val newTime = h * 60 + m
                    val hours = options.hours
                    val updated = if (start) hours.copy(start = newTime) else hours.copy(end = newTime)
                    if (updated.start == updated.end) {
                        Toast.makeText(context, R.string.same_time, Toast.LENGTH_SHORT).show()
                    } else {
                        options.hours = updated
                        updateText()
                        refresh()
                    }
                }, value() / 60, value() % 60, DateFormat.is24HourFormat(context)).apply { show() }
            }
            times.addView(button, LayoutParams(0, WRAP_CONTENT, 1f).apply { if (!start) marginStart = dp(12) })
        }
        add(times)
        updateHint()
        if (wide) column = first
        add(hint, 10)
    }
}
