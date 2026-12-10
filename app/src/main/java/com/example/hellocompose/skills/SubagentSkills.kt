package com.example.hellocompose.skills

import com.example.hellocompose.ai.AgentRunner
import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.device.DeviceControl
import com.example.hellocompose.prompts.PromptPresetStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

/**
 * Подагенты: узкая цель, свой бюджет и белый список безопасных инструментов.
 *
 * Вложенность запрещена: подзадача не может вызвать ещё одну подзадачу.
 * Подтверждения в подзадаче недоступны (allowAsk=false), поэтому запись,
 * SSH и другие необратимые действия там фактически запрещены политикой.
 */
internal object SubagentGuard {
    private val active = AtomicInteger(0)

    fun enter(): Boolean {
        val next = active.incrementAndGet()
        if (next > 1) {
            active.decrementAndGet()
            return false
        }
        return true
    }

    fun exit() {
        active.decrementAndGet()
    }
}

internal object SubagentTools {
    /** Только чтение и поиск. Запись остаётся основному агенту. */
    val SAFE = setOf(
        "device_info",
        "list_notes", "list_tasks",
        "list_facts", "list_entities",
        "list_events", "list_schedules", "list_reminders",
        "search_history", "search_contacts",
        "read_file", "list_files",
        "read_document",
        "read_phone_file", "list_phone_files",
        "list_ssh_servers",
        "get_agent_profile",
        "list_custom_tools",
        "fetch_url", "web_search"
    )

    const val MIN_BRANCHES = 2
    const val MAX_BRANCHES = 4

    fun select(requested: JSONArray?): Set<String> {
        if (requested == null || requested.length() == 0) return SAFE
        val picked = buildSet {
            for (i in 0 until requested.length()) {
                val name = requested.optString(i).trim()
                if (name in SAFE) add(name)
            }
        }
        return picked.ifEmpty { SAFE }
    }
}

private fun subagentSettings(): JarvisSettings = runBlocking {
    PromptPresetStore.withPrompt(SettingsRepository(DeviceControl.context()).current(), null)
}

private suspend fun runOne(
    goal: String,
    settings: JarvisSettings,
    allowed: Set<String>,
    maxSteps: Int
): String {
    val result = AgentRunner.run(
        client = AiClient(),
        settings = settings,
        question = goal,
        allowAsk = false,
        budget = AgentRunner.Budget(
            maxSteps = maxSteps.coerceIn(2, 8),
            maxSeconds = 60,
            maxToolCalls = 10
        ),
        source = "subagent",
        allowedTools = allowed,
        trackPending = false
    )
    return result.text.take(3_000)
}

class RunSubagentSkill : Skill {
    override val name = "run_subagent"
    override val category = "Подагенты"
    override val description =
        "Выполнить узкую подзадачу отдельным агентом с урезанным бюджетом и только " +
            "безопасными инструментами (чтение, поиск, интернет). Подзадача не может " +
            "создавать другие подзадачи и не может писать или тратить подтверждения. " +
            "Используй для исследования, когда основная цель большая."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put(
            "properties",
            JSONObject()
                .put("goal", JSONObject().put("type", "string")
                    .put("description", "Одна конкретная цель подзадачи"))
                .put(
                    "tools",
                    JSONObject()
                        .put("type", "array")
                        .put("description", "Необязательный список разрешённых инструментов")
                        .put("items", JSONObject().put("type", "string"))
                )
                .put(
                    "max_steps",
                    JSONObject().put("type", "integer")
                        .put("description", "2–8 шагов, по умолчанию 5")
                )
        )
        put("required", JSONArray().put("goal"))
    }

    override fun execute(args: JSONObject): String {
        val goal = args.optString("goal").trim()
        if (goal.length < 3) return "Ошибка: пустая цель подзадачи."
        if (!SubagentGuard.enter()) {
            return "Ошибка: подзадача не может запускать другие подзадачи."
        }
        return try {
            val settings = subagentSettings()
            val allowed = SubagentTools.select(args.optJSONArray("tools"))
            val steps = if (args.has("max_steps")) args.optInt("max_steps", 5) else 5
            runBlocking { runOne(goal, settings, allowed, steps) }
        } catch (e: Exception) {
            "Ошибка подзадачи: ${e.message}"
        } finally {
            SubagentGuard.exit()
        }
    }
}

class RunParallelBranchesSkill : Skill {
    override val name = "run_parallel_branches"
    override val category = "Подагенты"
    override val description =
        "Запустить 2–4 независимые исследовательские ветки одновременно и собрать " +
            "их отчёты. Ветки работают только с безопасными инструментами чтения и " +
            "поиска, без записи, подтверждений и вложенных подзадач."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put(
            "properties",
            JSONObject().put(
                "goals",
                JSONObject()
                    .put("type", "array")
                    .put("description", "2–4 разные цели")
                    .put("items", JSONObject().put("type", "string"))
            )
        )
        put("required", JSONArray().put("goals"))
    }

    override fun execute(args: JSONObject): String {
        val raw = args.optJSONArray("goals") ?: return "Ошибка: нужен массив goals."
        val goals = (0 until raw.length())
            .map { raw.optString(it).trim() }
            .filter { it.length >= 3 }
            .take(SubagentTools.MAX_BRANCHES)
        if (goals.size < SubagentTools.MIN_BRANCHES) {
            return "Ошибка: нужно 2–${SubagentTools.MAX_BRANCHES} цели."
        }
        if (!SubagentGuard.enter()) {
            return "Ошибка: ветки нельзя запускать из подзадачи."
        }
        return try {
            val settings = subagentSettings()
            val allowed = SubagentTools.SAFE
            runBlocking {
                coroutineScope {
                    goals.mapIndexed { index, goal ->
                        async { index to runCatching { runOne(goal, settings, allowed, 4) } }
                    }.awaitAll()
                }
            }.joinToString("\n\n") { (index, outcome) ->
                val text = outcome.getOrElse { "Ошибка: ${it.message}" }
                "Ветка ${index + 1}: ${goals[index]}\n$text"
            }
        } catch (e: Exception) {
            "Ошибка параллельных веток: ${e.message}"
        } finally {
            SubagentGuard.exit()
        }
    }
}
