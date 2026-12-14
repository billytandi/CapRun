package com.caprun.app

import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.telemetry.FitParser
import com.garmin.fit.DateTime
import com.garmin.fit.FileEncoder
import com.garmin.fit.FileIdMesg
import com.garmin.fit.LapMesg
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.Sport
import com.garmin.fit.ZonesTargetMesg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.util.Date

class FitParserTest {

    @Test
    fun parsesBinaryFitWithRecordsLapsAndZones() {
        val tempFit = File.createTempFile("caprun_test_", ".fit")
        try {
            val startUnixMs = 1_765_670_400_000L // 2025-12-14T00:00:00Z
            val semiPerDeg = 2_147_483_648.0 / 180.0

            val encoder = FileEncoder(tempFit, com.garmin.fit.Fit.ProtocolVersion.V2_0)
            encoder.write(FileIdMesg().apply {
                type = com.garmin.fit.File.ACTIVITY
                timeCreated = DateTime(Date(startUnixMs))
            })
            encoder.write(ZonesTargetMesg().apply {
                maxHeartRate = 194.toShort()
            })

            for (sec in 0..10 step 2) {
                val rec = RecordMesg().apply {
                    timestamp = DateTime(Date(startUnixMs + sec * 1000L))
                    positionLat = ((-6.2000 + sec * 0.00003) * semiPerDeg).toInt()
                    positionLong = ((106.8000 + sec * 0.00002) * semiPerDeg).toInt()
                    distance = (sec * 3.5f)
                    enhancedAltitude = (20.0f + sec * 0.2f)
                    enhancedSpeed = 3.5f
                    heartRate = (145 + sec).toShort()
                    cadence = 89.toShort()
                    fractionalCadence = 0.5f
                    power = 285 + sec
                    temperature = 24.toByte()
                }
                encoder.write(rec)
            }

            encoder.write(LapMesg().apply {
                startTime = DateTime(Date(startUnixMs))
                timestamp = DateTime(Date(startUnixMs + 10_000L))
                totalDistance = 35f
                enhancedAvgSpeed = 3.5f
                avgHeartRate = 150.toShort()
            })
            encoder.write(SessionMesg().apply {
                sport = Sport.RUNNING
                startTime = DateTime(Date(startUnixMs))
                timestamp = DateTime(Date(startUnixMs + 10_000L))
                maxHeartRate = 155.toShort()
            })
            encoder.close()

            val track = FileInputStream(tempFit).use { FitParser.parse(it) }
            assertEquals(TelemetryFormat.FIT, track.format)
            assertEquals("Running", track.sportName)
            assertEquals(6, track.points.size)
            assertEquals(1, track.laps.size)
            assertTrue(track.hasGpsRoute)
            assertTrue(track.cadenceDoubledApplied)
            assertEquals(180, track.points.first().cadenceSpm) // (89 + 0.5) rounded -> 90 * 2
            assertEquals(285, track.points.first().powerWatts)
            assertEquals(24.0, track.points.first().temperatureC!!, 0.01)
            assertEquals(-6.2, track.points.first().lat!!, 0.001)
            assertEquals(194, track.detectedMaxHrBpm)
            assertNotNull(track.fileHrZones)
            assertTrue(track.fileHrZones!!.fromFile)
            assertTrue(TelemetryMetric.POWER in track.availableMetrics)
            assertTrue(TelemetryMetric.LAP_NUMBER in track.availableMetrics)
            assertTrue(TelemetryMetric.PACE in track.availableMetrics)
        } finally {
            tempFit.delete()
        }
    }
}
