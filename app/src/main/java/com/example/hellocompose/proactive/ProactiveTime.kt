package com.example.hellocompose.proactive

import java.util.Calendar

/** Расчёт времени утренней сводки и границ текущего дня. */
object ProactiveTime {

    fun nextAt(now: Long, minuteOfDay: Int): Long {
        val minute = minuteOfDay.coerceIn(0, 1439)
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, minute / 60)
            set(Calendar.MINUTE, minute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun dayRange(now: Long): Pair<Long, Long> {
        val start = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            timeInMillis = start
            add(Calendar.DAY_OF_YEAR, 1)
            add(Calendar.MILLISECOND, -1)
        }.timeInMillis
        return start to end
    }

    /** Границы завтрашнего дня в локальном времени. */
    fun tomorrowRange(now: Long): Pair<Long, Long> {
        val (start, _) = dayRange(now)
        val tomorrowStart = Calendar.getInstance().apply {
            timeInMillis = start
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        val tomorrowEnd = Calendar.getInstance().apply {
            timeInMillis = tomorrowStart
            add(Calendar.DAY_OF_YEAR, 1)
            add(Calendar.MILLISECOND, -1)
        }.timeInMillis
        return tomorrowStart to tomorrowEnd
    }
}
