package com.example.hellocompose.assistant

import android.content.Context
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.example.hellocompose.service.JarvisService
import timber.log.Timber

class JarvisSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        Timber.i("Assistant: new session")
        return JarvisSession(this)
    }
}

/**
 * The session the system shows when Jarvis is invoked as the assistant
 * (headset long-press, power/lock-screen gesture, ASSIST intent).
 *
 * The session itself has no UI: it starts listening for one command and hides,
 * so the normal "Слушаю..." flow (and TTS answer) takes over.
 */
class JarvisSession(context: Context) : VoiceInteractionSession(context) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        Timber.i("Assistant: session shown, requesting command")
        runCatching { JarvisService.requestCommand(context) }
            .onFailure { Timber.e(it, "Assistant: failed to start JarvisService") }
        hide()
    }
}
