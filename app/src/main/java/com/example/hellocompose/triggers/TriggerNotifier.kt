package com.example.hellocompose.triggers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.hellocompose.MainActivity
import com.example.hellocompose.R
import com.example.hellocompose.reminders.ReminderPermissions

/** Уведомления событийных триггеров: просроченная задача или событие календаря. */
object TriggerNotifier {

    private const val CHANNEL_ID = "event_triggers"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "События",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Просроченные задачи, события календаря, места и Bluetooth"
        }
        manager.createNotificationChannel(channel)
    }

    fun show(context: Context, candidate: TriggerCandidate) {
        if (!ReminderPermissions.notificationsGranted(context)) return
        ensureChannel(context)
        val notificationId = idFor(candidate.key)

        val open = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (candidate.openNotes) putExtra(MainActivity.EXTRA_OPEN_NOTES, true)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notificationId,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismiss = Intent(context, TriggerActionReceiver::class.java).apply {
            action = TriggerActionReceiver.ACTION_DISMISS
            putExtra(TriggerActionReceiver.EXTRA_ID, notificationId)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            dismiss,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(candidate.title)
            .setContentText(candidate.body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(candidate.body))
            .setSubText(
                when (candidate.kind) {
                    "event" -> "Календарь"
                    "place" -> "Рядом"
                    "bluetooth" -> "Bluetooth"
                    "car" -> "Машина"
                    else -> "Задачи"
                }
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "Разобрать", openPending)
            .addAction(0, "Скрыть", dismissPending)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    fun cancel(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    fun idFor(key: String): Int = key.hashCode() and 0x7fffffff
}
