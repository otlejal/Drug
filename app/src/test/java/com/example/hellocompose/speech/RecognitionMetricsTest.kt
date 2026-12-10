package com.example.hellocompose.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognitionMetricsTest {

    @Test
    fun identicalTextHasZeroWer() {
        assertEquals(0.0, RecognitionMetrics.wer("купить хлеб", "Купить, хлеб!"), 0.0001)
    }

    @Test
    fun substitutionCountsOnce() {
        assertEquals(0.5, RecognitionMetrics.wer("купить хлеб", "купить хлеба"), 0.0001)
    }

    @Test
    fun insertionCanPushWerAboveOne() {
        assertEquals(2.0, RecognitionMetrics.wer("хлеб", "хлеб и молоко"), 0.0001)
    }

    @Test
    fun emptyReferenceIsHandled() {
        assertEquals(0.0, RecognitionMetrics.wer("", ""), 0.0001)
        assertEquals(1.0, RecognitionMetrics.wer("", "что-то"), 0.0001)
    }

    @Test
    fun keywordRecallFindsPhrases() {
        val hypothesis = "добавь встречу с Алисой завтра в десять"
        assertEquals(1.0, RecognitionMetrics.keywordRecall(hypothesis, listOf("Алисой", "завтра")), 0.0001)
        assertEquals(0.5, RecognitionMetrics.keywordRecall(hypothesis, listOf("Алисой", "послезавтра")), 0.0001)
        assertEquals(1.0, RecognitionMetrics.keywordRecall(hypothesis, emptyList()), 0.0001)
    }

    @Test
    fun scoreListsMissingKeywords() {
        val score = RecognitionMetrics.score(
            reference = "позвони маме в шесть",
            hypothesis = "позвони маме в семь",
            keywords = listOf("маме", "шесть")
        )
        assertEquals(1.0 / 4.0, score.wer, 0.0001)
        assertFalse(score.keywordHit)
        assertEquals(listOf("шесть"), score.missingKeywords)
        assertEquals(0.5, score.keywordRecall, 0.0001)
    }

    @Test
    fun perfectScoreHasNoMissingKeywords() {
        val score = RecognitionMetrics.score(
            reference = "включи свет",
            hypothesis = "включи свет",
            keywords = listOf("свет")
        )
        assertEquals(0.0, score.wer, 0.0001)
        assertTrue(score.keywordHit)
    }

    @Test
    fun editDistanceCountsOperations() {
        assertEquals(0, RecognitionMetrics.editDistance(listOf("а", "б"), listOf("а", "б")))
        assertEquals(1, RecognitionMetrics.editDistance(listOf("а", "б"), listOf("а")))
        assertEquals(2, RecognitionMetrics.editDistance(listOf("а"), listOf("б", "в")))
    }
}
