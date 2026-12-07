package com.example.hellocompose.skills

import com.example.hellocompose.customtools.CustomToolParser
import com.example.hellocompose.customtools.CustomToolStore
import com.example.hellocompose.customtools.CustomToolTypes
import org.json.JSONArray
import org.json.JSONObject

/**
 * Мета-инструменты для пользовательских рецептов.
 *
 * create_tool не исполняет код: он сохраняет JSON-рецепт из http и безопасных
 * навыков. Сам рецепт по умолчанию требует подтверждения при запуске.
 */
class CreateToolSkill : Skill {
    override val name = "create_tool"
    override val category = "Мои инструменты"
    override val description =
        "Создать или обновить пользовательский инструмент из безопасных шагов. " +
            "Шаги: http (method, url, headers, body), read_file (name), write_file " +
            "(name, content), add_note (text), add_task (text, due). В url, body и " +
            "тексте доступны {{input}} и {{result}} — вход инструмента и результат " +
            "предыдущего шага; {{input_json}} экранирует строку для JSON. " +
            "Используй, когда пользователь просит собрать повторяемый сценарий."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put(
            "properties",
            JSONObject()
                .put("name", JSONObject().put("type", "string")
                    .put("description", "Латиница, 3–40 символов: [a-z][a-z0-9_]*"))
                .put("description", JSONObject().put("type", "string")
                    .put("description", "Что делает инструмент, 8–500 символов"))
                .put(
                    "steps",
                    JSONObject()
                        .put("type", "array")
                        .put("description", "1–${CustomToolParser.MAX_STEPS} шагов по порядку")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "object")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("type", JSONObject().put("type", "string")
                                            .put("enum", JSONArray(CustomToolTypes.ALL.toList())))
                                        .put("method", JSONObject().put("type", "string")
                                            .put("enum", JSONArray(CustomToolTypes.METHODS.toList())))
                                        .put("url", JSONObject().put("type", "string")
                                            .put("description", "http/https URL или шаблон с {{input}}"))
                                        .put("headers", JSONObject().put("type", "object")
                                            .put("description", "Заголовки запроса"))
                                        .put("body", JSONObject().put("type", "string")
                                            .put("description", "Тело POST/PUT/PATCH"))
                                        .put("name", JSONObject().put("type", "string")
                                            .put("description", "Имя файла в песочнице"))
                                        .put("content", JSONObject().put("type", "string")
                                            .put("description", "Содержимое файла"))
                                        .put("text", JSONObject().put("type", "string")
                                            .put("description", "Текст заметки или задачи"))
                                        .put("due", JSONObject().put("type", "string")
                                            .put("description", "Срок задачи, необязательно"))
                                )
                                .put("required", JSONArray().put("type"))
                        )
                )
        )
        put("required", JSONArray().put("name").put("description").put("steps"))
    }

    override fun execute(args: JSONObject): String {
        val error = CustomToolStore.save(args)
        if (error != null) return "Ошибка: $error"
        val name = args.optString("name").trim()
        return "Инструмент «$name» сохранён. Он появится в списке «Мои инструменты» " +
            "и будет доступен со следующего запроса. Запуск по умолчанию требует подтверждения."
    }
}

class DeleteToolSkill : Skill {
    override val name = "delete_tool"
    override val category = "Мои инструменты"
    override val description = "Удалить пользовательский инструмент по имени."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().put("name", JSONObject().put("type", "string")))
        put("required", JSONArray().put("name"))
    }

    override fun execute(args: JSONObject): String {
        val name = args.optString("name").trim()
        if (name.isEmpty()) return "Ошибка: пустое имя."
        return if (CustomToolStore.delete(name)) "Инструмент «$name» удалён."
        else "Инструмент «$name» не найден."
    }
}

class ListCustomToolsSkill : Skill {
    override val name = "list_custom_tools"
    override val category = "Мои инструменты"
    override val description = "Показать пользовательские инструменты и их шаги."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject())
    }

    override fun execute(args: JSONObject): String = CustomToolStore.describe()
}
