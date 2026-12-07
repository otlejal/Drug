package com.example.hellocompose.proactive

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.service.UiPrefs
import timber.log.Timber

/**
 * Утренняя сводка: AlarmManager задаёт точное время, WorkManager выполняет
 * локальную сборку без обращения к ИИ.
 */
object ProactiveScheduler {

    const val ACTION_FIRE = "com.example.hellocompose.proactive.action.FIRE"

    fun reschedule(context: Context) {
        if (!UiPrefs.proactiveEnabled(context)) {
            cancel(context)
            return
        }
        val at = ProactiveTime.nextAt(System.currentTimeMillis(), UiPrefs.proactiveMinute(context))
        setAlarm(context, at)
    }

    fun runNow(context: Context) {
        enqueue(context, force = true)
    }

    fun enqueue(context: Context, force: Boolean) {
        val data = Data.Builder()
            .putBoolean(ProactiveWorker.KEY_FORCE, force)
            .build()
        val request = OneTimeWorkRequestBuilder<ProactiveWorker>()
            .setInputData(data)
            .addTag("proactive_digest")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "proactive-digest-run",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun setAlarm(context: Context, at: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        val exact = ReminderPermissions.exactAlarmsGranted(context)
        runCatching {
            if (exact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }.onFailure { Timber.e(it, "Cannot schedule proactive digest") }
    }

    private fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ProactiveReceiver::class.java).apply { action = ACTION_FIRE },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching {
            manager.cancel(pending)
            pending.cancel()
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ProactiveReceiver::class.java).apply {
            action = ACTION_FIRE
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private const val REQUEST_CODE = 7101
}
