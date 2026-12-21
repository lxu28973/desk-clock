package com.example.deskclock

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.format.DateFormat
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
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
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : Activity() {

    private lateinit var root: View
    private lateinit var dateRow: View
    private lateinit var content: View
    private lateinit var hours: TextView
    private lateinit var minutes: TextView
    private lateinit var seconds: TextView
    private lateinit var date: TextView
    private lateinit var weekday: TextView
    private var use24h = true

    private val airQuality by lazy { AirQuality(this) { updateSky(ZonedDateTime.now()) } }
    private val weather by lazy { Weather(this) { updateSky(ZonedDateTime.now()) } }
    private lateinit var skyMap: SkyView
    private var skyLocation: Pair<Double, Double>? = null
    private lateinit var sky: TextView
    private var locationDialog: AlertDialog? = null

    private var locating = false
    private var locationRequest: CancellationSignal? = null
    private val locationTimeout = Runnable { locationUnavailable() }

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
            if (locating) showLocationDialog()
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
        locating = savedInstanceState?.getBoolean("locating") == true
        if (!prefs.contains("latitude") && !prefs.getBoolean("askedLocation", false)) {
            requestPhoneLocation()
        }
    }

    override fun onStart() {
        super.onStart()
        if (locating && hasLocationPermission()) startLocationFix()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("locating", locating)
    }

    override fun onStop() {
        cancelLocationFix()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        airQuality.active = true
        weather.active = true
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
        val second = twoDigits[now.second]
        seconds.text = if (use24h) second else "$second  $dayPeriod"
    }

    private fun updateSky(now: ZonedDateTime) {
        val prefs = getPreferences(MODE_PRIVATE)
        val lat = prefs.getString("latitude", null)?.toDoubleOrNull()
        val lon = prefs.getString("longitude", null)?.toDoubleOrNull()
        val visible = !locating && lat != null && lon != null
        val visibility = if (visible) View.VISIBLE else View.GONE
        skyMap.visibility = visibility
        skyLocation = null
        if (locating) {
            sky.setText(R.string.locating)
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
        text.color(getColor(R.color.time)) { scale(1.20f) { append(forecast.headline) } }
        val separator = "  ·  "
        val metrics = (forecast.metrics + air.headline).joinToString(separator)
        if (sky.width > 0 && forecast.metrics.isNotEmpty() && Layout.getDesiredWidth(metrics, sky.paint) > sky.width) {
            text.append("\n").append(forecast.metrics.joinToString(separator)).append("\n").append(air.headline)
        } else {
            val split = text.length
            text.append("\u2003\u2003").append(metrics)
            if (!landscape || (sky.width > 0 && Layout.getDesiredWidth(text, sky.paint) > sky.width)) {
                text.replace(split, split + 2, "\n")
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

    private fun hasLocationPermission() =
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestPhoneLocation() {
        locating = true
        updateSky(ZonedDateTime.now())
        getPreferences(MODE_PRIVATE).edit().putBoolean("askedLocation", true).apply()
        if (hasLocationPermission()) {
            startLocationFix()
        } else {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), LOCATION_PERMISSION_REQUEST)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != LOCATION_PERMISSION_REQUEST || !locating) return
        if (hasLocationPermission()) startLocationFix() else locationUnavailable()
    }

    private fun startLocationFix() {
        if (locationRequest != null) return
        val manager = getSystemService(LocationManager::class.java)
        try {
            val provider = when {
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                Build.VERSION.SDK_INT >= 31 && manager.isProviderEnabled(LocationManager.FUSED_PROVIDER) ->
                    LocationManager.FUSED_PROVIDER
                else -> return locationUnavailable()
            }
            val request = CancellationSignal()
            locationRequest = request
            handler.postDelayed(locationTimeout, 30_000)
            LocationManagerCompat.getCurrentLocation(manager, provider, request,
                ContextCompat.getMainExecutor(this)) { fix ->
                if (request !== locationRequest) return@getCurrentLocation
                if (fix != null) saveLocation(fix.latitude, fix.longitude) else locationUnavailable()
            }
        } catch (_: SecurityException) {
            locationUnavailable()
        } catch (_: IllegalArgumentException) {
            locationUnavailable()
        }
    }

    private fun cancelLocationFix() {
        val request = locationRequest
        locationRequest = null
        handler.removeCallbacks(locationTimeout)
        request?.cancel()
    }

    private fun saveLocation(lat: Double, lon: Double) {
        locating = false
        cancelLocationFix()
        getPreferences(MODE_PRIVATE).edit().putString("latitude", lat.toString())
            .putString("longitude", lon.toString()).apply()
        updateSky(ZonedDateTime.now())
    }

    private fun locationUnavailable() {
        showLocationDialog(R.string.location_unavailable)
    }

    private fun showLocationDialog(message: Int? = null) {
        locating = false
        cancelLocationFix()
        updateSky(ZonedDateTime.now())
        if (locationDialog != null) return
        val prefs = getPreferences(MODE_PRIVATE)
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (24 * resources.displayMetrics.density).toInt()
            setPadding(inset, 0, inset, 0)
        }
        fun coordinate(key: String, hintId: Int) = EditText(this).apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
                InputType.TYPE_NUMBER_FLAG_SIGNED
            setHint(hintId)
            setText(prefs.getString(key, ""))
            fields.addView(this)
        }
        val latitude = coordinate("latitude", R.string.latitude)
        val longitude = coordinate("longitude", R.string.longitude)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.location)
            .apply { if (message != null) setMessage(message) }
            .setView(fields)
            .setNeutralButton(R.string.use_phone_location, null)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        locationDialog = dialog
        dialog.setOnDismissListener { if (locationDialog === dialog) locationDialog = null }
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            locationDialog = null
            dialog.dismiss()
            requestPhoneLocation()
        }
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
        locationDialog?.dismiss()
        airQuality.close()
        weather.close()
        super.onDestroy()
    }

    private fun fitDateSize() {
        val width = dateRow.width - dateRow.paddingLeft - dateRow.paddingRight - weekday.marginStart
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
        val ratio = if (landscape) 0.24f else 0.18f
        val probe = 100f
        val paint = TextPaint(hours.paint).apply { textSize = probe }
        val line = (paint.descent() - paint.ascent()) / probe
        val pair = twoDigits[0]
        val digitsWidth = paint.measureText(if (landscape) "$pair:$pair" else pair) / probe
        val suffix = if (use24h) pair else {
            val markers = java.text.DateFormatSymbols.getInstance().amPmStrings
            "$pair  " + markers.maxBy { paint.measureText(it) }
        }
        val secondsWidth = paint.measureText(suffix) * ratio / probe
        val byWidth = if (landscape) {
            (availW - seconds.marginStart) / (digitsWidth + secondsWidth)
        } else availW / maxOf(digitsWidth, secondsWidth)
        // “上午/下午”可能用到更高的中文字体，按系统实际行高预留空间。
        val byHeight = if (landscape) availH / line else {
            val secondsLine = StaticLayout.Builder.obtain(suffix, 0, suffix.length, paint,
                ceil(paint.measureText(suffix)).toInt()).setIncludePad(false).apply {
                if (Build.VERSION.SDK_INT >= 28) setUseLineSpacingFromFallbacks(true)
            }.build().height / probe
            availH / (2 * line + ratio * secondsLine)
        }
        val size = minOf(byWidth * 0.97f, byHeight).coerceAtLeast(1f)
        hours.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        minutes.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        seconds.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * ratio)
        // 固定秒数所占的宽度，换秒时无需重新排列整个表盘。
        seconds.setWidth(ceil(Layout.getDesiredWidth(suffix, seconds.paint)).toInt() + 1)
        if (landscape) {
            // 字体里的冒号通常偏下，按字形的实际边界与数字居中。
            val colon = findViewById<TextView>(R.id.colon)
            colon.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            val bounds = Rect()
            hours.paint.getTextBounds(pair, 0, pair.length, bounds)
            val center = bounds.centerY()
            colon.paint.getTextBounds(":", 0, 1, bounds)
            colon.translationY = (center - bounds.centerY()).toFloat()
        } else {
            // 收紧两行大数字之间的留白，给秒数和日期多留一点间隔。
            minutes.translationY = -0.14f * size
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
