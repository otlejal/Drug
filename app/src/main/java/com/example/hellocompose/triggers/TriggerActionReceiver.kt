package com.example.hellocompose.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Кнопка «Скрыть» в уведомлении триггера. */
class TriggerActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_DISMISS) {
            TriggerNotifier.cancel(context, intent.getIntExtra(EXTRA_ID, 0))
        }
    }

    companion object {
        const val ACTION_DISMISS = "com.example.hellocompose.triggers.action.DISMISS"
        const val EXTRA_ID = "notification_id"
    }
}
