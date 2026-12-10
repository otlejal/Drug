package com.example.hellocompose.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BargeInTest {

    @Test
    fun stopWordAloneMatches() {
        assertTrue(BargeInPhrases.matches("стоп"))
        assertTrue(BargeInPhrases.matches("Стоп!"))
        assertTrue(BargeInPhrases.matches("тихо"))
        assertTrue(BargeInPhrases.matches("замолчи"))
        assertTrue(BargeInPhrases.matches("хватит"))
    }

    @Test
    fun stopWordInsideSentenceMatches() {
        assertTrue(BargeInPhrases.matches("джарвис, стоп"))
        assertTrue(BargeInPhrases.matches("так, тихо, тихо"))
        assertTrue(BargeInPhrases.matches("ну хватит уже"))
    }

    @Test
    fun normalSpeechIsNotAStopWord() {
        assertFalse(BargeInPhrases.matches("останови таймер"))
        assertFalse(BargeInPhrases.matches("сколько времени"))
        assertFalse(BargeInPhrases.matches(""))
    }

    @Test
    fun customPhraseIsMatched() {
        val words = BargeInPhrases.parse("хватит говорить, помолчи")
        assertTrue(BargeInPhrases.matches("хватит говорить", words))
        assertTrue(BargeInPhrases.matches("помолчи пожалуйста", words))
        assertFalse(BargeInPhrases.matches("стоп", words))
    }

    @Test
    fun emptySettingFallsBackToDefaults() {
        assertEquals(BargeInPhrases.DEFAULT, BargeInPhrases.parse("  "))
    }

    @Test
    fun grammarContainsStopWordsAndUnknown() {
        val grammar = BargeInPhrases.grammar(listOf("Стоп", "тихо"))
        assertTrue(grammar.contains("\"стоп\""))
        assertTrue(grammar.contains("\"тихо\""))
        assertTrue(grammar.contains("\"[unk]\""))
        assertTrue(grammar.startsWith("["))
        assertTrue(grammar.endsWith("]"))
    }

    @Test
    fun loudnessGateNeedsSustainedSpeech() {
        val gate = LoudnessGate(requiredMs = 300, chunkMs = 100)
        assertFalse(gate.feed(900.0, 800.0))
        assertFalse(gate.feed(900.0, 800.0))
        assertTrue(gate.feed(900.0, 800.0))
    }

    @Test
    fun loudnessGateResetsOnSilence() {
        val gate = LoudnessGate(requiredMs = 300, chunkMs = 100)
        gate.feed(900.0, 800.0)
        gate.feed(900.0, 800.0)
        assertFalse(gate.feed(100.0, 800.0))
        assertFalse(gate.feed(900.0, 800.0))
        gate.reset()
        assertFalse(gate.feed(900.0, 800.0))
    }
}
