package com.example.hellocompose.skills

import android.os.BatteryManager
import android.os.Build
import com.example.hellocompose.notes.NotesRepository
import org.json.JSONArray
import org.json.JSONObject

private fun schema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun stringProp(description: String) =
    JSONObject().put("type", "string").put("description", description)

class AddNoteSkill : Skill {
    override val name = "add_note"
    override val category = "Заметки"
    override val description = "Создать заметку. Используй, когда просят записать/сохранить заметку."
    override val parameters = schema("text") { put("text", stringProp("Текст заметки")) }
    override fun execute(args: JSONObject): String {
        val text = args.optString("text").trim()
        if (text.isEmpty()) return "Ошибка: пустой текст"
        NotesRepository.addNote(text)
        return "Заметка сохранена."
    }
}

class ListNotesSkill : Skill {
    override val name = "list_notes"
    override val category = "Заметки"
    override val description = "Показать заголовки сохранённых заметок."
    override val parameters = schema()
    override fun execute(args: JSONObject): String {
        val notes = NotesRepository.notes.value
        return if (notes.isEmpty()) "Заметок нет."
        else notes.take(10).joinToString("; ") { it.title }
    }
}

class AddTaskSkill : Skill {
    override val name = "add_task"
    override val category = "Задачи"
    override val description = "Добавить задачу в список дел («поставь задачу», «напомни»)."
    override val parameters = schema("text") { put("text", stringProp("Что нужно сделать")) }
    override fun execute(args: JSONObject): String {
        val text = args.optString("text").trim()
        if (text.isEmpty()) return "Ошибка: пустой текст"
        NotesRepository.addTask(text)
        return "Задача добавлена."
    }
}

class ListTasksSkill : Skill {
    override val name = "list_tasks"
    override val category = "Задачи"
    override val description = "Показать незавершённые задачи."
    override val parameters = schema()
    override fun execute(args: JSONObject): String {
        val tasks = NotesRepository.tasks.value.filterNot { it.done }
        return if (tasks.isEmpty()) "Список задач пуст."
        else tasks.joinToString("; ") { it.text }
    }
}

class CompleteTaskSkill : Skill {
    override val name = "complete_task"
    override val category = "Задачи"
    override val description = "Отметить задачу выполненной по части текста."
    override val parameters = schema("text") { put("text", stringProp("Часть текста задачи")) }
    override fun execute(args: JSONObject): String {
        val query = args.optString("text").trim().lowercase()
        val task = NotesRepository.tasks.value.firstOrNull {
            !it.done && it.text.lowercase().contains(query)
        } ?: return "Задача не найдена."
        NotesRepository.toggleTask(task.id)
        return "Готово: ${task.text}"
    }
}

class DeviceInfoSkill : Skill {
    override val name = "device_info"
    override val category = "Устройство"
    override val description = "Узнать модель телефона, версию Android и заряд батареи."
    override val parameters = schema()

    override fun execute(args: JSONObject): String {
        val battery = runCatching {
            val intent = android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
            null
        }
        return "Модель: ${Build.MANUFACTURER} ${Build.MODEL}; Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }
}
