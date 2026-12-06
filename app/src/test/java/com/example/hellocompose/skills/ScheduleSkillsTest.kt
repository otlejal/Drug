package com.example.hellocompose.skills

import com.example.hellocompose.schedule.ScheduleRepeat
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleSkillsTest {

    @Test
    fun parsesTimeOfDay() {
        assertEquals(9 to 0, ScheduleArgs.parseTime("09:00"))
        assertEquals(18 to 30, ScheduleArgs.parseTime("18:30"))
        assertEquals(7 to 5, ScheduleArgs.parseTime("7.05"))
        assertNull(ScheduleArgs.parseTime("25:00"))
        assertNull(ScheduleArgs.parseTime("9"))
    }

    @Test
    fun parsesRepeatKinds() {
        assertEquals(ScheduleRepeat.DAILY, ScheduleArgs.parseRepeat("каждый день"))
        assertEquals(ScheduleRepeat.WEEKDAYS, ScheduleArgs.parseRepeat("будни"))
        assertEquals(ScheduleRepeat.CUSTOM, ScheduleArgs.parseRepeat("custom"))
        assertNull(ScheduleArgs.parseRepeat("sometimes"))
    }

    @Test
    fun parsesDaysFromArrayAndString() {
        val array = JSONObject().put("days", JSONArray().put(1).put(3).put(9))
        assertEquals(setOf(1, 3), ScheduleArgs.parseDays(array))

        val text = JSONObject().put("days", "пн, ср, fri")
        assertEquals(setOf(1, 3, 5), ScheduleArgs.parseDays(text))
    }
}
