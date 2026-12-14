package com.caprun.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.ClipSyncStatus
import com.caprun.app.domain.model.FramingMode
import com.caprun.app.domain.model.HudFontFamily
import com.caprun.app.domain.model.HudFontWeight
import com.caprun.app.domain.model.HudTemplate
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetryTrack
import com.caprun.app.domain.model.VideoClip
import com.caprun.app.domain.model.WidgetShape
import com.caprun.app.domain.sync.SyncEngine
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.ui.components.SyncStatusChip
import com.caprun.app.ui.components.formatEpochDateTime
import com.caprun.app.ui.theme.CapRunColors
import kotlin.math.roundToInt

private val TextSwatches = listOf(0xFFF4F4F5L, 0xFFFFFFFFL, 0xFF111113L, 0xFFFFD166L, 0xFF6EE7B7L, 0xFFFF5A1FL)
private val AccentSwatches = listOf(0xFFFF5A1FL, 0xFFF4F4F5L, 0xFF38BDF8L, 0xFF34D399L, 0xFFFBBF24L, 0xFFEF4444L)
private val BgSwatches = listOf(0xFF111113L, 0xFF1A1A1FL, 0xFF000000L, 0xFFFFFFFFL, 0xFF1E293BL)

private fun shapeIcon(shape: WidgetShape): ImageVector = when (shape) {
    WidgetShape.STAT_CARD -> Icons.Rounded.Numbers
    WidgetShape.RADIAL_ARC -> Icons.Rounded.DonutLarge
    WidgetShape.SEMI_GAUGE -> Icons.Rounded.Speed
    WidgetShape.HORIZONTAL_BAR -> Icons.Rounded.LinearScale
    WidgetShape.ROUTE_MAP -> Icons.Rounded.Map
    WidgetShape.SPARKLINE -> Icons.AutoMirrored.Rounded.ShowChart
    WidgetShape.TEXT_LABEL -> Icons.Rounded.Title
    WidgetShape.SPLIT_BADGE -> Icons.Rounded.Flag
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddWidgetSheet(
    track: TelemetryTrack,
    onAdd: (WidgetShape, TelemetryMetric?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedShape by remember { mutableStateOf(WidgetShape.STAT_CARD) }
    val compatibleMetrics = remember(selectedShape, track.availableMetrics) {
        track.availableMetrics.filter { m ->
            when (selectedShape) {
                WidgetShape.SPARKLINE -> m.supportsSparkline
                WidgetShape.RADIAL_ARC, WidgetShape.SEMI_GAUGE -> m.supportsGauge
                else -> true
            }
        }
    }
    var selectedMetric by remember(selectedShape, compatibleMetrics) {
        mutableStateOf(compatibleMetrics.firstOrNull())
    }
    var customText by remember { mutableStateOf("CITY RUN") }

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
            Text("Add HUD Widget", style = MaterialTheme.typography.titleLarge, color = CapRunColors.TextPrimary)
            Text(
                "Pick any shape, then bind it to a metric detected in your GPX/FIT file.",
                style = MaterialTheme.typography.bodySmall,
                color = CapRunColors.TextSecondary,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WidgetShape.entries.forEach { shape ->
                    val enabled = shape != WidgetShape.ROUTE_MAP || track.hasGpsRoute
                    FilterChip(
                        selected = selectedShape == shape,
                        enabled = enabled,
                        onClick = { selectedShape = shape },
                        leadingIcon = { Icon(shapeIcon(shape), null, modifier = Modifier.size(16.dp)) },
                        label = { Text(shape.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CapRunColors.Accent,
                            selectedLabelColor = CapRunColors.OnAccent,
                            selectedLeadingIconColor = CapRunColors.OnAccent,
                        ),
                    )
                }
            }

            if (selectedShape == WidgetShape.TEXT_LABEL) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { customText = it },
                    label = { Text("Label text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (selectedShape != WidgetShape.ROUTE_MAP) {
                Text("Bind to metric", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                if (compatibleMetrics.isEmpty()) {
                    Text(
                        "No compatible metrics exist in this activity file for ${selectedShape.displayName}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CapRunColors.Warning,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        compatibleMetrics.forEach { metric ->
                            FilterChip(
                                selected = selectedMetric == metric,
                                onClick = { selectedMetric = metric },
                                label = { Text(metric.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CapRunColors.SurfaceHighest,
                                    selectedLabelColor = CapRunColors.Accent,
                                ),
                            )
                        }
                    }
                }
            } else {
                Text(
                    "Renders offline vector route polyline with live runner position dot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CapRunColors.TextSecondary,
                )
            }

            Button(
                onClick = {
                    onAdd(selectedShape, selectedMetric, customText.takeIf { selectedShape == WidgetShape.TEXT_LABEL })
                    onDismiss()
                },
                enabled = !selectedShape.requiresMetric || selectedMetric != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CapRunColors.Accent,
                    contentColor = CapRunColors.OnAccent,
                ),
            ) {
                Text("Add to Video")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WidgetInspectorSheet(
    widget: OverlayWidgetConfig,
    track: TelemetryTrack,
    totalTimelineMs: Long,
    onUpdate: (OverlayWidgetConfig) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Data", "Style", "Layout", "Timing")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CapRunColors.SurfaceCard,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${widget.shape.displayName}${widget.metric?.let { " • ${it.displayName}" } ?: ""}",
                    style = MaterialTheme.typography.titleMedium,
                    color = CapRunColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDuplicate) { Text("Duplicate", color = CapRunColors.TextSecondary) }
                TextButton(onClick = { onDelete(); onDismiss() }) { Text("Delete", color = CapRunColors.Error) }
            }

            SecondaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = CapRunColors.SurfaceCard,
                contentColor = CapRunColors.Accent,
                indicator = {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(activeTab),
                        color = CapRunColors.Accent,
                    )
                },
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = {
                            Text(
                                text = title,
                                color = if (activeTab == idx) CapRunColors.Accent else CapRunColors.TextSecondary,
                            )
                        },
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (activeTab) {
                    0 -> {
                        if (widget.shape == WidgetShape.TEXT_LABEL) {
                            OutlinedTextField(
                                value = widget.customText.orEmpty(),
                                onValueChange = { onUpdate(widget.copy(customText = it)) },
                                label = { Text("Text content") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (widget.shape != WidgetShape.ROUTE_MAP && widget.shape != WidgetShape.TEXT_LABEL) {
                            Text("Data source", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                            val compat = track.availableMetrics.filter { m ->
                                when (widget.shape) {
                                    WidgetShape.SPARKLINE -> m.supportsSparkline
                                    WidgetShape.RADIAL_ARC, WidgetShape.SEMI_GAUGE -> m.supportsGauge
                                    else -> true
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                compat.forEach { m ->
                                    FilterChip(
                                        selected = widget.metric == m,
                                        onClick = {
                                            onUpdate(
                                                widget.copy(
                                                    metric = m,
                                                    style = widget.style.copy(decimals = m.defaultDecimals),
                                                )
                                            )
                                        },
                                        label = { Text(m.displayName) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CapRunColors.Accent,
                                            selectedLabelColor = CapRunColors.OnAccent,
                                        ),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = widget.style.labelOverride.orEmpty(),
                                onValueChange = { onUpdate(widget.copy(style = widget.style.copy(labelOverride = it.ifBlank { null }))) },
                                label = { Text("Custom label (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            LabeledSlider("Decimals: ${widget.style.decimals}", widget.style.decimals.toFloat(), 0f..2f) {
                                onUpdate(widget.copy(style = widget.style.copy(decimals = it.roundToInt())))
                            }

                            Text("Smoothing window", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                            val windows = listOf(0f, 1f, 3f, 5f, 10f, 30f)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                windows.forEach { sec ->
                                    FilterChip(
                                        selected = kotlin.math.abs(widget.smoothingWindowSec - sec) < 0.2f,
                                        onClick = { onUpdate(widget.copy(smoothingWindowSec = sec)) },
                                        label = { Text(if (sec == 0f) "Raw" else "${sec.toInt()}s") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CapRunColors.SurfaceHighest,
                                            selectedLabelColor = CapRunColors.Accent,
                                        ),
                                    )
                                }
                            }

                            ToggleRow("Show label", widget.style.showLabel) {
                                onUpdate(widget.copy(style = widget.style.copy(showLabel = it)))
                            }
                            ToggleRow("Show unit", widget.style.showUnit) {
                                onUpdate(widget.copy(style = widget.style.copy(showUnit = it)))
                            }
                            if (widget.metric == TelemetryMetric.HEART_RATE || widget.metric == TelemetryMetric.HR_ZONE) {
                                ToggleRow("Color by HR Zone (Z1-Z5)", widget.style.hrZoneColorsEnabled) {
                                    onUpdate(widget.copy(style = widget.style.copy(hrZoneColorsEnabled = it)))
                                }
                            }
                        }
                        if (widget.shape == WidgetShape.ROUTE_MAP) {
                            ToggleRow("Show start and finish markers", widget.style.showStartFinishMarkers) {
                                onUpdate(widget.copy(style = widget.style.copy(showStartFinishMarkers = it)))
                            }
                        }
                        if (widget.shape == WidgetShape.SPARKLINE) {
                            ToggleRow("Fill chart area", widget.style.showAreaFill) {
                                onUpdate(widget.copy(style = widget.style.copy(showAreaFill = it)))
                            }
                        }
                        if (widget.shape == WidgetShape.RADIAL_ARC || widget.shape == WidgetShape.SEMI_GAUGE) {
                            ToggleRow("Show dial ticks", widget.style.showTicks) {
                                onUpdate(widget.copy(style = widget.style.copy(showTicks = it)))
                            }
                        }
                        if (widget.shape == WidgetShape.RADIAL_ARC || widget.shape == WidgetShape.SEMI_GAUGE || widget.shape == WidgetShape.HORIZONTAL_BAR) {
                            var minInput by remember(widget.id, widget.gaugeMinOverride) {
                                mutableStateOf(widget.gaugeMinOverride?.let { String.format(java.util.Locale.US, "%.1f", it) }.orEmpty())
                            }
                            var maxInput by remember(widget.id, widget.gaugeMaxOverride) {
                                mutableStateOf(widget.gaugeMaxOverride?.let { String.format(java.util.Locale.US, "%.1f", it) }.orEmpty())
                            }
                            Text("Custom scale range (blank = auto)", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = minInput,
                                    onValueChange = { raw ->
                                        minInput = raw
                                        onUpdate(widget.copy(gaugeMinOverride = raw.toDoubleOrNull()))
                                    },
                                    label = { Text("Min") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = maxInput,
                                    onValueChange = { raw ->
                                        maxInput = raw
                                        onUpdate(widget.copy(gaugeMaxOverride = raw.toDoubleOrNull()))
                                    },
                                    label = { Text("Max") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    1 -> {
                        SwatchRow("Text color", TextSwatches, widget.style.textColorArgb) {
                            onUpdate(widget.copy(style = widget.style.copy(textColorArgb = it)))
                        }
                        SwatchRow("Accent color", AccentSwatches, widget.style.accentColorArgb) {
                            onUpdate(widget.copy(style = widget.style.copy(accentColorArgb = it)))
                        }
                        SwatchRow("Background color", BgSwatches, widget.style.backgroundColorArgb) {
                            onUpdate(widget.copy(style = widget.style.copy(backgroundColorArgb = it)))
                        }
                        LabeledSlider(
                            "Background opacity: ${(widget.style.backgroundOpacity * 100).roundToInt()}%",
                            widget.style.backgroundOpacity,
                            0f..1f,
                        ) { onUpdate(widget.copy(style = widget.style.copy(backgroundOpacity = it))) }

                        LabeledSlider(
                            "Corner radius: ${(widget.style.cornerRadiusRatio * 100).roundToInt()}%",
                            widget.style.cornerRadiusRatio,
                            0f..0.45f,
                        ) { onUpdate(widget.copy(style = widget.style.copy(cornerRadiusRatio = it))) }

                        LabeledSlider(
                            "Border width: ${String.format(java.util.Locale.US, "%.1f", widget.style.borderWidthDp)}",
                            widget.style.borderWidthDp,
                            0f..3f,
                        ) { onUpdate(widget.copy(style = widget.style.copy(borderWidthDp = it))) }

                        ToggleRow("Text drop shadow", widget.style.shadowEnabled) {
                            onUpdate(widget.copy(style = widget.style.copy(shadowEnabled = it)))
                        }

                        Text("Font family", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HudFontFamily.entries.forEach { fam ->
                                FilterChip(
                                    selected = widget.style.fontFamily == fam,
                                    onClick = { onUpdate(widget.copy(style = widget.style.copy(fontFamily = fam))) },
                                    label = { Text(fam.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CapRunColors.Accent,
                                        selectedLabelColor = CapRunColors.OnAccent,
                                    ),
                                )
                            }
                        }

                        Text("Font weight", style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HudFontWeight.entries.forEach { wt ->
                                FilterChip(
                                    selected = widget.style.fontWeight == wt,
                                    onClick = { onUpdate(widget.copy(style = widget.style.copy(fontWeight = wt))) },
                                    label = { Text(wt.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CapRunColors.SurfaceHighest,
                                        selectedLabelColor = CapRunColors.Accent,
                                    ),
                                )
                            }
                        }
                    }

                    2 -> {
                        LabeledSlider("Size: ${(widget.widthRatio * 100).roundToInt()}%", widget.widthRatio, 0.10f..1.10f) {
                            onUpdate(widget.copy(widthRatio = it))
                        }
                        LabeledSlider("Position X: ${(widget.centerX * 100).roundToInt()}%", widget.centerX, 0.05f..0.95f) {
                            onUpdate(widget.copy(centerX = it))
                        }
                        LabeledSlider("Position Y: ${(widget.centerY * 100).roundToInt()}%", widget.centerY, 0.05f..0.95f) {
                            onUpdate(widget.copy(centerY = it))
                        }
                        LabeledSlider("Rotation: ${widget.rotationDegrees.roundToInt()}°", widget.rotationDegrees, -180f..180f) {
                            onUpdate(widget.copy(rotationDegrees = it))
                        }
                        LabeledSlider("Opacity: ${(widget.opacity * 100).roundToInt()}%", widget.opacity, 0.15f..1f) {
                            onUpdate(widget.copy(opacity = it))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onUpdate(widget.copy(centerX = 0.5f)) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CapRunColors.BorderControl),
                            ) { Text("Center X", color = CapRunColors.TextPrimary) }
                            OutlinedButton(
                                onClick = { onUpdate(widget.copy(centerY = 0.5f)) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CapRunColors.BorderControl),
                            ) { Text("Center Y", color = CapRunColors.TextPrimary) }
                            OutlinedButton(
                                onClick = { onUpdate(widget.copy(rotationDegrees = 0f)) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CapRunColors.BorderControl),
                            ) { Text("0°", color = CapRunColors.TextPrimary) }
                        }
                    }

                    3 -> {
                        val alwaysOn = widget.visibleFromMs == null && widget.visibleToMs == null
                        ToggleRow("Visible across entire video", alwaysOn) { checked ->
                            if (checked) {
                                onUpdate(widget.copy(visibleFromMs = null, visibleToMs = null))
                            } else {
                                onUpdate(widget.copy(visibleFromMs = 0L, visibleToMs = totalTimelineMs.coerceAtLeast(1000L)))
                            }
                        }
                        if (!alwaysOn) {
                            val totalF = totalTimelineMs.coerceAtLeast(1000L).toFloat()
                            val startMs = (widget.visibleFromMs ?: 0L).coerceIn(0L, totalTimelineMs)
                            val endMs = (widget.visibleToMs ?: totalTimelineMs).coerceIn(startMs, totalTimelineMs)
                            Text(
                                text = "Show from ${UnitFormatter.formatDuration(startMs)} to ${UnitFormatter.formatDuration(endMs)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = CapRunColors.TextPrimary,
                            )
                            RangeSlider(
                                value = (startMs / totalF)..(endMs / totalF),
                                onValueChange = { range ->
                                    onUpdate(
                                        widget.copy(
                                            visibleFromMs = (range.start * totalF).toLong(),
                                            visibleToMs = (range.endInclusive * totalF).toLong(),
                                        )
                                    )
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = CapRunColors.Accent,
                                    activeTrackColor = CapRunColors.Accent,
                                ),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesSheet(
    templates: List<HudTemplate>,
    currentWidgetCount: Int,
    onApply: (HudTemplate) -> Unit,
    onSaveCustom: (name: String, desc: String) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var saveName by remember { mutableStateOf("") }
    var showSaveBox by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("HUD Templates", style = MaterialTheme.typography.titleLarge, color = CapRunColors.TextPrimary)
                OutlinedButton(
                    onClick = { showSaveBox = !showSaveBox },
                    enabled = currentWidgetCount > 0,
                    border = BorderStroke(1.dp, CapRunColors.Accent),
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(16.dp), tint = CapRunColors.Accent)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Current", color = CapRunColors.Accent)
                }
            }

            if (showSaveBox) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CapRunColors.SurfaceElevated,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = saveName,
                            onValueChange = { saveName = it },
                            label = { Text("Template name") },
                            placeholder = { Text("My Race HUD") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                if (saveName.isNotBlank()) {
                                    onSaveCustom(saveName.trim(), "$currentWidgetCount custom widgets")
                                    saveName = ""
                                    showSaveBox = false
                                }
                            },
                            enabled = saveName.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CapRunColors.Accent,
                                contentColor = CapRunColors.OnAccent,
                            ),
                        ) { Text("Save Template") }
                    }
                }
            }

            templates.forEach { tpl ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApply(tpl); onDismiss() },
                    shape = RoundedCornerShape(10.dp),
                    color = CapRunColors.SurfaceElevated,
                    border = BorderStroke(1.dp, CapRunColors.DividerSubtle),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "${tpl.name}${if (tpl.isBuiltIn) "" else " (Saved)"}",
                                style = MaterialTheme.typography.titleSmall,
                                color = CapRunColors.TextPrimary,
                            )
                            Text(
                                text = tpl.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = CapRunColors.TextSecondary,
                            )
                            Text(
                                text = "${tpl.widgets.size} widgets  •  ${tpl.aspectRatioHint.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CapRunColors.TextMuted,
                            )
                        }
                        if (!tpl.isBuiltIn) {
                            IconButton(onClick = { onDeleteCustom(tpl.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete template", tint = CapRunColors.Error)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClipInspectorSheet(
    clip: VideoClip,
    track: TelemetryTrack?,
    aspectRatio: CanvasAspectRatio,
    framingMode: FramingMode,
    maxHrBpm: Int,
    onUpdateTrim: (Long, Long) -> Unit,
    onUpdateAudio: (Float, Boolean) -> Unit,
    onUpdateSync: (Long, Boolean) -> Unit,
    onOpenManualTimestamp: () -> Unit,
    onRelinkClip: () -> Unit,
    onUpdateCanvas: (CanvasAspectRatio, FramingMode) -> Unit,
    onUpdateMaxHr: (Int, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val syncStatus = SyncEngine.evaluateClip(clip, track)
    val tzShift = track?.let {
        if (syncStatus is ClipSyncStatus.OutsideActivityWindow) SyncEngine.suggestTimezoneOffsetMs(clip, it) else null
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = clip.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = CapRunColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                SyncStatusChip(syncStatus)
            }

            if (clip.sourceMissing) {
                Button(
                    onClick = onRelinkClip,
                    colors = ButtonDefaults.buttonColors(containerColor = CapRunColors.Error, contentColor = Color(0xFF2B0E0C)),
                ) { Text("Relink Missing Video") }
            }

            // Trim range
            val durF = clip.durationMs.coerceAtLeast(1000L).toFloat()
            Text(
                text = "Trim: ${UnitFormatter.formatDuration(clip.trimStartMs)} to ${UnitFormatter.formatDuration(clip.trimEndMs)}",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = CapRunColors.TextSecondary,
            )
            RangeSlider(
                value = (clip.trimStartMs / durF)..(clip.trimEndMs / durF),
                onValueChange = { r -> onUpdateTrim((r.start * durF).toLong(), (r.endInclusive * durF).toLong()) },
                colors = SliderDefaults.colors(thumbColor = CapRunColors.Accent, activeTrackColor = CapRunColors.Accent),
            )

            HorizontalDivider(color = CapRunColors.DividerSubtle)

            // Audio
            ToggleRow("Mute clip audio", clip.isMuted) { onUpdateAudio(clip.volume, it) }
            LabeledSlider(
                label = "Clip volume: ${(clip.volume * 100).roundToInt()}%",
                value = clip.volume,
                range = 0f..2f,
            ) { onUpdateAudio(it, clip.isMuted) }

            HorizontalDivider(color = CapRunColors.DividerSubtle)

            // Sync & metadata
            Text("Telemetry Sync", style = MaterialTheme.typography.titleSmall, color = CapRunColors.TextPrimary)
            Text(
                text = clip.resolvedStartEpochMs?.let {
                    "Start: ${formatEpochDateTime(it)} (${if (clip.manualTimestampEpochMs != null) "Manual" else clip.timestampSource.label})"
                } ?: "Missing timestamp metadata. Required before export.",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (clip.resolvedStartEpochMs == null) CapRunColors.Error else CapRunColors.TextSecondary,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !clip.isEndTimestamp,
                    onClick = { onUpdateSync(clip.syncOffsetMs, false) },
                    label = { Text("Mark as start") },
                )
                FilterChip(
                    selected = clip.isEndTimestamp,
                    onClick = { onUpdateSync(clip.syncOffsetMs, true) },
                    label = { Text("Mark as end") },
                )
            }

            if (clip.resolvedStartEpochMs != null) {
                Text(
                    text = "Fine offset: ${UnitFormatter.formatOffset(clip.syncOffsetMs)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = CapRunColors.TextSecondary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-1000L to "-1s", -100L to "-0.1s", 100L to "+0.1s", 1000L to "+1s").forEach { (delta, lbl) ->
                        OutlinedButton(
                            onClick = { onUpdateSync(clip.syncOffsetMs + delta, clip.isEndTimestamp) },
                            border = BorderStroke(1.dp, CapRunColors.BorderControl),
                        ) { Text(lbl, color = CapRunColors.TextPrimary) }
                    }
                    if (tzShift != null) {
                        val h = tzShift / 3_600_000L
                        val sign = if (h >= 0) "+" else ""
                        OutlinedButton(
                            onClick = { onUpdateSync(clip.syncOffsetMs + tzShift, clip.isEndTimestamp) },
                            border = BorderStroke(1.dp, CapRunColors.Warning),
                        ) { Text("Shift ${sign}${h}h", color = CapRunColors.Warning) }
                    }
                }
            }

            OutlinedButton(
                onClick = { onDismiss(); onOpenManualTimestamp() },
                border = BorderStroke(1.dp, CapRunColors.Accent),
            ) {
                Text(
                    if (clip.resolvedStartEpochMs == null) "Enter Timestamp Metadata" else "Edit Timestamp Manually",
                    color = CapRunColors.Accent,
                )
            }

            HorizontalDivider(color = CapRunColors.DividerSubtle)

            // Canvas settings
            Text("Canvas Ratio & Framing", style = MaterialTheme.typography.titleSmall, color = CapRunColors.TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CanvasAspectRatio.entries.forEach { ar ->
                    FilterChip(
                        selected = aspectRatio == ar,
                        onClick = { onUpdateCanvas(ar, framingMode) },
                        label = { Text(ar.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CapRunColors.Accent,
                            selectedLabelColor = CapRunColors.OnAccent,
                        ),
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FramingMode.entries.forEach { fm ->
                    FilterChip(
                        selected = framingMode == fm,
                        onClick = { onUpdateCanvas(aspectRatio, fm) },
                        label = { Text(fm.label) },
                    )
                }
            }

            if (track != null && com.caprun.app.domain.model.TelemetryMetric.HEART_RATE in track.availableMetrics) {
                HorizontalDivider(color = CapRunColors.DividerSubtle)
                LabeledSlider("Max HR for Zones: $maxHrBpm bpm", maxHrBpm.toFloat(), 140f..220f) {
                    onUpdateMaxHr(it.roundToInt(), false)
                }
                if (track.fileHrZones != null) {
                    TextButton(onClick = { onUpdateMaxHr(track.fileHrZones.maxHrBpm, true) }) {
                        Text("Reset to FIT file HR zones", color = CapRunColors.Accent)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = CapRunColors.TextSecondary,
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CapRunColors.Accent,
                activeTrackColor = CapRunColors.Accent,
                inactiveTrackColor = CapRunColors.SurfaceHighest,
            ),
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CapRunColors.TextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CapRunColors.OnAccent,
                checkedTrackColor = CapRunColors.Accent,
            ),
        )
    }
}

@Composable
private fun SwatchRow(
    label: String,
    swatches: List<Long>,
    selectedArgb: Long,
    onSelect: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = CapRunColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { argb ->
                val isSelected = argb == selectedArgb
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) CapRunColors.Accent else CapRunColors.BorderControl,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(argb) },
                )
            }
        }
    }
}
