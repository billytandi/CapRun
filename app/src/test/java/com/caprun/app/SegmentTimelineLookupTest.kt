package com.caprun.app

import com.caprun.app.domain.model.TimestampSource
import com.caprun.app.domain.model.VideoClip
import com.caprun.app.domain.sync.SegmentTimelineLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SegmentTimelineLookupTest {

    @Test
    fun mapsMonotonicExportTimeAcrossTrimmedMultiClips() {
        val base = 1_765_670_400_000L
        val c0 = VideoClip(
            id = "c0", projectId = "p", orderIndex = 0, contentUri = "u0", displayName = "0.mp4",
            durationMs = 20_000L, width = 1920, height = 1080, rotationDegrees = 0,
            hasAudio = true, isHdr = false, detectedTimestampEpochMs = base,
            timestampSource = TimestampSource.QUICKTIME_TAG, manualTimestampEpochMs = null,
            isEndTimestamp = false, syncOffsetMs = 0L, trimStartMs = 2_000L, trimEndMs = 12_000L,
            volume = 1f, isMuted = false,
        )
        val c1 = VideoClip(
            id = "c1", projectId = "p", orderIndex = 1, contentUri = "u1", displayName = "1.mp4",
            durationMs = 15_000L, width = 1920, height = 1080, rotationDegrees = 0,
            hasAudio = true, isHdr = false, detectedTimestampEpochMs = base + 300_000L,
            timestampSource = TimestampSource.QUICKTIME_TAG, manualTimestampEpochMs = null,
            isEndTimestamp = false, syncOffsetMs = 500L, trimStartMs = 1_000L, trimEndMs = 9_000L,
            volume = 1f, isMuted = false,
        )

        val lookup = SegmentTimelineLookup.fromClips(listOf(c1, c0)) // intentionally unsorted
        assertEquals(18_000_000L, lookup.totalDurationUs)

        val atZero = lookup.lookup(0L)!!
        assertEquals("c0", atZero.clipId)
        assertEquals(base + 2_000L, atZero.telemetryEpochMs)

        val insideC0 = lookup.lookup(5_000_000L)!!
        assertEquals("c0", insideC0.clipId)
        assertEquals(base + 7_000L, insideC0.telemetryEpochMs)

        val startC1 = lookup.lookup(10_000_000L)!!
        assertEquals("c1", startC1.clipId)
        assertEquals(base + 301_500L, startC1.telemetryEpochMs)

        val endC1 = lookup.lookup(17_500_000L)
        assertNotNull(endC1)
        assertEquals("c1", endC1!!.clipId)
        assertEquals(base + 309_000L, endC1.telemetryEpochMs)
    }
}
