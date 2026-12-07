package com.example.hellocompose.runs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

/** Один шаг запуска в журнале (компактная копия шага агента). */
data class RunStep(
    val kind: String,
    val title: String,
    val detail: String,
    val args: String,
    val durationMs: Long,
    val ok: Boolean,
    val links: List<String> = emptyList()
)

/**
 * Запись об одном запуске агента: цель, результат, шаги и расход токенов.
 * Хранится в filesDir/runs.json, последние [MAX_RUNS] запусков.
 */
data class RunRecord(
    val id: String = UUID.randomUUID().toString(),
    val goal: String,
    val answer: String = "",
    /** DONE | BUDGET | CANCELLED | FAILED. */
    val status: String,
    val startedAt: Long,
    val finishedAt: Long,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = 0,
    /** false, если провайдер не вернул usage. */
    val usageReported: Boolean = false,
    val model: String = "",
    val provider: String = "",
    /** Тариф на момент запуска, $ за 1 млн токенов. */
    val inputPricePerMillion: String = "",
    val outputPricePerMillion: String = "",
    /** "chat" | "voice" | "schedule". */
    val source: String = "chat",
    val error: String = "",
    val steps: List<RunStep> = emptyList()
) {
    val durationMs: Long get() = (finishedAt - startedAt).coerceAtLeast(0L)

    val toolCalls: Int get() = steps.count { it.kind == "TOOL" }

    val failedSteps: Int get() = steps.count { !it.ok }

    /** Оценка стоимости: цена модели, иначе общий тариф из настроек. */
    fun costUsd(inputPerMillion: Double, outputPerMillion: Double): Double {
        if (!usageReported) return 0.0
        val input = this.inputPricePerMillion.toDoubleOrNull() ?: inputPerMillion
        val output = this.outputPricePerMillion.toDoubleOrNull() ?: outputPerMillion
        return promptTokens / 1_000_000.0 * input +
            completionTokens / 1_000_000.0 * output
    }
}

/**
 * Журнал запусков агента. Пишется из [com.example.hellocompose.ai.AgentRunner]
 * на каждом финале: успех, лимит, отмена или ошибка.
 */
object RunRepository {

    private const val FILE_NAME = "runs.json"
    private const val MAX_RUNS = 100
    private const val MAX_GOAL_CHARS = 300
    private const val MAX_ANSWER_CHARS = 1_500
    private const val MAX_ERROR_CHARS = 300
    private const val MAX_STEP_DETAIL = 800
    private const val MAX_STEP_ARGS = 300
    private const val MAX_STEP_TITLE = 120

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _runs = MutableStateFlow<List<RunRecord>>(emptyList())
    val runs: StateFlow<List<RunRecord>> = _runs.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _runs.value = load()
            initialized = true
        }
    }

    /** Перечитать журнал после импорта резервной копии. */
    fun reload(context: Context) {
        synchronized(lock) {
            file = File(context.filesDir, FILE_NAME)
            _runs.value = load()
            initialized = true
        }
    }

    fun record(run: RunRecord) {
        if (!initialized) return
        val clean = run.copy(
            goal = run.goal.trim().take(MAX_GOAL_CHARS),
            answer = run.answer.trim().take(MAX_ANSWER_CHARS),
            error = run.error.trim().take(MAX_ERROR_CHARS),
            steps = run.steps.take(200).map { step ->
                step.copy(
                    title = step.title.take(MAX_STEP_TITLE),
                    detail = step.detail.take(MAX_STEP_DETAIL),
                    args = step.args.take(MAX_STEP_ARGS),
                    links = step.links.distinct().take(6)
                )
            }
        )
        synchronized(lock) {
            _runs.value = (listOf(clean) + _runs.value.filterNot { it.id == clean.id })
                .take(MAX_RUNS)
            persist()
        }
    }

    fun remove(id: String) {
        synchronized(lock) {
            _runs.value = _runs.value.filterNot { it.id == id }
            persist()
        }
    }

    fun clear() {
        synchronized(lock) {
            _runs.value = emptyList()
            persist()
        }
    }

    private fun persist() {
        if (!initialized) return
        runCatching {
            val array = JSONArray()
            _runs.value.forEach { run ->
                array.put(
                    JSONObject()
                        .put("id", run.id)
                        .put("goal", run.goal)
                        .put("answer", run.answer)
                        .put("status", run.status)
                        .put("startedAt", run.startedAt)
                        .put("finishedAt", run.finishedAt)
                        .put("promptTokens", run.promptTokens)
                        .put("completionTokens", run.completionTokens)
                        .put("totalTokens", run.totalTokens)
                        .put("usageReported", run.usageReported)
                        .put("model", run.model)
                        .put("provider", run.provider)
                        .put("inputPricePerMillion", run.inputPricePerMillion)
                        .put("outputPricePerMillion", run.outputPricePerMillion)
                        .put("source", run.source)
                        .put("error", run.error)
                        .put(
                            "steps",
                            JSONArray().apply {
                                run.steps.forEach { step ->
                                    put(
                                        JSONObject()
                                            .put("kind", step.kind)
                                            .put("title", step.title)
                                            .put("detail", step.detail)
                                            .put("args", step.args)
                                            .put("durationMs", step.durationMs)
                                            .put("ok", step.ok)
                                            .put(
                                                "links",
                                                JSONArray().apply {
                                                    step.links.forEach { put(it) }
                                                }
                                            )
                                    )
                                }
                            }
                        )
                )
            }
            file.writeText(
                JSONObject()
                    .put("version", 1)
                    .put("runs", array)
                    .toString()
            )
        }.onFailure { Timber.e(it, "Cannot save agent runs") }
    }

    private fun load(): List<RunRecord> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText())
            val array = root.optJSONArray("runs") ?: JSONArray()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        RunRecord(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            goal = obj.optString("goal"),
                            answer = obj.optString("answer"),
                            status = obj.optString("status", "DONE"),
                            startedAt = obj.optLong("startedAt", 0L),
                            finishedAt = obj.optLong("finishedAt", 0L),
                            promptTokens = obj.optInt("promptTokens", 0),
                            completionTokens = obj.optInt("completionTokens", 0),
                            totalTokens = obj.optInt("totalTokens", 0),
                            usageReported = obj.optBoolean("usageReported", false),
                            model = obj.optString("model"),
                            provider = obj.optString("provider"),
                            inputPricePerMillion = obj.optString("inputPricePerMillion"),
                            outputPricePerMillion = obj.optString("outputPricePerMillion"),
                            source = obj.optString("source", "chat"),
                            error = obj.optString("error"),
                            steps = readSteps(obj.optJSONArray("steps"))
                        )
                    )
                }
            }.take(MAX_RUNS)
        }.onFailure {
            Timber.e(it, "Cannot load agent runs")
        }.getOrDefault(emptyList())
    }

    private fun readSteps(array: JSONArray?): List<RunStep> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val step = array.optJSONObject(i) ?: continue
                add(
                    RunStep(
                        kind = step.optString("kind", "TOOL"),
                        title = step.optString("title"),
                        detail = step.optString("detail"),
                        args = step.optString("args"),
                        durationMs = step.optLong("durationMs", 0L),
                        ok = step.optBoolean("ok", true),
                        links = buildList {
                            val array = step.optJSONArray("links")
                            if (array != null) {
                                for (j in 0 until array.length()) {
                                    array.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                    )
                )
            }
        }
    }
}
