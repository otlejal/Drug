package com.example.hellocompose.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Per-tool permission: "off" | "ask" | "allow".
 * Stored as a JSON map name -> mode; defaults to "allow", кроме самоизменения.
 */
object ToolPolicy {

    private val DEFAULT_ASK = setOf(
        "update_agent_profile", "reset_agent_profile",
        "create_tool", "delete_tool", "python_exec"
    )

    private val modes = mutableMapOf<String, String>()

    private val _revision = MutableStateFlow(0)
    /** Растёт при каждом изменении, чтобы UI перерисовывался. */
    val revision: StateFlow<Int> = _revision

    fun mode(name: String): String =
        modes[name] ?: when {
            name.startsWith("mcp__") -> "ask"
            name in DEFAULT_ASK -> "ask"
            else -> "allow"
        }

    fun set(name: String, mode: String) {
        modes[name] = mode
        _revision.value += 1
    }

    fun setCategory(names: List<String>, mode: String) {
        names.forEach { modes[it] = mode }
        _revision.value += 1
    }

    fun all(): Map<String, String> = modes.toMap()

    /** Пользователь явно выбрал режим, а не получил значение по умолчанию. */
    fun isExplicit(name: String): Boolean = modes.containsKey(name)

    fun load(json: String) {
        modes.clear()
        if (json.isNotBlank()) {
            runCatching {
                val obj = JSONObject(json)
                obj.keys().forEach { key -> modes[key] = obj.optString(key, "allow") }
            }
        }
        _revision.value += 1
    }

    fun toJson(): String = JSONObject(modes as Map<*, *>).toString()
}
