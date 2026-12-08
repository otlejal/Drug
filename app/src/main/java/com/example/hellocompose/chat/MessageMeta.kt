package com.example.hellocompose.chat

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Подписи под сообщениями: время отправки и скорость ответа.
 * Время — сегодня «18:42», вчера «вчера 18:42», старше — «07.12 18:42».
 */
object MessageMeta {

    fun time(ts: Long, now: Long = System.currentTimeMillis()): String {
        if (ts <= 0L) return ""
        val zone = java.util.TimeZone.getDefault()
        val nowCal = Calendar.getInstance(zone).apply { timeInMillis = now }
        val messageCal = Calendar.getInstance(zone).apply { timeInMillis = ts }
        val format = SimpleDateFormat("HH:mm", Locale.getDefault())
        val sameDay = nowCal.get(Calendar.YEAR) == messageCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == messageCal.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return format.format(Date(ts))
        val yesterday = Calendar.getInstance(zone).apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val isYesterday = yesterday.get(Calendar.YEAR) == messageCal.get(Calendar.YEAR) &&
            yesterday.get(Calendar.DAY_OF_YEAR) == messageCal.get(Calendar.DAY_OF_YEAR)
        return if (isYesterday) {
            "вчера " + format.format(Date(ts))
        } else {
            SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(ts))
        }
    }

    /**
     * Строка под ответом ИИ:
     * «18:42 · 142 ток · 8,4 с · 17 ток/с».
     * Без usage — только время и длительность; без времени генерации — только время.
     */
    fun line(message: ChatMessage, now: Long = System.currentTimeMillis()): String {
        val time = time(message.ts, now)
        if (time.isBlank()) return ""
        val tokens = message.completionTokens
        val elapsedMs = message.generationMs
        if (elapsedMs <= 0L) return time
        val seconds = elapsedMs / 1000.0
        val secondsText = String.format(Locale.US, "%.1f", seconds).replace('.', ',')
        if (tokens <= 0) return "$time · $secondsText с"
        val perSecond = (tokens / seconds).roundToInt().coerceAtLeast(1)
        return "$time · ${tokens(tokens)} ток · $secondsText с · $perSecond ток/с"
    }

    fun tokens(value: Int): String =
        String.format(Locale.US, "%,d", value).replace(',', '\u00A0')
}
