package com.example.hellocompose.prompts

import android.content.Context
import com.example.hellocompose.data.JarvisSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

/**
 * Сохранённый мастер-промпт (пресет роли).
 *
 * Встроенные пресеты нельзя изменить или удалить — их можно только дублировать.
 * Пользовательские лежат в filesDir/prompt_presets.json.
 */
data class PromptPreset(
    val id: String,
    val name: String,
    val prompt: String,
    val emoji: String = "🤖",
    val builtin: Boolean = false,
    val updatedAt: Long = 0L
)

/** Кодирование пресетов в JSON — отдельно, чтобы покрыть JVM-тестами. */
object PromptPresetCodec {

    const val MAX_PROMPT_CHARS = 8_000
    const val MAX_NAME_CHARS = 60
    const val MAX_EMOJI_CHARS = 8
    const val DEFAULT_EMOJI = "🤖"

    fun encode(presets: List<PromptPreset>): String = JSONArray().apply {
        presets.forEach { preset ->
            put(
                JSONObject()
                    .put("id", preset.id)
                    .put("name", preset.name)
                    .put("prompt", preset.prompt)
                    .put("emoji", preset.emoji)
                    .put("updatedAt", preset.updatedAt)
            )
        }
    }.toString()

    fun decode(raw: String): List<PromptPreset> = runCatching {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val json = array.optJSONObject(i) ?: continue
                val prompt = json.optString("prompt").trim().take(MAX_PROMPT_CHARS)
                if (prompt.isEmpty()) continue
                add(
                    PromptPreset(
                        id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
                        name = json.optString("name").trim().take(MAX_NAME_CHARS)
                            .ifBlank { "Без названия" },
                        prompt = prompt,
                        emoji = json.optString("emoji").trim().take(MAX_EMOJI_CHARS)
                            .ifBlank { DEFAULT_EMOJI },
                        updatedAt = json.optLong("updatedAt", 0L)
                    )
                )
            }
        }
    }.getOrElse {
        Timber.w(it, "Cannot decode prompt presets")
        emptyList()
    }
}

/**
 * Библиотека мастер-промптов: встроенные роли + пользовательские пресеты.
 * Основной пресет хранится в настройках (promptPresetId) и применяется к
 * голосу, расписаниям и новым веткам чата.
 */
object PromptPresetStore {

    private const val FILE_NAME = "prompt_presets.json"
    private const val MAX_USER_PRESETS = 30

    val BUILTIN: List<PromptPreset> = listOf(
        PromptPreset(
            id = "builtin:friend",
            name = "Друг",
            prompt = JarvisSettings.DEFAULT_SYSTEM_PROMPT,
            emoji = "🙂",
            builtin = true
        ),
        PromptPreset(
            id = "builtin:critic",
            name = "Критик",
            prompt = "Ты — строгий, но справедливый критик. Ищи слабые места в идеях, " +
                "текстах и решениях, задавай неудобные вопросы и предлагай, как исправить. " +
                "Не льсти и не смягчай выводы, но объясняй, почему это слабо и что сделать лучше.",
            emoji = "🔍",
            builtin = true
        ),
        PromptPreset(
            id = "builtin:brief",
            name = "Кратко",
            prompt = "Отвечай максимально кратко и по делу: 1–3 предложения или короткий " +
                "список. Без вступлений, повторов вопроса и лишних пояснений. Если данных " +
                "не хватает — задай один точный вопрос.",
            emoji = "⚡",
            builtin = true
        ),
        PromptPreset(
            id = "builtin:mentor",
            name = "Наставник",
            prompt = "Ты — терпеливый наставник. Объясняй по шагам, простыми словами, " +
                "с примерами и проверкой понимания. Не давай готовый ответ там, где " +
                "пользователю полезнее прийти к нему самому, но не мучай догадками.",
            emoji = "🎓",
            builtin = true
        )
    )

    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _presets = MutableStateFlow(BUILTIN)

