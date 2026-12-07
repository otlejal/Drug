package com.example.hellocompose.skills

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Разбор дат и времени из аргументов инструментов.
 *
 * Поддерживает epoch ms, ISO 8601 с часовым поясом, локальные форматы
 * `yyyy-MM-dd HH:mm` / `dd.MM.yyyy HH:mm` и время `HH:mm` (сегодня или завтра).
 * Для задач есть отдельный [parseDue]: дата без времени означает конец дня.
 */
object DateTimeParsing {

    private val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd HH:mm",
        "dd.MM.yyyy HH:mm",
        "d MMM yyyy HH:mm"
    )

    private val dateOnlyPatterns = listOf("yyyy-MM-dd", "dd.MM.yyyy", "d MMM yyyy")

    fun parse(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { return it }
        if (trimmed.endsWith("Z")) {
            parseStrict(
                trimmed,
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                TimeZone.getTimeZone("UTC")
            )?.let { return it }
        }
        for (pattern in patterns) {
            parseStrict(trimmed, pattern, TimeZone.getDefault())?.let { return it }
        }
        // "18:30" — сегодня или завтра.
        val timeOnly = parseStrict(trimmed, "HH:mm", TimeZone.getDefault()) ?: return null
        val timeCal = Calendar.getInstance().apply { timeInMillis = timeOnly }
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, timeCal.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, timeCal.get(Calendar.MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /** Для срока задачи: дата без времени = конец этого дня. */
    fun parseDue(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        for (pattern in dateOnlyPatterns) {
            parseStrict(trimmed, pattern, TimeZone.getDefault())?.let {
                return endOfDay(it)
            }
        }
        return parse(trimmed)
    }

    fun endOfDay(anyTime: Long): Long = Calendar.getInstance().apply {
        timeInMillis = anyTime
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    private fun parseStrict(raw: String, pattern: String, timeZone: TimeZone): Long? {
        val format = SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            this.timeZone = timeZone
        }
        val position = ParsePosition(0)
        val date = format.parse(raw, position) ?: return null
        return if (position.index == raw.length) date.time else null
    }
}
