package com.example.hellocompose.proactive

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Одна сводка в календарный день, чтобы alarm/перезагрузка не дублировали её. */
object ProactiveState {

    const val KIND_MORNING = "morning"
    const val KIND_EVENING = "evening"

    private const val FILE = "proactive_state"
    private const val KEY_LAST_DAY = "last_day"
    private const val KEY_LAST_DAY_EVENING = "last_day_evening"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun shouldSend(context: Context, kind: String, now: Long, force: Boolean): Boolean {
        if (force) return true
        return prefs(context).getString(key(kind), null) != dayKey(now)
    }

    fun markSent(context: Context, kind: String, now: Long) {
        prefs(context).edit().putString(key(kind), dayKey(now)).apply()
    }

    private fun key(kind: String): String =
        if (kind == KIND_EVENING) KEY_LAST_DAY_EVENING else KEY_LAST_DAY

    private fun dayKey(now: Long): String =
        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
}
