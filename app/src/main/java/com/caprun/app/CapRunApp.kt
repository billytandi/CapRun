package com.caprun.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.caprun.app.data.db.CapRunDatabase
import com.caprun.app.data.repository.ProjectRepository
import com.caprun.app.data.repository.TemplateRepository
import com.caprun.app.data.storage.InternalFileStore
import com.caprun.app.media.ExportManager

class CapRunApp : Application() {

    lateinit var database: CapRunDatabase
        private set
    lateinit var fileStore: InternalFileStore
        private set
    lateinit var projectRepository: ProjectRepository
        private set
    lateinit var templateRepository: TemplateRepository
        private set
    lateinit var exportManager: ExportManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = CapRunDatabase.build(this)
        fileStore = InternalFileStore(this)
        projectRepository = ProjectRepository(database.projectDao(), fileStore)
        templateRepository = TemplateRepository(database.templateDao())
        exportManager = ExportManager(this)
        createExportNotificationChannel()
    }

    private fun createExportNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                EXPORT_CHANNEL_ID,
                getString(R.string.export_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.export_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val EXPORT_CHANNEL_ID = "caprun_export"
    }
}
