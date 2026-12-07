package com.example.hellocompose.customtools

import org.json.JSONArray
import org.json.JSONObject

/** Один шаг пользовательского инструмента. */
data class CustomToolStep(
    val type: String,
    val method: String = "GET",
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val name: String = "",
    val content: String = "",
    val text: String = "",
    val due: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type)
        when (type) {
            CustomToolTypes.HTTP -> {
                put("method", method)
                put("url", url)
                if (headers.isNotEmpty()) put("headers", JSONObject(headers as Map<*, *>))
                if (body.isNotBlank()) put("body", body)
            }
            CustomToolTypes.READ_FILE, CustomToolTypes.WRITE_FILE -> {
                put("name", name)
                if (content.isNotBlank()) put("content", content)
            }
            CustomToolTypes.ADD_NOTE, CustomToolTypes.ADD_TASK -> {
                put("text", text)
                if (due.isNotBlank()) put("due", due)
            }
        }
    }
}

/** Пользовательский инструмент: имя, описание и до 8 безопасных шагов. */
data class CustomTool(
    val name: String,
    val description: String,
    val steps: List<CustomToolStep>,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("description", description)
        .put("createdAt", createdAt)
        .put("steps", JSONArray().apply { steps.forEach { put(it.toJson()) } })

    val usesNetwork: Boolean
        get() = steps.any { it.type == CustomToolTypes.HTTP }

    fun stepsSummary(): String = steps.joinToString(" → ") { step ->
        when (step.type) {
            CustomToolTypes.HTTP -> "http ${step.method} ${step.url.take(60)}"
            CustomToolTypes.READ_FILE -> "read_file ${step.name}"
            CustomToolTypes.WRITE_FILE -> "write_file ${step.name}"
            CustomToolTypes.ADD_NOTE -> "add_note"
            CustomToolTypes.ADD_TASK -> "add_task"
            else -> step.type
        }
    }
}

object CustomToolTypes {
    const val HTTP = "http"
    const val READ_FILE = "read_file"
    const val WRITE_FILE = "write_file"
    const val ADD_NOTE = "add_note"
    const val ADD_TASK = "add_task"

    val ALL = setOf(HTTP, READ_FILE, WRITE_FILE, ADD_NOTE, ADD_TASK)
    val METHODS = setOf("GET", "POST", "PUT", "PATCH", "DELETE")
}

/**
 * Разбор и проверка JSON-рецепта. Вынесено отдельно от хранилища, чтобы
 * правила можно было тестировать без Android-контекста.
 */
object CustomToolParser {

    const val MAX_TOOLS = 20
    const val MAX_STEPS = 8
    const val MAX_STEP_RESULT = 16_000
    const val MAX_DESCRIPTION = 500
    const val MAX_HEADERS = 10
    const val MAX_NAME_LENGTH = 40
    const val MAX_BODY = 8_000

    private val nameRegex = Regex("[a-z][a-z0-9_]{2,${MAX_NAME_LENGTH - 1}}")

    /** null — рецепт корректен; иначе человекочитаемая ошибка. */
    fun validate(tool: CustomTool): String? {
        if (!nameRegex.matches(tool.name)) {
            return "Имя: 3–$MAX_NAME_LENGTH символов, латиница в нижнем регистре, цифры и _, " +
                "начинается с буквы."
        }
        if (tool.description.trim().length !in 8..MAX_DESCRIPTION) {
            return "Описание: от 8 до $MAX_DESCRIPTION символов."
        }
        if (tool.steps.isEmpty()) return "Нужен хотя бы один шаг."
        if (tool.steps.size > MAX_STEPS) return "Не больше $MAX_STEPS шагов."
        tool.steps.forEachIndexed { index, step ->
            val prefix = "Шаг ${index + 1}: "
            if (step.type !in CustomToolTypes.ALL) {
                return prefix + "неизвестный тип «${step.type}». Доступно: " +
                    CustomToolTypes.ALL.joinToString(", ")
            }
            when (step.type) {
                CustomToolTypes.HTTP -> {
                    if (step.method.uppercase() !in CustomToolTypes.METHODS) {
                        return prefix + "метод только GET, POST, PUT, PATCH или DELETE."
                    }
                    if (step.url.isBlank()) return prefix + "пустой URL."
                    if (!step.url.startsWith("http://") && !step.url.startsWith("https://") &&
                        "{{" !in step.url
                    ) {
                        return prefix + "URL должен начинаться с http:// или https://."
                    }
                    if (step.headers.size > MAX_HEADERS) {
                        return prefix + "не больше $MAX_HEADERS заголовков."
                    }
                    if (step.body.length > MAX_BODY) {
                        return prefix + "тело больше $MAX_BODY символов."
                    }
                }
                CustomToolTypes.READ_FILE, CustomToolTypes.WRITE_FILE -> {
                    if (step.name.isBlank()) return prefix + "пустое имя файла."
                    if (step.name.contains("..")) return prefix + "в имени файла нельзя «..»."
                    if (step.type == CustomToolTypes.WRITE_FILE && step.content.isBlank()) {
                        return prefix + "пустое содержимое файла."
                    }
                }
                CustomToolTypes.ADD_NOTE, CustomToolTypes.ADD_TASK -> {
                    if (step.text.isBlank()) return prefix + "пустой текст."
                }
            }
        }
        return null
    }

    fun parse(json: JSONObject): Pair<CustomTool?, String?> {
        val name = json.optString("name").trim()
        val description = json.optString("description").trim()
        val createdAt = json.optLong("createdAt", System.currentTimeMillis())
        val rawSteps = json.optJSONArray("steps") ?: return null to "Нет массива steps."
        val steps = buildList {
            for (i in 0 until rawSteps.length()) {
                val item = rawSteps.optJSONObject(i) ?: return null to "Шаг ${i + 1}: не объект."
                val headers = mutableMapOf<String, String>()
                item.optJSONObject("headers")?.let { objectHeaders ->
                    objectHeaders.keys().forEach { key ->
                        headers[key] = objectHeaders.optString(key)
                    }
                }
                add(
                    CustomToolStep(
                        type = item.optString("type").trim().lowercase(),
                        method = item.optString("method", "GET").trim().uppercase(),
                        url = item.optString("url").trim(),
                        headers = headers,
                        body = item.optString("body"),
                        name = item.optString("name").trim(),
                        content = item.optString("content"),
                        text = item.optString("text"),
                        due = item.optString("due").trim()
                    )
                )
            }
        }
        val tool = CustomTool(name = name, description = description, steps = steps, createdAt = createdAt)
        val error = validate(tool)
        return if (error == null) tool to null else null to error
    }
}

/** Подстановки в тексте шага. {{input_json}} экранирует строку для JSON. */
object CustomTemplates {
    fun apply(template: String, input: String, result: String): String =
        template
            .replace("{{input_json}}", JSONObject.quote(input).removeSurrounding("\""))
            .replace("{{result_json}}", JSONObject.quote(result).removeSurrounding("\""))
            .replace("{{input}}", input)
            .replace("{{result}}", result)
}
