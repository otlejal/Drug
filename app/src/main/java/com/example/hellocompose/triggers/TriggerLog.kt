package com.example.hellocompose.triggers

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File

data class TriggerFire(
    val key: String,
    val kind: String,
    val title: String,
    val body: String,
    val at: Long
)

/** Последние 50 срабатываний триггеров для страницы «Триггеры». */
object TriggerLog {

    private const val FILE_NAME = "trigger_log.json"
    private const val MAX = 50
    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _fires = MutableStateFlow<List<TriggerFire>>(emptyList())
    val fires: StateFlow<List<TriggerFire>> = _fires.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _fires.value = load()
            initialized = true
        }
    }

    fun record(context: Context, candidate: TriggerCandidate, at: Long) {
        init(context)
        synchronized(lock) {
            _fires.value = (
                listOf(
                    TriggerFire(
                        key = candidate.key,
                        kind = candidate.kind,
                        title = candidate.title,
                        body = candidate.body,
                        at = at
                    )
                ) + _fires.value.filterNot { it.key == candidate.key }
                ).take(MAX)
            persist()
        }
    }

    fun clear(context: Context) {
        init(context)
        synchronized(lock) {
            _fires.value = emptyList()
            persist()
        }
    }

    private fun persist() {
        if (!initialized) return
        runCatching {
            val array = JSONArray()
            _fires.value.forEach {
                array.put(
                    JSONObject()
                        .put("key", it.key)
                        .put("kind", it.kind)
                        .put("title", it.title)
                        .put("body", it.body)
                        .put("at", it.at)
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save trigger log") }
    }

    private fun load(): List<TriggerFire> {
        if (!initialized || !file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    add(
                        TriggerFire(
                            key = o.optString("key"),
                            kind = o.optString("kind"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            at = o.optLong("at", 0L)
                        )
                    )
                }
            }
        }.onFailure { Timber.e(it, "Cannot load trigger log") }.getOrDefault(emptyList())
    }
}
