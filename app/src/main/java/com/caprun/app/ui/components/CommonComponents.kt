package com.caprun.app.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.caprun.app.domain.model.ClipSyncStatus
import com.caprun.app.domain.model.TelemetryTrack
import com.caprun.app.domain.model.VideoClip
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.ui.theme.CapRunColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CapRunWordmark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "CapRun",
            style = MaterialTheme.typography.headlineMedium,
            color = CapRunColors.TextPrimary,
        )
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(CapRunColors.Accent),
        )
    }
}

@Composable
fun SyncStatusChip(
    status: ClipSyncStatus,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, icon, label) = when (status) {
        is ClipSyncStatus.Synced -> Quad(
            CapRunColors.SuccessBg,
            CapRunColors.Success,
            Icons.Rounded.CheckCircle,
            "Synced",
        )
        is ClipSyncStatus.OutsideActivityWindow -> Quad(
            CapRunColors.WarningBg,
            CapRunColors.Warning,
            Icons.Rounded.WarningAmber,
            "Outside window",
        )
        is ClipSyncStatus.MissingMetadata -> Quad(
            CapRunColors.ErrorBg,
            CapRunColors.Error,
            Icons.Rounded.ErrorOutline,
            "Metadata needed",
        )
        is ClipSyncStatus.MissingSourceFile -> Quad(
            CapRunColors.ErrorBg,
            CapRunColors.Error,
            Icons.Rounded.ErrorOutline,
            "File missing",
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

fun formatEpochDateTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
    return Instant.ofEpochMilli(epochMs).atZone(zoneId).format(formatter)
}

fun formatDistanceKm(meters: Double): String {
    return String.format(Locale.US, "%.2f km", meters / 1000.0)
}

@Composable
fun formatByteSize(bytes: Long): String {
    return Formatter.formatShortFileSize(LocalContext.current, bytes)
}

@Composable
fun ManualTimestampDialog(
    clip: VideoClip,
    track: TelemetryTrack?,
    onApply: (epochMs: Long, isEndTimestamp: Boolean) -> Unit,
    onRemoveClip: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val dateFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US) }

    val initialEpoch = clip.manualTimestampEpochMs
        ?: clip.detectedTimestampEpochMs
        ?: track?.startEpochMs
        ?: System.currentTimeMillis()
    val initialDt = remember(clip.id, initialEpoch) {
        Instant.ofEpochMilli(initialEpoch).atZone(zone).toLocalDateTime()
    }

    var dateText by remember(clip.id) { mutableStateOf(initialDt.format(dateFmt)) }
    var timeText by remember(clip.id) { mutableStateOf(initialDt.format(timeFmt)) }
    var isEndTime by remember(clip.id) { mutableStateOf(clip.isEndTimestamp) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var activityFrac by remember(clip.id, track) {
        val frac = if (track != null && track.durationMs > 0L) {
            ((initialEpoch - track.startEpochMs).toFloat() / track.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        mutableFloatStateOf(frac)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(14.dp),
            color = CapRunColors.SurfaceCard,
            border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = CapRunColors.Accent,
                    )
                    Text(
                        text = "Enter Clip Timestamp",
                        style = MaterialTheme.typography.titleLarge,
                        color = CapRunColors.TextPrimary,
                    )
                }

                Text(
                    text = "File: ${clip.displayName} (${UnitFormatter.formatDuration(clip.durationMs)}). Clips without timestamp metadata cannot be processed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CapRunColors.TextSecondary,
                )

                if (track != null) {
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
                                text = "Activity window (${zone.id})",
                                style = MaterialTheme.typography.labelMedium,
                                color = CapRunColors.TextSecondary,
                            )
                            Text(
                                text = "${formatEpochDateTime(track.startEpochMs, zone)} to ${formatEpochDateTime(track.endEpochMs, zone)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = CapRunColors.TextPrimary,
                            )
                            Spacer(Modifier.height(2.dp))
                            val pickedEpoch = track.startEpochMs + (track.durationMs * activityFrac).toLong()
                            val sampleDist = (track.totalDistanceMeters * activityFrac) / 1000.0
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Pick along run: +%s (approx %.2f km)",
                                    UnitFormatter.formatDuration(pickedEpoch - track.startEpochMs),
                                    sampleDist,
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = CapRunColors.Accent,
                            )
                            Slider(
                                value = activityFrac,
                                onValueChange = { f ->
                                    activityFrac = f
                                    val ep = track.startEpochMs + (track.durationMs * f).toLong()
                                    val dt = Instant.ofEpochMilli(ep).atZone(zone).toLocalDateTime()
                                    dateText = dt.format(dateFmt)
                                    timeText = dt.format(timeFmt)
                                    errorMsg = null
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = CapRunColors.Accent,
                                    activeTrackColor = CapRunColors.Accent,
                                ),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it; errorMsg = null },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it; errorMsg = null },
                        label = { Text("Time (HH:MM:SS)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Timestamp marks:",
                        style = MaterialTheme.typography.labelMedium,
                        color = CapRunColors.TextSecondary,
                    )
                    FilterChip(
                        selected = !isEndTime,
                        onClick = { isEndTime = false },
                        label = { Text("Clip start") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CapRunColors.Accent,
                            selectedLabelColor = CapRunColors.OnAccent,
                        ),
                    )
                    FilterChip(
                        selected = isEndTime,
                        onClick = { isEndTime = true },
                        label = { Text("Clip end") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CapRunColors.Accent,
                            selectedLabelColor = CapRunColors.OnAccent,
                        ),
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = CapRunColors.Error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onRemoveClip != null) {
                        TextButton(onClick = onRemoveClip) {
                            Text("Remove clip", color = CapRunColors.Error)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CapRunColors.BorderControl),
                    ) {
                        Text("Cancel", color = CapRunColors.TextPrimary)
                    }
                    Button(
                        onClick = {
                            val parsedDate = runCatching { LocalDate.parse(dateText.trim(), dateFmt) }.getOrNull()
                            val parsedTime = runCatching { LocalTime.parse(timeText.trim(), timeFmt) }.getOrNull()
                            if (parsedDate == null || parsedTime == null) {
                                errorMsg = "Use YYYY-MM-DD and HH:MM:SS format (example: 2026-12-14 and 06:15:30)."
                            } else {
                                val epoch = LocalDateTime.of(parsedDate, parsedTime)
                                    .atZone(zone)
                                    .toInstant()
                                    .toEpochMilli()
                                onApply(epoch, isEndTime)
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CapRunColors.Accent,
                            contentColor = CapRunColors.OnAccent,
                        ),
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}
