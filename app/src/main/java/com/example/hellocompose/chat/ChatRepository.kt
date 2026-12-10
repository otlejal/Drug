package com.example.hellocompose.chat

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

/** Сохранённый шаг агентного запуска для истории. */
data class MessageStep(
    val kind: String,
    val title: String,
    val detail: String,
    val args: String,
    val durationMs: Long,
    val ok: Boolean,
    val links: List<String> = emptyList()
)

data class ChatMessage(
    val role: String,          // "user" | "assistant"
    val text: String,
    val imagePath: String?,    // relative path inside filesDir/images
    val ts: Long,
    /** Шаги агента, которые привели к этому ответу. */
    val steps: List<MessageStep> = emptyList(),
    /** DONE | BUDGET | FAILED | CANCELLED. */
    val traceStatus: String = "DONE",
    /** HTML-карточка, созданная агентом. */
    val htmlPath: String? = null,
    val htmlTitle: String = "",
    /** Агент попросил открыть карточку на весь экран. */
    val htmlExpanded: Boolean = false,
    /** Приложенный PDF/TXT. */
    val documentId: String? = null,
    val documentName: String = "",
    /** Короткая устная версия ответа (инструмент speak). */
    val voiceText: String = "",
    /** Токены и время генерации модели для ответа. */
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val generationMs: Long = 0L
)

data class Branch(
    val id: String,
    val title: String,
    val createdAt: Long,
    val messages: List<ChatMessage>,
    /** Сводка старой части диалога (для длинной памяти агента). */
    val summary: String = "",
    /** Всё до этого времени уже вошло в сводку. */
    val summaryUpToTs: Long = 0L,
    /** Своя модель для этой ветки; пусто — глобальная из настроек. */
    val providerId: String = "",
    val model: String = "",
    /** Пресет мастер-промпта для этой ветки; пусто — основной из настроек. */
    val promptPresetId: String = ""
)

/**
 * File-backed conversation store. Each voice request creates a new branch;
 * the chat screen can also create branches manually and attach images.
 */
object ChatRepository {

    private const val FILE_NAME = "conversations.json"

    private lateinit var file: File
    private val lock = Any()

    private val _branches = MutableStateFlow<List<Branch>>(emptyList())
    val branches: StateFlow<List<Branch>> = _branches.asStateFlow()

