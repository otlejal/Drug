package com.example.hellocompose.proactive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ProactiveTimeTest {

    private fun at(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 7, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun nextAtTodayWhenTimeIsAhead() {
        val next = ProactiveTime.nextAt(at(8, 0), 9 * 60)
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(7, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
    }

    @Test
    fun nextAtTomorrowWhenTimeHasPassed() {
        val next = ProactiveTime.nextAt(at(10, 0), 9 * 60)
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(8, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun nextAtIsAlwaysInTheFuture() {
        val now = at(9, 0)
        val next = ProactiveTime.nextAt(now, 9 * 60)
        assertTrue(next > now)
    }

    @Test
    fun dayRangeCoversSameLocalDay() {
        val (start, end) = ProactiveTime.dayRange(at(12, 0))
        val startCal = Calendar.getInstance().apply { timeInMillis = start }
        val endCal = Calendar.getInstance().apply { timeInMillis = end }
        assertEquals(0, startCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(23, endCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, endCal.get(Calendar.MINUTE))
        assertEquals(startCal.get(Calendar.DAY_OF_MONTH), endCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun tomorrowRangeStartsNextDay() {
        val (start, end) = ProactiveTime.tomorrowRange(at(20, 0))
        val startCal = Calendar.getInstance().apply { timeInMillis = start }
        val endCal = Calendar.getInstance().apply { timeInMillis = end }
        assertEquals(8, startCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, startCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(8, endCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, endCal.get(Calendar.HOUR_OF_DAY))
        assertTrue(end > start)
    }
}
