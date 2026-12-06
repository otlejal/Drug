package com.example.hellocompose.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

/** Восстанавливает напоминания после перезагрузки и смены времени. */
class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            ReminderRepository.init(context)
            ReminderScheduler.rescheduleAll(context)
        }.onFailure { Timber.e(it, "Cannot reschedule reminders after %s", intent.action) }
    }
}
