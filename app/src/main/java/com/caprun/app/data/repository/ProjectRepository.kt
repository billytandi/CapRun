package com.caprun.app.data.repository

import com.caprun.app.data.db.ProjectDao
import com.caprun.app.data.db.ProjectEntity
import com.caprun.app.data.db.ProjectWithClips
import com.caprun.app.data.db.VideoClipEntity
import com.caprun.app.data.storage.InternalFileStore
import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.CapRunProject
import com.caprun.app.domain.model.ExportSettings
import com.caprun.app.domain.model.FramingMode
import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TimestampSource
import com.caprun.app.domain.model.VideoClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val fileStore: InternalFileStore,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeProjects(): Flow<List<CapRunProject>> {
        return projectDao.observeAllProjectsWithClips().map { list ->
            list.map { it.toDomain(checkAvailability = false) }
        }
    }

    suspend fun getProject(projectId: String): CapRunProject? = withContext(Dispatchers.IO) {
        projectDao.getProjectWithClips(projectId)?.toDomain(checkAvailability = true)
    }

    suspend fun saveProject(project: CapRunProject) = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAtMs = System.currentTimeMillis())
        projectDao.saveProjectAndClips(
            project = updated.toEntity(),
            clips = updated.clips.mapIndexed { idx, clip -> clip.copy(orderIndex = idx).toEntity() },
        )
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        projectDao.deleteProject(projectId)
        fileStore.deleteProjectFiles(projectId)
    }

    private fun ProjectWithClips.toDomain(checkAvailability: Boolean): CapRunProject {
        val overlays = runCatching {
            json.decodeFromString<List<OverlayWidgetConfig>>(project.overlaysJson)
        }.getOrDefault(emptyList())
        val customZones = project.customHrZonesJson?.let { raw ->
            runCatching { json.decodeFromString<HrZoneThresholds>(raw) }.getOrNull()
        }
        val exportPreset = runCatching {
            json.decodeFromString<ExportSettings>(project.exportPresetJson)
        }.getOrDefault(ExportSettings())

        val domainClips = clips
            .sortedBy { it.orderIndex }
            .map { entity ->
                val missing = if (checkAvailability) !fileStore.isContentUriReadable(entity.contentUri) else false
                VideoClip(
                    id = entity.id,
                    projectId = entity.projectId,
                    orderIndex = entity.orderIndex,
                    contentUri = entity.contentUri,
                    displayName = entity.displayName,
                    durationMs = entity.durationMs,
                    width = entity.width,
                    height = entity.height,
                    rotationDegrees = entity.rotationDegrees,
                    hasAudio = entity.hasAudio,
                    isHdr = entity.isHdr,
                    detectedTimestampEpochMs = entity.detectedTimestampEpochMs,
                    timestampSource = runCatching { TimestampSource.valueOf(entity.timestampSource) }
                        .getOrDefault(TimestampSource.NONE),
                    manualTimestampEpochMs = entity.manualTimestampEpochMs,
                    isEndTimestamp = entity.isEndTimestamp,
                    syncOffsetMs = entity.syncOffsetMs,
                    trimStartMs = entity.trimStartMs,
                    trimEndMs = entity.trimEndMs,
                    volume = entity.volume,
                    isMuted = entity.isMuted,
                    sourceMissing = missing,
                )
            }

        return CapRunProject(
            id = project.id,
            name = project.name,
            createdAtMs = project.createdAtMs,
            updatedAtMs = project.updatedAtMs,
            telemetryInternalPath = project.telemetryInternalPath,
            telemetryFileName = project.telemetryFileName,
            telemetryFormat = runCatching { TelemetryFormat.valueOf(project.telemetryFormat) }
                .getOrDefault(TelemetryFormat.GPX),
            aspectRatio = runCatching { CanvasAspectRatio.valueOf(project.aspectRatio) }
                .getOrDefault(CanvasAspectRatio.SOURCE),
            framingMode = runCatching { FramingMode.valueOf(project.framingMode) }
                .getOrDefault(FramingMode.FIT),
            maxHrBpm = project.maxHrBpm,
            customHrZones = customZones,
            overlays = overlays,
            clips = domainClips,
            thumbnailPath = project.thumbnailPath,
            exportPreset = exportPreset,
        )
    }

    private fun CapRunProject.toEntity(): ProjectEntity {
        return ProjectEntity(
            id = id,
            name = name,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs,
            telemetryInternalPath = telemetryInternalPath,
            telemetryFileName = telemetryFileName,
            telemetryFormat = telemetryFormat.name,
            aspectRatio = aspectRatio.name,
            framingMode = framingMode.name,
            maxHrBpm = maxHrBpm,
            customHrZonesJson = customHrZones?.let { json.encodeToString(it) },
            overlaysJson = json.encodeToString(overlays),
            thumbnailPath = thumbnailPath,
            exportPresetJson = json.encodeToString(exportPreset),
        )
    }

    private fun VideoClip.toEntity(): VideoClipEntity {
        return VideoClipEntity(
            id = id,
            projectId = projectId,
            orderIndex = orderIndex,
            contentUri = contentUri,
            displayName = displayName,
            durationMs = durationMs,
            width = width,
            height = height,
            rotationDegrees = rotationDegrees,
            hasAudio = hasAudio,
            isHdr = isHdr,
            detectedTimestampEpochMs = detectedTimestampEpochMs,
            timestampSource = timestampSource.name,
            manualTimestampEpochMs = manualTimestampEpochMs,
            isEndTimestamp = isEndTimestamp,
            syncOffsetMs = syncOffsetMs,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            volume = volume,
            isMuted = isMuted,
        )
    }
}
