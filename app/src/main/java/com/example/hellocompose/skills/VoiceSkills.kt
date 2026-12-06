package com.example.hellocompose.skills

import org.json.JSONArray
import org.json.JSONObject

/**
 * Устная версия ответа.
 *
 * Инструмент ничего не произносит сам: модель передаёт короткий текст,
 * агент прикрепляет его к ответу, а приложение озвучивает после завершения
 * запуска. Так голос не перебивает инструменты и его можно переслушать.
 */
class SpeakSkill : Skill {
    override val name: String = "speak"
    override val description: String =
        "Задать короткую устную версию ответа. Вызывай, когда пользователь слушает " +
            "(голосовой запрос) или просит озвучить. Текст — 1–3 предложения обычным " +
            "текстом, без Markdown, таблиц и кода, главное в начале. Всё важное и все " +
            "уточняющие вопросы должны быть здесь: экран могут не видеть. Полный ответ " +
            "всё равно пиши в чат."
    override val parameters: JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject().put(
                "text",
                JSONObject()
                    .put("type", "string")
                    .put("description", "Короткая устная версия ответа без разметки.")
            )
        )
        .put("required", JSONArray().put("text"))
    override val category: String = "Голос"

    override fun execute(args: JSONObject): String {
        val text = args.optString("text").trim()
        if (text.isBlank()) return "Ошибка: пустой текст для озвучки."
        return "Устная версия принята и будет прочитана после ответа."
    }
}
