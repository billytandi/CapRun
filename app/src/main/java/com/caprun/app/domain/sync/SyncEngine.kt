package com.caprun.app.domain.sync

import com.caprun.app.domain.model.ClipSyncStatus
import com.caprun.app.domain.model.TelemetryTrack
import com.caprun.app.domain.model.VideoClip
import java.util.TimeZone
import kotlin.math.abs

object SyncEngine {

    /**
     * Evaluates clip synchronization against the imported telemetry window.
     * Clips lacking both embedded and manual timestamp metadata are strictly blocked.
     */
    fun evaluateClip(clip: VideoClip, track: TelemetryTrack?): ClipSyncStatus {
        if (clip.sourceMissing) {
            return ClipSyncStatus.MissingSourceFile(clip.displayName)
        }
        val startEpochMs = clip.resolvedStartEpochMs
            ?: return ClipSyncStatus.MissingMetadata("No recording timestamp found. Enter metadata to continue.")
        if (track == null || track.points.isEmpty()) {
            return ClipSyncStatus.Synced(startEpochMs, 0f)
        }

        val clipEndEpochMs = startEpochMs + clip.durationMs
        val actStart = track.startEpochMs
        val actEnd = track.endEpochMs

        val overlapStart = maxOf(startEpochMs, actStart)
        val overlapEnd = minOf(clipEndEpochMs, actEnd)
        val overlapMs = (overlapEnd - overlapStart).coerceAtLeast(0L)

        return if (overlapMs > 0L) {
            val fraction = if (clip.durationMs > 0L) {
                (overlapMs.toFloat() / clip.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }
            ClipSyncStatus.Synced(startEpochMs, fraction)
        } else {
            val deltaMs = if (clipEndEpochMs < actStart) {
                clipEndEpochMs - actStart // Negative: clip is before activity
            } else {
                startEpochMs - actEnd // Positive: clip is after activity
            }
            ClipSyncStatus.OutsideActivityWindow(startEpochMs, deltaMs)
        }
    }

    fun hasBlockingIssues(clips: List<VideoClip>, track: TelemetryTrack?): Boolean {
        if (clips.isEmpty()) return true
        return clips.any { clip ->
            val status = evaluateClip(clip, track)
            status is ClipSyncStatus.MissingMetadata || status is ClipSyncStatus.MissingSourceFile
        }
    }

    fun blockingClipCount(clips: List<VideoClip>, track: TelemetryTrack?): Int {
        return clips.count { clip ->
            val status = evaluateClip(clip, track)
            status is ClipSyncStatus.MissingMetadata || status is ClipSyncStatus.MissingSourceFile
        }
    }

    /**
     * Suggests whole-hour timezone shifts when an action camera tags local time as UTC.
     */
    fun suggestTimezoneOffsetMs(clip: VideoClip, track: TelemetryTrack): Long? {
        val start = clip.resolvedStartEpochMs ?: return null
        val localOffsetMs = TimeZone.getDefault().getOffset(start).toLong()
        val candidates = listOf(-localOffsetMs, localOffsetMs)
        for (shift in candidates) {
            val shiftedStart = start + shift
            val shiftedEnd = shiftedStart + clip.durationMs
            if (maxOf(shiftedStart, track.startEpochMs) < minOf(shiftedEnd, track.endEpochMs)) {
                return shift
            }
        }
        return null
    }

    fun describeDelta(deltaMs: Long): String {
        val absSec = abs(deltaMs) / 1000L
        val direction = if (deltaMs < 0L) "before start" else "after finish"
        return when {
            absSec < 60L -> "${absSec}s $direction"
            absSec < 3600L -> "${absSec / 60L}m ${absSec % 60L}s $direction"
            else -> "${absSec / 3600L}h ${(absSec % 3600L) / 60L}m $direction"
        }
    }
}
