package com.example.hellocompose.ai

import com.example.hellocompose.data.AiModel
import com.example.hellocompose.data.AiProvider
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Клиент к нескольким провайдерам: OpenAI-совместимые `/chat/completions`
 * и Anthropic `/v1/messages`. Наружу отдаёт одинаковый OpenAI-подобный JSON,
 * чтобы цикл инструментов в [AgentRunner] не зависел от провайдера.
 *
 * HTTP-вызовы отменяемые: отмена корутины (кнопка «Стоп») сразу прерывает
 * OkHttp-запрос.
 */
class AiClient(
    private val settingsSource: SettingsSource? = null,
    internal val http: OkHttpClient = defaultClient(),
    /** Паузы между повторами 429/5xx; размер = число повторов. */
    private val retryDelaysMs: LongArray = longArrayOf(1_000, 3_000, 8_000)
) {

    /** Если провайдер не поддерживает stream/stream_options, откатываемся на обычный запрос. */
    @Volatile
    private var streamingEnabled = true

    suspend fun ask(question: String): String {
        val source = settingsSource ?: throw IOException("Нет источника настроек")
        return ask(source.current(), question)
    }

    suspend fun ask(
        settings: JarvisSettings,
        question: String,
        imageBase64: String? = null,
        history: List<Pair<String, String>> = emptyList()
    ): String {
        val messages = buildMessages(settings, question, imageBase64, history)
        return parseAnswer(chat(settings, messages).toString())
    }

    /**
     * Сжимает старую часть диалога в короткую сводку для долгой памяти ветки.
     */
    suspend fun summarize(
        settings: JarvisSettings,
        previousSummary: String,
        messages: List<Pair<String, String>>
    ): String {
        if (messages.isEmpty()) return previousSummary
        val system = "Ты сжимаешь историю диалога для памяти ассистента. " +
            "Составь краткую сводку на русском: факты о пользователе, принятые решения, " +
            "открытые вопросы и договорённости. Не добавляй того, чего не было в диалоге. " +
            "Не более 120 слов."
        val body = messages.joinToString("\n") { (role, text) ->
            (if (role == "user") "Пользователь: " else "Друг: ") + text.take(1_500)
        }
        val user = buildString {
            if (previousSummary.isNotBlank()) {
                append("Предыдущая сводка:\n")
                append(previousSummary)
                append("\n\n")
            }
            append("Новые сообщения:\n")
            append(body)
            append("\n\nСоставь обновлённую сводку.")
        }
        val array = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", system))
            put(JSONObject().put("role", "user").put("content", user))
        }
        val response = chat(settings, array, maxTokens = 500)
        return firstMessage(response).optString("content").trim()
    }

    /** Один запрос к выбранному провайдеру. Может вернуть tool_calls. */
    internal suspend fun chat(
        settings: JarvisSettings,
        messages: JSONArray,
        tools: JSONArray? = null,
        maxTokens: Int? = null
    ): JSONObject {
        val provider = settings.resolvedProvider
        if (provider.apiKey.isBlank()) {
            throw IOException("Не задан API-ключ (Настройки → Провайдеры → ${provider.name})")
        }
        val model = settings.resolvedModelId
        if (model.isBlank()) {
            throw IOException(
                "У провайдера «${provider.name}» нет моделей. Добавь модель в Настройки → Провайдеры."
            )
        }
        return if (provider.isAnthropic) {
            chatAnthropic(provider, model, messages, tools, maxTokens)
        } else {
            chatOpenAi(provider, model, messages, tools, maxTokens)
        }
    }

    private suspend fun chatOpenAi(
        provider: AiProvider,
        model: String,
        messages: JSONArray,
        tools: JSONArray?,
        maxTokens: Int?
    ): JSONObject {
        val url = provider.baseUrl.trimEnd('/') + "/chat/completions"
        val body = JSONObject().apply {
            put("model", model)
            put("stream", false)
            put("temperature", 0.3)
            put("messages", messages)
            if (maxTokens != null) put("max_tokens", maxTokens)
            if (tools != null && tools.length() > 0) {
                put("tools", tools)
                put("tool_choice", "auto")
            }
        }.toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${provider.apiKey}")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(JSON))
            .build()

        return executeJson(request)
    }

    private suspend fun chatAnthropic(
        provider: AiProvider,
        model: String,
        messages: JSONArray,
        tools: JSONArray?,
        maxTokens: Int?
    ): JSONObject {
        val (system, converted) = anthropicMessages(messages)
        val body = JSONObject().apply {
            put("model", model)
            put("max_tokens", maxTokens ?: 4096)
            put("temperature", 0.3)
            if (system.isNotBlank()) put("system", system)
            put("messages", converted)
            if (tools != null && tools.length() > 0) {
                put("tools", anthropicTools(tools))
                put("tool_choice", JSONObject().put("type", "auto"))
            }
        }.toString()

        val request = anthropicRequest(provider, "/v1/messages", body)
        return parseAnthropicResponse(executeJson(request))
    }

    /** Список моделей провайдера через /models (OpenAI) или /v1/models (Anthropic). */
    suspend fun listModels(provider: AiProvider): List<AiModel> {
        if (provider.apiKey.isBlank()) {
            throw IOException("Сначала добавь API-ключ для «${provider.name}»")
        }
        val base = provider.baseUrl.trimEnd('/')
        val request = if (provider.isAnthropic) {
            anthropicRequest(provider, "/v1/models?limit=100", null, get = true)
        } else {
            Request.Builder()
                .url(base + "/models")
                .addHeader("Authorization", "Bearer ${provider.apiKey}")
                .get()
                .build()
        }
        val json = executeJson(request)
        val data = json.optJSONArray("data") ?: throw IOException("Ответ без списка моделей")
        val known = provider.models.associateBy { it.id }
        return buildList {
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                if (id.isBlank()) continue
                val old = known[id]
                add(
                    AiModel(
                        id = id,
                        name = item.optString("display_name").ifBlank { old?.name.orEmpty() },
                        inputPrice = old?.inputPrice.orEmpty(),
                        outputPrice = old?.outputPrice.orEmpty()
                    )
                )
            }
        }
    }

    private fun anthropicRequest(
        provider: AiProvider,
        path: String,
        body: String?,
        get: Boolean = false
    ): Request {
        val base = provider.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/v1")) base + path.removePrefix("/v1") else base + path
        val builder = Request.Builder()
            .url(url)
            .addHeader("x-api-key", provider.apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
        return if (get) builder.get().build()
        else builder.post(body.orEmpty().toRequestBody(JSON)).build()
    }

    private class HttpStatusException(
        val code: Int,
        val body: String,
        val retryAfterMs: Long? = null
    ) : IOException("HTTP $code: ${body.take(300)}")

    private suspend fun executeJson(request: Request): JSONObject {
        var attempt = 0
        while (true) {
            try {
                return executeJsonOnce(request)
            } catch (e: HttpStatusException) {
                if (e.code in RETRYABLE_CODES && attempt < retryDelaysMs.size) {
                    val wait = e.retryAfterMs ?: retryDelaysMs[attempt]
                    Timber.i("AI HTTP %d, retry in %d ms", e.code, wait)
                    delay(wait)
                    attempt++
                    continue
                }
                throw e
            }
        }
    }

    private suspend fun executeJsonOnce(request: Request): JSONObject {
        val call = http.newCall(request)
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { r ->
                            val raw = r.body?.string().orEmpty()
                            if (!r.isSuccessful) {
                                throw HttpStatusException(
                                    r.code,
                                    raw,
                                    retryAfterMs(r.header("Retry-After"))
                                )
                            }
                            if (continuation.isActive) continuation.resume(JSONObject(raw))
                        }
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }
    }

    private fun retryAfterMs(header: String?): Long? {
        val seconds = header?.trim()?.toLongOrNull() ?: return null
        return (seconds * 1_000L).coerceIn(0L, 30_000L)
    }

    /**
     * Стриминговый запрос (SSE). Возвращает собранный ответ в том же виде,
     * что и [chat]. [onDelta] вызывается на сетевом потоке.
     */
    internal suspend fun chatStream(
        settings: JarvisSettings,
        messages: JSONArray,
        tools: JSONArray? = null,
        maxTokens: Int? = null,
        onDelta: (String) -> Unit
    ): JSONObject {
        if (!streamingEnabled) return chat(settings, messages, tools, maxTokens)
        val provider = settings.resolvedProvider
        if (provider.apiKey.isBlank()) {
            throw IOException("Не задан API-ключ (Настройки → Провайдеры → ${provider.name})")
        }
        if (settings.resolvedModelId.isBlank()) {
            throw IOException(
                "У провайдера «${provider.name}» нет моделей. Добавь модель в Настройки → Провайдеры."
            )
        }
        var emitted = false
        var attempt = 0
        while (true) {
            try {
                return streamOnce(settings, provider, messages, tools, maxTokens) { delta ->
                    if (!emitted) Timber.d("Streaming response started")
                    emitted = true
                    onDelta(delta)
                }
            } catch (e: IOException) {
                if (emitted) throw e
                val http = e as? HttpStatusException
                val retryable = http == null || http.code in RETRYABLE_CODES
                if (retryable && attempt < retryDelaysMs.size) {
                    val wait = http?.retryAfterMs ?: retryDelaysMs[attempt]
                    Timber.i("AI stream error (%s), retry in %d ms", e.message, wait)
                    delay(wait)
                    attempt++
                    continue
                }
                if (http != null && http.code !in STREAM_FALLBACK_CODES) throw e
                streamingEnabled = false
                return chat(settings, messages, tools, maxTokens)
            }
        }
    }

    private suspend fun streamOnce(
        settings: JarvisSettings,
        provider: AiProvider,
        messages: JSONArray,
        tools: JSONArray?,
        maxTokens: Int?,
        onDelta: (String) -> Unit
    ): JSONObject {
        val model = settings.resolvedModelId
        val request = if (provider.isAnthropic) {
            val (system, converted) = anthropicMessages(messages)
            val body = JSONObject().apply {
                put("model", model)
                put("max_tokens", maxTokens ?: 4096)
                put("stream", true)
                put("temperature", 0.3)
                if (system.isNotBlank()) put("system", system)
                put("messages", converted)
                if (tools != null && tools.length() > 0) {
                    put("tools", anthropicTools(tools))
                    put("tool_choice", JSONObject().put("type", "auto"))
                }
            }.toString()
            anthropicRequest(provider, "/v1/messages", body)
        } else {
            val body = JSONObject().apply {
                put("model", model)
                put("stream", true)
                put("stream_options", JSONObject().put("include_usage", true))
                put("temperature", 0.3)
                put("messages", messages)
                if (maxTokens != null) put("max_tokens", maxTokens)
                if (tools != null && tools.length() > 0) {
                    put("tools", tools)
                    put("tool_choice", "auto")
                }
            }.toString()
            Request.Builder()
                .url(provider.baseUrl.trimEnd('/') + "/chat/completions")
                .addHeader("Authorization", "Bearer ${provider.apiKey}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "text/event-stream")
                .post(body.toRequestBody(JSON))
                .build()
        }

        val call = http.newCall(request)
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { r ->
                            if (!r.isSuccessful) {
                                val raw = r.body?.string().orEmpty()
                                throw HttpStatusException(
                                    r.code,
                                    raw,
                                    retryAfterMs(r.header("Retry-After"))
                                )
                            }
                            val contentType = r.header("Content-Type").orEmpty()
                            if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                                val raw = r.body?.string().orEmpty()
                                val json = JSONObject(raw)
                                if (continuation.isActive) {
                                    continuation.resume(
                                        if (provider.isAnthropic) parseAnthropicResponse(json) else json
                                    )
                                }
                                return@use
                            }
                            val result = if (provider.isAnthropic) {
                                readAnthropicStream(r, onDelta)
                            } else {
                                readOpenAiStream(r, onDelta)
                            }
                            if (continuation.isActive) continuation.resume(result)
                        }
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }
    }

    private fun readOpenAiStream(response: Response, onDelta: (String) -> Unit): JSONObject {
        val source = response.body?.source() ?: throw IOException("Пустой поток ответа")
        val content = StringBuilder()
        val toolCalls = sortedMapOf<Int, ToolAccumulator>()
        var usage: JSONObject? = null

        while (true) {
            val line = source.readUtf8Line() ?: break
            if (line.isBlank() || !line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data.isEmpty()) continue
            if (data == "[DONE]") break
            val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
            chunk.optJSONObject("usage")?.let { usage = it }

            val choices = chunk.optJSONArray("choices") ?: continue
            for (ci in 0 until choices.length()) {
                val choice = choices.optJSONObject(ci) ?: continue
                val delta = choice.optJSONObject("delta") ?: continue

                val text = delta.optString("content")
                if (text.isNotEmpty() && text != "null") {
                    content.append(text)
                    onDelta(text)
                }

                val calls = delta.optJSONArray("tool_calls") ?: continue
                for (i in 0 until calls.length()) {
                    val item = calls.optJSONObject(i) ?: continue
                    val index = item.optInt("index", i)
                    val acc = toolCalls.getOrPut(index) { ToolAccumulator() }
                    item.optString("id").takeIf { it.isNotBlank() }?.let { acc.id = it }
                    val function = item.optJSONObject("function") ?: continue
                    function.optString("name").takeIf { it.isNotBlank() }?.let { acc.name.append(it) }
                    function.optString("arguments").takeIf { it.isNotEmpty() }?.let { acc.arguments.append(it) }
                }
            }
        }

        val message = JSONObject()
            .put("role", "assistant")
            .put("content", content.toString())
        if (toolCalls.isNotEmpty()) {
            message.put("tool_calls", openAiToolCalls(toolCalls))
        }
        val result = JSONObject().put(
            "choices",
            JSONArray().put(JSONObject().put("message", message))
        )
        if (usage != null) result.put("usage", usage)
        return result
    }

    private fun readAnthropicStream(response: Response, onDelta: (String) -> Unit): JSONObject {
        val source = response.body?.source() ?: throw IOException("Пустой поток ответа")
        val text = StringBuilder()
        val tools = sortedMapOf<Int, AnthropicToolAccumulator>()
        var inputTokens = 0
        var outputTokens = 0
        var stopReason = ""

        while (true) {
            val line = source.readUtf8Line() ?: break
            if (line.isBlank() || !line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data.isEmpty() || data == "[DONE]") continue
            val event = runCatching { JSONObject(data) }.getOrNull() ?: continue
            when (event.optString("type")) {
                "message_start" -> {
                    inputTokens = event.optJSONObject("message")
                        ?.optJSONObject("usage")?.optInt("input_tokens") ?: inputTokens
                }
                "content_block_start" -> {
                    val index = event.optInt("index", tools.size)
                    val block = event.optJSONObject("content_block") ?: continue
                    if (block.optString("type") == "tool_use") {
                        tools.getOrPut(index) {
                            AnthropicToolAccumulator(
                                id = block.optString("id"),
                                name = block.optString("name")
                            )
                        }
                    }
                }
                "content_block_delta" -> {
                    val index = event.optInt("index", 0)
                    val delta = event.optJSONObject("delta") ?: continue
                    when (delta.optString("type")) {
                        "text_delta" -> {
                            val part = delta.optString("text")
                            if (part.isNotEmpty()) {
                                text.append(part)
                                onDelta(part)
                            }
                        }
                        "input_json_delta" -> {
                            tools.getOrPut(index) { AnthropicToolAccumulator("", "") }
                                .arguments.append(delta.optString("partial_json"))
                        }
                    }
                }
                "message_delta" -> {
                    stopReason = event.optJSONObject("delta")?.optString("stop_reason")
                        ?: stopReason
                    outputTokens = event.optJSONObject("usage")?.optInt("output_tokens")
                        ?: outputTokens
                }
                "error" -> {
                    val message = event.optJSONObject("error")?.optString("message")
                        ?: "Ошибка Anthropic"
                    throw IOException(message)
                }
            }
        }
        Timber.d("Anthropic stream stop=%s", stopReason)
        return anthropicResult(text.toString(), tools, inputTokens, outputTokens)
    }

    private class ToolAccumulator {
        var id: String = ""
        val name = StringBuilder()
        val arguments = StringBuilder()
    }

    private data class AnthropicToolAccumulator(
        val id: String,
        val name: String,
        val arguments: StringBuilder = StringBuilder()
    )

    private fun openAiToolCalls(toolCalls: Map<Int, ToolAccumulator>): JSONArray = JSONArray().apply {
        toolCalls.forEach { (index, acc) ->
            put(
                JSONObject()
                    .put("id", acc.id.ifBlank { "call_$index" })
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", acc.name.toString())
                            .put("arguments", acc.arguments.toString().ifBlank { "{}" })
                    )
            )
        }
    }

    private fun anthropicResult(
        text: String,
        tools: Map<Int, AnthropicToolAccumulator>,
        inputTokens: Int,
        outputTokens: Int
    ): JSONObject {
        val message = JSONObject().put("role", "assistant").put("content", text)
        if (tools.isNotEmpty()) {
            message.put(
                "tool_calls",
                JSONArray().apply {
                    tools.forEach { (index, acc) ->
                        val raw = acc.arguments.toString().ifBlank { "{}" }
                        put(
                            JSONObject()
                                .put("id", acc.id.ifBlank { "toolu_$index" })
                                .put("type", "function")
                                .put(
                                    "function",
                                    JSONObject()
                                        .put("name", acc.name)
                                        .put("arguments", raw)
                                )
                        )
                    }
                }
            )
        }
        val usage = JSONObject()
            .put("prompt_tokens", inputTokens)
            .put("completion_tokens", outputTokens)
            .put("total_tokens", inputTokens + outputTokens)
        return JSONObject()
            .put("choices", JSONArray().put(JSONObject().put("message", message)))
            .put("usage", usage)
    }

    /** Anthropic: system отдельно, tool-результаты одним user-сообщением. */
    internal fun anthropicMessages(messages: JSONArray): Pair<String, JSONArray> {
        val system = StringBuilder()
        val result = JSONArray()
        var pendingToolResults = JSONArray()

        fun flushToolResults() {
            if (pendingToolResults.length() == 0) return
            result.put(JSONObject().put("role", "user").put("content", pendingToolResults))
            pendingToolResults = JSONArray()
        }

        for (i in 0 until messages.length()) {
            val message = messages.optJSONObject(i) ?: continue
            val role = message.optString("role")
            when (role) {
                "system" -> {
                    val text = message.optString("content")
                    if (text.isNotBlank()) {
                        if (system.isNotEmpty()) system.append("\n\n")
                        system.append(text)
                    }
                }
                "user" -> {
                    flushToolResults()
                    result.put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", anthropicContent(message.opt("content"), "user"))
                    )
                }
                "assistant" -> {
                    flushToolResults()
                    val content = JSONArray()
                    val text = message.optString("content")
                    if (text.isNotBlank() && text != "null") {
                        content.put(JSONObject().put("type", "text").put("text", text))
                    }
                    val calls = message.optJSONArray("tool_calls") ?: JSONArray()
                    for (c in 0 until calls.length()) {
                        val call = calls.optJSONObject(c) ?: continue
                        val function = call.optJSONObject("function") ?: continue
                        val args = runCatching {
                            JSONObject(function.optString("arguments").ifBlank { "{}" })
                        }.getOrDefault(JSONObject())
                        content.put(
                            JSONObject()
                                .put("type", "tool_use")
                                .put("id", call.optString("id"))
                                .put("name", function.optString("name"))
                                .put("input", args)
                        )
                    }
                    if (content.length() == 0) {
                        content.put(JSONObject().put("type", "text").put("text", " "))
                    }
                    result.put(JSONObject().put("role", "assistant").put("content", content))
                }
                "tool" -> {
                    pendingToolResults.put(
                        JSONObject()
                            .put("type", "tool_result")
                            .put("tool_use_id", message.optString("tool_call_id"))
                            .put("content", message.optString("content"))
                    )
                }
            }
        }
        flushToolResults()
        return system.toString() to result
    }

    private fun anthropicContent(value: Any?, role: String): JSONArray {
        val content = JSONArray()
        if (value is String) {
            content.put(JSONObject().put("type", "text").put("text", value))
            return content
        }
        if (value is JSONArray) {
            for (i in 0 until value.length()) {
                val part = value.optJSONObject(i) ?: continue
                when (part.optString("type")) {
                    "text" -> content.put(
                        JSONObject().put("type", "text").put("text", part.optString("text"))
                    )
                    "image_url" -> {
                        val url = part.optJSONObject("image_url")?.optString("url").orEmpty()
                        val prefix = "data:"
                        if (url.startsWith(prefix)) {
                            val meta = url.removePrefix(prefix).substringBefore(',')
                            val mediaType = meta.substringBefore(';').ifBlank { "image/jpeg" }
                            val data = url.substringAfter(',', "")
                            content.put(
                                JSONObject()
                                    .put("type", "image")
                                    .put(
                                        "source",
                                        JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", mediaType)
                                            .put("data", data)
                                    )
                            )
                        }
                    }
                }
            }
        }
        if (content.length() == 0 && role == "user") {
            content.put(JSONObject().put("type", "text").put("text", " "))
        }
        return content
    }

    internal fun anthropicTools(tools: JSONArray): JSONArray = JSONArray().apply {
        for (i in 0 until tools.length()) {
            val item = tools.optJSONObject(i) ?: continue
            val function = item.optJSONObject("function") ?: continue
            put(
                JSONObject()
                    .put("name", function.optString("name"))
                    .put("description", function.optString("description"))
                    .put(
                        "input_schema",
                        function.optJSONObject("parameters") ?: JSONObject().put("type", "object")
                    )
            )
        }
    }

    internal fun parseAnthropicResponse(response: JSONObject): JSONObject {
        val content = response.optJSONArray("content")
            ?: throw IOException("Ответ Anthropic без content")
        val text = StringBuilder()
        val tools = JSONArray()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            when (block.optString("type")) {
                "text" -> text.append(block.optString("text"))
                "tool_use" -> tools.put(
                    JSONObject()
                        .put("id", block.optString("id"))
                        .put("type", "function")
                        .put(
                            "function",
                            JSONObject()
                                .put("name", block.optString("name"))
                                .put(
                                    "arguments",
                                    block.optJSONObject("input")?.toString() ?: "{}"
                                )
                        )
                )
            }
        }
        val message = JSONObject().put("role", "assistant").put("content", text.toString())
        if (tools.length() > 0) message.put("tool_calls", tools)
        val usage = response.optJSONObject("usage")
        val input = usage?.optInt("input_tokens") ?: 0
        val output = usage?.optInt("output_tokens") ?: 0
        return JSONObject()
            .put("choices", JSONArray().put(JSONObject().put("message", message)))
            .put(
                "usage",
                JSONObject()
                    .put("prompt_tokens", input)
                    .put("completion_tokens", output)
                    .put("total_tokens", input + output)
            )
    }

    internal fun buildMessages(
        settings: JarvisSettings,
        question: String,
        imageBase64: String?,
        history: List<Pair<String, String>>,
        systemPrompt: String = settings.systemPrompt
    ): JSONArray {
        val userContent: Any = if (imageBase64 == null) {
            question
        } else {
            JSONArray().apply {
                put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", question.ifBlank { "Что на этом изображении?" })
                )
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64"))
                )
            }
        }

        return JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            recentHistory(history).forEach { (role, text) ->
                if (role == "user" || role == "assistant") {
                    put(JSONObject().put("role", role).put("content", text))
                }
            }
            put(JSONObject().put("role", "user").put("content", userContent))
        }
    }

    /** Последние 20 сообщений, но не больше ~12k символов. */
    private fun recentHistory(history: List<Pair<String, String>>): List<Pair<String, String>> {
        val trimmed = history.takeLast(20)
        val result = ArrayDeque<Pair<String, String>>()
        var chars = 0
        for (i in trimmed.indices.reversed()) {
            val pair = trimmed[i]
            val length = pair.second.length + 8
            if (chars + length > MAX_CONTEXT_CHARS && result.isNotEmpty()) break
            result.addFirst(pair)
            chars += length
        }
        return result.toList()
    }

    internal fun firstMessage(response: JSONObject): JSONObject {
        val choices = response.optJSONArray("choices")
            ?: throw IOException("Ответ без choices")
        if (choices.length() == 0) throw IOException("Пустой choices")
        return choices.getJSONObject(0).optJSONObject("message")
            ?: throw IOException("Ответ без message")
    }

    companion object {
        private const val MAX_CONTEXT_CHARS = 12_000
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val RETRYABLE_CODES = setOf(408, 429, 500, 502, 503, 504)
        private val STREAM_FALLBACK_CODES = setOf(400, 404, 405, 415, 422)

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()

        fun parseAnswer(raw: String): String {
            val json = JSONObject(raw)
            val choices = json.optJSONArray("choices")
                ?: throw IOException("Ответ без choices: ${raw.take(200)}")
            if (choices.length() == 0) throw IOException("Пустой choices")
            val content = choices.getJSONObject(0)
                .optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            if (content.isBlank() || content == "null") throw IOException("Пустой ответ модели")
            return content.trim()
        }
    }
}
