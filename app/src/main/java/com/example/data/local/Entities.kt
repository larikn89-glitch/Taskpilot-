package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val details: String = "",
    val category: String = "General",
    val priority: Int = 2, // 1 = High, 2 = Medium, 3 = Low
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val commandsSerialized: String, // newline-separated commands executed sequentially
    val iconKey: String = "bolt",
    val runCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_messages")
data class AgentMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isUser: Boolean,
    val text: String,
    val isSampleAi: Boolean = false,
    val actionTitle: String? = null,
    val actionSummary: String? = null,
    val actionStatus: String? = null, // "EXECUTED", "READY", "FAILED", "INFO"
    val actionPayloadJson: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
