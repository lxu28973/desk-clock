package com.example.deskclock

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

internal data class ConditionsText(
    val headline: String,
    val details: String = headline,
    val metrics: List<String> = emptyList(),
    val icon: WeatherIcon? = null
)

internal abstract class LocalConditions<T>(
    protected val context: Context,
    cacheName: String,
    private val endpoint: String,
    private val variables: String,
    private val loadingText: Int,
    private val unavailableText: Int,
    private val maxAgeMillis: Long,
    private val changed: () -> Unit,
    protected val download: (URL) -> String = ::downloadText
) {
    private val prefs = context.getSharedPreferences(cacheName, Context.MODE_PRIVATE)
    protected abstract fun parse(current: JSONObject): T
    protected abstract fun save(editor: SharedPreferences.Editor, value: T)
    protected abstract fun format(prefs: SharedPreferences, observed: Long): ConditionsText
    protected open fun needsRefresh(prefs: SharedPreferences) = false

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var place = ""
    private var generation = 0
    private var retryAt = 0L
    private var loading = false
    private var failed = false
    var active = false

    fun current(latitude: Double, longitude: Double): ConditionsText {
        val key = String.format(Locale.ROOT, "latitude=%.2f&longitude=%.2f", latitude, longitude)
        if (key != place) {
            place = key
            generation++
            loading = false
            failed = false
            retryAt = 0
        }
        val cached = prefs.getString("place", null) == key
        val now = System.currentTimeMillis()
        val fresh = cached && !needsRefresh(prefs) && now - prefs.getLong("fetched", 0) in 0L until 300_000L
        if (active && !fresh && !loading && SystemClock.elapsedRealtime() >= retryAt) {
            fetch(key, latitude, longitude)
        }
        if (!cached) return ConditionsText(context.getString(if (failed) unavailableText else loadingText))

        val observed = prefs.getLong("observed", 0)
        val text = format(prefs, observed)
        if (!failed && now - observed in 0..maxAgeMillis) return text
        val stamp = java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(observed))
        return text.copy(
            headline = context.getString(R.string.short_cached, text.headline),
            details = context.getString(R.string.weather_cached, text.details, stamp)
        )
    }

    private fun fetch(key: String, latitude: Double, longitude: Double) {
        val version = generation
        loading = true
        worker.execute {
            val result = try {
                readCurrent(key, latitude, longitude)
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            }
            main.post {
                if (version != generation) return@post
                loading = false
                failed = result == null
                if (result == null) {
                    retryAt = SystemClock.elapsedRealtime() + 300_000
                } else {
                    val editor = prefs.edit()
                    save(editor, result.first)
                    editor.putString("place", key).putLong("observed", result.second)
                        .putLong("fetched", System.currentTimeMillis()).apply()
                }
                if (active) changed()
            }
        }
    }

    fun close() {
        active = false
        generation++
        worker.shutdownNow()
    }

    protected open fun readCurrent(key: String, latitude: Double, longitude: Double): Pair<T, Long> {
        val url = URL("$endpoint?$key&current=$variables&timeformat=unixtime")
        val current = JSONObject(download(url)).getJSONObject("current")
        return parse(current) to current.getLong("time") * 1000
    }
}

internal fun downloadText(url: URL): String {
    val connection = url.openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
