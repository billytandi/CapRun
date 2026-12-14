package com.caprun.app.domain.telemetry

import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetryPoint
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.model.TelemetryTrack
import kotlin.math.abs
import kotlin.math.roundToInt

class TelemetryTimeline(
    val track: TelemetryTrack,
) {
    private val points = track.points
    private val epochArray = LongArray(points.size) { points[it].epochMs }

    // Per-metric dense series drop null/invalid rows so staggered watch sensors
    // interpolate smoothly across short holes instead of freezing and jumping.
    private val latSeries = buildSeries { it.lat }
    private val lonSeries = buildSeries { it.lon }
    private val distanceSeries = buildSeries { it.distanceMeters }
    private val elevationSeries = buildSeries { it.elevationMeters }
    private val elevationGainSeries = buildSeries { it.elevationGainMeters }
    private val speedSeries = buildSeries { it.speedMps }
    private val hrSeries = buildSeries { it.heartRateBpm?.takeIf { v -> v > 0 }?.toDouble() }
    private val cadenceSeries = buildSeries { it.cadenceSpm?.takeIf { v -> v > 0 }?.toDouble() }
    private val powerSeries = buildSeries { it.powerWatts?.takeIf { v -> v > 0 }?.toDouble() }
    private val tempSeries = buildSeries { it.temperatureC }
    private val gradeSeries = buildSeries { it.gradePercent }

    fun sampleAt(
        epochMs: Long,
        smoothingWindowSec: Float = 0f,
        hrZones: HrZoneThresholds = track.fileHrZones ?: HrZoneThresholds.fromMaxHr(190),
    ): TelemetrySample {
        if (points.isEmpty()) {
            return TelemetrySample(
                epochMs = epochMs,
                elapsedMs = 0L,
                isInActivityWindow = false,
                isStaleGap = true,
            )
        }

        val inWindow = epochMs in track.startEpochMs..track.endEpochMs
        val clampedEpoch = epochMs.coerceIn(track.startEpochMs, track.endEpochMs)
        val rawIdx = epochArray.binarySearch(clampedEpoch)

        val isStaleGap = if (rawIdx >= 0) {
            false
        } else {
            val insertIdx = -rawIdx - 1
            when {
                insertIdx <= 0 || insertIdx >= points.size -> !inWindow
                else -> (points[insertIdx].epochMs - points[insertIdx - 1].epochMs) > MAX_INTERPOLATION_GAP_MS
            }
        }

        val nearestLapIdx = if (rawIdx >= 0) {
            points[rawIdx].lapIndex
        } else {
            val insertIdx = -rawIdx - 1
            when {
                insertIdx <= 0 -> points.first().lapIndex
                insertIdx >= points.size -> points.last().lapIndex
                else -> {
                    val a = points[insertIdx - 1]
                    val b = points[insertIdx]
                    val frac = (clampedEpoch - a.epochMs).toDouble() /
                        (b.epochMs - a.epochMs).coerceAtLeast(1L).toDouble()
                    if (frac < 0.5) a.lapIndex else b.lapIndex
                }
            }
        }

        val windowMs = if (smoothingWindowSec > 0.25f) (smoothingWindowSec * 1000f).toLong() else 0L

        val speed = speedSeries?.sample(clampedEpoch, windowMs)
        val hr = hrSeries?.sample(clampedEpoch, windowMs)
        val cad = cadenceSeries?.sample(clampedEpoch, windowMs)
        val pwr = powerSeries?.sample(clampedEpoch, windowMs)
        val grade = gradeSeries?.sample(clampedEpoch, windowMs)

        val progress = if (track.durationMs > 0L) {
            ((clampedEpoch - track.startEpochMs).toFloat() / track.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val activeLap = track.laps.firstOrNull { clampedEpoch in it.startEpochMs..it.endEpochMs }
        val paceSecPerKm = MetricCalculator.speedToPaceSecPerKm(speed)
        val lapNum = activeLap?.index ?: nearestLapIdx
        val lapPace = activeLap?.avgSpeedMps?.let { MetricCalculator.speedToPaceSecPerKm(it) } ?: paceSecPerKm

        return TelemetrySample(
            epochMs = epochMs,
            elapsedMs = (epochMs - track.startEpochMs).coerceAtLeast(0L),
            isInActivityWindow = inWindow,
            isStaleGap = isStaleGap,
            lat = latSeries?.sampleLinear(clampedEpoch),
            lon = lonSeries?.sampleLinear(clampedEpoch),
            distanceMeters = distanceSeries?.sampleLinear(clampedEpoch),
            elevationMeters = elevationSeries?.sampleLinear(clampedEpoch),
            elevationGainMeters = elevationGainSeries?.sampleLinear(clampedEpoch),
            speedMps = speed,
            paceSecPerKm = paceSecPerKm,
            heartRateBpm = hr,
            hrZoneValue = hr?.let { hrZones.zoneFor(it.roundToInt()) },
            hrZoneNumber = hr?.let { hrZones.zoneNumber(it.roundToInt()) },
            cadenceSpm = cad,
            powerWatts = pwr,
            temperatureC = tempSeries?.sampleLinear(clampedEpoch),
            gradePercent = grade,
            lapNumber = lapNum,
            lapPaceSecPerKm = lapPace,
            lapDistanceMeters = activeLap?.distanceMeters,
            progressFraction = progress,
        )
    }

    fun sparklineSeries(metric: TelemetryMetric, maxSamples: Int = 220): List<Pair<Float, Double>> {
        if (points.isEmpty()) return emptyList()
        val raw = mutableListOf<Pair<Float, Double>>()
        val totalMs = track.durationMs.coerceAtLeast(1L).toFloat()

        for (pt in points) {
            val v: Double? = when (metric) {
                TelemetryMetric.PACE, TelemetryMetric.LAP_PACE -> MetricCalculator.speedToPaceSecPerKm(pt.speedMps)
                TelemetryMetric.SPEED -> pt.speedMps?.times(3.6)
                TelemetryMetric.HEART_RATE -> pt.heartRateBpm?.toDouble()
                TelemetryMetric.CADENCE -> pt.cadenceSpm?.toDouble()
                TelemetryMetric.ELEVATION -> pt.elevationMeters
                TelemetryMetric.ELEVATION_GAIN -> pt.elevationGainMeters
                TelemetryMetric.GRADE -> pt.gradePercent
                TelemetryMetric.POWER -> pt.powerWatts?.toDouble()
                TelemetryMetric.TEMPERATURE -> pt.temperatureC
                else -> null
            }
            if (v != null && !v.isNaN() && !v.isInfinite()) {
                val x = ((pt.epochMs - track.startEpochMs).toFloat() / totalMs).coerceIn(0f, 1f)
                raw.add(x to v)
            }
        }

        if (raw.size <= maxSamples) return raw
        val step = raw.size.toDouble() / maxSamples.toDouble()
        return List(maxSamples) { idx ->
            val target = (idx * step).toInt().coerceIn(0, raw.lastIndex)
            raw[target]
        }
    }

    private fun buildSeries(selector: (TelemetryPoint) -> Double?): MetricSeries? {
        val epochsList = ArrayList<Long>(points.size)
        val valuesList = ArrayList<Double>(points.size)
        for (pt in points) {
            val v = selector(pt)
            if (v != null && !v.isNaN() && !v.isInfinite()) {
                epochsList.add(pt.epochMs)
                valuesList.add(v)
            }
        }
        if (epochsList.isEmpty()) return null
        return MetricSeries(epochsList.toLongArray(), valuesList.toDoubleArray())
    }

    private class MetricSeries(
        private val epochs: LongArray,
        private val values: DoubleArray,
    ) {
        private val firstEpoch = epochs.first()
        private val lastEpoch = epochs.last()

        fun sample(centerEpochMs: Long, windowMs: Long): Double {
            if (windowMs < 250L || epochs.size == 1) return sampleLinear(centerEpochMs)

            // Resample the continuous linear curve with triangular weights so sparse
            // smart-recording files (3-5s intervals) never turn into flat steps/jumps.
            val half = windowMs / 2.0
            val steps = SMOOTH_SAMPLE_STEPS
            val stepMs = windowMs.toDouble() / (steps - 1)
            val centerVal = sampleLinear(centerEpochMs)
            if (centerEpochMs < firstEpoch || centerEpochMs > lastEpoch) return centerVal

            var weightedSum = 0.0
            var weightTotal = 0.0
            for (i in 0 until steps) {
                val offsetMs = -half + i * stepMs
                val tEpoch = (centerEpochMs + offsetMs).toLong()
                if (tEpoch < firstEpoch || tEpoch > lastEpoch) continue
                // Skip samples that sit across a large (>15s) recording gap from center.
                if (hasLargeGapBetween(minOf(tEpoch, centerEpochMs), maxOf(tEpoch, centerEpochMs))) continue
                val w = 1.0 - (abs(offsetMs) / (half + stepMs))
                weightedSum += sampleLinear(tEpoch) * w
                weightTotal += w
            }
            return if (weightTotal > 0.0) weightedSum / weightTotal else centerVal
        }

        fun sampleLinear(epochMs: Long): Double {
            if (epochs.size == 1) return values[0]
            if (epochMs <= firstEpoch) return values[0]
            if (epochMs >= lastEpoch) return values[values.lastIndex]

            val idx = epochs.binarySearch(epochMs)
            if (idx >= 0) return values[idx]

            val insertIdx = -idx - 1
            val aEpoch = epochs[insertIdx - 1]
            val bEpoch = epochs[insertIdx]
            val gapMs = bEpoch - aEpoch
            // Hold last valid value across tunnels / auto-pause gaps (>15s).
            if (gapMs > MAX_INTERPOLATION_GAP_MS || gapMs <= 0L) {
                return values[insertIdx - 1]
            }
            val frac = (epochMs - aEpoch).toDouble() / gapMs.toDouble()
            return values[insertIdx - 1] + (values[insertIdx] - values[insertIdx - 1]) * frac
        }

        private fun hasLargeGapBetween(loEpoch: Long, hiEpoch: Long): Boolean {
            if (hiEpoch <= loEpoch) return false
            val loIdx = lowerBound(loEpoch).coerceAtLeast(1)
            val hiIdx = upperBound(hiEpoch).coerceAtMost(epochs.lastIndex)
            for (i in loIdx..hiIdx) {
                if (epochs[i] - epochs[i - 1] > MAX_INTERPOLATION_GAP_MS) return true
            }
            return false
        }

        private fun lowerBound(target: Long): Int {
            var lo = 0
            var hi = epochs.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (epochs[mid] < target) lo = mid + 1 else hi = mid
            }
            return lo
        }

        private fun upperBound(target: Long): Int {
            var lo = 0
            var hi = epochs.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (epochs[mid] <= target) lo = mid + 1 else hi = mid
            }
            return lo
        }
    }

    companion object {
        private const val MAX_INTERPOLATION_GAP_MS = 15_000L
        private const val SMOOTH_SAMPLE_STEPS = 11
    }
}
