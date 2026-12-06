package com.example.hellocompose.skills

import com.example.hellocompose.device.DeviceControl
import com.example.hellocompose.schedule.AgentSchedule
import com.example.hellocompose.schedule.AgentScheduleRepository
import com.example.hellocompose.schedule.ScheduleNotifier
import com.example.hellocompose.schedule.ScheduleRepeat
import com.example.hellocompose.schedule.ScheduleScheduler
import com.example.hellocompose.schedule.ScheduleTime
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

private fun scheduleSchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun scheduleString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun scheduleBool(description: String) =
    JSONObject().put("type", "boolean").put("description", description)

private val DAY_ALIASES = mapOf(
    "mon" to 1, "monday" to 1, "пн" to 1, "понедельник" to 1,
    "tue" to 2, "tuesday" to 2, "вт" to 2, "вторник" to 2,
    "wed" to 3, "wednesday" to 3, "ср" to 3, "среда" to 3,
    "thu" to 4, "thursday" to 4, "чт" to 4, "четверг" to 4,
    "fri" to 5, "friday" to 5, "пт" to 5, "пятница" to 5,
    "sat" to 6, "saturday" to 6, "сб" to 6, "суббота" to 6,
    "sun" to 7, "sunday" to 7, "вс" to 7, "воскресенье" to 7
)

/** Разбор аргументов инструментов расписания (вынесено для тестов). */
internal object ScheduleArgs {

