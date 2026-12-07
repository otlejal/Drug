package com.example.hellocompose.triggers

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import timber.log.Timber

/** Чтение ближайших событий календаря без ИИ и сети. */
object TriggerCalendar {

    fun upcoming(
        context: Context,
        now: Long,
        windowMs: Long = TriggerRules.EVENT_WINDOW_MS
    ): List<CalendarEvent> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString())
            .appendPath((now + windowMs).toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances._ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.ALL_DAY
        )
        return runCatching {
            buildList {
                context.contentResolver.query(
                    uri,
                    projection,
                    CalendarContract.Instances.ALL_DAY + " = 0",
                    null,
                    CalendarContract.Instances.BEGIN + " ASC"
                )?.use { cursor ->
                    val idIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances._ID)
                    val titleIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                    val beginIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                    val endIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                    val calendarIndex = cursor.getColumnIndexOrThrow(
                        CalendarContract.Instances.CALENDAR_DISPLAY_NAME
                    )
                    val allDayIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                    while (cursor.moveToNext()) {
                        add(
                            CalendarEvent(
                                id = cursor.getLong(idIndex),
                                title = cursor.getString(titleIndex)?.takeIf { it.isNotBlank() }
                                    ?: "Событие",
                                begin = cursor.getLong(beginIndex),
                                end = cursor.getLong(endIndex),
                                calendarName = cursor.getString(calendarIndex).orEmpty(),
                                allDay = cursor.getInt(allDayIndex) != 0
                            )
                        )
                    }
                }
            }
        }.onFailure {
            Timber.w(it, "Cannot read calendar events for triggers")
        }.getOrDefault(emptyList())
    }
}
