package com.example.hellocompose.skills

/** Расчёт границ события календаря. */
object CalendarTimes {

    /** Если конец не задан или раньше начала — час от начала. */
    fun endOrHour(start: Long, end: Long?): Long {
        val candidate = end ?: (start + 3_600_000L)
        return if (candidate > start) candidate else start + 3_600_000L
    }
}
