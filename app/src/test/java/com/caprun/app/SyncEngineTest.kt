package com.caprun.app

import com.caprun.app.domain.model.ClipSyncStatus
import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryPoint
import com.caprun.app.domain.model.TelemetryTrack
import com.caprun.app.domain.model.TimestampSource
import com.caprun.app.domain.model.VideoClip
import com.caprun.app.domain.sync.SyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncEngineTest {

    private val startMs = 1_765_670_400_000L
    private val track = TelemetryTrack(
        format = TelemetryFormat.GPX,
        sportName = "Run",
        points = listOf(
            TelemetryPoint(startMs, 0),
            TelemetryPoint(startMs + 600_000L, 600_000L),
        ),
        laps = emptyList(),
        startEpochMs = startMs,
        endEpochMs = startMs + 600_000L,
        totalDistanceMeters = 2000.0,
        totalElevationGainMeters = 20.0,
        detectedMaxHrBpm = null,
        fileHrZones = null,
        availableMetrics = emptySet(),
        metricBounds = emptyMap(),
        hasGpsRoute = false,
    )

    private fun clip(
        detected: Long? = null,
        manual: Long? = null,
        isEnd: Boolean = false,
        offset: Long = 0L,
        durationMs: Long = 10_000L,
    ) = VideoClip(
        id = "c1",
        projectId = "p1",
        orderIndex = 0,
        contentUri = "content://test/1",
        displayName = "run.mp4",
        durationMs = durationMs,
        width = 1920,
        height = 1080,
        rotationDegrees = 0,
        hasAudio = true,
        isHdr = false,
        detectedTimestampEpochMs = detected,
        timestampSource = if (detected != null) TimestampSource.MP4_MVHD else TimestampSource.NONE,
        manualTimestampEpochMs = manual,
        isEndTimestamp = isEnd,
        syncOffsetMs = offset,
        trimStartMs = 0L,
        trimEndMs = durationMs,
        volume = 1f,
        isMuted = false,
    )

    @Test
    fun blocksClipWhenTimestampMetadataIsMissing() {
        val missing = clip(detected = null, manual = null)
        assertTrue(SyncEngine.evaluateClip(missing, track) is ClipSyncStatus.MissingMetadata)
        assertTrue(SyncEngine.hasBlockingIssues(listOf(missing), track))
    }

    @Test
    fun unblocksClipOnceUserEntersManualTimestamp() {
        val fixed = clip(detected = null, manual = startMs + 30_000L)
        val status = SyncEngine.evaluateClip(fixed, track)
        assertTrue(status is ClipSyncStatus.Synced)
        assertFalse(SyncEngine.hasBlockingIssues(listOf(fixed), track))
    }

    @Test
    fun detectsOutsideActivityWindow() {
        val late = clip(detected = startMs + 900_000L)
        val status = SyncEngine.evaluateClip(late, track)
        assertTrue(status is ClipSyncStatus.OutsideActivityWindow)
        assertEquals(300_000L, (status as ClipSyncStatus.OutsideActivityWindow).deltaFromActivityMs)
    }

    @Test
    fun adjustsRecordingStartWhenEndTimestampFlagIsSet() {
        val c = clip(detected = startMs + 40_000L, isEnd = true, durationMs = 10_000L)
        assertEquals(startMs + 30_000L, c.resolvedStartEpochMs)
    }
}
