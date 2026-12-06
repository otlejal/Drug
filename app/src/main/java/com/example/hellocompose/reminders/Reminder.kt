package com.example.hellocompose.reminders

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

enum class ReminderKind { REMINDER, TIMER }

enum class RepeatMode { NONE, DAILY, WEEKDAYS, WEEKLY, INTERVAL }

data class Reminder(
    val id: String,
    val text: String,
    val kind: ReminderKind = ReminderKind.REMINDER,
    /** Следующее срабатывание / конец таймера, epoch ms. */
    val triggerAt: Long,
    val repeat: RepeatMode = RepeatMode.NONE,
    /** 1 = Пн … 7 = Вс. Для WEEKLY. */
    val repeatDays: Set<Int> = emptySet(),
    /** 0..1439 — локальное время для DAILY / WEEKDAYS / WEEKLY. */
    val minuteOfDay: Int = -1,
    /** Для INTERVAL. */
    val intervalMinutes: Int = 0,
    val sound: Boolean = true,
    val voice: Boolean = true,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastTriggeredAt: Long = 0L,
    val lastCompletedAt: Long = 0L,
    /** Показывалось и ещё не выполнено. */
    val pending: Boolean = false,
    val notificationId: Int = 0
) {
    val isTimer: Boolean get() = kind == ReminderKind.TIMER
    val recurring: Boolean get() = repeat != RepeatMode.NONE
}

/**
 * Расчёт следующего срабатывания. Использует Calendar, чтобы не тянуть
 * java.time-desugaring на minSdk 24.
 */
object ReminderSchedule {

    fun firstTrigger(
        now: Long,
        repeat: RepeatMode,
        minuteOfDay: Int,
        repeatDays: Set<Int>,
        intervalMinutes: Int
    ): Long = when (repeat) {
        RepeatMode.NONE -> now
        RepeatMode.INTERVAL -> now + max(1, intervalMinutes) * 60_000L
        RepeatMode.DAILY -> nextDaily(now, minuteOfDay, null)
        RepeatMode.WEEKDAYS -> nextDaily(now, minuteOfDay, (1..5).toSet())
        RepeatMode.WEEKLY -> nextDaily(
            now,
            minuteOfDay,
            repeatDays.ifEmpty { (1..7).toSet() }
        )
    }

    fun nextAfter(
        now: Long,
        repeat: RepeatMode,
        minuteOfDay: Int,
        repeatDays: Set<Int>,
        intervalMinutes: Int,
        previousTrigger: Long
    ): Long? = when (repeat) {
        RepeatMode.NONE -> null
        RepeatMode.INTERVAL -> nextInterval(now, previousTrigger, intervalMinutes)
        RepeatMode.DAILY -> nextDaily(now, minuteOfDay, null)
        RepeatMode.WEEKDAYS -> nextDaily(now, minuteOfDay, (1..5).toSet())
        RepeatMode.WEEKLY -> nextDaily(
            now,
            minuteOfDay,
            repeatDays.ifEmpty { (1..7).toSet() }
        )
    }

    fun nextAfter(now: Long, reminder: Reminder): Long? = nextAfter(
        now = now,
        repeat = reminder.repeat,
        minuteOfDay = reminder.minuteOfDay,
        repeatDays = reminder.repeatDays,
        intervalMinutes = reminder.intervalMinutes,
        previousTrigger = reminder.triggerAt
    )

    private fun nextDaily(after: Long, minuteOfDay: Int, days: Set<Int>?): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = after
        cal.set(Calendar.HOUR_OF_DAY, minuteOfDay.coerceIn(0, 1439) / 60)
        cal.set(Calendar.MINUTE, minuteOfDay.coerceIn(0, 1439) % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= after) cal.add(Calendar.DAY_OF_YEAR, 1)

        var guard = 0
        while (guard++ < 400) {
            if (days == null || days.contains(isoDay(cal))) return cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun nextInterval(after: Long, previousTrigger: Long, intervalMinutes: Int): Long {
        val step = max(1, intervalMinutes) * 60_000L
        var next = if (previousTrigger > 0) previousTrigger else after
        if (next <= after) {
            val diff = after - next
            next += (diff / step + 1) * step
        }
        return next
    }

    private fun isoDay(cal: Calendar): Int {
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return if (dow == Calendar.SUNDAY) 7 else dow - 1
    }

    fun describe(reminder: Reminder, now: Long = System.currentTimeMillis()): String {
        if (reminder.kind == ReminderKind.TIMER) {
            return if (reminder.pending || reminder.triggerAt <= now) "Таймер завершён"
            else "Таймер"
        }
        return when (reminder.repeat) {
            RepeatMode.NONE -> formatAbsolute(reminder.triggerAt, now)
            RepeatMode.DAILY -> "Каждый день в ${formatTime(reminder.minuteOfDay)}"
            RepeatMode.WEEKDAYS -> "По будням в ${formatTime(reminder.minuteOfDay)}"
            RepeatMode.WEEKLY -> "${weekdayNames(reminder.repeatDays)} в ${formatTime(reminder.minuteOfDay)}"
            RepeatMode.INTERVAL -> "Каждые ${formatInterval(reminder.intervalMinutes)}"
        }
    }

    fun formatTime(minuteOfDay: Int): String {
        val m = minuteOfDay.coerceIn(0, 1439)
        return String.format(Locale.getDefault(), "%02d:%02d", m / 60, m % 60)
    }

    fun formatRemaining(ms: Long): String {
        val total = max(0L, ms / 1000)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return when {
            hours > 0 -> "${hours} ч ${minutes} мин"
            minutes > 0 -> "${minutes} мин ${seconds} с"
            else -> "${seconds} с"
        }
    }

    private fun formatAbsolute(at: Long, now: Long): String {
        val target = Calendar.getInstance().apply { timeInMillis = at }
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
        return when {
            sameDay(target, today) -> "Сегодня в $time"
            sameDay(target, tomorrow) -> "Завтра в $time"
            else -> SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(at))
        }
    }

    private fun sameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    private fun weekdayNames(days: Set<Int>): String {
        val names = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
        val selected = days.filter { it in 1..7 }.sorted()
        return if (selected.isEmpty()) "Каждый день"
        else selected.joinToString(", ") { names[it - 1] }
    }

    private fun formatInterval(minutes: Int): String = when {
        minutes % 60 == 0 -> "${minutes / 60} ч"
        else -> "$minutes мин"
    }
}
