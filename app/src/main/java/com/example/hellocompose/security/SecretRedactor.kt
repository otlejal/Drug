package com.example.hellocompose.security

/**
 * Редакция секретов в том, что сохраняется и показывается пользователю:
 * трасса инструментов, ответы, журнал запусков. Модель при этом получает
 * исходный результат инструмента — иначе она не сможет работать с ним.
 *
 * Это эвристика, а не гарантия: она ловит типовые ключи и присваивания,
 * но не заменяет осторожность.
 */
object SecretRedactor {

    private val PRIVATE_KEY = Regex(
        "-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z0-9 ]*PRIVATE KEY-----"
    )
    private val SK_TOKEN = Regex("\\bsk-[A-Za-z0-9_-]{10,}\\b")
    private val AWS_KEY = Regex("\\bAKIA[0-9A-Z]{16}\\b")
    private val JWT = Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b")
    private val BEARER = Regex("(?i)\\b(bearer)\\s+[A-Za-z0-9._~+/=-]{8,}")
    private val ASSIGNMENT = Regex(
        "(?i)\\b(password|passwd|pwd|secret|token|api[_-]?key|access[_-]?key)\\b" +
            "(\\s*[:=]\\s*)([^\\s,;\"'<>]+)"
    )

    fun redact(text: String): String {
        if (text.isEmpty()) return text
        var result = text
        result = PRIVATE_KEY.replace(result, "[private key скрыт]")
        result = SK_TOKEN.replace(result, "sk-***")
        result = AWS_KEY.replace(result, "AKIA***")
        result = JWT.replace(result, "eyJ***")
        result = BEARER.replace(result) { match -> "${match.groupValues[1]} ***" }
        result = ASSIGNMENT.replace(result) { match ->
            match.groupValues[1] + match.groupValues[2] + "***"
        }
        return result
    }
}
