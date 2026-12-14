package com.caprun.app.ui.setup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caprun.app.CapRunApp
import com.caprun.app.domain.model.ClipSyncStatus
import com.caprun.app.domain.sync.SyncEngine
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.ui.components.ManualTimestampDialog
import com.caprun.app.ui.components.SyncStatusChip
import com.caprun.app.ui.components.formatDistanceKm
import com.caprun.app.ui.components.formatEpochDateTime
import com.caprun.app.ui.theme.CapRunColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectSetupScreen(
    app: CapRunApp,
    onBack: () -> Unit,
    onProjectReady: (String) -> Unit,
) {
    val vm: ProjectSetupViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ProjectSetupViewModel(app) as T
            }
        }
    )
    val state by vm.state.collectAsState()

    val telemetryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.importTelemetry(uri)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) vm.importVideoClips(uris)
    }

    Scaffold(
        containerColor = CapRunColors.BgBase,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = CapRunColors.TextPrimary,
                    )
                }
                Text(
                    text = "New Project",
                    style = MaterialTheme.typography.titleLarge,
                    color = CapRunColors.TextPrimary,
                )
            }
        },
        bottomBar = {
            Surface(
                color = CapRunColors.SurfaceCard,
                border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val helperText = when {
                        state.telemetryTrack == null -> "Import a GPX or FIT file to continue."
                        state.clips.isEmpty() -> "Add at least one running video clip."
                        state.blockingCount > 0 -> "${state.blockingCount} clip${if (state.blockingCount == 1) "" else "s"} missing timestamp metadata. Enter metadata or remove before processing."
                        state.saveError != null -> state.saveError
                        else -> "All ${state.clips.size} clip${if (state.clips.size == 1) "" else "s"} ready for editing."
                    }
                    Text(
                        text = helperText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.blockingCount > 0 || state.saveError != null) CapRunColors.Error else CapRunColors.TextSecondary,
                    )
                    Button(
                        onClick = { vm.createProjectAndOpen(onProjectReady) },
                        enabled = state.canOpenEditor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CapRunColors.Accent,
                            contentColor = CapRunColors.OnAccent,
                            disabledContainerColor = CapRunColors.SurfaceElevated,
                            disabledContentColor = CapRunColors.TextMuted,
                        ),
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = CapRunColors.OnAccent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Open Editor")
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            OutlinedTextField(
                value = state.projectName,
                onValueChange = vm::updateProjectName,
                label = { Text("Project name") },
                placeholder = { Text("Morning Tempo Run") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Telemetry Section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CapRunColors.SurfaceCard,
                border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. Telemetry File",
                                style = MaterialTheme.typography.titleMedium,
                                color = CapRunColors.TextPrimary,
                            )
                            Text(
                                text = "One GPX or FIT activity file",
                                style = MaterialTheme.typography.bodySmall,
                                color = CapRunColors.TextSecondary,
                            )
                        }
                        OutlinedButton(
                            onClick = { telemetryPicker.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, CapRunColors.BorderControl),
                        ) {
                            Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp), tint = CapRunColors.TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.telemetryTrack == null) "Select File" else "Replace",
                                color = CapRunColors.TextPrimary,
                            )
                        }
                    }

                    if (state.isParsingTelemetry) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CapRunColors.Accent)
                            Text("Parsing telemetry streams...", color = CapRunColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    state.telemetryError?.let { err ->
                        Text(err, color = CapRunColors.Error, style = MaterialTheme.typography.bodySmall)
                    }

                    state.telemetryTrack?.let { track ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = CapRunColors.SurfaceElevated,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${state.telemetryFileName}  •  ${track.format.name}  •  ${track.sportName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CapRunColors.TextPrimary,
                                )
                                Text(
                                    text = "${formatDistanceKm(track.totalDistanceMeters)}  •  ${UnitFormatter.formatDuration(track.durationMs)}  •  ${track.points.size} pts${if (track.hasGpsRoute) "  •  GPS Route" else ""}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = CapRunColors.TextSecondary,
                                )
                                Text(
                                    text = "Window: ${formatEpochDateTime(track.startEpochMs)} to ${formatEpochDateTime(track.endEpochMs)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = CapRunColors.TextMuted,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Detected metrics (${track.availableMetrics.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CapRunColors.TextSecondary,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    track.availableMetrics.forEach { metric ->
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = CapRunColors.SurfaceHighest,
                                        ) {
                                            Text(
                                                text = metric.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CapRunColors.TextPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                                if (com.caprun.app.domain.model.TelemetryMetric.HEART_RATE in track.availableMetrics) {
                                    Spacer(Modifier.height(4.dp))
                                    val zoneSrc = if (track.fileHrZones != null) {
                                        "HR Zones from FIT file (Max ${track.fileHrZones.maxHrBpm} bpm)"
                                    } else {
                                        "HR Zone Max HR (editable default): ${state.maxHrBpm} bpm"
                                    }
                                    Text(zoneSrc, style = MaterialTheme.typography.labelSmall, color = CapRunColors.TextSecondary)
                                    if (track.fileHrZones == null) {
                                        Slider(
                                            value = state.maxHrBpm.toFloat(),
                                            onValueChange = { vm.updateMaxHr(it.toInt()) },
                                            valueRange = 140f..220f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = CapRunColors.Accent,
                                                activeTrackColor = CapRunColors.Accent,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Video Clips Section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CapRunColors.SurfaceCard,
                border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "2. Video Clips",
                                style = MaterialTheme.typography.titleMedium,
                                color = CapRunColors.TextPrimary,
                            )
                            Text(
                                text = "Multi-clip import. Missing metadata requires manual entry.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CapRunColors.TextSecondary,
                            )
                        }
                        OutlinedButton(
                            onClick = { videoPicker.launch(arrayOf("video/*")) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, CapRunColors.BorderControl),
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(16.dp), tint = CapRunColors.TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Clips", color = CapRunColors.TextPrimary)
                        }
                    }

                    if (state.isImportingClips) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CapRunColors.Accent)
                            Text("Inspecting video metadata...", color = CapRunColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    state.clipImportError?.let { err ->
                        Text(err, color = CapRunColors.Error, style = MaterialTheme.typography.bodySmall)
                    }

                    if (state.clips.isEmpty() && !state.isImportingClips) {
                        Text(
                            text = "No video clips added yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CapRunColors.TextMuted,
                        )
                    }

                    state.clips.forEach { clip ->
                        val status = SyncEngine.evaluateClip(clip, state.telemetryTrack)
                        val tzShift = state.telemetryTrack?.let { tr ->
                            if (status is ClipSyncStatus.OutsideActivityWindow) {
                                SyncEngine.suggestTimezoneOffsetMs(clip, tr)
                            } else {
                                null
                            }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = CapRunColors.SurfaceElevated,
                            border = if (status is ClipSyncStatus.MissingMetadata) {
                                BorderStroke(1.dp, CapRunColors.Error)
                            } else {
                                null
                            },
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = clip.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = CapRunColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { vm.removeClip(clip.id) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove clip", tint = CapRunColors.TextSecondary)
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SyncStatusChip(status)
                                    Text(
                                        text = "${clip.effectiveWidth}x${clip.effectiveHeight}  •  ${UnitFormatter.formatDuration(clip.durationMs)}${if (clip.isHdr) "  •  HDR" else ""}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = CapRunColors.TextSecondary,
                                    )
                                }

                                val tsNote = clip.resolvedStartEpochMs?.let {
                                    val srcLabel = if (clip.manualTimestampEpochMs != null) "Manual" else clip.timestampSource.label
                                    "Start: ${formatEpochDateTime(it)} ($srcLabel)"
                                } ?: "No embedded timestamp found. Required before processing."
                                Text(
                                    text = tsNote,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (clip.resolvedStartEpochMs == null) CapRunColors.Error else CapRunColors.TextMuted,
                                )

                                if (status is ClipSyncStatus.OutsideActivityWindow) {
                                    Text(
                                        text = "Clip is ${SyncEngine.describeDelta(status.deltaFromActivityMs)}.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CapRunColors.Warning,
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { vm.openMetadataDialog(clip.id) }) {
                                        Text(
                                            text = if (status is ClipSyncStatus.MissingMetadata) "Enter Timestamp" else "Edit Timestamp",
                                            color = CapRunColors.Accent,
                                        )
                                    }
                                    if (tzShift != null) {
                                        val hours = tzShift / 3_600_000L
                                        val sign = if (hours >= 0) "+" else ""
                                        TextButton(onClick = { vm.applySuggestedTimezoneShift(clip.id, tzShift) }) {
                                            Text("Shift ${sign}${hours}h", color = CapRunColors.TextPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val dialogClip = state.clips.firstOrNull { it.id == state.activeMetadataClipId }
    if (dialogClip != null) {
        ManualTimestampDialog(
            clip = dialogClip,
            track = state.telemetryTrack,
            onApply = { epochMs, isEnd -> vm.applyManualTimestamp(dialogClip.id, epochMs, isEnd) },
            onRemoveClip = { vm.removeClip(dialogClip.id) },
            onDismiss = vm::dismissMetadataDialog,
        )
    }
}
