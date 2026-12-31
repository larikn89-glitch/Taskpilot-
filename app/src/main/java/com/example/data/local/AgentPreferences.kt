package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.agentDataStore by preferencesDataStore(name = "taskpilot_prefs")

data class AgentSettings(
    val autoExecute: Boolean = false, // Ask permission first by default
    val voiceReply: Boolean = true    // Speak replies aloud by default
)

class AgentPreferences(private val context: Context) {
    private val autoExecuteKey = booleanPreferencesKey("auto_execute_v2")
    private val voiceReplyKey = booleanPreferencesKey("voice_reply_v2")

    val settings: Flow<AgentSettings> = context.agentDataStore.data.map { prefs ->
        AgentSettings(
            autoExecute = prefs[autoExecuteKey] ?: false,
            voiceReply = prefs[voiceReplyKey] ?: true
        )
    }

    suspend fun setAutoExecute(enabled: Boolean) {
        context.agentDataStore.edit { prefs ->
            prefs[autoExecuteKey] = enabled
        }
    }

    suspend fun setVoiceReply(enabled: Boolean) {
        context.agentDataStore.edit { prefs ->
            prefs[voiceReplyKey] = enabled
        }
    }
}
