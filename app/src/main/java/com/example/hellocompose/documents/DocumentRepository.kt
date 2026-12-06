package com.example.hellocompose.documents

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

/** Загруженный документ: оригинал и извлечённый текст лежат в filesDir/documents. */
data class DocumentAttachment(
    val id: String,
    val name: String,
    /** Путь относительно filesDir. */
    val sourcePath: String,
    /** Путь относительно filesDir. */
    val textPath: String,
    val chars: Int,
    val pages: Int,
    val createdAt: Long
)

/** Хранилище документов и чтение извлечённого текста. */
object DocumentRepository {

    private const val FILE_NAME = "documents.json"

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _documents = MutableStateFlow<List<DocumentAttachment>>(emptyList())
    val documents: StateFlow<List<DocumentAttachment>> = _documents.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _documents.value = load()
            initialized = true
        }
    }

    fun add(document: DocumentAttachment): DocumentAttachment {
        val item = document.copy(id = document.id.ifBlank { UUID.randomUUID().toString() })
        synchronized(lock) {
            _documents.value = (listOf(item) + _documents.value).take(50)
            persist()
        }
        return item
    }

    fun find(id: String): DocumentAttachment? =
        _documents.value.firstOrNull { it.id == id }

    fun latest(): DocumentAttachment? = _documents.value.firstOrNull()

    fun readText(
        context: Context,
        document: DocumentAttachment,
        offset: Int = 0,
        limit: Int = 20_000
    ): String? {
        if (!document.textPath.startsWith("documents/") || document.textPath.contains("..")) {
            return null
        }
        val textFile = File(context.filesDir, document.textPath)
        if (!textFile.isFile) return null
        return runCatching {
            val text = textFile.readText()
            val safeOffset = offset.coerceIn(0, text.length)
            val end = (safeOffset + limit.coerceAtLeast(1)).coerceAtMost(text.length)
            text.substring(safeOffset, end)
        }.onFailure { Timber.w(it, "Cannot read document text") }
            .getOrNull()
    }

    private fun persist() {
        if (!initialized) return
        runCatching {
            val array = JSONArray()
            _documents.value.forEach { doc ->
                array.put(
                    JSONObject()
                        .put("id", doc.id)
                        .put("name", doc.name)
                        .put("sourcePath", doc.sourcePath)
                        .put("textPath", doc.textPath)
                        .put("chars", doc.chars)
                        .put("pages", doc.pages)
                        .put("createdAt", doc.createdAt)
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save documents") }
    }

    private fun load(): List<DocumentAttachment> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    add(
                        DocumentAttachment(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = o.optString("name").ifBlank { "Документ" },
                            sourcePath = o.optString("sourcePath"),
                            textPath = o.optString("textPath"),
                            chars = o.optInt("chars", 0),
                            pages = o.optInt("pages", 1),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    )
                }
            }.take(50)
        }.onFailure {
            Timber.e(it, "Cannot load documents")
        }.getOrDefault(emptyList())
    }
}
