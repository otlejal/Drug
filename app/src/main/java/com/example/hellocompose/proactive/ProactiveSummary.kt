package com.example.hellocompose.proactive

import com.example.hellocompose.notes.TaskItem
import com.example.hellocompose.reminders.Reminder

/** Предложение действия: короткая строка для уведомления и готовый запрос агенту. */
data class ProactiveSuggestion(
    val text: String,
    val prompt: String
)

/** Готовая утренняя сводка: что просрочено, что сегодня и сколько открыто. */
data class ProactiveSummary(
    val overdueTasks: List<TaskItem>,
    val todayTasks: List<TaskItem>,
    val overdueReminders: List<Reminder>,
    val todayReminders: List<Reminder>,
    val openTasks: Int,
    val suggestions: List<ProactiveSuggestion> = emptyList()
) {
    val hasContent: Boolean
        get() = openTasks > 0 || overdueTasks.isNotEmpty() || todayTasks.isNotEmpty() ||
            overdueReminders.isNotEmpty() || todayReminders.isNotEmpty()

    fun title(): String = "Доброе утро"

    fun body(): String = buildString {
        val overdue = buildList {
            if (overdueTasks.isNotEmpty()) add(count(overdueTasks.size, "задача", "задачи", "задач"))
            if (overdueReminders.isNotEmpty()) {
                add(count(overdueReminders.size, "напоминание", "напоминания", "напоминаний"))
            }
        }
        val today = buildList {
            if (todayTasks.isNotEmpty()) add(count(todayTasks.size, "задача", "задачи", "задач"))
            if (todayReminders.isNotEmpty()) {
                add(count(todayReminders.size, "напоминание", "напоминания", "напоминаний"))
            }
        }
        if (overdue.isNotEmpty()) append("Просрочено: ${overdue.joinToString(", ")}.\n")
        if (today.isNotEmpty()) append("Сегодня: ${today.joinToString(", ")}.\n")
        if (openTasks > 0) append("Открытых задач: $openTasks.\n")
        val items = (
            overdueTasks.map { "• ${it.text}" } +
                overdueReminders.map { "• ${it.text}" } +
                todayTasks.map { "• ${it.text}" } +
                todayReminders.map { "• ${it.text}" }
            ).take(4)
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

object ProactiveSummaryBuilder {

    fun build(
        tasks: List<TaskItem>,
        reminders: List<Reminder>,
        now: Long,
        dayStart: Long,
        dayEnd: Long
    ): ProactiveSummary {
        val activeTasks = tasks.filterNot { it.done }
        val overdueTasks = activeTasks.filter { it.dueAt in 1 until now }
        val todayTasks = activeTasks.filter { it.dueAt > now && it.dueAt <= dayEnd }
        val activeReminders = reminders.filter { it.enabled && !it.isTimer }
        val overdueReminders = activeReminders.filter { it.pending }
        val todayReminders = activeReminders.filter {
            !it.pending && it.triggerAt in dayStart..dayEnd
        }
        val suggestions = buildList {
            if (overdueTasks.isNotEmpty() || overdueReminders.isNotEmpty()) {
                add(
                    ProactiveSuggestion(
                        text = "Перенести просроченное на сегодня",
                        prompt = "Перенеси все просроченные задачи и напоминания на сегодня " +
                            "и покажи обновлённый список."
                    )
                )
            }
            if (todayTasks.isEmpty() && todayReminders.isEmpty() && activeTasks.isNotEmpty()) {
                add(
                    ProactiveSuggestion(
                        text = "Спланировать день",
                        prompt = "Помоги спланировать день: посмотри мои открытые задачи " +
                            "и предложи план на сегодня."
                    )
                )
            }
            if (activeTasks.size >= 5) {
                add(
                    ProactiveSuggestion(
                        text = "Разобрать открытые задачи",
                        prompt = "Помоги разобрать открытые задачи: сгруппируй их " +
                            "и предложи, что делать первым."
                    )
                )
            }
        }.take(3)
        return ProactiveSummary(
            overdueTasks = overdueTasks,
            todayTasks = todayTasks,
            overdueReminders = overdueReminders,
            todayReminders = todayReminders,
            openTasks = activeTasks.size,
            suggestions = suggestions
        )
    }
}
