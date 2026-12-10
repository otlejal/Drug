package com.example.hellocompose.ai

import com.example.hellocompose.chat.HtmlArtifact
import com.example.hellocompose.chat.HtmlArtifacts
import com.example.hellocompose.customtools.CustomToolRunner
import com.example.hellocompose.customtools.CustomToolStore
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.mcp.McpClient
import com.example.hellocompose.memory.EntityRepository
import com.example.hellocompose.memory.MemoryRepository
import com.example.hellocompose.runs.PendingRun
import com.example.hellocompose.runs.PendingRunStore
import com.example.hellocompose.runs.RunRecord
import com.example.hellocompose.runs.RunRepository
import com.example.hellocompose.runs.RunStep
import com.example.hellocompose.security.SecretRedactor
import com.example.hellocompose.skills.Sandbox
import com.example.hellocompose.skills.SkillRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.util.Collections
import java.util.UUID

/**
 * Ограничения запуска. Значение 0 в настройках означает «без ограничения»:
 * агент останавливается сам, когда задача выполнена.
 */
object AgentBudget {
    fun steps(value: Int): Int =
        if (value <= 0) Int.MAX_VALUE else value.coerceIn(1, 1_000)

    fun seconds(value: Int): Int =
        if (value <= 0) Int.MAX_VALUE else value.coerceIn(10, 86_400)

    fun toolCalls(value: Int): Int =
        if (value <= 0) Int.MAX_VALUE else value.coerceIn(1, 10_000)
}

/**
 * Цикл агента: цель → вызов инструментов → наблюдение → следующий шаг → ответ.
 *
 * Отличия от простого function calling:
 *  - бюджет шагов/времени/вызовов, при исчерпании — финальный отчёт, а не ошибка;
 *  - каждый шаг публикуется в [AgentTrace] для UI и может быть отменён;
 *  - в системный промпт добавляются правила агента, память и сводка диалога.
 */
object AgentRunner {

    private val WRITE_TOOLS = setOf(
        "add_note", "add_task", "complete_task", "write_file",
        "remember_fact", "forget_fact",
        "remember_entity", "link_entities", "forget_entity",
        "set_reminder", "set_timer", "cancel_reminder", "snooze_reminder",
        "create_schedule", "update_schedule", "delete_schedule", "run_schedule_now",
        "update_agent_profile", "reset_agent_profile",
        "open_app", "open_url", "set_alarm", "set_volume", "torch",
        "create_event", "call_contact", "send_sms",
        "share_text", "copy_clipboard", "media_control",
        "ssh_exec", "ssh_upload", "ssh_download",
        "write_phone_file", "delete_phone_file",
        "python_exec"
    )

    /** Инструменты, которым нужен интернет; отключаются в настройках безопасности. */
    private val NETWORK_TOOLS = setOf(
        "web_search", "fetch_url", "ssh_exec", "ssh_upload", "ssh_download"
    )

    /** Запись и удаление файлов телефона — по подтверждению, если включено. */
    private val PHONE_WRITE_TOOLS = setOf("write_phone_file", "delete_phone_file")

    /** Безопасные инструменты, которым подтверждение только мешает. */
    private val ALWAYS_ALLOWED = setOf("speak")

    /** Мета-инструменты пользовательских рецептов. */
    private val CUSTOM_META_TOOLS = setOf("create_tool", "delete_tool", "list_custom_tools")

    /**
     * Инструменты, которые нельзя запускать параллельно: меняют состояние или
     * живой UI. Остальные независимые вызовы одного ответа идут одновременно.
     */
    private val SERIAL_TOOLS = WRITE_TOOLS + setOf("speak", "show_html", "python_exec")

    /** Параллельно — только встроенные безопасные чтения без ask. */
    internal fun parallelEligible(name: String, mode: String): Boolean =
        mode != "ask" && name !in SERIAL_TOOLS && SkillRegistry.has(name)

    data class Budget(
        val maxSteps: Int = 8,
        val maxSeconds: Int = 90,
        val maxToolCalls: Int = 12
    )

