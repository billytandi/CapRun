package com.caprun.app.domain.telemetry

import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetrySample
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object UnitFormatter {

    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

    fun formatValue(
        metric: TelemetryMetric,
        sample: TelemetrySample,
        decimals: Int = metric.defaultDecimals,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        return when (metric) {
            TelemetryMetric.PACE -> formatPace(sample.paceSecPerKm)
            TelemetryMetric.LAP_PACE -> formatPace(sample.lapPaceSecPerKm)
            TelemetryMetric.SPEED -> formatNumber(sample.speedMps?.times(3.6), decimals)
            TelemetryMetric.HEART_RATE -> formatNumber(sample.heartRateBpm, 0)
            TelemetryMetric.HR_ZONE -> sample.hrZoneNumber?.let { z ->
                if (decimals > 0) {
                    val zv = sample.hrZoneValue ?: z.toDouble()
                    String.format(Locale.US, "Z%.1f", zv)
                } else {
                    "Z$z"
                }
            } ?: "--"
            TelemetryMetric.CADENCE -> formatNumber(sample.cadenceSpm, 0)
            TelemetryMetric.DISTANCE -> formatNumber(sample.distanceMeters?.div(1000.0), decimals.coerceIn(0, 3))
            TelemetryMetric.ELEVATION -> formatNumber(sample.elevationMeters, decimals.coerceIn(0, 1))
            TelemetryMetric.ELEVATION_GAIN -> sample.elevationGainMeters?.let {
                "+${formatNumber(it, decimals.coerceIn(0, 1))}"
            } ?: "--"
            TelemetryMetric.GRADE -> sample.gradePercent?.let {
                val sign = if (it >= 0.05) "+" else ""
                "$sign${formatNumber(it, decimals.coerceIn(0, 1))}"
            } ?: "--"
            TelemetryMetric.POWER -> formatNumber(sample.powerWatts, 0)
            TelemetryMetric.TEMPERATURE -> formatNumber(sample.temperatureC, decimals.coerceIn(0, 1))
            TelemetryMetric.ELAPSED_TIME -> formatDuration(sample.elapsedMs)
            TelemetryMetric.LAP_NUMBER -> sample.lapNumber?.toString() ?: "--"
            TelemetryMetric.TIME_OF_DAY -> Instant.ofEpochMilli(sample.epochMs)
                .atZone(zoneId)
                .format(clockFormatter)
        }
    }

    fun formatPace(paceSecPerKm: Double?): String {
        if (paceSecPerKm == null || paceSecPerKm <= 0.0 || paceSecPerKm.isNaN()) return "--:--"
        val totalSec = paceSecPerKm.roundToInt()
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatDuration(durationMs: Long): String {
        val safeSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = safeSec / 3600L
        val mins = (safeSec % 3600L) / 60L
        val secs = safeSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatOffset(offsetMs: Long): String {
        val sign = if (offsetMs < 0L) "-" else "+"
        val absMs = abs(offsetMs)
        val sec = absMs / 1000L
        val tenths = (absMs % 1000L) / 100L
        return if (sec >= 60L) {
            val mins = sec / 60L
            val remSec = sec % 60L
            String.format(Locale.US, "%s%d:%02d.%d", sign, mins, remSec, tenths)
        } else {
            String.format(Locale.US, "%s%d.%ds", sign, sec, tenths)
        }
    }

    private fun formatNumber(value: Double?, decimals: Int): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "--"
        val clamped = decimals.coerceIn(0, 3)
        return String.format(Locale.US, "%.${clamped}f", value)
    }
}
