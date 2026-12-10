package com.example.hellocompose.chat

import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.data.JarvisSettings
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

/**
 * Короткая тема диалога по первому обмену сообщениями.
 *
 * Сейчас ветка называется первым запросом целиком (до 60 символов), из-за чего
 * в списке видно длинную фразу. После первого ответа делаем один маленький
 * запрос к модели и переименовываем ветку в 2–5 слов. Если модель недоступна,
 * остаётся старое название — ошибка не влияет на ответ.
 */
object BranchTitler {

    const val MAX_TITLE = 48
    const val MAX_WORDS = 6
    private const val MAX_INPUT = 800

    /** Переименовывает ветку, только если это первый обмен. Ошибки глотает. */
    suspend fun maybeRename(
        ai: AiClient,
        settings: JarvisSettings,
        branchId: String,
        question: String,
        answer: String
    ) {
        val branch = ChatRepository.branch(branchId) ?: return
        if (branch.messages.count { it.role == "user" } != 1) return
        val title = runCatching { generate(ai, settings, question, answer) }
            .onFailure { Timber.w(it, "Branch title generation failed") }
            .getOrNull()
            ?: return
        if (title.isNotBlank()) ChatRepository.renameBranch(branchId, title)
    }

    internal suspend fun generate(
        ai: AiClient,
        settings: JarvisSettings,
        question: String,
        answer: String
    ): String? {
        val system = "Ты придумываешь короткие темы диалогов. Верни только тему: " +
            "2–5 слов по-русски, без кавычек, точки и слова «тема». Отражай суть запроса."
        val user = "Запрос: ${question.take(MAX_INPUT)}\n\n" +
            "Начало ответа: ${answer.take(MAX_INPUT)}"
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", system))
            put(JSONObject().put("role", "user").put("content", user))
        }
        val response = ai.chat(settings, messages, maxTokens = 30)
        return clean(ai.firstMessage(response).optString("content"))
    }

    /** Чистит ответ модели: кавычки, «Тема:», лишние слова и длину. */
    fun clean(raw: String): String {
        var title = raw.lineSequence().firstOrNull().orEmpty().trim()
        title = title.replace(
            Regex("^(тема|тема диалога|название)\\s*[:—\\-]\\s*", RegexOption.IGNORE_CASE),
            ""
        )
        title = title.trim('"', '«', '»', '\'', '.', ',', ':', ';', '!', '?', ' ')
        title = title.split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(MAX_WORDS)
            .joinToString(" ")
        return title.take(MAX_TITLE).trim()
    }
}
