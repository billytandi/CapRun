package com.caprun.app.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class ProjectWithClips(
    @Embedded val project: ProjectEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId",
    )
    val clips: List<VideoClipEntity>,
)

@Dao
interface ProjectDao {

    @Transaction
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeAllProjectsWithClips(): Flow<List<ProjectWithClips>>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProjectWithClips(projectId: String): ProjectWithClips?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClips(clips: List<VideoClipEntity>)

    @Query("DELETE FROM video_clips WHERE projectId = :projectId")
    suspend fun deleteClipsForProject(projectId: String)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)

    @Transaction
    suspend fun saveProjectAndClips(project: ProjectEntity, clips: List<VideoClipEntity>) {
        upsertProject(project)
        deleteClipsForProject(project.id)
        if (clips.isNotEmpty()) {
            insertClips(clips)
        }
    }
}

@Dao
interface TemplateDao {

    @Query("SELECT * FROM custom_templates ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<CustomTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: CustomTemplateEntity)

    @Query("DELETE FROM custom_templates WHERE id = :templateId")
    suspend fun delete(templateId: String)
}
