package com.example.deskclock

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.util.Date
import kotlin.math.roundToInt

internal class Weather(
    context: Context,
    download: (URL) -> String = ::downloadText,
    changed: () -> Unit
) : LocalConditions<Weather.Reading>(
    context, "weather", "https://api.open-meteo.com/v1/forecast",
    "temperature_2m,apparent_temperature,weather_code,wind_speed_10m,uv_index",
    R.string.weather_loading, R.string.weather_unavailable, 1_800_000L, changed, download
) {
    data class Reading(
        val temperature: Float,
        val windMps: Float,
        val stationKm: Float = Float.NaN,
        val code: Int = -1,
        val uvIndex: Float = Float.NaN,
        val apparentTemperature: Float = Float.NaN,
        val modelTime: Long = 0L
    )

    override fun parse(current: JSONObject) = Reading(
        temperature = current.getDouble("temperature_2m").toFloat().also {
            if (!it.isFinite()) throw JSONException("Invalid temperature_2m")
        },
        windMps = (current.optDouble("wind_speed_10m") / 3.6).toFloat(), // km/h → m/s
        code = current.optInt("weather_code", -1),
        uvIndex = current.optDouble("uv_index").toFloat(),
        apparentTemperature = current.optDouble("apparent_temperature").toFloat(),
        modelTime = current.getLong("time") * 1000
    )

    override fun readCurrent(key: String, latitude: Double, longitude: Double): Pair<Reading, Long> {
        val km = Stations.distanceKm(latitude, longitude, 31.209, 121.337)
        val station = if (km <= 50) hongqiaoObservation() else null
        if (station == null) return super.readCurrent(key, latitude, longitude)

        // 机场只提供实测气温和风速。体感等估算值属于所选地点，保留各自的数据时间。
        val model = try {
            super.readCurrent(key, latitude, longitude).first.takeIf { Stations.recent(it.modelTime) }
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
        val temperature = station.getDouble("temp").toFloat()
        val wind = (station.getDouble("wspd") * 0.514444).toFloat() // knots → m/s
        val reading = model?.copy(temperature = temperature, windMps = wind, stationKm = km)
            ?: Reading(temperature, wind, stationKm = km)
        return reading to station.getLong("obsTime") * 1000
    }

    private fun hongqiaoObservation(): JSONObject? = try {
        JSONArray(download(URL(Stations.METAR_URL))).optJSONObject(0)?.takeIf {
            it.optString("icaoId") == "ZSSS" && Stations.recent(it.optLong("obsTime") * 1000) &&
                it.optDouble("temp").isFinite() && it.optDouble("wspd") >= 0
        }
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }

    // 升级后立即补查一次。接口缺值时也写入标记，避免每分钟重复请求。
    override fun needsRefresh(prefs: SharedPreferences) = !prefs.contains("apparent_temperature")

    override fun save(editor: SharedPreferences.Editor, value: Reading) {
        editor.putFloat("temperature", value.temperature)
            .putFloat("wind_mps", value.windMps)
            .putFloat("station_km", value.stationKm)
            .putInt("code", value.code)
            .putFloat("uv_index", value.uvIndex)
            .putFloat("apparent_temperature", value.apparentTemperature)
            .putLong("model_time", value.modelTime)
    }

    override fun format(prefs: SharedPreferences, observed: Long): ConditionsText {
        val km = prefs.getFloat("station_km", Float.NaN)
        val temperature = context.getString(R.string.short_temperature, prefs.getFloat("temperature", 0f).roundToInt())
        val code = prefs.getInt("code", -1)
        val (name, icon) = weatherCondition(code)
        val condition = name?.let { context.getString(it) }
        val apparent = prefs.getFloat("apparent_temperature", Float.NaN)
            .takeIf { it.isFinite() }?.let { context.getString(R.string.feels_like, it.roundToInt()) }
        val wind = prefs.getFloat("wind_mps", Float.NaN)
            .takeIf { it.isFinite() && it >= 0 }?.let { context.getString(R.string.weather_wind, it) }
        val uv = prefs.getFloat("uv_index", Float.NaN)
            .takeIf { it.isFinite() && it >= 0 }?.let { context.getString(R.string.short_uv, it) }

        val headline = listOfNotNull(condition, temperature, apparent).joinToString("  ")
        val modelTime = prefs.getLong("model_time", if (km.isFinite()) 0L else observed)
        val time = DateFormat.getTimeFormat(context)
        val details = buildList {
            if (km.isFinite()) {
                add(context.getString(R.string.station_weather, km, time.format(Date(observed))))
                add(listOfNotNull(temperature, wind).joinToString(" · "))
            }
            val model = if (km.isFinite()) listOfNotNull(condition, apparent, uv)
                else listOfNotNull(condition, temperature, apparent, wind, uv)
            if (model.isNotEmpty()) {
                if (km.isFinite()) add("")
                val source = context.getString(R.string.model_weather)
                add(if (modelTime > 0) "$source · ${time.format(Date(modelTime))}" else source)
                add(model.joinToString(" · "))
            }
        }.joinToString("\n")
        // The station supplies temperature and wind, never the sky condition.
        val now = System.currentTimeMillis()
        val modelFresh = now - modelTime in 0..maxAgeMillis
        // A record with a condition but no model timestamp can still match the artwork
        // to the footer for a short time. Never replace a known stale timestamp.
        val skyFresh = if (modelTime > 0) modelFresh else now - prefs.getLong("fetched", 0L) in 0..maxAgeMillis
        return ConditionsText(headline, details, icon, apparent, wind, uv,
            skyCurrent = icon != null && skyFresh && (km.isFinite() || now - observed in 0..maxAgeMillis),
            staleEstimateTime = modelTime.takeIf { it > 0 && !modelFresh })
    }
}

internal fun weatherCondition(code: Int) = when (code) {
    0 -> R.string.weather_clear to WeatherIcon.CLEAR
    1 -> R.string.weather_mostly_clear to WeatherIcon.PARTLY_CLOUDY
    2 -> R.string.weather_partly_cloudy to WeatherIcon.PARTLY_CLOUDY
    3 -> R.string.weather_overcast to WeatherIcon.CLOUD
    45, 48 -> R.string.weather_fog to WeatherIcon.FOG
    51, 53, 55 -> R.string.weather_drizzle to WeatherIcon.RAIN
    56, 57, 66, 67 -> R.string.weather_freezing_rain to WeatherIcon.RAIN
    61, 63, 65 -> R.string.weather_rain to WeatherIcon.RAIN
    71, 73, 75, 77 -> R.string.weather_snow to WeatherIcon.SNOW
    80, 81, 82 -> R.string.weather_showers to WeatherIcon.RAIN
    85, 86 -> R.string.weather_snow_showers to WeatherIcon.SNOW
    95, 96, 99 -> R.string.weather_storm to WeatherIcon.STORM
    else -> (if (code >= 0) R.string.weather_unknown else null) to null
}
