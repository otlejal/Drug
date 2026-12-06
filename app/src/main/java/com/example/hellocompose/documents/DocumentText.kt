package com.example.hellocompose.documents

import java.nio.charset.Charset

/** Декодирование TXT и подготовка текста документа. */
object DocumentText {

    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        val broken = utf8.count { it == '\uFFFD' }
        return if (broken > 0 && broken > utf8.length / 50) {
            runCatching { String(bytes, Charset.forName("windows-1251")) }
                .getOrDefault(utf8)
        } else {
            utf8
        }
    }

    fun clean(text: String, maxChars: Int = 200_000): String =
        text.replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("\n{4,}"), "\n\n\n")
            .trim()
            .take(maxChars)
}
