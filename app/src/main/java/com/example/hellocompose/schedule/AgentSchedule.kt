package com.example.hellocompose.schedule

import com.example.hellocompose.reminders.ReminderSchedule
import com.example.hellocompose.reminders.RepeatMode
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class ScheduleRepeat { DAILY, WEEKDAYS, CUSTOM }

/**
 * Задача, которую агент выполняет по расписанию.
 *
 * [branchId] — ветка, куда складываются результаты; создаётся при первом запуске,
 * чтобы история не смешивалась с обычными диалогами.
 */
data class AgentSchedule(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val prompt: String,
    val hour: Int = 9,
    val minute: Int = 0,
    val repeat: ScheduleRepeat = ScheduleRepeat.DAILY,
    /** 1 = Пн … 7 = Вс, только для CUSTOM. */
    val days: Set<Int> = emptySet(),
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastRunAt: Long = 0L,
    /** DONE | BUDGET | FAILED | CANCELLED. */
    val lastStatus: String = "",
    val lastAnswer: String = "",
    val branchId: String = "",
    /** Своя модель для этого расписания; пусто — глобальная. */
    val providerId: String = "",
    val model: String = ""
) {
    val minuteOfDay: Int get() = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)

    fun describeTime(): String =
        "${formatTime(minuteOfDay)} · ${describeRepeat()}"

    fun describeRepeat(): String = when (repeat) {
        ScheduleRepeat.DAILY -> "каждый день"
        ScheduleRepeat.WEEKDAYS -> "по будням"
        ScheduleRepeat.CUSTOM -> {
            val selected = days.filter { it in 1..7 }.sorted()
            if (selected.isEmpty()) "выбранные дни"
            else selected.joinToString(", ") { WEEKDAYS[it - 1] }
        }
    }

    companion object {
        private val WEEKDAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

        fun formatTime(minuteOfDay: Int): String {
            val m = minuteOfDay.coerceIn(0, 1439)
            return String.format(Locale.getDefault(), "%02d:%02d", m / 60, m % 60)
        }
    }
}

/** Расчёт следующего запуска в локальном времени. */
object ScheduleTime {

    fun nextAt(now: Long, schedule: AgentSchedule): Long = nextAt(
        now = now,
        hour = schedule.hour,
        minute = schedule.minute,
        repeat = schedule.repeat,
        days = schedule.days
    )

    fun nextAt(
        now: Long,
        hour: Int,
        minute: Int,
        repeat: ScheduleRepeat,
        days: Set<Int>
    ): Long {
        val minuteOfDay = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
        val (mode, repeatDays) = when (repeat) {
            ScheduleRepeat.DAILY -> RepeatMode.DAILY to emptySet<Int>()
            ScheduleRepeat.WEEKDAYS -> RepeatMode.WEEKDAYS to emptySet<Int>()
            ScheduleRepeat.CUSTOM -> RepeatMode.WEEKLY to days.filter { it in 1..7 }.toSet()
        }
        return ReminderSchedule.nextAfter(
            now = now,
            repeat = mode,
            minuteOfDay = minuteOfDay,
            repeatDays = repeatDays,
            intervalMinutes = 0,
            previousTrigger = now
        ) ?: (now + 24 * 60 * 60 * 1_000L)
    }

    /** «Сегодня в 09:00» / «Завтра в 09:00» / «12 дек., 09:00». */
    fun describeNext(next: Long, now: Long = System.currentTimeMillis()): String {
        if (next <= 0L) return "не запланировано"
        val target = Calendar.getInstance().apply { timeInMillis = next }
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val time = AgentSchedule.formatTime(
            target.get(Calendar.HOUR_OF_DAY) * 60 + target.get(Calendar.MINUTE)
        )
        return when {
            sameDay(target, today) -> "сегодня в $time"
            sameDay(target, tomorrow) -> "завтра в $time"
            else -> "${target.get(Calendar.DAY_OF_MONTH)} " +
                "${MONTHS[target.get(Calendar.MONTH)]}, $time"
        }
    }

    private fun sameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    private val MONTHS = listOf(
        "янв", "фев", "мар", "апр", "мая", "июн",
        "июл", "авг", "сен", "окт", "ноя", "дек"
    )
}
