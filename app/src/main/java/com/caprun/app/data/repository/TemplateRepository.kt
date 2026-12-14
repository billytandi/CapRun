package com.caprun.app.data.repository

import com.caprun.app.data.db.CustomTemplateEntity
import com.caprun.app.data.db.TemplateDao
import com.caprun.app.domain.model.CanvasAspectRatio
import com.caprun.app.domain.model.HudTemplate
import com.caprun.app.domain.model.OverlayWidgetConfig
import com.caprun.app.rendering.presets.BuiltInPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID

class TemplateRepository(private val dao: TemplateDao) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeTemplates(): Flow<List<HudTemplate>> {
        return dao.observeAll().map { saved ->
            val custom = saved.map { entity ->
                val widgets = runCatching {
                    json.decodeFromString<List<OverlayWidgetConfig>>(entity.widgetsJson)
                }.getOrDefault(emptyList())
                HudTemplate(
                    id = entity.id,
                    name = entity.name,
                    description = entity.description,
                    aspectRatioHint = runCatching { CanvasAspectRatio.valueOf(entity.aspectRatioHint) }
                        .getOrDefault(CanvasAspectRatio.SOURCE),
                    isBuiltIn = false,
                    createdAtMs = entity.createdAtMs,
                    widgets = widgets,
                )
            }
            custom + BuiltInPresets.all
        }
    }

    suspend fun saveCustomTemplate(
        name: String,
        description: String,
        aspectRatioHint: CanvasAspectRatio,
        widgets: List<OverlayWidgetConfig>,
    ): HudTemplate = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifEmpty { "Custom Layout" }
        val template = HudTemplate(
            id = "tpl_${UUID.randomUUID()}",
            name = cleanName,
            description = description.trim().ifEmpty { "${widgets.size} overlay widgets" },
            aspectRatioHint = aspectRatioHint,
            isBuiltIn = false,
            createdAtMs = System.currentTimeMillis(),
            widgets = widgets,
        )
        dao.upsert(
            CustomTemplateEntity(
                id = template.id,
                name = template.name,
                description = template.description,
                aspectRatioHint = template.aspectRatioHint.name,
                createdAtMs = template.createdAtMs,
                widgetsJson = json.encodeToString(template.widgets),
            )
        )
        template
    }

    suspend fun deleteCustomTemplate(templateId: String) = withContext(Dispatchers.IO) {
        dao.delete(templateId)
    }
}
