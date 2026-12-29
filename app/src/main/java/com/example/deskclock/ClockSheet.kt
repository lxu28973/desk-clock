package com.example.deskclock

import android.app.Activity
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableStringBuilder
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import java.util.Calendar
import kotlin.math.roundToInt

internal fun AccessibilityNodeInfo.describeChoice(selected: Boolean) {
    className = RadioButton::class.java.name
    isCheckable = true
    AccessibilityNodeInfoCompat.wrap(this).setChecked(
        if (selected) AccessibilityNodeInfoCompat.CHECKED_STATE_TRUE
        else AccessibilityNodeInfoCompat.CHECKED_STATE_FALSE
    )
}

/** Shared sheet chrome with a fixed close button and a scrollable, bounded body. */
internal class ClockSheet(activity: Activity, private val titleId: Int) : Dialog(activity, R.style.ClockDialog) {
    private fun dp(value: Int) = (context.resources.displayMetrics.density * value).roundToInt()
    private val gold = context.getColor(R.color.accent)
    private val ivory = context.getColor(R.color.time)
    private val secondary = context.getColor(R.color.secondary)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val rule = 0x29e4cfa7
    private val hairline = maxOf(1, dp(1) / 2)
    private val available = (activity.window.decorView.width.takeIf { it > 0 }
        ?: context.resources.displayMetrics.widthPixels) - dp(28)
    val wide = available >= dp(540) && titleId != R.string.sky_details
    private val width = minOf(dp(if (wide) 676 else 492), available)
    private val first = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val second = if (wide) LinearLayout(context).apply { orientation = LinearLayout.VERTICAL } else first
    private fun scroll(view: View) = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(view, MATCH_PARENT, WRAP_CONTENT)
    }

    private val header = LinearLayout(context)
    private val compactSettings = wide && (titleId == R.string.appearance ||
        (titleId == R.string.scenery && context.resources.configuration.screenHeightDp < 350))
    private val stack = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val body = LinearLayout(context).apply {
        setPadding(dp(20), 0, dp(20), dp(if (compactSettings) 10 else 16))
        addView(scroll(first).apply { id = R.id.sheet_scroll }, LayoutParams(0, WRAP_CONTENT, 1f))
        if (wide) {
            addView(View(context).apply { setBackgroundColor(rule) },
                LayoutParams(hairline, MATCH_PARENT).apply { marginStart = dp(16); marginEnd = dp(16) })
            addView(scroll(second), LayoutParams(0, WRAP_CONTENT, 1f))
        }
    }
    private var column = first

    private fun panel(color: Int, radius: Int, border: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (border != 0) setStroke(hairline, border)
    }

    private fun ripple(surface: Drawable) = RippleDrawable(ColorStateList.valueOf(0x29f2c783), surface, null)

    private fun icon(res: Int, color: Int = gold) = context.getDrawable(res)!!.mutate().apply {
        setTint(color)
    }

    private fun label(value: String, size: Float, color: Int = ivory) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCanceledOnTouchOutside(true)
        header.apply {
            gravity = Gravity.CENTER_VERTICAL
            val inset = if (compactSettings) 0 else dp(5)
            setPadding(dp(20), inset, dp(8), inset)
            val symbol = when (titleId) {
                R.string.appearance -> R.drawable.ic_tune
                R.string.scenery -> R.drawable.ic_clock_landscape
                R.string.sky_details -> R.drawable.ic_clock_night
                else -> R.drawable.ic_clock_weather
            }
            addView(label(context.getString(titleId), 20f).apply {
                typeface = medium
                gravity = Gravity.CENTER_VERTICAL
                compoundDrawablePadding = dp(10)
                setCompoundDrawablesRelativeWithIntrinsicBounds(icon(symbol), null, null, null)
                if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
                if (this@ClockSheet.width < dp(320) && titleId == R.string.conditions_details) textSize = 17f
            }, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(ImageButton(context).apply {
                id = R.id.panel_close
                contentDescription = context.getString(R.string.dismiss_panel)
                setImageResource(R.drawable.ic_close)
                background = InsetDrawable(ripple(panel(0x10fff9ee, 16, 0x19fff9ee)), dp(8))
                setOnClickListener { dismiss() }
            }, dp(48), dp(48))
        }
        setContentView(stack.apply {
            addView(header, MATCH_PARENT, WRAP_CONTENT)
            addView(body, MATCH_PARENT, WRAP_CONTENT)
        })
        window?.apply {
            setBackgroundDrawable(GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xff1c1d20.toInt(), 0xff131417.toInt())).apply {
                cornerRadius = dp(25).toFloat()
                setStroke(hairline, 0xff3a3939.toInt())
            })
            setDimAmount(0.82f)
            setLayout(width, WRAP_CONTENT)
            setTitle(context.getString(titleId))
        }
    }

    fun add(view: View, top: Int = 0, height: Int = WRAP_CONTENT) {
        column.addView(view, LayoutParams(MATCH_PARENT, height).apply { topMargin = dp(top) })
    }

    // Keep Apply within reach on short phones, with just the controls scrolling behind it.
    fun addAction(view: View) {
        if (wide) return add(view)
        body.layoutParams = LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f)
        body.setPadding(dp(20), 0, dp(20), dp(6))
        stack.addView(view, LayoutParams(MATCH_PARENT, dp(48)).apply {
            setMargins(dp(20), 0, dp(20), dp(16))
        })
    }

    fun divider() {
        if (wide) {
            column = second
            return
        }
        column.addView(View(context).apply { setBackgroundColor(rule) },
            LayoutParams(MATCH_PARENT, hairline).apply { topMargin = dp(14); bottomMargin = dp(8) })
    }

    fun caption(res: Int) = add(label(context.getString(res), 14f, gold))

    fun placeButton(onClick: () -> Unit) {
        if (titleId == R.string.appearance) {
            val title = context.getString(R.string.place_option)
            val heading = header.getChildAt(0) as TextView
            val titleWidth = heading.paint.measureText(heading.text.toString()) + heading.compoundPaddingStart
            val location = label(title, 13f, gold)
            // Reserve the header padding, close action, a gap and the location icon with its insets.
            val withText = titleWidth + location.paint.measureText(title) + dp(28 + 48 + 8 + 45) <= width
            val action = if (withText) location.apply {
                gravity = Gravity.CENTER
                compoundDrawablePadding = dp(5)
                setPaddingRelative(dp(10), 0, dp(10), 0)
                setCompoundDrawablesRelativeWithIntrinsicBounds(icon(R.drawable.ic_clock_pin), null, null, null)
            } else ImageButton(context).apply {
                tooltipText = title
                setImageResource(R.drawable.ic_clock_pin)
            }
            action.id = R.id.change_place
            action.contentDescription = title
            action.background = InsetDrawable(ripple(panel(0x12f2c783, 16, 0x30f2c783)),
                if (withText) 0 else dp(8), dp(8), if (withText) 0 else dp(8), dp(8))
            action.setOnClickListener { dismiss(); onClick() }
            header.addView(action, 1, LayoutParams(if (withText) WRAP_CONTENT else dp(48), dp(48)))
            return
        }
        column = first
        add(label(context.getString(R.string.place_option), 15f, gold).apply {
            id = R.id.change_place
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            background = ripple(panel(0x12f2c783, 14, 0x30f2c783))
            setPaddingRelative(dp(14), 0, dp(12), 0)
            compoundDrawablePadding = dp(10)
            setCompoundDrawablesRelativeWithIntrinsicBounds(
                icon(R.drawable.ic_clock_pin), null, icon(R.drawable.ic_clock_next), null)
            setOnClickListener { dismiss(); onClick() }
        }, 14)
    }

    private fun controlColors(on: Int, off: Int, disabled: Int) = ColorStateList(
        arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(disabled, on, off)
    )

    private fun switchRow(res: Int, symbol: Int, viewId: Int, checked: Boolean, change: (Boolean) -> Unit): Switch {
        val control = Switch(context).apply {
            id = viewId
            text = context.getString(res)
            textSize = 15f
            setTextColor(controlColors(ivory, ivory, secondary))
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            compoundDrawablePadding = dp(10)
            val glyph = icon(symbol).apply { setTintList(controlColors(gold, secondary, 0xff817d76.toInt())) }
            setCompoundDrawablesRelativeWithIntrinsicBounds(glyph, null, null, null)
            showText = false
            switchPadding = dp(8)
            switchMinWidth = dp(42)
            splitTrack = false
            thumbDrawable = InsetDrawable(GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setSize(dp(18), dp(18))
                color = controlColors(0xff32230e.toInt(), 0xffd7d4cc.toInt(), 0xff77736d.toInt())
            }, 0, dp(3), 0, dp(3))
            trackDrawable = object : GradientDrawable() {
                override fun getPadding(padding: Rect): Boolean {
                    // Match the thumb insets so Switch does not crop the track vertically.
                    val inset = dp(3)
                    padding.set(inset, inset, inset, inset)
                    return true
                }
            }.apply {
                setSize(dp(42), dp(24))
                cornerRadius = dp(12).toFloat()
                color = controlColors(gold, 0xff494742.toInt(), 0xff302e2a.toInt())
            }
            isChecked = checked
            setOnCheckedChangeListener { _, value -> change(value) }
        }
        add(control)
        return control
    }

    private var picker: TimePickerDialog? = null
    override fun dismiss() {
        picker?.dismiss()
        super.dismiss()
    }

    private fun faceChoice(face: ClockFace, preview: View): FrameLayout {
        val name = context.getString(face.label)
        val caption = label(name, 12f)
        val tint = when (face) {
            ClockFace.MINT -> 0xff132321
            ClockFace.STAR, ClockFace.MATRIX -> 0xff141f2e
            ClockFace.ORBIT -> 0xff211c2e
            ClockFace.AMBER, ClockFace.PEARL -> 0xff292017
            else -> 0xff1b1b1b
        }.toInt()
        val badge = ImageView(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setImageResource(R.drawable.ic_clock_selected)
        }
        return object : FrameLayout(context) {
            override fun setSelected(selected: Boolean) {
                super.setSelected(selected)
                badge.visibility = if (selected) VISIBLE else INVISIBLE
                caption.setTextColor(if (selected) gold else secondary)
                val top = if (selected) 0xff463729.toInt() else tint
                val bottom = if (selected) 0xff231c14.toInt() else 0xff0a0b0d.toInt()
                background = ripple(GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
                    cornerRadius = dp(14).toFloat()
                    if (selected) setStroke(dp(1), gold) else setStroke(hairline, 0x25efe5d7)
                })
            }

            override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(info)
                info.describeChoice(isSelected)
            }
        }.apply {
            id = face.id
            contentDescription = name
            isFocusable = true
            addView(LinearLayout(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(5), dp(6), dp(5), dp(5))
                addView(preview, LayoutParams(MATCH_PARENT, dp(if (wide) 37 else 44)))
                addView(caption, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(2) })
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(badge, FrameLayout.LayoutParams(dp(12), dp(12), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(5)
                marginEnd = dp(5)
            })
        }
    }

    private fun rowDivider() {
        column.addView(View(context).apply { setBackgroundColor(rule) },
            LayoutParams(MATCH_PARENT, hairline).apply { marginStart = dp(30) })
    }

    /** A lightweight panorama, with the selected mode identified even when the sky is hidden. */
    private fun sceneBanner(image: Int, openEditor: () -> Unit): TextView {
        val title = label("", 15f).apply {
            id = R.id.scenery_button
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(15), dp(8), dp(14), dp(8))
            minHeight = dp(54)
            compoundDrawablePadding = dp(6)
            setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, icon(R.drawable.ic_clock_next, ivory), null)
            background = ripple(GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xe909101a.toInt(), 0x89131a22.toInt(), 0x28070b11)))
            setOnClickListener { openEditor() }
        }
        val banner = FrameLayout(context).apply {
            background = panel(0xff101720.toInt(), 14)
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            addView(ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType = ImageView.ScaleType.CENTER_CROP
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                setImageBitmap(BitmapFactory.decodeResource(landscapeResources(context), image, opts))
            }, MATCH_PARENT, dp(if (wide) 54 else 78))
            addView(title, MATCH_PARENT, MATCH_PARENT)
        }
        add(banner, if (wide) 0 else 3)
        return title
    }

    fun controls(options: DisplayOptions, latitude: Double, image: Int, openEditor: () -> Unit, refresh: () -> Unit) {
        val dial = label("36", 7f, gold).apply {
            background = panel(0, 9, gold)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 7f)
        }
        val digital = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            isBaselineAligned = false
            addView(label("", 30f).apply {
                text = SpannableStringBuilder("10:08").apply { setSpan(ForegroundColorSpan(gold), 2, 3, 0) }
                typeface = resources.getFont(R.font.clock_digits)
                gravity = Gravity.CENTER
                maxLines = 1
                setAutoSizeTextTypeUniformWithConfiguration(8, 26, 1, TypedValue.COMPLEX_UNIT_DIP)
            }, LayoutParams(0, MATCH_PARENT, 1f))
            addView(dial, LayoutParams(dp(15), dp(15)).apply { marginStart = dp(2) })
        }
        val now = java.time.ZonedDateTime.now()
        val previews = ClockFace.entries.associateWith { face ->
            when {
                face.analog -> AnalogFace(context).apply {
                    configure(face, false)
                    updateMoon(now, latitude)
                }
                face.customDigits -> DigitalFace(context)
                else -> digital
            }
        }
        val tiles = previews.mapValues { (face, preview) -> faceChoice(face, preview) }
        lateinit var seconds: Switch
        lateinit var landscape: Switch
        lateinit var sceneTitle: TextView
        fun syncLandscape() {
            landscape.isEnabled = !options.powerSaving && !options.minimal
            landscape.isChecked = options.showLandscape
            sceneTitle.isEnabled = landscape.isEnabled
            sceneTitle.alpha = if (sceneTitle.isEnabled) 1f else .62f
            val mode = when {
                !sceneTitle.isEnabled -> R.string.scene_disabled
                !options.weatherBackground -> R.string.scene_off
                else -> options.scenery?.labelRes ?: R.string.scene_auto
            }
            val title = context.getString(R.string.scenery)
            sceneTitle.text = SpannableStringBuilder(title).apply {
                append("\n").append(context.getString(mode))
                setSpan(RelativeSizeSpan(.82f), title.length, length, 0)
                setSpan(ForegroundColorSpan(gold), title.length, length, 0)
            }
        }
        fun syncFace() {
            tiles.forEach { (face, tile) -> tile.isSelected = options.face == face }
            seconds.setText(if (options.analog) R.string.second_hand_option else R.string.seconds_option)
        }
        fun syncSeconds() {
            seconds.isEnabled = !options.powerSaving
            seconds.isChecked = options.showSeconds
            dial.visibility = if (options.showSeconds) View.VISIBLE else View.GONE
            previews.forEach { (face, view) ->
                when (view) {
                    is AnalogFace -> {
                        view.configure(face, options.powerSaving)
                        view.show(10, 8, 36, options.showSeconds)
                    }
                    is DigitalFace -> {
                        view.configure(face, stacked = false, protect = options.powerSaving)
                        view.show("10", "08", if (options.showSeconds) "36" else "", "")
                    }
                }
            }
        }
        ClockFace.entries.chunked(3).forEachIndexed { rowIndex, faces ->
            val row = LinearLayout(context).apply { isBaselineAligned = false }
            faces.forEachIndexed { index, face ->
                val tile = tiles.getValue(face)
                row.addView(tile, LayoutParams(0, MATCH_PARENT, 1f).apply {
                    if (index > 0) marginStart = dp(8)
                })
                tile.setOnClickListener {
                    if (options.face != face) {
                        options.face = face
                        syncFace()
                        refresh()
                    }
                }
            }
            add(row, if (rowIndex == 0) 0 else 8)
        }
        if (wide) divider()
        val powerNote = label(context.getString(R.string.power_hint), 13f, secondary).apply {
            // Align with the switch caption when the column is wide enough for the hint.
            val narrow = this@ClockSheet.width < dp(if (wide) 648 else 328)
            setPaddingRelative(if (narrow) 0 else dp(30), 0, 0, 0)
            setLineSpacing(dp(1).toFloat(), 1f)
        }
        powerNote.visibility = if (options.powerSaving) View.VISIBLE else View.GONE
        switchRow(R.string.power_saving, R.drawable.ic_clock_power, R.id.power_saving, options.powerSaving) { checked ->
            options.powerSaving = checked
            powerNote.visibility = if (checked) View.VISIBLE else View.GONE
            syncLandscape()
            syncSeconds()
            refresh()
        }
        add(powerNote)
        rowDivider()
        landscape = switchRow(R.string.weather_background, R.drawable.ic_clock_landscape,
            R.id.weather_background, options.showLandscape) {
            if (options.showLandscape != it) {
                options.weatherBackground = it
                syncLandscape()
                refresh()
            }
        }
        sceneTitle = sceneBanner(image, openEditor)
        syncLandscape()
        seconds = switchRow(R.string.seconds_option, R.drawable.ic_clock_seconds, R.id.show_seconds, options.showSeconds) {
            if (options.showSeconds != it) {
                options.seconds = it
                syncSeconds()
                refresh()
            }
        }
        syncSeconds()
        syncFace()
        rowDivider()
        switchRow(R.string.minimal, R.drawable.ic_clock_minimal, R.id.clock_only, options.minimal) {
            options.minimal = it
            syncLandscape()
            refresh()
        }
        rowDivider()
        val times = LinearLayout(context)
        val hint = label("", 13f, secondary).apply { setLineSpacing(dp(1).toFloat(), 1f) }
        fun updateHint() {
            times.visibility = if (options.automatic) View.VISIBLE else View.GONE
            val gestures = context.getString(R.string.gesture_hint)
            hint.text = if (options.automatic) context.getString(R.string.auto_hint, gestures) else gestures
        }
        switchRow(R.string.night_option, R.drawable.ic_clock_night, R.id.auto_dim, options.automatic) {
            options.automatic = it
            updateHint()
            refresh()
        }
        for (start in listOf(true, false)) {
            val button = label("", 16f, gold).apply {
                id = if (start) R.id.dim_start else R.id.dim_end
                gravity = Gravity.CENTER
                minHeight = dp(48)
                background = ripple(panel(0xff0d0d0c.toInt(), 12, 0xff504331.toInt()))
            }
            fun value() = if (start) options.hours.start else options.hours.end
            fun updateText() {
                val date = Calendar.getInstance().apply { set(2000, 0, 1, value() / 60, value() % 60) }
                val label = if (start) R.string.from_time else R.string.until_time
                val time = DateFormat.getTimeFormat(context).format(date.time)
                button.text = SpannableStringBuilder(context.getString(label, time)).apply {
                    val end = length - time.length
                    setSpan(RelativeSizeSpan(0.82f), 0, end, 0)
                    setSpan(ForegroundColorSpan(secondary), 0, end, 0)
                }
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
        add(LinearLayout(context).apply {
            addView(ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setImageResource(R.drawable.ic_clock_help)
            }, dp(20), dp(20))
            addView(hint, LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
        }, 12)
    }
}
