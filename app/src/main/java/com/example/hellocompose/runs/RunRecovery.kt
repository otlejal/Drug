package com.example.hellocompose.runs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File

/**
 * Запуск агента, который начался, но не дошёл до финала: процесс убили,
 * телефон перезагрузился или приложение выгрузили из памяти.
 *
 * Снимок пишется в filesDir/run_pending.json в начале запуска и очищается
 * на любом штатном финале (успех, лимит, отмена, ошибка).
 */
data class PendingRun(
    val id: String,
    val goal: String,
    val branchId: String?,
    val startedAt: Long,
    val source: String,
    val provider: String,
    val model: String,
    val steps: List<RunStep> = emptyList()
)

/** Хранилище снимка незавершённого запуска. */
object PendingRunStore {

    private const val FILE_NAME = "run_pending.json"
    private const val MAX_STEPS = 80
    private const val MAX_GOAL_CHARS = 400

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    @Volatile
    private var current: PendingRun? = null

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            current = readFile()
            initialized = true
        }
    }

    /** Запоминает только что начатый запуск. */
    fun begin(pending: PendingRun) {
        if (!initialized) return
        synchronized(lock) {
            current = pending
            persist()
        }
    }

    /** Обновляет шаги, чтобы после падения было видно, что успели сделать. */
    fun updateSteps(steps: List<RunStep>) {
        if (!initialized) return
        synchronized(lock) {
            val pending = current ?: return
            current = pending.copy(steps = steps.take(MAX_STEPS))
            persist()
        }
    }

    fun peek(): PendingRun? {
        if (!initialized) return null
        return synchronized(lock) { current }
    }

    fun clear() {
        if (!initialized) return
        synchronized(lock) {
            current = null
            runCatching { if (file.exists()) file.delete() }
                .onFailure { Timber.w(it, "Cannot clear pending run") }
        }
    }

    private fun persist() {
        runCatching {
            val pending = current
            if (pending == null) {
                if (file.exists()) file.delete()
            } else {
                file.writeText(encode(pending))
            }
        }.onFailure { Timber.w(it, "Cannot save pending run") }
    }

    private fun readFile(): PendingRun? {
        if (!file.exists()) return null
        return runCatching { decode(file.readText()) }
            .onFailure { Timber.w(it, "Cannot read pending run") }
            .getOrNull()
    }

    internal fun encode(pending: PendingRun): String =
        JSONObject()
            .put("version", 1)
            .put("id", pending.id)
            .put("goal", pending.goal.take(MAX_GOAL_CHARS))
            .put("branchId", pending.branchId ?: JSONObject.NULL)
            .put("startedAt", pending.startedAt)
            .put("source", pending.source)
            .put("provider", pending.provider)
            .put("model", pending.model)
            .put("steps", stepsToJson(pending.steps))
            .toString()

    internal fun decode(raw: String): PendingRun? {
        if (raw.isBlank()) return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val id = obj.optString("id")
        val goal = obj.optString("goal")
        if (id.isBlank() || goal.isBlank()) return null
        val branch = if (obj.isNull("branchId")) null else obj.optString("branchId").ifBlank { null }
        return PendingRun(
            id = id,
            goal = goal,
            branchId = branch,
            startedAt = obj.optLong("startedAt", 0L),
            source = obj.optString("source", "chat"),
            provider = obj.optString("provider"),
            model = obj.optString("model"),
            steps = stepsFromJson(obj.optJSONArray("steps"))
        )
    }

    private fun stepsToJson(steps: List<RunStep>): JSONArray = JSONArray().apply {
        steps.forEach { step ->
            put(
                JSONObject()
                    .put("kind", step.kind)
                    .put("title", step.title)
                    .put("detail", step.detail)
                    .put("args", step.args)
                    .put("durationMs", step.durationMs)
                    .put("ok", step.ok)
                    .put("links", JSONArray().apply { step.links.forEach { put(it) } })
            )
        }
    }

    private fun stepsFromJson(array: JSONArray?): List<RunStep> {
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
                            val links = step.optJSONArray("links") ?: return@buildList
                            for (j in 0 until links.length()) {
                                links.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    )
                )
            }
        }
    }
}

/** Восстановление прерванного запуска при старте приложения. */
object RunRecovery {

    /** Статус в журнале запусков. */
    const val STATUS_INTERRUPTED = "INTERRUPTED"

    private val _recovered = MutableStateFlow<PendingRun?>(null)
    val recovered: StateFlow<PendingRun?> = _recovered.asStateFlow()

    /**
     * Вызывается из [com.example.hellocompose.App] после инициализации репозиториев.
     * Пишет в журнал запись «прервано» и держит снимок для баннера в чате.
     */
    fun recover(context: Context) {
        PendingRunStore.init(context)
        RunRepository.init(context)
        val pending = PendingRunStore.peek() ?: return
        if (RunRepository.runs.value.none { it.id == pending.id }) {
            runCatching {
                RunRepository.record(
                    RunRecord(
                        id = pending.id,
                        goal = pending.goal,
                        answer = "",
                        status = STATUS_INTERRUPTED,
                        startedAt = pending.startedAt,
                        finishedAt = pending.startedAt,
                        model = pending.model,
                        provider = pending.provider,
                        source = pending.source,
                        error = "Приложение закрылось до завершения запуска",
                        steps = pending.steps
                    )
                )
            }.onFailure { Timber.w(it, "Cannot record interrupted run") }
        }
        _recovered.value = pending
    }

    /** Закрывает баннер и удаляет снимок: продолжать не нужно. */
    fun dismiss() {
        PendingRunStore.clear()
        _recovered.value = null
    }
}
