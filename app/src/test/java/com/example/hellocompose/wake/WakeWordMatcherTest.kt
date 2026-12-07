package com.example.hellocompose.wake

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun exactWakeWordMatches() {
        assertTrue(WakeWordMatcher.contains("джарвис", "джарвис"))
    }

    @Test
    fun wakeWordInsideSentenceMatches() {
        assertTrue(WakeWordMatcher.contains("Джарвис, сколько времени", "джарвис"))
    }

    @Test
    fun punctuationAndCaseAreIgnored() {
        assertTrue(WakeWordMatcher.contains("  ДЖАРВИС!!!  ", "джарвис"))
    }

    @Test
    fun yoIsNormalized() {
        assertTrue(WakeWordMatcher.contains("джарвёс", "джарвис"))
    }

    @Test
    fun commonMishearingMatches() {
        assertTrue(WakeWordMatcher.contains("дарвис", "джарвис"))
        assertTrue(WakeWordMatcher.contains("жарвис", "джарвис"))
        assertTrue(WakeWordMatcher.contains("джарвиз", "джарвис"))
    }

    @Test
    fun latinAliasMatches() {
        assertTrue(WakeWordMatcher.contains("jarvis", "джарвис"))
    }

    @Test
    fun unrelatedSpeechDoesNotMatch() {
        assertFalse(WakeWordMatcher.contains("включи свет в кухне", "джарвис"))
    }

    @Test
    fun shortWordRequiresExactMatch() {
        assertTrue(WakeWordMatcher.contains("джар", "джар"))
        assertFalse(WakeWordMatcher.contains("джа", "джар"))
    }

    @Test
    fun emptyInputNeverMatches() {
        assertFalse(WakeWordMatcher.contains("", "джарвис"))
        assertFalse(WakeWordMatcher.contains("джарвис", ""))
    }

    @Test
    fun levenshteinBasics() {
        assertTrue(WakeWordMatcher.levenshtein("джарвис", "джарвис") == 0)
        assertTrue(WakeWordMatcher.levenshtein("джарвис", "дарвис") == 1)
    }

    @Test
    fun multiWordPhraseMatchesContiguously() {
        assertTrue(WakeWordMatcher.contains("ух ты ж", "ух ты ж"))
        assertTrue(WakeWordMatcher.contains("ну ух ты ж, давай", "ух ты ж"))
    }

    @Test
    fun mergedShortWordsMatchAsOneToken() {
        assertTrue(WakeWordMatcher.contains("ухтыж", "ух ты ж"))
        assertTrue(WakeWordMatcher.contains("Ухтыж, привет", "ух ты ж"))
    }

    @Test
    fun oneSkippedWordIsAllowed() {
        assertTrue(WakeWordMatcher.contains("ух ну ты ж", "ух ты ж"))
    }

    @Test
    fun tooManySkippedWordsDoNotMatch() {
        assertFalse(WakeWordMatcher.contains("ух раз два три ты ж", "ух ты ж"))
    }

    @Test
    fun wrongWordOrderDoesNotMatch() {
        assertFalse(WakeWordMatcher.contains("ты ух ж", "ух ты ж"))
    }

    @Test
    fun similarLongWordDoesNotBecomeShortParticle() {
        assertFalse(WakeWordMatcher.contains("ух ты желаю", "ух ты ж"))
    }

    @Test
    fun wordInsideAnotherWordDoesNotMatch() {
        assertFalse(WakeWordMatcher.contains("другой человек", "друг"))
    }
}
