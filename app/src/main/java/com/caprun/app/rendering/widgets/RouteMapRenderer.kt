package com.caprun.app.rendering.widgets

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.model.TelemetrySample
import com.caprun.app.rendering.HudRenderSupport
import com.caprun.app.rendering.RouteProjection
import kotlin.math.min

object RouteMapRenderer {

    fun draw(
        canvas: Canvas,
        rect: RectF,
        widget: OverlayWidgetConfig,
        sample: TelemetrySample,
        projection: RouteProjection?,
    ) {
        if (projection == null || projection.normalizedPoints.size < 2) return
        val style = widget.style
        val alpha = widget.opacity.coerceIn(0f, 1f)
        val minSide = min(rect.width(), rect.height())

        HudRenderSupport.drawWidgetBacking(canvas, rect, style, alpha, minSide)

        val pts = projection.normalizedPoints
        val fullPath = Path()
        pts.forEachIndexed { idx, p ->
            val sx = rect.left + p.x * rect.width()
            val sy = rect.top + p.y * rect.height()
            if (idx == 0) fullPath.moveTo(sx, sy) else fullPath.lineTo(sx, sy)
        }

        val strokeW = (minSide * 0.032f).coerceAtLeast(2.2f)
        val bgTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha * 0.34f)
            HudRenderSupport.configureShadow(this, style.shadowEnabled && style.backgroundOpacity < 0.2f, strokeW * 1.4f, alpha)
        }
        canvas.drawPath(fullPath, bgTrackPaint)

        // Highlight traveled portion of route up to current playback progress.
        val doneCount = (pts.size * sample.progressFraction.coerceIn(0f, 1f)).toInt().coerceIn(0, pts.lastIndex)
        if (doneCount >= 1) {
            val donePath = Path()
            for (i in 0..doneCount) {
                val p = pts[i]
                val sx = rect.left + p.x * rect.width()
                val sy = rect.top + p.y * rect.height()
                if (i == 0) donePath.moveTo(sx, sy) else donePath.lineTo(sx, sy)
            }
            val donePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = strokeW * 1.15f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = HudRenderSupport.applyAlpha(style.accentColorArgb.toInt(), alpha)
            }
            canvas.drawPath(donePath, donePaint)
        }

        if (style.showStartFinishMarkers) {
            val start = pts.first()
            val finish = pts.last()
            val markerR = strokeW * 1.15f
            val startPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.FILL
                color = HudRenderSupport.applyAlpha(0xFF6EE7B7.toInt(), alpha)
            }
            val finishOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = strokeW * 0.65f
                color = HudRenderSupport.applyAlpha(style.textColorArgb.toInt(), alpha)
            }
            canvas.drawCircle(rect.left + start.x * rect.width(), rect.top + start.y * rect.height(), markerR, startPaint)
            canvas.drawCircle(rect.left + finish.x * rect.width(), rect.top + finish.y * rect.height(), markerR * 1.1f, finishOuter)
        }

        val runner = if (sample.lat != null && sample.lon != null) {
            projection.project(sample.lat, sample.lon)
        } else {
            pts[doneCount]
        }
        val rx = rect.left + runner.x * rect.width()
        val ry = rect.top + runner.y * rect.height()
        val dotR = strokeW * 1.95f

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = HudRenderSupport.applyAlpha(Color.WHITE, alpha)
            HudRenderSupport.configureShadow(this, true, dotR, alpha)
        }
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = HudRenderSupport.applyAlpha(style.accentColorArgb.toInt(), alpha)
        }
        canvas.drawCircle(rx, ry, dotR, ringPaint)
        canvas.drawCircle(rx, ry, dotR * 0.64f, corePaint)
    }
}
