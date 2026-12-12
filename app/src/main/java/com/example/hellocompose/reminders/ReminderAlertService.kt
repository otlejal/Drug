package com.example.hellocompose.reminders

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.hellocompose.R
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.speech.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Короткий foreground-сервис, который озвучивает напоминание.
 * Android 12+ ограничивает фоновый TTS, поэтому используем FGS shortService.
 */
class ReminderAlertService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var speaker: Speaker? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(EXTRA_TEXT).orEmpty()
        if (text.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        ReminderNotifier.ensureChannels(this)
        val notification = buildServiceNotification()
        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        }.onFailure {
            Timber.w(it, "Cannot start reminder alert service")
            stopSelf()
            return START_NOT_STICKY
        }

        scope.launch {
            val settings = runCatching {
                SettingsRepository(applicationContext).current()
            }.getOrNull()
            val tts = Speaker(applicationContext, settings?.ttsEngine.orEmpty())
            speaker = tts
            tts.preferredVoice = settings?.voiceName
            runCatching { tts.speak(text) }
                .onFailure { Timber.w(it, "Reminder TTS failed") }
            tts.shutdown()
            speaker = null
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        speaker?.shutdown()
        speaker = null
        super.onDestroy()
    }

    private fun buildServiceNotification(): Notification =
        NotificationCompat.Builder(this, ReminderNotifier.CHANNEL_VOICE)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("Друг")
            .setContentText("Озвучиваю напоминание")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .build()

    companion object {
        private const val NOTIFICATION_ID = 7311
        private const val EXTRA_TEXT = "text"

        fun start(context: Context, reminder: Reminder) {
            val text = if (reminder.isTimer) {
                "Таймер завершён. ${reminder.text}".trim()
            } else {
                "Напоминание. ${reminder.text}".trim()
            }
            val intent = Intent(context, ReminderAlertService::class.java)
                .putExtra(EXTRA_TEXT, text)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { Timber.w(it, "Cannot launch reminder alert service") }
        }
    }
}
