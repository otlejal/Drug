package com.example.hellocompose.speech

import com.example.hellocompose.wake.WakeWordMatcher

/**
 * Перебивание озвучки голосом.
 *
 * Ответ читает TTS, а микрофон в это время продолжает слушать. Остановить ответ
 * можно двумя способами:
 *  - стоп-слово («стоп», «тихо», «замолчи», «хватит» — список настраивается);
 *  - любая достаточно громкая речь в течение [LoudnessGate] времени.
 *
 * Vosk получает грамматику со стоп-словами и `[unk]`, поэтому посторонняя речь
 * уходит в `[unk]`, а не «притягивается» к ближайшему стоп-слову.
 *
 * Чистый Kotlin без Android API — покрывается JVM-тестами.
 */
object BargeInPhrases {

    /** Значения по умолчанию; пользователь может изменить их в настройках. */
    val DEFAULT = listOf("стоп", "тихо", "замолчи", "хватит")

    /**
     * Разбирает строку из настроек («стоп, тихо, замолчи») в список фраз.
     * Пустой результат заменяется значениями по умолчанию.
     */
    fun parse(value: String, fallback: List<String> = DEFAULT): List<String> {
        val parsed = value
            .split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return parsed.ifEmpty { fallback }
    }

    /** Грамматика Vosk: стоп-фразы плюс `[unk]`, чтобы не распознавать всё подряд. */
    fun grammar(phrases: List<String> = DEFAULT): String {
        val values = phrases
            .map { WakeWordMatcher.normalize(it) }
            .filter { it.isNotEmpty() }
        val quoted = values.map { "\"$it\"" } + "\"[unk]\""
        return quoted.joinToString(prefix = "[", postfix = "]")
    }

    /** true, если в распознанном тексте есть хотя бы одна стоп-фраза. */
    fun matches(transcript: String, phrases: List<String> = DEFAULT): Boolean {
        val text = WakeWordMatcher.tokens(transcript)
        if (text.isEmpty()) return false
        return phrases.any { phrase ->
            val tokens = WakeWordMatcher.tokens(phrase)
            tokens.isNotEmpty() && WakeWordMatcher.matchesSequence(text, tokens, maxGap = 1)
        }
    }
}

/**
 * Копит длительность громкой речи. Перебивание срабатывает, когда речь держится
 * дольше [requiredMs] — это отсекает случайные щелчки и хвост эха.
 */
class LoudnessGate(
    private val requiredMs: Long = 300L,
    private val chunkMs: Long = 100L
) {
    private var voicedMs = 0L

    fun feed(level: Double, threshold: Double): Boolean {
        voicedMs = if (level > threshold) voicedMs + chunkMs else 0L
        return voicedMs >= requiredMs
    }

    fun reset() {
        voicedMs = 0L
    }
}
