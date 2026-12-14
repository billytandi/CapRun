package com.caprun.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        VideoClipEntity::class,
        CustomTemplateEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class CapRunDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun templateDao(): TemplateDao

    companion object {
        fun build(context: Context): CapRunDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CapRunDatabase::class.java,
                "caprun.db",
            ).build()
        }
    }
}
