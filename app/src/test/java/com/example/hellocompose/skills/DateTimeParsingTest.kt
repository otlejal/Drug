package com.example.hellocompose.skills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DateTimeParsingTest {

    @Test
    fun parsesEpochMillis() {
        assertEquals(1_800_000_000_000L, DateTimeParsing.parse("1800000000000"))
    }

    @Test
    fun parsesIsoWithOffset() {
        val parsed = DateTimeParsing.parse("2026-12-07T09:00:00+03:00")
        assertNotNull(parsed)
        val utc = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        assertEquals("2026-12-07 06:00", utc.format(java.util.Date(parsed!!)))
    }

    @Test
    fun dateOnlyDueMeansEndOfDay() {
        val parsed = DateTimeParsing.parseDue("2026-12-07")
        assertNotNull(parsed)
        val cal = Calendar.getInstance().apply { timeInMillis = parsed!! }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(7, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, cal.get(Calendar.MINUTE))
    }

    @Test
    fun dateTimeDueKeepsTime() {
        val parsed = DateTimeParsing.parseDue("2026-12-07T09:30")
        assertNotNull(parsed)
        val cal = Calendar.getInstance().apply { timeInMillis = parsed!! }
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
    }

    @Test
    fun timeOnlyParsesHourAndMinute() {
        val parsed = DateTimeParsing.parse("18:30")
        assertNotNull(parsed)
        val cal = Calendar.getInstance().apply { timeInMillis = parsed!! }
        assertEquals(18, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
        assertTrue(parsed!! > System.currentTimeMillis() - 2 * 86_400_000L)
    }

    @Test
    fun invalidInputReturnsNull() {
        assertNull(DateTimeParsing.parse("не дата"))
        assertNull(DateTimeParsing.parseDue(""))
    }
}
