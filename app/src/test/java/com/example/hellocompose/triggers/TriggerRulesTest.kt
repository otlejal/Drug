package com.example.hellocompose.triggers

import com.example.hellocompose.notes.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggerRulesTest {

    private val now = 1_000_000_000L

    @Test
    fun findsOnlyOverdueActiveTasks() {
        val tasks = listOf(
            TaskItem("1", "просрочена", done = false, createdAt = 0, dueAt = now - 60_000),
            TaskItem("2", "выполнена", done = true, createdAt = 0, dueAt = now - 60_000),
            TaskItem("3", "будущая", done = false, createdAt = 0, dueAt = now + 60_000),
            TaskItem("4", "без срока", done = false, createdAt = 0, dueAt = 0)
        )

        val result = TriggerRules.overdueTasks(tasks, now)

        assertEquals(1, result.size)
        assertEquals("task:1:${now - 60_000}", result[0].key)
        assertEquals("Просроченная задача", result[0].title)
        assertTrue(result[0].body.contains("просрочена"))
        assertTrue(result[0].openNotes)
    }

    @Test
    fun sortsTasksByDueTime() {
        val tasks = listOf(
            TaskItem("late", "позже", false, 0, now - 10_000),
            TaskItem("early", "раньше", false, 0, now - 120_000)
        )

        val result = TriggerRules.overdueTasks(tasks, now)

        assertEquals(listOf("early", "late"), result.map { it.key.split(":")[1] })
    }

    @Test
    fun findsEventWithinWindow() {
        val events = listOf(
            CalendarEvent(1, "Созвон", begin = now + 5 * 60_000, end = now + 20 * 60_000),
            CalendarEvent(2, "Позже", begin = now + 40 * 60_000, end = now + 60 * 60_000),
            CalendarEvent(3, "Весь день", begin = now + 5 * 60_000, end = now + 20 * 60_000, allDay = true)
        )

        val result = TriggerRules.upcomingEvents(events, now)

        assertEquals(1, result.size)
        assertEquals("event:1:${now + 5 * 60_000}", result[0].key)
        assertTrue(result[0].body.contains("Через 5 мин"))
    }

    @Test
    fun eventKeyChangesWhenTimeChanges() {
        val first = TriggerRules.upcomingEvents(
            listOf(CalendarEvent(7, "Встреча", now + 5 * 60_000, now + 10 * 60_000)),
            now
        ).single()
        val moved = TriggerRules.upcomingEvents(
            listOf(CalendarEvent(7, "Встреча", now + 8 * 60_000, now + 13 * 60_000)),
            now
        ).single()

        assertTrue(first.key != moved.key)
    }

    @Test
    fun findsPlacesWithinRadius() {
        val near = GeoPlace(id = "near", name = "Дом", latitude = 55.75, longitude = 37.61, radiusMeters = 300)
        val far = GeoPlace(id = "far", name = "Работа", latitude = 55.76, longitude = 37.62, radiusMeters = 100)
        val off = GeoPlace(id = "off", name = "Выкл", latitude = 55.75, longitude = 37.61, enabled = false)

        val result = TriggerRules.nearbyPlaces(
            listOf(near, far, off),
            latitude = 55.7501,
            longitude = 37.6101,
            now = now
        )

        assertEquals(1, result.size)
        assertEquals("place:near", result[0].key)
        assertTrue(result[0].body.contains("радиус 300"))
    }
}