    data class Step(
        val index: Int,
        val kind: Kind,
        val title: String,
        /** Результат шага (для инструмента — ответ, для мысли — текст). */
        val detail: String = "",
        /** Аргументы инструмента (команда), чтобы показать их одной строкой. */
        val args: String = "",
        val durationMs: Long = 0L,
        val ok: Boolean = true,
        /** Страницы, которые агент прочитал или нашёл. */
        val links: List<String> = emptyList()
    ) {
        enum class Kind { GOAL, PLAN, TOOL, ANSWER, SYSTEM }
    }

    data class Result(
        val text: String,
        val files: List<String>,
        val steps: List<Step>,
        val status: String,
        val runId: String,
        val html: HtmlArtifact? = null,
        /** Короткая устная версия, заданная инструментом speak. */
        val speech: String? = null,
        val promptTokens: Int = 0,
        val completionTokens: Int = 0,
        /** Время генерации модели без инструментов, мс. */
        val generationMs: Long = 0L
    )

    /** Вызов из ответа модели, подготовленный к выполнению. */
    private data class PreparedCall(
        val id: String,
        val name: String,
        val args: JSONObject,
        val mode: String,
        val overLimit: Boolean
    )

    /** Результат вызова до публикации шага в трассу и историю. */
    private data class ToolOutcome(
        val call: PreparedCall,
        val rawResult: String,
        val durationMs: Long
    )

