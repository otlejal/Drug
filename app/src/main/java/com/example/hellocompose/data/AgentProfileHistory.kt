package com.example.hellocompose.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

data class AgentProfileChange(
    val id: String,
    val at: Long,
    /** "user" | "agent". */
    val by: String,
    val reason: String,
    val before: AgentProfile,
    val after: AgentProfile
)

/** История изменений поведения агента. */
object AgentProfileHistory {

    private const val FILE_NAME = "agent_profile_history.json"
    private const val MAX = 20

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _changes = MutableStateFlow<List<AgentProfileChange>>(emptyList())
    val changes: StateFlow<List<AgentProfileChange>> = _changes.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _changes.value = load()
            initialized = true
        }
    }

    fun record(
        before: AgentProfile,
        after: AgentProfile,
        by: String,
        reason: String
    ): AgentProfileChange? {
        if (before == after || !initialized) return null
        val change = AgentProfileChange(
            id = UUID.randomUUID().toString(),
            at = System.currentTimeMillis(),
            by = by,
            reason = reason.trim().take(300),
            before = before,
            after = after
        )
        synchronized(lock) {
            _changes.value = (listOf(change) + _changes.value).take(MAX)
            persist()
        }
        return change
    }

    fun last(): AgentProfileChange? = _changes.value.firstOrNull()

    fun undoLast(): AgentProfile? {
        val change = last() ?: return null
        return change.before
    }

    fun clear() {
        synchronized(lock) {
            _changes.value = emptyList()
            persist()
        }
    }

    private fun persist() {
        if (!initialized) return
        runCatching {
            val array = JSONArray()
            _changes.value.forEach { change ->
                array.put(
                    JSONObject()
                        .put("id", change.id)
                        .put("at", change.at)
                        .put("by", change.by)
                        .put("reason", change.reason)
                        .put("before", change.before.toJson())
                        .put("after", change.after.toJson())
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save agent profile history") }
    }

    private fun load(): List<AgentProfileChange> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    add(
                        AgentProfileChange(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            at = o.optLong("at", 0L),
                            by = o.optString("by", "agent"),
                            reason = o.optString("reason"),
                            before = AgentProfile.fromJson(o.optString("before")),
                            after = AgentProfile.fromJson(o.optString("after"))
                        )
                    )
                }
            }.take(MAX)
        }.onFailure {
            Timber.e(it, "Cannot load agent profile history")
        }.getOrDefault(emptyList())
    }
}
