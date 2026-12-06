package com.example.hellocompose.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

/**
 * Fallback receiver for ACTION_MEDIA_BUTTON (older devices / when no MediaSession
 * is selected as the media-button target, e.g. right after boot on some OEM ROMs).
 */
class JarvisMediaButtonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MEDIA_BUTTON) {
            Timber.i("Media button broadcast received")
            JarvisService.onMediaButtonPressed(context)
        }
    }
}
