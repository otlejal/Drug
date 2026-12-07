package com.example.hellocompose.triggers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.reminders.ReminderPermissions
import timber.log.Timber

/**
 * Локальная проверка событий: просроченные задачи, события календаря за 15 минут
 * и GPS-места. Bluetooth и автомобильный док приходят отдельным receiver.
 * Работает без ИИ и сети; уведомления не приходят в тихие часы.
 */
class TriggerWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val settings = SettingsRepository(app).current()
        val force = inputData.getBoolean(KEY_FORCE, false)
        if (!settings.triggersEnabled) return Result.success()
        if (!ReminderPermissions.notificationsGranted(app)) {
            Timber.i("Event triggers skipped: notifications disabled")
            return Result.success()
        }
        val now = System.currentTimeMillis()
        if (!force && QuietHours.isQuiet(settings, now)) {
            Timber.i("Event triggers skipped: quiet hours")
            return Result.success()
        }

        NotesRepository.init(app)
        GeoPlaceRepository.init(app)
        TriggerLog.init(app)
        val tasks = if (settings.triggerOverdueTasks) {
            TriggerRules.overdueTasks(NotesRepository.tasks.value, now)
        } else {
            emptyList()
        }
        val events = if (settings.triggerCalendarSoon) {
            TriggerRules.upcomingEvents(TriggerCalendar.upcoming(app, now), now)
        } else {
            emptyList()
        }
        val places = if (settings.triggerNearbyPlaces) {
            val location = LocationTrigger.currentLocation(app)
            if (location == null) {
                emptyList()
            } else {
                TriggerRules.nearbyPlaces(
                    GeoPlaceRepository.places.value,
                    location.latitude,
                    location.longitude,
                    now
                )
            }
        } else {
            emptyList()
        }

        (tasks.take(3) + events.take(3) + places.take(2)).take(5).forEach { candidate ->
            if (force || TriggerState.shouldFire(app, candidate.key, now, candidate.cooldownMs)) {
                TriggerState.markFired(app, candidate.key, now)
                TriggerNotifier.show(app, candidate)
                TriggerLog.record(app, candidate, now)
                Timber.i("Trigger fired: %s", candidate.key)
            }
        }
        return Result.success()
    }

    companion object {
        const val KEY_FORCE = "force"
    }
}
