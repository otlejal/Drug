package com.example.hellocompose.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.hellocompose.model.ModelDownloadState
import com.example.hellocompose.speech.SpeechModels

/**
 * DEBUG ONLY. Starts a model download without touching the UI (for automation):
 *
 *   adb shell am broadcast -p com.example.hellocompose \
 *     -a com.example.hellocompose.DEBUG_DOWNLOAD --es modelId "ru-0.42"
 */
class DebugDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("modelId") ?: SpeechModels.DEFAULT_ID
        ModelDownloadState.start(context.applicationContext, SpeechModels.byId(id))
    }
}
