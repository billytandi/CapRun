package com.caprun.app.rendering.widgets

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.caprun.app.domain.model.HudFontWeight
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.telemetry.TelemetryTimeline
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.rendering.HudRenderSupport
import com.caprun.app.rendering.HudTypefaceCache

object BarAndZoneRenderer {

    fun draw(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        timeline: TelemetryTimeline,
        typefaces: HudTypefaceCache,
    ) {
        val metric = widget.metric ?: return
        val style = widget.style
        val alpha = widget.opacity.coerceIn(0f, 1f)
        val w = rect.width()
        val h = rect.height()

        HudRenderSupport.drawWidgetBacking(canvas, rect, style, alpha, h)

        val padX = w * 0.06f
        val innerW = (w - padX * 2f).coerceAtLeast(10f)
        val isHrZoneMode = (metric == TelemetryMetric.HEART_RATE || metric == TelemetryMetric.HR_ZONE) &&
            style.hrZoneColorsEnabled

        val label = (style.labelOverride?.takeIf { it.isNotBlank() } ?: metric.shortLabel).uppercase()
        val valueText = UnitFormatter.formatValue(metric, sample, style.decimals)
        val unitText = if (style.showUnit && metric.unit.isNotEmpty()) " ${metric.unit}" else ""
        val rightSummary = if (isHrZoneMode && sample.hrZoneNumber != null && metric == TelemetryMetric.HEART_RATE) {
            "Z${sample.hrZoneNumber}  $valueText$unitText"
        } else {
            "$valueText$unitText"
        }

        val headerY = rect.top + h * 0.40f
        if (style.showLabel) {
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = typefaces.get(style.fontFamily, HudFontWeight.SEMIBOLD)
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.78f)
                textSize = h * 0.25f
                letterSpacing = 0.08f
                HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, h * 0.25f, alpha)
            }
            canvas.drawText(label, rect.left + padX, headerY, labelPaint)
        }

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, style.fontWeight)
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)
            textAlign = Paint.Align.RIGHT
            fontFeatureSettings = "tnum"
            textSize = h * 0.31f
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, h * 0.31f, alpha)
        }
        canvas.drawText(rightSummary, rect.right - padX, headerY, valuePaint)

        val barTop = rect.top + h * 0.56f
        val barH = (h * 0.22f).coerceAtLeast(4f)
        val barBottom = barTop + barH
        val barR = barH / 2f

        if (isHrZoneMode) {
            val activeZone = sample.hrZoneNumber ?: 0
            val gap = w * 0.015f
            val segW = (innerW - gap * 4f) / 5f
            for (z in 1..5) {
                val left = rect.left + padX + (z - 1) * (segW + gap)
                val segRect = RectF(left, barTop, left + segW, barBottom)
                val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.FILL
                    val baseColor = HudRenderSupport.hrZoneColor(z)
                    color = if (z == activeZone) {
                        HudRenderSupport.applyAlpha(baseColor, alpha)
                    } else if (z < activeZone) {
                        HudRenderSupport.applyAlpha(baseColor, alpha * 0.45f)
                    } else {
                        HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.18f)
                    }
                }
                canvas.drawRoundRect(segRect, barR * 0.6f, barR * 0.6f, segPaint)
            }
        } else {
            val progress = HudRenderSupport.resolveNormalizedProgress(widget, sample, timeline)
            val accent = HudRenderSupport.resolveAccentColor(widget, sample)
            val trackRect = RectF(rect.left + padX, barTop, rect.right - padX, barBottom)
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.FILL
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.22f)
            }
            canvas.drawRoundRect(trackRect, barR, barR, trackPaint)

            if (progress > 0.005f) {
                val fillW = (innerW * progress).coerceAtLeast(barH)
                val fillRect = RectF(rect.left + padX, barTop, rect.left + padX + fillW, barBottom)
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.FILL
                    color = HudRenderSupport.applyAlpha(accent, alpha)
                }
                canvas.drawRoundRect(fillRect, barR, barR, fillPaint)
            }
        }
    }
}
