package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.automation.ActiveTimer
import com.example.automation.AgentAction
import com.example.automation.AgentStatus
import com.example.automation.ScheduledAlarm
import com.example.automation.formatClockCountdown
import com.example.data.local.AgentMessageEntity
import com.example.data.local.AgentSettings
import com.example.ui.screens.components.AgentMessageItem
import com.example.ui.screens.components.AgentSettingsDialog

private val QuickPrompts = listOf(
    "10 sec timer" to "10s Timer",
    "Add task: Market jaana" to "Add Task",
    "Subah 7 baje alarm laga do" to "7 AM Alarm",
    "25 * 4" to "Calc 25×4",
    "Time kya hai?" to "Live Time",
    "Morning routine chalao" to "Morning Flow",
    "Save note: Meeting pin 4820" to "Save Note"
)

@Composable
fun AgentScreen(
    messages: List<AgentMessageEntity>,
    agentStatus: AgentStatus,
    settings: AgentSettings,
    activeTimer: ActiveTimer?,
    scheduledAlarms: List<ScheduledAlarm>,
    isTorchOn: Boolean,
    showFirebaseNotice: Boolean,
    onSubmitCommand: (String) -> Unit,
    onRunAction: (AgentMessageEntity) -> Unit,
    onCancelAction: (AgentMessageEntity) -> Unit,
    onQuickControl: (AgentAction) -> Unit,
    onSpeak: (String) -> Unit,
    onToggleTimerPause: () -> Unit,
    onDismissTimer: () -> Unit,
    onToggleAlarm: (Long) -> Unit,
    onRemoveAlarm: (Long) -> Unit,
    onAutoExecuteChange: (Boolean) -> Unit,
    onVoiceReplyChange: (Boolean) -> Unit,
    onListeningChange: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var commandInput by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val micDeniedText = stringResource(R.string.mic_permission_denied)
    val speechUnavailableText = stringResource(R.string.speech_not_available)

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onListeningChange(false)
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            onSubmitCommand(spoken)
        }
    }

    val startVoiceCapture: () -> Unit = {
        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your task or command")
        }
        try {
            onListeningChange(true)
            speechLauncher.launch(speechIntent)
        } catch (_: Exception) {
            onListeningChange(false)
            onShowMessage(speechUnavailableText)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceCapture() else onShowMessage(micDeniedText)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val previewOrb = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_agent_orb)
    } else {
        null
    }

    val pulseTransition = rememberInfiniteTransition(label = "orb_pulse")
    val orbScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (agentStatus == AgentStatus.READY) 1.03f else 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (agentStatus == AgentStatus.READY) 2200 else 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_scale"
    )

    val statusLabel = when (agentStatus) {
        AgentStatus.READY -> stringResource(R.string.agent_status_ready)
        AgentStatus.EXECUTING -> stringResource(R.string.agent_status_running)
        AgentStatus.LISTENING -> stringResource(R.string.agent_status_listening)
    }
    val statusColor = when (agentStatus) {
        AgentStatus.READY -> MaterialTheme.colorScheme.tertiary
        AgentStatus.EXECUTING -> MaterialTheme.colorScheme.primary
        AgentStatus.LISTENING -> MaterialTheme.colorScheme.secondary
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            // Command Center Header
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .scale(orbScale)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            AsyncImage(
                                model = R.drawable.img_agent_orb,
                                contentDescription = stringResource(R.string.cd_agent_orb),
                                placeholder = previewOrb,
                                error = previewOrb,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.agent_auto_mode),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Switch(
                                checked = settings.autoExecute,
                                onCheckedChange = onAutoExecuteChange,
                                modifier = Modifier.testTag("auto_execute_toggle")
                            )
                        }

                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.agent_settings),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (showFirebaseNotice) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.firebase_notice_title) + " — local timers, tasks, alarms & mobile controls run live.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    // One-Tap Mobile Control Deck
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { onQuickControl(AgentAction.SetTorch(!isTorchOn)) },
                            label = { Text(if (isTorchOn) "Torch ON" else "Torch", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isTorchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                    contentDescription = "Toggle flashlight",
                                    tint = if (isTorchOn) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = if (isTorchOn) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
                            ),
                            modifier = Modifier.testTag("ctrl_torch")
                        )
                        AssistChip(
                            onClick = { onQuickControl(AgentAction.OpenSystemPanel("internet", "Internet & Wi-Fi")) },
                            label = { Text("Wi-Fi", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Wifi, contentDescription = "Open Wi-Fi panel", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("ctrl_wifi")
                        )
                        AssistChip(
                            onClick = { onQuickControl(AgentAction.OpenSystemPanel("volume", "Volume Panel")) },
                            label = { Text("Volume", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Open volume panel", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("ctrl_volume")
                        )
                        AssistChip(
                            onClick = { onQuickControl(AgentAction.SetVolume("MUTE")) },
                            label = { Text("Mute", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.VolumeMute, contentDescription = "Mute volume", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("ctrl_mute")
                        )
                        AssistChip(
                            onClick = { onQuickControl(AgentAction.VibratePhone) },
                            label = { Text("Vibrate", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Vibration, contentDescription = "Vibrate phone", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("ctrl_vibrate")
                        )
                        AssistChip(
                            onClick = { onQuickControl(AgentAction.OpenApp("camera", "Camera")) },
                            label = { Text("Camera", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = "Open camera", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("ctrl_camera")
                        )
                        AssistChip(
                            onClick = { onQuickControl(AgentAction.OpenApp("settings", "Settings")) },
                            label = { Text("Settings", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Settings, contentDescription = "Open settings", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("ctrl_settings")
                        )
                    }
                }
            }

            // Live In-App Timer Card
            AnimatedVisibility(visible = activeTimer != null) {
                activeTimer?.let { timer ->
                    val progress = if (timer.totalSeconds == 0) 0f else {
                        1f - (timer.remainingSeconds.toFloat() / timer.totalSeconds.toFloat())
                    }
                    Surface(
                        color = if (timer.isFinished) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (timer.isFinished) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("live_timer_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = null,
                                        tint = if (timer.isFinished) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (timer.isFinished) "DONE" else formatClockCountdown(timer.remainingSeconds),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = timer.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (!timer.isFinished) {
                                    IconButton(
                                        onClick = onToggleTimerPause,
                                        modifier = Modifier.testTag("timer_pause_button")
                                    ) {
                                        Icon(
                                            imageVector = if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (timer.isRunning) "Pause timer" else "Resume timer"
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onDismissTimer,
                                    modifier = Modifier.testTag("timer_dismiss_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss timer"
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }

            // Active Scheduled Alarms Strip
            AnimatedVisibility(visible = scheduledAlarms.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    scheduledAlarms.forEach { alarm ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (alarm.enabled) MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.testTag("alarm_pill_${alarm.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Alarm,
                                    contentDescription = null,
                                    tint = if (alarm.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${alarm.formattedTime} • ${alarm.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(
                                    onClick = { onToggleAlarm(alarm.id) },
                                    modifier = Modifier.testTag("toggle_alarm_${alarm.id}")
                                ) {
                                    Text(
                                        text = if (alarm.enabled) "ON" else "OFF",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (alarm.enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveAlarm(alarm.id) },
                                    modifier = Modifier.testTag("remove_alarm_${alarm.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove alarm",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Execution Stream
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(messages, key = { it.id }) { msg ->
                    AgentMessageItem(
                        message = msg,
                        onRunAction = onRunAction,
                        onCancelAction = onCancelAction,
                        onSpeak = onSpeak
                    )
                }
            }

            // Quick Action Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickPrompts.forEach { (command, chipLabel) ->
                    AssistChip(
                        onClick = { onSubmitCommand(command) },
                        label = { Text(text = chipLabel, style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("quick_chip_${chipLabel.lowercase().replace(" ", "_")}")
                    )
                }
            }

            // Composer Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) startVoiceCapture() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.testTag("voice_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.agent_voice),
                            tint = if (agentStatus == AgentStatus.LISTENING) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }

                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.agent_input_hint),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandInput.isNotBlank()) {
                                    onSubmitCommand(commandInput)
                                    commandInput = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_input_field")
                    )

                    FilledIconButton(
                        onClick = {
                            if (commandInput.isNotBlank()) {
                                onSubmitCommand(commandInput)
                                commandInput = ""
                            }
                        },
                        enabled = commandInput.isNotBlank() && agentStatus != AgentStatus.EXECUTING,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("send_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.agent_send)
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        AgentSettingsDialog(
            settings = settings,
            onAutoExecuteChange = onAutoExecuteChange,
            onVoiceReplyChange = onVoiceReplyChange,
            onClearHistory = onClearHistory,
            onDismiss = { showSettings = false }
        )
    }
}
