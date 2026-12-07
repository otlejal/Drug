package com.example.hellocompose.triggers

import android.content.Context
import android.content.SharedPreferences

/** Кулдаун срабатываний: одна и та же задача/событие не спамит каждые 15 минут. */
object TriggerState {

    private const val FILE = "trigger_state"
    private const val MAX_ENTRIES = 300
    private const val KEEP_MS = 7L * 24 * 60 * 60_000L

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun shouldFire(context: Context, key: String, now: Long, cooldownMs: Long): Boolean {
        val last = prefs(context).getLong(key, 0L)
        return last <= 0L || now - last >= cooldownMs
    }

    fun markFired(context: Context, key: String, now: Long) {
        val prefs = prefs(context)
        val editor = prefs.edit().putLong(key, now)
        if (prefs.all.size > MAX_ENTRIES) {
            val cutoff = now - KEEP_MS
            prefs.all.forEach { (name, value) ->
                if (name != key && value is Long && value < cutoff) editor.remove(name)
            }
        }
        editor.apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
