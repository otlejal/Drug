package com.example.hellocompose.skills

import com.example.hellocompose.reminders.Reminder
import com.example.hellocompose.reminders.ReminderKind
import com.example.hellocompose.reminders.ReminderNotifier
import com.example.hellocompose.reminders.ReminderRepository
import com.example.hellocompose.reminders.ReminderSchedule
import com.example.hellocompose.reminders.ReminderScheduler
import com.example.hellocompose.reminders.RepeatMode
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private fun reminderSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun reminderString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun reminderNumber(description: String) =
    JSONObject().put("type", "number").put("description", description)

private val TIME_PATTERNS = listOf(
    "yyyy-MM-dd'T'HH:mm:ssXXX",
    "yyyy-MM-dd'T'HH:mm:ssZ",
    "yyyy-MM-dd'T'HH:mm:ss",
    "yyyy-MM-dd'T'HH:mm",
    "yyyy-MM-dd HH:mm",
    "dd.MM.yyyy HH:mm",
    "d MMM yyyy HH:mm"
)

private fun parseTime(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    trimmed.toLongOrNull()?.let { return it }
    if (trimmed.endsWith("Z")) {
        runCatching {
            return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                .parse(trimmed)?.time
        }
    }
    for (pattern in TIME_PATTERNS) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(trimmed)
        }.getOrNull()
        if (parsed != null) return parsed.time
    }
    // "18:30" — сегодня или завтра.
    val timeOnly = runCatching {
        SimpleDateFormat("HH:mm", Locale.US).apply { isLenient = false }.parse(trimmed)
    }.getOrNull() ?: return null
    val cal = Calendar.getInstance().apply {
        time = timeOnly
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
    return cal.timeInMillis
}

private fun parseRepeat(raw: String): RepeatMode = when (raw.trim().lowercase()) {
    "daily", "day", "каждый день", "ежедневно" -> RepeatMode.DAILY
    "weekdays", "будни", "по будням" -> RepeatMode.WEEKDAYS
    "weekly", "week", "неделя" -> RepeatMode.WEEKLY
    "interval", "каждые", "интервал" -> RepeatMode.INTERVAL
    else -> RepeatMode.NONE
}

private fun parseDays(args: JSONObject): Set<Int> {
    val array = args.optJSONArray("repeat_days")
    if (array != null) {
        return buildSet {
            for (i in 0 until array.length()) {
                val value = array.optInt(i, 0)
                if (value in 1..7) add(value)
            }
        }
    }
    val raw = args.optString("repeat_days").lowercase()
    if (raw.isBlank()) return emptySet()
    val mapping = mapOf(
        "mon" to 1, "пн" to 1,
        "tue" to 2, "вт" to 2,
        "wed" to 3, "ср" to 3,
        "thu" to 4, "чт" to 4,
        "fri" to 5, "пт" to 5,
        "sat" to 6, "сб" to 6,
        "sun" to 7, "вс" to 7
    )
    return raw.split(',', ' ', ';')
        .mapNotNull { mapping[it.trim()] }
        .toSet()
}

private fun minuteOfDay(at: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = at }
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

class SetReminderSkill : Skill {
    override val name = "set_reminder"
    override val category = "Напоминания"
    override val description =
        "Создать напоминание или привычку. Время передавай в ISO 8601 с часовым поясом " +
            "(например 2026-12-07T09:00:00+03:00) или epoch ms. Повтор: none/daily/weekdays/weekly/interval."
    override val parameters = reminderSchema("text", "at") {
        put("text", reminderString("Что напомнить"))
        put("at", reminderString("Когда: ISO 8601 или epoch ms"))
        put("repeat", reminderString("none | daily | weekdays | weekly | interval"))
        put(
            "repeat_days",
            JSONObject()
                .put("type", "array")
                .put("description", "Для weekly: дни 1=Пн … 7=Вс")
                .put("items", JSONObject().put("type", "integer"))
        )
        put("interval_minutes", reminderNumber("Для interval: каждые N минут"))
        put("sound", JSONObject().put("type", "boolean").put("description", "Со звуком"))
        put("voice", JSONObject().put("type", "boolean").put("description", "Проговаривать голосом"))
    }

