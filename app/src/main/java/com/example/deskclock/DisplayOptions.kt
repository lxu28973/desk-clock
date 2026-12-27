package com.example.deskclock

import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.ZonedDateTime

/** Minute-of-day boundaries in local device time. No alarms or background work. */
internal data class NightHours(val start: Int, val end: Int) {
    fun contains(minute: Int) = if (start < end) minute in start until end
        else minute >= start || minute < end

    fun nextChange(now: ZonedDateTime): Long {
        val dim = contains(now.hour * 60 + now.minute)
        val next = if (dim) end else start
        fun boundary(from: ZonedDateTime): Long {
            val local = from.toLocalDate().atTime(next / 60, next % 60)
            val today = local.atZone(from.zone)
            val time = if (today.isAfter(from)) today else local.plusDays(1).atZone(from.zone)
            return time.toInstant().toEpochMilli()
        }
        if (start == end) return boundary(now)

        // Within one UTC offset the next boundary is unambiguous. A clock jump can
        // cross that boundary, skip the whole interval, or repeat part of it.
        val rules = now.zone.rules
        var cursor = now
        while (true) {
            val scheduled = boundary(cursor.withFixedOffsetZone())
            val jump = rules.nextTransition(cursor.toInstant())?.instant ?: return scheduled
            if (jump.toEpochMilli() > scheduled) return scheduled
            cursor = jump.atZone(now.zone)
            if (contains(cursor.hour * 60 + cursor.minute) != dim) return jump.toEpochMilli()
        }
    }
}

/** Stable keys survive changes to the order or language of the selection grid. */
internal enum class ClockFace(val key: String, val label: Int, val id: Int, val analog: Boolean) {
    DIGITAL("digital", R.string.digital, R.id.face_digital, false),
    FLIP("flip", R.string.face_flip, R.id.face_flip, false),
    AMBER("amber", R.string.face_amber, R.id.face_amber, false),
    ANALOG("analog", R.string.hands, R.id.face_analog, true),
    STAR("star", R.string.face_star, R.id.face_star, true),
    MINT("mint", R.string.face_mint, R.id.face_mint, true),
    PEARL("pearl", R.string.face_pearl, R.id.face_pearl, false),
    MATRIX("matrix", R.string.face_matrix, R.id.face_matrix, false),
    ORBIT("orbit", R.string.face_orbit, R.id.face_orbit, true);

    val customDigits get() = !analog && this != DIGITAL
}

internal class DisplayOptions(private val prefs: SharedPreferences) {
    var face = prefs.getString("face", null)?.let { key -> ClockFace.entries.find { it.key == key } }
        ?: if (prefs.getBoolean("analog", false)) ClockFace.ANALOG else ClockFace.DIGITAL
        set(value) {
            field = value
            prefs.edit {
                putString("face", value.key)
                putBoolean("analog", value.analog)
            }
        }
    val analog get() = face.analog
    var weatherBackground = prefs.getBoolean("weatherBackground", true)
        set(value) { field = value; prefs.edit { putBoolean("weatherBackground", value) } }
    // A null selection follows the actual observation. A fixed scene changes only the artwork.
    var scenery = prefs.getString("scenery", null)?.let { saved -> WeatherIcon.entries.find { it.name == saved } }
        set(value) { field = value; prefs.edit { putString("scenery", value?.name) } }
    var sceneBrightness = prefs.getInt("sceneBrightness", 100).coerceIn(25, 100)
        set(value) {
            val brightness = value.coerceIn(25, 100)
            field = brightness
            prefs.edit { putInt("sceneBrightness", brightness) }
        }

    val showLandscape get() = weatherBackground && !powerSaving && !minimal

    var seconds = prefs.getBoolean("seconds", true)
        set(value) { field = value; prefs.edit { putBoolean("seconds", value) } }
    var powerSaving = prefs.getBoolean("powerSaving", false)
        set(value) { field = value; prefs.edit { putBoolean("powerSaving", value) } }
    val showSeconds get() = seconds && !powerSaving
    val tickMillis get() = if (showSeconds) 1_000L else 60_000L
    var minimal = prefs.getBoolean("minimal", false)
        set(value) { field = value; prefs.edit { putBoolean("minimal", value) } }
    var hours = NightHours(prefs.getInt("nightStart", 22 * 60), prefs.getInt("nightEnd", 7 * 60))
        set(value) {
            field = value
            prefs.edit {
                putInt("nightStart", value.start)
                putInt("nightEnd", value.end)
                remove("overrideUntil")
            }
        }
    var automatic = prefs.getBoolean("automatic", false)
        set(value) {
            field = value
            prefs.edit {
                putBoolean("automatic", value)
                remove("overrideUntil")
            }
        }

    fun dimmed(now: ZonedDateTime) = when {
        !automatic -> prefs.getBoolean("dim", false)
        now.toInstant().toEpochMilli() < prefs.getLong("overrideUntil", 0) ->
            prefs.getBoolean("overrideDim", false)
        else -> hours.contains(now.hour * 60 + now.minute)
    }

    fun toggle(now: ZonedDateTime) {
        val dim = !dimmed(now)
        prefs.edit {
            if (automatic) {
                putBoolean("overrideDim", dim)
                putLong("overrideUntil", hours.nextChange(now))
            } else putBoolean("dim", dim)
        }
    }
}
