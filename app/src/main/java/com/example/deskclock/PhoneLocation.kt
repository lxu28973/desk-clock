package com.example.deskclock

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationManagerCompat
import kotlin.math.roundToInt

internal enum class LocationMode(val permission: String, val timeoutMs: Long) {
    APPROXIMATE(Manifest.permission.ACCESS_COARSE_LOCATION, 20_000L),
    SATELLITE(Manifest.permission.ACCESS_FINE_LOCATION, 60_000L);

    fun allowed(context: Context) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}

internal enum class LocationProblem { PERMISSION, DISABLED, NO_PROVIDER, TIMEOUT }

/** One foreground request. Only rounded coordinates leave this listener. */
internal class PhoneLocation(
    private val context: Context,
    private val mode: LocationMode,
    private val onFix: (latitude: Double, longitude: Double, cached: Boolean) -> Unit,
    private val onFailure: (LocationProblem) -> Unit
) : LocationListener {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val pending = mutableSetOf<String>()
    private var active = false
    private val timeout = Runnable { finishWithoutUpdate(LocationProblem.TIMEOUT) }

    fun start(deadline: Long) {
        active = true
        if (!mode.allowed(context)) return fail(LocationProblem.PERMISSION)
        if (!LocationManagerCompat.isLocationEnabled(manager)) return fail(LocationProblem.DISABLED)
        if (SystemClock.elapsedRealtime() >= deadline) return finishWithoutUpdate(LocationProblem.TIMEOUT)
        if (mode == LocationMode.APPROXIMATE) {
            recentLocation(FRESH_MS)?.let { return accept(it, cached = false) }
        }
        for (provider in sources()) {
            try {
                if (!manager.isProviderEnabled(provider)) continue
                manager.requestLocationUpdates(provider, 1_000L, 0f, this, Looper.getMainLooper())
                pending.add(provider)
            } catch (_: SecurityException) {
                // Some older devices restrict individual providers even with coarse permission.
                if (!mode.allowed(context)) return fail(LocationProblem.PERMISSION)
            } catch (_: IllegalArgumentException) {
                // A provider may disappear between checking it and registering the listener.
            }
        }
        if (pending.isEmpty()) return finishWithoutUpdate(LocationProblem.NO_PROVIDER)
        handler.postDelayed(timeout, (deadline - SystemClock.elapsedRealtime()).coerceIn(0L, mode.timeoutMs))
    }

    private fun sources(): List<String> = when (mode) {
        LocationMode.SATELLITE -> listOf(LocationManager.GPS_PROVIDER)
        LocationMode.APPROXIMATE -> buildList {
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        }
    }

    private fun recentLocation(maxAgeMs: Long): Location? =
        (sources() + LocationManager.PASSIVE_PROVIDER).mapNotNull { provider ->
            try {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }.filter { it.usable(maxAgeMs) }.minByOrNull { it.ageMs() }

    // Elapsed time is unaffected by a clock or time zone change.
    private fun Location.ageMs() = if (elapsedRealtimeNanos > 0L) {
        (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000L
    } else {
        System.currentTimeMillis() - time
    }

    private fun Location.usable(maxAgeMs: Long) =
        latitude in -90.0..90.0 && longitude in -180.0..180.0 && ageMs() in 0..maxAgeMs

    override fun onLocationChanged(location: Location) {
        if (!active || location.provider !in pending || !location.usable(FRESH_MS)) return
        accept(location, cached = false)
    }

    override fun onProviderDisabled(provider: String) {
        if (active && pending.remove(provider) && pending.isEmpty()) {
            finishWithoutUpdate(LocationProblem.NO_PROVIDER)
        }
    }

    // Required on Android 8–10, before LocationListener supplied default implementations.
    override fun onProviderEnabled(provider: String) = Unit
    @Deprecated("Required on Android 8–10")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    private fun finishWithoutUpdate(problem: LocationProblem) {
        if (!active) return
        if (!mode.allowed(context)) return fail(LocationProblem.PERMISSION)
        if (!LocationManagerCompat.isLocationEnabled(manager)) return fail(LocationProblem.DISABLED)
        if (mode == LocationMode.APPROXIMATE) {
            recentLocation(MAX_CACHE_MS)?.let { return accept(it, cached = true) }
        }
        fail(problem)
    }

    private fun accept(location: Location, cached: Boolean) {
        if (!mode.allowed(context)) return fail(LocationProblem.PERMISSION)
        cancel()
        fun rounded(value: Double) = (value * 100).roundToInt() / 100.0
        onFix(rounded(location.latitude), rounded(location.longitude), cached)
    }

    private fun fail(problem: LocationProblem) {
        cancel()
        onFailure(problem)
    }

    fun cancel() {
        if (!active) return
        active = false
        handler.removeCallbacks(timeout)
        pending.clear()
        try {
            manager.removeUpdates(this)
        } catch (_: SecurityException) {
            // Permission was revoked while the request was running.
        }
    }

    companion object {
        private const val FRESH_MS = 2 * 60_000L
        private const val MAX_CACHE_MS = 10 * 60_000L
    }
}