    override fun execute(args: JSONObject): String {
        val text = args.optString("text").trim()
        if (text.isBlank()) return "Ошибка: пустой текст"
        val at = parseTime(args.optString("at")) ?: return "Ошибка: не понял время"
        val repeat = parseRepeat(args.optString("repeat", "none"))
        val days = parseDays(args)
        val interval = args.optInt("interval_minutes", 60).coerceIn(1, 24 * 60)
        val now = System.currentTimeMillis()
        val trigger = if (repeat == RepeatMode.NONE) {
            if (at <= now) return "Ошибка: это время уже прошло"
            at
        } else {
            ReminderSchedule.firstTrigger(now, repeat, minuteOfDay(at), days, interval)
        }
        val reminder = Reminder(
            id = UUID.randomUUID().toString(),
            text = text,
            kind = ReminderKind.REMINDER,
            triggerAt = trigger,
            repeat = repeat,
            repeatDays = if (repeat == RepeatMode.WEEKLY) days else emptySet(),
            minuteOfDay = if (repeat == RepeatMode.NONE) -1 else minuteOfDay(at),
            intervalMinutes = if (repeat == RepeatMode.INTERVAL) interval else 0,
            sound = args.optBoolean("sound", true),
            voice = args.optBoolean("voice", true)
        )
        val saved = ReminderRepository.add(reminder)
        ReminderScheduler.schedule(ReminderRepository.context(), saved)
        return "Напоминание создано: ${saved.text} · ${ReminderSchedule.describe(saved)}"
    }
}

class SetTimerSkill : Skill {
    override val name = "set_timer"
    override val category = "Напоминания"
    override val description = "Запустить таймер на N минут. Используй, когда просят «таймер на …»."
    override val parameters = reminderSchema("minutes") {
        put("minutes", reminderNumber("Длительность в минутах"))
        put("text", reminderString("Подпись таймера"))
        put("sound", JSONObject().put("type", "boolean"))
        put("voice", JSONObject().put("type", "boolean"))
    }

    override fun execute(args: JSONObject): String {
        val minutes = args.optDouble("minutes", 0.0)
        if (minutes <= 0) return "Ошибка: длительность должна быть больше нуля"
        val label = args.optString("text").trim().ifBlank { "Таймер" }
        val saved = ReminderRepository.add(
            Reminder(
                id = UUID.randomUUID().toString(),
                text = label,
                kind = ReminderKind.TIMER,
                triggerAt = System.currentTimeMillis() + (minutes * 60_000L).toLong(),
                sound = args.optBoolean("sound", true),
                voice = args.optBoolean("voice", true)
            )
        )
        ReminderScheduler.schedule(ReminderRepository.context(), saved)
        return "Таймер на $minutes мин запущен."
    }
}

class ListRemindersSkill : Skill {
    override val name = "list_reminders"
    override val category = "Напоминания"
    override val description = "Показать активные напоминания и таймеры."
    override val parameters = reminderSchema()

    override fun execute(args: JSONObject): String {
        val active = ReminderRepository.reminders.value.filter { it.enabled }
        if (active.isEmpty()) return "Активных напоминаний нет."
        return active.joinToString("; ") {
            "${it.text} — ${ReminderSchedule.describe(it)}"
        }
    }
}

class CancelReminderSkill : Skill {
    override val name = "cancel_reminder"
    override val category = "Напоминания"
    override val description = "Отменить напоминание или таймер по части текста."
    override val parameters = reminderSchema("text") {
        put("text", reminderString("Часть текста"))
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("text").trim()
        if (query.isBlank()) return "Ошибка: пустой запрос"
        val reminder = ReminderRepository.reminders.value.firstOrNull {
            it.enabled && it.text.contains(query, ignoreCase = true)
        } ?: return "Напоминание не найдено."
        val context = ReminderRepository.context()
        ReminderNotifier.cancel(context, reminder)
        ReminderScheduler.cancel(context, reminder)
        ReminderRepository.delete(reminder.id)
        return "Отменено: ${reminder.text}"
    }
}

class SnoozeReminderSkill : Skill {
    override val name = "snooze_reminder"
    override val category = "Напоминания"
    override val description = "Отложить напоминание на N минут (по умолчанию 10)."
    override val parameters = reminderSchema("text") {
        put("text", reminderString("Часть текста"))
        put("minutes", reminderNumber("На сколько минут отложить"))
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("text").trim()
        val minutes = args.optInt("minutes", 10).coerceIn(1, 24 * 60)
        val reminder = ReminderRepository.reminders.value.firstOrNull {
            it.enabled && it.text.contains(query, ignoreCase = true)
        } ?: return "Напоминание не найдено."
        val context = ReminderRepository.context()
        ReminderNotifier.cancel(context, reminder)
        ReminderScheduler.cancel(context, reminder)
        val updated = ReminderRepository.snooze(reminder.id, minutes) ?: return "Ошибка"
        ReminderScheduler.schedule(context, updated)
        return "Отложено на $minutes мин: ${updated.text}"
    }
}
