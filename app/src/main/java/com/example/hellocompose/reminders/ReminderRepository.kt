package com.example.hellocompose.reminders

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID
import kotlin.math.max

/**
 * Хранилище напоминаний и таймеров в filesDir/reminders.json.
 * Планированием и уведомлениями занимаются ReminderScheduler/ReminderNotifier.
 */
object ReminderRepository {

    private const val FILE_NAME = "reminders.json"

    private val lock = Any()
    private lateinit var file: File
    private lateinit var appContext: Context

    @Volatile
    private var initialized = false

    private val _reminders = MutableStateFlow<List<Reminder>>(emptyList())
    val reminders: StateFlow<List<Reminder>> = _reminders.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            appContext = context.applicationContext
            file = File(appContext.filesDir, FILE_NAME)
            _reminders.value = load()
            initialized = true
        }
    }

    fun context(): Context {
        check(initialized) { "ReminderRepository not initialized" }
        return appContext
    }

    fun find(id: String): Reminder? = _reminders.value.firstOrNull { it.id == id }

    fun add(reminder: Reminder): Reminder {
        val id = reminder.id.ifBlank { UUID.randomUUID().toString() }
        val notificationId = reminder.notificationId.takeIf { it != 0 }
            ?: (id.hashCode() and 0x7FFFFFFF)
        val item = reminder.copy(id = id, notificationId = notificationId)
        synchronized(lock) {
            _reminders.value = listOf(item) + _reminders.value
            persist()
        }
        return item
    }

    fun update(reminder: Reminder) {
        synchronized(lock) {
            _reminders.value = _reminders.value.map {
                if (it.id == reminder.id) reminder else it
            }
            persist()
        }
    }

    fun replaceAll(items: List<Reminder>) {
        synchronized(lock) {
            _reminders.value = items
            persist()
        }
    }

    fun delete(id: String) {
        synchronized(lock) {
            _reminders.value = _reminders.value.filterNot { it.id == id }
            persist()
        }
    }

    fun setEnabled(id: String, enabled: Boolean, nextTrigger: Long? = null): Reminder? {
        val current = find(id) ?: return null
        val updated = current.copy(
            enabled = enabled,
            pending = if (enabled) current.pending else false,
            triggerAt = nextTrigger ?: current.triggerAt
        )
        update(updated)
        return updated
    }

    /** Alarm сработал: помечаем и сразу переносим повтор на следующий период. */
    fun onFired(id: String): Reminder? {
        val current = find(id) ?: return null
        if (!current.enabled) return null
        val now = System.currentTimeMillis()
        val next = if (current.isTimer || !current.recurring) {
            current.triggerAt
        } else {
            ReminderSchedule.nextAfter(now, current) ?: current.triggerAt
        }
        val updated = current.copy(
            triggerAt = next,
            pending = true,
            lastTriggeredAt = now
        )
        update(updated)
        return updated
    }

    /**
     * «Готово». Для повторяющегося переносит на следующий период и оставляет
     * запись в списке. Для одноразового выключает. Таймер удаляет.
     */
    fun complete(id: String): Reminder? {
        val current = find(id) ?: return null
        val now = System.currentTimeMillis()
        if (current.isTimer) {
            delete(id)
            return null
        }
        if (!current.recurring) {
            val updated = current.copy(
                enabled = false,
                pending = false,
                lastCompletedAt = now
            )
            update(updated)
            return updated
        }
        val next = ReminderSchedule.nextAfter(now, current) ?: return null
        val updated = current.copy(
            enabled = true,
            pending = false,
            triggerAt = next,
            lastCompletedAt = now
        )
        update(updated)
        return updated
    }

    fun snooze(id: String, minutes: Int): Reminder? {
        val current = find(id) ?: return null
        val updated = current.copy(
            enabled = true,
            pending = false,
            triggerAt = System.currentTimeMillis() + max(1, minutes) * 60_000L
        )
        update(updated)
        return updated
    }

    fun extendTimer(id: String, minutes: Int): Reminder? {
        val current = find(id) ?: return null
        val now = System.currentTimeMillis()
        val step = max(1, minutes) * 60_000L
        // Если таймер уже завершён, «+1 мин» запускает его заново.
        val updated = if (current.pending || current.triggerAt <= now) {
            current.copy(enabled = true, pending = false, triggerAt = now + step)
        } else {
            current.copy(enabled = true, pending = false, triggerAt = current.triggerAt + step)
        }
        update(updated)
        return updated
    }

    /** После перезагрузки/смены времени пересчитывает повторяющиеся. */
    fun recomputeRecurring(now: Long = System.currentTimeMillis()): List<Reminder> {
        val updated = _reminders.value.map { reminder ->
            if (reminder.enabled && reminder.kind == ReminderKind.REMINDER && reminder.recurring) {
                val next = ReminderSchedule.nextAfter(now, reminder)
                if (next != null) reminder.copy(triggerAt = next) else reminder
            } else {
                reminder
            }
        }
        replaceAll(updated)
        return updated
    }

    private fun persist() {
        if (!initialized) return
        runCatching {
            val array = JSONArray()
            _reminders.value.forEach { reminder ->
                array.put(
                    JSONObject()
                        .put("id", reminder.id)
                        .put("text", reminder.text)
                        .put("kind", reminder.kind.name)
                        .put("triggerAt", reminder.triggerAt)
                        .put("repeat", reminder.repeat.name)
                        .put(
                            "repeatDays",
                            JSONArray().apply { reminder.repeatDays.sorted().forEach { put(it) } }
                        )
                        .put("minuteOfDay", reminder.minuteOfDay)
                        .put("intervalMinutes", reminder.intervalMinutes)
                        .put("sound", reminder.sound)
                        .put("voice", reminder.voice)
                        .put("enabled", reminder.enabled)
                        .put("createdAt", reminder.createdAt)
                        .put("lastTriggeredAt", reminder.lastTriggeredAt)
                        .put("lastCompletedAt", reminder.lastCompletedAt)
                        .put("pending", reminder.pending)
                        .put("notificationId", reminder.notificationId)
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save reminders") }
    }

    private fun load(): List<Reminder> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val days = mutableSetOf<Int>()
                    val dayArray = o.optJSONArray("repeatDays") ?: JSONArray()
                    for (j in 0 until dayArray.length()) days += dayArray.optInt(j)
                    add(
                        Reminder(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            text = o.optString("text"),
                            kind = runCatching {
                                ReminderKind.valueOf(o.optString("kind", ReminderKind.REMINDER.name))
                            }.getOrDefault(ReminderKind.REMINDER),
                            triggerAt = o.optLong("triggerAt", 0L),
                            repeat = runCatching {
                                RepeatMode.valueOf(o.optString("repeat", RepeatMode.NONE.name))
                            }.getOrDefault(RepeatMode.NONE),
                            repeatDays = days,
                            minuteOfDay = o.optInt("minuteOfDay", -1),
                            intervalMinutes = o.optInt("intervalMinutes", 0),
                            sound = o.optBoolean("sound", true),
                            voice = o.optBoolean("voice", true),
                            enabled = o.optBoolean("enabled", true),
                            createdAt = o.optLong("createdAt", 0L),
                            lastTriggeredAt = o.optLong("lastTriggeredAt", 0L),
                            lastCompletedAt = o.optLong("lastCompletedAt", 0L),
                            pending = o.optBoolean("pending", false),
                            notificationId = o.optInt("notificationId", 0)
                        )
                    )
                }
            }
        }.onFailure {
            Timber.e(it, "Cannot load reminders")
        }.getOrDefault(emptyList())
    }
}
