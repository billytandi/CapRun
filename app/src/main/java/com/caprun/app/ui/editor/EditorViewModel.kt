package com.caprun.app.ui.editor

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caprun.app.CapRunApp
import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.CapRunProject
import com.caprun.app.domain.model.ExportSettings
import com.caprun.app.domain.model.FramingMode
import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.HudTemplate
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetryTrack
import com.caprun.app.domain.model.VideoClip
import com.caprun.app.domain.model.WidgetShape
import com.caprun.app.domain.model.WidgetStyle
import com.caprun.app.domain.sync.SegmentTimelineLookup
import com.caprun.app.domain.sync.SyncEngine
import com.caprun.app.domain.sync.VideoMetadataExtractor
import com.caprun.app.domain.telemetry.FitParser
import com.caprun.app.domain.telemetry.GpxParser
import com.caprun.app.domain.telemetry.TelemetryTimeline
import com.caprun.app.rendering.presets.BuiltInPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.util.UUID

data class EditorUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val project: CapRunProject? = null,
    val track: TelemetryTrack? = null,
    val timeline: TelemetryTimeline? = null,
    val segmentLookup: SegmentTimelineLookup = SegmentTimelineLookup.fromClips(emptyList()),
    val selectedWidgetId: String? = null,
    val selectedClipId: String? = null,
    val currentTimelineMs: Long = 0L,
    val isPlaying: Boolean = false,
    val showSafeZoneGuide: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusBanner: String? = null,
    val pendingMetadataClipId: String? = null,
    val relinkingClipId: String? = null,
) {
    val activeHrZones: HrZoneThresholds
        get() = project?.customHrZones
            ?: track?.fileHrZones
            ?: HrZoneThresholds.fromMaxHr(project?.maxHrBpm ?: 190)

    val blockingClipCount: Int
        get() = project?.let { SyncEngine.blockingClipCount(it.clips, track) } ?: 0

    val selectedWidget: OverlayWidgetConfig?
        get() = project?.overlays?.firstOrNull { it.id == selectedWidgetId }

    val selectedClip: VideoClip?
        get() = project?.clips?.firstOrNull { it.id == selectedClipId }
}

