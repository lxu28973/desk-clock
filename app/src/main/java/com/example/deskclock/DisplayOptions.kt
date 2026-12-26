package com.example.deskclock

import android.content.SharedPreferences
import java.time.ZonedDateTime

/** Minute-of-day boundaries in local device time. No alarms or background work. */
internal data class NightHours(val start: Int, val end: Int) {
    fun contains(minute: Int) = if (start < end) minute in start until end
        else minute >= start || minute < end

    fun nextChange(now: ZonedDateTime): Long {
        val next = if (contains(now.hour * 60 + now.minute)) end else start
        fun boundary(days: Long) = now.toLocalDate().plusDays(days)
            .atTime(next / 60, next % 60).atZone(now.zone)
        val today = boundary(0)
        return (if (today.isAfter(now)) today else boundary(1)).toInstant().toEpochMilli()
    }
}

internal class DisplayOptions(private val prefs: SharedPreferences) {
    var analog = prefs.getBoolean("analog", false)
        set(value) { field = value; prefs.edit().putBoolean("analog", value).apply() }
    var seconds = prefs.getBoolean("seconds", true)
        set(value) { field = value; prefs.edit().putBoolean("seconds", value).apply() }
    var powerSaving = prefs.getBoolean("powerSaving", false)
        set(value) { field = value; prefs.edit().putBoolean("powerSaving", value).apply() }
    val showSeconds get() = seconds && !powerSaving
    val tickMillis get() = if (showSeconds) 1_000L else 60_000L
    var minimal = prefs.getBoolean("minimal", false)
        set(value) { field = value; prefs.edit().putBoolean("minimal", value).apply() }
    var hours = NightHours(prefs.getInt("nightStart", 22 * 60), prefs.getInt("nightEnd", 7 * 60))
        set(value) {
            field = value
            prefs.edit().putInt("nightStart", value.start).putInt("nightEnd", value.end)
                .remove("overrideUntil").apply()
        }
    var automatic = prefs.getBoolean("automatic", false)
        set(value) {
            field = value
            prefs.edit().putBoolean("automatic", value).remove("overrideUntil").apply()
        }

    fun dimmed(now: ZonedDateTime) = when {
        !automatic -> prefs.getBoolean("dim", false)
        now.toInstant().toEpochMilli() < prefs.getLong("overrideUntil", 0) ->
            prefs.getBoolean("overrideDim", false)
        else -> hours.contains(now.hour * 60 + now.minute)
    }

    fun toggle(now: ZonedDateTime) {
        val dim = !dimmed(now)
        if (automatic) {
            prefs.edit().putBoolean("overrideDim", dim)
                .putLong("overrideUntil", hours.nextChange(now)).apply()
        } else prefs.edit().putBoolean("dim", dim).apply()
    }
}
