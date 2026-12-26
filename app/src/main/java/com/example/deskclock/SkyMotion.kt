package com.example.deskclock

import org.shredzone.commons.suncalc.MoonIllumination
import org.shredzone.commons.suncalc.MoonPosition
import org.shredzone.commons.suncalc.SunPosition
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

internal fun smooth(start: Float, end: Float, value: Float): Float {
    val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** A reusable sample. Project the east component before interpolation, avoiding azimuth wrap
 * at north and the singularity directly overhead. Angles are in degrees. */
internal class SkyFrame {
    var sunAltitude = 0f
    var moonAltitude = 0f
    var sunEast = 0f
    var moonEast = 0f
    var moonFraction = 0f
    var moonTilt = 0f
    var moonHorizon = 0f

    // The three weights form a partition of unity even during polar twilight.
    val day get() = smooth(1f, 19f, sunAltitude)
    val night get() = 1f - smooth(-12f, 1f, sunAltitude)
    val dusk get() = 1f - day - night
    val daylight get() = smooth(-9f, 12f, sunAltitude)

    fun interpolate(a: SkyFrame, b: SkyFrame, t: Float) {
        fun mix(x: Float, y: Float) = x + (y - x) * t
        sunAltitude = mix(a.sunAltitude, b.sunAltitude)
        moonAltitude = mix(a.moonAltitude, b.moonAltitude)
        sunEast = mix(a.sunEast, b.sunEast)
        moonEast = mix(a.moonEast, b.moonEast)
        moonFraction = mix(a.moonFraction, b.moonFraction)
        moonHorizon = mix(a.moonHorizon, b.moonHorizon)
        val arc = (b.moonTilt - a.moonTilt + 900f) % 360f - 180f
        moonTilt = a.moonTilt + t * arc
    }
}

/** Solve for the two UTC minutes surrounding the display time, not for every animation frame. */
internal class SkyMotion(private val latitude: Double, private val longitude: Double) {
    private var start = Long.MIN_VALUE
    private var from = SkyFrame()
    private var to = SkyFrame()
    private val frame = SkyFrame()

    fun sample(epochMillis: Long): SkyFrame {
        val minute = Math.floorDiv(epochMillis, 60_000L) * 60_000L
        if (minute != start) {
            if (minute == start + 60_000L) {
                val spare = from
                from = to
                to = spare
            } else compute(minute, from)
            compute(minute + 60_000L, to)
            start = minute
        }
        frame.interpolate(from, to, (epochMillis - minute) / 60_000f)
        return frame
    }

    private fun compute(millis: Long, result: SkyFrame) {
        val time = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC)
        val sun = SunPosition.compute().on(time).at(latitude, longitude).execute()
        val moon = MoonPosition.compute().on(time).at(latitude, longitude).execute()
        val light = MoonIllumination.compute().on(time).execute()
        fun east(azimuth: Double, elevation: Double) =
            (sin(Math.toRadians(azimuth)) * cos(Math.toRadians(elevation))).toFloat()
        result.sunAltitude = sun.trueAltitude.toFloat()
        result.sunEast = east(sun.azimuth, sun.trueAltitude)
        result.moonAltitude = moon.trueAltitude.toFloat()
        result.moonEast = east(moon.azimuth, moon.trueAltitude)
        result.moonFraction = light.fraction.toFloat()
        // Clockwise rotation from the artwork's right-lit disk to the local bright limb.
        result.moonTilt = (moon.parallacticAngle - light.angle - 90.0).toFloat()
        // Topocentric horizon crossing of the upper limb, accounting for parallax,
        // lunar radius and 34 arcminutes of atmospheric refraction. Distances in km.
        result.moonHorizon = (Math.toDegrees(asin(6371.0 / moon.distance) -
            asin(1737.4 / moon.distance)) - 34.0 / 60.0).toFloat()
    }
}
