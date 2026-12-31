package com.example.automation

import org.json.JSONObject

enum class AgentStatus {
    READY,
    EXECUTING,
    LISTENING
}

enum class TaskFilter {
    ALL,
    ACTIVE,
    COMPLETED
}

data class ActiveTimer(
    val id: Long = System.currentTimeMillis(),
    val label: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean = true,
    val isFinished: Boolean = false
)

data class ScheduledAlarm(
    val id: Long = System.currentTimeMillis(),
    val hour: Int,
    val minute: Int,
    val label: String,
    val enabled: Boolean = true
) {
    val formattedTime: String
        get() = "%02d:%02d".format(hour, minute)
}

sealed interface AgentAction {
    val label: String

    data class AddTask(
        val title: String,
        val details: String = "",
        val category: String = "General",
        val priority: Int = 2
    ) : AgentAction {
        override val label: String = "Add Task: $title"
    }

    data class CompleteTask(
        val query: String,
        val taskId: Long? = null
    ) : AgentAction {
        override val label: String = "Complete Task: $query"
    }

    data object CompleteAllTasks : AgentAction {
        override val label: String = "Complete All Active Tasks"
    }

    data object ClearCompletedTasks : AgentAction {
        override val label: String = "Clear Completed Tasks"
    }

    data class DeleteTask(
        val query: String,
        val taskId: Long? = null
    ) : AgentAction {
        override val label: String = "Delete Task: $query"
    }

    data class SaveNote(
        val title: String,
        val content: String
    ) : AgentAction {
        override val label: String = "Save Note: $title"
    }

    data class DeleteNote(
        val query: String,
        val noteId: Long? = null
    ) : AgentAction {
        override val label: String = "Delete Note: $query"
    }

    data class RunRoutine(
        val routineId: Long,
        val routineName: String
    ) : AgentAction {
        override val label: String = "Run Routine: $routineName"
    }

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val message: String = "TaskPilot Alarm"
    ) : AgentAction {
        override val label: String = "Set Alarm: %02d:%02d".format(hour, minute)
    }

    data class SetTimer(
        val seconds: Int,
        val message: String = "TaskPilot Timer"
    ) : AgentAction {
        override val label: String = "Start Timer: ${formatDuration(seconds)}"
    }

    data class OpenWebSearch(
        val query: String
    ) : AgentAction {
        override val label: String = "Search Web: $query"
    }

    data class OpenYouTubeSearch(
        val query: String
    ) : AgentAction {
        override val label: String = "Open YouTube: $query"
    }

    data class OpenApp(
        val appKey: String,
        val displayName: String
    ) : AgentAction {
        override val label: String = "Launch $displayName"
    }

    data class DraftSms(
        val phone: String,
        val body: String
    ) : AgentAction {
        override val label: String = "Draft SMS"
    }

    data class DraftEmail(
        val recipient: String,
        val subject: String,
        val body: String
    ) : AgentAction {
        override val label: String = "Draft Email"
    }

    data class AddCalendarEvent(
        val title: String,
        val description: String = "",
        val startHour: Int = 10
    ) : AgentAction {
        override val label: String = "Calendar Event: $title"
    }

    data class ShareText(
        val text: String
    ) : AgentAction {
        override val label: String = "Share Text"
    }

    data class SetTorch(
        val enabled: Boolean
    ) : AgentAction {
        override val label: String = if (enabled) "Flashlight ON" else "Flashlight OFF"
    }

    data class SetVolume(
        val mode: String // "UP", "DOWN", "MAX", "MUTE", "UNMUTE"
    ) : AgentAction {
        override val label: String = "Volume: $mode"
    }

    data class OpenSystemPanel(
        val panelKey: String,
        val displayName: String
    ) : AgentAction {
        override val label: String = "Open $displayName"
    }

    data class OpenInstalledApp(
        val appName: String
    ) : AgentAction {
        override val label: String = "Open App: $appName"
    }

    data class DialNumber(
        val phone: String
    ) : AgentAction {
        override val label: String = "Dial: $phone"
    }

    data object VibratePhone : AgentAction {
        override val label: String = "Vibrate Phone"
    }
}

