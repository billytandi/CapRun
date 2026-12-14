package com.caprun.app

import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.telemetry.GpxParser
import com.caprun.app.domain.telemetry.TelemetryParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxParserTest {

    @Test
    fun parsesStandardGpxWithGarminExtensions() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="TestWatch"
                 xmlns="http://www.topografix.com/GPX/1/1"
                 xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v1">
              <trk>
                <name>Morning Tempo</name>
                <type>running</type>
                <trkseg>
                  <trkpt lat="-6.200000" lon="106.800000">
                    <ele>10.0</ele>
                    <time>2026-12-14T00:00:00Z</time>
                    <extensions>
                      <gpxtpx:TrackPointExtension>
                        <gpxtpx:hr>142</gpxtpx:hr>
                        <gpxtpx:cad>88</gpxtpx:cad>
                        <gpxtpx:atemp>25.5</gpxtpx:atemp>
                      </gpxtpx:TrackPointExtension>
                    </extensions>
                  </trkpt>
                  <trkpt lat="-6.200090" lon="106.800000">
                    <ele>12.0</ele>
                    <time>2026-12-14T00:00:03Z</time>
                    <extensions>
                      <gpxtpx:TrackPointExtension>
                        <gpxtpx:hr>150</gpxtpx:hr>
                        <gpxtpx:cad>90</gpxtpx:cad>
                        <gpxtpx:atemp>25.5</gpxtpx:atemp>
                      </gpxtpx:TrackPointExtension>
                    </extensions>
                  </trkpt>
                  <trkpt lat="-6.200180" lon="106.800000">
                    <ele>14.0</ele>
                    <time>2026-12-14T00:00:06Z</time>
                    <extensions>
                      <gpxtpx:TrackPointExtension>
                        <gpxtpx:hr>156</gpxtpx:hr>
                        <gpxtpx:cad>91</gpxtpx:cad>
                        <gpxtpx:atemp>25.6</gpxtpx:atemp>
                      </gpxtpx:TrackPointExtension>
                    </extensions>
                  </trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val track = GpxParser.parse(gpx.byteInputStream())
        assertEquals(TelemetryFormat.GPX, track.format)
        assertEquals(3, track.points.size)
        assertTrue(track.hasGpsRoute)
        assertTrue(track.cadenceDoubledApplied)
        assertEquals(176, track.points[0].cadenceSpm)
        assertEquals(156, track.detectedMaxHrBpm)
        assertTrue(track.totalDistanceMeters > 15.0)
        assertTrue(track.totalElevationGainMeters >= 4.0)
        assertTrue(TelemetryMetric.HEART_RATE in track.availableMetrics)
        assertTrue(TelemetryMetric.CADENCE in track.availableMetrics)
        assertTrue(TelemetryMetric.TEMPERATURE in track.availableMetrics)
        assertTrue(TelemetryMetric.PACE in track.availableMetrics)
        assertFalse(TelemetryMetric.POWER in track.availableMetrics)
    }

    @Test(expected = TelemetryParseException::class)
    fun rejectsEmptyGpxTrack() {
        val gpx = """<?xml version="1.0"?><gpx version="1.1"><trk><trkseg></trkseg></trk></gpx>"""
        GpxParser.parse(gpx.byteInputStream())
    }

    @Test(expected = TelemetryParseException::class)
    fun rejectsTrackPointsWithoutTimestamps() {
        val gpx = """
            <?xml version="1.0"?>
            <gpx version="1.1"><trk><trkseg>
              <trkpt lat="1.0" lon="2.0"><ele>10</ele></trkpt>
            </trkseg></trk></gpx>
        """.trimIndent()
        GpxParser.parse(gpx.byteInputStream())
    }
}
