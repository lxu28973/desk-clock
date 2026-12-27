package com.example.deskclock

import android.content.Context
import androidx.core.content.edit
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.time.Instant
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

internal data class ForecastHour(
    val time: ZonedDateTime,
    val temperature: Int,
    val probability: Int?,
    val code: Int,
    val daylight: Boolean
)

/** Keep the hourly series, not a preselected set of labels that can go stale at the next hour. */
internal class ForecastSource(
    context: Context,
    latitude: Double,
    longitude: Double,
    private val download: (URL) -> String = ::downloadText
) {
    private val prefs = context.getSharedPreferences("forecast", Context.MODE_PRIVATE)
    private val place = String.format(Locale.ROOT, "latitude=%.2f&longitude=%.2f", latitude, longitude)

    data class Report(val hours: List<ForecastHour>, val fetched: Long) {
        fun fresh(now: ZonedDateTime) = now.toInstant().toEpochMilli() - fetched in 0L until 1_800_000L
    }

    fun cached(now: ZonedDateTime): Report? {
        if (prefs.getString("place", null) != place) return null
        val fetched = prefs.getLong("fetched", 0)
        if (now.toInstant().toEpochMilli() - fetched !in 0L..21_600_000L) return null
        return read(prefs.getString("hourly", null), fetched, now)
    }

    fun fetch(): String? = try {
        val url = URL("https://api.open-meteo.com/v1/forecast?$place" +
            "&hourly=temperature_2m,precipitation_probability,weather_code,is_day" +
            "&forecast_hours=12&timeformat=unixtime")
        JSONObject(download(url)).getJSONObject("hourly").toString()
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    } catch (e: RuntimeException) {
        // Network policies and some connection implementations throw unchecked exceptions.
        android.util.Log.w("Forecast", "Update failed: ${e.javaClass.simpleName}")
        null
    }

    fun accept(hourly: String?, now: ZonedDateTime): Report? {
        val fetched = now.toInstant().toEpochMilli()
        val report = read(hourly, fetched, now) ?: return null
        prefs.edit {
            putString("place", place)
            putLong("fetched", fetched)
            putString("hourly", hourly)
        }
        return report
    }

    private fun read(hourly: String?, fetched: Long, now: ZonedDateTime): Report? {
        if (hourly == null) return null
        return try {
            val data = JSONObject(hourly)
            val times = data.getJSONArray("time")
            val temperatures = data.getJSONArray("temperature_2m")
            val probabilities = data.optJSONArray("precipitation_probability")
            val codes = data.optJSONArray("weather_code")
            val daylight = data.optJSONArray("is_day")
            // Forecast timestamps are UTC. Select consecutive future hours before localizing for display.
            val first = (now.toEpochSecond() / 3600 + 1) * 3600
            val start = (0 until times.length()).firstOrNull { times.optLong(it) == first } ?: return null
            val hours = List(6) { offset ->
                val i = start + offset
                val seconds = first + offset * 3600
                if (times.optLong(i) != seconds) return null
                val temperature = temperatures.optDouble(i)
                if (temperature !in -100.0..70.0) return null
                ForecastHour(
                    Instant.ofEpochSecond(seconds).atZone(now.zone),
                    temperature.roundToInt(),
                    probabilities?.optInt(i, -1)?.takeIf { it in 0..100 },
                    codes?.optInt(i, -1) ?: -1,
                    daylight?.optInt(i, 1) != 0
                )
            }
            Report(hours, fetched)
        } catch (_: JSONException) {
            null
        }
    }
}
