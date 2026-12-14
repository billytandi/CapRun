package com.caprun.app.rendering.widgets

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.caprun.app.domain.model.HudFontWeight
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetryMetric
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.rendering.HudRenderSupport
import com.caprun.app.rendering.HudTypefaceCache

object SparklineRenderer {

    fun draw(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        series: List<Pair<Float, Double>>,
        typefaces: HudTypefaceCache,
    ) {
        val metric = widget.metric ?: return
        if (series.size < 2) return
        val style = widget.style
        val alpha = widget.opacity.coerceIn(0f, 1f)
        val w = rect.width()
        val h = rect.height()

        HudRenderSupport.drawWidgetBacking(canvas, rect, style, alpha, h)

        val padX = w * 0.055f
        val chartTop = rect.top + h * if (style.showLabel) 0.34f else 0.16f
        val chartBottom = rect.bottom - h * 0.14f
        val chartW = (w - padX * 2f).coerceAtLeast(10f)
        val chartH = (chartBottom - chartTop).coerceAtLeast(8f)

        val values = series.map { it.second }
        val rawMin = values.min()
        val rawMax = values.max()
        val span = (rawMax - rawMin).coerceAtLeast(0.5)
        val invert = metric == TelemetryMetric.PACE || metric == TelemetryMetric.LAP_PACE

        fun mapY(v: Double): Float {
            val norm = ((v - rawMin) / span).toFloat().coerceIn(0f, 1f)
            val displayNorm = if (invert) 1f - norm else norm
            return chartBottom - displayNorm * chartH
        }

        val accent = HudRenderSupport.resolveAccentColor(widget, sample)
        val progressX = sample.progressFraction.coerceIn(0f, 1f)

        if (style.showLabel) {
            val label = (style.labelOverride?.takeIf { it.isNotBlank() } ?: metric.shortLabel).uppercase()
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = typefaces.get(style.fontFamily, HudFontWeight.SEMIBOLD)
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.78f)
                textSize = h * 0.18f
                letterSpacing = 0.08f
            }
            canvas.drawText(label, rect.left + padX, rect.top + h * 0.24f, labelPaint)

            val valueText = UnitFormatter.formatValue(metric, sample, style.decimals) +
                if (style.showUnit && metric.unit.isNotEmpty()) " ${metric.unit}" else ""
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = typefaces.get(style.fontFamily, style.fontWeight)
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)
                textAlign = Paint.Align.RIGHT
                fontFeatureSettings = "tnum"
                textSize = h * 0.21f
            }
            canvas.drawText(valueText, rect.right - padX, rect.top + h * 0.24f, valuePaint)
        }

        val fullPath = Path()
        val areaPath = Path()
        val activePath = Path()
        var activeStarted = false
        var cursorX = rect.left + padX
        var cursorY = chartBottom

        for (i in series.indices) {
            val (nx, v) = series[i]
            val px = rect.left + padX + nx * chartW
            val py = mapY(v)
            if (i == 0) {
                fullPath.moveTo(px, py)
                areaPath.moveTo(px, chartBottom)
                areaPath.lineTo(px, py)
            } else {
                fullPath.lineTo(px, py)
                areaPath.lineTo(px, py)
            }
            if (nx <= progressX) {
                if (!activeStarted) {
                    activePath.moveTo(px, py)
                    activeStarted = true
                } else {
                    activePath.lineTo(px, py)
                }
                cursorX = px
                cursorY = py
            }
        }
        val lastX = rect.left + padX + series.last().first * chartW
        areaPath.lineTo(lastX, chartBottom)
        areaPath.close()

        if (style.showAreaFill) {
            val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.FILL
                color = HudRenderSupport.applyAlpha(accent, alpha * 0.16f)
            }
            canvas.drawPath(areaPath, areaPaint)
        }

        val strokeW = (h * 0.032f).coerceAtLeast(1.8f)
        val dimLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.36f)
        }
        canvas.drawPath(fullPath, dimLine)

        if (activeStarted) {
            val activeLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = strokeW * 1.25f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = HudRenderSupport.applyAlpha(accent, alpha)
            }
            canvas.drawPath(activePath, activeLine)
        }

        val playheadLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = (strokeW * 0.6f).coerceAtLeast(1f)
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.45f)
        }
        canvas.drawLine(cursorX, chartTop, cursorX, chartBottom, playheadLine)

        val dotR = strokeW * 1.75f
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = HudRenderSupport.applyAlpha(Color.WHITE, alpha)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = HudRenderSupport.applyAlpha(accent, alpha)
        }
        canvas.drawCircle(cursorX, cursorY, dotR, ringPaint)
        canvas.drawCircle(cursorX, cursorY, dotR * 0.62f, dotPaint)
    }
}
