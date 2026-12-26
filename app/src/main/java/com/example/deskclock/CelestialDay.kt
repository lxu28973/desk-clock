package com.example.deskclock

import org.shredzone.commons.suncalc.MoonTimes
import org.shredzone.commons.suncalc.SunTimes
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** One day in the phone's time zone, including days with daylight-saving transitions. */
internal class CelestialDay(now: ZonedDateTime, private val latitude: Double, private val longitude: Double) {
    private val start = now.toLocalDate().atStartOfDay(now.zone)
    private val end = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    private val duration = Duration.between(start, end)
    val moon = MoonTimes.compute().on(start).at(latitude, longitude).limit(duration).execute()
    val sun = SunTimes.compute().on(start).at(latitude, longitude).limit(duration).execute()
    private val tomorrow by lazy {
        val next = end.toLocalDate().plusDays(1).atStartOfDay(end.zone)
        SunTimes.compute().on(end).at(latitude, longitude).limit(Duration.between(end, next)).execute()
    }

    // Daylight can straddle midnight, e.g. when the observation site is abroad.
    val daylight: List<Pair<ZonedDateTime, ZonedDateTime>> = run {
        val rise = sun.rise
        val set = sun.set
        when {
            rise == null && set == null -> if (sun.isAlwaysUp) listOf(start to end) else emptyList()
            rise == null || set == null -> listOf((rise ?: start) to (set ?: end))
            set.isBefore(rise) -> listOf(start to set, rise to end)
            else -> listOf(rise to set)
        }
    }
    // Use the same minute precision as the labels on either end of the interval.
    val daylightMinutes = daylight.sumOf { (a, b) -> displayedMinutes(a, b) }
    operator fun contains(time: ZonedDateTime) = time.zone == start.zone && time.toLocalDate() == start.toLocalDate()
    fun progress(at: ZonedDateTime) = (Duration.between(start, at).seconds.toFloat() / duration.seconds).coerceIn(0f, 1f)

    data class Event(val time: ZonedDateTime, val rising: Boolean) {
        fun minutesFrom(now: ZonedDateTime) = displayedMinutes(now, time)
    }
    fun nextEvent(now: ZonedDateTime): Event? {
        fun next(times: SunTimes) = listOfNotNull(times.rise?.let { Event(it, true) }, times.set?.let { Event(it, false) })
            .filter { it.time.isAfter(now) }.minByOrNull { it.time }
        return next(sun) ?: next(tomorrow)
    }
}

private fun displayedMinutes(a: ZonedDateTime, b: ZonedDateTime) =
    Duration.between(a.truncatedTo(ChronoUnit.MINUTES), b.truncatedTo(ChronoUnit.MINUTES)).toMinutes()