    fun parseTime(raw: String): Pair<Int, Int>? {
        val match = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*$""").find(raw) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    fun parseRepeat(raw: String): ScheduleRepeat? = when (raw.trim().lowercase()) {
        "", "daily", "day", "каждый день", "ежедневно" -> ScheduleRepeat.DAILY
        "weekdays", "будни", "по будням", "рабочие дни" -> ScheduleRepeat.WEEKDAYS
        "custom", "weekly", "days", "выбранные дни", "свои дни" -> ScheduleRepeat.CUSTOM
        else -> null
    }

    fun parseDays(args: JSONObject): Set<Int> {
        val array = args.optJSONArray("days")
        if (array != null) {
            return buildSet {
                for (i in 0 until array.length()) {
                    val value = array.optInt(i, 0)
                    if (value in 1..7) add(value)
                }
            }
        }
        val raw = args.optString("days").lowercase()
        if (raw.isBlank()) return emptySet()
        return raw.split(',', ';', ' ', '/')
            .mapNotNull { DAY_ALIASES[it.trim()] }
            .toSet()
    }
}

class CreateScheduleSkill : Skill {
    override val name = "create_schedule"
    override val category = "Расписание"
    override val description =
        "Создать задачу, которую агент будет выполнять по расписанию. " +
            "Используй только по явной просьбе пользователя: каждый запуск тратит токены. " +
            "Время — HH:mm по местному времени; repeat: daily/weekdays/custom."
    override val parameters = scheduleSchema("title", "prompt", "time") {
        put("title", scheduleString("Название, например «Утренняя сводка»"))
        put("prompt", scheduleString("Что сделать агенту при запуске"))
        put("time", scheduleString("Время HH:mm, например 09:00"))
        put("repeat", scheduleString("daily | weekdays | custom (по умолчанию daily)"))
        put(
            "days",
            JSONObject()
                .put("type", "array")
                .put("description", "Для custom: дни 1=Пн … 7=Вс")
                .put("items", JSONObject().put("type", "integer"))
        )
    }

    override fun execute(args: JSONObject): String {
        val prompt = args.optString("prompt").trim()
        if (prompt.isBlank()) return "Ошибка: пустой prompt"
        val title = args.optString("title").trim().ifBlank { "Задача по расписанию" }
        val (hour, minute) = ScheduleArgs.parseTime(args.optString("time"))
            ?: return "Ошибка: время нужно в формате HH:mm"
        val repeat = ScheduleArgs.parseRepeat(args.optString("repeat"))
            ?: return "Ошибка: repeat должен быть daily, weekdays или custom"
        val days = ScheduleArgs.parseDays(args)
        if (repeat == ScheduleRepeat.CUSTOM && days.isEmpty()) {
            return "Ошибка: для custom укажи days (1=Пн … 7=Вс)"
        }

        val schedule = AgentScheduleRepository.add(
            AgentSchedule(
                id = UUID.randomUUID().toString(),
                title = title,
                prompt = prompt,
                hour = hour,
                minute = minute,
                repeat = repeat,
                days = if (repeat == ScheduleRepeat.CUSTOM) days else emptySet()
            )
        )
        ScheduleScheduler.scheduleNext(DeviceControl.context(), schedule)
        val next = ScheduleTime.nextAt(System.currentTimeMillis(), schedule)
        return "Расписание создано: «${schedule.title}» — ${schedule.describeTime()}. " +
            "Следующий запуск: ${ScheduleTime.describeNext(next)}."
    }
}

class ListSchedulesSkill : Skill {
    override val name = "list_schedules"
    override val category = "Расписание"
    override val description = "Показать расписания агента и время следующего запуска."
    override val parameters = scheduleSchema()

    override fun execute(args: JSONObject): String {
        val schedules = AgentScheduleRepository.schedules.value
        if (schedules.isEmpty()) return "Расписаний нет."
        val now = System.currentTimeMillis()
        return schedules.joinToString("\n") { schedule ->
            buildString {
                append("• ").append(schedule.title)
                append(" — ").append(schedule.describeTime())
                if (!schedule.enabled) {
                    append(", выключено")
                } else {
                    append(", следующий: ")
                    append(ScheduleTime.describeNext(ScheduleTime.nextAt(now, schedule), now))
                }
            }
        }
    }
}

class UpdateScheduleSkill : Skill {
    override val name = "update_schedule"
    override val category = "Расписание"
    override val description =
        "Изменить расписание агента: название, задачу, время, повтор или включить/выключить. " +
            "Расписание ищется по названию или части задачи."
    override val parameters = scheduleSchema("query") {
        put("query", scheduleString("Название расписания или часть текста задачи"))
        put("title", scheduleString("Новое название"))
        put("prompt", scheduleString("Новая задача для агента"))
        put("time", scheduleString("Новое время HH:mm"))
        put("repeat", scheduleString("daily | weekdays | custom"))
        put(
            "days",
            JSONObject()
                .put("type", "array")
                .put("description", "Для custom: дни 1=Пн … 7=Вс")
                .put("items", JSONObject().put("type", "integer"))
        )
        put("enabled", scheduleBool("Включить или выключить"))
    }

    override fun execute(args: JSONObject): String {
        val matches = findSchedules(args.optString("query"))
        if (matches.isEmpty()) return "Расписание не найдено."
        if (matches.size > 1) {
            return "Подходят несколько расписаний: " +
                matches.joinToString("; ") { it.title } + ". Уточни название."
        }
        val current = matches.first()
        val time = args.optString("time").trim().takeIf { it.isNotBlank() }?.let {
            ScheduleArgs.parseTime(it) ?: return "Ошибка: время нужно в формате HH:mm"
        }
        val repeat = args.optString("repeat").trim().takeIf { it.isNotBlank() }?.let {
            ScheduleArgs.parseRepeat(it)
                ?: return "Ошибка: repeat должен быть daily, weekdays или custom"
        }
        val days = if (args.has("days")) ScheduleArgs.parseDays(args) else current.days
        val newRepeat = repeat ?: current.repeat
        if (newRepeat == ScheduleRepeat.CUSTOM && days.isEmpty()) {
            return "Ошибка: для custom укажи days (1=Пн … 7=Вс)"
        }

        val updated = current.copy(
            title = args.optString("title").trim().takeIf { it.isNotBlank() } ?: current.title,
            prompt = args.optString("prompt").trim().takeIf { it.isNotBlank() } ?: current.prompt,
            hour = time?.first ?: current.hour,
            minute = time?.second ?: current.minute,
            repeat = newRepeat,
            days = if (newRepeat == ScheduleRepeat.CUSTOM) days else emptySet(),
            enabled = if (args.has("enabled")) args.optBoolean("enabled") else current.enabled
        )
        AgentScheduleRepository.update(updated)
        val context = DeviceControl.context()
        if (updated.enabled) {
            ScheduleScheduler.scheduleNext(context, updated)
        } else {
            ScheduleScheduler.cancel(context, updated.id)
        }
        val next = ScheduleTime.nextAt(System.currentTimeMillis(), updated)
        return "Обновлено: «${updated.title}» — ${updated.describeTime()}, " +
            if (updated.enabled) {
                "следующий запуск ${ScheduleTime.describeNext(next)}."
            } else {
                "выключено."
            }
    }
}

class DeleteScheduleSkill : Skill {
    override val name = "delete_schedule"
    override val category = "Расписание"
    override val description = "Удалить расписание агента по названию или части задачи."
    override val parameters = scheduleSchema("query") {
        put("query", scheduleString("Название расписания или часть текста задачи"))
    }

    override fun execute(args: JSONObject): String {
        val matches = findSchedules(args.optString("query"))
        if (matches.isEmpty()) return "Расписание не найдено."
        if (matches.size > 1) {
            return "Подходят несколько расписаний: " +
                matches.joinToString("; ") { it.title } + ". Уточни название."
        }
        val schedule = matches.first()
        val context = DeviceControl.context()
        ScheduleScheduler.cancel(context, schedule.id)
        ScheduleNotifier.cancel(context, schedule.id)
        AgentScheduleRepository.delete(schedule.id)
        return "Расписание «${schedule.title}» удалено."
    }
}

class RunScheduleNowSkill : Skill {
    override val name = "run_schedule_now"
    override val category = "Расписание"
    override val description = "Запустить расписание агента прямо сейчас, не дожидаясь времени."
    override val parameters = scheduleSchema("query") {
        put("query", scheduleString("Название расписания или часть текста задачи"))
    }

    override fun execute(args: JSONObject): String {
        val matches = findSchedules(args.optString("query"))
        if (matches.isEmpty()) return "Расписание не найдено."
        if (matches.size > 1) {
            return "Подходят несколько расписаний: " +
                matches.joinToString("; ") { it.title } + ". Уточни название."
        }
        val schedule = matches.first()
        ScheduleScheduler.runNow(DeviceControl.context(), schedule.id)
        return "Запускаю «${schedule.title}» сейчас. Результат придёт уведомлением."
    }
}

private fun findSchedules(query: String): List<AgentSchedule> {
    val clean = query.trim()
    if (clean.isBlank()) return emptyList()
    return AgentScheduleRepository.schedules.value.filter { schedule ->
        schedule.id == clean ||
            schedule.title.contains(clean, ignoreCase = true) ||
            schedule.prompt.contains(clean, ignoreCase = true)
    }
}
