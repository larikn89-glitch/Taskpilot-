package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.RoutinesScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.viewmodel.TaskPilotViewModel
import kotlinx.coroutines.launch

enum class TaskPilotTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    AGENT(R.string.nav_agent, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_agent"),
    TASKS(R.string.nav_tasks, Icons.Rounded.Checklist, Icons.Outlined.Checklist, "nav_tasks"),
    ROUTINES(R.string.nav_routines, Icons.Rounded.Bolt, Icons.Outlined.Bolt, "nav_routines")
}

@Composable
fun TaskPilotApp(
    viewModel: TaskPilotViewModel = viewModel()
) {
    var activeTab by rememberSaveable { mutableStateOf(TaskPilotTab.AGENT) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val agentStatus by viewModel.agentStatus.collectAsStateWithLifecycle()
    val taskFilter by viewModel.taskFilter.collectAsStateWithLifecycle()
    val activeTimer by viewModel.activeTimer.collectAsStateWithLifecycle()
    val scheduledAlarms by viewModel.scheduledAlarms.collectAsStateWithLifecycle()
    val isTorchOn by viewModel.isTorchOn.collectAsStateWithLifecycle()

    val pendingTaskCount = remember(tasks) { tasks.count { !it.isCompleted } }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (activeTab != TaskPilotTab.AGENT) {
        BackHandler {
            activeTab = TaskPilotTab.AGENT
        }
    }

    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surface
        )
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TaskPilotTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        pendingCount = pendingTaskCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        TaskPilotTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        pendingCount = pendingTaskCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(targetState = activeTab, label = "tab_crossfade") { tab ->
                        when (tab) {
                            TaskPilotTab.AGENT -> AgentScreen(
                                messages = messages,
                                agentStatus = agentStatus,
                                settings = settings,
                                activeTimer = activeTimer,
                                scheduledAlarms = scheduledAlarms,
                                isTorchOn = isTorchOn,
                                showFirebaseNotice = viewModel.isUsingPlaceholderAi,
                                onSubmitCommand = viewModel::submitCommand,
                                onRunAction = viewModel::executeMessageAction,
                                onCancelAction = viewModel::cancelMessageAction,
                                onQuickControl = viewModel::runQuickControl,
                                onSpeak = viewModel::speakText,
                                onToggleTimerPause = viewModel::toggleTimerPause,
                                onDismissTimer = viewModel::dismissTimer,
                                onToggleAlarm = viewModel::toggleAlarm,
                                onRemoveAlarm = viewModel::removeAlarm,
                                onAutoExecuteChange = viewModel::setAutoExecute,
                                onVoiceReplyChange = viewModel::setVoiceReply,
                                onListeningChange = viewModel::setListening,
                                onClearHistory = viewModel::clearHistory,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )

                            TaskPilotTab.TASKS -> TasksScreen(
                                tasks = tasks,
                                filter = taskFilter,
                                onFilterChange = viewModel::setTaskFilter,
                                onAddTask = viewModel::addTask,
                                onToggleTask = viewModel::toggleTaskCompleted,
                                onDeleteTask = viewModel::deleteTask,
                                onAskAgentAboutTask = { task ->
                                    activeTab = TaskPilotTab.AGENT
                                    viewModel.completeTaskWithAgent(task)
                                }
                            )

                            TaskPilotTab.ROUTINES -> RoutinesScreen(
                                routines = routines,
                                notes = notes,
                                onRunRoutine = { routine ->
                                    activeTab = TaskPilotTab.AGENT
                                    viewModel.runRoutine(routine)
                                },
                                onAddRoutine = viewModel::addRoutine,
                                onDeleteRoutine = viewModel::deleteRoutine,
                                onAddNote = viewModel::addNote,
                                onDeleteNote = viewModel::deleteNote
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: TaskPilotTab,
    selected: Boolean,
    pendingCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == TaskPilotTab.TASKS && pendingCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(if (pendingCount > 9) "9+" else "$pendingCount")
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
    }
}
