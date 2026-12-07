package com.example.hellocompose.service

import android.content.Context

/**
 * Small SharedPreferences mirror for flags that must be readable synchronously
 * from the invisible [com.example.hellocompose.assistant.VoiceCommandActivity].
 */
object UiPrefs {

    private const val FILE = "jarvis_ui"
    private const val KEY_OPEN_UI = "open_ui_on_voice_command"
    private const val KEY_MEDIA_BUTTON = "media_button_action"
    private const val KEY_TOOL_MODES = "tool_modes"
    private const val KEY_PROACTIVE_ENABLED = "proactive_enabled"
    private const val KEY_PROACTIVE_MINUTE = "proactive_minute"
    private const val KEY_EVENING_ENABLED = "evening_digest_enabled"
    private const val KEY_EVENING_MINUTE = "evening_digest_minute"

    fun openUiOnVoiceCommand(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_OPEN_UI, false)

    fun setOpenUiOnVoiceCommand(context: Context, value: Boolean) {
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_OPEN_UI, value)
            .apply()
    }

    fun mediaButtonAction(context: Context): String =
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_MEDIA_BUTTON, "toggle") ?: "toggle"

    fun setMediaButtonAction(context: Context, value: String) {
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MEDIA_BUTTON, value)
            .apply()
    }

    fun toolModes(context: Context): String =
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_TOOL_MODES, "") ?: ""

    fun setToolModes(context: Context, value: String) {
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TOOL_MODES, value)
            .apply()
    }

    fun proactiveEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_PROACTIVE_ENABLED, false)

    fun proactiveMinute(context: Context): Int =
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getInt(KEY_PROACTIVE_MINUTE, 9 * 60)

    fun setProactive(context: Context, enabled: Boolean, minute: Int) {
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PROACTIVE_ENABLED, enabled)
            .putInt(KEY_PROACTIVE_MINUTE, minute.coerceIn(0, 1439))
            .apply()
    }

    fun eveningDigestEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(KEY_EVENING_ENABLED, false)

    fun eveningDigestMinute(context: Context): Int =
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getInt(KEY_EVENING_MINUTE, 20 * 60)

    fun setEveningDigest(context: Context, enabled: Boolean, minute: Int) {
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_EVENING_ENABLED, enabled)
            .putInt(KEY_EVENING_MINUTE, minute.coerceIn(0, 1439))
            .apply()
    }
}
