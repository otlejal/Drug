package com.example.hellocompose.proactive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.reminders.ReminderRepository
import com.example.hellocompose.service.UiPrefs
import timber.log.Timber

/**
 * Локальная утренняя сводка: без ИИ, без токенов и без сети.
 * Просроченные задачи/напоминания + то, что запланировано на сегодня.
 */
class ProactiveWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        NotesRepository.init(app)
        ReminderRepository.init(app)
        ProactiveNotifier.ensureChannel(app)

        val force = inputData.getBoolean(KEY_FORCE, false)
        if (!UiPrefs.proactiveEnabled(app) && !force) {
            ProactiveScheduler.reschedule(app)
            return Result.success()
        }
        if (!ReminderPermissions.notificationsGranted(app)) {
            Timber.i("Proactive digest skipped: notifications disabled")
            ProactiveScheduler.reschedule(app)
            return Result.success()
        }

        val now = System.currentTimeMillis()
        if (!ProactiveState.shouldSend(app, now, force)) {
            ProactiveScheduler.reschedule(app)
            return Result.success()
        }

        val (dayStart, dayEnd) = ProactiveTime.dayRange(now)
        val summary = ProactiveSummaryBuilder.build(
            tasks = NotesRepository.tasks.value,
            reminders = ReminderRepository.reminders.value,
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        if (summary.hasContent || force) {
            ProactiveNotifier.show(app, summary)
            if (!force) ProactiveState.markSent(app, now)
        }
        ProactiveScheduler.reschedule(app)
        return Result.success()
    }

    companion object {
        const val KEY_FORCE = "force"
    }
}
