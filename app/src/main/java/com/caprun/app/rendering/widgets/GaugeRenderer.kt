package com.caprun.app.rendering.widgets

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.caprun.app.domain.model.HudFontWeight
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.telemetry.TelemetryTimeline
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.rendering.HudRenderSupport
import com.caprun.app.rendering.HudTypefaceCache
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object GaugeRenderer {

    fun drawRadialArc(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        timeline: TelemetryTimeline,
        typefaces: HudTypefaceCache,
    ) {
        drawDial(canvas, rect, widget, sample, timeline, typefaces, startAngle = 135f, sweepTotal = 270f)
    }

    fun drawSemiGauge(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        timeline: TelemetryTimeline,
        typefaces: HudTypefaceCache,
    ) {
        drawDial(canvas, rect, widget, sample, timeline, typefaces, startAngle = 180f, sweepTotal = 180f)
    }

    private fun drawDial(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        timeline: TelemetryTimeline,
        typefaces: HudTypefaceCache,
        startAngle: Float,
        sweepTotal: Float,
    ) {
        val metric = widget.metric ?: return
        val style = widget.style
        val alpha = widget.opacity.coerceIn(0f, 1f)
        val isSemi = sweepTotal < 200f
        val minSide = min(rect.width(), rect.height())

        if (style.backgroundOpacity > 0.01f || style.borderWidthDp > 0.1f) {
            HudRenderSupport.drawWidgetBacking(canvas, rect, style, alpha, minSide)
        }

        val cx = rect.centerX()
        val cy = if (isSemi) rect.bottom - rect.height() * 0.18f else rect.centerY()
        val radius = if (isSemi) {
            min(rect.width() * 0.44f, rect.height() * 0.72f)
        } else {
            minSide * 0.42f
        }
        val strokeW = (radius * style.trackThicknessRatio.coerceIn(0.05f, 0.22f) * 1.6f).coerceAtLeast(3f)
        val arcRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        val progress = HudRenderSupport.resolveNormalizedProgress(widget, sample, timeline)
        val accent = HudRenderSupport.resolveAccentColor(widget, sample)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.32f)
        }
        canvas.drawArc(arcRect, startAngle, sweepTotal, false, trackPaint)

        if (style.showTicks) {
            val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = (strokeW * 0.26f).coerceAtLeast(1.2f)
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.42f)
            }
            val tickCount = if (isSemi) 6 else 8
            val innerR = radius - strokeW * 1.15f
            val outerR = radius - strokeW * 0.65f
            for (i in 0..tickCount) {
                val deg = startAngle + (sweepTotal * i / tickCount)
                val rad = Math.toRadians(deg.toDouble())
                val x1 = (cx + cos(rad) * innerR).toFloat()
                val y1 = (cy + sin(rad) * innerR).toFloat()
                val x2 = (cx + cos(rad) * outerR).toFloat()
                val y2 = (cy + sin(rad) * outerR).toFloat()
                canvas.drawLine(x1, y1, x2, y2, tickPaint)
            }
        }

        if (progress > 0.005f) {
            val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.ROUND
                color = HudRenderSupport.applyAlpha(accent, alpha)
                HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, strokeW, alpha)
            }
            canvas.drawArc(arcRect, startAngle, sweepTotal * progress, false, activePaint)

            // Crisp indicator bead at end of arc.
            val tipRad = Math.toRadians((startAngle + sweepTotal * progress).toDouble())
            val tx = (cx + cos(tipRad) * radius).toFloat()
            val ty = (cy + sin(tipRad) * radius).toFloat()
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.FILL
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)
            }
            canvas.drawCircle(tx, ty, strokeW * 0.45f, dotPaint)
        }

        val valueText = UnitFormatter.formatValue(metric, sample, style.decimals)
        val unitText = if (style.showUnit) metric.unit else ""
        val labelText = (style.labelOverride?.takeIf { it.isNotBlank() } ?: metric.shortLabel).uppercase()

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, style.fontWeight)
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)
            textAlign = Paint.Align.CENTER
            fontFeatureSettings = "tnum"
            textSize = radius * (if (isSemi) 0.56f else 0.52f)
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, radius * 0.5f, alpha)
        }
        val maxTextW = radius * 1.38f
        val vw = valuePaint.measureText(valueText)
        if (vw > maxTextW) valuePaint.textSize *= (maxTextW / vw).coerceIn(0.45f, 1f)

        val valueY = if (isSemi) cy - radius * 0.14f else cy + valuePaint.textSize * 0.18f
        canvas.drawText(valueText, cx, valueY, valuePaint)

        if (style.showLabel) {
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = typefaces.get(style.fontFamily, HudFontWeight.SEMIBOLD)
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.72f)
                textAlign = Paint.Align.CENTER
                textSize = radius * 0.20f
                letterSpacing = 0.08f
                HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, radius * 0.2f, alpha)
            }
            val labelY = if (isSemi) valueY - valuePaint.textSize * 0.88f else valueY - valuePaint.textSize * 0.86f
            canvas.drawText(labelText, cx, labelY, labelPaint)
        }

        if (unitText.isNotEmpty()) {
            val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = typefaces.get(style.fontFamily, HudFontWeight.MEDIUM)
                color = HudRenderSupport.applyAlpha(accent, alpha)
                textAlign = Paint.Align.CENTER
                textSize = radius * 0.21f
                HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, radius * 0.2f, alpha)
            }
            val unitY = if (isSemi) cy + radius * 0.10f else valueY + radius * 0.29f
            canvas.drawText(unitText, cx, unitY, unitPaint)
        }
    }
}
