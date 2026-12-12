package com.example.hellocompose.update

/**
 * Правила докачки файлов по HTTP Range.
 *
 * Частичный файл хранится рядом с целевым с суффиксом `.part`. Если сервер
 * поддерживает Range, загрузка продолжается с места обрыва; если нет — файл
 * начинается заново.
 */
object DownloadResume {

    /**
     * С какого байта продолжать. 0 — качать заново (файла нет или он больше
     * ожидаемого размера, то есть битый).
     */
    fun startOffset(partLength: Long, expectedBytes: Long): Long = when {
        partLength <= 0 -> 0L
        expectedBytes > 0 && partLength > expectedBytes -> 0L
        else -> partLength
    }

    /** Файл уже скачан целиком. */
    fun isComplete(length: Long, expectedBytes: Long): Boolean =
        expectedBytes > 0 && length == expectedBytes

    /** Процент 0..100 с учётом уже скачанных байт. */
    fun percent(written: Long, expectedBytes: Long): Int =
        if (expectedBytes <= 0) 0 else ((written * 100) / expectedBytes).toInt().coerceIn(0, 100)
}
