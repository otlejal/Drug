package com.example.hellocompose.proactive

import com.example.hellocompose.notes.TaskItem
import com.example.hellocompose.reminders.Reminder

/**
 * Вечерний дайджест: что осталось на сегодня и что запланировано на завтра.
 * Считается локально, без ИИ и без сети.
 */
data class EveningSummary(
    val openTasks: Int,
    val overdueTasks: List<TaskItem>,
    val tomorrowTasks: List<TaskItem>,
    val tomorrowReminders: List<Reminder>,
    val pendingReminders: List<Reminder>,
    val suggestions: List<ProactiveSuggestion> = emptyList()
) {
    val hasContent: Boolean
        get() = openTasks > 0 || overdueTasks.isNotEmpty() || tomorrowTasks.isNotEmpty() ||
            tomorrowReminders.isNotEmpty() || pendingReminders.isNotEmpty()

    fun title(): String = "Вечерний дайджест"

    fun body(): String = buildString {
        if (overdueTasks.isNotEmpty()) {
            append("Просрочено: ${count(overdueTasks.size, "задача", "задачи", "задач")}.\n")
        }
        if (openTasks > 0) append("Открытых задач: $openTasks.\n")
        val tomorrow = buildList {
            if (tomorrowTasks.isNotEmpty()) {
                add(count(tomorrowTasks.size, "задача", "задачи", "задач"))
            }
            if (tomorrowReminders.isNotEmpty()) {
                add(count(tomorrowReminders.size, "напоминание", "напоминания", "напоминаний"))
            }
        }
        if (tomorrow.isNotEmpty()) append("Завтра: ${tomorrow.joinToString(", ")}.\n")
        if (openTasks == 0 && overdueTasks.isEmpty() && tomorrow.isEmpty()) {
            append("День закрыт, на завтра ничего не запланировано.\n")
        }
        val items = (
            overdueTasks.map { "• ${it.text}" } +
                tomorrowTasks.map { "• завтра: ${it.text}" } +
                tomorrowReminders.map { "• завтра: ${it.text}" } +
                pendingReminders.map { "• не выполнено: ${it.text}" }
            ).take(5)
        if (items.isNotEmpty()) append(items.joinToString("\n"))
        if (suggestions.isNotEmpty()) {
            append("\n\nЧто можно сделать:\n")
            append(suggestions.joinToString("\n") { "• ${it.text}" })
        }
    }.trim()

    fun shortText(): String =
        body().lineSequence().filter { it.isNotBlank() }.take(2).joinToString(" · ")

    private fun count(value: Int, one: String, few: String, many: String): String {
        val mod100 = value % 100
        val mod10 = value % 10
        val word = when {
            mod100 in 11..14 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
        return "$value $word"
    }
}

object EveningSummaryBuilder {

    fun build(
        tasks: List<TaskItem>,
        reminders: List<Reminder>,
        now: Long,
        tomorrowStart: Long,
        tomorrowEnd: Long
    ): EveningSummary {
        val activeTasks = tasks.filterNot { it.done }
        val overdueTasks = activeTasks.filter { it.dueAt in 1 until now }
        val tomorrowTasks = activeTasks.filter { it.dueAt in tomorrowStart..tomorrowEnd }
        val activeReminders = reminders.filter { it.enabled && !it.isTimer }
        val tomorrowReminders = activeReminders.filter {
            !it.pending && it.triggerAt in tomorrowStart..tomorrowEnd
        }
        val pendingReminders = activeReminders.filter { it.pending }
        val suggestions = buildList {
            if (overdueTasks.isNotEmpty()) {
                add(
                    ProactiveSuggestion(
                        text = "Закрыть просроченное",
                        prompt = "Помоги разобраться с просроченными задачами: предложи, " +
                            "что перенести, а что закрыть."
                    )
                )
            }
            if (tomorrowTasks.isEmpty() && tomorrowReminders.isEmpty() && activeTasks.isNotEmpty()) {
                add(
                    ProactiveSuggestion(
                        text = "Спланировать завтра",
                        prompt = "Помоги спланировать завтрашний день по моим открытым задачам."
                    )
                )
            }
        }.take(2)
        return EveningSummary(
            openTasks = activeTasks.size,
            overdueTasks = overdueTasks,
            tomorrowTasks = tomorrowTasks,
            tomorrowReminders = tomorrowReminders,
            pendingReminders = pendingReminders,
            suggestions = suggestions
        )
    }
}
