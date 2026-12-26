package com.example.deskclock

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.time.ZonedDateTime
import java.util.Date
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** A detail-only forecast. No work starts until the weather panel is visible. */
@android.annotation.SuppressLint("ViewConstructor") // Only created in code with live data.
internal class ForecastPanel @JvmOverloads constructor(
    context: Context,
    latitude: Double,
    longitude: Double,
    private val now: ZonedDateTime? = null,
    private val source: ForecastSource = ForecastSource(context, latitude, longitude)
) : LinearLayout(context) {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val nextHour = Runnable { refresh() }
    private var loading = false
    private var closed = false
    private val status = TextView(context).apply {
        gravity = Gravity.CENTER
        minHeight = (48 * resources.displayMetrics.density).roundToInt()
        textSize = 14f
        setOnClickListener { refresh() }
    }

    init {
        orientation = VERTICAL
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && isAttachedToWindow) refresh()
        else main.removeCallbacks(nextHour)
    }

    private fun refresh() {
        if (closed || loading || windowVisibility != VISIBLE) return
        val time = now ?: ZonedDateTime.now()
        val cached = source.cached(time)
        loading = cached?.fresh(time) != true
        render(cached)
        if (!loading) return
        worker.execute {
            val hourly = source.fetch()
            main.post {
                if (closed) return@post
                loading = false
                val received = now ?: ZonedDateTime.now()
                val fresh = source.accept(hourly, received)
                if (windowVisibility == VISIBLE) render(fresh ?: source.cached(received))
            }
        }
    }

    private fun render(report: ForecastSource.Report?) {
        removeAllViews()
        if (report != null) addView(ForecastChart(context, report.hours), LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        val time = now ?: ZonedDateTime.now()
        val message = when {
            loading -> context.getString(R.string.forecast_loading)
            report == null -> context.getString(R.string.forecast_retry)
            !report.fresh(time) -> context.getString(R.string.forecast_cached,
                DateFormat.getTimeFormat(context).format(Date(report.fetched)))
            else -> null
        }
        if (message != null) {
            status.text = message
            status.isClickable = !loading
            status.isFocusable = !loading
            status.setTextColor(context.getColor(if (loading) R.color.secondary else R.color.accent))
            addView(status, LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        main.removeCallbacks(nextHour)
        if (now == null && report != null) {
            main.postDelayed(nextHour, 3_600_000 - time.toInstant().toEpochMilli() % 3_600_000)
        }
    }

    fun close() {
        closed = true
        main.removeCallbacks(nextHour)
        worker.shutdownNow()
    }

    override fun onDetachedFromWindow() {
        close()
        super.onDetachedFromWindow()
    }
}
