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

    private const val CHANNEL_MORNING = "proactive_digest"
    private const val CHANNEL_EVENING = "proactive_evening"
    private const val NOTIFICATION_MORNING = 7101
    private const val NOTIFICATION_EVENING = 7102

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MORNING,
                "Утренняя сводка",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Просроченные задачи и напоминания, план на день"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_EVENING,
                "Вечерний дайджест",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Что осталось на сегодня и что запланировано на завтра"
            }
        )
    }

    fun show(context: Context, summary: ProactiveSummary) {
        notify(
            context = context,
            channel = CHANNEL_MORNING,
            notificationId = NOTIFICATION_MORNING,
            title = summary.title(),
            body = summary.body().ifBlank {
                "На сегодня нет просроченных задач и напоминаний."
            },
            subtext = "Утренняя сводка",
            prompt = summary.suggestions.firstOrNull()?.prompt
        )
    }

    fun showEvening(context: Context, summary: EveningSummary) {
        notify(
            context = context,
            channel = CHANNEL_EVENING,
            notificationId = NOTIFICATION_EVENING,
            title = summary.title(),
            body = summary.body().ifBlank { "На завтра ничего не запланировано." },
            subtext = "Вечерний дайджест",
            prompt = summary.suggestions.firstOrNull()?.prompt
        )
    }

    private fun notify(
        context: Context,
        channel: String,
        notificationId: Int,
        title: String,
        body: String,
        subtext: String,
        prompt: String?
    ) {
        if (!ReminderPermissions.notificationsGranted(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_NOTES, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSubText(subtext)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pending)
        if (!prompt.isNullOrBlank()) {
            val askIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_DRAFT, prompt)
            }
            val askPending = PendingIntent.getActivity(
                context,
                notificationId + 100,
                askIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Спросить", askPending)
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }
}
