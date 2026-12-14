package com.caprun.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.StaticOverlaySettings
import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.domain.sync.SegmentTimelineLookup
import com.caprun.app.domain.telemetry.TelemetryTimeline
import com.caprun.app.rendering.HudCanvasRenderer

/**
 * Dynamic Media3 BitmapOverlay reusing a single ARGB_8888 Bitmap and Canvas
 * across all exported frames, with 10 Hz quantized redraw caching to keep
 * memory flat and exports fast on long HD/4K timelines.
 */
@UnstableApi
class HudBitmapOverlay(
    context: Context,
    private val outputWidth: Int,
    private val outputHeight: Int,
    private val widgets: List<OverlayWidgetConfig>,
    private val timeline: TelemetryTimeline,
    private val segmentLookup: SegmentTimelineLookup,
    private val hrZones: HrZoneThresholds,
) : BitmapOverlay() {

    private val renderer = HudCanvasRenderer(context.applicationContext, timeline)
    private val workingBitmap: Bitmap = Bitmap.createBitmap(
        outputWidth.coerceAtLeast(16),
        outputHeight.coerceAtLeast(16),
        Bitmap.Config.ARGB_8888,
    )
    private val workingCanvas = Canvas(workingBitmap)
    private var lastCacheKey: Long = Long.MIN_VALUE
    private var lastVisibilityMask: Int = -1

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val resolved = segmentLookup.lookup(presentationTimeUs)
        val telemetryEpochMs = resolved?.telemetryEpochMs ?: timeline.track.startEpochMs
        val videoTimelineMs = resolved?.videoTimelineMs ?: (presentationTimeUs / 1000L)

        // Quantize to 100 ms buckets (10 Hz smooth route dot/gauge motion, zero redundant redraws).
        val cacheKey = telemetryEpochMs / 100L
        var visMask = 0
        for (i in widgets.indices) {
            if (i < 31 && widgets[i].isVisibleAt(videoTimelineMs)) {
                visMask = visMask or (1 shl i)
            }
        }

        if (cacheKey != lastCacheKey || visMask != lastVisibilityMask) {
            workingCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            renderer.drawFrame(
                canvas = workingCanvas,
                canvasW = workingBitmap.width,
                canvasH = workingBitmap.height,
                widgets = widgets,
                telemetryEpochMs = telemetryEpochMs,
                videoTimelineMs = videoTimelineMs,
                hrZones = hrZones,
            )
            lastCacheKey = cacheKey
            lastVisibilityMask = visMask
        }
        return workingBitmap
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        return StaticOverlaySettings.Builder().build()
    }

    override fun release() {
        super.release()
        if (!workingBitmap.isRecycled) {
            workingBitmap.recycle()
        }
    }
}
