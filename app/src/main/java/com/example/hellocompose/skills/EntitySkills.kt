package com.example.hellocompose.skills

import com.example.hellocompose.memory.EntityRepository
import com.example.hellocompose.memory.EntityTypes
import org.json.JSONArray
import org.json.JSONObject

private fun entitySchema(required: List<String>, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun entityString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun availableEntities(): String =
    EntityRepository.entities.value.take(20).joinToString("; ") { "${it.name} (${EntityTypes.label(it.type)})" }

class RememberEntitySkill : Skill {
    override val name = "remember_entity"
    override val category = "Память"
    override val description =
        "Запомнить или обновить сущность: человека, проект, место или привычку. " +
            "name — имя, type — person/project/place/habit/other, summary — короткое описание. " +
            "Используй для устойчивых связей: «Аня работает над проектом X»."
    override val parameters = entitySchema(listOf("name")) {
        put("name", entityString("Имя сущности, например «Аня» или «Проект X»"))
        put("type", entityString("person | project | place | habit | other"))
        put("summary", entityString("Короткое описание, роль или факты"))
    }

    override fun execute(args: JSONObject): String {
        val name = args.optString("name").trim()
        if (name.isEmpty()) return "Укажите имя сущности."
        val type = args.optString("type").ifBlank { EntityTypes.OTHER }
        val summary = args.optString("summary")
        val entity = EntityRepository.upsert(type, name, summary)
            ?: return "Не удалось сохранить: пустое имя или достигнут лимит сущностей."
        return "Запомнил ${EntityTypes.label(entity.type)}: ${entity.name}" +
            if (entity.summary.isBlank()) "." else " — ${entity.summary}"
    }
}

class ListEntitiesSkill : Skill {
    override val name = "list_entities"
    override val category = "Память"
    override val description =
        "Показать запомненные сущности и связи между ними. Можно отфильтровать по типу."
    override val parameters = entitySchema(emptyList()) {
        put("type", entityString("person | project | place | habit | other"))
    }

    override fun execute(args: JSONObject): String {
        val filter = args.optString("type").trim()
        val entities = if (filter.isBlank()) {
            EntityRepository.entities.value
        } else {
            val type = EntityTypes.normalize(filter)
            EntityRepository.entities.value.filter { it.type == type }
        }
        if (entities.isEmpty()) return "Сущностей пока нет."
        return buildString {
            append("Сущности:\n")
            entities.take(30).forEach { entity ->
                append("- [").append(EntityTypes.label(entity.type)).append("] ")
                append(entity.name)
                if (entity.summary.isNotBlank()) append(": ").append(entity.summary)
                if (entity.relations.isNotEmpty()) {
                    append(" · связи: ")
                    append(
                        entity.relations.joinToString("; ") { relation ->
                            relation.target + if (relation.label.isBlank()) "" else " (${relation.label})"
                        }
                    )
                }
                append("\n")
            }
        }.trimEnd()
    }
}

class LinkEntitiesSkill : Skill {
    override val name = "link_entities"
    override val category = "Память"
    override val description =
        "Связать две существующие сущности: from — кто/что, to — с кем/чем, " +
            "relation — подпись связи, например «работает над»."
    override val parameters = entitySchema(listOf("from", "to")) {
        put("from", entityString("Имя исходной сущности"))
        put("to", entityString("Имя целевой сущности"))
        put("relation", entityString("Подпись связи"))
    }

    override fun execute(args: JSONObject): String {
        val from = args.optString("from").trim()
        val to = args.optString("to").trim()
        if (from.isEmpty() || to.isEmpty()) return "Укажите обе сущности."
        val entity = EntityRepository.link(from, to, args.optString("relation"))
            ?: return "Не нашёл одну из сущностей: «$from» → «$to». Известны: " +
                availableEntities().ifBlank { "пока никого" }
        return "Связал: ${entity.name} → $to."
    }
}

class ForgetEntitySkill : Skill {
    override val name = "forget_entity"
    override val category = "Память"
    override val description =
        "Удалить сущность из памяти вместе с её связями. Принимает имя или id."
    override val parameters = entitySchema(listOf("name")) {
        put("name", entityString("Имя или id сущности"))
    }

    override fun execute(args: JSONObject): String {
        val query = args.optString("name").trim()
        if (query.isEmpty()) return "Укажите имя сущности."
        val removed = EntityRepository.remove(query) ?: return "Сущность не найдена: $query"
        return "Забыл: ${removed.name}"
    }
}
