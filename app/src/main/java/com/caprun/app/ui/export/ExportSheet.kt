package com.caprun.app.ui.export

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.caprun.app.domain.model.CapRunProject
import com.caprun.app.domain.model.ExportCodec
import com.caprun.app.domain.model.ExportFrameRate
import com.caprun.app.domain.model.ExportQuality
import com.caprun.app.domain.model.ExportResolution
import com.caprun.app.domain.model.ExportSettings
import com.caprun.app.domain.model.ExportState
import com.caprun.app.media.CodecCapabilities
import com.caprun.app.ui.components.formatByteSize
import com.caprun.app.ui.theme.CapRunColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportSheet(
    project: CapRunProject,
    blockingClipCount: Int,
    exportState: ExportState,
    onStartExport: (ExportSettings) -> Unit,
    onCancelExport: () -> Unit,
    onClearCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val codecReport = remember { CodecCapabilities.probe() }
    var settings by remember(project.exportPreset) { mutableStateOf(project.exportPreset) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        onStartExport(settings)
    }

    val (outW, outH) = remember(project.clips, project.aspectRatio, settings.resolution) {
        CodecCapabilities.computeOutputDimensions(
            firstClip = project.clips.firstOrNull(),
            aspectRatio = project.aspectRatio,
            resolution = settings.resolution,
        )
    }
    val estBitrate = remember(outW, outH, settings) {
        CodecCapabilities.estimateBitrateBps(outW, outH, settings)
    }
    val estBytes = remember(project.totalDurationMs, estBitrate) {
        CodecCapabilities.estimateFileSizeBytes(project.totalDurationMs, estBitrate)
    }
    val isSupported = codecReport.supports(settings.resolution, settings.codec, settings.frameRate)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CapRunColors.SurfaceCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Export HD Video", style = MaterialTheme.typography.titleLarge, color = CapRunColors.TextPrimary)
                Surface(shape = RoundedCornerShape(4.dp), color = CapRunColors.SuccessBg) {
                    Text(
                        text = "No watermark",
                        style = MaterialTheme.typography.labelSmall,
                        color = CapRunColors.Success,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            when (exportState) {
                is ExportState.Running -> {
                    Surface(shape = RoundedCornerShape(10.dp), color = CapRunColors.SurfaceElevated) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(exportState.stage, style = MaterialTheme.typography.titleMedium, color = CapRunColors.TextPrimary)
                            LinearProgressIndicator(
                                progress = { exportState.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = CapRunColors.Accent,
                                trackColor = CapRunColors.SurfaceHighest,
                            )
                            Text(
                                "You can switch apps while exporting. Progress stays in your notification shade.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CapRunColors.TextSecondary,
                            )
                            OutlinedButton(
                                onClick = onCancelExport,
                                border = BorderStroke(1.dp, CapRunColors.Error),
                            ) { Text("Cancel Export", color = CapRunColors.Error) }
                        }
                    }
                }

                is ExportState.Completed -> {
                    Surface(shape = RoundedCornerShape(10.dp), color = CapRunColors.SuccessBg) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = CapRunColors.Success)
                                Text("Saved to Movies/CapRun", style = MaterialTheme.typography.titleMedium, color = CapRunColors.TextPrimary)
                            }
                            Text(
                                "${exportState.displayName}  •  ${exportState.width}x${exportState.height}  •  ${formatByteSize(exportState.fileSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = CapRunColors.TextSecondary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(exportState.outputUriString), "video/mp4")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching { context.startActivity(intent) }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CapRunColors.Accent, contentColor = CapRunColors.OnAccent),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "video/mp4"
                                            putExtra(Intent.EXTRA_STREAM, Uri.parse(exportState.outputUriString))
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(share, "Share video")) }
                                    },
                                    border = BorderStroke(1.dp, CapRunColors.BorderControl),
                                ) {
                                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp), tint = CapRunColors.TextPrimary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share", color = CapRunColors.TextPrimary)
                                }
                            }
                            OutlinedButton(
                                onClick = onClearCompleted,
                                border = BorderStroke(1.dp, CapRunColors.BorderControl),
                            ) { Text("Export Again", color = CapRunColors.TextPrimary) }
                        }
                    }
                }

                else -> {
                    if (exportState is ExportState.Failed) {
                        Surface(shape = RoundedCornerShape(8.dp), color = CapRunColors.ErrorBg) {
                            Text(
                                text = exportState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = CapRunColors.Error,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Text("Resolution", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportResolution.entries.forEach { res ->
                            val supported = codecReport.supports(res, settings.codec, settings.frameRate)
                            FilterChip(
                                selected = settings.resolution == res,
                                enabled = supported,
                                onClick = { settings = settings.copy(resolution = res) },
                                label = { Text(res.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CapRunColors.Accent,
                                    selectedLabelColor = CapRunColors.OnAccent,
                                ),
                            )
                        }
                    }

                    Text("Frame Rate", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportFrameRate.entries.forEach { fps ->
                            val supported = codecReport.supports(settings.resolution, settings.codec, fps)
                            FilterChip(
                                selected = settings.frameRate == fps,
                                enabled = supported,
                                onClick = { settings = settings.copy(frameRate = fps) },
                                label = { Text(fps.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CapRunColors.Accent,
                                    selectedLabelColor = CapRunColors.OnAccent,
                                ),
                            )
                        }
                    }

                    Text("Codec", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportCodec.entries.forEach { codec ->
                            val supported = codecReport.supports(settings.resolution, codec, settings.frameRate)
                            FilterChip(
                                selected = settings.codec == codec,
                                enabled = supported,
                                onClick = { settings = settings.copy(codec = codec) },
                                label = { Text(codec.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CapRunColors.Accent,
                                    selectedLabelColor = CapRunColors.OnAccent,
                                ),
                            )
                        }
                    }

                    Text("Quality / Bitrate", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportQuality.entries.forEach { q ->
                            FilterChip(
                                selected = settings.quality == q,
                                onClick = { settings = settings.copy(quality = q) },
                                label = { Text(q.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CapRunColors.SurfaceHighest,
                                    selectedLabelColor = CapRunColors.Accent,
                                ),
                            )
                        }
                    }

                    Surface(shape = RoundedCornerShape(8.dp), color = CapRunColors.SurfaceElevated) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Output: %dx%d  •  %s  •  %.1f Mbps",
                                    outW,
                                    outH,
                                    settings.frameRate.label,
                                    estBitrate / 1_000_000f,
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = CapRunColors.TextPrimary,
                            )
                            Text(
                                text = "Estimated size: ~${formatByteSize(estBytes)}  •  HDR auto tone-mapped to SDR",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = CapRunColors.TextSecondary,
                            )
                        }
                    }

                    if (blockingClipCount > 0) {
                        Text(
                            text = "Export blocked: $blockingClipCount clip${if (blockingClipCount == 1) "" else "s"} missing timestamp metadata or source files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CapRunColors.Error,
                        )
                    } else if (!isSupported) {
                        Text(
                            text = "Selected resolution/codec/frame rate is not supported by this device's hardware encoder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CapRunColors.Error,
                        )
                    }

                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onStartExport(settings)
                            }
                        },
                        enabled = blockingClipCount == 0 && isSupported,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CapRunColors.Accent,
                            contentColor = CapRunColors.OnAccent,
                        ),
                    ) { Text("Start Export") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
