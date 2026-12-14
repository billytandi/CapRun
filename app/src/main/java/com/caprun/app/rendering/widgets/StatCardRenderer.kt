package com.caprun.app.rendering.widgets

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.caprun.app.domain.model.HudFontWeight
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.domain.telemetry.UnitFormatter
import com.caprun.app.rendering.HudRenderSupport
import com.caprun.app.rendering.HudTypefaceCache

object StatCardRenderer {

    fun draw(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        typefaces: HudTypefaceCache,
    ) {
        val metric = widget.metric ?: return
        val style = widget.style
        val alpha = widget.opacity.coerceIn(0f, 1f)
        val h = rect.height()
        val w = rect.width()

        HudRenderSupport.drawWidgetBacking(canvas, rect, style, alpha, h)

        val label = (style.labelOverride?.takeIf { it.isNotBlank() } ?: metric.shortLabel).uppercase()
        val valueText = UnitFormatter.formatValue(metric, sample, style.decimals)
        val unitText = if (style.showUnit && metric.unit.isNotEmpty()) metric.unit else ""

        val padX = w * 0.08f
        val contentLeft = rect.left + padX
        val accentColor = HudRenderSupport.resolveAccentColor(widget, sample)
        val textColor = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)

        // Small precision accent tick on the left edge when transparent or backed.
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = HudRenderSupport.applyAlpha(accentColor, alpha)
        }
        val tickW = (w * 0.018f).coerceAtLeast(2f)
        val tickTop = rect.top + h * 0.22f
        val tickBottom = rect.bottom - h * 0.22f
        canvas.drawRoundRect(
            RectF(contentLeft, tickTop, contentLeft + tickW, tickBottom),
            tickW / 2f,
            tickW / 2f,
            tickPaint,
        )

        val textStart = contentLeft + tickW + w * 0.045f

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, HudFontWeight.SEMIBOLD)
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.78f)
            textSize = h * 0.20f
            letterSpacing = 0.08f
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, h * 0.20f, alpha)
        }

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, style.fontWeight)
            color = textColor
            fontFeatureSettings = "tnum"
            textSize = h * if (style.showLabel) 0.56f else 0.70f
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, h * 0.56f, alpha)
        }

        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaces.get(style.fontFamily, HudFontWeight.MEDIUM)
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.72f)
            textSize = h * 0.23f
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, h * 0.23f, alpha)
        }

        // Fit value+unit width inside available card space.
        val availW = (rect.right - padX - textStart).coerceAtLeast(10f)
        val measuredUnitW = if (unitText.isNotEmpty()) unitPaint.measureText(unitText) + w * 0.025f else 0f
        val measuredValW = valuePaint.measureText(valueText)
        if (measuredValW + measuredUnitW > availW) {
            val scale = (availW / (measuredValW + measuredUnitW)).coerceIn(0.45f, 1f)
            valuePaint.textSize *= scale
            unitPaint.textSize *= scale
        }

        val baselineValue = if (style.showLabel) {
            canvas.drawText(label, textStart, rect.top + h * 0.31f, labelPaint)
            rect.bottom - h * 0.16f
        } else {
            val fm = valuePaint.fontMetrics
            rect.centerY() - (fm.ascent + fm.descent) / 2f
        }

        canvas.drawText(valueText, textStart, baselineValue, valuePaint)
        if (unitText.isNotEmpty()) {
            val vx = textStart + valuePaint.measureText(valueText) + w * 0.022f
            canvas.drawText(unitText, vx, baselineValue, unitPaint)
        }
    }
}
