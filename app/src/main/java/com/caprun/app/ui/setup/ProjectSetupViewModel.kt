package com.caprun.app.ui.setup

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caprun.app.CapRunApp
import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.CapRunProject
import com.caprun.app.domain.model.ExportSettings
import com.caprun.app.domain.model.FramingMode
import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryTrack
import com.caprun.app.domain.model.VideoClip
import com.caprun.app.domain.sync.SyncEngine
import com.caprun.app.domain.sync.VideoMetadataExtractor
import com.caprun.app.domain.telemetry.FitParser
import com.caprun.app.domain.telemetry.GpxParser
import com.caprun.app.rendering.presets.BuiltInPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.util.UUID

data class ProjectSetupUiState(
    val projectId: String = UUID.randomUUID().toString(),
    val projectName: String = "",
    val isParsingTelemetry: Boolean = false,
    val telemetryError: String? = null,
    val telemetryInternalPath: String? = null,
    val telemetryFileName: String? = null,
    val telemetryTrack: TelemetryTrack? = null,
    val maxHrBpm: Int = 190,
    val isImportingClips: Boolean = false,
    val clipImportError: String? = null,
    val clips: List<VideoClip> = emptyList(),
    val activeMetadataClipId: String? = null,
    val isSaving: Boolean = false,
    val saveError: String? = null,
) {
    val blockingCount: Int
        get() = SyncEngine.blockingClipCount(clips, telemetryTrack)

    val canOpenEditor: Boolean
        get() = telemetryTrack != null && clips.isNotEmpty() && blockingCount == 0 && !isSaving
}

class ProjectSetupViewModel(private val app: CapRunApp) : ViewModel() {

    private val _state = MutableStateFlow(ProjectSetupUiState())
    val state: StateFlow<ProjectSetupUiState> = _state.asStateFlow()

    fun updateProjectName(name: String) {
        _state.update { it.copy(projectName = name) }
    }

    fun updateMaxHr(bpm: Int) {
        _state.update { it.copy(maxHrBpm = bpm.coerceIn(120, 230)) }
    }

