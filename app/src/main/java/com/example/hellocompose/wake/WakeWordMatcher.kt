package com.example.hellocompose.wake

/**
 * Pure Kotlin wake-word matching. Kept free of Android APIs so it is unit-testable.
 *
 * Vosk often mishears "джарвис" as "дарвис", "джарвиз", "жарвис" etc., so a token is
 * accepted when it is equal after normalisation or within a small edit distance.
 *
 * Multi-word phrases are matched as a token sequence: a pause between words may split
 * them into separate Vosk results, so one skipped token is allowed between phrase words.
 */
object WakeWordMatcher {

    private val NON_WORD = Regex("[^а-яa-z0-9\\s]")
    private val SPACES = Regex("\\s+")

    private const val MAX_GAP = 1
    private const val FUZZY_MIN_LENGTH = 6
    private const val COMPACT_MIN_LENGTH = 4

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

    fun tokens(value: String): List<String> =
        normalize(value).split(' ').filter { it.isNotEmpty() }

    fun compact(value: String): String = normalize(value).replace(" ", "")

    /** A phrase token may differ by one letter only for long words; short words must match exactly. */
    fun tokenMatches(token: String, word: String): Boolean {
        if (token == word) return true
        if (word.length < FUZZY_MIN_LENGTH) return false
        return levenshtein(token, word) <= 1
    }

    fun contains(transcript: String, wakeWord: String): Boolean {
        val text = tokens(transcript)
        val word = tokens(wakeWord)
        if (text.isEmpty() || word.isEmpty()) return false

        // Contiguous phrase, e.g. "ух ты ж".
        if (matchesSequence(text, word, 0)) return true

        // Vosk may merge short words into one token: "ухтыж".
        val compactWord = word.joinToString("")
        if (compactWord.length >= COMPACT_MIN_LENGTH &&
            text.any { compact(it) == compactWord }
        ) {
            return true
        }

        // Words split by a short pause: "ух ты" ... "ж".
        return matchesSequence(text, word, MAX_GAP)
    }

    /**
     * Looks for [phrase] tokens in [text] in order. Up to [maxGap] unrelated tokens are
     * allowed between phrase words, which absorbs Vosk splitting the phrase into segments.
     */
    fun matchesSequence(
        text: List<String>,
        phrase: List<String>,
        maxGap: Int = MAX_GAP
    ): Boolean {
        if (text.isEmpty() || phrase.isEmpty()) return false
        for (start in text.indices) {
            if (!tokenMatches(text[start], phrase[0])) continue
            var index = start + 1
            var matched = true
            for (p in 1 until phrase.size) {
                var found = -1
                var skipped = 0
                var i = index
                while (i < text.size) {
                    if (tokenMatches(text[i], phrase[p])) {
                        found = i
                        break
                    }
                    if (skipped >= maxGap) break
                    skipped++
                    i++
                }
                if (found < 0) {
                    matched = false
                    break
                }
                index = found + 1
            }
            if (matched) return true
        }
        return false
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
