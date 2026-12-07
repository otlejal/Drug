package com.example.hellocompose.notes

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

data class TaskItem(
    val id: String,
    val text: String,
    val done: Boolean,
    val createdAt: Long,
    /** Срок задачи, epoch ms; 0 = без срока. */
    val dueAt: Long = 0L
)

data class NoteItem(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: Long
)

/**
 * Local notes and to-do list, persisted in filesDir/notes.json.
 */
object NotesRepository {

    private const val FILE_NAME = "notes.json"
    private val lock = Any()

    private lateinit var file: File
    @Volatile
    private var initialized = false

    private val _tasks = MutableStateFlow<List<TaskItem>>(emptyList())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    private val _notes = MutableStateFlow<List<NoteItem>>(emptyList())
    val notes: StateFlow<List<NoteItem>> = _notes.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            load()
            initialized = true
        }
    }

    /** Перечитать файл после импорта резервной копии. */
    fun reload(context: Context) {
        synchronized(lock) {
            file = File(context.filesDir, FILE_NAME)
            load()
            initialized = true
        }
    }

    fun addTask(text: String, dueAt: Long = 0L): TaskItem {
        val item = TaskItem(
            id = UUID.randomUUID().toString(),
            text = text.trim(),
            done = false,
            createdAt = System.currentTimeMillis(),
            dueAt = dueAt.coerceAtLeast(0L)
        )
        synchronized(lock) {
            _tasks.value = listOf(item) + _tasks.value
            persist()
        }
        return item
    }

    fun toggleTask(id: String) {
        synchronized(lock) {
            _tasks.value = _tasks.value.map {
                if (it.id == id) it.copy(done = !it.done) else it
            }
            persist()
        }
    }

    /** Меняет текст задачи, сохраняя срок и статус. */
    fun updateTask(id: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        synchronized(lock) {
            _tasks.value = _tasks.value.map {
                if (it.id == id) it.copy(text = clean) else it
            }
            persist()
        }
    }

    fun deleteTask(id: String) {
        synchronized(lock) {
            _tasks.value = _tasks.value.filterNot { it.id == id }
            persist()
        }
    }

    fun addNote(text: String): NoteItem {
        val lines = text.trim().lines()
        val title = lines.firstOrNull().orEmpty().take(80).ifBlank { "Заметка" }
        val body = if (lines.size > 1) lines.drop(1).joinToString("\n") else ""
        val item = NoteItem(UUID.randomUUID().toString(), title, body, System.currentTimeMillis())
        synchronized(lock) {
            _notes.value = listOf(item) + _notes.value
            persist()
        }
        return item
    }

    fun deleteNote(id: String) {
        synchronized(lock) {
            _notes.value = _notes.value.filterNot { it.id == id }
            persist()
        }
    }

    /** Меняет заголовок и тело заметки; первая строка становится заголовком. */
    fun updateNote(id: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val lines = clean.lines()
        val title = lines.firstOrNull().orEmpty().take(80).ifBlank { "Заметка" }
        val body = if (lines.size > 1) lines.drop(1).joinToString("\n") else ""
        synchronized(lock) {
            _notes.value = _notes.value.map {
                if (it.id == id) it.copy(title = title, body = body) else it
            }
            persist()
        }
    }

    private fun persist() {
        runCatching {
            val tasks = JSONArray()
            _tasks.value.forEach {
                tasks.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("text", it.text)
                        .put("done", it.done)
                        .put("createdAt", it.createdAt)
                        .put("dueAt", it.dueAt)
                )
            }
            val notes = JSONArray()
            _notes.value.forEach {
                notes.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("title", it.title)
                        .put("body", it.body)
                        .put("createdAt", it.createdAt)
                )
            }
            file.writeText(JSONObject().put("tasks", tasks).put("notes", notes).toString())
        }.onFailure { Timber.e(it, "Cannot save notes") }
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            val tasks = root.optJSONArray("tasks") ?: JSONArray()
            _tasks.value = buildList {
                for (i in 0 until tasks.length()) {
                    val o = tasks.getJSONObject(i)
                    add(
                        TaskItem(
                            id = o.optString("id"),
                            text = o.optString("text"),
                            done = o.optBoolean("done", false),
                            createdAt = o.optLong("createdAt", 0),
                            dueAt = o.optLong("dueAt", 0L)
                        )
                    )
                }
            }
            val notes = root.optJSONArray("notes") ?: JSONArray()
            _notes.value = buildList {
                for (i in 0 until notes.length()) {
                    val o = notes.getJSONObject(i)
                    add(
                        NoteItem(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            createdAt = o.optLong("createdAt", 0)
                        )
                    )
                }
            }
        }.onFailure {
            Timber.e(it, "Cannot load notes")
        }
    }
}
