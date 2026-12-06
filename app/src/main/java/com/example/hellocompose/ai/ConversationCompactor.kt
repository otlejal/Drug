package com.example.hellocompose.ai

import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.data.JarvisSettings
import timber.log.Timber

/**
 * Сжимает старую часть длинной ветки в сводку.
 *
 * UI показывает все сообщения, но в модель уходят: сводка + последние 20 реплик.
 * Запускается после ответа агента, в фоне; ошибки не ломают диалог.
 */
object ConversationCompactor {

    private const val TRIGGER_MESSAGES = 30
    private const val KEEP_RECENT = 20
    private const val MIN_BATCH = 8

    suspend fun maybeCompact(
        client: AiClient,
        settings: JarvisSettings,
        branchId: String
    ): Boolean {
        val branch = ChatRepository.branch(branchId) ?: return false
        if (branch.messages.size <= TRIGGER_MESSAGES) return false

        val cutoff = branch.messages.size - KEEP_RECENT
        if (cutoff <= 0) return false

        val batch = branch.messages
            .take(cutoff)
            .filter { it.ts > branch.summaryUpToTs }
        if (batch.size < MIN_BATCH) return false

        val summary = client.summarize(
            settings = settings,
            previousSummary = branch.summary,
            messages = batch.map { it.role to it.text }
        )
        if (summary.isBlank()) return false

        ChatRepository.setSummary(
            branchId = branchId,
            summary = summary,
            upToTs = branch.messages[cutoff - 1].ts
        )
        Timber.i("Compacted branch %s: %d messages -> %d chars", branchId, batch.size, summary.length)
        return true
    }
}
