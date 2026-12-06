package com.example.hellocompose.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {

    @Test
    fun stripsMarkdownFormatting() {
        val text = SpeechText.fromMarkdown(
            "# Заголовок\n\n" +
                "Это **важно** и `код`.\n" +
                "- пункт один\n" +
                "- пункт два"
        )
        assertTrue(text.contains("Заголовок"))
        assertTrue(text.contains("Это важно и код."))
        assertFalse(text.contains("**"))
        assertFalse(text.contains("`"))
        assertFalse(text.contains("#"))
    }

    @Test
    fun dropsCodeBlocksAndKeepsSentence() {
        val text = SpeechText.fromMarkdown(
            "Сейчас покажу пример.\n\n```kotlin\nfun main() {}\n```\n\nГотово."
        )
        assertTrue(text.contains("Сейчас покажу пример."))
        assertTrue(text.contains("Готово."))
        assertFalse(text.contains("fun main"))
        assertFalse(text.contains("```"))
    }

    @Test
    fun flattensTablesAndLinks() {
        val text = SpeechText.fromMarkdown(
            "| Город | Время |\n|---|---|\n| Москва | 12:00 |\n\n" +
                "Подробнее: [сайт](https://example.com)."
        )
        assertTrue(text.contains("Москва"))
        assertTrue(text.contains("12:00"))
        assertTrue(text.contains("Подробнее: сайт."))
        assertFalse(text.contains("https://"))
        assertFalse(text.contains("---"))
    }

    @Test
    fun truncatesAtSentenceBoundary() {
        val long = "Первое предложение. " + "Очень длинное продолжение ".repeat(100)
        val short = SpeechText.shorten(long, 60)
        assertTrue(short.length <= 61)
        assertTrue(short.endsWith("…"))
        assertFalse(short.contains("Очень длинное продолжение Очень"))
    }

    @Test
    fun emptyCodeOnlyAnswerStillSpeaks() {
        val text = SpeechText.fromMarkdown("```\nval x = 1\n```")
        assertTrue(text.isNotBlank())
    }
}