    suspend fun run(
        client: AiClient,
        settings: JarvisSettings,
        question: String,
        imageBase64: String? = null,
        history: List<Pair<String, String>> = emptyList(),
        summary: String = "",
        allowAsk: Boolean = false,
        budget: Budget? = null,
        traceKey: String? = null,
        source: String = "chat",
        branchId: String? = null,
        onStep: ((Step) -> Unit)? = null,
        /** Белый список инструментов для подзадачи; null — все доступные. */
        allowedTools: Set<String>? = null,
        /** Подзадача не трогает снимок незавершённого запуска родителя. */
        trackPending: Boolean = true
    ): Result = withContext(Dispatchers.IO) {
        val limits = budget ?: Budget(
            maxSteps = AgentBudget.steps(settings.agentMaxSteps),
            maxSeconds = AgentBudget.seconds(settings.agentMaxSeconds),
            maxToolCalls = AgentBudget.toolCalls(settings.agentMaxToolCalls)
        )
        val runId = UUID.randomUUID().toString()
        val steps = mutableListOf<Step>()
        val startedAt = System.currentTimeMillis()
        val usage = UsageCounter()
        var generationMs = 0L
        var html: HtmlArtifact? = null
        var speech: String? = null

        // Снимок запуска: если процесс умрёт, при следующем старте покажем «Продолжить».
        if (trackPending) {
            PendingRunStore.begin(
                PendingRun(
                    id = runId,
                    goal = question,
                    branchId = branchId,
                    startedAt = startedAt,
                    source = source,
                    provider = settings.resolvedProvider.name,
                    model = settings.resolvedModelId
                )
            )
        }

        /** Сохраняет запуск в журнал; никогда не роняет сам запуск. */
        fun record(status: String, answer: String, error: String = "") {
            val snapshot = synchronized(steps) { steps.toList() }
            if (trackPending) PendingRunStore.clear()
            runCatching {
                RunRepository.record(
                    RunRecord(
                        id = runId,
                        goal = question,
                        answer = SecretRedactor.redact(answer),
                        status = status,
                        startedAt = startedAt,
                        finishedAt = System.currentTimeMillis(),
                        promptTokens = usage.promptTokens,
                        completionTokens = usage.completionTokens,
                        totalTokens = usage.totalTokens,
                        usageReported = usage.reported,
                        model = settings.resolvedModelId,
                        provider = settings.resolvedProvider.name,
                        inputPricePerMillion = settings.resolvedModel.inputPrice,
                        outputPricePerMillion = settings.resolvedModel.outputPrice,
                        source = source,
                        error = SecretRedactor.redact(error),
                        steps = snapshot.map {
                            RunStep(
                                kind = it.kind.name,
                                title = it.title,
                                detail = it.detail,
                                args = it.args,
                                durationMs = it.durationMs,
                                ok = it.ok,
                                links = it.links
                            )
                        }
                    )
                )
            }.onFailure { Timber.w(it, "Cannot record agent run") }
        }

        fun emit(
            kind: Step.Kind,
            title: String,
            detail: String = "",
            args: String = "",
            durationMs: Long = 0L,
            ok: Boolean = true,
            links: List<String> = emptyList()
        ) {
            val step = Step(
                index = steps.size + 1,
                kind = kind,
                title = title,
                detail = SecretRedactor.redact(detail).take(2_000),
                args = SecretRedactor.redact(args).take(500),
                durationMs = durationMs,
                ok = ok,
                links = links.distinct().take(6)
            )
            synchronized(steps) { steps += step }
            if (trackPending) {
                PendingRunStore.updateSteps(
                    synchronized(steps) { steps.map { it.toRunStep() } }
                )
            }
            if (traceKey != null) AgentTrace.addStep(traceKey, step)
            onStep?.invoke(step)
        }

        if (traceKey != null) AgentTrace.start(traceKey, question)
        emit(Step.Kind.GOAL, "Цель", question.take(400))

        try {
            val messages = client.buildMessages(
                settings = settings,
                question = question,
                imageBase64 = imageBase64,
                history = history,
                systemPrompt = systemPrompt(settings, summary, source)
            )

            val mcpClient = McpClient(client.http)
            val networkAllowed = settings.securityAllowNetwork
            val mcpTools = if (allowedTools != null) {
                emptyList()
            } else if (!networkAllowed || settings.mcpServers.isBlank()) {
                if (!networkAllowed && settings.mcpServers.isNotBlank()) {
                    emit(Step.Kind.SYSTEM, "MCP", "Отключено в настройках безопасности")
                }
                emptyList()
            } else {
                emit(Step.Kind.SYSTEM, "MCP", "Подключаю серверы…")
                val discovered = mcpClient.discover(settings.mcpServers.lines())
                if (discovered.isNotEmpty()) {
                    emit(Step.Kind.SYSTEM, "MCP", "Доступно инструментов: ${discovered.size}")
                }
                discovered
            }
            val mcpByAlias = mcpTools.associateBy { it.alias }

            val toolsArray = JSONArray().apply {
                val local = SkillRegistry.definitions { skill ->
                    (networkAllowed || skill.name !in NETWORK_TOOLS) &&
                        (allowedTools == null || skill.name in allowedTools) &&
                        (settings.pythonEnabled || skill.name != "python_exec") &&
                        (settings.customToolsEnabled || skill.name !in CUSTOM_META_TOOLS)
                }
                for (i in 0 until local.length()) put(local.getJSONObject(i))
                if (settings.customToolsEnabled) {
                    val custom = CustomToolStore.definitions { tool ->
                        (networkAllowed || !tool.usesNetwork) &&
                            (allowedTools == null || tool.name in allowedTools)
                    }
                    for (i in 0 until custom.length()) put(custom.getJSONObject(i))
                }
                if (networkAllowed && allowedTools == null) {
                    val remote = mcpClient.definitions(mcpTools)
                    for (i in 0 until remote.length()) put(remote.getJSONObject(i))
                }
            }

            val writtenFiles: MutableList<String> =
                Collections.synchronizedList(mutableListOf<String>())
            var toolCalls = 0
            var rounds = 0

            while (rounds < limits.maxSteps) {
                if (System.currentTimeMillis() - startedAt > limits.maxSeconds * 1_000L) {
                    return@withContext finalize(
                        client, settings, messages, limits, steps, writtenFiles, runId, traceKey,
                        usage = usage,
                        generationMs = generationMs,
                        onAnswer = { record(AgentTrace.STATUS_BUDGET, it) },
                        html = html,
                        speech = speech
                    )
                }
                rounds += 1

                val llmStarted = System.currentTimeMillis()
                val response = client.chatStream(settings, messages, toolsArray) { delta ->
                    if (traceKey != null) AgentTrace.appendStream(traceKey, delta)
                }
                generationMs += System.currentTimeMillis() - llmStarted
                usage.add(response)
                val message = client.firstMessage(response)
                val rawContent = message.optString("content")
                val content = if (rawContent == "null") "" else rawContent.trim()
                val toolCallsArray = message.optJSONArray("tool_calls")

                if (toolCallsArray == null || toolCallsArray.length() == 0) {
                    val answer = SecretRedactor.redact(content.ifBlank { "Готово." })
                    emit(Step.Kind.ANSWER, "Ответ", answer.take(400))
                    record(AgentTrace.STATUS_DONE, answer)
                    if (traceKey != null) AgentTrace.finish(traceKey, AgentTrace.STATUS_DONE, answer)
                    return@withContext Result(
                        text = answer,
                        files = writtenFiles.toList(),
                        steps = steps.toList(),
                        status = AgentTrace.STATUS_DONE,
                        runId = runId,
                        html = html,
                        speech = speech,
                        promptTokens = usage.promptTokens,
                        completionTokens = usage.completionTokens,
                        generationMs = generationMs
                    )
                }

                // Модель перешла к инструментам: живой текст был мыслью, а не ответом.
                if (traceKey != null) AgentTrace.clearStream(traceKey)
                if (content.isNotBlank()) {
                    emit(Step.Kind.PLAN, "Мысль", content)
                }

                messages.put(
                    JSONObject()
                        .put("role", "assistant")
                        .put("content", JSONObject.NULL)
                        .put("tool_calls", toolCallsArray)
                )

                val prepared = buildList {
                    for (i in 0 until toolCallsArray.length()) {
                        val call = toolCallsArray.getJSONObject(i)
                        val id = call.optString("id")
                        val function = call.optJSONObject("function")
                        val name = function?.optString("name").orEmpty()
                        val args = runCatching {
                            JSONObject(function?.optString("arguments", "{}") ?: "{}")
                        }.getOrDefault(JSONObject())
                        val overLimit = toolCalls >= limits.maxToolCalls
                        if (!overLimit) toolCalls += 1
                        add(
                            PreparedCall(
                                id = id,
                                name = name,
                                args = args,
                                mode = modeFor(name, settings),
                                overLimit = overLimit
                            )
                        )
                    }
                }

                // Независимые вызовы одного ответа идут параллельно, если это безопасно.
                val parallel = prepared.size > 1 &&
                    prepared.all { !it.overLimit && parallelEligible(it.name, it.mode) }

                val outcomes = ToolBatch.run(prepared, parallel) { preparedCall ->
                    if (preparedCall.overLimit) {
                        ToolOutcome(
                            call = preparedCall,
                            rawResult = "Пропущено: исчерпан лимит вызовов инструментов.",
                            durationMs = 0L
                        )
                    } else {
                        val toolStarted = System.currentTimeMillis()
                        val raw = runCatching {
                            executeTool(
                                preparedCall.name,
                                preparedCall.args,
                                mcpByAlias,
                                mcpClient,
                                allowAsk,
                                settings,
                                writtenFiles,
                                allowedTools
                            )
                        }.getOrElse { "Ошибка: ${it.message}" }
                        ToolOutcome(
                            call = preparedCall,
                            rawResult = raw,
                            durationMs = System.currentTimeMillis() - toolStarted
                        )
                    }
                }

                for (outcome in outcomes) {
                    val call = outcome.call
                    val (artifact, result) = HtmlArtifacts.parseMarker(outcome.rawResult)
                    if (artifact != null) html = artifact

                    val ok = !result.startsWith("Ошибка") &&
                        !result.startsWith("Инструмент отключён") &&
                        !result.startsWith("Требуется подтверждение") &&
                        !result.startsWith("Пользователь запретил")

                    if (call.name == "speak" && ok) {
                        val spoken = call.args.optString("text").trim()
                        if (spoken.isNotEmpty()) speech = spoken.take(1_000)
                    }

                    Timber.i("Agent tool %s done: %d chars", call.name, result.length)
                    emit(
                        Step.Kind.TOOL,
                        call.name,
                        result.take(500),
                        call.args.toString(),
                        outcome.durationMs,
                        ok,
                        links = linksFor(call.name, call.args, result)
                    )
                    messages.put(
                        JSONObject()
                            .put("role", "tool")
                            .put("tool_call_id", call.id)
                            .put("content", result)
                    )
                }
            }

            finalize(
                client, settings, messages, limits, steps, writtenFiles, runId, traceKey,
                usage = usage,
                generationMs = generationMs,
                onAnswer = { record(AgentTrace.STATUS_BUDGET, it) },
                html = html,
                speech = speech
            )
        } catch (e: CancellationException) {
            record(AgentTrace.STATUS_CANCELLED, "Остановлено пользователем", "Отменено")
            if (traceKey != null) {
                AgentTrace.finish(traceKey, AgentTrace.STATUS_CANCELLED, "Остановлено пользователем")
            }
            throw e
        } catch (e: Exception) {
            val message = e.message ?: "Ошибка"
            record(AgentTrace.STATUS_FAILED, "Ошибка: $message", message)
            if (traceKey != null) {
                AgentTrace.finish(traceKey, AgentTrace.STATUS_FAILED, message)
            }
            throw e
        }
    }

