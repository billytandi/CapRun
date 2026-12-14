package com.caprun.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class TelemetryFormat {
    GPX,
    FIT,
}

@Serializable
enum class TelemetryMetric(
    val displayName: String,
    val shortLabel: String,
    val unit: String,
    val defaultDecimals: Int,
    val supportsGauge: Boolean = true,
    val supportsSparkline: Boolean = true,
) {
    PACE("Pace", "PACE", "/km", 0),
    SPEED("Speed", "SPEED", "km/h", 1),
    HEART_RATE("Heart Rate", "HR", "bpm", 0),
    HR_ZONE("HR Zone", "ZONE", "", 1, supportsSparkline = false),
    CADENCE("Cadence", "CAD", "spm", 0),
    DISTANCE("Distance", "DIST", "km", 2, supportsSparkline = false),
    ELEVATION("Elevation", "ELEV", "m", 0),
    ELEVATION_GAIN("Elev. Gain", "GAIN", "m", 0, supportsGauge = false),
    GRADE("Grade", "GRADE", "%", 1),
    POWER("Power", "PWR", "W", 0),
    TEMPERATURE("Temperature", "TEMP", "°C", 1),
    ELAPSED_TIME("Elapsed Time", "TIME", "", 0, supportsGauge = false, supportsSparkline = false),
    LAP_NUMBER("Lap", "LAP", "", 0, supportsGauge = false, supportsSparkline = false),
    LAP_PACE("Lap Pace", "LAP PACE", "/km", 0),
    TIME_OF_DAY("Clock", "CLOCK", "", 0, supportsGauge = false, supportsSparkline = false),
}

data class TelemetryPoint(
    val epochMs: Long,
    val elapsedMs: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    val distanceMeters: Double? = null,
    val elevationMeters: Double? = null,
    val speedMps: Double? = null,
    val heartRateBpm: Int? = null,
    val cadenceSpm: Int? = null,
    val powerWatts: Int? = null,
    val temperatureC: Double? = null,
    val gradePercent: Double? = null,
    val elevationGainMeters: Double? = null,
    val lapIndex: Int? = null,
)

data class LapRecord(
    val index: Int, // 1-based lap number
    val startEpochMs: Long,
    val endEpochMs: Long,
    val distanceMeters: Double? = null,
    val avgSpeedMps: Double? = null,
    val avgHeartRateBpm: Int? = null,
)

@Serializable
data class HrZoneThresholds(
    val z1MaxBpm: Int,
    val z2MaxBpm: Int,
    val z3MaxBpm: Int,
    val z4MaxBpm: Int,
    val maxHrBpm: Int,
    val fromFile: Boolean = false,
) {
    fun zoneFor(bpm: Int): Double {
        if (bpm <= 0) return 0.0
        return when {
            bpm < z1MaxBpm -> {
                val base = (maxHrBpm * 0.45).coerceAtLeast(60.0)
                (1.0 + ((bpm - base) / (z1MaxBpm - base).coerceAtLeast(1.0)).coerceIn(0.0, 0.99))
            }
            bpm < z2MaxBpm -> 2.0 + ((bpm - z1MaxBpm).toDouble() / (z2MaxBpm - z1MaxBpm).coerceAtLeast(1))
            bpm < z3MaxBpm -> 3.0 + ((bpm - z2MaxBpm).toDouble() / (z3MaxBpm - z2MaxBpm).coerceAtLeast(1))
            bpm < z4MaxBpm -> 4.0 + ((bpm - z3MaxBpm).toDouble() / (z4MaxBpm - z3MaxBpm).coerceAtLeast(1))
            else -> (5.0 + ((bpm - z4MaxBpm).toDouble() / (maxHrBpm - z4MaxBpm).coerceAtLeast(10))).coerceAtMost(5.9)
        }
    }

    fun zoneNumber(bpm: Int): Int {
        if (bpm <= 0) return 0
        return when {
            bpm < z1MaxBpm -> 1
            bpm < z2MaxBpm -> 2
            bpm < z3MaxBpm -> 3
            bpm < z4MaxBpm -> 4
            else -> 5
        }
    }

    companion object {
        fun fromMaxHr(maxHrBpm: Int, fromFile: Boolean = false): HrZoneThresholds {
            val safeMax = maxHrBpm.coerceIn(120, 230)
            return HrZoneThresholds(
                z1MaxBpm = (safeMax * 0.60).toInt(),
                z2MaxBpm = (safeMax * 0.70).toInt(),
                z3MaxBpm = (safeMax * 0.80).toInt(),
                z4MaxBpm = (safeMax * 0.90).toInt(),
                maxHrBpm = safeMax,
                fromFile = fromFile,
            )
        }
    }
}

data class MetricBounds(
    val min: Double,
    val max: Double,
    val avg: Double,
)

data class TelemetryTrack(
    val format: TelemetryFormat,
    val sportName: String,
    val points: List<TelemetryPoint>,
    val laps: List<LapRecord>,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val totalDistanceMeters: Double,
    val totalElevationGainMeters: Double,
    val detectedMaxHrBpm: Int?,
    val fileHrZones: HrZoneThresholds?,
    val availableMetrics: Set<TelemetryMetric>,
    val metricBounds: Map<TelemetryMetric, MetricBounds>,
    val hasGpsRoute: Boolean,
    val cadenceDoubledApplied: Boolean = false,
) {
    val durationMs: Long
        get() = (endEpochMs - startEpochMs).coerceAtLeast(0L)
}

data class TelemetrySample(
    val epochMs: Long,
    val elapsedMs: Long,
    val isInActivityWindow: Boolean,
    val isStaleGap: Boolean,
    val lat: Double? = null,
    val lon: Double? = null,
    val distanceMeters: Double? = null,
    val elevationMeters: Double? = null,
    val elevationGainMeters: Double? = null,
    val speedMps: Double? = null,
    val paceSecPerKm: Double? = null,
    val heartRateBpm: Double? = null,
    val hrZoneValue: Double? = null,
    val hrZoneNumber: Int? = null,
    val cadenceSpm: Double? = null,
    val powerWatts: Double? = null,
    val temperatureC: Double? = null,
    val gradePercent: Double? = null,
    val lapNumber: Int? = null,
    val lapPaceSecPerKm: Double? = null,
    val lapDistanceMeters: Double? = null,
    val progressFraction: Float = 0f,
) {
    fun numericValue(metric: TelemetryMetric): Double? = when (metric) {
        TelemetryMetric.PACE -> paceSecPerKm
        TelemetryMetric.SPEED -> speedMps?.let { it * 3.6 }
        TelemetryMetric.HEART_RATE -> heartRateBpm
        TelemetryMetric.HR_ZONE -> hrZoneValue
        TelemetryMetric.CADENCE -> cadenceSpm
        TelemetryMetric.DISTANCE -> distanceMeters?.let { it / 1000.0 }
        TelemetryMetric.ELEVATION -> elevationMeters
        TelemetryMetric.ELEVATION_GAIN -> elevationGainMeters
        TelemetryMetric.GRADE -> gradePercent
        TelemetryMetric.POWER -> powerWatts
        TelemetryMetric.TEMPERATURE -> temperatureC
        TelemetryMetric.ELAPSED_TIME -> elapsedMs / 1000.0
        TelemetryMetric.LAP_NUMBER -> lapNumber?.toDouble()
        TelemetryMetric.LAP_PACE -> lapPaceSecPerKm
        TelemetryMetric.TIME_OF_DAY -> (epochMs % 86_400_000L) / 1000.0
    }
}
