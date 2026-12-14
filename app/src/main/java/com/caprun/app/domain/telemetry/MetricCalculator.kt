package com.caprun.app.domain.telemetry

import com.caprun.app.domain.model.MetricBounds
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetryPoint
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object MetricCalculator {

    private const val EARTH_RADIUS_M = 6_371_000.0
    private const val ELEVATION_GAIN_DEADBAND_M = 1.5
    private const val GRADE_WINDOW_DISTANCE_M = 30.0
    const val MIN_VALID_SPEED_MPS = 0.35 // ~47 min/km; below this treat pace as stopped

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_M * c
    }

    fun enrichPoints(rawPoints: List<TelemetryPoint>): List<TelemetryPoint> {
        if (rawPoints.isEmpty()) return emptyList()
        val sorted = rawPoints.sortedBy { it.epochMs }
        val startEpochMs = sorted.first().epochMs

        var cumulativeDistance = 0.0
        var hasAnyDistance = sorted.any { it.distanceMeters != null }
        var hasAnySpeed = sorted.any { it.speedMps != null }
        var hasAnyGain = sorted.any { it.elevationGainMeters != null }
        var hasAnyGrade = sorted.any { it.gradePercent != null }

        var lastEleAnchor: Double? = null
        var cumulativeGain = 0.0

        val pass1 = ArrayList<TelemetryPoint>(sorted.size)
        for (i in sorted.indices) {
            val pt = sorted[i]
            val elapsedMs = (pt.epochMs - startEpochMs).coerceAtLeast(0L)

            val dist: Double? = if (hasAnyDistance) {
                pt.distanceMeters?.also { cumulativeDistance = it } ?: cumulativeDistance.takeIf { i > 0 }
            } else if (pt.lat != null && pt.lon != null) {
                if (i > 0) {
                    val prev = sorted[i - 1]
                    if (prev.lat != null && prev.lon != null) {
                        val seg = haversineMeters(prev.lat, prev.lon, pt.lat, pt.lon)
                        if (seg < 250.0) cumulativeDistance += seg
                    }
                }
                cumulativeDistance
            } else {
                null
            }

            val speed: Double? = if (hasAnySpeed) {
                pt.speedMps
            } else if (i > 0 && dist != null) {
                val prevDist = pass1[i - 1].distanceMeters
                val dtSec = (pt.epochMs - pass1[i - 1].epochMs) / 1000.0
                if (prevDist != null && dtSec > 0.1) {
                    val rawSpd = (dist - prevDist) / dtSec
                    if (rawSpd in 0.0..15.0) rawSpd else null
                } else {
                    null
                }
            } else {
                null
            }

            val ele = pt.elevationMeters
            val gain: Double? = if (hasAnyGain) {
                pt.elevationGainMeters
            } else if (ele != null) {
                val anchor = lastEleAnchor
                if (anchor == null) {
                    lastEleAnchor = ele
                    0.0
                } else {
                    val delta = ele - anchor
                    if (delta >= ELEVATION_GAIN_DEADBAND_M) {
                        cumulativeGain += delta
                        lastEleAnchor = ele
                    } else if (delta <= -ELEVATION_GAIN_DEADBAND_M) {
                        lastEleAnchor = ele
                    }
                    cumulativeGain
                }
            } else {
                null
            }

            pass1.add(
                pt.copy(
                    elapsedMs = elapsedMs,
                    distanceMeters = dist,
                    speedMps = speed,
                    elevationGainMeters = gain,
                )
            )
        }

        if (hasAnyGrade) return pass1

        // Compute grade over a ~30m horizontal window to damp GPS altitude noise.
        var backIdx = 0
        val result = ArrayList<TelemetryPoint>(pass1.size)
        for (i in pass1.indices) {
            val cur = pass1[i]
            val curDist = cur.distanceMeters
            val curEle = cur.elevationMeters
            var grade: Double? = null
            if (curDist != null && curEle != null) {
                while (backIdx < i) {
                    val candidateDist = pass1[backIdx].distanceMeters
                    if (candidateDist != null && curDist - candidateDist > GRADE_WINDOW_DISTANCE_M) {
                        backIdx++
                    } else {
                        break
                    }
                }
                val ref = pass1[backIdx]
                val refDist = ref.distanceMeters
                val refEle = ref.elevationMeters
                if (refDist != null && refEle != null && curDist - refDist >= 8.0) {
                    grade = ((curEle - refEle) / (curDist - refDist) * 100.0).coerceIn(-35.0, 35.0)
                }
            }
            result.add(cur.copy(gradePercent = grade))
        }
        return result
    }

    fun speedToPaceSecPerKm(speedMps: Double?): Double? {
        if (speedMps == null || speedMps < MIN_VALID_SPEED_MPS) return null
        return (1000.0 / speedMps).coerceIn(120.0, 1800.0)
    }

    fun detectAvailableMetrics(
        points: List<TelemetryPoint>,
        hasLaps: Boolean,
    ): Set<TelemetryMetric> {
        val metrics = linkedSetOf<TelemetryMetric>()
        if (points.any { it.speedMps != null && it.speedMps >= MIN_VALID_SPEED_MPS }) {
            metrics.add(TelemetryMetric.PACE)
            metrics.add(TelemetryMetric.SPEED)
        }
        if (points.any { it.heartRateBpm != null && it.heartRateBpm > 0 }) {
            metrics.add(TelemetryMetric.HEART_RATE)
            metrics.add(TelemetryMetric.HR_ZONE)
        }
        if (points.any { it.cadenceSpm != null && it.cadenceSpm > 0 }) {
            metrics.add(TelemetryMetric.CADENCE)
        }
        if (points.any { it.distanceMeters != null }) {
            metrics.add(TelemetryMetric.DISTANCE)
        }
        if (points.any { it.elevationMeters != null }) {
            metrics.add(TelemetryMetric.ELEVATION)
        }
        if (points.any { it.elevationGainMeters != null }) {
            metrics.add(TelemetryMetric.ELEVATION_GAIN)
        }
        if (points.any { it.gradePercent != null }) {
            metrics.add(TelemetryMetric.GRADE)
        }
        if (points.any { it.powerWatts != null && it.powerWatts > 0 }) {
            metrics.add(TelemetryMetric.POWER)
        }
        if (points.any { it.temperatureC != null }) {
            metrics.add(TelemetryMetric.TEMPERATURE)
        }
        if (points.isNotEmpty()) {
            metrics.add(TelemetryMetric.ELAPSED_TIME)
            metrics.add(TelemetryMetric.TIME_OF_DAY)
        }
        if (hasLaps || points.any { it.lapIndex != null }) {
            metrics.add(TelemetryMetric.LAP_NUMBER)
            if (TelemetryMetric.PACE in metrics) {
                metrics.add(TelemetryMetric.LAP_PACE)
            }
        }
        return metrics
    }

    fun computeBounds(points: List<TelemetryPoint>): Map<TelemetryMetric, MetricBounds> {
        val map = mutableMapOf<TelemetryMetric, MetricBounds>()

        fun record(metric: TelemetryMetric, values: List<Double>) {
            if (values.isEmpty()) return
            val min = values.min()
            val max = values.max()
            val avg = values.average()
            map[metric] = MetricBounds(min = min, max = max, avg = avg)
        }

        val speeds = points.mapNotNull { it.speedMps?.takeIf { s -> s >= MIN_VALID_SPEED_MPS } }
        record(TelemetryMetric.SPEED, speeds.map { it * 3.6 })
        val paces = speeds.mapNotNull { speedToPaceSecPerKm(it) }
        record(TelemetryMetric.PACE, paces)
        record(TelemetryMetric.LAP_PACE, paces)
        record(TelemetryMetric.HEART_RATE, points.mapNotNull { it.heartRateBpm?.takeIf { v -> v > 0 }?.toDouble() })
        map[TelemetryMetric.HR_ZONE] = MetricBounds(1.0, 5.9, 3.0)
        record(TelemetryMetric.CADENCE, points.mapNotNull { it.cadenceSpm?.takeIf { v -> v > 0 }?.toDouble() })
        record(TelemetryMetric.DISTANCE, points.mapNotNull { it.distanceMeters?.div(1000.0) })
        record(TelemetryMetric.ELEVATION, points.mapNotNull { it.elevationMeters })
        record(TelemetryMetric.ELEVATION_GAIN, points.mapNotNull { it.elevationGainMeters })
        record(TelemetryMetric.GRADE, points.mapNotNull { it.gradePercent })
        record(TelemetryMetric.POWER, points.mapNotNull { it.powerWatts?.takeIf { v -> v > 0 }?.toDouble() })
        record(TelemetryMetric.TEMPERATURE, points.mapNotNull { it.temperatureC })

        return map
    }
}
