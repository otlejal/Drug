package com.example.hellocompose.proactive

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

object ProactiveNotifier {

    private const val CHANNEL_ID = "proactive_digest"
    private const val NOTIFICATION_ID = 7101

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Утренняя сводка",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Просроченные задачи и напоминания, план на день"
        }
        manager.createNotificationChannel(channel)
    }

    fun show(context: Context, summary: ProactiveSummary) {
        if (!ReminderPermissions.notificationsGranted(context)) return
        ensureChannel(context)
        val body = summary.body().ifBlank { "На сегодня нет просроченных задач и напоминаний." }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_NOTES, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            7101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(summary.title())
            .setContentText(body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSubText("Утренняя сводка")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
