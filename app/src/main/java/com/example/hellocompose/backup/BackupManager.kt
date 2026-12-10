package com.example.hellocompose.backup

import android.content.Context
import com.example.hellocompose.chat.ChatDrafts
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.prompts.PromptPresetStore
import com.example.hellocompose.runs.RunRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Резервная копия заметок/задач, диалогов и журнала запусков.
 *
 * Формат — один JSON-файл. Импорт заменяет текущие данные после подтверждения
 * в UI; репозитории перечитывают файлы без перезапуска приложения.
 */
object BackupManager {

    const val FORMAT = "drug-backup"
    const val VERSION = 1

    data class Counts(
        val notes: Int,
        val tasks: Int,
        val branches: Int,
        val messages: Int,
        val runs: Int
    )

    data class Backup(
        val notes: JSONObject,
        val conversations: JSONArray,
        val runs: JSONObject,
        val exportedAt: Long,
        val counts: Counts,
        /** Пользовательские мастер-промпты; в старых бэкапах отсутствуют. */
        val prompts: JSONArray = JSONArray()
    )

    fun export(context: Context): String {
        val notes = readObject(File(context.filesDir, "notes.json"))
            ?: JSONObject().put("tasks", JSONArray()).put("notes", JSONArray())
        val conversations = readArray(File(context.filesDir, "conversations.json"))
            ?: JSONArray()
        val runs = readObject(File(context.filesDir, "runs.json"))
            ?: JSONObject().put("runs", JSONArray())
        val prompts = readArray(File(context.filesDir, "prompt_presets.json"))
            ?: JSONArray()
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("exportedAt", System.currentTimeMillis())
            .put("notes", notes)
            .put("conversations", conversations)
            .put("runs", runs)
            .put("prompts", prompts)
            .toString(2)
    }

    fun parse(raw: String): Backup? = runCatching {
        val root = JSONObject(raw)
        if (root.optString("format") != FORMAT) return null
        if (root.optInt("version", 0) > VERSION) return null
        val notes = root.optJSONObject("notes") ?: return null
        val conversations = root.optJSONArray("conversations") ?: return null
        val runs = root.optJSONObject("runs") ?: return null
        if (notes.optJSONArray("tasks") == null || notes.optJSONArray("notes") == null) return null
        if (runs.optJSONArray("runs") == null) return null
        for (i in 0 until conversations.length()) {
            if (conversations.optJSONObject(i) == null) return null
        }
        Backup(
            notes = notes,
            conversations = conversations,
            runs = runs,
            exportedAt = root.optLong("exportedAt", 0L),
            counts = counts(notes, conversations, runs),
            prompts = root.optJSONArray("prompts") ?: JSONArray()
        )
    }.getOrNull()

    fun restore(context: Context, backup: Backup) {
        File(context.filesDir, "notes.json").writeText(backup.notes.toString())
        File(context.filesDir, "conversations.json").writeText(backup.conversations.toString())
        File(context.filesDir, "runs.json").writeText(backup.runs.toString())
        if (backup.prompts.length() > 0) {
            File(context.filesDir, "prompt_presets.json").writeText(backup.prompts.toString())
            PromptPresetStore.reload(context)
        }
        NotesRepository.reload(context)
        ChatRepository.reload(context)
        RunRepository.reload(context)
        ChatRepository.branches.value.firstOrNull()?.let { ChatDrafts.setLastBranch(it.id) }
    }

    fun describe(counts: Counts): String = buildString {
        append("Заметок: ${counts.notes}, задач: ${counts.tasks}\n")
        append("Веток: ${counts.branches}, сообщений: ${counts.messages}\n")
        append("Запусков: ${counts.runs}")
    }

    private fun counts(
        notes: JSONObject,
        conversations: JSONArray,
        runs: JSONObject
    ): Counts {
        val tasks = notes.optJSONArray("tasks")?.length() ?: 0
        val notesCount = notes.optJSONArray("notes")?.length() ?: 0
        var messages = 0
        for (i in 0 until conversations.length()) {
            messages += conversations.optJSONObject(i)
                ?.optJSONArray("messages")?.length() ?: 0
        }
        return Counts(
            notes = notesCount,
            tasks = tasks,
            branches = conversations.length(),
            messages = messages,
            runs = runs.optJSONArray("runs")?.length() ?: 0
        )
    }

    private fun readObject(file: File): JSONObject? =
        runCatching { if (file.exists()) JSONObject(file.readText()) else null }.getOrNull()

    private fun readArray(file: File): JSONArray? =
        runCatching { if (file.exists()) JSONArray(file.readText()) else null }.getOrNull()
}
