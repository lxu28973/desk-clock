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
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextPaint
import android.text.format.DateFormat
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.text.scale
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.marginStart
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : Activity() {

    private lateinit var root: View
    private lateinit var dateRow: View
    private lateinit var content: View
    private lateinit var hours: TextView
    private lateinit var minutes: TextView
    private lateinit var seconds: SecondsView
    private lateinit var date: TextView
    private lateinit var weekday: TextView
    private var use24h = true

    private val airQuality by lazy { AirQuality(this) { updateSky(ZonedDateTime.now()) } }
    private val weather by lazy { Weather(this) { updateSky(ZonedDateTime.now()) } }
    private lateinit var skyMap: SkyView
    private var skyLocation: Pair<Double, Double>? = null
    private lateinit var sky: TextView
    private var locationDialog: AlertDialog? = null

    private var locating: LocationMode? = null
    private var awaitingPermission = false
    private var started = false
    private var locationRequest: PhoneLocation? = null

    private val handler = Handler(Looper.getMainLooper())
    private var lastMinute = -1

    private lateinit var dateFormatter: DateTimeFormatter
    private lateinit var weekdayFormatter: DateTimeFormatter
    private lateinit var amPmFormatter: DateTimeFormatter
    private lateinit var twoDigits: Array<String>
    private var dayPeriod = ""

    private val ticker = object : Runnable {
        override fun run() {
            updateClock()
            // 对齐到下一个整秒，避免秒数跳变不均匀
            val delay = 1000 - (System.currentTimeMillis() % 1000)
            handler.postAtTime(this, SystemClock.uptimeMillis() + delay)
        }
    }

    // 系统时间、时区、语言变化时立即刷新
    private val timeChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            buildFormatters()
            lastMinute = -1
            updateClock()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        root = findViewById(R.id.root)
        dateRow = findViewById(R.id.date_row)
        content = findViewById(R.id.content)
        hours = findViewById(R.id.hours)
        minutes = findViewById(R.id.minutes)
        seconds = findViewById(R.id.seconds)
        date = findViewById(R.id.date)
        weekday = findViewById(R.id.weekday)

        skyMap = findViewById(R.id.sky_map)
        skyMap.setOnClickListener { toggleDim() }
        skyMap.setOnLongClickListener { showLocationDialog(); true }
        sky = findViewById(R.id.sky)
        sky.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) sky.post {
                skyLocation?.let { (lat, lon) -> showWeather(lat, lon) }
            }
        }
        dateRow.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) dateRow.post { fitDateSize() }
        }
        content.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) content.post { fitTimeSize() }
        }
        sky.setOnClickListener {
            if (locating == LocationMode.SATELLITE) finishLocation()
            else if (locating != null) showLocationDialog()
            else if (skyLocation != null) showConditions()
            else requestPhoneLocation()
        }
        sky.setOnLongClickListener { showLocationDialog(); true }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        // 点击屏幕切换夜间暗光模式
        root.setOnClickListener { toggleDim() }
        applyDim()

        buildFormatters()
        val prefs = getPreferences(MODE_PRIVATE)
        locating = savedInstanceState?.getString("locationMode")?.let { LocationMode.valueOf(it) }
        awaitingPermission = savedInstanceState?.getBoolean("awaitingPermission") == true
        if (!prefs.contains("latitude") && !prefs.getBoolean("askedLocation", false)) {
            requestPhoneLocation()
        }
    }

    override fun onStart() {
        super.onStart()
        started = true
        startLocationFix()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("locationMode", locating?.name)
        outState.putBoolean("awaitingPermission", awaitingPermission)
    }

    override fun onStop() {
        started = false
        if (!isChangingConfigurations && locationRequest != null) locating = null
        cancelLocationFix()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        airQuality.active = true
        weather.active = true
        // 部分系统的设置页只会暂停桌钟，返回时不会再次触发 onStart。
        startLocationFix()
        hideSystemBars()
        registerReceiver(timeChangedReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        })
        buildFormatters()
        lastMinute = -1
        handler.removeCallbacks(ticker)
        ticker.run()
        root.post { fitTimeSize() }
    }

    override fun onPause() {
        airQuality.active = false
        weather.active = false
        super.onPause()
        handler.removeCallbacks(ticker)
        unregisterReceiver(timeChangedReceiver)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun buildFormatters() {
        val locale = Locale.getDefault()
        if (::dateFormatter.isInitialized && dateFormatter.locale == locale) return
        dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
        weekdayFormatter = DateTimeFormatter.ofPattern("EEEE", locale)
        amPmFormatter = DateTimeFormatter.ofPattern("a", locale)
        twoDigits = Array(60) { "%02d".format(locale, it) }
    }

    private fun updateClock() {
        val now = ZonedDateTime.now()
        if (now.minute != lastMinute) {
            lastMinute = now.minute
            val is24h = DateFormat.is24HourFormat(this)
            if (is24h != use24h) {
                use24h = is24h
                content.post { fitTimeSize() }
            }
            val hour = if (is24h) now.hour else (now.hour + 11) % 12 + 1
            hours.text = if (is24h) twoDigits[hour] else "%d".format(hour)
            minutes.text = twoDigits[now.minute]
            dayPeriod = if (is24h) "" else now.format(amPmFormatter)
            val today = now.format(dateFormatter)
            if (date.text.toString() != today) {
                date.text = today
                weekday.text = now.format(weekdayFormatter)
                dateRow.post { fitDateSize() }
            }
            updateSky(now)
            shiftForBurnIn(now.toEpochSecond() / 60)
        }
        seconds.show(now.second, twoDigits[now.second], dayPeriod)
    }

    private fun updateSky(now: ZonedDateTime) {
        val prefs = getPreferences(MODE_PRIVATE)
        val lat = prefs.getString("latitude", null)?.toDoubleOrNull()
        val lon = prefs.getString("longitude", null)?.toDoubleOrNull()
        skyMap.visibility = if (lat != null && lon != null) View.VISIBLE else View.GONE
        skyLocation = null
        if (locating != null) {
            if (lat != null && lon != null) skyMap.update(now, lat, lon)
            sky.setText(if (locating == LocationMode.SATELLITE) R.string.locating_satellite else R.string.locating)
            return
        }
        if (lat == null || lon == null) {
            sky.setText(R.string.set_location)
            return
        }
        skyLocation = lat to lon
        skyMap.update(now, lat, lon)
        showWeather(lat, lon)
    }

    private fun showWeather(lat: Double, lon: Double) {
        val forecast = weather.current(lat, lon)
        val air = airQuality.current(lat, lon)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val text = SpannableStringBuilder()
        forecast.icon?.let {
            text.append("\u00a0", WeatherIconSpan(this, it, skyMap.isDaylight), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        text.color(getColor(R.color.time)) { scale(1.20f) { append(forecast.headline) } }
        // 小屏幕优先显示天气读数，避免图标单独占一行。
        if (forecast.icon != null && Layout.getDesiredWidth(text, sky.paint) > sky.width) {
            text.delete(0, 1)
        }
        val separator = "  ·  "
        val metrics = (forecast.metrics + air.headline).joinToString(separator)
        if (sky.width > 0 && forecast.metrics.isNotEmpty() && Layout.getDesiredWidth(metrics, sky.paint) > sky.width) {
            text.append("\n").append(forecast.metrics.joinToString(separator)).append("\n").append(air.headline)
        } else {
            val split = text.length
            text.color(getColor(R.color.sun_track)) { append("\u2003│\u2003") }
            val end = text.length
            text.append(metrics)
            if (!landscape || (sky.width > 0 && Layout.getDesiredWidth(text, sky.paint) > sky.width)) {
                text.replace(split, end, "\n")
            }
        }
        sky.text = text
    }

    private fun showConditions() {
        val (lat, lon) = skyLocation ?: return
        val message = buildSpannedString {
            append(weather.current(lat, lon).details)
            append("\n\n")
            append(airQuality.current(lat, lon).details)
            append("\n\n")
            append(getText(R.string.weather_credit))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.conditions_details)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
        dialog.findViewById<TextView>(android.R.id.message)?.movementMethod =
            LinkMovementMethod.getInstance()
    }

    private fun requestPhoneLocation(mode: LocationMode = LocationMode.APPROXIMATE) {
        dismissLocationDialog()
        cancelLocationFix()
        locating = mode
        updateSky(ZonedDateTime.now())
        getPreferences(MODE_PRIVATE).edit().putBoolean("askedLocation", true).apply()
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
        val request = PhoneLocation(this, mode, onFix = { lat, lon, cached ->
            saveLocation(lat, lon)
            if (cached) Toast.makeText(this, R.string.recent_location, Toast.LENGTH_LONG).show()
        }, onFailure = { problem -> showLocationFailure(mode, problem) })
        locationRequest = request
        request.start()
    }

    private fun cancelLocationFix() {
        locationRequest?.cancel()
        locationRequest = null
    }

    private fun finishLocation() {
        locating = null
        awaitingPermission = false
        cancelLocationFix()
        updateSky(ZonedDateTime.now())
    }

    private fun saveLocation(lat: Double, lon: Double) {
        getPreferences(MODE_PRIVATE).edit().putString("latitude", lat.toString())
            .putString("longitude", lon.toString()).apply()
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
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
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
        trackDialog(builder.create())
    }

    private fun trackDialog(dialog: AlertDialog) {
        locationDialog = dialog
        dialog.setOnDismissListener { if (locationDialog === dialog) locationDialog = null }
        dialog.show()
    }

    private fun dismissLocationDialog() {
        locationDialog?.dismiss()
        locationDialog = null
    }

    private fun showLocationDialog() {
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
        trackDialog(dialog)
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
        dismissLocationDialog()
        airQuality.close()
        weather.close()
        super.onDestroy()
    }

    private fun fitDateSize() {
        val width = dateRow.width - dateRow.paddingLeft - dateRow.paddingRight -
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
        val availW = (content.width - content.paddingLeft - content.paddingRight).toFloat()
        val availH = content.height.toFloat() - 4 * resources.displayMetrics.density
        if (availW <= 0 || availH <= 0) return

        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val dialRatio = if (landscape) 0.43f else 0.32f
        val probe = 100f
        val paint = TextPaint(hours.paint).apply { textSize = probe }
        val line = (paint.descent() - paint.ascent()) / probe
        val pair = twoDigits[0]
        val digitsWidth = paint.measureText(if (landscape) "$pair:$pair" else pair) / probe
        val byWidth = if (landscape) {
            (availW - seconds.marginStart) / (digitsWidth + dialRatio)
        } else availW / digitsWidth
        val byHeight = if (landscape) availH / line else availH / (2 * line + dialRatio)
        val size = minOf(byWidth * 0.97f, byHeight).coerceAtLeast(1f)
        hours.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        minutes.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        seconds.fit(size * dialRatio, use24h)
        if (landscape) {
            // 字体里的冒号通常偏下，按字形的实际边界与数字居中。
            val colon = findViewById<TextView>(R.id.colon)
            colon.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            val bounds = Rect()
            hours.paint.getTextBounds(pair, 0, pair.length, bounds)
            val center = bounds.centerY()
            seconds.translationY = center - (hours.paint.ascent() + hours.paint.descent()) / 2
            colon.paint.getTextBounds(":", 0, 1, bounds)
            colon.translationY = (center - bounds.centerY()) * colon.scaleY
        } else {
            // 收紧两行大数字之间的留白，给秒数和日期多留一点间隔。
            minutes.translationY = -0.12f * size
            seconds.translationY = minutes.translationY
        }
    }

    // 整个表盘每分钟移动一点，横纵使用不同周期，避免静止和明显跳动。
    private fun shiftForBurnIn(minute: Long) {
        val range = resources.displayMetrics.density * 6
        fun offset(period: Int) = (range * sin(2 * PI * (minute % period) / period)).roundToInt()
        root.scrollTo(offset(23), offset(29))
    }

    private fun toggleDim() {
        val prefs = getPreferences(Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_DIM, !prefs.getBoolean(KEY_DIM, false)).apply()
        applyDim()
    }

    private fun applyDim() {
        val dim = getPreferences(Context.MODE_PRIVATE).getBoolean(KEY_DIM, false)
        root.alpha = if (dim) 0.4f else 1f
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
        private const val KEY_DIM = "dim"
    }
}
