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
