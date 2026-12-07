package com.example.hellocompose.triggers

import com.example.hellocompose.data.JarvisSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class QuietHoursTest {

    @Test
    fun wrapsOverMidnight() {
        val start = 23 * 60
        val end = 8 * 60
        assertTrue(QuietHours.contains(23 * 60, start, end))
        assertTrue(QuietHours.contains(0, start, end))
        assertTrue(QuietHours.contains(7 * 60 + 59, start, end))
        assertFalse(QuietHours.contains(8 * 60, start, end))
        assertFalse(QuietHours.contains(22 * 60 + 59, start, end))
    }

    @Test
    fun handlesDaytimeRange() {
        val start = 13 * 60
        val end = 15 * 60
        assertFalse(QuietHours.contains(12 * 60 + 59, start, end))
        assertTrue(QuietHours.contains(13 * 60, start, end))
        assertTrue(QuietHours.contains(14 * 60 + 59, start, end))
        assertFalse(QuietHours.contains(15 * 60, start, end))
    }

    @Test
    fun sameStartAndEndDisablesQuietHours() {
        assertFalse(QuietHours.contains(0, 10 * 60, 10 * 60))
    }

    @Test
    fun respectsEnabledFlag() {
        val settings = JarvisSettings(
            quietHoursEnabled = false,
            quietStartMinute = 23 * 60,
            quietEndMinute = 8 * 60
        )
        assertFalse(QuietHours.isQuiet(settings, at(23, 30)))
    }

    @Test
    fun detectsCurrentQuietTime() {
        val settings = JarvisSettings(
            quietHoursEnabled = true,
            quietStartMinute = 23 * 60,
            quietEndMinute = 8 * 60
        )
        assertTrue(QuietHours.isQuiet(settings, at(23, 30)))
        assertTrue(QuietHours.isQuiet(settings, at(3, 0)))
        assertFalse(QuietHours.isQuiet(settings, at(12, 0)))
    }

    private fun at(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
