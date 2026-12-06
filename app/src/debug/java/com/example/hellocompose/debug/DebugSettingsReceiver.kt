package com.example.hellocompose.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.hellocompose.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * DEBUG ONLY. Writes settings without UI, for automated tests:
 *
 *   adb shell am broadcast -p com.example.hellocompose \
 *     -a com.example.hellocompose.DEBUG_SETTINGS \
 *     --es apiKey "sk-..." --es baseUrl "https://api.deepseek.com" --es model "deepseek-chat"
 */
class DebugSettingsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val current = repo.current()
                repo.save(
                    current.copy(
                        apiKey = if (intent.getBooleanExtra("clearApiKey", false)) {
                            ""
                        } else {
                            intent.getStringExtra("apiKey") ?: current.apiKey
                        },
                        baseUrl = intent.getStringExtra("baseUrl") ?: current.baseUrl,
                        model = intent.getStringExtra("model") ?: current.model,
                        wakeWord = intent.getStringExtra("wakeWord") ?: current.wakeWord,
                        modelId = intent.getStringExtra("modelId") ?: current.modelId,
                        voiceName = intent.getStringExtra("voiceName") ?: current.voiceName,
                        voiceReplyMode = intent.getStringExtra("voiceReplyMode")
                            ?: if (intent.getBooleanExtra("speakEnabled", current.voiceReplyMode != "never")) {
                                "auto"
                            } else {
                                "never"
                            },
                        modelKeepAliveMinutes = intent.getIntExtra(
                            "keepMinutes",
                            current.modelKeepAliveMinutes
                        ),
                        openUiOnVoiceCommand = intent.getBooleanExtra(
                            "openUiVoiceCommand",
                            current.openUiOnVoiceCommand
                        ),
                        mediaButtonAction = intent.getStringExtra("mediaButtonAction")
                            ?: current.mediaButtonAction,
                        mcpServers = if (intent.getBooleanExtra("clearMcp", false)) {
                            ""
                        } else {
                            intent.getStringExtra("mcpServers") ?: current.mcpServers
                        },
                        autoOpen = intent.getBooleanExtra("autoOpen", current.autoOpen)
                    )
                )
            } finally {
                pending.finish()
            }
        }
    }
}
