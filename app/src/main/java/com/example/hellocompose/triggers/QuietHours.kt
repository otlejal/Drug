package com.example.hellocompose.triggers

import com.example.hellocompose.data.JarvisSettings
import java.util.Calendar

/**
 * Тихие часы: минуты от полуночи, интервал может переходить через полночь
 * (например, 23:00–08:00). Будильники и таймеры сюда не относятся.
 */
object QuietHours {

    fun contains(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        val minute = minuteOfDay.coerceIn(0, 1439)
        val start = startMinute.coerceIn(0, 1439)
        val end = endMinute.coerceIn(0, 1439)
        if (start == end) return false
        return if (start < end) {
            minute in start until end
        } else {
            minute >= start || minute < end
        }
    }

    fun isQuiet(settings: JarvisSettings, now: Long = System.currentTimeMillis()): Boolean {
        if (!settings.quietHoursEnabled) return false
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        return contains(minute, settings.quietStartMinute, settings.quietEndMinute)
    }
}
