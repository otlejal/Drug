package com.example.hellocompose.chat

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Черновики сообщений по веткам и последняя открытая ветка.
 *
 * SharedPreferences с apply() переживают перезапуск процесса и убийство
 * приложения системой; сам текст доступен сразу после init.
 */
object ChatDrafts {

    private const val PREFS = "chat_session"
    private const val DRAFT_PREFIX = "draft_"
    private const val KEY_LAST_BRANCH = "last_branch"
    private const val MAX_DRAFT_CHARS = 20_000

    private val lock = Any()
    private lateinit var prefs: SharedPreferences

    @Volatile
    private var initialized = false

    private val _drafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val drafts: StateFlow<Map<String, String>> = _drafts.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            _drafts.value = prefs.all
                .filterKeys { it.startsWith(DRAFT_PREFIX) }
                .mapValues { (_, value) -> (value as? String).orEmpty() }
                .mapKeys { (key, _) -> key.removePrefix(DRAFT_PREFIX) }
                .filterValues { it.isNotBlank() }
            val last = prefs.getString(KEY_LAST_BRANCH, null)
            if (last != null && ChatRepository.branch(last) != null) {
                ChatRepository.activeBranchId.value = last
            }
            initialized = true
        }
    }

    fun get(branchId: String): String = _drafts.value[branchId].orEmpty()

    fun set(branchId: String, text: String) {
        if (!initialized) return
        val clean = text.take(MAX_DRAFT_CHARS)
        _drafts.update { it + (branchId to clean) }
        prefs.edit().putString(DRAFT_PREFIX + branchId, clean).apply()
    }

    fun clear(branchId: String) {
        if (!initialized) return
        _drafts.update { it - branchId }
        prefs.edit().remove(DRAFT_PREFIX + branchId).apply()
    }

    fun lastBranch(): String? {
        if (!initialized) return null
        val id = prefs.getString(KEY_LAST_BRANCH, null) ?: return null
        return id.takeIf { ChatRepository.branch(it) != null }
    }

    fun setLastBranch(branchId: String?) {
        if (!initialized) return
        if (branchId == null) {
            prefs.edit().remove(KEY_LAST_BRANCH).apply()
        } else {
            prefs.edit().putString(KEY_LAST_BRANCH, branchId).apply()
        }
    }

    fun clearLastBranch(branchId: String) {
        if (!initialized) return
        if (prefs.getString(KEY_LAST_BRANCH, null) == branchId) {
            prefs.edit().remove(KEY_LAST_BRANCH).apply()
        }
    }
}
