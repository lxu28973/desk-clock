package com.example.deskclock

import android.location.Location
import org.json.JSONArray
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

internal object Stations {
    const val AIR_URL = "https://air.cnemc.cn:18007/CityData/GetAQIDataPublishLive?cityName=%E4%B8%8A%E6%B5%B7%E5%B8%82"
    const val METAR_URL = "https://aviationweather.gov/api/data/metar?ids=ZSSS&format=json"
    private val shanghai = ZoneId.of("Asia/Shanghai")

    fun distanceKm(lat: Double, lon: Double, toLat: Double, toLon: Double): Float {
        val meters = FloatArray(1)
        Location.distanceBetween(lat, lon, toLat, toLon, meters)
        return meters[0] / 1000
    }

    fun recent(time: Long) = System.currentTimeMillis() - time in -300_000L..7_200_000L

    fun nearestAir(body: String, lat: Double, lon: Double): Pair<AirQuality.Reading, Long>? {
        val stations = JSONArray(body)
        var nearest: Pair<AirQuality.Reading, Long>? = null
        var limit = 30f
        for (i in 0 until stations.length()) {
            val row = stations.optJSONObject(i) ?: continue
            val value = row.optString("AQI").toIntOrNull() ?: continue
            val name = row.optString("PositionName")
            val y = row.optDouble("Latitude")
            val x = row.optDouble("Longitude")
            if (value < 0 || name.isBlank() || y !in -90.0..90.0 || x !in -180.0..180.0) continue
            val observed = try {
                LocalDateTime.parse(row.optString("TimePoint")).atZone(shanghai).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                continue
            }
            if (!recent(observed)) continue
            val km = distanceKm(lat, lon, y, x)
            if (km <= limit) {
                nearest = AirQuality.Reading(value, name, km) to observed
                limit = km
            }
        }
        return nearest
    }
}
