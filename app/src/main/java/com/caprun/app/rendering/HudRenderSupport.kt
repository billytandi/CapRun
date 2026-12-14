package com.caprun.app.rendering

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.model.WidgetStyle
import com.caprun.app.domain.telemetry.TelemetryTimeline

object HudRenderSupport {

    // HR zone semantic ramp used strictly inside HR Zone / HR gauge overlays.
    fun hrZoneColor(zoneNumber: Int?): Int = when (zoneNumber) {
        1 -> 0xFF60A5FA.toInt()
        2 -> 0xFF34D399.toInt()
        3 -> 0xFFFBBF24.toInt()
        4 -> 0xFFFF7A1F.toInt()
        5 -> 0xFFEF4444.toInt()
        else -> 0xFF94949E.toInt()
    }

    fun applyAlpha(argb: Int, factor: Float): Int {
        val a = (Color.alpha(argb) * factor.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    fun drawWidgetBacking(
        canvas: Canvas,
        rect: RectF,
        style: WidgetStyle,
        alphaFactor: Float,
        minSide: Float,
    ) {
        val radius = minSide * style.cornerRadiusRatio.coerceIn(0f, 0.5f)
        if (style.backgroundOpacity > 0.01f) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.FILL
                val bg = style.backgroundColorArgb.toInt()
                color = Color.argb(
                    (255 * style.backgroundOpacity.coerceIn(0f, 1f) * alphaFactor).toInt().coerceIn(0, 255),
                    Color.red(bg),
                    Color.green(bg),
                    Color.blue(bg),
                )
            }
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
        }
        if (style.borderWidthDp > 0.1f) {
            val strokePx = (minSide * 0.012f * style.borderWidthDp).coerceAtLeast(1f)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = applyAlpha(style.borderColorArgb.toInt(), alphaFactor)
            }
            val inset = strokePx / 2f
            canvas.drawRoundRect(
                RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset),
                radius,
                radius,
                borderPaint,
            )
        }
    }

    fun configureShadow(paint: Paint, enabled: Boolean, unitPx: Float, alphaFactor: Float) {
        if (enabled) {
            val shadowColor = Color.argb((190 * alphaFactor).toInt().coerceIn(0, 255), 0, 0, 0)
            paint.setShadowLayer(unitPx * 0.12f, 0f, unitPx * 0.045f, shadowColor)
        } else {
            paint.clearShadowLayer()
        }
    }

    fun resolveNormalizedProgress(
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        timeline: TelemetryTimeline,
    ): Float {
        val metric = widget.metric ?: return 0f
        val value = sample.numericValue(metric) ?: return 0f
        val bounds = timeline.track.metricBounds[metric]
        val minVal = widget.gaugeMinOverride ?: when (metric) {
            TelemetryMetric.HR_ZONE -> 1.0
            TelemetryMetric.HEART_RATE -> (bounds?.min ?: 90.0).coerceAtMost(100.0)
            TelemetryMetric.CADENCE -> (bounds?.min ?: 130.0).coerceAtMost(140.0)
            TelemetryMetric.GRADE -> -15.0
            else -> bounds?.min ?: 0.0
        }
        val maxVal = widget.gaugeMaxOverride ?: when (metric) {
            TelemetryMetric.HR_ZONE -> 5.9
            TelemetryMetric.HEART_RATE -> (bounds?.max ?: 190.0).coerceAtLeast(minVal + 30.0)
            TelemetryMetric.CADENCE -> (bounds?.max ?: 195.0).coerceAtLeast(minVal + 20.0)
            TelemetryMetric.GRADE -> 15.0
            else -> (bounds?.max ?: (minVal + 1.0)).coerceAtLeast(minVal + 0.1)
        }
        val span = (maxVal - minVal).coerceAtLeast(1e-4)
        val raw = ((value - minVal) / span).toFloat().coerceIn(0f, 1f)
        // Faster running pace has lower sec/km, so invert so faster fills forward.
        return if (metric == TelemetryMetric.PACE || metric == TelemetryMetric.LAP_PACE) {
            1f - raw
        } else {
            raw
        }
    }

    fun resolveAccentColor(widget: OverlayWidgetConfig, sample: TelemetrySample): Int {
        val metric = widget.metric
        val isHr = metric == TelemetryMetric.HEART_RATE || metric == TelemetryMetric.HR_ZONE
        return if (isHr && widget.style.hrZoneColorsEnabled && sample.hrZoneNumber != null) {
            hrZoneColor(sample.hrZoneNumber)
        } else {
            widget.style.accentColorArgb.toInt()
        }
    }
}
