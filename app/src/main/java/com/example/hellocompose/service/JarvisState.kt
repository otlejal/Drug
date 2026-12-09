package com.example.hellocompose.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class JarvisPhase {
    STOPPED,
    LOADING,
    LISTENING_WAKE,
    CAPTURING,
    THINKING,
    SPEAKING,
    ERROR
}

data class JarvisStatus(
    val running: Boolean = false,
    val phase: JarvisPhase = JarvisPhase.STOPPED,
    val partial: String = "",
    val lastQuery: String = "",
    val lastAnswer: String = "",
    val lastPromptTokens: Int = 0,
    val lastCompletionTokens: Int = 0,
    val lastGenerationMs: Long = 0L,
    val error: String? = null
)

/**
 * Single source of truth for the UI. Written by the service, read by the activity.
 */
object JarvisState {

    private val _status = MutableStateFlow(JarvisStatus())
    val status: StateFlow<JarvisStatus> = _status.asStateFlow()

    fun update(block: (JarvisStatus) -> JarvisStatus) {
        _status.update(block)
    }

    fun reset() {
        _status.value = JarvisStatus()
    }
}
