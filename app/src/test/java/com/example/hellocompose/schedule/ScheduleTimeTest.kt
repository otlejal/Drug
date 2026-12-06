package com.example.hellocompose.schedule

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class ScheduleTimeTest {

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0
    ): Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun calendar(ts: Long): Calendar =
        Calendar.getInstance().apply { timeInMillis = ts }

    @Test
    fun dailyRunTodayWhenTimeIsAhead() {
        // 7 декабря 2026, понедельник, 08:00.
        val now = at(2026, Calendar.DECEMBER, 7, 8)
        val next = ScheduleTime.nextAt(now, 9, 0, ScheduleRepeat.DAILY, emptySet())
        val cal = calendar(next)
        assertEquals(7, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
    }

    @Test
    fun dailyRunTomorrowWhenTimeHasPassed() {
        val now = at(2026, Calendar.DECEMBER, 7, 10)
        val next = ScheduleTime.nextAt(now, 9, 0, ScheduleRepeat.DAILY, emptySet())
        val cal = calendar(next)
        assertEquals(8, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun weekdaysSkipWeekend() {
        // 11 декабря 2026, пятница, 10:00 → понедельник 14-го, 09:00.
        val now = at(2026, Calendar.DECEMBER, 11, 10)
        val next = ScheduleTime.nextAt(now, 9, 0, ScheduleRepeat.WEEKDAYS, emptySet())
        val cal = calendar(next)
        assertEquals(14, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.MONDAY, cal.get(Calendar.DAY_OF_WEEK))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun customDaysPickNextSelectedDay() {
        // 8 декабря 2026, вторник → среда (день 3) в 09:00.
        val now = at(2026, Calendar.DECEMBER, 8, 12)
        val next = ScheduleTime.nextAt(
            now,
            9,
            0,
            ScheduleRepeat.CUSTOM,
            setOf(1, 3, 5)
        )
        val cal = calendar(next)
        assertEquals(9, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.WEDNESDAY, cal.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun describesTodayAndTomorrow() {
        val now = at(2026, Calendar.DECEMBER, 7, 8)
        assertEquals("сегодня в 09:00", ScheduleTime.describeNext(now + 60 * 60 * 1_000L, now))
        assertEquals(
            "завтра в 09:00",
            ScheduleTime.describeNext(now + 25 * 60 * 60 * 1_000L, now)
        )
    }
}
