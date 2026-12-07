package com.example.hellocompose.memory

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

/** Связь сущности с другой сущностью: имя цели и подпись связи. */
data class EntityRelation(
    val target: String,
    val label: String = ""
)

/**
 * Сущность памяти: человек, проект, место, привычка или другое.
 * В отличие от плоских фактов хранит имя, описание и связи.
 */
data class MemoryEntity(
    val id: String,
    val type: String,
    val name: String,
    val summary: String = "",
    val relations: List<EntityRelation> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

object EntityTypes {
    const val PERSON = "person"
    const val PROJECT = "project"
    const val PLACE = "place"
    const val HABIT = "habit"
    const val OTHER = "other"

    val ALL = listOf(PERSON, PROJECT, PLACE, HABIT, OTHER)

    fun normalize(value: String): String {
        val clean = value.trim().lowercase()
        return when {
            clean in ALL -> clean
            clean.startsWith("челов") || clean.startsWith("person") -> PERSON
            clean.startsWith("проект") || clean.startsWith("project") -> PROJECT
            clean.startsWith("место") || clean.startsWith("place") -> PLACE
            clean.startsWith("привыч") || clean.startsWith("habit") -> HABIT
            else -> OTHER
        }
    }

    fun label(type: String): String = when (type) {
        PERSON -> "человек"
        PROJECT -> "проект"
        PLACE -> "место"
        HABIT -> "привычка"
        else -> "другое"
    }
}

/**
 * Память по сущностям: файл entities.json.
 * Связи хранятся как имена других сущностей, поэтому удаление цели
 * вычищает и ссылки на неё.
 */
object EntityRepository {

    private const val FILE_NAME = "entities.json"
    private const val MAX_ENTITIES = 200
    private const val MAX_NAME = 80
    private const val MAX_SUMMARY = 800
    private const val MAX_RELATIONS = 12
    private const val MAX_RELATION_LABEL = 120

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _entities = MutableStateFlow<List<MemoryEntity>>(emptyList())
    val entities: StateFlow<List<MemoryEntity>> = _entities.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _entities.value = load()
            initialized = true
        }
    }

    fun find(nameOrId: String): MemoryEntity? {
        val wanted = nameOrId.trim()
        if (wanted.isEmpty()) return null
        return _entities.value.firstOrNull { it.id == wanted }
            ?: _entities.value.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
    }

    /** Создаёт сущность или дополняет существующую. */
    fun upsert(type: String, name: String, summary: String): MemoryEntity? {
        val cleanName = name.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)
        if (cleanName.isEmpty()) return null
        val cleanSummary = summary.trim().take(MAX_SUMMARY)
        val cleanType = EntityTypes.normalize(type)
        synchronized(lock) {
            val existing = _entities.value.firstOrNull {
                it.name.equals(cleanName, ignoreCase = true)
            }
            val entity = if (existing == null) {
                if (_entities.value.size >= MAX_ENTITIES) return null
                MemoryEntity(
                    id = UUID.randomUUID().toString(),
                    type = cleanType,
                    name = cleanName,
                    summary = cleanSummary
                )
            } else {
                existing.copy(
                    type = cleanType,
                    name = cleanName,
                    summary = cleanSummary.ifBlank { existing.summary },
                    updatedAt = System.currentTimeMillis()
                )
            }
            _entities.value = if (existing == null) {
                listOf(entity) + _entities.value
            } else {
                _entities.value.map { if (it.id == entity.id) entity else it }
            }
            persist()
            return entity
        }
    }

    /** Добавляет связь от [from] к [to]. null — если кого-то не нашли или это та же сущность. */
    fun link(from: String, to: String, label: String = ""): MemoryEntity? {
        val source = find(from) ?: return null
        val target = find(to) ?: return null
        if (source.id == target.id) return null
        val relation = EntityRelation(
            target = target.name,
            label = label.trim().take(MAX_RELATION_LABEL)
        )
        synchronized(lock) {
            val updated = source.copy(
                relations = (source.relations.filterNot {
                    it.target.equals(target.name, ignoreCase = true)
                } + relation).take(MAX_RELATIONS),
                updatedAt = System.currentTimeMillis()
            )
            _entities.value = _entities.value.map {
                if (it.id == updated.id) updated else it
            }
            persist()
            return updated
        }
    }

    fun remove(nameOrId: String): MemoryEntity? {
        val entity = find(nameOrId) ?: return null
        synchronized(lock) {
            _entities.value = _entities.value
                .filterNot { it.id == entity.id }
                .map { other ->
                    if (other.relations.any { it.target.equals(entity.name, ignoreCase = true) }) {
                        other.copy(
                            relations = other.relations.filterNot {
                                it.target.equals(entity.name, ignoreCase = true)
                            }
                        )
                    } else {
                        other
                    }
                }
            persist()
        }
        return entity
    }

    fun clear() {
        synchronized(lock) {
            _entities.value = emptyList()
            persist()
        }
    }

    /** Компактный блок для системного промпта. */
    fun promptBlock(limit: Int = 30): String {
        val all = _entities.value
        if (all.isEmpty()) return ""
        val order = EntityTypes.ALL
        return buildString {
            append("Сущности (люди, проекты, места, привычки):\n")
            all.sortedBy { order.indexOf(it.type).let { i -> if (i < 0) order.size else i } }
                .take(limit)
                .forEach { entity ->
                    append("- [").append(EntityTypes.label(entity.type)).append("] ")
                    append(entity.name)
                    if (entity.summary.isNotBlank()) append(": ").append(entity.summary)
                    if (entity.relations.isNotEmpty()) {
                        append(" (связи: ")
                        append(
                            entity.relations.joinToString("; ") { relation ->
                                relation.target +
                                    if (relation.label.isBlank()) "" else " — ${relation.label}"
                            }
                        )
                        append(")")
                    }
                    append("\n")
                }
        }.trimEnd()
    }

    private fun persist() {
        if (!initialized) return
        runCatching { file.writeText(encodeList(_entities.value)) }
            .onFailure { Timber.e(it, "Cannot save memory entities") }
    }

    private fun load(): List<MemoryEntity> {
        if (!file.exists()) return emptyList()
        return runCatching { decodeList(file.readText()) }
            .onFailure { Timber.e(it, "Cannot load memory entities") }
            .getOrDefault(emptyList())
    }

    internal fun encodeList(entities: List<MemoryEntity>): String = JSONArray().apply {
        entities.forEach { entity ->
            put(
                JSONObject()
                    .put("id", entity.id)
                    .put("type", entity.type)
                    .put("name", entity.name)
                    .put("summary", entity.summary)
                    .put("createdAt", entity.createdAt)
                    .put("updatedAt", entity.updatedAt)
                    .put(
                        "relations",
                        JSONArray().apply {
                            entity.relations.forEach { relation ->
                                put(
                                    JSONObject()
                                        .put("target", relation.target)
                                        .put("label", relation.label)
                                )
                            }
                        }
                    )
            )
        }
    }.toString()

    internal fun decodeList(raw: String): List<MemoryEntity> {
        if (raw.isBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                val relations = mutableListOf<EntityRelation>()
                val list = obj.optJSONArray("relations")
                if (list != null) {
                    for (j in 0 until list.length()) {
                        val relation = list.optJSONObject(j) ?: continue
                        val target = relation.optString("target").trim()
                        if (target.isNotEmpty()) {
                            relations += EntityRelation(target, relation.optString("label"))
                        }
                    }
                }
                add(
                    MemoryEntity(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        type = EntityTypes.normalize(obj.optString("type")),
                        name = name.take(MAX_NAME),
                        summary = obj.optString("summary").take(MAX_SUMMARY),
                        relations = relations.take(MAX_RELATIONS),
                        createdAt = obj.optLong("createdAt", 0L),
                        updatedAt = obj.optLong("updatedAt", 0L)
                    )
                )
            }
        }.take(MAX_ENTITIES)
    }
}
