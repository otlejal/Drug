package com.example.hellocompose.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_ID) ?: return
        ReminderRepository.init(context)
        val reminder = ReminderRepository.find(id) ?: return

        runCatching {
            when (intent.action) {
                ReminderScheduler.ACTION_FIRE -> fire(context, reminder)
                ACTION_DONE -> done(context, reminder)
                ACTION_SNOOZE -> snooze(context, reminder)
                ACTION_STOP -> stop(context, reminder)
                ACTION_PLUS_ONE -> plusOne(context, reminder)
            }
        }.onFailure { Timber.e(it, "Reminder action failed: %s", intent.action) }
    }

    private fun fire(context: Context, reminder: Reminder) {
        if (!reminder.enabled) return
        // Отменяем старое уведомление, чтобы новое срабатывание снова подало звук.
        ReminderNotifier.cancel(context, reminder)
        val fired = ReminderRepository.onFired(reminder.id) ?: return
        ReminderNotifier.show(context, fired)
        if (fired.voice) ReminderAlertService.start(context, fired)
        if (fired.kind == ReminderKind.REMINDER &&
            fired.recurring &&
            fired.triggerAt > System.currentTimeMillis()
        ) {
            ReminderScheduler.schedule(context, fired)
        }
    }

    private fun done(context: Context, reminder: Reminder) {
        ReminderNotifier.cancel(context, reminder)
        ReminderScheduler.cancel(context, reminder)
        val updated = ReminderRepository.complete(reminder.id) ?: return
        if (updated.enabled) ReminderScheduler.schedule(context, updated)
    }

    private fun snooze(context: Context, reminder: Reminder) {
        ReminderNotifier.cancel(context, reminder)
        ReminderScheduler.cancel(context, reminder)
        val updated = ReminderRepository.snooze(reminder.id, 10) ?: return
        ReminderScheduler.schedule(context, updated)
    }

    private fun stop(context: Context, reminder: Reminder) {
        ReminderNotifier.cancel(context, reminder)
        ReminderScheduler.cancel(context, reminder)
        ReminderRepository.delete(reminder.id)
    }

    private fun plusOne(context: Context, reminder: Reminder) {
        ReminderNotifier.cancel(context, reminder)
        ReminderScheduler.cancel(context, reminder)
        val updated = ReminderRepository.extendTimer(reminder.id, 1) ?: return
        ReminderNotifier.show(context, updated)
        ReminderScheduler.schedule(context, updated)
    }

    companion object {
        const val ACTION_DONE = "com.example.hellocompose.reminders.action.DONE"
        const val ACTION_SNOOZE = "com.example.hellocompose.reminders.action.SNOOZE"
        const val ACTION_STOP = "com.example.hellocompose.reminders.action.STOP"
        const val ACTION_PLUS_ONE = "com.example.hellocompose.reminders.action.PLUS_ONE"
    }
}
