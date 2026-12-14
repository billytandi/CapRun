package com.caprun.app.ui.editor

import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.caprun.app.R
import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.CapRunProject
import com.caprun.app.domain.model.FramingMode
import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.sync.SegmentTimelineLookup
import com.caprun.app.domain.telemetry.TelemetryTimeline
import com.caprun.app.rendering.HudCanvasRenderer
import com.caprun.app.ui.theme.CapRunColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun EditorPreviewCanvas(
    project: CapRunProject,
    timeline: TelemetryTimeline,
    segmentLookup: SegmentTimelineLookup,
    hrZones: HrZoneThresholds,
    selectedWidgetId: String?,
    showSafeZoneGuide: Boolean,
    seekRequestMs: Long?,
    playToggleTrigger: Int,
    currentTimelineMs: Long,
    onPlaybackTick: (timelineMs: Long, isPlaying: Boolean) -> Unit,
    onSeekConsumed: () -> Unit,
    onSelectWidget: (String?) -> Unit,
    onGestureStart: () -> Unit,
    onWidgetTransform: (OverlayWidgetConfig) -> Unit,
    onGestureEnd: () -> Unit,
    onEditSelected: () -> Unit,
    onLayerShift: (forward: Boolean) -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val renderer = remember(timeline) { HudCanvasRenderer(context, timeline) }
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    // Rebuild playlist when clip list/order/trim changes.
    val clipsKey = remember(project.clips) {
        project.clips.map { "${it.id}:${it.contentUri}:${it.trimStartMs}:${it.trimEndMs}:${it.orderIndex}" }
    }
    LaunchedEffect(clipsKey) {
        val ordered = project.clips.sortedBy { it.orderIndex }.filter { !it.sourceMissing }
        val items = ordered.map { clip ->
            MediaItem.Builder()
                .setMediaId(clip.id)
                .setUri(Uri.parse(clip.contentUri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 100L))
                        .build()
                )
                .build()
        }
        val prevPos = currentTimelineMs
        exoPlayer.setMediaItems(items)
        exoPlayer.prepare()
        if (prevPos > 0L && items.isNotEmpty()) {
            seekPlayerToTimelineMs(exoPlayer, project, prevPos)
        }
    }

    LaunchedEffect(playToggleTrigger) {
        if (playToggleTrigger > 0) {
            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
        }
    }

    LaunchedEffect(seekRequestMs) {
        val target = seekRequestMs ?: return@LaunchedEffect
        seekPlayerToTimelineMs(exoPlayer, project, target)
        onPlaybackTick(target, exoPlayer.isPlaying)
        onSeekConsumed()
    }

    // Sync timeline position and apply per-clip volume/mute live.
    val latestProject by rememberUpdatedState(project)
    LaunchedEffect(exoPlayer) {
        while (true) {
            val ordered = latestProject.clips.sortedBy { it.orderIndex }
            val mediaIdx = exoPlayer.currentMediaItemIndex.coerceIn(0, (ordered.size - 1).coerceAtLeast(0))
            val activeClip = ordered.getOrNull(mediaIdx)
            if (activeClip != null) {
                exoPlayer.volume = if (activeClip.isMuted) 0f else activeClip.volume.coerceIn(0f, 1f)
            }
            val startOffsetMs = segmentLookup.timelineStartMsForClip(mediaIdx)
            val totalMs = startOffsetMs + exoPlayer.currentPosition.coerceAtLeast(0L)
            onPlaybackTick(totalMs, exoPlayer.isPlaying)
            delay(if (exoPlayer.isPlaying) 33L else 120L)
        }
    }

    val canvasRatio = remember(project.aspectRatio, project.clips) {
        val ar = project.aspectRatio
        if (ar.ratioWidth != null && ar.ratioHeight != null) {
            ar.ratioWidth.toFloat() / ar.ratioHeight.toFloat()
        } else {
            val first = project.clips.firstOrNull()
            val w = (first?.effectiveWidth ?: 16).coerceAtLeast(1)
            val h = (first?.effectiveHeight ?: 9).coerceAtLeast(1)
            (w.toFloat() / h.toFloat()).coerceIn(0.45f, 2.4f)
        }
    }

    var snapVertical by remember { mutableStateOf(false) }
    var snapHorizontal by remember { mutableStateOf(false) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    val latestSelectedId by rememberUpdatedState(selectedWidgetId)
    val latestOnTransform by rememberUpdatedState(onWidgetTransform)
    val latestTimelineMs by rememberUpdatedState(currentTimelineMs)
    val latestOnSelect by rememberUpdatedState(onSelectWidget)
    val latestOnEdit by rememberUpdatedState(onEditSelected)
    var lastTapTimeMs by remember { mutableStateOf(0L) }
    var lastTapWidgetId by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(canvasRatio)
                .clipToBounds()
                .background(CapRunColors.BgBase)
                .onSizeChanged { stageSize = it }
                .pointerInput(renderer, stageSize) {
                    val touchSlop = viewConfiguration.touchSlop
                    val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (stageSize.width <= 0 || stageSize.height <= 0) return@awaitEachGesture

                        val canvasW = stageSize.width.toFloat()
                        val canvasH = stageSize.height.toFloat()
                        val hitOnDown = hitTestWidget(
                            widgets = latestProject.overlays,
                            timelineMs = latestTimelineMs,
                            tap = down.position,
                            canvasW = canvasW,
                            canvasH = canvasH,
                            renderer = renderer,
                        )

                        var gestureActive = false
                        var targetId: String? = null
                        var accPanX = 0f
                        var accPanY = 0f
                        var accZoom = 1f
                        var accRot = 0f

                        try {
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val rot = event.calculateRotation()
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)

                                if (!gestureActive) {
                                    accPanX += pan.x
                                    accPanY += pan.y
                                    accZoom *= zoom
                                    accRot += rot
                                    val panDist = kotlin.math.hypot(accPanX, accPanY)
                                    val isMultiTouch = pressedCount >= 2 && centroidSize > 0f
                                    val crossedTransformSlop = isMultiTouch &&
                                        (abs(accZoom - 1f) > 0.04f || abs(accRot) > 3f || panDist > touchSlop)
                                    val crossedDragSlop = panDist > touchSlop

                                    if (crossedTransformSlop) {
                                        // Two-finger pinch/rotate acts on the selected widget (or widget under finger).
                                        targetId = latestSelectedId ?: hitOnDown?.id
                                        if (targetId != null) {
                                            latestOnSelect(targetId)
                                            gestureActive = true
                                            onGestureStart()
                                            event.changes.forEach { if (it.pressed) it.consume() }
                                        }
                                    } else if (crossedDragSlop && hitOnDown != null) {
                                        // Single-finger drag only moves a widget when touching directly on it,
                                        // never dragging a previously selected widget from elsewhere on canvas.
                                        targetId = hitOnDown.id
                                        latestOnSelect(targetId)
                                        gestureActive = true
                                        onGestureStart()
                                        event.changes.forEach { if (it.pressed) it.consume() }
                                    }
                                } else {
                                    val id = targetId ?: continue
                                    val widget = latestProject.overlays.firstOrNull { it.id == id } ?: continue
                                    val applyPan = pressedCount >= 1
                                    var nextX = if (applyPan) {
                                        (widget.centerX + pan.x / canvasW).coerceIn(0.05f, 0.95f)
                                    } else {
                                        widget.centerX
                                    }
                                    var nextY = if (applyPan) {
                                        (widget.centerY + pan.y / canvasH).coerceIn(0.05f, 0.95f)
                                    } else {
                                        widget.centerY
                                    }
                                    snapVertical = abs(nextX - 0.5f) < 0.015f
                                    snapHorizontal = abs(nextY - 0.5f) < 0.015f
                                    if (snapVertical) nextX = 0.5f
                                    if (snapHorizontal) nextY = 0.5f

                                    val nextWidth = if (pressedCount >= 2) {
                                        (widget.widthRatio * zoom).coerceIn(0.10f, 1.15f)
                                    } else {
                                        widget.widthRatio
                                    }
                                    var nextRot = if (pressedCount >= 2) {
                                        (widget.rotationDegrees + rot) % 360f
                                    } else {
                                        widget.rotationDegrees
                                    }
                                    if (abs(nextRot) < 2.5f) nextRot = 0f

                                    latestOnTransform(
                                        widget.copy(
                                            centerX = nextX,
                                            centerY = nextY,
                                            widthRatio = nextWidth,
                                            rotationDegrees = nextRot,
                                        )
                                    )
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })

                            if (!gestureActive) {
                                // Clean tap: switch selection (or deselect on empty canvas) with zero drift.
                                val tappedId = hitOnDown?.id
                                val now = System.currentTimeMillis()
                                val isDoubleTap = tappedId != null &&
                                    tappedId == lastTapWidgetId &&
                                    (now - lastTapTimeMs) <= doubleTapTimeout
                                latestOnSelect(tappedId)
                                if (isDoubleTap) {
                                    lastTapTimeMs = 0L
                                    lastTapWidgetId = null
                                    latestOnEdit()
                                } else {
                                    lastTapTimeMs = now
                                    lastTapWidgetId = tappedId
                                }
                            }
                        } finally {
                            if (gestureActive) {
                                snapVertical = false
                                snapHorizontal = false
                                onGestureEnd()
                            }
                        }
                    }
                },
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val view = LayoutInflater.from(ctx)
                        .inflate(R.layout.caprun_player_view, null, false) as PlayerView
                    view.player = exoPlayer
                    view
                },
                update = { view ->
                    view.resizeMode = if (project.framingMode == FramingMode.FILL) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
            )

            // Same renderer used in Media3 Transformer export (100% WYSIWYG parity).
            Canvas(modifier = Modifier.fillMaxSize()) {
                val resolved = segmentLookup.lookup(currentTimelineMs * 1000L)
                val telemetryEpochMs = resolved?.telemetryEpochMs ?: timeline.track.startEpochMs
                drawIntoCanvas { canvas ->
                    renderer.drawFrame(
                        canvas = canvas.nativeCanvas,
                        canvasW = size.width.toInt(),
                        canvasH = size.height.toInt(),
                        widgets = project.overlays,
                        telemetryEpochMs = telemetryEpochMs,
                        videoTimelineMs = currentTimelineMs,
                        hrZones = hrZones,
                    )
                }

                if (showSafeZoneGuide) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    val topSafe = size.height * 0.12f
                    val botSafe = size.height * 0.80f
                    val sideSafe = size.width * 0.08f
                    drawRect(
                        color = Color.White.copy(alpha = 0.45f),
                        topLeft = Offset(sideSafe, topSafe),
                        size = Size(size.width - sideSafe * 2f, botSafe - topSafe),
                        style = Stroke(width = 1.5f, pathEffect = dash),
                    )
                }

                if (snapVertical) {
                    drawLine(
                        color = CapRunColors.Accent,
                        start = Offset(size.width / 2f, 0f),
                        end = Offset(size.width / 2f, size.height),
                        strokeWidth = 2f,
                    )
                }
                if (snapHorizontal) {
                    drawLine(
                        color = CapRunColors.Accent,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 2f,
                    )
                }

                val sel = project.overlays.firstOrNull { it.id == selectedWidgetId }
                if (sel != null) {
                    val rect = renderer.widgetBounds(sel, size.width, size.height)
                    withTransform({
                        rotate(sel.rotationDegrees, Offset(rect.centerX(), rect.centerY()))
                    }) {
                        drawRect(
                            color = CapRunColors.Accent,
                            topLeft = Offset(rect.left - 3f, rect.top - 3f),
                            size = Size(rect.width() + 6f, rect.height() + 6f),
                            style = Stroke(width = 2.5f),
                        )
                        val r = 6f
                        val corners = listOf(
                            Offset(rect.left - 3f, rect.top - 3f),
                            Offset(rect.right + 3f, rect.top - 3f),
                            Offset(rect.left - 3f, rect.bottom + 3f),
                            Offset(rect.right + 3f, rect.bottom + 3f),
                        )
                        corners.forEach { c -> drawCircle(Color.White, r, c) }
                    }
                }
            }
        }

        if (selectedWidgetId != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
                shape = RoundedCornerShape(8.dp),
                color = CapRunColors.Scrim,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    IconButton(onClick = onEditSelected, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Edit widget", tint = CapRunColors.Accent)
                    }
                    IconButton(onClick = { onLayerShift(true) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Bring forward", tint = CapRunColors.TextPrimary)
                    }
                    IconButton(onClick = { onLayerShift(false) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Send backward", tint = CapRunColors.TextPrimary)
                    }
                    IconButton(onClick = onDuplicateSelected, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate widget", tint = CapRunColors.TextPrimary)
                    }
                    IconButton(onClick = onDeleteSelected, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete widget", tint = CapRunColors.Error)
                    }
                }
            }
        }
    }
}

