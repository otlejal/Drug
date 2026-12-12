package com.example.hellocompose.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadResumeTest {

    @Test
    fun noPartStartsFromZero() {
        assertEquals(0L, DownloadResume.startOffset(0, 100))
        assertEquals(0L, DownloadResume.startOffset(-5, 100))
    }

    @Test
    fun partContinuesFromItsLength() {
        assertEquals(40L, DownloadResume.startOffset(40, 100))
        assertEquals(40L, DownloadResume.startOffset(40, -1))
    }

    @Test
    fun completePartStaysComplete() {
        assertEquals(100L, DownloadResume.startOffset(100, 100))
        assertTrue(DownloadResume.isComplete(100, 100))
    }

    @Test
    fun oversizedPartRestarts() {
        assertEquals(0L, DownloadResume.startOffset(120, 100))
        assertFalse(DownloadResume.isComplete(120, 100))
    }

    @Test
    fun percentCountsAlreadyDownloadedBytes() {
        assertEquals(0, DownloadResume.percent(0, 100))
        assertEquals(40, DownloadResume.percent(40, 100))
        assertEquals(100, DownloadResume.percent(100, 100))
        assertEquals(0, DownloadResume.percent(10, -1))
    }
}
