package com.example.hellocompose.skills

import com.example.hellocompose.chat.HistorySearch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Поиск по прошлым диалогам. Агент вызывает его для вопросов
 * «что я говорил про…», «когда мы обсуждали…», «что решили по…».
 */
class SearchHistorySkill : Skill {
    override val name: String = "search_history"
    override val category: String = "Память"
    override val description: String =
        "Найти в прошлых диалогах пользователя упоминания по смыслу. Вызывай, когда " +
            "спрашивают о прошлых разговорах, обещаниях, планах, решениях или «что я " +
            "говорил про…». Поиск локальный: слова, формы, синонимы и близкие написания. " +
            "Возвращает дату, ветку и фрагмент. Не выдумывай прошлые договорённости — " +
            "опирайся на результат."
    override val parameters: JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject().put(
                "query",
                JSONObject()
                    .put("type", "string")
                    .put("description", "Что искать: тема, сущность или фраза.")
            )
        )
        .put("required", JSONArray().put("query"))

    override fun execute(args: JSONObject): String {
        val query = args.optString("query").trim()
        if (query.isEmpty()) return "Ошибка: пустой поисковый запрос."
        val hits = HistorySearch.searchLocal(query, limit = 5)
        if (hits.isEmpty()) return "В прошлых диалогах ничего не нашёл по запросу «$query»."
        val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        return hits.joinToString("\n\n") { hit ->
            val who = if (hit.role == "user") "пользователь" else "Друг"
            "[${formatter.format(Date(hit.ts))}] «${hit.branchTitle}» · $who:\n${hit.snippet}"
        }
    }
}
