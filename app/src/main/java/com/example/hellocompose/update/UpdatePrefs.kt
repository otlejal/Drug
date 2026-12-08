package com.example.hellocompose.update

import android.content.Context

/** Флаги автообновления, которые читаются без DataStore. */
object UpdatePrefs {

    private const val FILE = "jarvis_updates"
    private const val KEY_AUTO_CHECK = "auto_check"
    private const val KEY_AUTO_DOWNLOAD = "auto_download"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_KNOWN_VERSION = "known_version"
    private const val KEY_LAST_INFO = "last_info_json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun autoCheck(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_CHECK, true)

    fun setAutoCheck(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_CHECK, value).apply()
    }

    fun autoDownload(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_DOWNLOAD, false)

    fun setAutoDownload(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_DOWNLOAD, value).apply()
    }

    fun lastCheckAt(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CHECK, 0L)

    fun setLastCheckAt(context: Context, value: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, value).apply()
    }

    /** Версия, о которой уже показали уведомление, чтобы не повторяться. */
    fun knownVersion(context: Context): Int =
        prefs(context).getInt(KEY_KNOWN_VERSION, 0)

    fun setKnownVersion(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_KNOWN_VERSION, value).apply()
    }

    fun lastInfoJson(context: Context): String =
        prefs(context).getString(KEY_LAST_INFO, "").orEmpty()

    fun setLastInfoJson(context: Context, value: String) {
        prefs(context).edit().putString(KEY_LAST_INFO, value).apply()
    }
}
