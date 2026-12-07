package com.example.hellocompose.proactive

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Одна сводка в календарный день, чтобы alarm/перезагрузка не дублировали её. */
object ProactiveState {

    private const val FILE = "proactive_state"
    private const val KEY_LAST_DAY = "last_day"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun shouldSend(context: Context, now: Long, force: Boolean): Boolean {
        if (force) return true
        return prefs(context).getString(KEY_LAST_DAY, null) != dayKey(now)
    }

    fun markSent(context: Context, now: Long) {
        prefs(context).edit().putString(KEY_LAST_DAY, dayKey(now)).apply()
    }

    private fun dayKey(now: Long): String =
        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
}
