package com.caprun.app.domain.sync

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.caprun.app.domain.model.TimestampSource
import com.caprun.app.domain.model.VideoMetadataInfo
import java.io.FileInputStream

object VideoMetadataExtractor {

    fun extract(context: Context, uri: Uri): VideoMetadataInfo? {
        val displayName = resolveDisplayName(context, uri) ?: uri.lastPathSegment ?: "video.mp4"
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        var rotation = 0
        var hasAudio = false
        var mmrDateRaw: String? = null

        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            mmrDateRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { retriever.release() }
        }

        if (durationMs <= 0L || width <= 0 || height <= 0) {
            return null
        }

        val (frameRate, isHdr) = probeFormatDetails(context, uri)

        val mp4Timestamp = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    Mp4BoxTimestampParser.parse(fis.channel)
                }
            }
        }.getOrNull()

        val mmrEpochMs = mmrDateRaw?.let { Mp4BoxTimestampParser.parseFlexibleTimestamp(it) }

        val (resolvedEpochMs, source) = when {
            mp4Timestamp != null && mp4Timestamp.source == TimestampSource.QUICKTIME_TAG ->
                mp4Timestamp.epochMs to TimestampSource.QUICKTIME_TAG
            mmrEpochMs != null ->
                mmrEpochMs to TimestampSource.ANDROID_METADATA
            mp4Timestamp != null ->
                mp4Timestamp.epochMs to mp4Timestamp.source
            else ->
                null to TimestampSource.NONE
        }

        // Android MediaRecorder/mvhd commonly stamps recording-stop time, whereas QuickTime tags stamp start.
        val suggestedEnd = source == TimestampSource.ANDROID_METADATA || source == TimestampSource.MP4_MVHD

        return VideoMetadataInfo(
            uriString = uri.toString(),
            displayName = displayName,
            durationMs = durationMs,
            width = width,
            height = height,
            rotationDegrees = rotation,
            frameRate = frameRate,
            hasAudio = hasAudio,
            isHdr = isHdr,
            detectedTimestampEpochMs = resolvedEpochMs,
            timestampSource = source,
            suggestedEndTimestamp = suggestedEnd,
        )
    }

    private fun probeFormatDetails(context: Context, uri: Uri): Pair<Float, Boolean> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            var fps = 30f
            var isHdr = false
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                            .getOrElse {
                                runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(30f)
                            }
                            .coerceIn(1f, 240f)
                    }
                    if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                        val transfer = format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                        isHdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
                            transfer == MediaFormat.COLOR_TRANSFER_HLG
                    }
                    break
                }
            }
            fps to isHdr
        } catch (_: Exception) {
            30f to false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
