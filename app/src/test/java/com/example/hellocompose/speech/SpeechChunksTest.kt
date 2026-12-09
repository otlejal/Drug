package com.example.hellocompose.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechChunksTest {

    @Test
    fun emptyTextGivesNoChunks() {
        assertEquals(emptyList<String>(), SpeechChunks.split("   "))
    }

    @Test
    fun splitsBySentences() {
        val chunks = SpeechChunks.split("Привет. Как дела? Хорошо!", maxChars = 12)
        assertEquals(listOf("Привет.", "Как дела?", "Хорошо!"), chunks)
    }

    @Test
    fun mergesShortSentencesUpToLimit() {
        val chunks = SpeechChunks.split("Да. Нет. Может быть.", maxChars = 30)
        assertEquals(listOf("Да. Нет. Может быть."), chunks)
    }

    @Test
    fun splitsLongSentenceWithoutLosingWords() {
        val text = "Это очень длинное предложение без точек, которое нужно " +
            "разрезать на несколько кусков, потому что оно не влезает в лимит целиком"
        val chunks = SpeechChunks.split(text, maxChars = 60)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 60 })
        assertEquals(text.filter { it.isLetter() }, chunks.joinToString("").filter { it.isLetter() })
    }

    @Test
    fun textWithoutPunctuationStaysOneChunk() {
        val chunks = SpeechChunks.split("просто короткая фраза", maxChars = 160)
        assertEquals(1, chunks.size)
    }

    @Test
    fun limitIsRespectedForEveryChunk() {
        val text = "Раз. Два. Три. Четыре. Пять. Шесть. Семь. Восемь."
        val chunks = SpeechChunks.split(text, maxChars = 40)
        assertTrue(chunks.all { it.length <= 40 })
    }
}
