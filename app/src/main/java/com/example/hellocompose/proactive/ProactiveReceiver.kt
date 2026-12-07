package com.example.hellocompose.proactive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

/** Получает ежедневный alarm и передаёт работу WorkManager. */
class ProactiveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(ProactiveScheduler.EXTRA_KIND)
            ?: ProactiveState.KIND_MORNING
        runCatching { ProactiveScheduler.enqueue(context, force = false, kind = kind) }
            .onFailure { Timber.e(it, "Cannot enqueue proactive digest") }
    }
}
