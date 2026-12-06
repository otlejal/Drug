package com.example.hellocompose.speech

/**
 * Запасная устная версия ответа: превращает Markdown в обычный текст,
 * который не стыдно прочитать вслух.
 *
 * Используется, только если модель не вызвала инструмент `speak`
 * (например, старый ответ или сбой) и включена озвучка.
 */
object SpeechText {

    /** Сколько символов максимум читаем вслух. */
    const val MAX_CHARS = 900

    private val fencedCode = Regex("```[\\s\\S]*?```")
    private val image = Regex("!\\[([^]]*)]\\([^)]*\\)")
    private val link = Regex("\\[([^]]+)]\\([^)]*\\)")
    private val heading = Regex("^\\s{0,3}#{1,6}\\s*", RegexOption.MULTILINE)
    private val quote = Regex("^\\s{0,3}>\\s?", RegexOption.MULTILINE)
    private val bullet = Regex("^\\s*[-*+]\\s+", RegexOption.MULTILINE)
    private val numbered = Regex("^\\s*\\d+[.)]\\s+", RegexOption.MULTILINE)
    private val tableSeparator = Regex("^\\s*\\|?[\\s:|-]+\\|\\s*$", RegexOption.MULTILINE)
    private val htmlTag = Regex("<[^>]+>")
    private val emphasis = Regex("(\\*\\*|__|\\*|_|~~|`)")
    private val spaces = Regex("[ \\t]+")
    private val blankLines = Regex("\\n{3,}")

    fun fromMarkdown(markdown: String): String {
        val text = markdown
            .replace("\r\n", "\n")
            .replace(fencedCode, " ")
            .replace(image) { match -> match.groupValues[1] }
            .replace(link) { match -> match.groupValues[1] }
            .replace(tableSeparator, "")
            .replace("|", ", ")
            .replace(heading, "")
            .replace(quote, "")
            .replace(bullet, "")
            .replace(numbered, "")
            .replace(htmlTag, " ")
            .replace(emphasis, "")
            .replace(spaces, " ")
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(blankLines, "\n\n")
            .trim()
        if (text.isEmpty()) return "Ответ содержит код или таблицу — он в сообщении."
        return shorten(text, MAX_CHARS)
    }

    /** Обрезает по границе предложения, чтобы TTS не рвал слово. */
    fun shorten(text: String, max: Int): String {
        if (text.length <= max) return text
        val slice = text.take(max)
        val end = slice.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'))
        val cut = if (end > max / 4) slice.substring(0, end + 1) else slice
        return cut.trimEnd() + "…"
    }
}