    fun importTelemetry(uri: Uri) {
        val currentId = _state.value.projectId
        _state.update { it.copy(isParsingTelemetry = true, telemetryError = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = resolveName(uri) ?: "activity.gpx"
                    val format = if (name.endsWith(".fit", ignoreCase = true)) {
                        TelemetryFormat.FIT
                    } else {
                        TelemetryFormat.GPX
                    }
                    val (internalPath, savedName) = app.fileStore.copyTelemetryFile(currentId, uri, format)
                    val track = FileInputStream(internalPath).use { stream ->
                        if (format == TelemetryFormat.FIT) FitParser.parse(stream) else GpxParser.parse(stream)
                    }
                    Triple(internalPath, savedName, track)
                }
            }
            result.onSuccess { (path, fileName, track) ->
                _state.update { st ->
                    val suggestedName = st.projectName.ifBlank {
                        fileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim()
                    }
                    st.copy(
                        projectName = suggestedName,
                        isParsingTelemetry = false,
                        telemetryInternalPath = path,
                        telemetryFileName = fileName,
                        telemetryTrack = track,
                        maxHrBpm = track.fileHrZones?.maxHrBpm ?: track.detectedMaxHrBpm ?: 190,
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isParsingTelemetry = false,
                        telemetryError = err.message ?: "Could not parse the selected GPX or FIT file.",
                    )
                }
            }
        }
    }

    fun importVideoClips(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val projectId = _state.value.projectId
        _state.update { it.copy(isImportingClips = true, clipImportError = null) }
        viewModelScope.launch {
            val added = mutableListOf<VideoClip>()
            val failedNames = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val meta = VideoMetadataExtractor.extract(app, uri)
                    if (meta == null) {
                        failedNames.add(resolveName(uri) ?: "Unknown video")
                    } else {
                        added.add(
                            VideoClip(
                                id = UUID.randomUUID().toString(),
                                projectId = projectId,
                                orderIndex = 0,
                                contentUri = meta.uriString,
                                displayName = meta.displayName,
                                durationMs = meta.durationMs,
                                width = meta.width,
                                height = meta.height,
                                rotationDegrees = meta.rotationDegrees,
                                hasAudio = meta.hasAudio,
                                isHdr = meta.isHdr,
                                detectedTimestampEpochMs = meta.detectedTimestampEpochMs,
                                timestampSource = meta.timestampSource,
                                manualTimestampEpochMs = null,
                                isEndTimestamp = meta.suggestedEndTimestamp,
                                syncOffsetMs = 0L,
                                trimStartMs = 0L,
                                trimEndMs = meta.durationMs,
                                volume = 1f,
                                isMuted = false,
                            )
                        )
                    }
                }
            }

            _state.update { st ->
                val merged = (st.clips + added).mapIndexed { idx, clip -> clip.copy(orderIndex = idx) }
                val firstMissingId = added.firstOrNull { it.resolvedStartEpochMs == null }?.id
                st.copy(
                    isImportingClips = false,
                    clips = merged,
                    clipImportError = if (failedNames.isNotEmpty()) {
                        "Could not read video: ${failedNames.joinToString(", ")}"
                    } else {
                        null
                    },
                    activeMetadataClipId = st.activeMetadataClipId ?: firstMissingId,
                )
            }
        }
    }

    fun openMetadataDialog(clipId: String) {
        _state.update { it.copy(activeMetadataClipId = clipId) }
    }

    fun dismissMetadataDialog() {
        _state.update { it.copy(activeMetadataClipId = null) }
    }

    fun applyManualTimestamp(clipId: String, epochMs: Long, isEndTimestamp: Boolean) {
        _state.update { st ->
            val updated = st.clips.map { clip ->
                if (clip.id == clipId) {
                    clip.copy(
                        manualTimestampEpochMs = epochMs,
                        isEndTimestamp = isEndTimestamp,
                        syncOffsetMs = 0L,
                    )
                } else {
                    clip
                }
            }
            val nextMissing = updated.firstOrNull { it.resolvedStartEpochMs == null }?.id
            st.copy(clips = updated, activeMetadataClipId = nextMissing)
        }
    }

    fun applySuggestedTimezoneShift(clipId: String, shiftMs: Long) {
        _state.update { st ->
            val updated = st.clips.map { clip ->
                if (clip.id == clipId) clip.copy(syncOffsetMs = clip.syncOffsetMs + shiftMs) else clip
            }
            st.copy(clips = updated)
        }
    }

    fun removeClip(clipId: String) {
        _state.update { st ->
            val updated = st.clips.filterNot { it.id == clipId }
                .mapIndexed { idx, clip -> clip.copy(orderIndex = idx) }
            st.copy(
                clips = updated,
                activeMetadataClipId = if (st.activeMetadataClipId == clipId) null else st.activeMetadataClipId,
            )
        }
    }

    fun createProjectAndOpen(onCreated: (String) -> Unit) {
        val st = _state.value
        val track = st.telemetryTrack ?: return
        val internalPath = st.telemetryInternalPath ?: return
        val fileName = st.telemetryFileName ?: return
        if (!st.canOpenEditor) return

        _state.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val first = st.clips.first()
                    val isPortrait = first.effectiveHeight > first.effectiveWidth
                    val initialAspect = if (isPortrait) CanvasAspectRatio.RATIO_9_16 else CanvasAspectRatio.SOURCE
                    val initialPreset = if (isPortrait) {
                        BuiltInPresets.all.first { it.id == "preset_reel_vertical" }
                    } else {
                        BuiltInPresets.all.first()
                    }
                    val initialWidgets = BuiltInPresets.instantiateForTrack(
                        template = initialPreset,
                        availableMetrics = track.availableMetrics,
                        hasGpsRoute = track.hasGpsRoute,
                    )
                    val thumbPath = app.fileStore.saveProjectThumbnail(st.projectId, Uri.parse(first.contentUri))
                    val customZones = track.fileHrZones ?: HrZoneThresholds.fromMaxHr(st.maxHrBpm)
                    val project = CapRunProject(
                        id = st.projectId,
                        name = st.projectName.trim().ifEmpty { "Run Video" },
                        createdAtMs = System.currentTimeMillis(),
                        updatedAtMs = System.currentTimeMillis(),
                        telemetryInternalPath = internalPath,
                        telemetryFileName = fileName,
                        telemetryFormat = track.format,
                        aspectRatio = initialAspect,
                        framingMode = FramingMode.FILL,
                        maxHrBpm = st.maxHrBpm,
                        customHrZones = customZones,
                        overlays = initialWidgets,
                        clips = st.clips,
                        thumbnailPath = thumbPath,
                        exportPreset = ExportSettings(),
                    )
                    app.projectRepository.saveProject(project)
                    project.id
                }
            }
            result.onSuccess { id ->
                _state.update { it.copy(isSaving = false) }
                onCreated(id)
            }.onFailure { err ->
                _state.update {
                    it.copy(isSaving = false, saveError = err.message ?: "Failed saving project.")
                }
            }
        }
    }

    private fun resolveName(uri: Uri): String? {
        return runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
