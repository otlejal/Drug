package com.example.hellocompose.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.hellocompose.schedule.AgentScheduleRepository
import com.example.hellocompose.schedule.ScheduleScheduler
import com.example.hellocompose.proactive.ProactiveScheduler
import com.example.hellocompose.triggers.TriggerScheduler
import timber.log.Timber

/** Восстанавливает напоминания после перезагрузки и смены времени. */
class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            ReminderRepository.init(context)
            ReminderScheduler.rescheduleAll(context)
            AgentScheduleRepository.init(context)
            ScheduleScheduler.rescheduleAll(context, force = true)
            ProactiveScheduler.reschedule(context)
            TriggerScheduler.ensure(context)
        }.onFailure { Timber.e(it, "Cannot reschedule reminders after %s", intent.action) }
    }
}
