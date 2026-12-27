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
import java.util.concurrent.Future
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
    private var pending: Future<*>? = null
    private var generation = 0
    private var visible = false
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

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (visible == isVisible) return
        visible = isVisible
        if (visible) refresh() else cancelUpdates()
    }

    /** Re-localize cached hours and realign the next tick after a clock or time zone change. */
    fun refresh() {
        if (closed || !visible) return
        val time = now ?: ZonedDateTime.now()
        val cached = source.cached(time)
        if (pending == null && cached?.fresh(time) != true) {
            val version = generation
            pending = worker.submit {
                val hourly = source.fetch()
                main.post {
                    if (version != generation) return@post
                    pending = null
                    val received = now ?: ZonedDateTime.now()
                    val fresh = source.accept(hourly, received)
                    render(fresh ?: source.cached(received), received)
                }
            }
        }
        render(cached, time)
    }

    private fun render(report: ForecastSource.Report?, time: ZonedDateTime) {
        removeAllViews()
        if (report != null) addView(ForecastChart(context, report.hours), LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        val loading = pending != null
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
        // An empty panel should recover at the next hour even if its first request failed.
        if (now == null && !loading) {
            main.postDelayed(nextHour, 3_600_000 - time.toInstant().toEpochMilli() % 3_600_000)
        }
    }

    private fun cancelUpdates() {
        main.removeCallbacks(nextHour)
        generation++
        pending?.cancel(true)
        pending = null
    }

    fun close() {
        if (closed) return
        closed = true
        cancelUpdates()
        worker.shutdownNow()
    }

    override fun onDetachedFromWindow() {
        close()
        super.onDetachedFromWindow()
    }
}