    /** Все пресеты: встроенные первыми, затем пользовательские. */
    val presets: StateFlow<List<PromptPreset>> = _presets.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _presets.value = BUILTIN + load()
            initialized = true
        }
    }

    fun reload(context: Context) {
        synchronized(lock) {
            file = File(context.filesDir, FILE_NAME)
            _presets.value = BUILTIN + load()
            initialized = true
        }
    }

    fun all(): List<PromptPreset> = _presets.value

    fun get(id: String?): PromptPreset? =
        id?.takeIf { it.isNotBlank() }?.let { wanted -> _presets.value.firstOrNull { it.id == wanted } }

    /** Создаёт новый пресет или обновляет пользовательский. null — ошибка. */
    fun save(id: String?, name: String, prompt: String, emoji: String = "🤖"): PromptPreset? {
        val cleanName = name.trim().take(PromptPresetCodec.MAX_NAME_CHARS)
        val cleanPrompt = prompt.trim().take(PromptPresetCodec.MAX_PROMPT_CHARS)
        val cleanEmoji = emoji.trim().take(PromptPresetCodec.MAX_EMOJI_CHARS)
            .ifBlank { PromptPresetCodec.DEFAULT_EMOJI }
        if (cleanName.isEmpty() || cleanPrompt.isEmpty()) return null
        val builtin = id?.let { get(it)?.builtin == true } == true
        if (builtin) return null
        synchronized(lock) {
            val user = _presets.value.filterNot { it.builtin }
            val existing = id?.let { wanted -> user.firstOrNull { it.id == wanted } }
            if (existing == null && user.size >= MAX_USER_PRESETS) return null
            val preset = PromptPreset(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = cleanName,
                prompt = cleanPrompt,
                emoji = cleanEmoji,
                builtin = false,
                updatedAt = System.currentTimeMillis()
            )
            val nextUser = user.filterNot { it.id == preset.id } + preset
            persist(nextUser)
            _presets.value = BUILTIN + nextUser.sortedBy { it.name.lowercase() }
            return preset
        }
    }

    fun duplicate(id: String): PromptPreset? {
        val source = get(id) ?: return null
        if (_presets.value.count { !it.builtin } >= MAX_USER_PRESETS) return null
        return save(
            id = null,
            name = "${source.name} (копия)",
            prompt = source.prompt,
            emoji = source.emoji
        )
    }

    fun delete(id: String): Boolean {
        synchronized(lock) {
            val user = _presets.value.filterNot { it.builtin }
            val next = user.filterNot { it.id == id }
            if (next.size == user.size) return false
            persist(next)
            _presets.value = BUILTIN + next
            return true
        }
    }

    fun clearUser() {
        synchronized(lock) {
            persist(emptyList())
            _presets.value = BUILTIN
        }
    }

    /**
     * Эффективный системный промпт: пресет ветки → основной пресет из настроек →
     * глобальный мастер-промпт. Возвращает настройки с подставленным промптом.
     */
    fun withPrompt(settings: JarvisSettings, presetId: String?): JarvisSettings {
        val id = presetId?.takeIf { it.isNotBlank() } ?: settings.promptPresetId
        val preset = get(id) ?: get(settings.promptPresetId)
        val prompt = preset?.prompt?.takeIf { it.isNotBlank() } ?: settings.systemPrompt
        return if (prompt == settings.systemPrompt) settings else settings.copy(systemPrompt = prompt)
    }

    private fun persist(presets: List<PromptPreset>) {
        runCatching {
            file.writeText(PromptPresetCodec.encode(presets))
        }.onFailure { Timber.w(it, "Cannot save prompt presets") }
    }

    private fun load(): List<PromptPreset> {
        if (!file.exists()) return emptyList()
        return runCatching {
            PromptPresetCodec.decode(file.readText()).take(MAX_USER_PRESETS)
        }.getOrElse {
            Timber.w(it, "Cannot read prompt presets")
            emptyList()
        }
    }
}
