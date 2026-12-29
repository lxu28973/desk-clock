package com.example.deskclock

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.view.ViewCompat
import androidx.core.view.isNotEmpty
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.text.NumberFormat
import java.util.Date
import kotlin.math.roundToInt

// The preview is a panorama even on a portrait phone. Match its artwork and ridge.
internal fun landscapeResources(context: Context) = context.createConfigurationContext(
    Configuration().apply { orientation = Configuration.ORIENTATION_LANDSCAPE }
).resources

internal val WeatherIcon.labelRes get() = when (this) {
    WeatherIcon.CLEAR -> R.string.weather_clear
    WeatherIcon.PARTLY_CLOUDY -> R.string.scene_partly
    WeatherIcon.CLOUD -> R.string.scene_cloud
    WeatherIcon.FOG -> R.string.weather_fog
    WeatherIcon.RAIN -> R.string.weather_rain
    WeatherIcon.SNOW -> R.string.weather_snow
    WeatherIcon.STORM -> R.string.scene_storm
}

/** A local draft. Only Apply writes preferences, and no preview time is ever sent to the clock. */
internal class SceneStudio(
    activity: Activity, options: DisplayOptions, place: Pair<Double, Double>?,
    private var observed: WeatherIcon?, saved: Bundle?,
    onApply: (WeatherIcon?, Int) -> Unit, onLocation: () -> Unit
) {
    val panel = ClockSheet(activity, R.string.scenery)
    private val context = panel.context
    private val density = context.resources.displayMetrics.density
    private val compact = panel.wide && context.resources.configuration.screenHeightDp < 350
    private fun dp(value: Int) = (density * value).roundToInt()
    private val gold = context.getColor(R.color.accent)
    private val ivory = context.getColor(R.color.time)
    private val muted = context.getColor(R.color.secondary)
    private val demo = place == null
    private var zone = if (demo) ZoneId.of("Asia/Shanghai") else ZoneId.systemDefault()
    private val now = ZonedDateTime.now(zone)
    private var start = now.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    private var end = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    private var use24h = DateFormat.is24HourFormat(context)
    private fun timeFormat() = DateFormat.getTimeFormat(context).apply { timeZone = java.util.TimeZone.getTimeZone(zone) }
    private var format = timeFormat()
    private var selection = if (saved == null) options.scenery
        else WeatherIcon.entries.find { it.name == saved.getString("scene") }
    private val icon get() = sceneIcon(selection, observed)
    private val latitude = place?.first ?: 31.23
    private val longitude = place?.second ?: 121.47
    private val art = WeatherLandscape(landscapeResources(context), icon, now, latitude, longitude, preview = true)
    private val time = label(26f, ivory).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        maxLines = 1
        setAutoSizeTextTypeUniformWithConfiguration(13, 26, 1, TypedValue.COMPLEX_UNIT_SP)
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        setShadowLayer(dp(4).toFloat(), 0f, 1f, 0xff000000.toInt())
    }
    private val events = label(12f, gold).apply {
        id = R.id.scenery_label
        gravity = Gravity.CENTER_VERTICAL or Gravity.END
        maxLines = 2
        fontFeatureSettings = "tnum"
        setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, TypedValue.COMPLEX_UNIT_SP)
        setShadowLayer(dp(3).toFloat(), 0f, 1f, 0xff000000.toInt())
    }
    private val hint = label(if (panel.wide) 12f else 13f, muted).apply { gravity = Gravity.START; minLines = 2 }
    private enum class Position { NOW, SUNRISE, SUNSET, MANUAL }
    private var position = Position.entries.find { it.name == saved?.getString("position") } ?: Position.NOW
    private var playing = false
    private var resumeAt = 0L
    private var resumeInstant = 0L
    private var instant = saved?.getLong("time") ?: now.toInstant().toEpochMilli()
    private val timeline = slider(R.id.scenery_timeline, R.string.scene_preview,
        ((end - start) / 60_000L).toInt() - 1, ((instant - start) / 60_000L).toInt()) { _, minute ->
        stop()
        position = Position.MANUAL
        instant = start + minute * 60_000L
        showTime()
    }
    private val sunrise = shortcut(R.id.scenery_sunrise, R.string.sunrise, R.drawable.ic_scene_sunrise) {
        jump(Position.SUNRISE)
    }
    private val sunset = shortcut(R.id.scenery_sunset, R.string.sunset, R.drawable.ic_scene_sunset) {
        jump(Position.SUNSET)
    }
    private lateinit var scale: DayScale
    private val play = shortcut(R.id.scenery_play, R.string.scene_play, R.drawable.ic_scene_play) {
        if (playing) stop() else {
            if (instant >= end - 60_000L) instant = start
            playFromHere()
        }
    }
    private val tiles = mutableMapOf<WeatherIcon?, View>()

    private fun label(size: Float, color: Int) = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = size
        setTextColor(color)
    }

    private fun surface(fill: Int, radius: Int, edge: Int = 0) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (edge != 0) setStroke(dp(1), edge)
    }

    private fun button(viewId: Int, title: Int, primary: Boolean = false, clicked: (TextView) -> Unit) =
        label(14f, if (primary) 0xff251c12.toInt() else gold).apply {
            id = viewId
            setText(title)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minHeight = dp(48)
            background = RippleDrawable(ColorStateList.valueOf(0x26ffffff),
                surface(if (primary) gold else 0x12e9d2a1, 14), null)
            setOnClickListener { clicked(this) }
        }

    private fun shortcut(viewId: Int, title: Int, iconId: Int, clicked: (TextView) -> Unit) =
        button(viewId, title, clicked = clicked).apply {
            setCompoundDrawablesWithIntrinsicBounds(0, iconId, 0, 0)
            compoundDrawablePadding = dp(2)
            maxLines = 1
            setPadding(dp(2), dp(5), dp(2), 0)
            setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, TypedValue.COMPLEX_UNIT_SP)
        }

    private fun jump(target: Position) {
        stop()
        position = target
        if (target == Position.NOW) refreshTime(ZonedDateTime.now()) else {
            instant = (if (target == Position.SUNRISE) scale.sunrise else scale.sunset) ?: return
            showTime()
        }
    }

    // Exclude time behind another window from both playback and the weather crossfade.
    private var started = false
    private var pausedAt = SystemClock.uptimeMillis()
    private var hiddenMillis = 0L
    private fun animationTime() = (if (pausedAt >= 0) pausedAt else SystemClock.uptimeMillis()) - hiddenMillis

    private fun renderFrame() {
        art.previewTime(icon, instant, animationTime(), started && ValueAnimator.areAnimatorsEnabled())
    }

    private fun slider(viewId: Int, title: Int, limit: Int, initial: Int, minimum: Int = 0, moved: (SeekBar, Int) -> Unit) =
        SeekBar(context).apply {
            id = viewId
            contentDescription = context.getString(title)
            max = limit
            min = minimum
            progress = initial
            thumbTintList = ColorStateList.valueOf(gold)
            progressTintList = ColorStateList.valueOf(gold)
            progressBackgroundTintList = ColorStateList.valueOf(0xff4b4a48.toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) moved(bar, progress)
                }
                override fun onStartTrackingTouch(bar: SeekBar) {
                    if (viewId == R.id.scenery_timeline) stop()
                }
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }

    private val preview = object : FrameLayout(context), Runnable {
        override fun onMeasure(w: Int, h: Int) {
            val height = MeasureSpec.getSize(w) / 2
            val limit = when {
                compact -> dp(114)
                panel.wide -> dp(140)
                else -> height
            }
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(minOf(height, limit), MeasureSpec.EXACTLY))
        }
        override fun onWindowFocusChanged(focused: Boolean) {
            super.onWindowFocusChanged(focused)
            if (focused) restart() else suspendFrames()
        }
        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            if (visibility == VISIBLE) restart() else suspendFrames()
        }
        override fun onDetachedFromWindow() {
            suspendFrames()
            super.onDetachedFromWindow()
        }
        private fun suspendFrames() {
            removeCallbacks(this)
            if (pausedAt < 0) pausedAt = SystemClock.uptimeMillis()
        }
        fun restart() {
            removeCallbacks(this)
            run()
        }
        override fun run() {
            if (!isAttachedToWindow || !hasWindowFocus() || windowVisibility != VISIBLE) return suspendFrames()
            started = true
            if (pausedAt >= 0) {
                hiddenMillis += SystemClock.uptimeMillis() - pausedAt
                pausedAt = -1L
                if (playing) anchorPlayback()
            }
            val uptime = animationTime()
            val animate = ValueAnimator.areAnimatorsEnabled()
            play.isEnabled = animate
            if (playing && !animate) stop()
            if (playing) {
                instant = resumeInstant + (end - start) * (uptime - resumeAt) / PLAY_MS
                if (instant >= end) {
                    instant = end - 1
                    stop()
                }
                showTime()
            }
            art.previewTime(icon, instant, uptime, animate)
            if (animate) postDelayed(this, if (playing) 40L else 64L)
        }
    }

    init {
        art.brightness = saved?.getInt("brightness") ?: options.sceneBrightness
        preview.apply {
            id = R.id.scenery_preview
            background = surface(0xff080c14.toInt(), 18)
            clipToOutline = true
            addView(View(context).apply { background = art }, MATCH_PARENT, MATCH_PARENT)
            // Keep the preview time and solar events separate even with large 12-hour labels.
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(dp(13), dp(7), dp(13), 0)
                background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(0, 0x9904070b.toInt()))
                addView(time, LayoutParams(0, MATCH_PARENT, 1.15f))
                addView(events, LayoutParams(0, MATCH_PARENT, 1f))
            }, FrameLayout.LayoutParams(MATCH_PARENT, dp(52), Gravity.BOTTOM))
        }
        panel.add(preview)
        styleTimeline()
        panel.add(timeline, height = dp(48))
        panel.add(LinearLayout(context).apply {
            isBaselineAligned = false
            fun item(view: View) {
                val params = LayoutParams(0, dp(48), 1f)
                if (isNotEmpty()) params.marginStart = dp(6)
                addView(view, params)
            }
            item(play)
            item(sunrise)
            item(sunset)
            item(shortcut(R.id.scenery_now, R.string.scene_now, R.drawable.ic_scene_now) {
                jump(Position.NOW)
            })
        })
        if (panel.wide) panel.add(hint, 7)
        panel.divider()
        val modes = listOf(null) + WeatherIcon.entries
        val ids = intArrayOf(R.id.scene_auto, R.id.scene_clear, R.id.scene_partly, R.id.scene_cloud,
            R.id.scene_fog, R.id.scene_rain, R.id.scene_snow, R.id.scene_storm)
        val tileHeight = if (compact) 56 else 62
        for (row in 0..1) {
            val line = LinearLayout(context)
            for (col in 0..3) {
                val index = row * 4 + col
                val mode = modes[index]
                val tile = choice(ids[index], mode)
                tiles[mode] = tile
                line.addView(tile, LayoutParams(0, dp(tileHeight), 1f).apply { if (col > 0) marginStart = dp(6) })
                tile.setOnClickListener {
                    selection = mode
                    selectTile()
                }
            }
            panel.add(line, if (row == 0) 0 else 6)
        }
        if (!panel.wide) panel.add(hint, 9)
        val percent = label(14f, gold)
        val formatter = NumberFormat.getPercentInstance()
        val brightness = slider(R.id.backdrop_intensity, R.string.scene_dim, 100, art.brightness, 25) { bar, value ->
            art.brightness = value
            percent.text = formatter.format(value / 100.0)
            ViewCompat.setStateDescription(bar, percent.text)
        }
        percent.text = formatter.format(art.brightness / 100.0)
        ViewCompat.setStateDescription(brightness, percent.text)
        panel.add(LinearLayout(context).apply {
            addView(label(14f, ivory).apply { setText(R.string.scene_dim); gravity = Gravity.START },
                LayoutParams(0, WRAP_CONTENT, 1f))
            addView(percent)
        }, 9)
        panel.add(brightness, height = dp(48))
        panel.addAction(button(R.id.scenery_done, if (place == null) R.string.scene_place else R.string.scene_apply, true) {
            panel.dismiss()
            if (place == null) onLocation() else onApply(selection, art.brightness)
        })
        play.isEnabled = ValueAnimator.areAnimatorsEnabled()
        positionInDay(now, saved?.getString("zone")?.let { ZoneId.of(it) } ?: zone)
        showEvents()
        selectTile()
        showTime()
        if (saved?.getBoolean("playing") == true && play.isEnabled) playFromHere()
    }

    // A manual preview keeps its local clock reading. Event shortcuts track the new day's events.
    private fun positionInDay(current: ZonedDateTime, oldZone: ZoneId) {
        instant = when (position) {
            Position.NOW -> current.toInstant().toEpochMilli()
            Position.SUNRISE -> scale.sunrise
            Position.SUNSET -> scale.sunset
            Position.MANUAL -> {
                if (zone == oldZone && instant in start until end) return
                val clock = Instant.ofEpochMilli(instant).atZone(oldZone).toLocalTime()
                current.toLocalDate().atTime(clock).atZone(zone).toInstant().toEpochMilli()
                    .takeIf { it in start until end }
            }
        } ?: run {
            position = Position.NOW
            current.toInstant().toEpochMilli()
        }
        if (playing) anchorPlayback()
    }

    fun refreshTime(now: ZonedDateTime) {
        val current = if (demo) now.withZoneSameInstant(zone) else now
        val oldZone = zone
        val newDay = current.zone != zone || current.toInstant().toEpochMilli() !in start until end
        val is24h = DateFormat.is24HourFormat(context)
        val changedFormat = is24h != use24h
        if (newDay) {
            zone = current.zone
            val date = current.toLocalDate()
            start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            timeline.max = ((end - start) / 60_000L).toInt() - 1
            styleTimeline()
        }
        if (newDay || changedFormat) {
            use24h = is24h
            format = timeFormat()
            showEvents()
        }
        if (newDay || position == Position.NOW) positionInDay(current, oldZone)
        if (newDay || changedFormat || position == Position.NOW) showTime()
        if (play.isEnabled != ValueAnimator.areAnimatorsEnabled()) preview.restart()
    }

    private fun styleTimeline() {
        timeline.progressTintList = null
        timeline.progressBackgroundTintList = null
        scale = DayScale(density, start, end, latitude, longitude)
        timeline.progressDrawable = scale
        timeline.splitTrack = false
        timeline.thumb = surface(ivory, 10, gold).apply { setSize(dp(18), dp(18)) }
        timeline.thumbOffset = dp(9)
        timeline.thumbTintList = null
        timeline.setPaddingRelative(dp(12), 0, dp(12), 0)
    }

    private fun showEvents() {
        events.text = buildSpannedString {
            fun event(view: TextView, epoch: Long?) {
                view.isEnabled = epoch != null
                view.alpha = if (view.isEnabled) 1f else .42f
                val value = epoch?.let { format.format(Date(it)) } ?: "—"
                view.contentDescription = if (epoch == null) view.text else "${view.text}  $value"
                append(view.text).append('\u2002')
                color(ivory) { append(value) }
            }
            event(sunrise, scale.sunrise)
            append('\n')
            event(sunset, scale.sunset)
        }
        if (scale.sunrise == null && scale.sunset == null) events.setText(R.string.scene_preview_label)
    }

    private fun choice(viewId: Int, mode: WeatherIcon?): View {
        val text = context.getString(mode?.labelRes ?: R.string.scene_switch)
        val caption = label(12f, ivory).apply {
            this.text = text
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        val graphic = if (mode == null) android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ic_clock_weather)
        } else object : View(context) {
            val symbol = WeatherIconSpan(context, mode, true)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(16).toFloat() }
            override fun onDraw(canvas: Canvas) {
                val baseline = (height - paint.descent() - paint.ascent()) / 2
                symbol.draw(canvas, " ", 0, 1, (width - 1.5f * paint.textSize) / 2, 0,
                    baseline.roundToInt(), height, paint)
            }
        }
        return object : LinearLayout(context) {
            override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(info)
                info.describeChoice(isSelected)
            }
        }.apply {
            id = viewId
            isFocusable = true
            contentDescription = text
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(graphic, MATCH_PARENT, dp(27))
            addView(caption, MATCH_PARENT, dp(20))
        }
    }

    fun updateObserved(value: WeatherIcon?) {
        if (observed == value) return
        observed = value
        if (selection == null) updateScene()
    }

    private fun selectTile() {
        tiles.forEach { (mode, view) ->
            val active = selection == mode
            view.isSelected = active
            view.background = RippleDrawable(ColorStateList.valueOf(0x22ffedcc),
                surface(if (active) 0xff362b20.toInt() else 0xff101114.toInt(),
                    13, if (active) gold else 0x17ffffff), null)
        }
        updateScene()
    }

    private fun updateScene() {
        hint.setText(when {
            demo -> R.string.scene_demo
            selection != null -> R.string.scene_hint_manual
            observed == null -> R.string.scene_hint_offline
            else -> R.string.scene_hint
        })
        renderFrame()
    }

    private fun anchorPlayback() {
        resumeAt = animationTime()
        resumeInstant = instant
    }

    private fun playFromHere() {
        position = Position.MANUAL
        anchorPlayback()
        playing = true
        play.setText(R.string.scene_pause)
        play.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_scene_pause, 0, 0)
    }

    private fun stop() {
        if (!playing) return
        playing = false
        play.setText(R.string.scene_play)
        play.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_scene_play, 0, 0)
    }

    private fun showTime() {
        timeline.progress = ((instant - start) / 60_000L).toInt()
        time.text = format.format(Date(instant))
        timeline.contentDescription = context.getString(R.string.scene_at, time.text)
        if (!playing) renderFrame()
    }

    fun saveState() = Bundle().apply {
        putString("scene", selection?.name)
        putInt("brightness", art.brightness)
        putLong("time", instant)
        putString("zone", zone.id)
        putString("position", position.name)
        putBoolean("playing", playing)
    }

    private companion object {
        const val PLAY_MS = 36_000L
    }
}
