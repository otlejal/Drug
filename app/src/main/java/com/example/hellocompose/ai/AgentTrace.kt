package com.example.hellocompose.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Живая трасса запусков агента для UI.
 *
 * Ключ — id ветки (в чате) или "voice" для голосового контура. Хранит шаги
 * последнего запуска, чтобы пользователь видел, что именно делает агент,
 * и мог остановить выполнение.
 */
object AgentTrace {

    data class Run(
        val id: String,
        val key: String,
        val goal: String,
        val steps: List<AgentRunner.Step> = emptyList(),
        val running: Boolean = true,
        val status: String = STATUS_RUNNING,
        val finalText: String = "",
        /** Текст, который модель печатает прямо сейчас (стриминг). */
        val streamText: String = "",
        val startedAt: Long = System.currentTimeMillis(),
        val finishedAt: Long? = null
    )

    const val STATUS_RUNNING = "RUNNING"
    const val STATUS_DONE = "DONE"
    const val STATUS_BUDGET = "BUDGET"
    const val STATUS_CANCELLED = "CANCELLED"
    const val STATUS_FAILED = "FAILED"

    private const val MAX_STREAM_CHARS = 12_000

    private val _runs = MutableStateFlow<Map<String, Run>>(emptyMap())
    val runs: StateFlow<Map<String, Run>> = _runs.asStateFlow()

    fun start(key: String, goal: String): String {
        val id = UUID.randomUUID().toString()
        _runs.update { it + (key to Run(id = id, key = key, goal = goal)) }
        return id
    }

    fun addStep(key: String, step: AgentRunner.Step) {
        _runs.update { map ->
            val run = map[key] ?: return@update map
            map + (key to run.copy(steps = run.steps + step))
        }
    }

    /** Добавляет фрагмент стриминга к живому ответу. */
    fun appendStream(key: String, delta: String) {
        if (delta.isEmpty()) return
        _runs.update { map ->
            val run = map[key] ?: return@update map
            if (!run.running) return@update map
            map + (
                key to run.copy(
                    streamText = (run.streamText + delta).take(MAX_STREAM_CHARS)
                )
                )
        }
    }

    /** Очищает живой текст, например когда модель перешла к вызову инструмента. */
    fun clearStream(key: String) {
        _runs.update { map ->
            val run = map[key] ?: return@update map
            if (run.streamText.isEmpty()) return@update map
            map + (key to run.copy(streamText = ""))
        }
    }

    fun finish(key: String, status: String, text: String) {
        _runs.update { map ->
            val run = map[key] ?: return@update map
            map + (
                key to run.copy(
                    running = false,
                    status = status,
                    finalText = text,
                    finishedAt = System.currentTimeMillis()
                )
                )
        }
    }

    fun clear(key: String) {
        _runs.update { it - key }
    }

    fun clearAll() {
        _runs.value = emptyMap()
    }
}
