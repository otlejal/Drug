package com.example.hellocompose.schedule

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.hellocompose.reminders.ReminderPermissions
import timber.log.Timber

/**
 * Планирование запусков агента.
 *
 * Точное время задаёт AlarmManager (как у напоминаний), а сам агент выполняется
 * в WorkManager, чтобы не держать процесс и переживать короткие сворачивания.
 */
object ScheduleScheduler {

    const val ACTION_FIRE = "com.example.hellocompose.schedule.action.FIRE"
    const val EXTRA_ID = "schedule_id"

    fun scheduleNext(context: Context, schedule: AgentSchedule) {
        if (!schedule.enabled) {
            cancel(context, schedule.id)
            return
        }
        val next = ScheduleTime.nextAt(System.currentTimeMillis(), schedule)
        setAlarm(context, schedule.id, next)
    }

    fun cancel(context: Context, id: String) {
        val manager = context.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pending = pendingIntent(context, id, create = false) ?: return
        runCatching {
            manager.cancel(pending)
            pending.cancel()
        }.onFailure { Timber.w(it, "Cannot cancel agent schedule %s", id) }
    }

    /** Ставит будильник, если его ещё нет (не сбрасывает уже запланированный). */
    fun ensureScheduled(context: Context, schedule: AgentSchedule) {
        if (!schedule.enabled) return
        if (pendingIntent(context, schedule.id, create = false) != null) return
        scheduleNext(context, schedule)
    }

    fun rescheduleAll(context: Context, force: Boolean = false) {
        AgentScheduleRepository.init(context)
        AgentScheduleRepository.schedules.value.forEach { schedule ->
            if (!schedule.enabled) {
                cancel(context, schedule.id)
                return@forEach
            }
            if (force) scheduleNext(context, schedule) else ensureScheduled(context, schedule)
        }
    }

    /** Немедленный запуск (кнопка «Проверить» в UI). */
    fun runNow(context: Context, id: String) {
        enqueue(context, id, replace = true, force = true)
    }

    /** Вызывается из ScheduleAlarmReceiver. */
    fun enqueue(
        context: Context,
        id: String,
        replace: Boolean = false,
        force: Boolean = false
    ) {
        val data = Data.Builder()
            .putString(ScheduleWorker.KEY_ID, id)
            .putBoolean(ScheduleWorker.KEY_FORCE, force)
            .build()
        val request = OneTimeWorkRequestBuilder<ScheduleWorker>()
            .setInputData(data)
            .addTag("agent_schedule")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "agent-schedule-run-$id",
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request
        )
    }

    private fun setAlarm(context: Context, id: String, at: Long) {
        val manager = context.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pending = pendingIntent(context, id, create = true) ?: return
        val exact = ReminderPermissions.exactAlarmsGranted(context)
        val safeAt = if (at <= System.currentTimeMillis()) {
            System.currentTimeMillis() + 60_000L
        } else {
            at
        }
        runCatching {
            if (exact) {
                manager.setExactAndAllowWhileIdle(
                    android.app.AlarmManager.RTC_WAKEUP,
                    safeAt,
                    pending
                )
            } else {
                manager.setAndAllowWhileIdle(
                    android.app.AlarmManager.RTC_WAKEUP,
                    safeAt,
                    pending
                )
            }
        }.onFailure { Timber.e(it, "Cannot schedule agent run %s", id) }
    }

    private fun pendingIntent(
        context: Context,
        id: String,
        create: Boolean
    ): PendingIntent? {
        val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ID, id)
        }
        val flags = if (create) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, id.hashCode(), intent, flags)
    }
}
