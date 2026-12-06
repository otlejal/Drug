package com.example.hellocompose.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.hellocompose.MainActivity
import com.example.hellocompose.R
import timber.log.Timber

object ReminderNotifier {

    private const val CHANNEL_REMINDER_SOUND = "reminders_sound"
    private const val CHANNEL_REMINDER_SILENT = "reminders_silent"
    private const val CHANNEL_TIMER_SOUND = "timers_sound"
    private const val CHANNEL_TIMER_SILENT = "timers_silent"
    const val CHANNEL_VOICE = "reminder_voice"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val sound = NotificationChannel(
            CHANNEL_REMINDER_SOUND,
            "Напоминания со звуком",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Напоминания, которые зовут звуком"
            enableVibration(true)
        }
        val silent = NotificationChannel(
            CHANNEL_REMINDER_SILENT,
            "Тихие напоминания",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Напоминания без звука"
            setSound(null, null)
            enableVibration(false)
        }
        val timerSound = NotificationChannel(
            CHANNEL_TIMER_SOUND,
            "Таймеры со звуком",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Завершение таймеров"
            enableVibration(true)
        }
        val timerSilent = NotificationChannel(
            CHANNEL_TIMER_SILENT,
            "Тихие таймеры",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        val voice = NotificationChannel(
            CHANNEL_VOICE,
            "Голосовые напоминания",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Служебное уведомление во время озвучивания"
            setSound(null, null)
        }
        manager.createNotificationChannels(
            listOf(sound, silent, timerSound, timerSilent, voice)
        )
    }

    fun show(context: Context, reminder: Reminder) {
        ensureChannels(context)
        val now = System.currentTimeMillis()
        val activeTimer = reminder.isTimer && !reminder.pending && reminder.triggerAt > now
        val title = when {
            reminder.isTimer && activeTimer -> "Таймер"
            reminder.isTimer -> "Таймер завершён"
            else -> "Напоминание"
        }
        val channel = when {
            reminder.isTimer && reminder.sound -> CHANNEL_TIMER_SOUND
            reminder.isTimer -> CHANNEL_TIMER_SILENT
            reminder.sound -> CHANNEL_REMINDER_SOUND
            else -> CHANNEL_REMINDER_SILENT
        }

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(Color.parseColor("#FFA000"))
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setContentIntent(openIntent(context, reminder))
            .setWhen(if (activeTimer) reminder.triggerAt else now)
            .setShowWhen(true)

        if (reminder.recurring && !reminder.isTimer) {
            builder.setSubText(ReminderSchedule.describe(reminder, now))
        }
        if (activeTimer) {
            builder.setUsesChronometer(true)
            builder.setChronometerCountDown(true)
        }
        if (!reminder.sound) {
            builder.setSound(null)
            builder.setVibrate(null)
            builder.setDefaults(0)
        }

        if (reminder.isTimer) {
            builder.addAction(
                R.drawable.ic_stat_reminder,
                "Стоп",
                action(context, reminder, ReminderReceiver.ACTION_STOP, 300)
            )
            builder.addAction(
                R.drawable.ic_stat_reminder,
                "+1 мин",
                action(context, reminder, ReminderReceiver.ACTION_PLUS_ONE, 400)
            )
        } else {
            builder.addAction(
                R.drawable.ic_stat_reminder,
                "Готово",
                action(context, reminder, ReminderReceiver.ACTION_DONE, 100)
            )
            builder.addAction(
                R.drawable.ic_stat_reminder,
                "Отложить 10 мин",
                action(context, reminder, ReminderReceiver.ACTION_SNOOZE, 200)
            )
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(reminder.notificationId, builder.build())
        }.onFailure { Timber.e(it, "Cannot show reminder notification") }
    }

    fun cancel(context: Context, reminder: Reminder) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(reminder.notificationId)
        }.onFailure { Timber.w(it, "Cannot cancel reminder notification") }
    }

    private fun openIntent(context: Context, reminder: Reminder): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_REMINDERS, true)
        }
        return PendingIntent.getActivity(
            context,
            reminder.notificationId + 900,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun action(
        context: Context,
        reminder: Reminder,
        action: String,
        offset: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderScheduler.EXTRA_ID, reminder.id)
        }
        return PendingIntent.getBroadcast(
            context,
            reminder.notificationId + offset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
