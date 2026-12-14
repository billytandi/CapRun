package com.caprun.app.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.caprun.app.domain.model.TelemetryFormat
import java.io.File
import java.io.FileOutputStream

class InternalFileStore(private val context: Context) {

    private fun projectDir(projectId: String): File {
        return File(context.filesDir, "projects/$projectId").apply { mkdirs() }
    }

    fun copyTelemetryFile(projectId: String, sourceUri: Uri, format: TelemetryFormat): Pair<String, String> {
        val ext = if (format == TelemetryFormat.FIT) "fit" else "gpx"
        val displayName = resolveDisplayName(sourceUri) ?: "activity.$ext"
        val dest = File(projectDir(projectId), "telemetry.$ext")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        } ?: throw IllegalStateException("Unable to open telemetry file stream.")
        return dest.absolutePath to displayName
    }

    fun saveProjectThumbnail(projectId: String, videoUri: Uri): String? {
        val dest = File(projectDir(projectId), "thumb.jpg")
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, videoUri)
            val frame = retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val maxDim = 480
            val scale = minOf(maxDim.toFloat() / frame.width, maxDim.toFloat() / frame.height, 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1),
                    true,
                ).also { if (it != frame) frame.recycle() }
            } else {
                frame
            }
            FileOutputStream(dest).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            scaled.recycle()
            dest.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun deleteProjectFiles(projectId: String) {
        runCatching {
            File(context.filesDir, "projects/$projectId").deleteRecursively()
        }
    }

    fun isContentUriReadable(uriString: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
