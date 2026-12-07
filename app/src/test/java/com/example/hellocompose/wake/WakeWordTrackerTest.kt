package com.example.hellocompose.wake

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordTrackerTest {

    @Test
    fun phraseInsideOnePartialMatches() {
        val tracker = WakeWordTracker("джарвис")
        assertTrue(tracker.onPartial("джарвис", now = 0))
    }

    @Test
    fun phraseSplitByPauseMatchesAcrossFinalAndPartial() {
        val tracker = WakeWordTracker("ух ты ж")
        assertFalse(tracker.onPartial("ух ты", now = 0))
        assertFalse(tracker.onFinal("ух ты", now = 100))
        assertTrue(tracker.onPartial("ж", now = 400))
    }

    @Test
    fun emptyFinalFallsBackToLastPartial() {
        val tracker = WakeWordTracker("ух ты ж")
        assertFalse(tracker.onPartial("ух ты", now = 0))
        assertFalse(tracker.onFinal("", now = 100))
        assertTrue(tracker.onPartial("ж", now = 200))
    }

    @Test
    fun mergedTokenMatches() {
        val tracker = WakeWordTracker("ух ты ж")
        assertTrue(tracker.onPartial("ухтыж", now = 0))
    }

    @Test
    fun wordSkippedInPauseIsAllowed() {
        val tracker = WakeWordTracker("ух ты ж")
        assertFalse(tracker.onFinal("ух", now = 0))
        assertTrue(tracker.onPartial("ну ты ж", now = 200))
    }

    @Test
    fun oldSegmentsExpire() {
        val tracker = WakeWordTracker("ух ты ж", windowMs = 1_000)
        assertFalse(tracker.onFinal("ух ты", now = 0))
        assertFalse(tracker.onPartial("ж", now = 1_500))
    }

    @Test
    fun segmentsWithinWindowStay() {
        val tracker = WakeWordTracker("ух ты ж", windowMs = 1_000)
        assertFalse(tracker.onFinal("ух ты", now = 0))
        assertTrue(tracker.onPartial("ж", now = 900))
    }

    @Test
    fun wrongOrderDoesNotMatch() {
        val tracker = WakeWordTracker("ух ты ж")
        assertFalse(tracker.onFinal("ты", now = 0))
        assertFalse(tracker.onPartial("ух", now = 200))
        assertFalse(tracker.onPartial("ух ж", now = 400))
    }

    @Test
    fun resetClearsBuffer() {
        val tracker = WakeWordTracker("ух ты ж")
        assertFalse(tracker.onFinal("ух ты", now = 0))
        tracker.reset()
        assertFalse(tracker.onPartial("ж", now = 200))
    }

    @Test
    fun cumulativePartialsDoNotDuplicateAndMatchWakePhrase() {
        val tracker = WakeWordTracker("ух ты ж")
        assertFalse(tracker.onPartial("ух", now = 0))
        assertFalse(tracker.onPartial("ух ты", now = 100))
        assertTrue(tracker.onPartial("ух ты ж", now = 200))
    }
}
