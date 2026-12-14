package com.caprun.app.rendering.widgets

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.caprun.app.domain.model.HudFontWeight
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.rendering.HudRenderSupport
import com.caprun.app.rendering.HudTypefaceCache

object TextAndSplitRenderer {

    fun drawTextLabel(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        typefaces: HudTypefaceCache,
    ) {
        val style = widget.style
        val alpha = widget.opacity.coerceIn(0f, 1f)
        val h = rect.height()
        val w = rect.width()

        HudRenderSupport.drawWidgetBacking(canvas, rect, style, alpha, h)

        val content = widget.customText?.takeIf { it.isNotBlank() }
            ?: style.labelOverride?.takeIf { it.isNotBlank() }
            ?: "RACE TITLE"

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, style.fontWeight)
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)
            textAlign = Paint.Align.CENTER
            textSize = h * 0.50f
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, h * 0.45f, alpha)
        }
        val availW = w * 0.88f
        val measured = paint.measureText(content)
        if (measured > availW) {
            paint.textSize *= (availW / measured).coerceIn(0.35f, 1f)
        }
        val fm = paint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(content, rect.centerX(), baseline, paint)
    }

    fun drawSplitBadge(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        typefaces: HudTypefaceCache,
    ) {
        val style = widget.style
        val alpha = widget.opacity.coerceIn(0f, 1f)
        val h = rect.height()
        val w = rect.width()
        val metric = widget.metric ?: TelemetryMetric.LAP_NUMBER

        HudRenderSupport.drawWidgetBacking(canvas, rect, style, alpha, h)

        val accent = HudRenderSupport.resolveAccentColor(widget, sample)
        val pillW = w * 0.34f
        val pillRect = RectF(rect.left + h * 0.14f, rect.top + h * 0.16f, rect.left + pillW, rect.bottom - h * 0.16f)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = HudRenderSupport.applyAlpha(accent, alpha)
        }
        canvas.drawRoundRect(pillRect, h * 0.14f, h * 0.14f, pillPaint)

        val tagText = when (metric) {
            TelemetryMetric.LAP_NUMBER -> "L${sample.lapNumber ?: 1}"
            TelemetryMetric.HR_ZONE -> "Z${sample.hrZoneNumber ?: "-"}"
            else -> metric.shortLabel.take(4)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, HudFontWeight.BOLD)
            color = HudRenderSupport.applyAlpha(0xFF111113.toInt(), alpha)
            textAlign = Paint.Align.CENTER
            textSize = h * 0.34f
            fontFeatureSettings = "tnum"
        }
        val tfm = tagPaint.fontMetrics
        canvas.drawText(tagText, pillRect.centerX(), pillRect.centerY() - (tfm.ascent + tfm.descent) / 2f, tagPaint)

        val rightText = if (metric == TelemetryMetric.LAP_NUMBER) {
            val paceStr = UnitFormatter.formatPace(sample.lapPaceSecPerKm ?: sample.paceSecPerKm)
            if (style.showUnit) "$paceStr /km" else paceStr
        } else {
            val v = UnitFormatter.formatValue(metric, sample, style.decimals)
            if (style.showUnit && metric.unit.isNotEmpty()) "$v ${metric.unit}" else v
        }

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, style.fontWeight)
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)
            textAlign = Paint.Align.CENTER
            fontFeatureSettings = "tnum"
            textSize = h * 0.38f
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, h * 0.36f, alpha)
        }
        val rightCenterX = (pillRect.right + rect.right) / 2f
        val availW = (rect.right - pillRect.right) * 0.88f
        val vw = valuePaint.measureText(rightText)
        if (vw > availW) valuePaint.textSize *= (availW / vw).coerceIn(0.45f, 1f)
        val vfm = valuePaint.fontMetrics
        canvas.drawText(rightText, rightCenterX, rect.centerY() - (vfm.ascent + vfm.descent) / 2f, valuePaint)
    }
}
