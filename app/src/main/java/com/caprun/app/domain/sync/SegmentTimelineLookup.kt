package com.caprun.app.domain.sync

import com.caprun.app.domain.model.VideoClip

data class TimelineSegment(
    val clipId: String,
    val clipIndex: Int,
    val timelineStartUs: Long,
    val timelineEndUs: Long,
    val telemetryTrimmedStartEpochMs: Long,
    val sourceTrimStartMs: Long,
) {
    val durationUs: Long
        get() = (timelineEndUs - timelineStartUs).coerceAtLeast(0L)
}

data class ResolvedFrameTime(
    val clipId: String,
    val clipIndex: Int,
    val telemetryEpochMs: Long,
    val videoTimelineMs: Long,
    val offsetWithinClipMs: Long,
)

class SegmentTimelineLookup private constructor(
    val segments: List<TimelineSegment>,
    val totalDurationUs: Long,
) {
    private val starts = LongArray(segments.size) { segments[it].timelineStartUs }

    fun lookup(outputPresentationTimeUs: Long): ResolvedFrameTime? {
        if (segments.isEmpty()) return null
        val clampedUs = outputPresentationTimeUs.coerceIn(0L, totalDurationUs.coerceAtLeast(0L))
        var idx = starts.binarySearch(clampedUs)
        if (idx < 0) {
            idx = (-idx - 2).coerceIn(0, segments.lastIndex)
        }
        val seg = segments[idx]
        val offsetUs = (clampedUs - seg.timelineStartUs).coerceIn(0L, seg.durationUs)
        val offsetMs = offsetUs / 1000L
        return ResolvedFrameTime(
            clipId = seg.clipId,
            clipIndex = seg.clipIndex,
            telemetryEpochMs = seg.telemetryTrimmedStartEpochMs + offsetMs,
            videoTimelineMs = clampedUs / 1000L,
            offsetWithinClipMs = offsetMs,
        )
    }

    fun timelineStartMsForClip(clipIndex: Int): Long {
        return segments.getOrNull(clipIndex)?.timelineStartUs?.div(1000L) ?: 0L
    }

    companion object {
        fun fromClips(clips: List<VideoClip>): SegmentTimelineLookup {
            val ordered = clips.sortedBy { it.orderIndex }
            val segments = ArrayList<TimelineSegment>(ordered.size)
            var cursorUs = 0L

            ordered.forEachIndexed { idx, clip ->
                val durUs = clip.effectiveDurationMs * 1000L
                val telStart = clip.resolvedTrimmedStartEpochMs ?: return@forEachIndexed
                if (durUs > 0L) {
                    segments.add(
                        TimelineSegment(
                            clipId = clip.id,
                            clipIndex = idx,
                            timelineStartUs = cursorUs,
                            timelineEndUs = cursorUs + durUs,
                            telemetryTrimmedStartEpochMs = telStart,
                            sourceTrimStartMs = clip.trimStartMs,
                        )
                    )
                    cursorUs += durUs
                }
            }

            return SegmentTimelineLookup(segments, cursorUs)
        }
    }
}
