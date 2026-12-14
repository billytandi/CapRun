package com.caprun.app.rendering.presets

import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.HudFontFamily
import com.caprun.app.domain.model.HudFontWeight
import com.caprun.app.domain.model.HudTemplate
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.WidgetShape
import com.caprun.app.domain.model.WidgetStyle
import java.util.UUID

object BuiltInPresets {

    val all: List<HudTemplate> = listOf(
        HudTemplate(
            id = "preset_horizon_strip",
            name = "Horizon Strip",
            description = "Minimalist bottom route map paired with clean floating pace, HR, and distance readouts.",
            aspectRatioHint = CanvasAspectRatio.RATIO_16_9,
            isBuiltIn = true,
            widgets = listOf(
                OverlayWidgetConfig(
                    id = "w_route",
                    shape = WidgetShape.ROUTE_MAP,
                    centerX = 0.14f,
                    centerY = 0.80f,
                    widthRatio = 0.24f,
                    zIndex = 0,
                    style = WidgetStyle(backgroundOpacity = 0.35f, cornerRadiusRatio = 0.12f, shadowEnabled = true),
                ),
                OverlayWidgetConfig(
                    id = "w_pace",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.PACE,
                    centerX = 0.36f,
                    centerY = 0.84f,
                    widthRatio = 0.26f,
                    zIndex = 1,
                    smoothingWindowSec = 3f,
                    style = WidgetStyle(fontFamily = HudFontFamily.CONDENSED_SANS, fontWeight = HudFontWeight.BOLD),
                ),
                OverlayWidgetConfig(
                    id = "w_hr",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.HEART_RATE,
                    centerX = 0.61f,
                    centerY = 0.84f,
                    widthRatio = 0.24f,
                    zIndex = 2,
                    smoothingWindowSec = 1f,
                    style = WidgetStyle(accentColorArgb = 0xFFFF5A1F),
                ),
                OverlayWidgetConfig(
                    id = "w_dist",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.DISTANCE,
                    centerX = 0.85f,
                    centerY = 0.84f,
                    widthRatio = 0.25f,
                    zIndex = 3,
                    smoothingWindowSec = 0f,
                    style = WidgetStyle(decimals = 2),
                ),
            ),
        ),
        HudTemplate(
            id = "preset_cockpit_arcs",
            name = "Cockpit Arcs",
            description = "Twin radial arc dials for pace and heart rate framing an elevation profile strip.",
            aspectRatioHint = CanvasAspectRatio.RATIO_16_9,
            isBuiltIn = true,
            widgets = listOf(
                OverlayWidgetConfig(
                    id = "w_dial_pace",
                    shape = WidgetShape.RADIAL_ARC,
                    metric = TelemetryMetric.PACE,
                    centerX = 0.15f,
                    centerY = 0.78f,
                    widthRatio = 0.26f,
                    zIndex = 0,
                    smoothingWindowSec = 3f,
                    style = WidgetStyle(accentColorArgb = 0xFFFF5A1F, showTicks = true, trackThicknessRatio = 0.08f),
                ),
                OverlayWidgetConfig(
                    id = "w_dial_hr",
                    shape = WidgetShape.RADIAL_ARC,
                    metric = TelemetryMetric.HEART_RATE,
                    centerX = 0.85f,
                    centerY = 0.78f,
                    widthRatio = 0.26f,
                    zIndex = 1,
                    smoothingWindowSec = 1f,
                    style = WidgetStyle(accentColorArgb = 0xFFEF4444, showTicks = true, hrZoneColorsEnabled = true),
                ),
                OverlayWidgetConfig(
                    id = "w_ele_spark",
                    shape = WidgetShape.SPARKLINE,
                    metric = TelemetryMetric.ELEVATION,
                    centerX = 0.50f,
                    centerY = 0.86f,
                    widthRatio = 0.42f,
                    zIndex = 2,
                    style = WidgetStyle(backgroundOpacity = 0.35f, cornerRadiusRatio = 0.10f, showAreaFill = true),
                ),
                OverlayWidgetConfig(
                    id = "w_dist_top",
                    shape = WidgetShape.SPLIT_BADGE,
                    metric = TelemetryMetric.DISTANCE,
                    centerX = 0.14f,
                    centerY = 0.12f,
                    widthRatio = 0.24f,
                    zIndex = 3,
                    style = WidgetStyle(backgroundOpacity = 0.55f, cornerRadiusRatio = 0.14f, decimals = 2),
                ),
            ),
        ),
        HudTemplate(
            id = "preset_reel_vertical",
            name = "Reel Vertical",
            description = "9:16 safe-zone layout keeping HUD legible above Reels, TikTok, and Shorts controls.",
            aspectRatioHint = CanvasAspectRatio.RATIO_9_16,
            isBuiltIn = true,
            widgets = listOf(
                OverlayWidgetConfig(
                    id = "w_reel_route",
                    shape = WidgetShape.ROUTE_MAP,
                    centerX = 0.22f,
                    centerY = 0.17f,
                    widthRatio = 0.26f,
                    zIndex = 0,
                    style = WidgetStyle(backgroundOpacity = 0.30f, cornerRadiusRatio = 0.12f),
                ),
                OverlayWidgetConfig(
                    id = "w_reel_dist",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.DISTANCE,
                    centerX = 0.78f,
                    centerY = 0.14f,
                    widthRatio = 0.32f,
                    zIndex = 1,
                    style = WidgetStyle(decimals = 2, fontWeight = HudFontWeight.BOLD),
                ),
                OverlayWidgetConfig(
                    id = "w_reel_pace",
                    shape = WidgetShape.SEMI_GAUGE,
                    metric = TelemetryMetric.PACE,
                    centerX = 0.28f,
                    centerY = 0.68f,
                    widthRatio = 0.36f,
                    zIndex = 2,
                    smoothingWindowSec = 3f,
                    style = WidgetStyle(accentColorArgb = 0xFFFF5A1F),
                ),
                OverlayWidgetConfig(
                    id = "w_reel_zone",
                    shape = WidgetShape.HORIZONTAL_BAR,
                    metric = TelemetryMetric.HEART_RATE,
                    centerX = 0.72f,
                    centerY = 0.69f,
                    widthRatio = 0.40f,
                    zIndex = 3,
                    smoothingWindowSec = 1f,
                    style = WidgetStyle(hrZoneColorsEnabled = true, backgroundOpacity = 0.38f, cornerRadiusRatio = 0.16f),
                ),
                OverlayWidgetConfig(
                    id = "w_reel_time",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.ELAPSED_TIME,
                    centerX = 0.50f,
                    centerY = 0.80f,
                    widthRatio = 0.30f,
                    zIndex = 4,
                    style = WidgetStyle(fontFamily = HudFontFamily.MONO, backgroundOpacity = 0.0f),
                ),
            ),
        ),
        HudTemplate(
            id = "preset_broadcast_bar",
            name = "Broadcast Bar",
            description = "Compact lower-third telemetry bar with lap badge and live route corner anchor.",
            aspectRatioHint = CanvasAspectRatio.RATIO_16_9,
            isBuiltIn = true,
            widgets = listOf(
                OverlayWidgetConfig(
                    id = "w_bc_pace",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.PACE,
                    centerX = 0.22f,
                    centerY = 0.87f,
                    widthRatio = 0.26f,
                    zIndex = 0,
                    style = WidgetStyle(backgroundOpacity = 0.72f, cornerRadiusRatio = 0.10f, borderWidthDp = 1f, borderColorArgb = 0x33FFFFFF),
                ),
                OverlayWidgetConfig(
                    id = "w_bc_hr",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.HEART_RATE,
                    centerX = 0.48f,
                    centerY = 0.87f,
                    widthRatio = 0.24f,
                    zIndex = 1,
                    style = WidgetStyle(backgroundOpacity = 0.72f, cornerRadiusRatio = 0.10f, borderWidthDp = 1f, borderColorArgb = 0x33FFFFFF),
                ),
                OverlayWidgetConfig(
                    id = "w_bc_cad",
                    shape = WidgetShape.STAT_CARD,
                    metric = TelemetryMetric.CADENCE,
                    centerX = 0.73f,
                    centerY = 0.87f,
                    widthRatio = 0.24f,
                    zIndex = 2,
                    style = WidgetStyle(backgroundOpacity = 0.72f, cornerRadiusRatio = 0.10f, borderWidthDp = 1f, borderColorArgb = 0x33FFFFFF),
                ),
                OverlayWidgetConfig(
                    id = "w_bc_split",
                    shape = WidgetShape.SPLIT_BADGE,
                    metric = TelemetryMetric.LAP_NUMBER,
                    centerX = 0.88f,
                    centerY = 0.13f,
                    widthRatio = 0.24f,
                    zIndex = 3,
                    style = WidgetStyle(backgroundOpacity = 0.70f, accentColorArgb = 0xFFFF5A1F, cornerRadiusRatio = 0.12f),
                ),
            ),
        ),
    )

