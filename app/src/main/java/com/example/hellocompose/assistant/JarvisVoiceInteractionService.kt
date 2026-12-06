package com.example.hellocompose.assistant

import android.service.voice.VoiceInteractionService
import timber.log.Timber

/**
 * Makes Jarvis selectable as the system "Digital assistant".
 * Required for long-press on headset buttons and system assist gestures.
 */
class JarvisVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Timber.i("Voice interaction service is ready")
    }
}
