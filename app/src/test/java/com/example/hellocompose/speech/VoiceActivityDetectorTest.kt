package com.example.hellocompose.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceActivityDetectorTest {

    private fun detector() = VoiceActivityDetector(
        startFactor = 2.5,
        stopFactor = 1.5,
        hangoverMs = 300,
        initialFloor = 150.0
    )

    @Test
    fun quietRoomIsNotSpeech() {
        val vad = detector()
        repeat(20) { assertFalse(vad.feed(80.0, 100)) }
    }

    @Test
    fun loudVoiceStartsSpeech() {
        val vad = detector()
        assertTrue(vad.feed(2000.0, 100))
    }

    @Test
    fun quietVoiceBelowThresholdIsNotSpeech() {
        val vad = detector()
        assertFalse(vad.feed(300.0, 100))
    }

    @Test
    fun hangoverSurvivesShortPausesButEndsAfterward() {
        val vad = detector()
        assertTrue(vad.feed(2000.0, 100))
        assertTrue("пауза 100 мс ещё внутри речи", vad.feed(200.0, 100))
        assertTrue("пауза 200 мс ещё внутри речи", vad.feed(200.0, 100))
        assertFalse("пауза 300 мс закрывает сегмент", vad.feed(200.0, 100))
    }

    @Test
    fun floorAdaptsToRoomAndDetectsQuietSpeechLater() {
        val vad = detector()
        repeat(80) { vad.feed(70.0, 100) }
        assertTrue("после тишины порог опустился", vad.noiseFloor < 100.0)
        assertTrue("тихая речь теперь распознаётся", vad.feed(300.0, 100))
    }

    @Test
    fun resetClosesSegment() {
        val vad = detector()
        assertTrue(vad.feed(2000.0, 100))
        vad.reset()
        assertFalse(vad.isSpeech)
        assertFalse(vad.feed(100.0, 100))
    }

    @Test
    fun veryLoudSpeechStaysActive() {
        val vad = detector()
        repeat(30) { assertTrue(vad.feed(3000.0, 100)) }
        assertEquals(true, vad.isSpeech)
    }
}
