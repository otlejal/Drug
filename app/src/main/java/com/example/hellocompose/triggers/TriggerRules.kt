package com.example.hellocompose.triggers

import com.example.hellocompose.notes.TaskItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Событие календаря, уже выбранное из CalendarContract. */
data class CalendarEvent(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val calendarName: String = "",
    val allDay: Boolean = false
)

/**
 * Одно будущее уведомление триггера. [key] включает время события/срок,
 * поэтому после изменения срока или переноса событие сработает заново.
 */
data class TriggerCandidate(
    val key: String,
    val kind: String,
    val title: String,
    val body: String,
    val at: Long,
    /** true — открыть заметки, false — просто приложение. */
    val openNotes: Boolean,
    val cooldownMs: Long
)

object TriggerRules {

    const val EVENT_WINDOW_MS = 15 * 60_000L
    const val TASK_COOLDOWN_MS = 24 * 60 * 60_000L
    const val EVENT_COOLDOWN_MS = 30 * 60_000L
    const val PLACE_COOLDOWN_MS = 6 * 60 * 60_000L

    private val dateTime = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
    }

    private val time = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("HH:mm", Locale.getDefault())
    }

    fun overdueTasks(tasks: List<TaskItem>, now: Long): List<TriggerCandidate> =
        tasks.asSequence()
            .filter { !it.done && it.dueAt > 0 && it.dueAt <= now }
            .sortedBy { it.dueAt }
            .map { task ->
                TriggerCandidate(
                    key = "task:${task.id}:${task.dueAt}",
                    kind = "task",
                    title = "Просроченная задача",
                    body = task.text + "\nСрок был " + dateTime.get()!!.format(Date(task.dueAt)),
                    at = task.dueAt,
                    openNotes = true,
                    cooldownMs = TASK_COOLDOWN_MS
                )
            }
            .toList()

    fun upcomingEvents(
        events: List<CalendarEvent>,
        now: Long,
        windowMs: Long = EVENT_WINDOW_MS
    ): List<TriggerCandidate> =
        events.asSequence()
            .filter { !it.allDay && it.begin > now && it.begin <= now + windowMs }
            .sortedBy { it.begin }
            .map { event ->
                val minutes = ((event.begin - now + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                TriggerCandidate(
                    key = "event:${event.id}:${event.begin}",
                    kind = "event",
                    title = "Скоро: ${event.title}",
                    body = "Через $minutes мин · " + time.get()!!.format(Date(event.begin)) +
                        if (event.calendarName.isBlank()) "" else "\n${event.calendarName}",
                    at = event.begin,
                    openNotes = false,
                    cooldownMs = EVENT_COOLDOWN_MS
                )
            }
            .toList()

    fun nearbyPlaces(
        places: List<GeoPlace>,
        latitude: Double,
        longitude: Double,
        now: Long
    ): List<TriggerCandidate> =
        places.asSequence()
            .filter { it.enabled }
            .map { place ->
                place to GeoDistance.meters(
                    latitude, longitude, place.latitude, place.longitude
                )
            }
            .filter { (place, distance) -> distance <= place.radiusMeters }
            .sortedBy { it.second }
            .map { (place, distance) ->
                TriggerCandidate(
                    key = "place:${place.id}",
                    kind = "place",
                    title = "Вы рядом: ${place.name}",
                    body = "До места ${distance.toInt()} м · радиус ${place.radiusMeters} м",
                    at = now,
                    openNotes = false,
                    cooldownMs = PLACE_COOLDOWN_MS
                )
            }
            .toList()
}
