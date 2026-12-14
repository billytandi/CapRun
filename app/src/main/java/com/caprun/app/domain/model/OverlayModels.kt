package com.caprun.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class WidgetShape(
    val displayName: String,
    val requiresMetric: Boolean = true,
) {
    STAT_CARD("Stat Card"),
    RADIAL_ARC("Radial Arc"),
    SEMI_GAUGE("Semi Gauge"),
    HORIZONTAL_BAR("Bar / HR Zone"),
    ROUTE_MAP("Route Map", requiresMetric = false),
    SPARKLINE("Profile Chart"),
    TEXT_LABEL("Text Label", requiresMetric = false),
    SPLIT_BADGE("Split Badge", requiresMetric = false),
}

@Serializable
enum class HudFontFamily(val displayName: String) {
    CONDENSED_SANS("Condensed"),
    CLEAN_SANS("Clean Sans"),
    MONO("Mono"),
}

@Serializable
enum class HudFontWeight(val displayName: String) {
    MEDIUM("Medium"),
    SEMIBOLD("SemiBold"),
    BOLD("Bold"),
}

@Serializable
data class WidgetStyle(
    val textColorArgb: Long = 0xFFF4F4F5,
    val accentColorArgb: Long = 0xFFFF5A1F,
    val backgroundColorArgb: Long = 0xFF111113,
    val backgroundOpacity: Float = 0f,
    val borderWidthDp: Float = 0f,
    val borderColorArgb: Long = 0x80FFFFFF,
    val cornerRadiusRatio: Float = 0.16f,
    val shadowEnabled: Boolean = true,
    val fontFamily: HudFontFamily = HudFontFamily.CONDENSED_SANS,
    val fontWeight: HudFontWeight = HudFontWeight.SEMIBOLD,
    val showLabel: Boolean = true,
    val showUnit: Boolean = true,
    val decimals: Int = 0,
    val labelOverride: String? = null,
    val trackThicknessRatio: Float = 0.09f,
    val hrZoneColorsEnabled: Boolean = true,
    val showAreaFill: Boolean = true,
    val showStartFinishMarkers: Boolean = true,
    val showTicks: Boolean = true,
)

@Serializable
data class OverlayWidgetConfig(
    val id: String,
    val shape: WidgetShape,
    val metric: TelemetryMetric? = null,
    val customText: String? = null,
    val centerX: Float, // Normalized 0f..1f of canvas width
    val centerY: Float, // Normalized 0f..1f of canvas height
    val widthRatio: Float, // Normalized width relative to min(canvasW, canvasH)
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val zIndex: Int = 0,
    val smoothingWindowSec: Float = 3f,
    val visibleFromMs: Long? = null,
    val visibleToMs: Long? = null,
    val gaugeMinOverride: Double? = null,
    val gaugeMaxOverride: Double? = null,
    val style: WidgetStyle = WidgetStyle(),
) {
    fun isVisibleAt(timelineMs: Long): Boolean {
        val afterStart = visibleFromMs == null || timelineMs >= visibleFromMs
        val beforeEnd = visibleToMs == null || timelineMs <= visibleToMs
        return afterStart && beforeEnd
    }

    fun aspectRatio(): Float = when (shape) {
        WidgetShape.STAT_CARD -> 2.35f
        WidgetShape.RADIAL_ARC -> 1.0f
        WidgetShape.SEMI_GAUGE -> 1.55f
        WidgetShape.HORIZONTAL_BAR -> 3.8f
        WidgetShape.ROUTE_MAP -> 1.0f
        WidgetShape.SPARKLINE -> 3.1f
        WidgetShape.TEXT_LABEL -> 3.2f
        WidgetShape.SPLIT_BADGE -> 2.65f
    }
}

@Serializable
data class HudTemplate(
    val id: String,
    val name: String,
    val description: String,
    val aspectRatioHint: CanvasAspectRatio = CanvasAspectRatio.SOURCE,
    val isBuiltIn: Boolean = false,
    val createdAtMs: Long = 0L,
    val widgets: List<OverlayWidgetConfig>,
)
