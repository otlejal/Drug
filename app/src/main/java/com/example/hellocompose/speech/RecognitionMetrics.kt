package com.example.hellocompose.speech

import com.example.hellocompose.wake.WakeWordMatcher

/**
 * Метрики качества распознавания.
 *
 * WER (word error rate) показывает общее качество, но для голосового
 * ассистента важнее, дошли ли ключевые сущности: имена, адреса, числа,
 * названия. Поэтому [RecognitionScore] хранит и WER, и полноту по ключевым
 * словам.
 *
 * Чистый Kotlin: используется и в JVM-тестах, и в instrumented-прогоне Vosk.
 */
object RecognitionMetrics {

    data class Score(
        val wer: Double,
        val keywordRecall: Double,
        val missingKeywords: List<String>
    ) {
        val keywordHit: Boolean get() = missingKeywords.isEmpty()
    }

    /** Нормализованные слова: регистр, «ё», пунктуация не влияют. */
    fun words(text: String): List<String> = WakeWordMatcher.tokens(text)

    fun wer(reference: String, hypothesis: String): Double {
        val ref = words(reference)
        val hyp = words(hypothesis)
        if (ref.isEmpty()) return if (hyp.isEmpty()) 0.0 else 1.0
        return editDistance(ref, hyp).toDouble() / ref.size
    }

    /** Доля найденных ключевых фраз (0…1). Фразы ищутся по границам слов. */
    fun keywordRecall(hypothesis: String, keywords: List<String>): Double {
        if (keywords.isEmpty()) return 1.0
        val text = words(hypothesis)
        val hits = keywords.count { keyword ->
            val tokens = words(keyword)
            tokens.isNotEmpty() && WakeWordMatcher.matchesSequence(text, tokens, maxGap = 0)
        }
        return hits.toDouble() / keywords.size
    }

    fun score(reference: String, hypothesis: String, keywords: List<String>): Score {
        val missing = keywords.filter { keyword ->
            val tokens = words(keyword)
            tokens.isEmpty() || !WakeWordMatcher.matchesSequence(words(hypothesis), tokens, maxGap = 0)
        }
        return Score(
            wer = wer(reference, hypothesis),
            keywordRecall = keywordRecall(hypothesis, keywords),
            missingKeywords = missing
        )
    }

    /** Расстояние Левенштейна по списку слов (вставки, удаления, замены). */
    fun editDistance(a: List<String>, b: List<String>): Int {
        if (a.isEmpty()) return b.size
        if (b.isEmpty()) return a.size
        var prev = IntArray(b.size + 1) { it }
        var cur = IntArray(b.size + 1)
        for (i in a.indices) {
            cur[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                cur[j + 1] = minOf(cur[j] + 1, prev[j + 1] + 1, prev[j] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.size]
    }
}
