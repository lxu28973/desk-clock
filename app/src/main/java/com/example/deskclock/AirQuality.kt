package com.example.deskclock

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import java.util.Date
import org.json.JSONObject

internal class AirQuality(context: Context, changed: () -> Unit) : LocalConditions<AirQuality.Reading>(
    context, "air_quality", "https://air-quality-api.open-meteo.com/v1/air-quality", "us_aqi",
    R.string.air_loading, R.string.air_unavailable, 3_600_000L, changed
) {
    data class Reading(val aqi: Int, val station: String? = null, val distance: Float = 0f)

    override fun readCurrent(key: String, latitude: Double, longitude: Double): Pair<Reading, Long> {
        if (latitude in 30.6..31.9 && longitude in 120.8..122.1) {
            try {
                Stations.nearestAir(download(java.net.URL(Stations.AIR_URL)), latitude, longitude)?.let { return it }
            } catch (_: java.io.IOException) {
                // The model is available independently of the monitoring station.
            } catch (_: org.json.JSONException) {
                // The public feed can temporarily return an empty or invalid response.
            }
        }
        return super.readCurrent(key, latitude, longitude)
    }

    override fun parse(current: JSONObject): Reading {
        val aqi = current.getInt("us_aqi")
        if (aqi < 0) throw org.json.JSONException("Negative AQI")
        return Reading(aqi)
    }

    override fun save(editor: SharedPreferences.Editor, value: Reading) {
        editor.putInt("aqi", value.aqi).putString("station", value.station).putFloat("km", value.distance)
    }

    override fun format(prefs: SharedPreferences, observed: Long): ConditionsText {
        val aqi = prefs.getInt("aqi", prefs.getInt("us_aqi", 0))
        val station = prefs.getString("station", null)
        val label = if (station == null) R.string.short_us_aqi else R.string.short_cn_aqi
        val source = if (station == null) context.getString(R.string.air_summary, aqi)
        else context.getString(R.string.station_aqi, station, prefs.getFloat("km", 0f), aqi)
        val time = DateFormat.getTimeFormat(context).format(Date(observed))
        return ConditionsText(context.getString(label, aqi), context.getString(R.string.air_data_time, source, time))
    }
}
