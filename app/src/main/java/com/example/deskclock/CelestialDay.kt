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

    private fun events(times: SunTimes) = listOfNotNull(
        times.rise?.let { Event(it, true) },
        times.set?.let { Event(it, false) }
    ).sortedBy { it.time }

    // SunTimes returns only the first rise and set. During a clock rollback or a
    // seasonal shift near midnight, either can happen twice in the same local day.
    private val today = buildList<Event> {
        addAll(events(sun))
        if (size < 2 || !last().time.isBefore(end)) return@buildList
        val remaining = Duration.between(last().time, end)
        val tail = SunTimes.compute().on(end).at(latitude, longitude).reverse().limit(remaining).execute()
        for (event in events(tail)) {
            // Reverse searches can also return the crossing at the start of the window.
            if (event.rising != last().rising && event.time.isAfter(last().time) && event.time.isBefore(end)) {
                add(event)
            }
        }
    }

    private val tomorrow by lazy {
        val next = end.toLocalDate().plusDays(1).atStartOfDay(end.zone)
        events(SunTimes.compute().on(end).at(latitude, longitude).limit(Duration.between(end, next)).execute())
    }

    // Daylight can straddle midnight, e.g. when the observation site is abroad.
    val daylight: List<Pair<ZonedDateTime, ZonedDateTime>> = buildList {
        var from = start
        for (event in today) {
            if (event.rising) from = event.time else add(from to event.time)
        }
        if (today.lastOrNull()?.rising ?: sun.isAlwaysUp) add(from to end)
    }
    // Use the same minute precision as the labels on either end of the interval.
    val daylightMinutes = daylight.sumOf { (a, b) -> displayedMinutes(a, b) }
    operator fun contains(time: ZonedDateTime) = time.zone == start.zone && time.toLocalDate() == start.toLocalDate()
    fun progress(at: ZonedDateTime) = (Duration.between(start, at).seconds.toFloat() / duration.seconds).coerceIn(0f, 1f)

    data class Event(val time: ZonedDateTime, val rising: Boolean) {
        fun minutesFrom(now: ZonedDateTime) = displayedMinutes(now, time)
    }
    fun nextEvent(now: ZonedDateTime): Event? =
        today.firstOrNull { it.time.isAfter(now) } ?: tomorrow.firstOrNull { it.time.isAfter(now) }
}

private fun displayedMinutes(a: ZonedDateTime, b: ZonedDateTime) =
    Duration.between(a.truncatedTo(ChronoUnit.MINUTES), b.truncatedTo(ChronoUnit.MINUTES)).toMinutes()
