package com.example.hellocompose.wake

/**
 * Pure Kotlin wake-word matching. Kept free of Android APIs so it is unit-testable.
 *
 * Vosk often mishears "джарвис" as "дарвис", "джарвиз", "жарвис" etc., so a token is
 * accepted when it is equal after normalisation or within a small edit distance.
 */
object WakeWordMatcher {

    private val NON_WORD = Regex("[^а-яa-z0-9\\s]")
    private val SPACES = Regex("\\s+")

    private val LATIN_ALIASES = mapOf(
        "jarvis" to "джарвис",
        "javis" to "джарвис",
        "jervis" to "джарвис"
    )

    fun normalize(value: String): String {
        var s = value.lowercase().replace('ё', 'е')
        for ((latin, cyrillic) in LATIN_ALIASES) {
            s = s.replace(latin, cyrillic)
        }
        return s.replace(NON_WORD, " ").replace(SPACES, " ").trim()
    }

    fun contains(transcript: String, wakeWord: String): Boolean {
        val text = normalize(transcript)
        val word = normalize(wakeWord)
        if (text.isEmpty() || word.isEmpty()) return false
        if (text.contains(word)) return true

        val maxDistance = if (word.length >= 6) 1 else 0
        if (maxDistance == 0) return false
        return text.split(' ').any { token ->
            token.isNotEmpty() && levenshtein(token, word) <= maxDistance
        }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in a.indices) {
            cur[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                cur[j + 1] = minOf(
                    cur[j] + 1,
                    prev[j + 1] + 1,
                    prev[j] + cost
                )
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }
}