data class AgentPlanResult(
    val replyText: String,
    val isSampleAi: Boolean = true,
    val actions: List<AgentAction> = emptyList(),
    val planTitle: String = "Agent Response",
    val isSuggestionOnly: Boolean = false
)

data class ActionExecutionOutcome(
    val success: Boolean,
    val summary: String
)

fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return buildString {
        if (h > 0) append("${h}h ")
        if (m > 0) append("${m}m ")
        if (s > 0 || (h == 0 && m == 0)) append("${s}s")
    }.trim()
}

fun formatClockCountdown(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun AgentAction.toJsonString(): String {
    val obj = JSONObject()
    when (this) {
        is AgentAction.AddTask -> {
            obj.put("type", "add_task")
            obj.put("title", title)
            obj.put("details", details)
            obj.put("category", category)
            obj.put("priority", priority)
        }
        is AgentAction.CompleteTask -> {
            obj.put("type", "complete_task")
            obj.put("query", query)
            if (taskId != null) obj.put("taskId", taskId)
        }
        AgentAction.CompleteAllTasks -> obj.put("type", "complete_all_tasks")
        AgentAction.ClearCompletedTasks -> obj.put("type", "clear_completed_tasks")
        is AgentAction.DeleteTask -> {
            obj.put("type", "delete_task")
            obj.put("query", query)
            if (taskId != null) obj.put("taskId", taskId)
        }
        is AgentAction.SaveNote -> {
            obj.put("type", "save_note")
            obj.put("title", title)
            obj.put("content", content)
        }
        is AgentAction.DeleteNote -> {
            obj.put("type", "delete_note")
            obj.put("query", query)
            if (noteId != null) obj.put("noteId", noteId)
        }
        is AgentAction.RunRoutine -> {
            obj.put("type", "run_routine")
            obj.put("routineId", routineId)
            obj.put("routineName", routineName)
        }
        is AgentAction.SetAlarm -> {
            obj.put("type", "set_alarm")
            obj.put("hour", hour)
            obj.put("minute", minute)
            obj.put("message", message)
        }
        is AgentAction.SetTimer -> {
            obj.put("type", "set_timer")
            obj.put("seconds", seconds)
            obj.put("message", message)
        }
        is AgentAction.OpenWebSearch -> {
            obj.put("type", "web_search")
            obj.put("query", query)
        }
        is AgentAction.OpenYouTubeSearch -> {
            obj.put("type", "youtube")
            obj.put("query", query)
        }
        is AgentAction.OpenApp -> {
            obj.put("type", "open_app")
            obj.put("appKey", appKey)
            obj.put("displayName", displayName)
        }
        is AgentAction.DraftSms -> {
            obj.put("type", "draft_sms")
            obj.put("phone", phone)
            obj.put("body", body)
        }
        is AgentAction.DraftEmail -> {
            obj.put("type", "draft_email")
            obj.put("recipient", recipient)
            obj.put("subject", subject)
            obj.put("body", body)
        }
        is AgentAction.AddCalendarEvent -> {
            obj.put("type", "calendar")
            obj.put("title", title)
            obj.put("description", description)
            obj.put("startHour", startHour)
        }
        is AgentAction.ShareText -> {
            obj.put("type", "share")
            obj.put("text", text)
        }
        is AgentAction.SetTorch -> {
            obj.put("type", "torch")
            obj.put("enabled", enabled)
        }
        is AgentAction.SetVolume -> {
            obj.put("type", "volume")
            obj.put("mode", mode)
        }
        is AgentAction.OpenSystemPanel -> {
            obj.put("type", "panel")
            obj.put("panelKey", panelKey)
            obj.put("displayName", displayName)
        }
        is AgentAction.OpenInstalledApp -> {
            obj.put("type", "installed_app")
            obj.put("appName", appName)
        }
        is AgentAction.DialNumber -> {
            obj.put("type", "dial")
            obj.put("phone", phone)
        }
        AgentAction.VibratePhone -> obj.put("type", "vibrate")
    }
    return obj.toString()
}

fun parseAgentActionJson(raw: String?): AgentAction? {
    if (raw.isNullOrBlank()) return null
    return try {
        val obj = JSONObject(raw)
        when (obj.optString("type")) {
            "add_task" -> AgentAction.AddTask(
                title = obj.optString("title"),
                details = obj.optString("details"),
                category = obj.optString("category", "General"),
                priority = obj.optInt("priority", 2)
            )
            "complete_task" -> AgentAction.CompleteTask(
                query = obj.optString("query"),
                taskId = if (obj.has("taskId")) obj.optLong("taskId") else null
            )
            "complete_all_tasks" -> AgentAction.CompleteAllTasks
            "clear_completed_tasks" -> AgentAction.ClearCompletedTasks
            "delete_task" -> AgentAction.DeleteTask(
                query = obj.optString("query"),
                taskId = if (obj.has("taskId")) obj.optLong("taskId") else null
            )
            "save_note" -> AgentAction.SaveNote(
                title = obj.optString("title"),
                content = obj.optString("content")
            )
            "delete_note" -> AgentAction.DeleteNote(
                query = obj.optString("query"),
                noteId = if (obj.has("noteId")) obj.optLong("noteId") else null
            )
            "run_routine" -> AgentAction.RunRoutine(
                routineId = obj.optLong("routineId"),
                routineName = obj.optString("routineName")
            )
            "set_alarm" -> AgentAction.SetAlarm(
                hour = obj.optInt("hour", 7),
                minute = obj.optInt("minute", 0),
                message = obj.optString("message", "TaskPilot Alarm")
            )
            "set_timer" -> AgentAction.SetTimer(
                seconds = obj.optInt("seconds", 300),
                message = obj.optString("message", "TaskPilot Timer")
            )
            "web_search" -> AgentAction.OpenWebSearch(obj.optString("query"))
            "youtube" -> AgentAction.OpenYouTubeSearch(obj.optString("query"))
            "open_app" -> AgentAction.OpenApp(
                appKey = obj.optString("appKey"),
                displayName = obj.optString("displayName", "App")
            )
            "draft_sms" -> AgentAction.DraftSms(
                phone = obj.optString("phone"),
                body = obj.optString("body")
            )
            "draft_email" -> AgentAction.DraftEmail(
                recipient = obj.optString("recipient"),
                subject = obj.optString("subject"),
                body = obj.optString("body")
            )
            "calendar" -> AgentAction.AddCalendarEvent(
                title = obj.optString("title"),
                description = obj.optString("description"),
                startHour = obj.optInt("startHour", 10)
            )
            "share" -> AgentAction.ShareText(obj.optString("text"))
            "torch" -> AgentAction.SetTorch(obj.optBoolean("enabled", true))
            "volume" -> AgentAction.SetVolume(obj.optString("mode", "UP"))
            "panel" -> AgentAction.OpenSystemPanel(
                panelKey = obj.optString("panelKey", "internet"),
                displayName = obj.optString("displayName", "Quick Panel")
            )
            "installed_app" -> AgentAction.OpenInstalledApp(obj.optString("appName"))
            "dial" -> AgentAction.DialNumber(obj.optString("phone"))
            "vibrate" -> AgentAction.VibratePhone
            else -> null
        }
    } catch (_: Exception) {
        null
    }
}

fun List<AgentAction>.toJsonArrayString(): String {
    val array = org.json.JSONArray()
    for (action in this) {
        array.put(JSONObject(action.toJsonString()))
    }
    return array.toString()
}

fun parseAgentActionsJson(raw: String?): List<AgentAction> {
    if (raw.isNullOrBlank()) return emptyList()
    val trimmed = raw.trim()
    if (trimmed.startsWith("[")) {
        return try {
            val array = org.json.JSONArray(trimmed)
            (0 until array.length()).mapNotNull { idx ->
                parseAgentActionJson(array.optJSONObject(idx)?.toString())
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
    return listOfNotNull(parseAgentActionJson(trimmed))
}

