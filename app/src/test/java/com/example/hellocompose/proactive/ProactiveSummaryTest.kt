package com.example.hellocompose.proactive

import com.example.hellocompose.notes.TaskItem
import com.example.hellocompose.reminders.Reminder
import com.example.hellocompose.reminders.ReminderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ProactiveSummaryTest {

    private val now: Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 7, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    private val dayStart = ProactiveTime.dayRange(now).first
    private val dayEnd = ProactiveTime.dayRange(now).second

    private fun task(id: String, text: String, dueAt: Long, done: Boolean = false) =
        TaskItem(id, text, done, now - 86_400_000L, dueAt)

    private fun reminder(
        id: String,
        text: String,
        triggerAt: Long,
        pending: Boolean = false,
        enabled: Boolean = true,
        kind: ReminderKind = ReminderKind.REMINDER
    ) = Reminder(
        id = id,
        text = text,
        kind = kind,
        triggerAt = triggerAt,
        pending = pending,
        enabled = enabled
    )

    @Test
    fun splitsOverdueTodayAndOpenTasks() {
        val summary = ProactiveSummaryBuilder.build(
            tasks = listOf(
                task("1", "Просроченная", now - 3_600_000L),
                task("2", "На сегодня", now + 3_600_000L),
                task("3", "Без срока", 0L),
                task("4", "Выполненная", now - 3_600_000L, done = true)
            ),
            reminders = listOf(
                reminder("r1", "Просроченное", now - 7_200_000L, pending = true),
                reminder("r2", "Сегодня", now + 7_200_000L),
                reminder("r3", "Таймер", now - 1000L, pending = true, kind = ReminderKind.TIMER),
                reminder("r4", "Выключенное", now - 1000L, pending = true, enabled = false)
            ),
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        assertEquals(listOf("1"), summary.overdueTasks.map { it.id })
        assertEquals(listOf("2"), summary.todayTasks.map { it.id })
        assertEquals(listOf("r1"), summary.overdueReminders.map { it.id })
        assertEquals(listOf("r2"), summary.todayReminders.map { it.id })
        assertEquals(3, summary.openTasks)
        assertTrue(summary.body().contains("Просрочено: 1 задача, 1 напоминание."))
        assertTrue(summary.body().contains("Сегодня: 1 задача, 1 напоминание."))
        assertTrue(summary.body().contains("Открытых задач: 3."))
    }

    @Test
    fun onlyOpenTasksStillHasContent() {
        val summary = ProactiveSummaryBuilder.build(
            tasks = listOf(task("1", "Без срока", 0L), task("2", "Ещё одна", 0L)),
            reminders = emptyList(),
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        assertTrue(summary.hasContent)
        assertEquals(2, summary.openTasks)
        assertTrue(summary.body().contains("Открытых задач: 2."))
    }

    @Test
    fun nothingToSay() {
        val summary = ProactiveSummaryBuilder.build(
            tasks = emptyList(),
            reminders = emptyList(),
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        assertFalse(summary.hasContent)
        assertTrue(summary.body().isEmpty())
        assertEquals("Доброе утро", summary.title())
    }

    @Test
    fun shortTextUsesFirstLines() {
        val summary = ProactiveSummaryBuilder.build(
            tasks = listOf(task("1", "Просроченная", now - 1000L)),
            reminders = emptyList(),
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        assertTrue(summary.shortText().startsWith("Просрочено:"))
        assertFalse(summary.shortText().contains("\n"))
    }

    @Test
    fun overdueAddsActionSuggestion() {
        val summary = ProactiveSummaryBuilder.build(
            tasks = listOf(task("1", "Просроченная", now - 1000L)),
            reminders = emptyList(),
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        assertTrue(summary.suggestions.any { it.text.contains("Перенести") })
        assertTrue(summary.suggestions.first().prompt.contains("Перенеси"))
        assertTrue(summary.body().contains("Что можно сделать"))
    }

    @Test
    fun emptyDaySuggestsPlanning() {
        val summary = ProactiveSummaryBuilder.build(
            tasks = listOf(task("1", "Без срока", 0L), task("2", "Ещё", 0L)),
            reminders = emptyList(),
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        assertTrue(summary.suggestions.any { it.text == "Спланировать день" })
    }

    @Test
    fun manyOpenTasksSuggestReview() {
        val tasks = (1..5).map { task("$it", "Задача $it", 0L) }
        val summary = ProactiveSummaryBuilder.build(
            tasks = tasks,
            reminders = emptyList(),
            now = now,
            dayStart = dayStart,
            dayEnd = dayEnd
        )
        assertTrue(summary.suggestions.any { it.text == "Разобрать открытые задачи" })
        assertTrue(summary.suggestions.size <= 3)
    }
}
