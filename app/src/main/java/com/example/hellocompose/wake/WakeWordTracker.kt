package com.example.hellocompose.wake

/**
 * Collects Vosk results across utterance boundaries.
 *
 * Vosk closes an utterance after ~0.5–1 s of silence. If the wake phrase is said with a
 * pause, the recognizer returns "ух ты" and "ж" separately, and matching each result on
 * its own never sees the whole phrase. This tracker keeps recent segments for [windowMs]
 * and joins them before matching, so a pause inside the phrase does not break detection.
 *
 * Pure Kotlin: time is passed in explicitly, which keeps it unit-testable.
 */
class WakeWordTracker(
    private val wakeWord: String,
    private val windowMs: Long = DEFAULT_WINDOW_MS
) {

    private data class Segment(val text: String, val at: Long)

    private val segments = ArrayDeque<Segment>()
    private var partial = ""

    /** Feed an intermediate Vosk result. Returns true when the wake phrase is complete. */
    fun onPartial(text: String, now: Long): Boolean {
        partial = text
        return evaluate(now)
    }

    /**
     * Feed the final Vosk result for a closed utterance. Falls back to the last partial
     * when Vosk returns an empty final string.
     */
    fun onFinal(text: String, now: Long): Boolean {
        val finalText = text.ifBlank { partial }
        if (finalText.isNotBlank()) {
            segments.addLast(Segment(finalText, now))
        }
        partial = ""
        trim(now)
        return evaluate(now)
    }

    fun reset() {
        segments.clear()
        partial = ""
    }

    private fun evaluate(now: Long): Boolean {
        trim(now)
        val text = buildString {
            segments.forEach { append(it.text).append(' ') }
            append(partial)
        }.trim()
        return text.isNotEmpty() && WakeWordMatcher.contains(text, wakeWord)
    }

    private fun trim(now: Long) {
        while (segments.isNotEmpty() && now - segments.first().at > windowMs) {
            segments.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 3_000L
    }
}
