package com.example.hellocompose.memory

import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.data.JarvisSettings
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

/**
 * Автоматическое запоминание фактов: после ответа агента отдельным коротким
 * запросом выделяет устойчивые факты о пользователе и кладёт их в память.
 *
 * Отключается в настройках («Память» → «Запоминать автоматически»), потому что
 * расходует токены. Секреты и разовые поручения не сохраняются.
 */
object FactAutoCapture {

    private const val MAX_FACTS_PER_RUN = 3
    private const val MIN_ANSWER_CHARS = 12
    private const val MAX_FACT_CHARS = 160
    private const val MAX_CONTEXT_CHARS = 1_500

    /** Похоже на ключ, пароль или другой секрет — такое не запоминаем. */
    private val SECRET = Regex(
        "(?i)(sk-[a-z0-9_-]{8,}|api[_-]?key\\s*[:=]|" +
            "пароль\\s*[:=]|passw(or)?d\\s*[:=]|-----BEGIN [A-Z ]+-----)"
    )

    private val SYSTEM_PROMPT =
        "Ты выделяешь долговременные факты о пользователе из одной реплики диалога. " +
            "Факт — устойчивая информация: имя, город, работа, семья, привычки, " +
            "предпочтения, планы, важные даты, ограничения. " +
            "Не сохраняй разовые поручения, вопросы, результаты инструментов, " +
            "содержимое файлов, пароли, ключи и другие секреты. " +
            "Каждый факт — короткая фраза по-русски в третьем лице, до 120 символов, " +
            "например «живёт в Москве», «не любит звонки до 10:00». " +
            "Если нового устойчивого факта нет — верни пустой массив. " +
            "Ответ — только JSON-массив строк, без пояснений."

    /**
     * Пытается запомнить факты из пары «вопрос — ответ».
     * Возвращает только реально добавленные факты; никогда не бросает исключение.
     */
    suspend fun capture(
        client: AiClient,
        settings: JarvisSettings,
        question: String,
        answer: String
    ): List<MemoryFact> {
        if (!settings.memoryAutoCapture) return emptyList()
        if (settings.resolvedApiKey.isBlank()) return emptyList()
        val user = question.trim()
        val reply = answer.trim()
        if (user.isBlank() || reply.length < MIN_ANSWER_CHARS) return emptyList()

        return runCatching {
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                put(JSONObject().put("role", "user").put("content", buildUserPrompt(user, reply)))
            }
            val response = client.chat(settings, messages, maxTokens = 300)
            val raw = client.firstMessage(response).optString("content")
            save(parseFacts(raw))
        }.onFailure {
            Timber.w(it, "Fact auto-capture failed")
        }.getOrDefault(emptyList())
    }

    private fun buildUserPrompt(question: String, answer: String): String = buildString {
        val known = MemoryRepository.facts.value.take(40)
        append("Уже известно:\n")
        if (known.isEmpty()) append("(пусто)")
        else known.forEach { append("- ").append(it.text).append('\n') }
        append("\nРеплика пользователя:\n")
        append(question.take(MAX_CONTEXT_CHARS))
        append("\n\nОтвет ассистента:\n")
        append(answer.take(MAX_CONTEXT_CHARS))
        append("\n\nВерни JSON-массив новых фактов (не больше ")
        append(MAX_FACTS_PER_RUN)
        append("), которых ещё нет в списке известного.")
    }

    /** Сохраняет факты, отбрасывая повторы и мусор. Видим для тестов. */
    internal fun save(candidates: List<String>): List<MemoryFact> {
        val added = mutableListOf<MemoryFact>()
        val seen = MemoryRepository.facts.value.map { normalize(it.text) }.toMutableSet()
        for (candidate in candidates) {
            val clean = cleanFact(candidate) ?: continue
            val key = normalize(clean)
            if (key.isEmpty() || key in seen) continue
            seen += key
            MemoryRepository.add(clean)?.let { added += it }
        }
        return added
    }

    /**
     * Разбирает ответ модели: JSON-массив строк, возможно в ```json-блоке.
     * Понимает и построчный список, если модель не послушалась.
     */
    internal fun parseFacts(raw: String): List<String> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val start = text.indexOf('[')
        val end = text.lastIndexOf(']')
        if (start >= 0 && end > start) {
            val parsed = runCatching {
                val array = JSONArray(text.substring(start, end + 1))
                buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optString(i).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return text.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotEmpty() && it != "[]" }
    }

    /** Чистит строку факта; null — если это не факт или секрет. */
    internal fun cleanFact(raw: String): String? {
        val text = raw.trim()
            .removePrefix("-")
            .trim()
            .removeSurrounding("\"")
            .removeSurrounding("«", "»")
            .removeSurrounding("“", "”")
            .trim()
            .replace(Regex("\\s+"), " ")
        if (text.length < 3 || text.length > MAX_FACT_CHARS) return null
        if (SECRET.containsMatchIn(text)) return null
        // Вопросительные и служебные реплики — не факты.
        val lower = text.lowercase()
        if (lower in setOf("фактов нет", "нет фактов", "нет", "ничего")) return null
        if (text.endsWith("?")) return null
        return text
    }

    /** Нормализация для сравнения: регистр, ё, пунктуация. */
    internal fun normalize(text: String): String =
        text.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}]+"), "")
}
