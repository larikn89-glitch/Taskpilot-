package com.example.data.repository

import com.example.data.local.AgentMessageDao
import com.example.data.local.AgentMessageEntity
import com.example.data.local.NoteDao
import com.example.data.local.NoteEntity
import com.example.data.local.RoutineDao
import com.example.data.local.RoutineEntity
import com.example.data.local.TaskDao
import com.example.data.local.TaskEntity
import kotlinx.coroutines.flow.Flow

class TaskPilotRepository(
    private val taskDao: TaskDao,
    private val noteDao: NoteDao,
    private val routineDao: RoutineDao,
    private val messageDao: AgentMessageDao
) {
    val tasks: Flow<List<TaskEntity>> = taskDao.observeAll()
    val notes: Flow<List<NoteEntity>> = noteDao.observeAll()
    val routines: Flow<List<RoutineEntity>> = routineDao.observeAll()
    val messages: Flow<List<AgentMessageEntity>> = messageDao.observeAll()

    suspend fun seedDefaultsIfEmpty() {
        if (routineDao.count() == 0) {
            routineDao.insert(
                RoutineEntity(
                    name = "Morning Launch",
                    description = "Plan top priority tasks and start a 5-min focus timer",
                    commandsSerialized = "Add task: Review today's top 3 priorities\nAdd task: Check urgent messages and emails\nStart timer 5 minutes",
                    iconKey = "wb_sunny"
                )
            )
            routineDao.insert(
                RoutineEntity(
                    name = "Deep Study Focus",
                    description = "Set a 25-minute Pomodoro timer and log a study task",
                    commandsSerialized = "Add task: Finish focused study session\nSet timer 25 minutes",
                    iconKey = "timer"
                )
            )
            routineDao.insert(
                RoutineEntity(
                    name = "Quick Market Prep",
                    description = "Create an errand checklist and open quick search",
                    commandsSerialized = "Add task: Buy groceries and essentials\nSave note: Market list started by TaskPilot",
                    iconKey = "shopping_bag"
                )
            )
            routineDao.insert(
                RoutineEntity(
                    name = "Night Wind Down",
                    description = "Save tomorrow reminder and set a 7:00 AM alarm",
                    commandsSerialized = "Set alarm 7:00 AM Wake up\nAdd task: Prepare clothes and plan for tomorrow",
                    iconKey = "nightlight"
                )
            )
        }

        if (taskDao.count() == 0) {
            taskDao.insert(
                TaskEntity(
                    title = "Review today's top priorities",
                    details = "Tap Auto-Run to complete this with TaskPilot immediately.",
                    category = "Daily",
                    priority = 1
                )
            )
            taskDao.insert(
                TaskEntity(
                    title = "Buy milk and groceries",
                    details = "Or say: \"Complete milk task\"",
                    category = "Personal",
                    priority = 2
                )
            )
        }

        if (messageDao.count() == 0) {
            messageDao.insert(
                AgentMessageEntity(
                    isUser = false,
                    text = "Assalam-o-Alaikum! Main TaskPilot hoon. Ab main koi bhi kaam karne se pehle aapse ijazat loonga aur aapse baat karunga!\n\nBolein ya likhein:\n• \"Torch on karo\"\n• \"10 sec timer laga do\"\n• \"Subah 7 baje alarm laga do\"\n• \"WhatsApp kholo\" ya \"Camera kholo\"\n• \"Mujhe kal doodh lana hai\"\n\nPhir sirf \"Haan\" ya \"Nahi\" bol dein (ya button dabaa dein).",
                    isSampleAi = false,
                    actionTitle = "TaskPilot — Permission Mode",
                    actionSummary = "Main har action se pehle aapse ijazat loonga. Voice reply ON hai.",
                    actionStatus = "INFO"
                )
            )
        }
    }

    suspend fun getTasksSnapshot(): List<TaskEntity> = taskDao.getAllSnapshot()
    suspend fun getNotesSnapshot(): List<NoteEntity> = noteDao.getAllSnapshot()
    suspend fun getRoutinesSnapshot(): List<RoutineEntity> = routineDao.getAllSnapshot()

    suspend fun addTask(
        title: String,
        details: String = "",
        category: String = "General",
        priority: Int = 2
    ): Long = taskDao.insert(
        TaskEntity(
            title = title.trim(),
            details = details.trim(),
            category = category.ifBlank { "General" },
            priority = priority.coerceIn(1, 3)
        )
    )

    suspend fun setTaskCompleted(id: Long, completed: Boolean) {
        taskDao.setCompleted(
            id = id,
            completed = completed,
            completedAt = if (completed) System.currentTimeMillis() else null
        )
    }

    suspend fun deleteTask(id: Long) = taskDao.deleteById(id)

    suspend fun addNote(title: String, content: String): Long =
        noteDao.insert(NoteEntity(title = title.trim(), content = content.trim()))

    suspend fun deleteNote(id: Long) = noteDao.deleteById(id)

    suspend fun addRoutine(name: String, description: String, commands: String, iconKey: String): Long =
        routineDao.insert(
            RoutineEntity(
                name = name.trim(),
                description = description.trim(),
                commandsSerialized = commands.trim(),
                iconKey = iconKey
            )
        )

    suspend fun incrementRoutineRun(id: Long) = routineDao.incrementRunCount(id)
    suspend fun deleteRoutine(id: Long) = routineDao.deleteById(id)

    suspend fun addMessage(message: AgentMessageEntity): Long = messageDao.insert(message)
    suspend fun updateMessageActionStatus(id: Long, status: String, summary: String) =
        messageDao.updateActionStatus(id, status, summary)

    suspend fun clearMessages() = messageDao.clearAll()
}
