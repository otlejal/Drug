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
 * Утренняя сводка и вечерний дайджест: AlarmManager задаёт точное время,
 * WorkManager выполняет локальную сборку без обращения к ИИ.
 */
object ProactiveScheduler {

    const val ACTION_FIRE = "com.example.hellocompose.proactive.action.FIRE"
    const val EXTRA_KIND = "kind"

    fun reschedule(context: Context) {
        scheduleKind(
            context = context,
            kind = ProactiveState.KIND_MORNING,
            enabled = UiPrefs.proactiveEnabled(context),
            minute = UiPrefs.proactiveMinute(context),
            requestCode = REQUEST_MORNING
        )
        scheduleKind(
            context = context,
            kind = ProactiveState.KIND_EVENING,
            enabled = UiPrefs.eveningDigestEnabled(context),
            minute = UiPrefs.eveningDigestMinute(context),
            requestCode = REQUEST_EVENING
        )
    }

    fun runNow(context: Context, kind: String = ProactiveState.KIND_MORNING) {
        enqueue(context, force = true, kind = kind)
    }

    fun enqueue(
        context: Context,
        force: Boolean,
        kind: String = ProactiveState.KIND_MORNING
    ) {
        val data = Data.Builder()
            .putBoolean(ProactiveWorker.KEY_FORCE, force)
            .putString(ProactiveWorker.KEY_KIND, kind)
            .build()
        val request = OneTimeWorkRequestBuilder<ProactiveWorker>()
            .setInputData(data)
            .addTag("proactive_digest")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "proactive-digest-run-$kind",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun scheduleKind(
        context: Context,
        kind: String,
        enabled: Boolean,
        minute: Int,
        requestCode: Int
    ) {
        if (!enabled) {
            cancelKind(context, kind, requestCode)
            return
        }
        val at = ProactiveTime.nextAt(System.currentTimeMillis(), minute)
        setAlarm(context, at, kind, requestCode)
    }

    private fun setAlarm(context: Context, at: Long, kind: String, requestCode: Int) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context, kind, requestCode) ?: return
        val exact = ReminderPermissions.exactAlarmsGranted(context)
        runCatching {
            if (exact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }.onFailure { Timber.e(it, "Cannot schedule proactive digest") }
    }

    private fun cancelKind(context: Context, kind: String, requestCode: Int) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(
            context,
            kind,
            requestCode,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching {
            manager.cancel(pending)
            pending.cancel()
        }
    }

    private fun pendingIntent(
        context: Context,
        kind: String,
        requestCode: Int,
        flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ): PendingIntent? {
        val intent = Intent(context, ProactiveReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_KIND, kind)
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private const val REQUEST_MORNING = 7101
    private const val REQUEST_EVENING = 7102
}
