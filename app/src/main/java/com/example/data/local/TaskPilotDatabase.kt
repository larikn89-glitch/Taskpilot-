package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TaskEntity::class,
        NoteEntity::class,
        RoutineEntity::class,
        AgentMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TaskPilotDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun noteDao(): NoteDao
    abstract fun routineDao(): RoutineDao
    abstract fun messageDao(): AgentMessageDao

    companion object {
        @Volatile
        private var INSTANCE: TaskPilotDatabase? = null

        fun getInstance(context: Context): TaskPilotDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TaskPilotDatabase::class.java,
                    "taskpilot_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