    /** Системный промпт: персона, доп. пожелания, фиксированные правила, режим, память. */
    private fun systemPrompt(
        settings: JarvisSettings,
        summary: String,
        channel: String
    ): String {
        val facts = runCatching { MemoryRepository.promptBlock() }.getOrDefault("")
        val entities = runCatching { EntityRepository.promptBlock() }.getOrDefault("")
        val memory = listOf(facts, entities)
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        return AgentPrompt.build(
            settings = settings,
            channel = channel,
            memory = memory,
            summary = summary
        )
    }

    private suspend fun finalize(
        client: AiClient,
        settings: JarvisSettings,
        messages: JSONArray,
        budget: Budget,
        steps: List<Step>,
        writtenFiles: List<String>,
        runId: String,
        traceKey: String?,
        usage: UsageCounter,
        generationMs: Long,
        onAnswer: (String) -> Unit,
        html: HtmlArtifact? = null,
        speech: String? = null
    ): Result {
        val finalMessages = JSONArray()
        for (i in 0 until messages.length()) finalMessages.put(messages.get(i))
        finalMessages.put(
            JSONObject()
                .put("role", "user")
                .put(
                    "content",
                    "Исчерпан лимит: ${budget.maxSteps} шагов / ${budget.maxSeconds} секунд. " +
                        "Не вызывай инструменты. Кратко по-русски отчитайся: что уже сделано, " +
                        "что не успел и что предложить пользователю."
                )
        )

        val finalStarted = System.currentTimeMillis()
        val answer = runCatching {
            val response = client.chat(settings, finalMessages, null, maxTokens = 300)
            usage.add(response)
            SecretRedactor.redact(
                client.firstMessage(response).optString("content").trim().ifBlank { "Готово." }
            )
        }.getOrElse { localSummary(steps, budget) }
        val totalGenerationMs = generationMs + (System.currentTimeMillis() - finalStarted)

        onAnswer(answer)
        if (traceKey != null) AgentTrace.finish(traceKey, AgentTrace.STATUS_BUDGET, answer)
        return Result(
            text = answer,
            files = writtenFiles,
            steps = steps,
            status = AgentTrace.STATUS_BUDGET,
            runId = runId,
            html = html,
            speech = speech,
            promptTokens = usage.promptTokens,
            completionTokens = usage.completionTokens,
            generationMs = totalGenerationMs
        )
    }

