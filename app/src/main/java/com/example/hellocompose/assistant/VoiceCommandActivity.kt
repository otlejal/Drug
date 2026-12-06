package com.example.hellocompose.assistant

import android.app.Activity
import android.os.Bundle
import com.example.hellocompose.MainActivity
import com.example.hellocompose.service.JarvisService
import com.example.hellocompose.service.UiPrefs

/**
 * Invisible entry point for system intents ACTION_ASSIST / ACTION_VOICE_COMMAND
 * (headset long-press, assistant gesture).
 *
 * Starts listening without showing the app. If the user enabled
 * "открывать экран по кнопке наушников", MainActivity is launched as well.
 */
class VoiceCommandActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        JarvisService.requestCommand(applicationContext)
        if (UiPrefs.openUiOnVoiceCommand(this)) {
            runCatching { startActivity(MainActivity.startIntent(this)) }
        }
        finish()
    }

    override fun onResume() {
        super.onResume()
        runCatching { overridePendingTransition(0, 0) }
    }
}
