package com.caprun.app.domain.telemetry

import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.LapRecord
import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryPoint
import com.caprun.app.domain.model.TelemetryTrack
import com.garmin.fit.Decode
import com.garmin.fit.FitRuntimeException
import com.garmin.fit.LapMesg
import com.garmin.fit.MesgBroadcaster
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.Sport
import com.garmin.fit.ZonesTargetMesg
import java.io.InputStream
import kotlin.math.roundToInt

object FitParser {

    // Garmin FIT epoch is 1989-12-31T00:00:00Z = 631065600 seconds after Unix epoch.
    private const val FIT_EPOCH_OFFSET_SEC = 631_065_600L
    private const val SEMICIRCLES_TO_DEGREES = 180.0 / 2_147_483_648.0

    fun parse(inputStream: InputStream): TelemetryTrack {
        val rawPoints = mutableListOf<TelemetryPoint>()
        val rawLaps = mutableListOf<LapRecord>()
        var sport: Sport? = null
        var sessionMaxHr: Int? = null
        var zonesTargetMaxHr: Int? = null
        var thresholdHr: Int? = null

        val decode = Decode()
        val broadcaster = MesgBroadcaster(decode)

        broadcaster.addListener { mesg: SessionMesg ->
            if (mesg.sport != null) sport = mesg.sport
            val maxHr = mesg.maxHeartRate?.toInt()
            if (maxHr != null && maxHr in 90..240) sessionMaxHr = maxHr
        }

        broadcaster.addListener { mesg: ZonesTargetMesg ->
            val maxHr = mesg.maxHeartRate?.toInt()
            if (maxHr != null && maxHr in 100..240) zonesTargetMaxHr = maxHr
            val lthr = mesg.thresholdHeartRate?.toInt()
            if (lthr != null && lthr in 90..220) thresholdHr = lthr
        }

        broadcaster.addListener { mesg: LapMesg ->
            val start = mesg.startTime?.timestamp?.let { fitSecToEpochMs(it) } ?: return@addListener
            val end = mesg.timestamp?.timestamp?.let { fitSecToEpochMs(it) } ?: return@addListener
            val avgSpd = mesg.enhancedAvgSpeed?.toDouble() ?: mesg.avgSpeed?.toDouble()
            rawLaps.add(
                LapRecord(
                    index = rawLaps.size + 1,
                    startEpochMs = start,
                    endEpochMs = end,
                    distanceMeters = mesg.totalDistance?.toDouble(),
                    avgSpeedMps = avgSpd,
                    avgHeartRateBpm = mesg.avgHeartRate?.toInt(),
                )
            )
        }

        broadcaster.addListener { mesg: RecordMesg ->
            val ts = mesg.timestamp?.timestamp ?: return@addListener
            val epochMs = fitSecToEpochMs(ts)
            val lat = mesg.positionLat?.let { it * SEMICIRCLES_TO_DEGREES }?.takeIf { it in -90.0..90.0 }
            val lon = mesg.positionLong?.let { it * SEMICIRCLES_TO_DEGREES }?.takeIf { it in -180.0..180.0 }
            val speed = mesg.enhancedSpeed?.toDouble() ?: mesg.speed?.toDouble()
            val ele = mesg.enhancedAltitude?.toDouble() ?: mesg.altitude?.toDouble()
            val rawCad = mesg.cadence?.toDouble()
            val fracCad = mesg.fractionalCadence?.toDouble() ?: 0.0
            val totalCad = rawCad?.let { (it + fracCad).roundToInt() }

            rawPoints.add(
                TelemetryPoint(
                    epochMs = epochMs,
                    elapsedMs = 0L,
                    lat = lat,
                    lon = lon,
                    distanceMeters = mesg.distance?.toDouble(),
                    elevationMeters = ele,
                    speedMps = speed,
                    heartRateBpm = mesg.heartRate?.toInt()?.takeIf { it in 25..245 },
                    cadenceSpm = totalCad,
                    powerWatts = mesg.power?.takeIf { it in 1..2500 },
                    temperatureC = mesg.temperature?.toDouble(),
                    gradePercent = mesg.grade?.toDouble(),
                )
            )
        }

        try {
            decode.read(inputStream, broadcaster, broadcaster)
        } catch (e: FitRuntimeException) {
            throw TelemetryParseException("Could not decode FIT file: ${e.message ?: "corrupted stream"}", e)
        } catch (e: Exception) {
            throw TelemetryParseException("Failed reading FIT file: ${e.message ?: "unknown error"}", e)
        }

        if (rawPoints.isEmpty()) {
            throw TelemetryParseException("FIT file contains no activity record points.")
        }

        val isRunningSport = sport == Sport.RUNNING || sport == null
        val nonNullCad = rawPoints.mapNotNull { it.cadenceSpm?.takeIf { c -> c > 0 } }
        val shouldDoubleCadence = isRunningSport && nonNullCad.isNotEmpty() && nonNullCad.average() < 120.0

        val lapsSorted = rawLaps.sortedBy { it.startEpochMs }.mapIndexed { idx, lap ->
            lap.copy(index = idx + 1)
        }

        val withCadAndLaps = rawPoints.map { pt ->
            val adjustedCad = if (shouldDoubleCadence) pt.cadenceSpm?.times(2) else pt.cadenceSpm
            val lapIdx = lapsSorted.firstOrNull { pt.epochMs in it.startEpochMs..it.endEpochMs }?.index
            pt.copy(cadenceSpm = adjustedCad, lapIndex = lapIdx)
        }

        val enriched = MetricCalculator.enrichPoints(withCadAndLaps)
        val available = MetricCalculator.detectAvailableMetrics(enriched, hasLaps = lapsSorted.isNotEmpty())
        val bounds = MetricCalculator.computeBounds(enriched)
        val peakRecordedHr = enriched.mapNotNull { it.heartRateBpm }.maxOrNull()
        val fileMaxHr = zonesTargetMaxHr ?: sessionMaxHr
        val capturedMaxHr = zonesTargetMaxHr
        val capturedLthr = thresholdHr
        val fileZones = when {
            capturedMaxHr != null -> HrZoneThresholds.fromMaxHr(capturedMaxHr, fromFile = true)
            capturedLthr != null -> {
                HrZoneThresholds(
                    z1MaxBpm = (capturedLthr * 0.80).roundToInt(),
                    z2MaxBpm = (capturedLthr * 0.90).roundToInt(),
                    z3MaxBpm = (capturedLthr * 0.96).roundToInt(),
                    z4MaxBpm = (capturedLthr * 1.02).roundToInt(),
                    maxHrBpm = (capturedLthr * 1.12).roundToInt().coerceAtLeast(peakRecordedHr ?: 185),
                    fromFile = true,
                )
            }
            else -> null
        }

        val sportLabel = when (sport) {
            Sport.RUNNING -> "Running"
            Sport.CYCLING -> "Cycling"
            Sport.WALKING -> "Walking"
            Sport.HIKING -> "Hiking"
            null -> "Activity"
            else -> sport.toString().lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        }

        return TelemetryTrack(
            format = TelemetryFormat.FIT,
            sportName = sportLabel,
            points = enriched,
            laps = lapsSorted,
            startEpochMs = enriched.first().epochMs,
            endEpochMs = enriched.last().epochMs,
            totalDistanceMeters = enriched.lastOrNull { it.distanceMeters != null }?.distanceMeters ?: 0.0,
            totalElevationGainMeters = enriched.lastOrNull { it.elevationGainMeters != null }?.elevationGainMeters ?: 0.0,
            detectedMaxHrBpm = fileMaxHr ?: peakRecordedHr,
            fileHrZones = fileZones,
            availableMetrics = available,
            metricBounds = bounds,
            hasGpsRoute = enriched.count { it.lat != null && it.lon != null } >= 2,
            cadenceDoubledApplied = shouldDoubleCadence,
        )
    }

    fun fitSecToEpochMs(fitTimestampSec: Long): Long = (fitTimestampSec + FIT_EPOCH_OFFSET_SEC) * 1000L
}