    private fun localSummary(steps: List<Step>, budget: Budget): String {
        val done = steps
            .filter { it.kind == Step.Kind.TOOL && it.ok }
            .map { it.title }
            .distinct()
        return buildString {
            append("Не успел всё за ${budget.maxSteps} шагов. ")
            if (done.isEmpty()) append("Пока ничего не сделано.")
            else append("Сделано: ${done.joinToString(", ")}.")
        }
    }

    private suspend fun executeTool(
        name: String,
        args: JSONObject,
        remoteTools: Map<String, McpClient.Tool>,
        mcpClient: McpClient,
        allowAsk: Boolean,
        settings: JarvisSettings,
        writtenFiles: MutableList<String>,
        allowedTools: Set<String>? = null
    ): String {
        if (allowedTools != null && name !in allowedTools) {
            return "Инструмент недоступен в подзадаче."
        }
        if (name == "python_exec" && !settings.pythonEnabled) {
            return "Python отключён: Настройки → Python."
        }
        val custom = CustomToolStore.get(name)
        if (custom != null && !settings.customToolsEnabled) {
            return "Пользовательские инструменты отключены: Настройки → Мои инструменты."
        }
        if (!settings.securityAllowNetwork &&
            (name in NETWORK_TOOLS || name.startsWith("mcp__") || custom?.usesNetwork == true)
        ) {
            return "Сеть отключена в настройках безопасности: Настройки → Безопасность."
        }
        return when (modeFor(name, settings)) {
            "off" -> "Инструмент отключён пользователем."
            "ask" -> {
                if (!allowAsk) return "Требуется подтверждение пользователя в приложении."
                if (!ToolApproval.ask(name, args.toString())) return "Пользователь запретил выполнение."
                runTool(name, args, remoteTools, mcpClient, writtenFiles)
            }
            else -> runTool(name, args, remoteTools, mcpClient, writtenFiles)
        }
    }

