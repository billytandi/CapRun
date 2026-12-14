package com.caprun.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CanvasAspectRatio(
    val label: String,
    val ratioWidth: Int?,
    val ratioHeight: Int?,
) {
    SOURCE("Source", null, null),
    RATIO_16_9("16:9", 16, 9),
    RATIO_9_16("9:16", 9, 16),
    RATIO_1_1("1:1", 1, 1),
    RATIO_4_5("4:5", 4, 5),
}

@Serializable
enum class FramingMode(val label: String) {
    FIT("Fit"),
    FILL("Fill / Crop"),
}

@Serializable
enum class TimestampSource(val label: String) {
    QUICKTIME_TAG("QuickTime Tag"),
    ANDROID_METADATA("Media Metadata"),
    MP4_MVHD("MP4 Header"),
    MANUAL("Manual Entry"),
    NONE("Missing"),
}

data class VideoMetadataInfo(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val frameRate: Float,
    val hasAudio: Boolean,
    val isHdr: Boolean,
    val detectedTimestampEpochMs: Long?,
    val timestampSource: TimestampSource,
    val suggestedEndTimestamp: Boolean,
) {
    val displayWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val displayHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height
}

data class VideoClip(
    val id: String,
    val projectId: String,
    val orderIndex: Int,
    val contentUri: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val hasAudio: Boolean,
    val isHdr: Boolean,
    val detectedTimestampEpochMs: Long?,
    val timestampSource: TimestampSource,
    val manualTimestampEpochMs: Long?,
    val isEndTimestamp: Boolean,
    val syncOffsetMs: Long,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val volume: Float,
    val isMuted: Boolean,
    val sourceMissing: Boolean = false,
) {
    val effectiveDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(0L)

    val effectiveWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val effectiveHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height

    val baseAnchorTimestampEpochMs: Long?
        get() = manualTimestampEpochMs ?: detectedTimestampEpochMs

    val resolvedStartEpochMs: Long?
        get() {
            val anchor = baseAnchorTimestampEpochMs ?: return null
            val recordingStart = if (isEndTimestamp) anchor - durationMs else anchor
            return recordingStart + syncOffsetMs
        }

    val resolvedTrimmedStartEpochMs: Long?
        get() = resolvedStartEpochMs?.plus(trimStartMs)
}

sealed interface ClipSyncStatus {
    data class Synced(
        val resolvedStartEpochMs: Long,
        val overlapFraction: Float,
    ) : ClipSyncStatus

    data class OutsideActivityWindow(
        val resolvedStartEpochMs: Long,
        val deltaFromActivityMs: Long,
    ) : ClipSyncStatus

    data class MissingMetadata(
        val reason: String,
    ) : ClipSyncStatus

    data class MissingSourceFile(
        val lastKnownName: String,
    ) : ClipSyncStatus
}

data class CapRunProject(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val telemetryInternalPath: String,
    val telemetryFileName: String,
    val telemetryFormat: TelemetryFormat,
    val aspectRatio: CanvasAspectRatio,
    val framingMode: FramingMode,
    val maxHrBpm: Int,
    val customHrZones: HrZoneThresholds?,
    val overlays: List<OverlayWidgetConfig>,
    val clips: List<VideoClip>,
    val thumbnailPath: String?,
    val exportPreset: ExportSettings,
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }
}
