package com.example.deskclock

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.edit
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

internal data class ConditionsText(
    val headline: String,
    val details: String = headline,
    val icon: WeatherIcon? = null,
    val apparent: String? = null,
    val wind: String? = null,
    val uv: String? = null,
    val currentSky: WeatherIcon? = null,
    val staleEstimateTime: Long? = null
) {
    val metrics get() = listOfNotNull(wind, uv)
}

internal abstract class LocalConditions<T>(
    protected val context: Context,
    cacheName: String,
    private val endpoint: String,
    private val variables: String,
    private val loadingText: Int,
    private val unavailableText: Int,
    protected val maxAgeMillis: Long,
    private val changed: () -> Unit,
    protected val download: (URL) -> String = ::downloadText
) {
    private val prefs = context.getSharedPreferences(cacheName, Context.MODE_PRIVATE)
    protected abstract fun parse(current: JSONObject): T
    protected abstract fun save(editor: SharedPreferences.Editor, value: T)
    protected open fun retain(editor: SharedPreferences.Editor, previous: SharedPreferences?) = Unit
    protected abstract fun format(prefs: SharedPreferences, observed: Long): ConditionsText
    protected open fun needsRefresh(prefs: SharedPreferences) = false

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var place = ""
    private var generation = 0
    private var pending: Future<*>? = null
    private var failedAt = 0L
    private var retryFactor = 0L
    private var retryOnReturn = false
    var powerSaving = false
    var active = false
        set(value) {
            if (value == field) return
            field = value
            retryOnReturn = value && retryFactor != 0L
            if (!value) cancelFetch()
        }

    private fun placeKey(latitude: Double, longitude: Double) =
        String.format(Locale.ROOT, "latitude=%.2f&longitude=%.2f", latitude, longitude)

    protected fun cachedAt(latitude: Double, longitude: Double) =
        prefs.takeIf { it.getString("place", null) == placeKey(latitude, longitude) }

    @JvmOverloads
    fun current(latitude: Double, longitude: Double, manual: Boolean = false): ConditionsText {
        val key = placeKey(latitude, longitude)
        if (key != place) {
            cancelFetch()
            place = key
            retryFactor = 0
        }
        // Check on the clock's existing ticks, without scheduling extra wakeups.
        val interval = if (powerSaving) SAVER_MS else NORMAL_MS
        val cached = prefs.getString("place", null) == key
        val now = System.currentTimeMillis()
        val fresh = cached && !needsRefresh(prefs) && now - prefs.getLong("fetched", 0) in 0L until interval
        val failed = retryFactor != 0L
        // Offer one early retry after returning from e.g. network settings. Keep the minimum
        // delay even across repeated pauses, and leave the normal backoff intact on failure.
        val retryDelay = minOf(if (manual || retryOnReturn) MANUAL_RETRY_MS else MAX_RETRY_MS, interval * retryFactor)
        if (active && !fresh && pending == null && SystemClock.elapsedRealtime() - failedAt >= retryDelay) {
            retryOnReturn = false
            fetch(key, latitude, longitude)
        }
        if (!cached) return ConditionsText(context.getString(if (failed) unavailableText else loadingText))

        val observed = prefs.getLong("observed", 0)
        val text = format(prefs, observed)
        val updatedAt = text.staleEstimateTime ?: observed
        if (!failed && now - updatedAt in 0..maxAgeMillis) return text
        val stamp = java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(updatedAt))
        // A missed refresh warrants a cache notice, but does not age the last sky observation.
        return text.copy(
            headline = context.getString(R.string.short_cached, text.headline),
            details = context.getString(R.string.weather_cached, text.details, stamp)
        )
    }

    private fun fetch(key: String, latitude: Double, longitude: Double) {
        val version = generation
        pending = worker.submit {
            val result = try {
                readCurrent(key, latitude, longitude)
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            } catch (e: RuntimeException) {
                // ExecutorService.submit would otherwise swallow the error and leave pending set.
                android.util.Log.w("LocalConditions", "Update failed: ${e.javaClass.simpleName}")
                null
            }
            main.post {
                if (version != generation) return@post
                pending = null
                if (result == null) {
                    failedAt = SystemClock.elapsedRealtime()
                    // Keep the multiplier separate so changing mode also adjusts a pending retry.
                    retryFactor = (retryFactor * 2).coerceIn(1L, MAX_RETRY_MS / NORMAL_MS)
                } else {
                    retryFactor = 0
                    cache(key, result)
                }
                if (active) changed()
            }
        }
    }

    protected fun cache(key: String, result: Pair<T, Long>) {
        prefs.edit {
            retain(this, prefs.takeIf { it.getString("place", null) == key })
            save(this, result.first)
            putString("place", key)
            putLong("observed", result.second)
            putLong("fetched", System.currentTimeMillis())
        }
    }

    private fun cancelFetch() {
        generation++
        pending?.cancel(true)
        pending = null
    }

    fun close() {
        active = false
        worker.shutdownNow()
    }

    protected open fun readCurrent(key: String, latitude: Double, longitude: Double): Pair<T, Long> {
        val url = URL("$endpoint?$key&current=$variables&timeformat=unixtime")
        val current = JSONObject(download(url)).getJSONObject("current")
        return parse(current) to current.getLong("time") * 1000
    }

    private companion object {
        const val NORMAL_MS = 5 * 60_000L
        const val SAVER_MS = 15 * 60_000L
        const val MANUAL_RETRY_MS = 30_000L
        const val MAX_RETRY_MS = 60 * 60_000L
    }
}

internal fun downloadText(url: URL): String {
    // A cancelled station request must not start a second request to the fallback service.
    if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
    val connection = url.openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
