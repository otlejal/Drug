package com.example.hellocompose.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

/** AlarmManager сработал — ставим запуск агента в WorkManager. */
class ScheduleAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(ScheduleScheduler.EXTRA_ID) ?: return
        runCatching {
            // Снимаем отработавший PendingIntent, чтобы после сбоя можно было
            // восстановить расписание при следующем запуске приложения.
            ScheduleScheduler.cancel(context.applicationContext, id)
            ScheduleScheduler.enqueue(context.applicationContext, id)
        }.onFailure { Timber.e(it, "Cannot enqueue agent schedule %s", id) }
    }
}
