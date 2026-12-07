package com.example.hellocompose.schedule

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

/** Хранилище расписаний агента в filesDir/schedules.json. */
object AgentScheduleRepository {

    private const val FILE_NAME = "schedules.json"

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _schedules = MutableStateFlow<List<AgentSchedule>>(emptyList())
    val schedules: StateFlow<List<AgentSchedule>> = _schedules.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _schedules.value = load()
            initialized = true
        }
    }

    fun find(id: String): AgentSchedule? = _schedules.value.firstOrNull { it.id == id }

    fun add(schedule: AgentSchedule): AgentSchedule {
        val item = schedule.copy(
            id = schedule.id.ifBlank { UUID.randomUUID().toString() },
            title = schedule.title.trim().take(80).ifBlank { "Задача по расписанию" },
            prompt = schedule.prompt.trim().take(4_000)
        )
        synchronized(lock) {
            _schedules.value = listOf(item) + _schedules.value
            persist()
        }
        return item
    }

    fun update(schedule: AgentSchedule) {
        val clean = schedule.copy(
            title = schedule.title.trim().take(80).ifBlank { "Задача по расписанию" },
            prompt = schedule.prompt.trim().take(4_000)
        )
        synchronized(lock) {
            _schedules.value = _schedules.value.map {
                if (it.id == clean.id) clean else it
            }
            persist()
        }
    }

    fun delete(id: String) {
        synchronized(lock) {
            _schedules.value = _schedules.value.filterNot { it.id == id }
            persist()
        }
    }

    fun setEnabled(id: String, enabled: Boolean): AgentSchedule? {
        val current = find(id) ?: return null
        val updated = current.copy(enabled = enabled)
        update(updated)
        return updated
    }

    fun markRun(
        id: String,
        status: String,
        answer: String,
        branchId: String,
        at: Long = System.currentTimeMillis()
    ): AgentSchedule? {
        val current = find(id) ?: return null
        val updated = current.copy(
            lastRunAt = at,
            lastStatus = status,
            lastAnswer = answer.trim().take(1_500),
            branchId = branchId
        )
        update(updated)
        return updated
    }

    fun setBranch(id: String, branchId: String): AgentSchedule? {
        val current = find(id) ?: return null
        val updated = current.copy(branchId = branchId)
        update(updated)
        return updated
    }

    private fun persist() {
        if (!initialized) return
        runCatching {
            val array = JSONArray()
            _schedules.value.forEach { schedule ->
                array.put(
                    JSONObject()
                        .put("id", schedule.id)
                        .put("title", schedule.title)
                        .put("prompt", schedule.prompt)
                        .put("hour", schedule.hour)
                        .put("minute", schedule.minute)
                        .put("repeat", schedule.repeat.name)
                        .put(
                            "days",
                            JSONArray().apply { schedule.days.sorted().forEach { put(it) } }
                        )
                        .put("enabled", schedule.enabled)
                        .put("createdAt", schedule.createdAt)
                        .put("lastRunAt", schedule.lastRunAt)
                        .put("lastStatus", schedule.lastStatus)
                        .put("lastAnswer", schedule.lastAnswer)
                        .put("branchId", schedule.branchId)
                        .put("providerId", schedule.providerId)
                        .put("model", schedule.model)
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save agent schedules") }
    }

    private fun load(): List<AgentSchedule> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val days = mutableSetOf<Int>()
                    val dayArray = o.optJSONArray("days") ?: JSONArray()
                    for (j in 0 until dayArray.length()) days += dayArray.optInt(j)
                    val prompt = o.optString("prompt")
                    if (prompt.isBlank()) continue
                    add(
                        AgentSchedule(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            title = o.optString("title").ifBlank { "Задача по расписанию" },
                            prompt = prompt,
                            hour = o.optInt("hour", 9).coerceIn(0, 23),
                            minute = o.optInt("minute", 0).coerceIn(0, 59),
                            repeat = runCatching {
                                ScheduleRepeat.valueOf(
                                    o.optString("repeat", ScheduleRepeat.DAILY.name)
                                )
                            }.getOrDefault(ScheduleRepeat.DAILY),
                            days = days,
                            enabled = o.optBoolean("enabled", true),
                            createdAt = o.optLong("createdAt", 0L),
                            lastRunAt = o.optLong("lastRunAt", 0L),
                            lastStatus = o.optString("lastStatus"),
                            lastAnswer = o.optString("lastAnswer"),
                            branchId = o.optString("branchId"),
                            providerId = o.optString("providerId"),
                            model = o.optString("model")
                        )
                    )
                }
            }
        }.onFailure {
            Timber.e(it, "Cannot load agent schedules")
        }.getOrDefault(emptyList())
    }
}
