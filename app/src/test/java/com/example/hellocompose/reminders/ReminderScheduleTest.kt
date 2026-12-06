package com.example.hellocompose.reminders

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderScheduleTest {

    private lateinit var previous: TimeZone

    @Before
    fun setUp() {
        previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(previous)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    private fun minuteOfDay(hour: Int, minute: Int = 0): Int = hour * 60 + minute

    @Test
    fun dailyReturnsTodayIfTimeIsAhead() {
        val now = at(2026, 12, 6, 8, 0)
        val trigger = ReminderSchedule.firstTrigger(
            now = now,
            repeat = RepeatMode.DAILY,
            minuteOfDay = minuteOfDay(9),
            repeatDays = emptySet(),
            intervalMinutes = 0
        )
        assertEquals(at(2026, 12, 6, 9), trigger)
    }

    @Test
    fun dailyReturnsTomorrowIfTimeHasPassed() {
        val now = at(2026, 12, 6, 10, 0)
        val trigger = ReminderSchedule.firstTrigger(
            now = now,
            repeat = RepeatMode.DAILY,
            minuteOfDay = minuteOfDay(9),
            repeatDays = emptySet(),
            intervalMinutes = 0
        )
        assertEquals(at(2026, 12, 7, 9), trigger)
    }

    @Test
    fun weekdaysSkipsWeekend() {
        // 4 декабря 2026 — пятница, 10:00. Следующее — понедельник 7 декабря, 09:00.
        val now = at(2026, 12, 4, 10, 0)
        val trigger = ReminderSchedule.firstTrigger(
            now = now,
            repeat = RepeatMode.WEEKDAYS,
            minuteOfDay = minuteOfDay(9),
            repeatDays = emptySet(),
            intervalMinutes = 0
        )
        assertEquals(at(2026, 12, 7, 9), trigger)
    }

    @Test
    fun weeklyUsesSelectedDays() {
        // Пн 7 декабря 10:00; выбраны Пн/Ср/Пт → среда 9 декабря 09:00.
        val now = at(2026, 12, 7, 10, 0)
        val trigger = ReminderSchedule.firstTrigger(
            now = now,
            repeat = RepeatMode.WEEKLY,
            minuteOfDay = minuteOfDay(9),
            repeatDays = setOf(1, 3, 5),
            intervalMinutes = 0
        )
        assertEquals(at(2026, 12, 9, 9), trigger)
    }

    @Test
    fun intervalMovesForwardByStep() {
        val previousTrigger = at(2026, 12, 6, 10, 0)
        val next = ReminderSchedule.nextAfter(
            now = at(2026, 12, 6, 10, 30),
            repeat = RepeatMode.INTERVAL,
            minuteOfDay = -1,
            repeatDays = emptySet(),
            intervalMinutes = 60,
            previousTrigger = previousTrigger
        )
        assertEquals(at(2026, 12, 6, 11), next)
    }

    @Test
    fun completionMovesDailyToTomorrow() {
        val reminder = Reminder(
            id = "1",
            text = "таблетка",
            triggerAt = at(2026, 12, 6, 9),
            repeat = RepeatMode.DAILY,
            minuteOfDay = minuteOfDay(9)
        )
        val next = ReminderSchedule.nextAfter(at(2026, 12, 6, 9, 5), reminder)
        assertEquals(at(2026, 12, 7, 9), next)
    }
}
