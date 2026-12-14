package com.caprun.app.ui.editor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caprun.app.domain.model.VideoClip
import com.caprun.app.domain.sync.SegmentTimelineLookup
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.ui.components.formatEpochDateTime
import com.caprun.app.ui.theme.CapRunColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun EditorTimelineBar(
    clips: List<VideoClip>,
    selectedClipId: String?,
    segmentLookup: SegmentTimelineLookup,
    currentTimelineMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
    onAddClip: () -> Unit,
    onSplit: () -> Unit,
    onDeleteSelected: () -> Unit,
    onMoveSelected: (Int) -> Unit,
    onEditSelectedClip: () -> Unit,
) {
    val ordered = clips.sortedBy { it.orderIndex }
    val resolvedEpoch = segmentLookup.lookup(currentTimelineMs * 1000L)?.telemetryEpochMs

    Surface(
        color = CapRunColors.SurfaceCard,
        border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Transport & timecode row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePlay, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = CapRunColors.Accent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "${UnitFormatter.formatDuration(currentTimelineMs)} / ${UnitFormatter.formatDuration(totalDurationMs)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            color = CapRunColors.TextPrimary,
                        )
                        if (resolvedEpoch != null) {
                            Text(
                                text = formatEpochDateTime(resolvedEpoch).substringAfter(' '),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = CapRunColors.TextSecondary,
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSplit, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = "Split clip at playhead", tint = CapRunColors.TextPrimary)
                    }
                    IconButton(
                        onClick = { onMoveSelected(-1) },
                        enabled = selectedClipId != null,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Move clip left", tint = CapRunColors.TextSecondary)
                    }
                    IconButton(
                        onClick = { onMoveSelected(1) },
                        enabled = selectedClipId != null,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Move clip right", tint = CapRunColors.TextSecondary)
                    }
                    IconButton(
                        onClick = onEditSelectedClip,
                        enabled = selectedClipId != null,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Trim, audio and sync", tint = CapRunColors.TextPrimary)
                    }
                    IconButton(
                        onClick = onDeleteSelected,
                        enabled = selectedClipId != null && ordered.size > 1,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete selected clip",
                            tint = if (ordered.size > 1) CapRunColors.Error else CapRunColors.TextMuted,
                        )
                    }
                }
            }

            // Master timeline scrubber
            Slider(
                value = if (totalDurationMs > 0L) (currentTimelineMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                onValueChange = { frac -> onSeek((totalDurationMs * frac).toLong()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                colors = SliderDefaults.colors(
                    thumbColor = CapRunColors.Accent,
                    activeTrackColor = CapRunColors.Accent,
                    inactiveTrackColor = CapRunColors.SurfaceHighest,
                ),
            )

            // Clip strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ordered.forEachIndexed { idx, clip ->
                    val isSelected = clip.id == selectedClipId
                    val widthDp = ((clip.effectiveDurationMs / 1000f) * 18f).coerceIn(78f, 190f).dp
                    ClipThumbnailCard(
                        clip = clip,
                        index = idx,
                        isSelected = isSelected,
                        modifier = Modifier
                            .width(widthDp)
                            .height(50.dp),
                        onClick = {
                            onSelectClip(clip.id)
                            val startMs = segmentLookup.timelineStartMsForClip(idx)
                            onSeek(startMs)
                        },
                    )
                }

                Surface(
                    modifier = Modifier
                        .size(width = 50.dp, height = 50.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onAddClip),
                    color = CapRunColors.SurfaceElevated,
                    border = BorderStroke(1.dp, CapRunColors.BorderControl),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add video clip", tint = CapRunColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipThumbnailCard(
    clip: VideoClip,
    index: Int,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, clip.contentUri, clip.trimStartMs, clip.sourceMissing) {
        if (clip.sourceMissing) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(clip.contentUri))
                retriever.getFrameAtTime(clip.trimStartMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    val borderColor = when {
        clip.resolvedStartEpochMs == null || clip.sourceMissing -> CapRunColors.Error
        isSelected -> CapRunColors.Accent
        else -> CapRunColors.DividerSubtle
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(CapRunColors.SurfaceElevated)
            .border(if (isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(4.dp))
            .pointerInput(Unit) { detectTapGestures { onClick() } },
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f)),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "#${index + 1} ${UnitFormatter.formatDuration(clip.effectiveDurationMs)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = CapRunColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (clip.isMuted) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = "Muted",
                    tint = CapRunColors.Warning,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}
