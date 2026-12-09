package com.example.hellocompose.speech

/**
 * Режет устный текст на куски для TTS.
 *
 * Системный TTS начинает звучать быстрее, если отдавать ему не всю реплику
 * сразу, а предложения по очереди: первое уже звучит, пока синтезируется
 * остальное. Куски не длиннее [DEFAULT_MAX_CHARS], чтобы длинное предложение
 * тоже не задерживало старт.
 */
object SpeechChunks {

    const val DEFAULT_MAX_CHARS = 160

    private val SENTENCE_END = Regex("(?<=[.!?…])\\s+")
    private val SOFT_BREAK = Regex("[,\\s]+")

    fun split(text: String, maxChars: Int = DEFAULT_MAX_CHARS): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val limit = maxChars.coerceAtLeast(10)

        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        fun flush() {
            val value = current.toString().trim()
            if (value.isNotEmpty()) chunks += value
            current.clear()
        }

        for (sentence in clean.split(SENTENCE_END)) {
            val part = sentence.trim()
            if (part.isEmpty()) continue
            if (current.isNotEmpty() && current.length + 1 + part.length > limit) flush()

            if (part.length > limit) {
                flush()
                chunks += hardSplit(part, limit)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(part)
            }
        }
        flush()
        return chunks
    }

    /** Делит слишком длинное предложение по запятым/пробелам, не разрывая слова без нужды. */
    private fun hardSplit(text: String, limit: Int): List<String> {
        val result = mutableListOf<String>()
        var rest = text.trim()
        while (rest.length > limit) {
            val window = rest.substring(0, limit)
            val cut = window.lastIndexOfAny(charArrayOf(',', ';', ':', ' '))
                .takeIf { it > limit / 3 } ?: limit
            result += rest.substring(0, cut).trim().trimEnd(',', ';', ':')
            rest = rest.substring(cut).trimStart().trimStart(',', ';', ':').trim()
        }
        if (rest.isNotEmpty()) result += rest
        return result
    }
}
