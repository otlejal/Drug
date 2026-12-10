package com.example.hellocompose.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechDictionaryTest {

    @Test
    fun parsesEqualsAndArrowForms() {
        val rules = SpeechDictionary.parse(
            "яндекс = Яндекс\nалиса => Алиса\nалису -> Алису\nсбер → Сбер"
        )
        assertEquals(4, rules.size)
        assertTrue(rules.any { it.first == "яндекс" && it.second == "Яндекс" })
        assertTrue(rules.any { it.first == "алиса" && it.second == "Алиса" })
        assertTrue(rules.any { it.first == "сбер" && it.second == "Сбер" })
    }

    @Test
    fun ignoresBlankLinesAndComments() {
        val rules = SpeechDictionary.parse("\n  \n# пример\nхлеб = Хлеб\n")
        assertEquals(listOf("хлеб" to "Хлеб"), rules)
    }

    @Test
    fun replacesCaseInsensitiveWholeWords() {
        val rule = "яндекс = Яндекс"
        assertEquals("Открой Яндекс", SpeechDictionary.apply(rule, "Открой яндекс"))
        assertEquals("Яндекс и Яндекс", SpeechDictionary.apply(rule, "ЯНДЕКС и ЯНДЕКС"))
        assertEquals("талиса", SpeechDictionary.apply("алиса = Алиса", "талиса"))
    }

    @Test
    fun replacesMultiWordPhrasesWithAnySpacing() {
        val rule = "алиса мини = Алиса Мини"
        assertEquals("включи Алиса Мини", SpeechDictionary.apply(rule, "включи алиса   мини"))
    }

    @Test
    fun longerRuleWins() {
        val rules = "алиса = Алиса\nалиса мини = Алиса Мини"
        assertEquals("Алиса Мини", SpeechDictionary.apply(rules, "алиса мини"))
    }

    @Test
    fun emptyDictionaryLeavesTextUntouched() {
        assertEquals("привет мир", SpeechDictionary.apply("", "привет мир"))
        assertEquals("", SpeechDictionary.apply("а = б", ""))
    }
}
