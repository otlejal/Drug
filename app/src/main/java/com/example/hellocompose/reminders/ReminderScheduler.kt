package com.example.hellocompose.reminders

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import timber.log.Timber

/**
 * Точные будильники для напоминаний и таймеров.
 * Без разрешения SCHEDULE_EXACT_ALARM используем неточный режим.
 */
object ReminderScheduler {

    const val ACTION_FIRE = "com.example.hellocompose.reminders.action.FIRE"
    const val EXTRA_ID = "reminder_id"

    fun schedule(context: Context, reminder: Reminder) {
        if (!reminder.enabled || reminder.triggerAt <= 0L) return
        // Завершённый таймер и одноразовое напоминание не переставляем,
        // пока пользователь не нажмёт «Готово»/«Стоп».
        if (reminder.pending && (reminder.isTimer || !reminder.recurring)) return

        val manager = context.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pending = firePendingIntent(context, reminder)
        val exact = ReminderPermissions.exactAlarmsGranted(context)
        runCatching {
            if (exact) {
                if (Build.VERSION.SDK_INT >= 23) {
                    manager.setExactAndAllowWhileIdle(
                        android.app.AlarmManager.RTC_WAKEUP,
                        reminder.triggerAt,
                        pending
                    )
                } else {
                    manager.setExact(
                        android.app.AlarmManager.RTC_WAKEUP,
                        reminder.triggerAt,
                        pending
                    )
                }
            } else {
                if (Build.VERSION.SDK_INT >= 23) {
                    manager.setAndAllowWhileIdle(
                        android.app.AlarmManager.RTC_WAKEUP,
                        reminder.triggerAt,
                        pending
                    )
                } else {
                    manager.set(android.app.AlarmManager.RTC_WAKEUP, reminder.triggerAt, pending)
                }
            }
        }.onFailure { Timber.e(it, "Cannot schedule reminder %s", reminder.id) }
    }

    fun cancel(context: Context, reminder: Reminder) {
        val manager = context.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pending = firePendingIntent(context, reminder)
        runCatching {
            manager.cancel(pending)
            pending.cancel()
        }.onFailure { Timber.w(it, "Cannot cancel reminder %s", reminder.id) }
    }

    /**
     * Восстановление после перезагрузки, смены времени и обновления APK.
     * Просроченные срабатывания показываем сразу, повторяющиеся переносим вперёд.
     */
    fun rescheduleAll(context: Context) {
        ReminderRepository.init(context)
        ReminderNotifier.ensureChannels(context)
        val now = System.currentTimeMillis()

        ReminderRepository.reminders.value.forEach { reminder ->
            if (!reminder.enabled) return@forEach

            when {
                reminder.isTimer -> {
                    when {
                        reminder.pending -> ReminderNotifier.show(context, reminder)
                        reminder.triggerAt <= now -> {
                            val fired = ReminderRepository.onFired(reminder.id) ?: reminder
                            ReminderNotifier.show(context, fired)
                            if (fired.voice) ReminderAlertService.start(context, fired)
                        }
                        else -> schedule(context, reminder)
                    }
                }

                reminder.recurring -> {
                    val next = ReminderSchedule.nextAfter(now, reminder)
                    val fixed = if (next != null) reminder.copy(triggerAt = next) else reminder
                    ReminderRepository.update(fixed)
                    if (fixed.pending) ReminderNotifier.show(context, fixed)
                    schedule(context, fixed)
                }

                else -> {
                    when {
                        reminder.triggerAt <= now && !reminder.pending -> {
                            val fired = ReminderRepository.onFired(reminder.id) ?: reminder
                            ReminderNotifier.show(context, fired)
                            if (fired.voice) ReminderAlertService.start(context, fired)
                        }
                        reminder.pending -> ReminderNotifier.show(context, reminder)
                        else -> schedule(context, reminder)
                    }
                }
            }
        }
    }

    private fun firePendingIntent(context: Context, reminder: Reminder): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ID, reminder.id)
        }
        return PendingIntent.getBroadcast(
            context,
            reminder.notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
