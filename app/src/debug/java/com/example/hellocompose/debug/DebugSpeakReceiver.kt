package com.example.hellocompose.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.hellocompose.speech.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * DEBUG ONLY. Speaks text through the phone speaker so the wake-word pipeline can be
 * tested end-to-end (speaker -> microphone -> Vosk -> AI -> TTS).
 *
 *   adb shell am broadcast -p com.example.hellocompose \
 *     -a com.example.hellocompose.DEBUG_SPEAK --es text "Джарвис, сколько времени"
 */
class DebugSpeakReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = intent.getStringExtra("text") ?: return
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val speaker = Speaker(appContext)
                delay(500)
                speaker.speak(text)
                speaker.shutdown()
            } finally {
                pending.finish()
            }
        }
    }
}
