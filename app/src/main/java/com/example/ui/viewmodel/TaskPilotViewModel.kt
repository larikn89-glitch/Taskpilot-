package com.example.ui.viewmodel

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.ActionExecutionOutcome
import com.example.automation.ActiveTimer
import com.example.automation.AgentAction
import com.example.automation.AgentStatus
import com.example.automation.AndroidActionExecutor
import com.example.automation.ScheduledAlarm
import com.example.automation.TaskFilter
import com.example.automation.formatDuration
import com.example.automation.parseAgentActionsJson
import com.example.automation.toJsonArrayString
import com.example.automation.toJsonString
import com.example.data.local.AgentMessageEntity
import com.example.data.local.AgentPreferences
import com.example.data.local.AgentSettings
import com.example.data.local.NoteEntity
import com.example.data.local.RoutineEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPilotDatabase
import com.example.data.repository.AiRepository
import com.example.data.repository.PlaceholderAiRepository
import com.example.data.repository.TaskPilotRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

class TaskPilotViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val database = TaskPilotDatabase.getInstance(application)
    private val repository = TaskPilotRepository(
        taskDao = database.taskDao(),
        noteDao = database.noteDao(),
        routineDao = database.routineDao(),
        messageDao = database.messageDao()
    )
    private val preferences = AgentPreferences(application)
    private val aiRepository: AiRepository = PlaceholderAiRepository()
    private val actionExecutor = AndroidActionExecutor(application)

    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var timerJob: Job? = null

    val isUsingPlaceholderAi: Boolean = aiRepository.isUsingPlaceholder

    val tasks: StateFlow<List<TaskEntity>> = repository.tasks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val notes: StateFlow<List<NoteEntity>> = repository.notes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val routines: StateFlow<List<RoutineEntity>> = repository.routines.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val messages: StateFlow<List<AgentMessageEntity>> = repository.messages.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val settings: StateFlow<AgentSettings> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AgentSettings()
    )

    private val _agentStatus = MutableStateFlow(AgentStatus.READY)
    val agentStatus: StateFlow<AgentStatus> = _agentStatus.asStateFlow()

    private val _taskFilter = MutableStateFlow(TaskFilter.ALL)
    val taskFilter: StateFlow<TaskFilter> = _taskFilter.asStateFlow()

    private val _activeTimer = MutableStateFlow<ActiveTimer?>(null)
    val activeTimer: StateFlow<ActiveTimer?> = _activeTimer.asStateFlow()

    private val _scheduledAlarms = MutableStateFlow<List<ScheduledAlarm>>(emptyList())
    val scheduledAlarms: StateFlow<List<ScheduledAlarm>> = _scheduledAlarms.asStateFlow()

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    init {
        tts = try {
            TextToSpeech(application, this)
        } catch (_: Exception) {
            null
        }
        viewModelScope.launch {
            repository.seedDefaultsIfEmpty()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            try {
                tts?.language = Locale.US
                ttsReady = true
            } catch (_: Exception) {
                ttsReady = false
            }
        }
    }

    fun setListening(listening: Boolean) {
        if (_agentStatus.value != AgentStatus.EXECUTING) {
            _agentStatus.value = if (listening) AgentStatus.LISTENING else AgentStatus.READY
        }
    }

    fun setTaskFilter(filter: TaskFilter) {
        _taskFilter.value = filter
    }

    fun setAutoExecute(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoExecute(enabled) }
    }

    fun setVoiceReply(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setVoiceReply(enabled)
            if (!enabled) stopSpeaking()
        }
    }

    // Live In-App Timer Controls
    private fun startInAppTimer(seconds: Int, label: String) {
        val safeSeconds = seconds.coerceAtLeast(1)
        timerJob?.cancel()
        _activeTimer.value = ActiveTimer(
            label = label,
            totalSeconds = safeSeconds,
            remainingSeconds = safeSeconds,
            isRunning = true,
            isFinished = false
        )
        runTimerLoop()
    }

    private fun runTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val current = _activeTimer.value ?: break
                if (!current.isRunning || current.isFinished) break
                delay(1000L)
                val updated = _activeTimer.value ?: break
                if (!updated.isRunning) break
                val next = (updated.remainingSeconds - 1).coerceAtLeast(0)
                if (next == 0) {
                    _activeTimer.value = updated.copy(remainingSeconds = 0, isRunning = false, isFinished = true)
                    playCompletionBeep()
                    _snackbarEvents.tryEmit("Timer finished: ${updated.label}")
                    repository.addMessage(
                        AgentMessageEntity(
                            isUser = false,
                            text = "Timer complete ho gaya! (${formatDuration(updated.totalSeconds)})",
                            isSampleAi = false,
                            actionTitle = "Timer Finished",
                            actionSummary = updated.label,
                            actionStatus = "EXECUTED"
                        )
                    )
                    if (settings.value.voiceReply) speakText("Timer complete!")
                    break
                } else {
                    _activeTimer.value = updated.copy(remainingSeconds = next)
                }
            }
        }
    }

    fun toggleTimerPause() {
        val current = _activeTimer.value ?: return
        if (current.isFinished) {
            dismissTimer()
            return
        }
        val nextRunning = !current.isRunning
        _activeTimer.value = current.copy(isRunning = nextRunning)
        if (nextRunning) runTimerLoop() else timerJob?.cancel()
    }

    fun dismissTimer() {
        timerJob?.cancel()
        _activeTimer.value = null
    }

    fun toggleAlarm(alarmId: Long) {
        _scheduledAlarms.value = _scheduledAlarms.value.map {
            if (it.id == alarmId) it.copy(enabled = !it.enabled) else it
        }
    }

    fun removeAlarm(alarmId: Long) {
        _scheduledAlarms.value = _scheduledAlarms.value.filterNot { it.id == alarmId }
    }

    fun runQuickControl(action: AgentAction) {
        viewModelScope.launch {
            if (settings.value.autoExecute) {
                val outcome = executeSingleAction(action)
                _snackbarEvents.tryEmit(outcome.summary)
                if (settings.value.voiceReply) speakText(outcome.summary)
            } else {
                val question = "Kya main \"${action.label}\" kar doon? Ijazat ho to Haan bolein ya button dabaa dein."
                repository.addMessage(
                    AgentMessageEntity(
                        isUser = false,
                        text = question,
                        isSampleAi = false,
                        actionTitle = "Ijazat Chahiye",
                        actionSummary = action.label,
                        actionStatus = "READY",
                        actionPayloadJson = action.toJsonString()
                    )
                )
                if (settings.value.voiceReply) speakText(question)
            }
        }
    }

    private fun playCompletionBeep() {
        viewModelScope.launch {
            var toneGen: ToneGenerator? = null
            try {
                toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 75)
                toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 550)
                delay(650L)
            } catch (_: Exception) {
                // Audio unavailable in headless environment
            } finally {
                try { toneGen?.release() } catch (_: Exception) {}
            }
        }
    }

    fun submitCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isBlank()) return
        val lower = text.lowercase()

        viewModelScope.launch {
            _agentStatus.value = AgentStatus.EXECUTING
            try {
                repository.addMessage(AgentMessageEntity(isUser = true, text = text))

                // Check if user is answering a pending permission request ("Haan" / "Nahi")
                val pendingApproval = messages.value.lastOrNull {
                    !it.isUser && it.actionStatus == "READY" && !it.actionPayloadJson.isNullOrBlank()
                }
                if (pendingApproval != null) {
                    val isApproved = listOf("haan", "han", "ha", "ji", "yes", "ok", "okay", "kar do", "kardo", "allow", "ijazat hai", "theek hai", "proceed", "sure")
                        .any { lower == it || lower.startsWith("$it ") }
                    val isDenied = listOf("nahi", "nahin", "na", "no", "cancel", "rehne do", "mat karo", "stop", "mana")
                        .any { lower == it || lower.startsWith("$it ") }

                    if (isApproved) {
                        val actions = parseAgentActionsJson(pendingApproval.actionPayloadJson)
                        if (actions.isNotEmpty()) {
                            val outcomes = actions.map { executeSingleAction(it) }
                            val allOk = outcomes.all { it.success }
                            val summary = outcomes.joinToString("\n") { it.summary }
                            repository.updateMessageActionStatus(
                                id = pendingApproval.id,
                                status = if (allOk) "EXECUTED" else "FAILED",
                                summary = summary
                            )
                            val reply = if (allOk) {
                                "Ji bilkul! Ijazat ka shukriya — $summary."
                            } else {
                                "Maazrat, yeh action complete nahi ho saka: $summary."
                            }
                            repository.addMessage(
                                AgentMessageEntity(
                                    isUser = false,
                                    text = reply,
                                    isSampleAi = false,
                                    actionTitle = "Done",
                                    actionStatus = "INFO"
                                )
                            )
                            if (settings.value.voiceReply) speakText(reply)
                            _snackbarEvents.tryEmit(summary.take(90))
                            return@launch
                        }
                    } else if (isDenied) {
                        repository.updateMessageActionStatus(
                            id = pendingApproval.id,
                            status = "CANCELLED",
                            summary = "Cancelled by user"
                        )
                        val reply = "Theek hai, maine cancel kar diya. Aur koi hukum ho to batayein!"
                        repository.addMessage(
                            AgentMessageEntity(
                                isUser = false,
                                text = reply,
                                isSampleAi = false,
                                actionTitle = "Cancelled",
                                actionStatus = "INFO"
                            )
                        )
                        if (settings.value.voiceReply) speakText(reply)
                        return@launch
                    }
                }

                val plan = aiRepository.planCommand(
                    userInput = text,
                    tasks = repository.getTasksSnapshot(),
                    notes = repository.getNotesSnapshot(),
                    routines = repository.getRoutinesSnapshot()
                )

                val shouldAutoRun = settings.value.autoExecute && plan.actions.isNotEmpty() && !plan.isSuggestionOnly

                if (shouldAutoRun) {
                    val outcomes = plan.actions.map { executeSingleAction(it) }
                    val allOk = outcomes.all { it.success }
                    val summary = outcomes.joinToString("\n") { it.summary }

                    repository.addMessage(
                        AgentMessageEntity(
                            isUser = false,
                            text = plan.replyText,
                            isSampleAi = plan.isSampleAi,
                            actionTitle = plan.planTitle,
                            actionSummary = summary,
                            actionStatus = if (allOk) "EXECUTED" else "FAILED",
                            actionPayloadJson = plan.actions.toJsonArrayString()
                        )
                    )
                    if (settings.value.voiceReply) speakText(plan.replyText)
                    _snackbarEvents.tryEmit(if (allOk) "Done: ${plan.planTitle}" else summary.take(80))
                } else if (plan.actions.isNotEmpty()) {
                    val actionLabel = plan.actions.joinToString(" • ") { it.label }
                    val permissionReply = if (plan.isSuggestionOnly) {
                        plan.replyText
                    } else {
                        "Ji zaroor! Kya main \"$actionLabel\" kar doon? Ijazat ho to \"Haan\" bolein ya button dabaa dein."
                    }
                    repository.addMessage(
                        AgentMessageEntity(
                            isUser = false,
                            text = permissionReply,
                            isSampleAi = plan.isSampleAi,
                            actionTitle = if (plan.isSuggestionOnly) plan.planTitle else "Ijazat Chahiye: ${plan.planTitle}",
                            actionSummary = actionLabel,
                            actionStatus = "READY",
                            actionPayloadJson = plan.actions.toJsonArrayString()
                        )
                    )
                    if (settings.value.voiceReply) speakText(permissionReply)
                } else {
                    repository.addMessage(
                        AgentMessageEntity(
                            isUser = false,
                            text = plan.replyText,
                            isSampleAi = plan.isSampleAi,
                            actionTitle = plan.planTitle,
                            actionStatus = "INFO"
                        )
                    )
                    if (settings.value.voiceReply) speakText(plan.replyText)
                }
            } finally {
                _agentStatus.value = AgentStatus.READY
            }
        }
    }

    fun completeTaskWithAgent(task: TaskEntity) {
        viewModelScope.launch {
            _agentStatus.value = AgentStatus.EXECUTING
            try {
                repository.addMessage(AgentMessageEntity(isUser = true, text = "Complete task: ${task.title}"))
                repository.setTaskCompleted(task.id, true)
                val reply = "\"${task.title}\" complete mark kar diya!"
                repository.addMessage(
                    AgentMessageEntity(
                        isUser = false,
                        text = reply,
                        isSampleAi = false,
                        actionTitle = "Task Completed",
                        actionSummary = "Marked done in Mission Queue",
                        actionStatus = "EXECUTED"
                    )
                )
                if (settings.value.voiceReply) speakText(reply)
                _snackbarEvents.tryEmit("Completed: ${task.title}")
            } finally {
                _agentStatus.value = AgentStatus.READY
            }
        }
    }

    fun executeMessageAction(message: AgentMessageEntity) {
        val actions = parseAgentActionsJson(message.actionPayloadJson)
        if (actions.isEmpty()) return
        viewModelScope.launch {
            _agentStatus.value = AgentStatus.EXECUTING
            try {
                val outcomes = actions.map { executeSingleAction(it) }
                val allOk = outcomes.all { it.success }
                val summary = outcomes.joinToString("\n") { it.summary }
                repository.updateMessageActionStatus(
                    id = message.id,
                    status = if (allOk) "EXECUTED" else "FAILED",
                    summary = summary
                )
                val spoken = if (allOk) "Ji bilkul! $summary." else summary
                if (settings.value.voiceReply) speakText(spoken)
                _snackbarEvents.tryEmit(summary.take(90))
            } finally {
                _agentStatus.value = AgentStatus.READY
            }
        }
    }

    fun cancelMessageAction(message: AgentMessageEntity) {
        viewModelScope.launch {
            repository.updateMessageActionStatus(
                id = message.id,
                status = "CANCELLED",
                summary = "Cancelled by user"
            )
            if (settings.value.voiceReply) speakText("Theek hai, maine cancel kar diya.")
            _snackbarEvents.tryEmit("Action cancelled")
        }
    }

    fun runRoutine(routine: RoutineEntity) {
        val commands = routine.commandsSerialized
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (commands.isEmpty()) return

        viewModelScope.launch {
            _agentStatus.value = AgentStatus.EXECUTING
            try {
                repository.incrementRoutineRun(routine.id)
                repository.addMessage(AgentMessageEntity(isUser = true, text = "Run routine: ${routine.name}"))
                val outcomes = executeRoutineCommands(commands)
                val allOk = outcomes.all { it.success }
                repository.addMessage(
                    AgentMessageEntity(
                        isUser = false,
                        text = "Routine \"${routine.name}\" complete ho gayi!",
                        isSampleAi = false,
                        actionTitle = "Routine: ${routine.name}",
                        actionSummary = outcomes.joinToString("\n") { "✓ ${it.summary}" },
                        actionStatus = if (allOk) "EXECUTED" else "FAILED"
                    )
                )
                _snackbarEvents.tryEmit("Routine \"${routine.name}\" executed!")
            } finally {
                _agentStatus.value = AgentStatus.READY
            }
        }
    }

    private suspend fun executeRoutineCommands(commands: List<String>): List<ActionExecutionOutcome> {
        val list = mutableListOf<ActionExecutionOutcome>()
        for (cmd in commands) {
            val plan = aiRepository.planCommand(
                userInput = cmd,
                tasks = repository.getTasksSnapshot(),
                notes = repository.getNotesSnapshot(),
                routines = repository.getRoutinesSnapshot()
            )
            if (plan.actions.isNotEmpty() && !plan.isSuggestionOnly) {
                for (action in plan.actions) {
                    if (action is AgentAction.RunRoutine) continue
                    list.add(executeSingleAction(action))
                }
            } else {
                list.add(ActionExecutionOutcome(true, cmd))
            }
        }
        return list
    }

    private suspend fun executeSingleAction(action: AgentAction): ActionExecutionOutcome {
        return when (action) {
            is AgentAction.AddTask -> {
                repository.addTask(
                    title = action.title,
                    details = action.details,
                    category = action.category,
                    priority = action.priority
                )
                ActionExecutionOutcome(true, "Added task: ${action.title}")
            }
            is AgentAction.CompleteTask -> {
                val targetId = action.taskId ?: repository.getTasksSnapshot()
                    .firstOrNull { !it.isCompleted && it.title.contains(action.query, ignoreCase = true) }?.id
                if (targetId != null) {
                    repository.setTaskCompleted(targetId, true)
                    ActionExecutionOutcome(true, "Completed task: ${action.query}")
                } else {
                    ActionExecutionOutcome(false, "Could not find active task: ${action.query}")
                }
            }
            AgentAction.CompleteAllTasks -> {
                val active = repository.getTasksSnapshot().filter { !it.isCompleted }
                active.forEach { repository.setTaskCompleted(it.id, true) }
                ActionExecutionOutcome(true, "Completed ${active.size} active task(s)")
            }
            AgentAction.ClearCompletedTasks -> {
                val done = repository.getTasksSnapshot().filter { it.isCompleted }
                done.forEach { repository.deleteTask(it.id) }
                ActionExecutionOutcome(true, "Cleared ${done.size} completed task(s)")
            }
            is AgentAction.DeleteTask -> {
                val targetId = action.taskId ?: repository.getTasksSnapshot()
                    .firstOrNull { it.title.contains(action.query, ignoreCase = true) }?.id
                if (targetId != null) {
                    repository.deleteTask(targetId)
                    ActionExecutionOutcome(true, "Deleted task: ${action.query}")
                } else {
                    ActionExecutionOutcome(false, "Could not find task: ${action.query}")
                }
            }
            is AgentAction.SaveNote -> {
                repository.addNote(title = action.title, content = action.content)
                ActionExecutionOutcome(true, "Saved note: ${action.title}")
            }
            is AgentAction.DeleteNote -> {
                val targetId = action.noteId ?: repository.getNotesSnapshot()
                    .firstOrNull { it.title.contains(action.query, ignoreCase = true) }?.id
                if (targetId != null) {
                    repository.deleteNote(targetId)
                    ActionExecutionOutcome(true, "Deleted note: ${action.query}")
                } else {
                    ActionExecutionOutcome(false, "Could not find note: ${action.query}")
                }
            }
            is AgentAction.RunRoutine -> {
                val routine = repository.getRoutinesSnapshot().firstOrNull { it.id == action.routineId }
                if (routine != null) {
                    repository.incrementRoutineRun(routine.id)
                    val steps = routine.commandsSerialized.lines().map { it.trim() }.filter { it.isNotBlank() }
                    val results = executeRoutineCommands(steps)
                    ActionExecutionOutcome(results.all { it.success }, "Ran ${results.size} routine step(s)")
                } else {
                    ActionExecutionOutcome(false, "Routine not found: ${action.routineName}")
                }
            }
            is AgentAction.SetTimer -> {
                startInAppTimer(action.seconds, action.message)
                actionExecutor.executeSystemAction(action)
            }
            is AgentAction.SetAlarm -> {
                val newAlarm = ScheduledAlarm(hour = action.hour, minute = action.minute, label = action.message)
                _scheduledAlarms.value = (_scheduledAlarms.value + newAlarm).distinctBy { "${it.hour}:${it.minute}:${it.label}" }
                actionExecutor.executeSystemAction(action)
            }
            is AgentAction.SetTorch -> {
                val outcome = actionExecutor.executeSystemAction(action)
                if (outcome.success) _isTorchOn.value = action.enabled
                outcome
            }
            else -> actionExecutor.executeSystemAction(action)
        }
    }

    // Manual CRUD
    fun addTask(title: String, details: String, category: String, priority: Int) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.addTask(title, details, category, priority)
            _snackbarEvents.tryEmit("Task added")
        }
    }

    fun toggleTaskCompleted(task: TaskEntity) {
        viewModelScope.launch { repository.setTaskCompleted(task.id, !task.isCompleted) }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            repository.deleteTask(task.id)
            _snackbarEvents.tryEmit("Task removed")
        }
    }

    fun addNote(title: String, content: String) {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            repository.addNote(
                title = title.ifBlank { content.take(28) },
                content = content.ifBlank { title }
            )
            _snackbarEvents.tryEmit("Note saved to memory")
        }
    }

    fun deleteNote(note: NoteEntity) {
        viewModelScope.launch { repository.deleteNote(note.id) }
    }

    fun addRoutine(name: String, description: String, commands: String) {
        if (name.isBlank() || commands.isBlank()) return
        viewModelScope.launch {
            repository.addRoutine(name, description, commands, iconKey = "bolt")
            _snackbarEvents.tryEmit("Routine created")
        }
    }

    fun deleteRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repository.deleteRoutine(routine.id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearMessages()
            repository.seedDefaultsIfEmpty()
            _snackbarEvents.tryEmit("Conversation cleared")
        }
    }

    fun speakText(text: String) {
        if (!ttsReady) return
        val clean = text.replace(Regex("[•✓\\n]+"), ". ")
        try {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "taskpilot_reply")
        } catch (_: Exception) {
            // Ignore TTS errors on stripped devices
        }
    }

    fun stopSpeaking() {
        try { tts?.stop() } catch (_: Exception) {}
    }

    override fun onCleared() {
        timerJob?.cancel()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        super.onCleared()
    }
}
