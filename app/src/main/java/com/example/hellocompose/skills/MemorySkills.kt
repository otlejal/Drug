package com.example.hellocompose.skills

import com.example.hellocompose.memory.MemoryRepository
import org.json.JSONArray
import org.json.JSONObject

private fun memorySchema(vararg required: String, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun memoryString(description: String) =
    JSONObject().put("type", "string").put("description", description)

class RememberFactSkill : Skill {
    override val name = "remember_fact"
    override val category = "Память"
    override val description =
        "Запомнить факт о пользователе надолго (имя, город, привычки, предпочтения). " +
            "Используй, когда просят «запомни» или когда факт явно пригодится в будущем."
    override val parameters = memorySchema("fact") {
        put("fact", memoryString("Короткий факт, например: «живёт в Москве»"))
    }

    override fun execute(args: JSONObject): String {
        val fact = MemoryRepository.add(args.optString("fact"))
            ?: return "Ошибка: пустой факт"
        return "Запомнил: ${fact.text}"
    }
}

class ListFactsSkill : Skill {
    override val name = "list_facts"
    override val category = "Память"
    override val description = "Показать, что агент помнит о пользователе."
    override val parameters = memorySchema()

    override fun execute(args: JSONObject): String {
        val facts = MemoryRepository.facts.value
        return if (facts.isEmpty()) "Память пуста."
        else facts.take(30).joinToString("; ") { it.text }
    }
}

class ForgetFactSkill : Skill {
    override val name = "forget_fact"
    override val category = "Память"
    override val description = "Удалить факт из памяти по части текста."
    override val parameters = memorySchema("text") {
        put("text", memoryString("Часть текста факта"))
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("text").trim()
        if (query.isBlank()) return "Ошибка: пустой запрос"
        val fact = MemoryRepository.facts.value.firstOrNull {
            it.text.contains(query, ignoreCase = true)
        } ?: return "Факт не найден."
        MemoryRepository.remove(fact.id)
        return "Забыл: ${fact.text}"
    }
}
