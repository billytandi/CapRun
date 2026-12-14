package com.caprun.app.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.GridGoldenratio
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caprun.app.CapRunApp
import com.caprun.app.domain.model.ExportState
import com.caprun.app.ui.components.ManualTimestampDialog
import com.caprun.app.ui.export.ExportSheet
import com.caprun.app.ui.theme.CapRunColors

@Composable
fun EditorScreen(
    app: CapRunApp,
    projectId: String,
    onBack: () -> Unit,
) {
    val vm: EditorViewModel = viewModel(
        key = "editor_$projectId",
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return EditorViewModel(app, projectId) as T
            }
        }
    )
    val state by vm.state.collectAsState()
    val templates by vm.templates.collectAsState()
    val exportState by app.exportManager.state.collectAsState()
    val snackbarHost = remember { SnackbarHostState() }

    var showAddWidget by remember { mutableStateOf(false) }
    var showWidgetInspector by remember { mutableStateOf(false) }
    var showTemplates by remember { mutableStateOf(false) }
    var showClipInspector by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var playToggleTrigger by remember { mutableIntStateOf(0) }
    var seekRequestMs by remember { mutableStateOf<Long?>(null) }

    val addClipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) vm.addVideoClips(uris)
    }

    val relinkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val relinkId = state.relinkingClipId
        if (uri != null && relinkId != null) {
            vm.relinkClip(relinkId, uri)
        }
    }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner ?: return@LaunchedEffect
        snackbarHost.showSnackbar(msg)
        vm.dismissBanner()
    }

    Scaffold(
        containerColor = CapRunColors.BgBase,
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .background(CapRunColors.SurfaceCard)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to projects", tint = CapRunColors.TextPrimary)
                }
                IconButton(onClick = vm::undo, enabled = state.canUndo) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (state.canUndo) CapRunColors.TextPrimary else CapRunColors.TextMuted,
                    )
                }
                IconButton(onClick = vm::redo, enabled = state.canRedo) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (state.canRedo) CapRunColors.TextPrimary else CapRunColors.TextMuted,
                    )
                }
                IconButton(onClick = vm::toggleSafeZoneGuide) {
                    Icon(
                        Icons.Rounded.GridGoldenratio,
                        contentDescription = "Toggle safe zone guide",
                        tint = if (state.showSafeZoneGuide) CapRunColors.Accent else CapRunColors.TextSecondary,
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { showExportSheet = true },
                    enabled = state.project != null && state.track != null,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CapRunColors.Accent,
                        contentColor = CapRunColors.OnAccent,
                    ),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    val label = if (exportState is ExportState.Running) {
                        "${(exportState as ExportState.Running).progressPercent}%"
                    } else {
                        "Export"
                    }
                    Text(label)
                }
            }
        },
        bottomBar = {
            if (state.project != null && state.track != null) {
                Surface(
                    color = CapRunColors.SurfaceCard,
                    border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        EditorDockButton(Icons.Rounded.AddCircleOutline, "Add HUD", true) { showAddWidget = true }
                        EditorDockButton(
                            Icons.Rounded.Tune,
                            "Edit",
                            state.selectedWidget != null,
                        ) {
                            if (state.selectedWidget != null) showWidgetInspector = true
                        }
                        EditorDockButton(Icons.Rounded.DashboardCustomize, "Templates", true) { showTemplates = true }
                        EditorDockButton(Icons.Rounded.VideoSettings, "Clip/Sync", state.selectedClip != null) {
                            if (state.selectedClip != null) showClipInspector = true
                        }
                    }
                }
            }
        },
    ) { padding ->
        when {
            state.isLoading -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = CapRunColors.Accent)
                        Text("Loading project & telemetry...", color = CapRunColors.TextSecondary)
                    }
                }
            }
            state.loadError != null -> {
                Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.loadError!!, color = CapRunColors.Error, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = vm::loadProject) { Text("Retry") }
                    }
                }
            }
            state.project != null && state.timeline != null -> {
                val project = state.project!!
                val timeline = state.timeline!!

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    if (state.blockingClipCount > 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = CapRunColors.ErrorBg,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${state.blockingClipCount} clip(s) missing metadata or source file. Export is blocked.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CapRunColors.Error,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "Fix",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CapRunColors.Accent,
                                    modifier = Modifier
                                        .clickable {
                                            val target = project.clips.firstOrNull { it.resolvedStartEpochMs == null || it.sourceMissing }
                                            if (target != null) {
                                                vm.selectClip(target.id)
                                                if (target.sourceMissing) {
                                                    vm.requestRelinkClip(target.id)
                                                    relinkPicker.launch(arrayOf("video/*"))
                                                } else {
                                                    vm.openMetadataDialog(target.id)
                                                }
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    EditorPreviewCanvas(
                        project = project,
                        timeline = timeline,
                        segmentLookup = state.segmentLookup,
                        hrZones = state.activeHrZones,
                        selectedWidgetId = state.selectedWidgetId,
                        showSafeZoneGuide = state.showSafeZoneGuide,
                        seekRequestMs = seekRequestMs,
                        playToggleTrigger = playToggleTrigger,
                        currentTimelineMs = state.currentTimelineMs,
                        onPlaybackTick = vm::updatePlaybackPosition,
                        onSeekConsumed = { seekRequestMs = null },
                        onSelectWidget = vm::selectWidget,
                        onGestureStart = vm::beginWidgetGesture,
                        onWidgetTransform = vm::updateWidgetLive,
                        onGestureEnd = vm::endWidgetGesture,
                        onEditSelected = { showWidgetInspector = true },
                        onLayerShift = { forward -> state.selectedWidgetId?.let { vm.shiftLayer(it, forward) } },
                        onDuplicateSelected = { state.selectedWidgetId?.let { vm.duplicateWidget(it) } },
                        onDeleteSelected = { state.selectedWidgetId?.let { vm.deleteWidget(it) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    EditorTimelineBar(
                        clips = project.clips,
                        selectedClipId = state.selectedClipId,
                        segmentLookup = state.segmentLookup,
                        currentTimelineMs = state.currentTimelineMs,
                        totalDurationMs = project.totalDurationMs,
                        isPlaying = state.isPlaying,
                        onTogglePlay = { playToggleTrigger++ },
                        onSeek = { targetMs -> seekRequestMs = targetMs },
                        onSelectClip = vm::selectClip,
                        onAddClip = { addClipPicker.launch(arrayOf("video/*")) },
                        onSplit = vm::splitClipAtPlayhead,
                        onDeleteSelected = { state.selectedClipId?.let(vm::deleteClip) },
                        onMoveSelected = { delta -> state.selectedClipId?.let { vm.moveClip(it, delta) } },
                        onEditSelectedClip = { if (state.selectedClip != null) showClipInspector = true },
                    )
                }

                if (showAddWidget && state.track != null) {
                    AddWidgetSheet(
                        track = state.track!!,
                        onAdd = vm::addWidget,
                        onDismiss = { showAddWidget = false },
                    )
                }

                val selectedWidget = state.selectedWidget
                if (showWidgetInspector && selectedWidget != null && state.track != null) {
                    WidgetInspectorSheet(
                        widget = selectedWidget,
                        track = state.track!!,
                        totalTimelineMs = project.totalDurationMs,
                        onUpdate = vm::updateWidgetCommitted,
                        onDuplicate = { vm.duplicateWidget(selectedWidget.id) },
                        onDelete = { vm.deleteWidget(selectedWidget.id) },
                        onDismiss = { showWidgetInspector = false },
                    )
                }

                if (showTemplates) {
                    TemplatesSheet(
                        templates = templates,
                        currentWidgetCount = project.overlays.size,
                        onApply = vm::applyTemplate,
                        onSaveCustom = vm::saveCurrentAsTemplate,
                        onDeleteCustom = vm::deleteCustomTemplate,
                        onDismiss = { showTemplates = false },
                    )
                }

                val selectedClip = state.selectedClip
                if (showClipInspector && selectedClip != null) {
                    ClipInspectorSheet(
                        clip = selectedClip,
                        track = state.track,
                        aspectRatio = project.aspectRatio,
                        framingMode = project.framingMode,
                        maxHrBpm = state.activeHrZones.maxHrBpm,
                        onUpdateTrim = { s, e -> vm.updateClipTrim(selectedClip.id, s, e) },
                        onUpdateAudio = { v, m -> vm.updateClipAudio(selectedClip.id, v, m) },
                        onUpdateSync = { o, end -> vm.updateClipSync(selectedClip.id, o, end) },
                        onOpenManualTimestamp = { vm.openMetadataDialog(selectedClip.id) },
                        onRelinkClip = {
                            vm.requestRelinkClip(selectedClip.id)
                            relinkPicker.launch(arrayOf("video/*"))
                        },
                        onUpdateCanvas = vm::updateCanvasSettings,
                        onUpdateMaxHr = vm::updateMaxHr,
                        onDismiss = { showClipInspector = false },
                    )
                }

                if (showExportSheet) {
                    ExportSheet(
                        project = project,
                        blockingClipCount = state.blockingClipCount,
                        exportState = exportState,
                        onStartExport = vm::saveExportPresetAndStart,
                        onCancelExport = { app.exportManager.cancelExport() },
                        onClearCompleted = { app.exportManager.clearTerminalState() },
                        onDismiss = { showExportSheet = false },
                    )
                }

                val metaClip = project.clips.firstOrNull { it.id == state.pendingMetadataClipId }
                if (metaClip != null) {
                    ManualTimestampDialog(
                        clip = metaClip,
                        track = state.track,
                        onApply = { epoch, isEnd -> vm.applyManualTimestamp(metaClip.id, epoch, isEnd) },
                        onRemoveClip = if (project.clips.size > 1) {
                            { vm.deleteClip(metaClip.id); vm.dismissMetadataDialog() }
                        } else {
                            null
                        },
                        onDismiss = vm::dismissMetadataDialog,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorDockButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val fg = if (enabled) CapRunColors.TextPrimary else CapRunColors.TextMuted
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}
