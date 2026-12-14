package com.caprun.app.rendering

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.model.WidgetShape
import com.caprun.app.domain.telemetry.TelemetryTimeline
import com.caprun.app.rendering.widgets.BarAndZoneRenderer
import com.caprun.app.rendering.widgets.GaugeRenderer
import com.caprun.app.rendering.widgets.RouteMapRenderer
import com.caprun.app.rendering.widgets.SparklineRenderer
import com.caprun.app.rendering.widgets.StatCardRenderer
import com.caprun.app.rendering.widgets.TextAndSplitRenderer
import kotlin.math.min

class HudCanvasRenderer(
    context: Context,
    private val timeline: TelemetryTimeline,
) {
    private val typefaces = HudTypefaceCache(context)
    private val routeProjection: RouteProjection? = RouteProjection.fromTrack(timeline.track.points)
    private val sparklineCache = mutableMapOf<TelemetryMetric, List<Pair<Float, Double>>>()

    fun widgetBounds(widget: OverlayWidgetConfig, canvasW: Float, canvasH: Float): RectF {
        val ref = min(canvasW, canvasH)
        val w = (ref * widget.widthRatio.coerceIn(0.08f, 1.4f)).coerceAtLeast(24f)
        val h = (w / widget.aspectRatio()).coerceAtLeast(18f)
        val cx = widget.centerX * canvasW
        val cy = widget.centerY * canvasH
        return RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
    }

    fun drawFrame(
        canvas: Canvas,
        canvasW: Int,
        canvasH: Int,
        widgets: List<OverlayWidgetConfig>,
        telemetryEpochMs: Long,
        videoTimelineMs: Long,
        hrZones: HrZoneThresholds,
    ) {
        if (widgets.isEmpty() || canvasW <= 0 || canvasH <= 0) return

        val sorted = widgets.sortedBy { it.zIndex }
        val sampleCache = mutableMapOf<Float, TelemetrySample>()

        for (widget in sorted) {
            if (!widget.isVisibleAt(videoTimelineMs)) continue
            val smoothKey = widget.smoothingWindowSec
            val sample = sampleCache.getOrPut(smoothKey) {
                timeline.sampleAt(
                    epochMs = telemetryEpochMs,
                    smoothingWindowSec = smoothKey,
                    hrZones = hrZones,
                )
            }

            val rect = widgetBounds(widget, canvasW.toFloat(), canvasH.toFloat())
            canvas.save()
            if (widget.rotationDegrees != 0f) {
                canvas.rotate(widget.rotationDegrees, rect.centerX(), rect.centerY())
            }
            when (widget.shape) {
                WidgetShape.STAT_CARD ->
                    StatCardRenderer.draw(canvas, rect, widget, sample, typefaces)
                WidgetShape.RADIAL_ARC ->
                    GaugeRenderer.drawRadialArc(canvas, rect, widget, sample, timeline, typefaces)
                WidgetShape.SEMI_GAUGE ->
                    GaugeRenderer.drawSemiGauge(canvas, rect, widget, sample, timeline, typefaces)
                WidgetShape.HORIZONTAL_BAR ->
                    BarAndZoneRenderer.draw(canvas, rect, widget, sample, timeline, typefaces)
                WidgetShape.ROUTE_MAP ->
                    RouteMapRenderer.draw(canvas, rect, widget, sample, routeProjection)
                WidgetShape.SPARKLINE -> {
                    val m = widget.metric
                    if (m != null) {
                        val series = sparklineCache.getOrPut(m) { timeline.sparklineSeries(m) }
                        SparklineRenderer.draw(canvas, rect, widget, sample, series, typefaces)
                    }
                }
                WidgetShape.TEXT_LABEL ->
                    TextAndSplitRenderer.drawTextLabel(canvas, rect, widget, typefaces)
                WidgetShape.SPLIT_BADGE ->
                    TextAndSplitRenderer.drawSplitBadge(canvas, rect, widget, sample, typefaces)
            }
            canvas.restore()
        }
    }
}
