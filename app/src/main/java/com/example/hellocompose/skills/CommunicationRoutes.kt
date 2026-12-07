package com.example.hellocompose.skills

/** Чистые помощники для звонков и SMS (тестируются на JVM). */
object CommunicationRoutes {

    fun looksLikePhoneNumber(raw: String): Boolean {
        val value = raw.trim()
        if (value.isEmpty()) return false
        val allowed = value.all { it.isDigit() || it in "+-() " }
        return allowed && value.count { it.isDigit() } >= 3
    }

    fun normalizeNumber(raw: String): String {
        val trimmed = raw.trim()
        val plus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        return if (plus) "+$digits" else digits
    }

    fun telUri(number: String): String = "tel:${normalizeNumber(number)}"

    fun smsUri(number: String): String = "smsto:${normalizeNumber(number)}"

    /** Совпадает ли сохранённый номер с запросом, даже если он записан с кодом страны. */
    fun numberMatches(query: String, stored: String): Boolean {
        val digits = query.filter { it.isDigit() }
        if (digits.length < 3) return false
        return normalizeNumber(stored).filter { it.isDigit() }.contains(digits)
    }
}
