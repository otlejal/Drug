package com.example.hellocompose.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles action buttons from the foreground notification.
 */
class JarvisControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_START -> JarvisService.start(context)
            ACTION_STOP -> JarvisService.stop(context)
        }
    }

    companion object {
        const val ACTION_START = "com.example.hellocompose.action.START"
        const val ACTION_STOP = "com.example.hellocompose.action.STOP"
    }
}