class EditorViewModel(
    private val app: CapRunApp,
    private val projectId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    val templates: StateFlow<List<HudTemplate>> = app.templateRepository.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuiltInPresets.all)

    private val undoStack = ArrayDeque<List<OverlayWidgetConfig>>()
    private val redoStack = ArrayDeque<List<OverlayWidgetConfig>>()
    private var saveJob: Job? = null
    private var dragBeforeSnapshot: List<OverlayWidgetConfig>? = null

    init {
        loadProject()
    }

    fun loadProject() {
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val project = app.projectRepository.getProject(projectId)
                        ?: error("Project not found.")
                    val track = FileInputStream(project.telemetryInternalPath).use { stream ->
                        if (project.telemetryFormat == TelemetryFormat.FIT) {
                            FitParser.parse(stream)
                        } else {
                            GpxParser.parse(stream)
                        }
                    }
                    project to track
                }
            }
            result.onSuccess { (project, track) ->
                val ordered = project.clips.sortedBy { it.orderIndex }
                val fixed = project.copy(clips = ordered)
                val lookup = SegmentTimelineLookup.fromClips(ordered)
                val firstMissing = ordered.firstOrNull { it.resolvedStartEpochMs == null }?.id
                _state.value = EditorUiState(
                    isLoading = false,
                    project = fixed,
                    track = track,
                    timeline = TelemetryTimeline(track),
                    segmentLookup = lookup,
                    selectedClipId = ordered.firstOrNull()?.id,
                    pendingMetadataClipId = firstMissing,
                )
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        loadError = err.message ?: "Could not load project.",
                    )
                }
            }
        }
    }

    fun updatePlaybackPosition(timelineMs: Long, isPlaying: Boolean) {
        _state.update { it.copy(currentTimelineMs = timelineMs.coerceAtLeast(0L), isPlaying = isPlaying) }
    }

    fun toggleSafeZoneGuide() {
        _state.update { it.copy(showSafeZoneGuide = !it.showSafeZoneGuide) }
    }

    fun dismissBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    fun selectWidget(widgetId: String?) {
        _state.update { it.copy(selectedWidgetId = widgetId) }
    }

    fun selectClip(clipId: String?) {
        _state.update { it.copy(selectedClipId = clipId) }
    }

    fun addWidget(shape: WidgetShape, metric: TelemetryMetric?, customText: String? = null) {
        val st = _state.value
        val project = st.project ?: return
        val track = st.track ?: return

        val resolvedMetric = when {
            shape == WidgetShape.TEXT_LABEL || shape == WidgetShape.ROUTE_MAP -> null
            metric != null && metric in track.availableMetrics -> metric
            else -> track.availableMetrics.firstOrNull { m ->
                when (shape) {
                    WidgetShape.SPARKLINE -> m.supportsSparkline
                    WidgetShape.RADIAL_ARC, WidgetShape.SEMI_GAUGE -> m.supportsGauge
                    else -> true
                }
            }
        }

        if (shape.requiresMetric && resolvedMetric == null) {
            _state.update { it.copy(statusBanner = "No compatible metric detected in this GPX/FIT file.") }
            return
        }
        if (shape == WidgetShape.ROUTE_MAP && !track.hasGpsRoute) {
            _state.update { it.copy(statusBanner = "No GPS route coordinates found in this telemetry file.") }
            return
        }

        val maxZ = project.overlays.maxOfOrNull { it.zIndex } ?: -1
        val widthRatio = when (shape) {
            WidgetShape.RADIAL_ARC -> 0.28f
            WidgetShape.SEMI_GAUGE -> 0.34f
            WidgetShape.ROUTE_MAP -> 0.26f
            WidgetShape.SPARKLINE -> 0.44f
            WidgetShape.HORIZONTAL_BAR -> 0.40f
            WidgetShape.TEXT_LABEL -> 0.38f
            WidgetShape.SPLIT_BADGE -> 0.28f
            WidgetShape.STAT_CARD -> 0.28f
        }
        val offset = ((project.overlays.size % 5) - 2) * 0.04f
        val newWidget = OverlayWidgetConfig(
            id = UUID.randomUUID().toString(),
            shape = shape,
            metric = resolvedMetric,
            customText = customText ?: if (shape == WidgetShape.TEXT_LABEL) "MY RUN" else null,
            centerX = (0.5f + offset).coerceIn(0.2f, 0.8f),
            centerY = (0.45f + offset).coerceIn(0.2f, 0.8f),
            widthRatio = widthRatio,
            zIndex = maxZ + 1,
            style = WidgetStyle(
                decimals = resolvedMetric?.defaultDecimals ?: 0,
                backgroundOpacity = when (shape) {
                    WidgetShape.ROUTE_MAP, WidgetShape.SPARKLINE -> 0.35f
                    WidgetShape.SPLIT_BADGE -> 0.65f
                    else -> 0.0f
                },
                hrZoneColorsEnabled = resolvedMetric == TelemetryMetric.HEART_RATE || resolvedMetric == TelemetryMetric.HR_ZONE,
            ),
        )
        commitOverlays(project.overlays + newWidget, selectId = newWidget.id)
    }

    fun beginWidgetGesture() {
        dragBeforeSnapshot = _state.value.project?.overlays
    }

    fun updateWidgetLive(widget: OverlayWidgetConfig) {
        val project = _state.value.project ?: return
        val next = project.overlays.map { if (it.id == widget.id) widget else it }
        _state.update { it.copy(project = project.copy(overlays = next)) }
    }

    fun endWidgetGesture() {
        val before = dragBeforeSnapshot
        val after = _state.value.project?.overlays
        dragBeforeSnapshot = null
        if (before != null && after != null && before != after) {
            pushUndo(before)
            scheduleSave()
        }
    }

    fun updateWidgetCommitted(widget: OverlayWidgetConfig) {
        val project = _state.value.project ?: return
        val next = project.overlays.map { if (it.id == widget.id) widget else it }
        commitOverlays(next, selectId = widget.id)
    }

    fun duplicateWidget(widgetId: String) {
        val project = _state.value.project ?: return
        val src = project.overlays.firstOrNull { it.id == widgetId } ?: return
        val maxZ = project.overlays.maxOfOrNull { it.zIndex } ?: 0
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            centerX = (src.centerX + 0.05f).coerceIn(0.1f, 0.9f),
            centerY = (src.centerY + 0.05f).coerceIn(0.1f, 0.9f),
            zIndex = maxZ + 1,
        )
        commitOverlays(project.overlays + copy, selectId = copy.id)
    }

    fun deleteWidget(widgetId: String) {
        val project = _state.value.project ?: return
        val next = project.overlays.filterNot { it.id == widgetId }
        commitOverlays(next, selectId = null)
    }

    fun shiftLayer(widgetId: String, forward: Boolean) {
        val project = _state.value.project ?: return
        val sorted = project.overlays.sortedBy { it.zIndex }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == widgetId }
        if (idx < 0) return
        val swapIdx = if (forward) (idx + 1).coerceAtMost(sorted.lastIndex) else (idx - 1).coerceAtLeast(0)
        if (swapIdx == idx) return
        val item = sorted.removeAt(idx)
        sorted.add(swapIdx, item)
        val normalized = sorted.mapIndexed { i, w -> w.copy(zIndex = i) }
        commitOverlays(normalized, selectId = widgetId)
    }

    fun undo() {
        val project = _state.value.project ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(project.overlays)
        _state.update {
            it.copy(
                project = project.copy(overlays = prev),
                selectedWidgetId = it.selectedWidgetId?.takeIf { id -> prev.any { w -> w.id == id } },
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        scheduleSave()
    }

    fun redo() {
        val project = _state.value.project ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(project.overlays)
        _state.update {
            it.copy(
                project = project.copy(overlays = next),
                selectedWidgetId = it.selectedWidgetId?.takeIf { id -> next.any { w -> w.id == id } },
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        scheduleSave()
    }

    fun applyTemplate(template: HudTemplate) {
        val project = _state.value.project ?: return
        val track = _state.value.track ?: return
        val instantiated = BuiltInPresets.instantiateForTrack(
            template = template,
            availableMetrics = track.availableMetrics,
            hasGpsRoute = track.hasGpsRoute,
        )
        if (instantiated.isEmpty()) {
            _state.update { it.copy(statusBanner = "Template metrics are not present in this activity file.") }
            return
        }
        val skipped = template.widgets.size - instantiated.size
        val note = if (skipped > 0) "Applied \"${template.name}\" ($skipped unavailable metric widget${if (skipped == 1) "" else "s"} skipped)." else "Applied \"${template.name}\"."
        commitOverlays(instantiated, selectId = null, banner = note)
    }

    fun saveCurrentAsTemplate(name: String, description: String) {
        val project = _state.value.project ?: return
        if (project.overlays.isEmpty()) {
            _state.update { it.copy(statusBanner = "Add at least one widget before saving a template.") }
            return
        }
        viewModelScope.launch {
            app.templateRepository.saveCustomTemplate(
                name = name,
                description = description,
                aspectRatioHint = project.aspectRatio,
                widgets = project.overlays,
            )
            _state.update { it.copy(statusBanner = "Saved template \"$name\".") }
        }
    }

    fun deleteCustomTemplate(templateId: String) {
        viewModelScope.launch {
            app.templateRepository.deleteCustomTemplate(templateId)
            _state.update { it.copy(statusBanner = "Deleted custom template.") }
        }
    }

    fun updateCanvasSettings(aspectRatio: CanvasAspectRatio, framingMode: FramingMode) {
        val project = _state.value.project ?: return
        _state.update {
            it.copy(project = project.copy(aspectRatio = aspectRatio, framingMode = framingMode))
        }
        scheduleSave()
    }

    fun updateMaxHr(maxHrBpm: Int, useFileZones: Boolean = false) {
        val project = _state.value.project ?: return
        val track = _state.value.track
        val zones = if (useFileZones && track?.fileHrZones != null) {
            track.fileHrZones
        } else {
            HrZoneThresholds.fromMaxHr(maxHrBpm, fromFile = false)
        }
        _state.update {
            it.copy(project = project.copy(maxHrBpm = zones.maxHrBpm, customHrZones = zones))
        }
        scheduleSave()
    }

    fun addVideoClips(uris: List<Uri>) {
        val project = _state.value.project ?: return
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                val list = mutableListOf<VideoClip>()
                for (uri in uris) {
                    runCatching {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val meta = VideoMetadataExtractor.extract(app, uri) ?: continue
                    list.add(
                        VideoClip(
                            id = UUID.randomUUID().toString(),
                            projectId = project.id,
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
                list
            }
            if (added.isEmpty()) {
                _state.update { it.copy(statusBanner = "Could not read selected video file(s).") }
                return@launch
            }
            val nextClips = (project.clips + added).mapIndexed { i, c -> c.copy(orderIndex = i) }
            val firstMissing = added.firstOrNull { it.resolvedStartEpochMs == null }?.id
            updateClips(nextClips, pendingMetaId = firstMissing)
        }
    }

    fun relinkClip(clipId: String, uri: Uri) {
        val project = _state.value.project ?: return
        viewModelScope.launch {
            val meta = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                VideoMetadataExtractor.extract(app, uri)
            } ?: run {
                _state.update { it.copy(statusBanner = "Could not read replacement video.") }
                return@launch
            }
            val next = project.clips.map { clip ->
                if (clip.id == clipId) {
                    clip.copy(
                        contentUri = meta.uriString,
                        displayName = meta.displayName,
                        durationMs = meta.durationMs,
                        width = meta.width,
                        height = meta.height,
                        rotationDegrees = meta.rotationDegrees,
                        hasAudio = meta.hasAudio,
                        isHdr = meta.isHdr,
                        trimStartMs = clip.trimStartMs.coerceIn(0L, (meta.durationMs - 200L).coerceAtLeast(0L)),
                        trimEndMs = clip.trimEndMs.coerceIn(200L.coerceAtMost(meta.durationMs), meta.durationMs),
                        sourceMissing = false,
                    )
                } else {
                    clip
                }
            }
            _state.update { it.copy(relinkingClipId = null) }
            updateClips(next)
        }
    }

    fun requestRelinkClip(clipId: String) {
        _state.update { it.copy(relinkingClipId = clipId) }
    }

    fun splitClipAtPlayhead() {
        val st = _state.value
        val project = st.project ?: return
        val resolved = st.segmentLookup.lookup(st.currentTimelineMs * 1000L) ?: return
        val clipIdx = project.clips.indexOfFirst { it.id == resolved.clipId }
        if (clipIdx < 0) return
        val clip = project.clips[clipIdx]
        val splitPointMs = clip.trimStartMs + resolved.offsetWithinClipMs
        if (splitPointMs - clip.trimStartMs < 400L || clip.trimEndMs - splitPointMs < 400L) {
            _state.update { it.copy(statusBanner = "Move playhead at least 0.4s inside the clip to split.") }
            return
        }
        val firstHalf = clip.copy(trimEndMs = splitPointMs)
        val secondHalf = clip.copy(
            id = UUID.randomUUID().toString(),
            trimStartMs = splitPointMs,
        )
        val mutable = project.clips.toMutableList()
        mutable[clipIdx] = firstHalf
        mutable.add(clipIdx + 1, secondHalf)
        val reindexed = mutable.mapIndexed { i, c -> c.copy(orderIndex = i) }
        updateClips(reindexed, selectedClipId = secondHalf.id, banner = "Clip split at playhead.")
    }

    fun deleteClip(clipId: String) {
        val project = _state.value.project ?: return
        if (project.clips.size <= 1) {
            _state.update { it.copy(statusBanner = "A project needs at least one video clip.") }
            return
        }
        val next = project.clips.filterNot { it.id == clipId }
            .mapIndexed { i, c -> c.copy(orderIndex = i) }
        updateClips(next, selectedClipId = next.firstOrNull()?.id)
    }

    fun moveClip(clipId: String, delta: Int) {
        val project = _state.value.project ?: return
        val list = project.clips.sortedBy { it.orderIndex }.toMutableList()
        val idx = list.indexOfFirst { it.id == clipId }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return
        val item = list.removeAt(idx)
        list.add(target, item)
        val reindexed = list.mapIndexed { i, c -> c.copy(orderIndex = i) }
        updateClips(reindexed, selectedClipId = clipId)
    }

    fun updateClipTrim(clipId: String, trimStartMs: Long, trimEndMs: Long) {
        val project = _state.value.project ?: return
        val next = project.clips.map { clip ->
            if (clip.id == clipId) {
                val safeStart = trimStartMs.coerceIn(0L, (clip.durationMs - 300L).coerceAtLeast(0L))
                val safeEnd = trimEndMs.coerceIn((safeStart + 300L).coerceAtMost(clip.durationMs), clip.durationMs)
                clip.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
            } else {
                clip
            }
        }
        updateClips(next)
    }

    fun updateClipAudio(clipId: String, volume: Float, isMuted: Boolean) {
        val project = _state.value.project ?: return
        val next = project.clips.map { clip ->
            if (clip.id == clipId) clip.copy(volume = volume.coerceIn(0f, 2f), isMuted = isMuted) else clip
        }
        updateClips(next)
    }

    fun updateClipSync(clipId: String, syncOffsetMs: Long, isEndTimestamp: Boolean) {
        val project = _state.value.project ?: return
        val next = project.clips.map { clip ->
            if (clip.id == clipId) clip.copy(syncOffsetMs = syncOffsetMs, isEndTimestamp = isEndTimestamp) else clip
        }
        updateClips(next)
    }

    fun openMetadataDialog(clipId: String) {
        _state.update { it.copy(pendingMetadataClipId = clipId) }
    }

    fun dismissMetadataDialog() {
        _state.update { it.copy(pendingMetadataClipId = null) }
    }

    fun applyManualTimestamp(clipId: String, epochMs: Long, isEndTimestamp: Boolean) {
        val project = _state.value.project ?: return
        val next = project.clips.map { clip ->
            if (clip.id == clipId) {
                clip.copy(manualTimestampEpochMs = epochMs, isEndTimestamp = isEndTimestamp, syncOffsetMs = 0L)
            } else {
                clip
            }
        }
        val nextMissing = next.firstOrNull { it.resolvedStartEpochMs == null }?.id
        updateClips(next, pendingMetaId = nextMissing)
    }

    fun saveExportPresetAndStart(settings: ExportSettings) {
        val project = _state.value.project ?: return
        val track = _state.value.track ?: return
        val updated = project.copy(exportPreset = settings)
        _state.update { it.copy(project = updated) }
        viewModelScope.launch { app.projectRepository.saveProject(updated) }
        app.exportManager.startExport(updated, track, settings)
    }

    private fun updateClips(
        nextClips: List<VideoClip>,
        selectedClipId: String? = _state.value.selectedClipId,
        pendingMetaId: String? = _state.value.pendingMetadataClipId,
        banner: String? = null,
    ) {
        val project = _state.value.project ?: return
        val lookup = SegmentTimelineLookup.fromClips(nextClips)
        _state.update {
            it.copy(
                project = project.copy(clips = nextClips),
                segmentLookup = lookup,
                selectedClipId = selectedClipId,
                pendingMetadataClipId = pendingMetaId,
                statusBanner = banner ?: it.statusBanner,
            )
        }
        scheduleSave()
    }

    private fun commitOverlays(
        next: List<OverlayWidgetConfig>,
        selectId: String?,
        banner: String? = null,
    ) {
        val project = _state.value.project ?: return
        pushUndo(project.overlays)
        _state.update {
            it.copy(
                project = project.copy(overlays = next),
                selectedWidgetId = selectId,
                statusBanner = banner ?: it.statusBanner,
            )
        }
        scheduleSave()
    }

    private fun pushUndo(snapshot: List<OverlayWidgetConfig>) {
        undoStack.addLast(snapshot)
        while (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
        _state.update {
            it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false)
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(350L)
            val project = _state.value.project ?: return@launch
            app.projectRepository.saveProject(project)
        }
    }

    override fun onCleared() {
        saveJob?.cancel()
        val project = _state.value.project
        if (project != null) {
            kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                runCatching { app.projectRepository.saveProject(project) }
            }
        }
        super.onCleared()
    }
}
