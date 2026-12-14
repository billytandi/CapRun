package com.caprun.app

import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetryPoint
import com.caprun.app.domain.model.TelemetryTrack
import com.caprun.app.domain.telemetry.MetricCalculator
import com.caprun.app.domain.telemetry.TelemetryTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryTimelineTest {

    private fun buildTrack(points: List<TelemetryPoint>): TelemetryTrack {
        val enriched = MetricCalculator.enrichPoints(points)
        return TelemetryTrack(
            format = TelemetryFormat.GPX,
            sportName = "Running",
            points = enriched,
            laps = emptyList(),
            startEpochMs = enriched.first().epochMs,
            endEpochMs = enriched.last().epochMs,
            totalDistanceMeters = enriched.last().distanceMeters ?: 0.0,
            totalElevationGainMeters = enriched.last().elevationGainMeters ?: 0.0,
            detectedMaxHrBpm = enriched.mapNotNull { it.heartRateBpm }.maxOrNull(),
            fileHrZones = null,
            availableMetrics = MetricCalculator.detectAvailableMetrics(enriched, false),
            metricBounds = MetricCalculator.computeBounds(enriched),
            hasGpsRoute = true,
        )
    }

    @Test
    fun interpolatesLinearlyBetweenSamples() {
        val base = 1_700_000_000_000L
        val track = buildTrack(
            listOf(
                TelemetryPoint(base, 0, lat = -6.20, lon = 106.80, speedMps = 3.0, heartRateBpm = 140),
                TelemetryPoint(base + 2000L, 0, lat = -6.22, lon = 106.82, speedMps = 4.0, heartRateBpm = 160),
            )
        )
        val timeline = TelemetryTimeline(track)
        val mid = timeline.sampleAt(base + 1000L, hrZones = HrZoneThresholds.fromMaxHr(200))

        assertTrue(mid.isInActivityWindow)
        assertFalse(mid.isStaleGap)
        assertEquals(3.5, mid.speedMps!!, 0.001)
        assertEquals(150.0, mid.heartRateBpm!!, 0.01)
        assertEquals(3, mid.hrZoneNumber) // 150 / 200 = 75% -> Zone 3
        assertEquals(-6.21, mid.lat!!, 0.0001)
        assertEquals(0.5f, mid.progressFraction, 0.001f)
    }

    @Test
    fun flagsLargeGpsDropoutsAsStaleGap() {
        val base = 1_700_000_000_000L
        val track = buildTrack(
            listOf(
                TelemetryPoint(base, 0, speedMps = 3.5, heartRateBpm = 150),
                TelemetryPoint(base + 30_000L, 0, speedMps = 4.5, heartRateBpm = 170),
            )
        )
        val sample = TelemetryTimeline(track).sampleAt(base + 15_000L)
        assertTrue(sample.isStaleGap)
    }

    @Test
    fun appliesSmoothingWindowAndHidesMissingMetrics() {
        val base = 1_700_000_000_000L
        val track = buildTrack(
            listOf(
                TelemetryPoint(base, 0, heartRateBpm = 140),
                TelemetryPoint(base + 1000L, 0, heartRateBpm = 150),
                TelemetryPoint(base + 2000L, 0, heartRateBpm = 160),
            )
        )
        val smoothed = TelemetryTimeline(track).sampleAt(base + 1000L, smoothingWindowSec = 4f)
        assertEquals(150.0, smoothed.heartRateBpm!!, 0.01)
        assertFalse(TelemetryMetric.POWER in track.availableMetrics)
        assertFalse(TelemetryMetric.CADENCE in track.availableMetrics)
    }

    @Test
    fun computesElevationGainWithDeadband() {
        val base = 1_700_000_000_000L
        val pts = MetricCalculator.enrichPoints(
            listOf(
                TelemetryPoint(base, 0, elevationMeters = 100.0),
                TelemetryPoint(base + 1000L, 0, elevationMeters = 100.8), // below 1.5m deadband
                TelemetryPoint(base + 2000L, 0, elevationMeters = 102.0), // +2.0m from anchor 100
                TelemetryPoint(base + 3000L, 0, elevationMeters = 100.0), // drop resets anchor to 100
                TelemetryPoint(base + 4000L, 0, elevationMeters = 103.0), // +3.0m
            )
        )
        assertEquals(5.0, pts.last().elevationGainMeters!!, 0.01)
    }

    @Test
    fun smoothsSparseSmartRecordingWithoutStaircasePlateau() {
        val base = 1_700_000_000_000L
        val track = buildTrack(
            listOf(
                TelemetryPoint(base, 0, speedMps = 3.0, heartRateBpm = 140),
                TelemetryPoint(base + 4_000L, 0, speedMps = 3.8, heartRateBpm = 148),
                TelemetryPoint(base + 8_000L, 0, speedMps = 4.6, heartRateBpm = 156),
            )
        )
        val timeline = TelemetryTimeline(track)
        val samples = (1_000L..6_000L step 1_000L).map { offset ->
            timeline.sampleAt(base + offset, smoothingWindowSec = 3f).heartRateBpm!!
        }
        for (i in 1 until samples.size) {
            assertTrue(
                "Expected smooth monotonic rise without flat step: ${samples[i - 1]} -> ${samples[i]}",
                samples[i] > samples[i - 1] + 0.5,
            )
        }
    }

    @Test
    fun bridgesStaggeredNullMetricGapsContinuously() {
        val base = 1_700_000_000_000L
        val track = buildTrack(
            listOf(
                TelemetryPoint(base, 0, speedMps = 3.0, heartRateBpm = 140),
                TelemetryPoint(base + 1_000L, 0, speedMps = 3.2, heartRateBpm = null),
                TelemetryPoint(base + 2_000L, 0, speedMps = 3.4, heartRateBpm = 144),
            )
        )
        val sample = TelemetryTimeline(track).sampleAt(base + 1_000L, smoothingWindowSec = 0f)
        assertEquals(142.0, sample.heartRateBpm!!, 0.01)
    }
}
