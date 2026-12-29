package com.example.deskclock

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Layout
import android.text.TextPaint
import android.text.format.DateFormat
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.marginStart
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private lateinit var root: ClockLayout
    private lateinit var dateRow: View
    private lateinit var content: View
    private lateinit var hours: ClockDigits
    private lateinit var minutes: ClockDigits
    private lateinit var colon: ClockColon
    private lateinit var seconds: SecondsView
    private lateinit var date: TextView
    private lateinit var weekday: TextView
    private var use24h = true
    private lateinit var analog: AnalogFace
    private lateinit var digits: View
    private lateinit var sideDial: AnalogFace
    private lateinit var customDigits: DigitalFace
    private var hourText = ""
    private val split get() = options.analog && !options.minimal &&
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private lateinit var options: DisplayOptions
    private var sheet: ClockSheet? = null
    private var studio: SceneStudio? = null
    private var sheetId = 0
    private data class ShownDetails(val label: TextView, val weather: String, val air: String)
    private var currentDetails: ShownDetails? = null
    private var forecastPanel: ForecastPanel? = null
    private var dimmed: Boolean? = null

    private val airQuality by lazy { AirQuality(this) { updateSky(ZonedDateTime.now()) } }
    private val weather by lazy { Weather(this) { updateSky(ZonedDateTime.now()) } }
    private lateinit var skyMap: SkyView
    private var lake: WeatherLandscape? = null
    private var resumed = false
    private var skyLocation: Pair<Double, Double>? = null
    private lateinit var sky: TextView
    private lateinit var weatherBar: WeatherBar
    private var locationDialog: AlertDialog? = null
    private var locationFailure: Pair<LocationMode, LocationProblem>? = null

    private var locating: LocationMode? = null
    private var locationDeadline = 0L
    private var awaitingPermission = false
    private var started = false
    private var locationRequest: PhoneLocation? = null

    private val handler = Handler(Looper.getMainLooper())
    private var lastMinute = Long.MIN_VALUE
    private lateinit var localMinute: ZonedDateTime

    private lateinit var dateFormatter: DateTimeFormatter
    private lateinit var weekdayFormatter: DateTimeFormatter
    private lateinit var amPmFormatter: DateTimeFormatter
    private lateinit var twoDigits: Array<String>
    private var dayPeriod = ""

    private val ticker = object : Runnable {
        override fun run() {
            val timestamp = System.currentTimeMillis()
            val interval = options.tickMillis
            updateClock(timestamp)
            // Anchor to the instant read before rendering, even if drawing crosses a minute boundary.
            val next = timestamp + interval - timestamp % interval
            val delay = (next - System.currentTimeMillis()).coerceIn(1L, interval)
            handler.postAtTime(this, SystemClock.uptimeMillis() + delay)
        }
    }

    // 系统时间、时区、语言变化时立即刷新
    private val timeChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            buildFormatters()
            restartTicker()
            forecastPanel?.refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        options = DisplayOptions(getPreferences(MODE_PRIVATE))
        analog = findViewById(R.id.analog)
        sideDial = findViewById(R.id.side_dial)
        digits = findViewById(R.id.digits)
        customDigits = findViewById(R.id.custom_digits)
        root = findViewById(R.id.root)
        dateRow = findViewById(R.id.date_row)
        content = findViewById(R.id.content)
        hours = findViewById(R.id.hours)
        minutes = findViewById(R.id.minutes)
        colon = findViewById(R.id.colon)
        seconds = findViewById(R.id.seconds)
        date = findViewById(R.id.date)
        weekday = findViewById(R.id.weekday)

        skyMap = findViewById(R.id.sky_map)
        skyMap.setOnClickListener { showCelestial() }
        skyMap.setOnLongClickListener { showLocationDialog(); true }
        sky = findViewById(R.id.sky)
        weatherBar = WeatherBar(sky)
        sky.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) sky.post {
                skyLocation?.let { (lat, lon) -> showWeather(lat, lon, ZonedDateTime.now()) }
            }
        }
        dateRow.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) dateRow.post { fitDateSize() }
        }
        content.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) {
                frameClock()
                content.post { fitTimeSize() }
            }
        }
        sky.setOnClickListener {
            if (locating == LocationMode.SATELLITE) finishLocation()
            else if (locating != null) showLocationDialog()
            else if (skyLocation != null) showConditions()
            else requestPhoneLocation()
        }
        sky.setOnLongClickListener { showLocationDialog(); true }

        hideSystemBars()

        root.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) {
                shiftForBurnIn(System.currentTimeMillis() / 60_000L)
            }
        }
        root.selectAdjacent = { direction ->
            if (sheet == null && locationDialog == null && locating == null) {
                val faces = ClockFace.entries
                options.face = faces[(options.face.ordinal + direction + faces.size) % faces.size]
                applyAppearance()
                restartTicker()
                val clock = if (split) sideDial else content
                if (!options.powerSaving && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    clock.animate().cancel()
                    clock.alpha = .62f
                    clock.animate().alpha(1f).setDuration(220L).start()
                }
            }
        }
        root.setOnClickListener { toggleDim() }
        root.setOnLongClickListener { showOptions(); true }
        dateRow.setOnClickListener { showOptions() }
        applyAppearance()

        buildFormatters()
        val prefs = getPreferences(MODE_PRIVATE)
        locating = savedInstanceState?.getString("locationMode")?.let { LocationMode.valueOf(it) }
        locationDeadline = savedInstanceState?.getLong("locationDeadline") ?: 0L
        awaitingPermission = savedInstanceState?.getBoolean("awaitingPermission") == true
        if (!prefs.contains("latitude") && !prefs.getBoolean("askedLocation", false)) {
            requestPhoneLocation()
        }
        val restore = savedInstanceState?.getInt("sheet")
        if (restore != null && restore != 0) root.post {
            if (started && locating == null && !isFinishing) when (restore) {
                R.string.appearance -> {
                    showOptions()
                    savedInstanceState.getBundle("studio")?.let { openStudio(it) }
                }
                R.string.conditions_details -> showConditions()
                R.string.sky_details -> showCelestial()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        started = true
        // Android 8/9 can keep a paused clock visible beside the focused app in split screen.
        registerReceiver(timeChangedReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        })
        // A normal onResume replaces this post with an immediate tick before the first frame.
        lastMinute = Long.MIN_VALUE
        handler.post(ticker)
        startLocationFix()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("sheet", sheetId)
        studio?.let { outState.putBundle("studio", it.saveState()) }
        outState.putString("locationMode", locating?.name)
        outState.putLong("locationDeadline", locationDeadline)
        outState.putBoolean("awaitingPermission", awaitingPermission)
        val dialog = locationDialog?.takeIf { it.isShowing } ?: return
        val failure = locationFailure
        if (failure == null) {
            outState.putBundle("locationInput", dialog.onSaveInstanceState())
        } else {
            outState.putString("failedLocationMode", failure.first.name)
            outState.putString("locationProblem", failure.second.name)
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        if (locating != null || locationDialog != null || isFinishing) return
        val input = savedInstanceState.getBundle("locationInput")
        if (input != null) return showLocationDialog(input)
        val mode = savedInstanceState.getString("failedLocationMode") ?: return
        val problem = savedInstanceState.getString("locationProblem") ?: return
        showLocationFailure(LocationMode.valueOf(mode), LocationProblem.valueOf(problem))
    }

    override fun onStop() {
        started = false
        lake?.stop()
        handler.removeCallbacks(ticker)
        unregisterReceiver(timeChangedReceiver)
        if (!isChangingConfigurations && locationRequest != null) locating = null
        cancelLocationFix(keepDeadline = isChangingConfigurations)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        setConditionsActive(!options.minimal)
        // 部分系统的设置页只会暂停桌钟，返回时不会再次触发 onStart。
        startLocationFix()
        hideSystemBars()
        buildFormatters()
        restartTicker()
    }

    private fun restartTicker() {
        lastMinute = Long.MIN_VALUE
        handler.removeCallbacks(ticker)
        ticker.run()
        root.post { fitTimeSize(); fitDateSize() }
    }

    private fun setConditionsActive(active: Boolean) {
        airQuality.active = active
        weather.active = active
    }

    override fun onPause() {
        resumed = false
        lake?.animate(false)
        setConditionsActive(false)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
        lake?.animate(resumed && hasFocus)
    }

    private fun buildFormatters() {
        val locale = Locale.getDefault()
        if (::dateFormatter.isInitialized && dateFormatter.locale == locale) return
        dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
        weekdayFormatter = DateTimeFormatter.ofPattern("EEEE", locale)
        amPmFormatter = DateTimeFormatter.ofPattern("a", locale)
        twoDigits = Array(60) { "%02d".format(locale, it) }
    }

    private fun updateClock(timestamp: Long) {
        val minute = timestamp / 60_000L
        if (minute != lastMinute) {
            lastMinute = minute
            val now = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
            localMinute = now
            studio?.refreshTime(now)
            val is24h = DateFormat.is24HourFormat(this)
            if (is24h != use24h) {
                use24h = is24h
                content.post { fitTimeSize() }
            }
            val hour = if (is24h) now.hour else (now.hour + 11) % 12 + 1
            hourText = if (is24h) twoDigits[hour] else "%d".format(hour)
            if (digits.isVisible) {
                hours.text = hourText
                minutes.text = twoDigits[now.minute]
            }
            dayPeriod = if (is24h) "" else now.format(amPmFormatter)
            val period = findViewById<TextView>(R.id.period)
            val separatePeriod = !use24h && !options.face.customDigits && (!options.showSeconds || options.analog)
            period.isVisible = options.minimal && separatePeriod
            period.text = dayPeriod
            val today = now.format(dateFormatter)
            val day = weekdayFormatter.format(now)
            val dayLabel = if (separatePeriod)
                getString(R.string.weekday_period, day, dayPeriod) else day
            if (date.text.toString() != today || weekday.text.toString() != dayLabel) {
                date.text = today
                weekday.text = dayLabel
                dateRow.contentDescription = "$today  ${weekday.text}  ${getString(R.string.appearance)}"
                dateRow.post { fitDateSize() }
            }
            applyDim(now)
            if (options.analog || options.face.customDigits) {
                val dial = if (options.face.customDigits) customDigits else if (split) sideDial else analog
                dial.contentDescription = DateFormat.getTimeFormat(this).format(java.util.Date.from(now.toInstant()))
            }
            updateSky(now)
            shiftForBurnIn(minute)
        }
        val second = (timestamp / 1_000 % 60).toInt()
        if (options.analog) {
            val dial = if (split) sideDial else analog
            dial.show(localMinute.hour, localMinute.minute, second, options.showSeconds)
        } else if (options.face.customDigits) {
            customDigits.show(hourText, twoDigits[localMinute.minute],
                if (options.showSeconds) twoDigits[second] else "", dayPeriod)
        } else if (options.showSeconds) seconds.show(second, twoDigits[second], dayPeriod)
    }

    private fun updateSky(now: ZonedDateTime) {
        val prefs = getPreferences(MODE_PRIVATE)
        val lat = prefs.getString("latitude", null)?.toDoubleOrNull()
        val lon = prefs.getString("longitude", null)?.toDoubleOrNull()
        if (options.face == ClockFace.STAR) {
            (if (split) sideDial else analog).updateMoon(now, lat ?: 0.0)
        }
        val onlyTime = options.minimal && locating == null
        sky.isVisible = !onlyTime
        skyMap.isVisible = !onlyTime && lat != null && lon != null
        if (!options.showLandscape || lat == null || lon == null) clearLandscape()
        if (onlyTime) {
            skyLocation = null
            return
        }
        skyLocation = null
        if (locating != null) {
            if (lat != null && lon != null) {
                skyMap.update(now, lat, lon)
                // Rotation can recreate the clock while a fix is pending. Use the saved
                // location without requesting another report for the old coordinates.
                if (options.showLandscape) showLandscape(lat, lon, now, weather.cachedSky(lat, lon))
            }
            weatherBar.message(if (locating == LocationMode.SATELLITE) R.string.locating_satellite else R.string.locating)
            return
        }
        if (lat == null || lon == null) {
            weatherBar.message(R.string.set_location)
            return
        }
        skyLocation = lat to lon
        skyMap.update(now, lat, lon)
        showWeather(lat, lon, now)
    }

    // Reserve space for the sun and moon along the top, anchored at the bottom of the clock.
    private fun frameClock() {
        seconds.hasLandscape = lake != null
        val scale = when {
            lake == null || split -> 1f
            options.analog -> .95f
            else -> .91f
        }
        content.scaleX = scale
        content.scaleY = scale
        content.translationY = (1f - scale) * content.height * .5f
    }

    private fun clearLandscape() {
        if (lake == null) return
        lake?.animate(false)
        lake = null
        root.background = null
        skyMap.hasLandscape = false
        customDigits.hasLandscape = false
        frameClock()
    }

    private fun showWeather(lat: Double, lon: Double, now: ZonedDateTime) {
        val forecast = weather.current(lat, lon)
        val air = airQuality.current(lat, lon)
        currentDetails?.let { renderDetails(it.label, forecast, air) }
        val landscape = !split && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        weatherBar.show(forecast, air, skyMap.isDaylight, landscape, options.powerSaving)
        studio?.updateObserved(forecast.currentSky)
        if (options.showLandscape) showLandscape(lat, lon, now, forecast.currentSky)
    }

    private fun showLandscape(lat: Double, lon: Double, now: ZonedDateTime, observed: WeatherIcon?) {
        val icon = sceneIcon(options.scenery, observed)
        if (lake == null) {
            lake = WeatherLandscape(resources, icon, now, lat, lon)
            root.background = lake
            skyMap.hasLandscape = true
            customDigits.hasLandscape = true
        } else lake?.update(icon, now, lat, lon)
        lake?.brightness = options.sceneBrightness
        lake?.split = split
        frameClock()
        lake?.animate(resumed && hasWindowFocus())
    }

    private fun renderDetails(label: TextView, forecast: ConditionsText, air: ConditionsText) {
        val next = ShownDetails(label, forecast.details, air.details)
        if (next == currentDetails) return
        currentDetails = next
        label.text = buildSpannedString {
            fun details(value: String) {
                value.lines().forEach { line ->
                    if ('°' in line || "AQI" in line) {
                        color(getColor(R.color.time)) { append(line) }
                    } else append(line)
                    append('\n')
                }
            }
            details(forecast.details)
            append('\n')
            details(air.details)
            append('\n')
            append(getText(R.string.weather_credit))
        }
    }

    // Static dialogs should be allowed to time out while the moving clock stays awake.
    private fun updateScreenAwake() {
        root.keepScreenOn = !options.powerSaving || (sheet == null && locationDialog == null)
    }

    private fun openSheet(title: Int, onDismiss: () -> Unit = {}, setup: ClockSheet.() -> Unit) {
        if (sheet != null || locationDialog != null) return
        val panel = ClockSheet(this, title)
        sheet = panel
        sheetId = title
        updateScreenAwake()
        panel.setOnDismissListener {
            onDismiss()
            if (sheet === panel) {
                sheet = null
                sheetId = 0
                updateScreenAwake()
            }
        }
        panel.setup()
        panel.show()
    }

    private fun showConditions() {
        val (lat, lon) = skyLocation ?: return
        openSheet(R.string.conditions_details, {
            forecastPanel?.close()
            forecastPanel = null
            currentDetails = null
        }) {
            val panel = ForecastPanel(context, lat, lon)
            forecastPanel = panel
            add(panel)
            divider()
            caption(R.string.weather_sources)
            val details = TextView(context).apply {
                id = android.R.id.message
                textSize = if (wide) 14f else 15f
                setTextColor(getColor(R.color.secondary))
                setLinkTextColor(getColor(R.color.accent))
                setLineSpacing(resources.displayMetrics.density * (if (wide) 1 else 3), 1f)
                movementMethod = LinkMovementMethod.getInstance()
            }
            renderDetails(details, weather.current(lat, lon, manual = true),
                airQuality.current(lat, lon, manual = true))
            add(details, 7)
            placeButton { showLocationDialog() }
        }
    }

    private fun showCelestial() {
        val (lat, lon) = skyLocation ?: return
        openSheet(R.string.sky_details) {
            add(CelestialPanel(context, lat, lon))
            placeButton { showLocationDialog() }
        }
    }

    private fun showOptions() {
        if (locating != null) finishLocation()
        openSheet(R.string.appearance) {
            val latitude = getPreferences(MODE_PRIVATE).getString("latitude", null)?.toDoubleOrNull()
            controls(options, latitude ?: 0.0, lake?.coverImage() ?: R.drawable.lake_dusk, { openStudio() }) {
                setConditionsActive(!options.minimal)
                applyAppearance()
                restartTicker()
            }
            placeButton { showLocationDialog() }
        }
    }

    private fun openStudio(saved: Bundle? = null) {
        if (studio != null || options.powerSaving || options.minimal) return
        val owner = sheet ?: return
        val current = skyLocation?.let { (lat, lon) -> weather.current(lat, lon) }
        val editor = SceneStudio(this, options, skyLocation, current?.currentSky,
            saved, onApply = { icon, brightness ->
                options.scenery = icon
                options.sceneBrightness = brightness
                options.weatherBackground = true
                owner.dismiss()
                updateSky(ZonedDateTime.now())
            }, onLocation = {
                owner.dismiss()
                showLocationDialog()
            })
        studio = editor
        editor.panel.setOnDismissListener { if (studio === editor) studio = null }
        editor.panel.show()
    }

    private fun applyAppearance() {
        ViewCompat.setStateDescription(root, getString(R.string.scene_change, getString(options.face.label)))
        updateScreenAwake()
        if (options.face == ClockFace.DIGITAL || split) {
            hours.configure(options.face, options.powerSaving)
            minutes.configure(options.face, options.powerSaving)
            colon.configure(options.face)
        }
        skyMap.powerSaving = options.powerSaving
        weather.powerSaving = options.powerSaving
        airQuality.powerSaving = options.powerSaving
        sideDial.isVisible = split
        analog.isVisible = options.analog && !split
        if (options.analog) (if (split) sideDial else analog).configure(options.face, options.powerSaving)
        digits.isVisible = options.face == ClockFace.DIGITAL || split
        customDigits.isVisible = options.face.customDigits
        if (options.face.customDigits) {
            customDigits.configure(options.face,
                resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE,
                options.powerSaving)
        }
        dateRow.isVisible = !options.minimal
        seconds.isVisible = options.showSeconds && options.face == ClockFace.DIGITAL
        applyDim(ZonedDateTime.now())
    }

    private fun requestPhoneLocation(mode: LocationMode = LocationMode.APPROXIMATE) {
        dismissLocationDialog()
        cancelLocationFix()
        locating = mode
        updateSky(ZonedDateTime.now())
        getPreferences(MODE_PRIVATE).edit { putBoolean("askedLocation", true) }
        awaitingPermission = !mode.allowed(this)
        if (!awaitingPermission) {
            startLocationFix()
            return
        }
        // Android 12+ 要求同时请求两个权限，才能让用户选择精确位置。
        val permissions = if (mode == LocationMode.SATELLITE) {
            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        } else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        requestPermissions(permissions, LOCATION_PERMISSION_REQUEST)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != LOCATION_PERMISSION_REQUEST || !awaitingPermission) return
        awaitingPermission = false
        startLocationFix()
    }

    private fun startLocationFix() {
        val mode = locating ?: return
        if (!started || awaitingPermission || locationRequest != null) return
        // 授权后才开始计时，旋转屏幕时沿用原来的截止时间。
        if (locationDeadline == 0L) locationDeadline = SystemClock.elapsedRealtime() + mode.timeoutMs
        val request = PhoneLocation(this, mode, onFix = { lat, lon, cached ->
            saveLocation(lat, lon)
            if (cached) Toast.makeText(this, R.string.recent_location, Toast.LENGTH_LONG).show()
        }, onFailure = { problem -> showLocationFailure(mode, problem) })
        locationRequest = request
        request.start(locationDeadline)
    }

    private fun cancelLocationFix(keepDeadline: Boolean = false) {
        locationRequest?.cancel()
        locationRequest = null
        if (!keepDeadline) locationDeadline = 0L
    }

    private fun finishLocation() {
        locating = null
        awaitingPermission = false
        cancelLocationFix()
        updateSky(ZonedDateTime.now())
    }

    private fun saveLocation(lat: Double, lon: Double) {
        getPreferences(MODE_PRIVATE).edit {
            putString("latitude", lat.toString())
            putString("longitude", lon.toString())
        }
        finishLocation()
    }

    private fun showLocationFailure(mode: LocationMode, problem: LocationProblem) {
        finishLocation()
        if (locationDialog != null || !started) return
        val satellite = mode == LocationMode.SATELLITE
        val message = when (problem) {
            LocationProblem.PERMISSION -> if (satellite) R.string.satellite_permission else R.string.location_permission
            LocationProblem.DISABLED -> R.string.location_disabled
            LocationProblem.NO_PROVIDER -> if (satellite) R.string.satellite_disabled else R.string.no_network_location
            LocationProblem.TIMEOUT -> if (satellite) R.string.satellite_timeout else R.string.location_timeout
        }
        val builder = AlertDialog.Builder(this)
            .setTitle(R.string.location)
            .setMessage(message)
            .setNeutralButton(R.string.enter_location) { _, _ ->
                dismissLocationDialog()
                showLocationDialog()
            }
        val openSettings = problem == LocationProblem.PERMISSION || problem == LocationProblem.DISABLED ||
            (satellite && problem == LocationProblem.NO_PROVIDER)
        if (openSettings) {
            builder.setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.open_settings) { _, _ ->
                    dismissLocationDialog()
                    val intent = if (problem == LocationProblem.PERMISSION) {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
                    } else Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    try {
                        startActivity(intent)
                        locating = mode // 从设置返回后重试一次。
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    }
                }
        } else {
            builder.setNegativeButton(R.string.retry) { _, _ -> requestPhoneLocation(mode) }
            if (satellite) {
                builder.setPositiveButton(R.string.use_phone_location) { _, _ -> requestPhoneLocation() }
            } else {
                builder.setPositiveButton(R.string.use_satellite) { _, _ -> requestPhoneLocation(LocationMode.SATELLITE) }
            }
        }
        trackDialog(builder.create(), mode to problem)
    }

    private fun trackDialog(
        dialog: AlertDialog,
        failure: Pair<LocationMode, LocationProblem>? = null,
        input: Bundle? = null
    ) {
        locationDialog = dialog
        locationFailure = failure
        updateScreenAwake()
        dialog.setOnDismissListener {
            if (locationDialog === dialog) {
                locationDialog = null
                updateScreenAwake()
            }
        }
        // 恢复可见弹窗时 Android 会自行调用 show()。
        if (input != null) dialog.onRestoreInstanceState(input) else dialog.show()
    }

    private fun dismissLocationDialog() {
        val dialog = locationDialog ?: return
        locationDialog = null
        dialog.dismiss()
        updateScreenAwake()
    }

    private fun showLocationDialog(input: Bundle? = null) {
        finishLocation()
        if (locationDialog != null) return
        val prefs = getPreferences(MODE_PRIVATE)
        val builder = AlertDialog.Builder(this)
        val fields = View.inflate(builder.context, R.layout.dialog_location, null)
        val latitude = fields.findViewById<EditText>(R.id.latitude)
        val longitude = fields.findViewById<EditText>(R.id.longitude)
        latitude.setText(prefs.getString("latitude", ""))
        longitude.setText(prefs.getString("longitude", ""))
        val dialog = builder
            .setTitle(R.string.location)
            .setView(fields)
            .setNeutralButton(R.string.use_phone_location, null)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        trackDialog(dialog, input = input)
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { requestPhoneLocation() }
        fields.findViewById<View>(R.id.satellite).setOnClickListener { requestPhoneLocation(LocationMode.SATELLITE) }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            fun read(field: EditText, limit: Double): Double? {
                val value = field.text.toString().trim().replace(',', '.').toDoubleOrNull()
                if (value != null && value in -limit..limit) return value
                field.error = field.hint
                field.requestFocus()
                return null
            }
            val lat = read(latitude, 90.0) ?: return@setOnClickListener
            val lon = read(longitude, 180.0) ?: return@setOnClickListener
            saveLocation(lat, lon)
            dialog.dismiss()
        }
    }

    override fun onDestroy() {
        clearLandscape()
        studio?.panel?.dismiss()
        sheet?.dismiss()
        dismissLocationDialog()
        airQuality.close()
        weather.close()
        super.onDestroy()
    }

    private fun fitDateSize() {
        val icon = findViewById<View>(R.id.settings_icon)
        val width = dateRow.width - icon.measuredWidth - icon.marginStart - dateRow.paddingLeft - dateRow.paddingRight -
            weekday.marginStart - weekday.compoundPaddingStart
        if (width <= 0 || date.text.isEmpty()) return
        val maxSize = resources.getDimension(R.dimen.date_size)
        val paint = TextPaint(date.paint).apply { textSize = maxSize }
        val natural = Layout.getDesiredWidth(date.text, paint) + Layout.getDesiredWidth(weekday.text, paint)
        val size = minOf(maxSize, maxSize * (width - 2) / natural).coerceAtLeast(1f)
        date.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        weekday.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
    }

    // 日出日落、日期、天气各自占用实际高度，数字只使用中间的剩余空间。
    private fun fitTimeSize() {
        if (!digits.isVisible) return
        val availW = (content.width - content.paddingLeft - content.paddingRight).toFloat()
        val availH = content.height.toFloat() - (if (options.minimal) 18 else 4) * resources.displayMetrics.density
        if (availW <= 0 || availH <= 0) return

        val landscape = colon.isVisible
        val showDial = options.showSeconds && !options.analog
        val dialRatio = if (!showDial) 0f else if (landscape) 0.48f else 0.37f
        val probe = 100f
        val paint = TextPaint(hours.paint).apply { textSize = probe }
        val line = (paint.descent() - paint.ascent()) / probe
        val pair = twoDigits[0]
        val digitsWidth = paint.measureText(if (landscape) "$pair:$pair" else pair) / probe
        val byWidth = if (landscape) {
            (availW - (if (showDial) seconds.marginStart else 0)) / (digitsWidth + dialRatio)
        } else availW / digitsWidth
        val byHeight = if (landscape) availH / line else availH / (2 * line + dialRatio)
        val size = minOf(byWidth * 0.97f, byHeight).coerceAtLeast(1f)
        hours.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        minutes.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        if (showDial) seconds.fit(size * dialRatio, use24h)
        if (landscape) {
            // Align the separator and the seconds dial with the visible numeral height.
            colon.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            val bounds = Rect()
            hours.paint.getTextBounds(pair, 0, pair.length, bounds)
            val center = bounds.centerY()
            seconds.translationY = center - (hours.paint.ascent() + hours.paint.descent()) / 2
            colon.translationY = seconds.translationY
        } else {
            // 收紧两行大数字之间的留白，给秒数和日期多留一点间隔。
            hours.translationY = 0.028f * size
            minutes.translationY = -0.028f * size
            seconds.translationY = -0.02f * size
        }
    }

    // Triangle waves spread time evenly across the travel range, including near the ends.
    private fun shiftForBurnIn(minute: Long) {
        fun wave(period: Int): Float = 1f - abs(4f * Math.floorMod(minute, period.toLong()) / period - 2f)
        val protect = options.powerSaving
        val scale = if (protect) 0.88f else 1f
        root.scaleX = scale
        root.scaleY = scale
        if (protect) {
            // Translate the scaled view within its own margins. Scrolling this far would clip it.
            root.scrollTo(0, 0)
            fun travel(size: Int) = ((1f - scale) * size / 2).toInt()
            root.translationX = (wave(43) * travel(root.width)).roundToInt().toFloat()
            root.translationY = (wave(53) * travel(root.height)).roundToInt().toFloat()
        } else {
            root.translationX = 0f
            root.translationY = 0f
            val range = resources.displayMetrics.density * 6
            root.scrollTo((wave(23) * range).roundToInt(), (wave(29) * range).roundToInt())
        }
    }

    private fun toggleDim() {
        val now = ZonedDateTime.now()
        options.toggle(now)
        applyDim(now)
    }

    private fun applyDim(now: ZonedDateTime) {
        val dim = options.dimmed(now)
        // Reduce emitted light on OLED without replacing the phone's daytime auto-brightness.
        val intensity = if (dim) 0.4f else 1f
        root.alpha = if (options.powerSaving) intensity * 0.62f else intensity
        if (dimmed == dim) return
        dimmed = dim
        window.attributes = window.attributes.apply {
            screenBrightness = if (dim) 0.02f
            else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1
    }
}
