package com.example.hellocompose.ai

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Выполнение нескольких вызовов инструментов из одного ответа модели.
 *
 * Независимые вызовы запускаются параллельно, но только если это безопасно:
 * без подтверждения пользователя, без записи состояния и без MCP (у сервера
 * может быть одна сессия). Порядок результатов всегда совпадает с порядком
 * вызовов, чтобы ответы `tool_call_id` шли к модели в том же виде.
 */
internal object ToolBatch {

    suspend fun <T, R> run(
        items: List<T>,
        parallel: Boolean,
        block: suspend (T) -> R
    ): List<R> {
        if (!parallel || items.size < 2) return items.map { block(it) }
        return coroutineScope {
            items.map { item -> async { block(item) } }.awaitAll()
        }
    }
}
