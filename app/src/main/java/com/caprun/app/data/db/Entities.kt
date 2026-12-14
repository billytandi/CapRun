package com.caprun.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val telemetryInternalPath: String,
    val telemetryFileName: String,
    val telemetryFormat: String,
    val aspectRatio: String,
    val framingMode: String,
    val maxHrBpm: Int,
    val customHrZonesJson: String?,
    val overlaysJson: String,
    val thumbnailPath: String?,
    val exportPresetJson: String,
)

@Entity(
    tableName = "video_clips",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("projectId")],
)
data class VideoClipEntity(
    @PrimaryKey val id: String,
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
    val timestampSource: String,
    val manualTimestampEpochMs: Long?,
    val isEndTimestamp: Boolean,
    val syncOffsetMs: Long,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val volume: Float,
    val isMuted: Boolean,
)

@Entity(tableName = "custom_templates")
data class CustomTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val aspectRatioHint: String,
    val createdAtMs: Long,
    val widgetsJson: String,
)
