package com.example.hellocompose.ai

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Bridge for "Ask" tool mode: the agent suspends, the chat UI shows a dialog,
 * the user's decision resolves the deferred.
 */
object ToolApproval {

    data class Request(val id: String, val tool: String, val arguments: String)

    private val pending = MutableStateFlow<Request?>(null)
    val current: StateFlow<Request?> = pending.asStateFlow()

    private val deferred = mutableMapOf<String, CompletableDeferred<Boolean>>()

    suspend fun ask(tool: String, arguments: String, timeoutMs: Long = 60_000): Boolean {
        val id = UUID.randomUUID().toString()
        val waiter = CompletableDeferred<Boolean>()
        synchronized(deferred) { deferred[id] = waiter }
        pending.value = Request(id, tool, arguments.take(400))
        val result = withTimeoutOrNull(timeoutMs) { waiter.await() } ?: false
        if (pending.value?.id == id) pending.value = null
        synchronized(deferred) { deferred.remove(id) }
        return result
    }

    fun resolve(id: String, allow: Boolean) {
        synchronized(deferred) { deferred[id] }?.complete(allow)
        if (pending.value?.id == id) pending.value = null
    }
}
