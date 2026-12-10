package com.example.hellocompose.speech

/**
 * Пользовательский словарь замен для распознанной речи.
 *
 * Vosk часто путает имена, названия и термины. Пользователь задаёт пары
 * «слышит = писать» по строке, и словарь аккуратно заменяет их до отправки
 * текста в агента. Замена идёт по границам слов, поэтому «алиса» не заменится
 * внутри «талиса».
 *
 * Строки формата:
 * ```
 * яндекс = Яндекс
 * алиса -> Алиса
 * # строки с решётки игнорируются
 * ```
 */
object SpeechDictionary {

    private val SEPARATORS = listOf("=>", "->", "→", "=")
    private val WORD_BOUNDARY_BEFORE = "(?<![\\p{L}\\p{N}])"
    private val WORD_BOUNDARY_AFTER = "(?![\\p{L}\\p{N}])"

    /** Разбирает настройку в пары «что слышим» → «что писать», длинные правила первыми. */
    fun parse(raw: String): List<Pair<String, String>> =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val separator = SEPARATORS.firstOrNull { line.contains(it) } ?: return@mapNotNull null
                val index = line.indexOf(separator)
                if (index <= 0) return@mapNotNull null
                val from = line.substring(0, index).trim()
                val to = line.substring(index + separator.length).trim()
                if (from.isEmpty()) null else Pair(from, to)
            }
            .sortedByDescending { it.first.length }
            .toList()

    /** Применяет словарь к тексту. Пустой словарь возвращает текст без изменений. */
    fun apply(raw: String, text: String): String {
        if (raw.isBlank() || text.isBlank()) return text
        var result = text
        for ((from, to) in parse(raw)) {
            result = pattern(from).replace(result) { to }
        }
        return result
    }

    /** Правило как регулярное выражение по границам слов, без учёта регистра. */
    internal fun pattern(from: String): Regex {
        val tokens = from.split(Regex("\\s+")).filter { it.isNotEmpty() }
            .map { Regex.escape(it) }
        val body = tokens.joinToString("\\s+")
        return Regex("(?iu)$WORD_BOUNDARY_BEFORE$body$WORD_BOUNDARY_AFTER")
    }
}