    /**
     * Instantiates a template with fresh widget IDs, skipping widgets whose bound metric
     * does not actually exist in the imported telemetry file (honest data rule).
     */
    fun instantiateForTrack(
        template: HudTemplate,
        availableMetrics: Set<TelemetryMetric>,
        hasGpsRoute: Boolean,
    ): List<OverlayWidgetConfig> {
        return template.widgets.mapNotNull { widget ->
            val keep = when {
                widget.shape == WidgetShape.ROUTE_MAP -> hasGpsRoute
                widget.shape == WidgetShape.TEXT_LABEL -> true
                widget.shape == WidgetShape.SPLIT_BADGE -> {
                    TelemetryMetric.LAP_NUMBER in availableMetrics || TelemetryMetric.DISTANCE in availableMetrics
                }
                widget.metric != null -> widget.metric in availableMetrics
                else -> false
            }
            if (!keep) return@mapNotNull null
            val resolvedMetric = if (widget.shape == WidgetShape.SPLIT_BADGE && widget.metric !in availableMetrics) {
                when {
                    TelemetryMetric.LAP_NUMBER in availableMetrics -> TelemetryMetric.LAP_NUMBER
                    else -> TelemetryMetric.DISTANCE
                }
            } else {
                widget.metric
            }
            widget.copy(
                id = UUID.randomUUID().toString(),
                metric = resolvedMetric,
            )
        }
    }
}