private fun seekPlayerToTimelineMs(
    player: ExoPlayer,
    project: CapRunProject,
    timelineMs: Long,
) {
    val ordered = project.clips.sortedBy { it.orderIndex }.filter { !it.sourceMissing }
    var cursor = 0L
    for (idx in ordered.indices) {
        val dur = ordered[idx].effectiveDurationMs
        if (timelineMs < cursor + dur || idx == ordered.lastIndex) {
            val localPos = (timelineMs - cursor).coerceIn(0L, dur)
            player.seekTo(idx, localPos)
            return
        }
        cursor += dur
    }
}

private fun hitTestWidget(
    widgets: List<OverlayWidgetConfig>,
    timelineMs: Long,
    tap: Offset,
    canvasW: Float,
    canvasH: Float,
    renderer: HudCanvasRenderer,
): OverlayWidgetConfig? {
    val sortedTopFirst = widgets.sortedByDescending { it.zIndex }
    for (w in sortedTopFirst) {
        if (!w.isVisibleAt(timelineMs)) continue
        val rect = renderer.widgetBounds(w, canvasW, canvasH)
        val cx = rect.centerX()
        val cy = rect.centerY()
        val dx = tap.x - cx
        val dy = tap.y - cy
        val rad = Math.toRadians((-w.rotationDegrees).toDouble())
        val lx = (dx * cos(rad) - dy * sin(rad)).toFloat() + cx
        val ly = (dx * sin(rad) + dy * cos(rad)).toFloat() + cy
        val pad = 16f
        if (lx in (rect.left - pad)..(rect.right + pad) && ly in (rect.top - pad)..(rect.bottom + pad)) {
            return w
        }
    }
    return null
}