    private fun linksFor(name: String, args: JSONObject, result: String): List<String> {
        val urls = mutableListOf<String>()
        if (name == "fetch_url" || name == "open_url") {
            args.optString("url").takeIf { it.startsWith("http") }?.let { urls += it }
        }
        Regex("""https?://[^\s"'<>)]+""").findAll(result).forEach {
            urls += it.value.trimEnd('.', ',', ';', ')')
        }
        return urls.distinct().take(6)
    }

    private fun modeFor(name: String, settings: JarvisSettings): String {
        // Пользовательский инструмент по умолчанию спрашивает подтверждение,
        // пока пользователь явно не выбрал режим в настройках.
        if (CustomToolStore.exists(name) && !ToolPolicy.isExplicit(name)) return "ask"
        val base = ToolPolicy.mode(name)
        // Озвучка — не опасное действие: автономность не требует подтверждения,
        // но явный выбор пользователя (off/ask) уважаем.
        if (name in ALWAYS_ALLOWED) return base
        if (base == "off") return base
        // Отправка файлов и изменения на телефоне подтверждаются всегда, если включено.
        if (name == "ssh_upload" && settings.securityConfirmSshUploads) return "ask"
        if (name in PHONE_WRITE_TOOLS && settings.securityConfirmPhoneWrites) return "ask"
        if (base != "allow") return base
        return when (settings.agentAutonomy) {
            "ask_all" -> "ask"
            "changes" -> if (name.startsWith("mcp__") || name in WRITE_TOOLS) "ask" else "allow"
            else -> "allow"
        }
    }

    private suspend fun runTool(
        name: String,
        args: JSONObject,
        remoteTools: Map<String, McpClient.Tool>,
        mcpClient: McpClient,
        writtenFiles: MutableList<String>
    ): String {
        val custom = CustomToolStore.get(name)
        val remote = remoteTools[name]
        val result = when {
            custom != null -> CustomToolRunner.execute(custom, args)
            remote != null -> mcpClient.call(remote, args)
            else -> SkillRegistry.execute(name, args)
        }

        if (name == "write_file") {
            val fileName = args.optString("name")
            if (fileName.isNotBlank()) {
                writtenFiles += "sandbox/" + Sandbox.resolve(fileName).name
            }
        }
        return result
    }

    /** Суммарный usage по всем запросам одного запуска. */
    private class UsageCounter {
        var promptTokens: Int = 0
            private set
        var completionTokens: Int = 0
            private set
        var totalTokens: Int = 0
            private set
        var reported: Boolean = false
            private set

        fun add(response: JSONObject) {
            val usage = response.optJSONObject("usage") ?: return
            val prompt = usage.optInt("prompt_tokens", 0)
            val completion = usage.optInt("completion_tokens", 0)
            if (prompt <= 0 && completion <= 0) return
            promptTokens += prompt
            completionTokens += completion
            totalTokens += usage.optInt("total_tokens", prompt + completion)
            reported = true
        }
    }
}

/** Компактная копия шага для журнала запусков и снимка незавершённого запуска. */
private fun AgentRunner.Step.toRunStep(): RunStep = RunStep(
    kind = kind.name,
    title = title,
    detail = detail,
    args = args,
    durationMs = durationMs,
    ok = ok,
    links = links
)
