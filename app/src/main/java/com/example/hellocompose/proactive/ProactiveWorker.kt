package com.example.hellocompose.proactive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.reminders.ReminderRepository
import com.example.hellocompose.service.UiPrefs
import com.example.hellocompose.triggers.QuietHours
import timber.log.Timber

/**
 * Локальная сводка: без ИИ, без токенов и без сети.
 * Утром — просроченные задачи и план на день; вечером — остаток и планы на завтра.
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

        val kind = inputData.getString(KEY_KIND) ?: ProactiveState.KIND_MORNING
        val force = inputData.getBoolean(KEY_FORCE, false)
        val enabled = if (kind == ProactiveState.KIND_EVENING) {
            UiPrefs.eveningDigestEnabled(app)
        } else {
            UiPrefs.proactiveEnabled(app)
        }
        if (!enabled && !force) {
            ProactiveScheduler.reschedule(app)
            return Result.success()
        }
        if (!ReminderPermissions.notificationsGranted(app)) {
            Timber.i("Proactive digest skipped: notifications disabled")
            ProactiveScheduler.reschedule(app)
            return Result.success()
        }

        val now = System.currentTimeMillis()
        val settings = SettingsRepository(app).current()
        if (!force && QuietHours.isQuiet(settings, now)) {
            Timber.i("Proactive digest skipped: quiet hours")
            ProactiveScheduler.reschedule(app)
            return Result.success()
        }
        if (!ProactiveState.shouldSend(app, kind, now, force)) {
            ProactiveScheduler.reschedule(app)
            return Result.success()
        }

        if (kind == ProactiveState.KIND_EVENING) {
            val (start, end) = ProactiveTime.tomorrowRange(now)
            val summary = EveningSummaryBuilder.build(
                tasks = NotesRepository.tasks.value,
                reminders = ReminderRepository.reminders.value,
                now = now,
                tomorrowStart = start,
                tomorrowEnd = end
            )
            if (summary.hasContent || force) {
                ProactiveNotifier.showEvening(app, summary)
                if (!force) ProactiveState.markSent(app, kind, now)
            }
        } else {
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
                if (!force) ProactiveState.markSent(app, kind, now)
            }
        }
        ProactiveScheduler.reschedule(app)
        return Result.success()
    }

    companion object {
        const val KEY_FORCE = "force"
        const val KEY_KIND = "kind"
    }
}
