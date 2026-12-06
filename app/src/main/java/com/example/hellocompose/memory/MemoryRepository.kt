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

data class MemoryFact(
    val id: String,
    val text: String,
    val createdAt: Long
)

/**
 * Долговременная память агента: короткие факты о пользователе.
 * Хранится в filesDir/facts.json, попадает в системный промпт при каждом запуске.
 */
object MemoryRepository {

    private const val FILE_NAME = "facts.json"
    private const val MAX_FACTS = 100
    private const val MAX_FACT_CHARS = 300

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _facts = MutableStateFlow<List<MemoryFact>>(emptyList())
    val facts: StateFlow<List<MemoryFact>> = _facts.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _facts.value = load()
            initialized = true
        }
    }

    /** Добавляет факт. Повторы (без учёта регистра) не создаются. */
    fun add(text: String): MemoryFact? {
        val clean = text.trim().replace(Regex("\\s+"), " ").take(MAX_FACT_CHARS)
        if (clean.isBlank()) return null
        synchronized(lock) {
            _facts.value.firstOrNull { it.text.equals(clean, ignoreCase = true) }?.let { return it }
            val fact = MemoryFact(
                id = UUID.randomUUID().toString(),
                text = clean,
                createdAt = System.currentTimeMillis()
            )
            _facts.value = (listOf(fact) + _facts.value).take(MAX_FACTS)
            persist()
            return fact
        }
    }

    fun remove(id: String) {
        synchronized(lock) {
            _facts.value = _facts.value.filterNot { it.id == id }
            persist()
        }
    }

    fun clear() {
        synchronized(lock) {
            _facts.value = emptyList()
            persist()
        }
    }

    /** Блок для системного промпта. Пустая строка, если памяти нет. */
    fun promptBlock(limit: Int = 40): String =
        _facts.value.take(limit).joinToString("\n") { "- ${it.text}" }

    private fun persist() {
        if (!initialized) return
        runCatching {
            val array = JSONArray()
            _facts.value.forEach { fact ->
                array.put(
                    JSONObject()
                        .put("id", fact.id)
                        .put("text", fact.text)
                        .put("createdAt", fact.createdAt)
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save memory facts") }
    }

    private fun load(): List<MemoryFact> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val text = obj.optString("text").trim()
                    if (text.isNotEmpty()) {
                        add(
                            MemoryFact(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                text = text,
                                createdAt = obj.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
            }
        }.onFailure {
            Timber.e(it, "Cannot load memory facts")
        }.getOrDefault(emptyList())
    }
}
