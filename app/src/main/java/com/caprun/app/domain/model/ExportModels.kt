package com.caprun.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ExportResolution(val label: String, val shortSidePx: Int?) {
    SOURCE("Source", null),
    HD_1080P("1080p", 1080),
    UHD_4K("4K", 2160),
}

@Serializable
enum class ExportFrameRate(val label: String, val fps: Int) {
    FPS_30("30 fps", 30),
    FPS_60("60 fps", 60),
}

@Serializable
enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264 (AVC)", "video/avc"),
    HEVC("HEVC (H.265)", "video/hevc"),
}

@Serializable
enum class ExportQuality(val label: String, val bitrateMultiplier: Float) {
    COMPACT("Compact", 0.65f),
    STANDARD("Standard", 1.0f),
    HIGH("High", 1.5f),
}

@Serializable
data class ExportSettings(
    val resolution: ExportResolution = ExportResolution.HD_1080P,
    val frameRate: ExportFrameRate = ExportFrameRate.FPS_30,
    val codec: ExportCodec = ExportCodec.H264,
    val quality: ExportQuality = ExportQuality.STANDARD,
)

sealed interface ExportState {
    data object Idle : ExportState

    data class Running(
        val projectId: String,
        val projectName: String,
        val progressPercent: Int,
        val stage: String,
        val startedAtMs: Long,
    ) : ExportState

    data class Completed(
        val projectId: String,
        val projectName: String,
        val outputUriString: String,
        val displayName: String,
        val fileSizeBytes: Long,
        val elapsedMs: Long,
        val width: Int,
        val height: Int,
    ) : ExportState

    data class Failed(
        val projectId: String,
        val message: String,
    ) : ExportState

    data class Cancelled(
        val projectId: String,
    ) : ExportState
}
