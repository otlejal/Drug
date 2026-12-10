package com.example.hellocompose.proactive

import com.example.hellocompose.notes.TaskItem
import com.example.hellocompose.reminders.Reminder
import com.example.hellocompose.reminders.ReminderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EveningSummaryTest {

    private val now = 1_000_000_000L
    private val tomorrowStart = now + 24 * 60 * 60 * 1_000L
    private val tomorrowEnd = tomorrowStart + 24 * 60 * 60 * 1_000L - 1

    private fun task(id: String, text: String, done: Boolean = false, dueAt: Long = 0L) =
        TaskItem(id = id, text = text, done = done, createdAt = 0L, dueAt = dueAt)

    private fun reminder(text: String, at: Long = 0L, pending: Boolean = false,
                         enabled: Boolean = true, kind: ReminderKind = ReminderKind.REMINDER) =
        Reminder(
            id = text,
            text = text,
            kind = kind,
            triggerAt = at,
            enabled = enabled,
            pending = pending
        )

    @Test
    fun buildsRemainingAndTomorrowPlan() {
        val summary = EveningSummaryBuilder.build(
            tasks = listOf(
                task("1", "просрочена", dueAt = now - 1_000),
                task("2", "завтра", dueAt = tomorrowStart + 60_000),
                task("3", "сделана", done = true, dueAt = now - 1_000),
                task("4", "без срока")
            ),
            reminders = listOf(
                reminder("завтра позвонить", tomorrowStart + 3_600_000),
                reminder("просрочено", pending = true),
                reminder("таймер", kind = ReminderKind.TIMER, at = tomorrowStart),
                reminder("выключено", enabled = false, at = tomorrowStart)
            ),
            now = now,
            tomorrowStart = tomorrowStart,
            tomorrowEnd = tomorrowEnd
        )

        assertEquals(3, summary.openTasks)
        assertEquals(listOf("просрочена"), summary.overdueTasks.map { it.text })
        assertEquals(listOf("завтра"), summary.tomorrowTasks.map { it.text })
        assertEquals(listOf("завтра позвонить"), summary.tomorrowReminders.map { it.text })
        assertEquals(listOf("просрочено"), summary.pendingReminders.map { it.text })
        assertTrue(summary.hasContent)

        val body = summary.body()
        assertTrue(body.contains("Просрочено: 1 задача"))
        assertTrue(body.contains("Открытых задач: 3"))
        assertTrue(body.contains("Завтра: 1 задача, 1 напоминание"))
    }

    @Test
    fun emptyEveningSaysDayIsClosed() {
        val summary = EveningSummaryBuilder.build(
            tasks = emptyList(),
            reminders = emptyList(),
            now = now,
            tomorrowStart = tomorrowStart,
            tomorrowEnd = tomorrowEnd
        )
        assertFalse(summary.hasContent)
        assertTrue(summary.body().contains("День закрыт"))
        assertEquals("Вечерний дайджест", summary.title())
    }

    @Test
    fun overdueEveningSuggestsClosing() {
        val summary = EveningSummaryBuilder.build(
            tasks = listOf(task("1", "просрочена", dueAt = now - 1_000)),
            reminders = emptyList(),
            now = now,
            tomorrowStart = tomorrowStart,
            tomorrowEnd = tomorrowEnd
        )
        assertTrue(summary.suggestions.any { it.text == "Закрыть просроченное" })
        assertTrue(summary.body().contains("Что можно сделать"))
    }

    @Test
    fun emptyTomorrowSuggestsPlanning() {
        val summary = EveningSummaryBuilder.build(
            tasks = listOf(task("1", "без срока")),
            reminders = emptyList(),
            now = now,
            tomorrowStart = tomorrowStart,
            tomorrowEnd = tomorrowEnd
        )
        assertTrue(summary.suggestions.any { it.text == "Спланировать завтра" })
    }
}
