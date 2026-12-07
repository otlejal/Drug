package com.example.hellocompose.customtools

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File

/**
 * Пользовательские инструменты агента (create_tool).
 *
 * Рецепты лежат в filesDir/custom_tools.json. Сами инструменты не исполняют
 * произвольный код: только http и существующие безопасные навыки.
 */
object CustomToolStore {

    private const val FILE_NAME = "custom_tools.json"

    /** Имена, занятые приложением: новый инструмент так называть нельзя. */
    val RESERVED = setOf(
        "create_tool", "delete_tool", "list_custom_tools",
        "run_subagent", "run_parallel_branches", "python_exec"
    )

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _tools = MutableStateFlow<List<CustomTool>>(emptyList())
    val tools: StateFlow<List<CustomTool>> = _tools.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _tools.value = load()
            initialized = true
        }
    }

    fun all(): List<CustomTool> = _tools.value

    fun get(name: String): CustomTool? =
        _tools.value.firstOrNull { it.name == name }

    fun exists(name: String): Boolean = get(name) != null

    /**
     * Создаёт или обновляет инструмент. Возвращает null при успехе,
     * иначе текст ошибки для модели.
     */
    fun save(json: JSONObject): String? {
        val (tool, error) = CustomToolParser.parse(json)
        if (tool == null) return error ?: "Не удалось разобрать инструмент."
        if (tool.name in RESERVED) return "Имя «${tool.name}» занято системным инструментом."
        if (SkillNameGuard.isBuiltIn(tool.name)) {
            return "Имя «${tool.name}» занято встроенным навыком."
        }
        synchronized(lock) {
            val existing = _tools.value.firstOrNull { it.name == tool.name }
            if (existing == null && _tools.value.size >= CustomToolParser.MAX_TOOLS) {
                return "Уже ${CustomToolParser.MAX_TOOLS} инструментов: удалите лишние."
            }
            val next = _tools.value.filterNot { it.name == tool.name } + tool
            persist(next)
            _tools.value = next.sortedBy { it.name }
        }
        return null
    }

    fun delete(name: String): Boolean {
        synchronized(lock) {
            val next = _tools.value.filterNot { it.name == name }
            if (next.size == _tools.value.size) return false
            persist(next)
            _tools.value = next
            return true
        }
    }

    fun definitions(include: (CustomTool) -> Boolean = { true }): JSONArray = JSONArray().apply {
        _tools.value.filter(include).forEach { tool ->
            put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", tool.name)
                            .put(
                                "description",
                                "Пользовательский инструмент «${tool.name}»: " +
                                    tool.description.take(300) +
                                    ". Шаги: ${tool.stepsSummary().take(200)}"
                            )
                            .put(
                                "parameters",
                                JSONObject()
                                    .put("type", "object")
                                    .put(
                                        "properties",
                                        JSONObject().put(
                                            "input",
                                            JSONObject()
                                                .put("type", "string")
                                                .put(
                                                    "description",
                                                    "Входная строка подставляется в {{input}}."
                                                )
                                        )
                                    )
                                    .put("required", JSONArray())
                            )
                    )
            )
        }
    }

    fun describe(): String {
        if (_tools.value.isEmpty()) return "Пользовательских инструментов нет."
        return _tools.value.joinToString("\n") { tool ->
            "- ${tool.name}: ${tool.description} (${tool.steps.size} шаг.)"
        }
    }

    fun clear() {
        synchronized(lock) {
            persist(emptyList())
            _tools.value = emptyList()
        }
    }

    private fun persist(tools: List<CustomTool>) {
        runCatching {
            val array = JSONArray()
            tools.forEach { array.put(it.toJson()) }
            file.writeText(array.toString())
        }.onFailure { Timber.w(it, "Cannot save custom tools") }
    }

    private fun load(): List<CustomTool> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val json = array.optJSONObject(i) ?: continue
                    val (tool, error) = CustomToolParser.parse(json)
                    if (tool != null) add(tool) else Timber.w("Skip custom tool: %s", error)
                }
            }.take(CustomToolParser.MAX_TOOLS)
        }.getOrElse {
            Timber.w(it, "Cannot read custom tools")
            emptyList()
        }
    }
}

/** Проверка занятости имени без жёсткой зависимости от SkillRegistry. */
internal object SkillNameGuard {
    fun isBuiltIn(name: String): Boolean = builtIns().contains(name)

    private fun builtIns(): Set<String> = com.example.hellocompose.skills.SkillRegistry.names()
}