    /** Branch currently open in the UI; voice requests append here instead of creating a new one. */
    val activeBranchId = MutableStateFlow<String?>(null)

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _branches.value = load()
            initialized = true
        }
    }

    /** Перечитать ветки после импорта резервной копии. */
    fun reload(context: Context) {
        synchronized(lock) {
            file = File(context.filesDir, FILE_NAME)
            val reloaded = load()
            _branches.value = reloaded
            initialized = true
            val active = activeBranchId.value
            if (reloaded.none { it.id == active }) {
                activeBranchId.value = reloaded.firstOrNull()?.id
            }
        }
    }

    fun branch(id: String): Branch? = _branches.value.firstOrNull { it.id == id }

    /**
     * Контекст для агента: сводка + последние реплики, которые в неё ещё не вошли.
     */
    data class History(
        val summary: String,
        val messages: List<Pair<String, String>>
    )

    fun history(branchId: String, limit: Int = 20): History {
        val branch = branch(branchId) ?: return History("", emptyList())
        val recent = branch.messages
            .filter { it.ts > branch.summaryUpToTs }
            .takeLast(limit)
        return History(
            branch.summary,
            recent.map { message ->
                val document = message.documentId?.let { id ->
                    "\n[Приложен документ «${message.documentName}» id=$id]"
                }.orEmpty()
                message.role to (message.text + document)
            }
        )
    }

    fun setSummary(branchId: String, summary: String, upToTs: Long) {
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id == branchId) {
                    branch.copy(summary = summary, summaryUpToTs = upToTs)
                } else {
                    branch
                }
            }
            persist()
        }
    }

    /** Выбор модели для конкретной ветки; пустые значения — глобальная модель. */
    fun setModel(branchId: String, providerId: String, model: String) {
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id == branchId) {
                    branch.copy(providerId = providerId, model = model)
                } else {
                    branch
                }
            }
            persist()
        }
    }

    /** Выбор мастер-промпта для ветки; пусто — основной пресет из настроек. */
    fun setPromptPreset(branchId: String, presetId: String) {
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id == branchId) branch.copy(promptPresetId = presetId) else branch
            }
            persist()
        }
    }

    fun createBranch(firstText: String, promptPresetId: String = ""): Branch {
        val branch = Branch(
            id = UUID.randomUUID().toString(),
            title = firstText.take(60).ifBlank { "Новая ветка" },
            createdAt = System.currentTimeMillis(),
            messages = emptyList(),
            promptPresetId = promptPresetId
        )
        synchronized(lock) {
            _branches.value = listOf(branch) + _branches.value
            persist()
        }
        return branch
    }

    fun addMessage(
        branchId: String,
        role: String,
        text: String,
        imagePath: String? = null,
        steps: List<MessageStep> = emptyList(),
        traceStatus: String = "DONE",
        /** false — не переименовывать пустую ветку по первому сообщению. */
        autoTitle: Boolean = true,
        htmlPath: String? = null,
        htmlTitle: String = "",
        htmlExpanded: Boolean = false,
        documentId: String? = null,
        documentName: String = "",
        voiceText: String = "",
        promptTokens: Int = 0,
        completionTokens: Int = 0,
        generationMs: Long = 0L
    ): Long {
        val ts = System.currentTimeMillis()
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id != branchId) branch
                else {
                    val newTitle = if (
                        autoTitle && branch.messages.isEmpty() &&
                        role == "user" && text.isNotBlank()
                    ) {
                        text.take(60)
                    } else branch.title
                    branch.copy(
                        title = newTitle,
                        messages = branch.messages + ChatMessage(
                            role = role,
                            text = text,
                            imagePath = imagePath,
                            ts = ts,
                            steps = steps,
                            traceStatus = traceStatus,
                            htmlPath = htmlPath,
                            htmlTitle = htmlTitle,
                            htmlExpanded = htmlExpanded,
                            documentId = documentId,
                            documentName = documentName,
                            voiceText = voiceText,
                            promptTokens = promptTokens,
                            completionTokens = completionTokens,
                            generationMs = generationMs
                        )
                    )
                }
            }
            persist()
        }
        return ts
    }

    fun deleteMessage(branchId: String, ts: Long) {
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id != branchId) branch
                else branch.copy(messages = branch.messages.filterNot { it.ts == ts })
            }
            persist()
        }
    }

    fun updateMessage(branchId: String, ts: Long, newText: String) {
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id != branchId) branch
                else branch.copy(
                    messages = branch.messages.map { message ->
                        if (message.ts == ts) message.copy(text = newText) else message
                    }
                )
            }
            persist()
        }
    }

    /** Сбрасывает флаг авторазворота после первого показа. */
    fun setHtmlExpanded(branchId: String, ts: Long, expanded: Boolean) {
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id != branchId) branch
                else branch.copy(
                    messages = branch.messages.map { message ->
                        if (message.ts == ts) {
                            message.copy(htmlExpanded = expanded)
                        } else {
                            message
                        }
                    }
                )
            }
            persist()
        }
    }

    fun deleteMessagesAfter(branchId: String, ts: Long) {
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id != branchId) branch
                else branch.copy(messages = branch.messages.filterNot { it.ts > ts })
            }
            persist()
        }
    }

    fun renameBranch(branchId: String, title: String) {
        if (title.isBlank()) return
        synchronized(lock) {
            _branches.value = _branches.value.map { branch ->
                if (branch.id == branchId) branch.copy(title = title.take(80)) else branch
            }
            persist()
        }
    }

    /** Voice pipeline: one request = one new branch with question and answer. */
    fun addExchange(
        question: String,
        answer: String,
        imagePath: String? = null,
        steps: List<MessageStep> = emptyList(),
        traceStatus: String = "DONE",
        htmlPath: String? = null,
        htmlTitle: String = "",
        htmlExpanded: Boolean = false,
        voiceText: String = "",
        promptTokens: Int = 0,
        completionTokens: Int = 0,
        generationMs: Long = 0L
    ): Branch {
        val active = activeBranchId.value
        val targetId = if (active != null && branch(active) != null) {
            active
        } else {
            createBranch(question).id
        }
        addMessage(targetId, "user", question, imagePath)
        addMessage(
            targetId,
            "assistant",
            answer,
            null,
            steps,
            traceStatus,
            htmlPath = htmlPath,
            htmlTitle = htmlTitle,
            htmlExpanded = htmlExpanded,
            voiceText = voiceText,
            promptTokens = promptTokens,
            completionTokens = completionTokens,
            generationMs = generationMs
        )
        return branch(targetId) ?: createBranch(question)
    }

    fun deleteBranch(id: String) {
        synchronized(lock) {
            _branches.value = _branches.value.filterNot { it.id == id }
            persist()
        }
        ChatDrafts.clear(id)
        ChatDrafts.clearLastBranch(id)
    }

    private fun persist() {
        runCatching {
            val array = JSONArray()
            _branches.value.forEach { branch ->
                val messages = JSONArray()
                branch.messages.forEach { message ->
                    val stepArray = JSONArray()
                    message.steps.forEach { step ->
                        stepArray.put(
                            JSONObject()
                                .put("kind", step.kind)
                                .put("title", step.title)
                                .put("detail", step.detail)
                                .put("args", step.args)
                                .put("durationMs", step.durationMs)
                                .put("ok", step.ok)
                                .put(
                                    "links",
                                    JSONArray().apply { step.links.forEach { put(it) } }
                                )
                        )
                    }
                    messages.put(
                        JSONObject()
                            .put("role", message.role)
                            .put("text", message.text)
                            .put("image", message.imagePath)
                            .put("ts", message.ts)
                            .put("steps", stepArray)
                            .put("traceStatus", message.traceStatus)
                            .put("htmlPath", message.htmlPath)
                            .put("htmlTitle", message.htmlTitle)
                            .put("htmlExpanded", message.htmlExpanded)
                            .put("documentId", message.documentId)
                            .put("documentName", message.documentName)
                            .put("voiceText", message.voiceText)
                    .put("promptTokens", message.promptTokens)
                    .put("completionTokens", message.completionTokens)
                    .put("generationMs", message.generationMs)
                    )
                }
                array.put(
                    JSONObject()
                        .put("id", branch.id)
                        .put("title", branch.title)
                        .put("createdAt", branch.createdAt)
                        .put("messages", messages)
                        .put("summary", branch.summary)
                        .put("summaryUpTo", branch.summaryUpToTs)
                        .put("providerId", branch.providerId)
                        .put("model", branch.model)
                        .put("promptPresetId", branch.promptPresetId)
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save conversations") }
    }

    private fun load(): List<Branch> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val messagesArray = obj.optJSONArray("messages") ?: JSONArray()
                    val messages = buildList {
                        for (j in 0 until messagesArray.length()) {
                            val m = messagesArray.getJSONObject(j)
                            val stepArray = m.optJSONArray("steps") ?: JSONArray()
                            val steps = buildList {
                                for (k in 0 until stepArray.length()) {
                                    val step = stepArray.getJSONObject(k)
                                    add(
                                        MessageStep(
                                            kind = step.optString("kind", "TOOL"),
                                            title = step.optString("title", ""),
                                            detail = step.optString("detail", ""),
                                            args = step.optString("args", ""),
                                            durationMs = step.optLong("durationMs", 0L),
                                            ok = step.optBoolean("ok", true),
                                            links = buildList {
                                                val links = step.optJSONArray("links") ?: JSONArray()
                                                for (l in 0 until links.length()) {
                                                    links.optString(l).takeIf { it.isNotBlank() }
                                                        ?.let { add(it) }
                                                }
                                            }
                                        )
                                    )
                                }
                            }
                            add(
                                ChatMessage(
                                    role = m.optString("role", "user"),
                                    text = m.optString("text", ""),
                                    imagePath = m.optString("image", "").ifBlank { null },
                                    ts = m.optLong("ts", 0),
                                    steps = steps,
                                    traceStatus = m.optString("traceStatus", "DONE"),
                                    htmlPath = m.optString("htmlPath", "").ifBlank { null },
                                    htmlTitle = m.optString("htmlTitle", ""),
                                    htmlExpanded = m.optBoolean("htmlExpanded", false),
                                    documentId = m.optString("documentId", "").ifBlank { null },
                                    documentName = m.optString("documentName", ""),
                                    voiceText = m.optString("voiceText", ""),
                                    promptTokens = m.optInt("promptTokens", 0),
                                    completionTokens = m.optInt("completionTokens", 0),
                                    generationMs = m.optLong("generationMs", 0L)
                                )
                            )
                        }
                    }
                    add(
                        Branch(
                            id = obj.optString("id"),
                            title = obj.optString("title", "Ветка"),
                            createdAt = obj.optLong("createdAt", 0),
                            messages = messages,
                            summary = obj.optString("summary", ""),
                            summaryUpToTs = obj.optLong("summaryUpTo", 0L),
                            providerId = obj.optString("providerId"),
                            model = obj.optString("model"),
                            promptPresetId = obj.optString("promptPresetId")
                        )
                    )
                }
            }
        }.onFailure {
            Timber.e(it, "Cannot load conversations")
        }.getOrDefault(emptyList())
    }
}
