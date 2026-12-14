package com.caprun.app.media

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.ExportCodec
import com.caprun.app.domain.model.ExportFrameRate
import com.caprun.app.domain.model.ExportQuality
import com.caprun.app.domain.model.ExportResolution
import com.caprun.app.domain.model.ExportSettings
import com.caprun.app.domain.model.VideoClip
import kotlin.math.roundToInt

data class CodecSupportReport(
    val supports1080pAvc30: Boolean,
    val supports1080pAvc60: Boolean,
    val supports4kAvc30: Boolean,
    val supports4kAvc60: Boolean,
    val supportsHevc: Boolean,
    val supports4kHevc30: Boolean,
    val supports4kHevc60: Boolean,
) {
    fun supports(resolution: ExportResolution, codec: ExportCodec, fps: ExportFrameRate): Boolean {
        return when (resolution) {
            ExportResolution.SOURCE, ExportResolution.HD_1080P -> when (codec) {
                ExportCodec.H264 -> if (fps == ExportFrameRate.FPS_60) supports1080pAvc60 else supports1080pAvc30
                ExportCodec.HEVC -> supportsHevc
            }
            ExportResolution.UHD_4K -> when (codec) {
                ExportCodec.H264 -> if (fps == ExportFrameRate.FPS_60) supports4kAvc60 else supports4kAvc30
                ExportCodec.HEVC -> if (fps == ExportFrameRate.FPS_60) supports4kHevc60 else supports4kHevc30
            }
        }
    }
}

object CodecCapabilities {

    fun probe(): CodecSupportReport {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        fun canEncode(mime: String, width: Int, height: Int, fps: Double): Boolean {
            return list.any { info ->
                if (!info.isEncoder) return@any false
                if (info.supportedTypes.none { it.equals(mime, ignoreCase = true) }) return@any false
                runCatching {
                    val caps = info.getCapabilitiesForType(mime).videoCapabilities ?: return@runCatching false
                    caps.areSizeAndRateSupported(width, height, fps) ||
                        caps.areSizeAndRateSupported(height, width, fps)
                }.getOrDefault(false)
            }
        }

        return CodecSupportReport(
            supports1080pAvc30 = canEncode(ExportCodec.H264.mimeType, 1920, 1080, 30.0),
            supports1080pAvc60 = canEncode(ExportCodec.H264.mimeType, 1920, 1080, 60.0),
            supports4kAvc30 = canEncode(ExportCodec.H264.mimeType, 3840, 2160, 30.0),
            supports4kAvc60 = canEncode(ExportCodec.H264.mimeType, 3840, 2160, 60.0),
            supportsHevc = canEncode(ExportCodec.HEVC.mimeType, 1920, 1080, 30.0),
            supports4kHevc30 = canEncode(ExportCodec.HEVC.mimeType, 3840, 2160, 30.0),
            supports4kHevc60 = canEncode(ExportCodec.HEVC.mimeType, 3840, 2160, 60.0),
        )
    }

    fun computeOutputDimensions(
        firstClip: VideoClip?,
        aspectRatio: CanvasAspectRatio,
        resolution: ExportResolution,
    ): Pair<Int, Int> {
        val srcW = (firstClip?.effectiveWidth ?: 1920).coerceAtLeast(2)
        val srcH = (firstClip?.effectiveHeight ?: 1080).coerceAtLeast(2)

        val ratioW: Float
        val ratioH: Float
        if (aspectRatio.ratioWidth != null && aspectRatio.ratioHeight != null) {
            ratioW = aspectRatio.ratioWidth.toFloat()
            ratioH = aspectRatio.ratioHeight.toFloat()
        } else {
            ratioW = srcW.toFloat()
            ratioH = srcH.toFloat()
        }

        val targetShort = resolution.shortSidePx ?: minOf(srcW, srcH)
        val isLandscape = ratioW >= ratioH
        val outW: Int
        val outH: Int
        if (isLandscape) {
            outH = targetShort
            outW = (targetShort * (ratioW / ratioH)).roundToInt()
        } else {
            outW = targetShort
            outH = (targetShort * (ratioH / ratioW)).roundToInt()
        }

        // H.264 / HEVC hardware encoders require even dimensions.
        return makeEven(outW.coerceAtLeast(256)) to makeEven(outH.coerceAtLeast(256))
    }

    fun estimateBitrateBps(
        width: Int,
        height: Int,
        settings: ExportSettings,
    ): Int {
        val pixels = width.toLong() * height.toLong()
        val baseBps = when {
            pixels >= 3840L * 2000L -> if (settings.frameRate == ExportFrameRate.FPS_60) 50_000_000 else 35_000_000
            pixels >= 1920L * 1000L -> if (settings.frameRate == ExportFrameRate.FPS_60) 18_000_000 else 12_000_000
            else -> if (settings.frameRate == ExportFrameRate.FPS_60) 10_000_000 else 7_000_000
        }
        val codecFactor = if (settings.codec == ExportCodec.HEVC) 0.72f else 1.0f
        return (baseBps * codecFactor * settings.quality.bitrateMultiplier).roundToInt().coerceAtLeast(2_000_000)
    }

    fun estimateFileSizeBytes(durationMs: Long, videoBitrateBps: Int): Long {
        val audioBitrateBps = 192_000L
        val totalBps = videoBitrateBps.toLong() + audioBitrateBps
        return (totalBps / 8L) * (durationMs.coerceAtLeast(1000L) / 1000L)
    }

    private fun makeEven(v: Int): Int = if (v % 2 == 0) v else v + 1
}
