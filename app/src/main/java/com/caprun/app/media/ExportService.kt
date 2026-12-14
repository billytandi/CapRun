package com.caprun.app.media

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.caprun.app.CapRunApp
import com.caprun.app.MainActivity
import com.caprun.app.R
import com.caprun.app.domain.model.ExportState
import com.caprun.app.domain.model.FramingMode
import com.caprun.app.domain.model.HrZoneThresholds
import com.caprun.app.domain.sync.SegmentTimelineLookup
import com.caprun.app.domain.sync.SyncEngine
import com.caprun.app.domain.telemetry.TelemetryTimeline
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@UnstableApi
class ExportService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var transformer: Transformer? = null
    private var tempOutputFile: File? = null
    private var activeProjectId: String? = null
    private var activeProjectName: String = "CapRun"
    private var activeStartMs: Long = 0L
    private var activeOutW: Int = 1080
    private var activeOutH: Int = 1920
    private var isFinishing = false

    private val progressHolder = ProgressHolder()
    private val progressPollRunnable = object : Runnable {
        override fun run() {
            val active = transformer ?: return
            val state = active.getProgress(progressHolder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                val pct = progressHolder.progress.coerceIn(0, 99)
                exportManager().updateState(
                    ExportState.Running(
                        projectId = activeProjectId.orEmpty(),
                        projectName = activeProjectName,
                        progressPercent = pct,
                        stage = "Rendering frames ($pct%)",
                        startedAtMs = activeStartMs,
                    )
                )
                updateNotification(pct, "Exporting $activeProjectName ($pct%)")
            }
            mainHandler.postDelayed(this, 350L)
        }
    }

    private fun exportManager(): ExportManager = (application as CapRunApp).exportManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                handleCancel(startId)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val job = exportManager().consumePendingJob()
                if (job == null) {
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                startForegroundWithType(buildNotification(0, "Preparing ${job.project.name}..."))
                beginExport(job, startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 requires immediate shutdown when mediaProcessing quota expires.
        cancelInternal("Export timed out due to Android background limit.")
        stopForegroundClean()
        stopSelf(startId)
    }

    private fun beginExport(job: ExportJobRequest, startId: Int) {
        isFinishing = false
        activeProjectId = job.project.id
        activeProjectName = job.project.name
        activeStartMs = System.currentTimeMillis()

        val orderedClips = job.project.clips.sortedBy { it.orderIndex }
        if (SyncEngine.hasBlockingIssues(orderedClips, job.track)) {
            failAndStop("One or more clips are missing required timestamp metadata or source files.", startId)
            return
        }

        val (outW, outH) = CodecCapabilities.computeOutputDimensions(
            firstClip = orderedClips.firstOrNull(),
            aspectRatio = job.project.aspectRatio,
            resolution = job.settings.resolution,
        )
        activeOutW = outW
        activeOutH = outH

        val bitrateBps = CodecCapabilities.estimateBitrateBps(outW, outH, job.settings)
        val layoutMode = if (job.project.framingMode == FramingMode.FILL) {
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        } else {
            Presentation.LAYOUT_SCALE_TO_FIT
        }
        val clipPresentation = Presentation.createForWidthAndHeight(outW, outH, layoutMode)

        val editedItems = orderedClips.map { clip ->
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 100L))
                .build()
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(clip.contentUri))
                .setClippingConfiguration(clipping)
                .build()

            val effectiveGain = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 2f)
            val audioProcessors = listOf(VolumeGainAudioProcessor(effectiveGain))
            val videoEffects = listOf<Effect>(clipPresentation)

            EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()
        }

        val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(editedItems)
        val segmentLookup = SegmentTimelineLookup.fromClips(orderedClips)
        val timeline = TelemetryTimeline(job.track)
        val hrZones = job.project.customHrZones
            ?: job.track.fileHrZones
            ?: HrZoneThresholds.fromMaxHr(job.project.maxHrBpm)

        val hudOverlay = HudBitmapOverlay(
            context = this,
            outputWidth = outW,
            outputHeight = outH,
            widgets = job.project.overlays,
            timeline = timeline,
            segmentLookup = segmentLookup,
            hrZones = hrZones,
        )

        val compositionVideoEffects = buildList<Effect> {
            add(FrameDropEffect.createDefaultFrameDropEffect(job.settings.frameRate.fps.toFloat()))
            add(OverlayEffect(listOf(hudOverlay)))
        }

        val composition = Composition.Builder(sequence)
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .setEffects(Effects(emptyList(), compositionVideoEffects))
            .build()

        val tempDir = File(cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tempFile = File(tempDir, "caprun_$stamp.mp4").also { if (it.exists()) it.delete() }
        tempOutputFile = tempFile

        val encoderSettings = VideoEncoderSettings.Builder()
            .setBitrate(bitrateBps)
            .build()
        val encoderFactory = DefaultEncoderFactory.Builder(this)
            .setRequestedVideoEncoderSettings(encoderSettings)
            .setEnableFallback(true)
            .build()

        val builtTransformer = Transformer.Builder(this)
            .setVideoMimeType(job.settings.codec.mimeType)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (isFinishing) return
                    isFinishing = true
                    mainHandler.removeCallbacks(progressPollRunnable)
                    exportManager().updateState(
                        ExportState.Running(
                            projectId = activeProjectId.orEmpty(),
                            projectName = activeProjectName,
                            progressPercent = 99,
                            stage = "Saving to Gallery...",
                            startedAtMs = activeStartMs,
                        )
                    )
                    updateNotification(99, "Saving to Gallery...")
                    Thread {
                        try {
                            val displayName = buildOutputName(activeProjectName, stamp)
                            val savedUri = MediaStoreSaver.saveVideoToGallery(applicationContext, tempFile, displayName)
                            val fileSize = tempFile.length()
                            runCatching { tempFile.delete() }
                            val elapsed = System.currentTimeMillis() - activeStartMs
                            exportManager().updateState(
                                ExportState.Completed(
                                    projectId = activeProjectId.orEmpty(),
                                    projectName = activeProjectName,
                                    outputUriString = savedUri.toString(),
                                    displayName = displayName,
                                    fileSizeBytes = fileSize,
                                    elapsedMs = elapsed,
                                    width = activeOutW,
                                    height = activeOutH,
                                )
                            )
                        } catch (e: Exception) {
                            runCatching { tempFile.delete() }
                            exportManager().updateState(
                                ExportState.Failed(
                                    projectId = activeProjectId.orEmpty(),
                                    message = "Export finished but saving to Gallery failed: ${e.message ?: "storage error"}",
                                )
                            )
                        } finally {
                            mainHandler.post {
                                transformer = null
                                stopForegroundClean()
                                stopSelf(startId)
                            }
                        }
                    }.start()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    if (isFinishing) return
                    isFinishing = true
                    mainHandler.removeCallbacks(progressPollRunnable)
                    runCatching { tempFile.delete() }
                    failAndStop("Export failed: ${exportException.errorCodeName}", startId)
                }
            })
            .build()

        transformer = builtTransformer
        try {
            builtTransformer.start(composition, tempFile.absolutePath)
            mainHandler.postDelayed(progressPollRunnable, 250L)
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            failAndStop("Could not start export: ${e.message ?: "encoder error"}", startId)
        }
    }

    private fun handleCancel(startId: Int) {
        cancelInternal(null)
        exportManager().updateState(ExportState.Cancelled(activeProjectId.orEmpty()))
        stopForegroundClean()
        stopSelf(startId)
    }

    private fun cancelInternal(errorMessage: String?) {
        isFinishing = true
        mainHandler.removeCallbacks(progressPollRunnable)
        runCatching { transformer?.cancel() }
        transformer = null
        runCatching { tempOutputFile?.delete() }
        tempOutputFile = null
        if (errorMessage != null) {
            exportManager().updateState(ExportState.Failed(activeProjectId.orEmpty(), errorMessage))
        }
    }

    private fun failAndStop(message: String, startId: Int) {
        mainHandler.removeCallbacks(progressPollRunnable)
        transformer = null
        exportManager().updateState(ExportState.Failed(activeProjectId.orEmpty(), message))
        stopForegroundClean()
        stopSelf(startId)
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundClean() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun updateNotification(progressPercent: Int, text: String) {
        val manager = getSystemService(android.app.NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification(progressPercent, text))
    }

    private fun buildNotification(progressPercent: Int, text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ExportService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CapRunApp.EXPORT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("CapRun HD Export")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent == 0)
            .addAction(0, "Cancel", cancelIntent)
            .build()
    }

    private fun buildOutputName(projectName: String, stamp: String): String {
        val slug = projectName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifEmpty { "run" }
        return "CapRun_${slug}_$stamp.mp4"
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(progressPollRunnable)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.caprun.app.action.EXPORT_START"
        const val ACTION_CANCEL = "com.caprun.app.action.EXPORT_CANCEL"
        private const val NOTIFICATION_ID = 4102
    }
}
