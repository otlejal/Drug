package com.example.hellocompose.schedule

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
import timber.log.Timber

/** Уведомление с результатом запуска агента по расписанию. */
object ScheduleNotifier {

    private const val CHANNEL_ID = "agent_schedules"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Расписание агента",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Результаты задач, которые Друг выполняет по расписанию"
        }
        manager.createNotificationChannel(channel)
    }

    fun show(context: Context, schedule: AgentSchedule) {
        ensureChannel(context)
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val title = when (schedule.lastStatus) {
            "FAILED" -> "${schedule.title}: ошибка"
            "BUDGET" -> "${schedule.title}: лимит"
            "CANCELLED" -> "${schedule.title}: остановлено"
            else -> schedule.title
        }
        val text = schedule.lastAnswer.ifBlank {
            when (schedule.lastStatus) {
                "FAILED" -> "Не удалось выполнить задачу"
                "CANCELLED" -> "Запуск остановлен"
                "BUDGET" -> "Закончился лимит шагов"
                else -> "Готово"
            }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (schedule.branchId.isNotBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_BRANCH, schedule.branchId)
            }
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId(schedule.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(text.take(200))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setSubText("Расписание · ${schedule.describeTime()}")
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId(schedule.id), notification)
        }.onFailure { Timber.w(it, "Cannot show agent schedule notification") }
    }

    fun cancel(context: Context, id: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId(id))
        }
    }

    private fun notificationId(id: String): Int = ("agent-schedule:$id").hashCode() and 0x7FFFFFFF
}
