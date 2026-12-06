package com.example.hellocompose.ai

import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsSource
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
 * Client for any OpenAI-compatible /chat/completions endpoint.
 *
 * HTTP-вызовы отменяемые: отмена корутины (кнопка «Стоп») сразу прерывает
 * OkHttp-запрос. Цикл инструментов живёт в [AgentRunner].
 */
class AiClient(
    private val settingsSource: SettingsSource? = null,
    internal val http: OkHttpClient = defaultClient()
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

    /**
     * Один запрос к /chat/completions. Может вернуть tool_calls.
     */
    internal suspend fun chat(
        settings: JarvisSettings,
        messages: JSONArray,
        tools: JSONArray? = null,
        maxTokens: Int? = null
    ): JSONObject {
        if (settings.apiKey.isBlank()) {
            throw IOException("Не задан API-ключ (Настройки → API key)")
        }
        val url = settings.baseUrl.trimEnd('/') + "/chat/completions"

        val body = JSONObject().apply {
            put("model", settings.model)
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
            .addHeader("Authorization", "Bearer ${settings.apiKey}")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(JSON))
            .build()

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
                                throw IOException("HTTP ${r.code}: ${raw.take(300)}")
                            }
                            val json = JSONObject(raw)
                            if (continuation.isActive) continuation.resume(json)
                        }
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }
    }

    /**
     * Стриминговый запрос к /chat/completions (SSE).
     *
     * Возвращает собранный ответ в том же виде, что и [chat], чтобы цикл агента
     * не зависел от транспорта. [onDelta] вызывается на сетевом потоке по мере
     * поступления текста. При ошибке до первого фрагмента — откат на обычный запрос.
     */
    internal suspend fun chatStream(
        settings: JarvisSettings,
        messages: JSONArray,
        tools: JSONArray? = null,
        maxTokens: Int? = null,
        onDelta: (String) -> Unit
    ): JSONObject {
        if (!streamingEnabled) return chat(settings, messages, tools, maxTokens)
        var emitted = false
        return try {
            streamOnce(settings, messages, tools, maxTokens) { delta ->
                if (!emitted) Timber.d("Streaming response started")
                emitted = true
                onDelta(delta)
            }
        } catch (e: IOException) {
            if (emitted) throw e
            streamingEnabled = false
            chat(settings, messages, tools, maxTokens)
        }
    }

    private suspend fun streamOnce(
        settings: JarvisSettings,
        messages: JSONArray,
        tools: JSONArray?,
        maxTokens: Int?,
        onDelta: (String) -> Unit
    ): JSONObject {
        if (settings.apiKey.isBlank()) {
            throw IOException("Не задан API-ключ (Настройки → API key)")
        }
        val url = settings.baseUrl.trimEnd('/') + "/chat/completions"
        val body = JSONObject().apply {
            put("model", settings.model)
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

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${settings.apiKey}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(body.toRequestBody(JSON))
            .build()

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
                                throw IOException("HTTP ${r.code}: ${raw.take(300)}")
                            }
                            // Провайдер может проигнорировать stream и вернуть обычный JSON.
                            val contentType = r.header("Content-Type").orEmpty()
                            if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                                val raw = r.body?.string().orEmpty()
                                val json = JSONObject(raw)
                                if (continuation.isActive) continuation.resume(json)
                                return@use
                            }
                            val source = r.body?.source()
                                ?: throw IOException("Пустой поток ответа")

                            val content = StringBuilder()
                            val toolCalls = sortedMapOf<Int, ToolAccumulator>()
                            var usage: JSONObject? = null

                            while (true) {
                                val line = source.readUtf8Line() ?: break
                                if (line.isBlank() || !line.startsWith("data:")) continue
                                val data = line.removePrefix("data:").trim()
                                if (data.isEmpty()) continue
                                if (data == "[DONE]") break
                                val chunk = runCatching { JSONObject(data) }.getOrNull()
                                    ?: continue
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

                                    val calls = delta.optJSONArray("tool_calls")
                                    if (calls == null) continue
                                    for (i in 0 until calls.length()) {
                                        val item = calls.optJSONObject(i) ?: continue
                                        val index = item.optInt("index", i)
                                        val acc = toolCalls.getOrPut(index) { ToolAccumulator() }
                                        item.optString("id").takeIf { it.isNotBlank() }
                                            ?.let { acc.id = it }
                                        val function = item.optJSONObject("function") ?: continue
                                        function.optString("name").takeIf { it.isNotBlank() }
                                            ?.let { acc.name.append(it) }
                                        function.optString("arguments").takeIf { it.isNotEmpty() }
                                            ?.let { acc.arguments.append(it) }
                                    }
                                }
                            }

                            val message = JSONObject()
                                .put("role", "assistant")
                                .put("content", content.toString())
                            if (toolCalls.isNotEmpty()) {
                                message.put(
                                    "tool_calls",
                                    JSONArray().apply {
                                        toolCalls.forEach { (index, acc) ->
                                            put(
                                                JSONObject()
                                                    .put("id", acc.id.ifBlank { "call_$index" })
                                                    .put("type", "function")
                                                    .put(
                                                        "function",
                                                        JSONObject()
                                                            .put("name", acc.name.toString())
                                                            .put(
                                                                "arguments",
                                                                acc.arguments.toString()
                                                                    .ifBlank { "{}" }
                                                            )
                                                    )
                                            )
                                        }
                                    }
                                )
                            }

                            val result = JSONObject().put(
                                "choices",
                                JSONArray().put(JSONObject().put("message", message))
                            )
                            if (usage != null) result.put("usage", usage)
                            if (continuation.isActive) continuation.resume(result)
                        }
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }
    }

    private class ToolAccumulator {
        var id: String = ""
        val name = StringBuilder()
        val arguments = StringBuilder()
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

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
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
