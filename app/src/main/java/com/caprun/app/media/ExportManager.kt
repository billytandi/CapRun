package com.caprun.app.media

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.caprun.app.domain.model.CapRunProject
import com.caprun.app.domain.model.ExportSettings
import com.caprun.app.domain.model.ExportState
import com.caprun.app.domain.model.TelemetryTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ExportJobRequest(
    val project: CapRunProject,
    val track: TelemetryTrack,
    val settings: ExportSettings,
)

class ExportManager(private val appContext: Context) {

    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    @Volatile
    var pendingJob: ExportJobRequest? = null
        private set

    fun startExport(project: CapRunProject, track: TelemetryTrack, settings: ExportSettings) {
        if (_state.value is ExportState.Running) return
        pendingJob = ExportJobRequest(
            project = project,
            track = track,
            settings = settings,
        )
        _state.value = ExportState.Running(
            projectId = project.id,
            projectName = project.name,
            progressPercent = 0,
            stage = "Preparing export...",
            startedAtMs = System.currentTimeMillis(),
        )
        val intent = Intent(appContext, ExportService::class.java).apply {
            action = ExportService.ACTION_START
        }
        ContextCompat.startForegroundService(appContext, intent)
    }

    fun cancelExport() {
        val intent = Intent(appContext, ExportService::class.java).apply {
            action = ExportService.ACTION_CANCEL
        }
        appContext.startService(intent)
    }

    fun clearTerminalState() {
        if (_state.value !is ExportState.Running) {
            _state.value = ExportState.Idle
        }
    }

    internal fun updateState(newState: ExportState) {
        _state.value = newState
    }

    internal fun consumePendingJob(): ExportJobRequest? {
        val job = pendingJob
        pendingJob = null
        return job
    }
}
