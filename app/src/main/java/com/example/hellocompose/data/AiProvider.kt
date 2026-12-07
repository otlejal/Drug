package com.example.hellocompose.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Протокол общения с провайдером. */
object AiProtocol {
    const val OPENAI = "openai"
    const val ANTHROPIC = "anthropic"

    fun title(value: String): String = when (value) {
        ANTHROPIC -> "Anthropic"
        else -> "OpenAI-совместимый"
    }
}

/**
 * Модель внутри провайдера. Цены — $ за 1 млн токенов; пустая строка значит
 * «взять общий тариф из настроек».
 */
data class AiModel(
    val id: String,
    val name: String = "",
    val inputPrice: String = "",
    val outputPrice: String = ""
) {
    val title: String get() = name.ifBlank { id }

    fun inputPriceOr(fallback: Double): Double = inputPrice.toDoubleOrNull() ?: fallback

    fun outputPriceOr(fallback: Double): Double = outputPrice.toDoubleOrNull() ?: fallback

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("inputPrice", inputPrice)
        .put("outputPrice", outputPrice)

    companion object {
        fun fromJson(json: JSONObject): AiModel? {
            val id = json.optString("id").trim()
            if (id.isBlank()) return null
            return AiModel(
                id = id,
                name = json.optString("name"),
                inputPrice = json.optString("inputPrice"),
                outputPrice = json.optString("outputPrice")
            )
        }
    }
}

/** Один провайдер: адрес API, ключ и собственный список моделей. */
data class AiProvider(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: String = AiProtocol.OPENAI,
    val baseUrl: String,
    val apiKey: String = "",
    val models: List<AiModel> = emptyList()
) {
    val isAnthropic: Boolean get() = protocol == AiProtocol.ANTHROPIC

    fun model(modelId: String): AiModel? = models.firstOrNull { it.id == modelId }

    fun defaultModel(): AiModel? = models.firstOrNull()

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("protocol", protocol)
        .put("baseUrl", baseUrl)
        .put("apiKey", apiKey)
        .put(
            "models",
            JSONArray().apply {
                models.forEach { put(it.toJson()) }
            }
        )

    companion object {
        fun fromJson(json: JSONObject): AiProvider? {
            val baseUrl = json.optString("baseUrl").trim()
            if (baseUrl.isBlank()) return null
            val models = buildList {
                val array = json.optJSONArray("models") ?: JSONArray()
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { AiModel.fromJson(it) }?.let(::add)
                }
            }
            return AiProvider(
                id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
                name = json.optString("name").ifBlank { hostName(baseUrl) },
                protocol = json.optString("protocol").ifBlank { AiProtocol.OPENAI },
                baseUrl = baseUrl,
                apiKey = json.optString("apiKey"),
                models = models
            )
        }

        fun hostName(baseUrl: String): String =
            baseUrl.substringAfter("://").substringBefore('/').ifBlank { "Провайдер" }
    }
}

object AiProviderCodec {
    fun encode(providers: List<AiProvider>): String = JSONArray().apply {
        providers.forEach { put(it.toJson()) }
    }.toString()

    /** Пустая строка или битый JSON — пустой список, а не падение. */
    fun decode(raw: String): List<AiProvider> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { AiProvider.fromJson(it) }?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Готовые провайдеры для быстрого добавления. Ключ и модели пользователь
 * дополняет сам; список моделей можно обновить кнопкой «Загрузить модели».
 */
object ProviderPresets {
    val deepSeek = AiProvider(
        id = "deepseek",
        name = "DeepSeek",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.deepseek.com",
        models = listOf(
            AiModel("deepseek-chat", "DeepSeek Chat", "0.30", "1.20"),
            AiModel("deepseek-reasoner", "DeepSeek Reasoner", "0.55", "2.19")
        )
    )

    val openAi = AiProvider(
        id = "openai",
        name = "OpenAI",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.openai.com/v1",
        models = listOf(
            AiModel("gpt-4o-mini", "GPT-4o mini", "0.15", "0.60"),
            AiModel("gpt-4o", "GPT-4o", "2.50", "10.00")
        )
    )

    val anthropic = AiProvider(
        id = "anthropic",
        name = "Anthropic",
        protocol = AiProtocol.ANTHROPIC,
        baseUrl = "https://api.anthropic.com",
        models = listOf(
            AiModel("claude-sonnet-4-5", "Claude Sonnet 4.5", "3.00", "15.00"),
            AiModel("claude-haiku-4-5", "Claude Haiku 4.5", "1.00", "5.00"),
            AiModel("claude-opus-4-1", "Claude Opus 4.1", "15.00", "75.00")
        )
    )

    val openRouter = AiProvider(
        id = "openrouter",
        name = "OpenRouter",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://openrouter.ai/api/v1",
        models = emptyList()
    )

    val groq = AiProvider(
        id = "groq",
        name = "Groq",
        protocol = AiProtocol.OPENAI,
        baseUrl = "https://api.groq.com/openai/v1",
        models = emptyList()
    )

    val ollama = AiProvider(
        id = "ollama",
        name = "Ollama (локально)",
        protocol = AiProtocol.OPENAI,
        baseUrl = "http://127.0.0.1:11434/v1",
        models = emptyList()
    )

    val all: List<AiProvider> = listOf(deepSeek, openAi, anthropic, openRouter, groq, ollama)

    /** Провайдер из старых настроек одного API. */
    fun legacy(baseUrl: String, apiKey: String, model: String, inputPrice: String, outputPrice: String): AiProvider {
        val name = when {
            baseUrl.contains("deepseek", ignoreCase = true) -> "DeepSeek"
            baseUrl.contains("openai", ignoreCase = true) -> "OpenAI"
            baseUrl.contains("anthropic", ignoreCase = true) -> "Anthropic"
            else -> "Мой провайдер"
        }
        val protocol = if (name == "Anthropic") AiProtocol.ANTHROPIC else AiProtocol.OPENAI
        return AiProvider(
            id = "legacy",
            name = name,
            protocol = protocol,
            baseUrl = baseUrl,
            apiKey = apiKey,
            models = listOf(AiModel(model, model, inputPrice, outputPrice))
        )
    }
}
