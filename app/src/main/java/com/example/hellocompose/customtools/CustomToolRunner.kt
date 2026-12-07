package com.example.hellocompose.customtools

import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.security.WebGuard
import com.example.hellocompose.skills.SkillRegistry
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Исполнение пользовательского инструмента. Никакого eval: только http
 * (с проверкой публичных адресов) и существующие безопасные навыки.
 */
object CustomToolRunner {

    private const val MAX_HTTP_BYTES = 256_000L
    private const val MAX_RESULT = 16_000
    private const val MAX_REDIRECTS = 3

    private class StepFailure(message: String) : Exception(message)

    private val client: OkHttpClient = AiClient.defaultClient()
        .newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    fun execute(tool: CustomTool, args: JSONObject): String {
        val input = args.optString("input")
        var result = ""
        tool.steps.forEachIndexed { index, step ->
            val stepResult = try {
                runStep(step, input, result)
            } catch (failure: StepFailure) {
                return "Ошибка в шаге ${index + 1} (${step.type}): ${failure.message}"
            } catch (error: Exception) {
                return "Ошибка в шаге ${index + 1} (${step.type}): ${error.message}"
            }
            result = stepResult.take(MAX_RESULT)
        }
        return buildString {
            append("Инструмент «${tool.name}» выполнен.")
            if (result.isNotBlank()) {
                append("\n")
                append(result.take(MAX_RESULT))
            }
        }
    }

    private fun runStep(step: CustomToolStep, input: String, previous: String): String {
        fun template(value: String): String = CustomTemplates.apply(value, input, previous)
        return when (step.type) {
            CustomToolTypes.HTTP -> http(step) { template(it) }
            CustomToolTypes.READ_FILE -> skill(
                "read_file",
                JSONObject().put("name", template(step.name))
            )
            CustomToolTypes.WRITE_FILE -> skill(
                "write_file",
                JSONObject()
                    .put("name", template(step.name))
                    .put("content", template(step.content))
            )
            CustomToolTypes.ADD_NOTE -> skill(
                "add_note",
                JSONObject().put("text", template(step.text))
            )
            CustomToolTypes.ADD_TASK -> skill(
                "add_task",
                JSONObject().apply {
                    put("text", template(step.text))
                    if (step.due.isNotBlank()) put("due", template(step.due))
                }
            )
            else -> throw StepFailure("неизвестный шаг «${step.type}»")
        }
    }

    private fun skill(name: String, args: JSONObject): String {
        val result = SkillRegistry.execute(name, args)
        if (result.startsWith("Ошибка") || result.startsWith("Неизвестный навык")) {
            throw StepFailure(result)
        }
        return result
    }

    private fun http(
        step: CustomToolStep,
        template: (String) -> String
    ): String {
        var url = template(step.url).trim()
        val method = step.method.uppercase()
        var hops = 0
        while (true) {
            val safe = WebGuard.safeUrl(url)
                ?: throw StepFailure("недопустимый или локальный URL")
            val body = template(step.body)
            if ((method == "GET" || method == "DELETE") && body.isNotBlank()) {
                throw StepFailure("$method не поддерживает тело запроса")
            }
            val requestBody = if (method == "GET" || method == "DELETE") {
                null
            } else {
                val type = if (body.trimStart().startsWith("{") || body.trimStart().startsWith("[")) {
                    "application/json; charset=utf-8"
                } else {
                    "text/plain; charset=utf-8"
                }
                body.toRequestBody(type.toMediaType())
            }

            val builder = Request.Builder().url(safe)
            step.headers.forEach { (key, value) ->
                runCatching { builder.header(template(key), template(value)) }
            }
            if (requestBody != null && step.headers.keys.none { it.equals("Content-Type", true) }) {
                builder.header("Content-Type", requestBody.contentType().toString())
            }
            builder.method(method, requestBody)

            val response = runCatching { client.newCall(builder.build()).execute() }
                .getOrElse { throw StepFailure("сеть: ${it.message}") }
            response.use {
                if (it.code in 300..399) {
                    if (hops >= MAX_REDIRECTS) throw StepFailure("слишком много редиректов")
                    val location = it.header("Location")
                        ?: throw StepFailure("редирект без адреса")
                    url = runCatching { java.net.URL(safe, location).toString() }.getOrNull()
                        ?: throw StepFailure("некорректный адрес редиректа")
                    hops += 1
                    return@use
                }
                if (it.code !in 200..299) throw StepFailure("HTTP ${it.code}")
                val text = runCatching {
                    it.peekBody(MAX_HTTP_BYTES).string()
                }.getOrElse { "" }
                return text.take(MAX_RESULT).ifBlank { "Пустой ответ." }
            }
        }
    }
}
