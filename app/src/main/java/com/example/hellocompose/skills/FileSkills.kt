package com.example.hellocompose.skills

import android.content.Context
import org.json.JSONObject
import timber.log.Timber
import java.io.File

/**
 * App-private sandbox for files the AI writes.
 * No root: everything lives in filesDir/sandbox.
 */
object Sandbox {

    /** Ограничения, чтобы агент не забил диск и не перезаписал файл молча. */
    const val MAX_FILE_BYTES = 5L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 20L * 1024 * 1024
    const val MAX_FILES = 200
    const val MAX_READ_BYTES = 2L * 1024 * 1024

    private var dir: File? = null

    fun init(context: Context) {
        if (dir != null) return
        dir = File(context.filesDir, "sandbox").apply { mkdirs() }
    }

    fun root(): File = dir ?: throw IllegalStateException("Sandbox not initialized")

    fun resolve(name: String): File {
        val safe = name.replace('\\', '/').split('/').last()
            .replace("..", "_")
            .ifBlank { "file.txt" }
        return File(root(), safe)
    }

    /** Свободное имя: file.txt → file (2).txt, чтобы не терять старый файл. */
    fun uniqueFile(name: String): File {
        val base = resolve(name)
        if (!base.exists()) return base
        val stem = base.name.substringBeforeLast('.', base.name)
        val ext = base.name.substringAfterLast('.', "").takeIf { it.isNotEmpty() }
        for (index in 2..999) {
            val candidate = File(root(), if (ext == null) "$stem ($index)" else "$stem ($index).$ext")
            if (!candidate.exists()) return candidate
        }
        return File(root(), "${System.currentTimeMillis()}-${base.name}")
    }

    fun totalBytes(): Long = root().listFiles()?.sumOf { it.length() } ?: 0L

    /** null — можно писать; иначе текст ошибки. */
    fun limitError(bytes: Long): String? {
        if (bytes > MAX_FILE_BYTES) {
            return "Ошибка: файл больше ${MAX_FILE_BYTES / (1024 * 1024)} МБ"
        }
        val files = root().listFiles()?.size ?: 0
        if (files >= MAX_FILES) return "Ошибка: в песочнице уже $MAX_FILES файлов"
        if (totalBytes() + bytes > MAX_TOTAL_BYTES) {
            return "Ошибка: песочница заполнена (лимит ${MAX_TOTAL_BYTES / (1024 * 1024)} МБ)"
        }
        return null
    }

    fun list(): List<File> = root().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes Б"
        bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
        else -> String.format(java.util.Locale.US, "%.1f МБ", bytes / 1024.0 / 1024.0)
    }
}

class WriteFileSkill : Skill {
    override val name = "write_file"
    override val category = "Файлы"
    override val description =
        "Сохранить текстовый файл в песочнице приложения и показать его пользователю. " +
            "Лимит: 5 МБ на файл и 20 МБ на всю песочницу. Существующий файл не перезаписывается — " +
            "создаётся копия с номером."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put(
            "properties",
            JSONObject()
                .put("name", JSONObject().put("type", "string").put("description", "Имя файла"))
                .put("content", JSONObject().put("type", "string").put("description", "Содержимое"))
        )
        put("required", org.json.JSONArray().put("name").put("content"))
    }

    override fun execute(args: JSONObject): String {
        val name = args.optString("name").ifBlank { "note.txt" }
        val content = args.optString("content")
        val bytes = content.toByteArray(Charsets.UTF_8)
        Sandbox.limitError(bytes.size.toLong())?.let { return it }
        val file = Sandbox.uniqueFile(name)
        file.writeBytes(bytes)
        Timber.i("Sandbox file written: %s (%d bytes)", file.absolutePath, bytes.size)
        return "Файл сохранён: ${file.name} (${Sandbox.formatSize(bytes.size.toLong())})"
    }
}

class ListFilesSkill : Skill {
    override val name = "list_files"
    override val category = "Файлы"
    override val description = "Показать файлы в песочнице приложения с размерами."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject())
    }

    override fun execute(args: JSONObject): String {
        val files = Sandbox.list()
        return if (files.isEmpty()) "Файлов нет."
        else files.take(50).joinToString("; ") { "${it.name} (${Sandbox.formatSize(it.length())})" }
    }
}

class ReadFileSkill : Skill {
    override val name = "read_file"
    override val category = "Файлы"
    override val description =
        "Прочитать текстовый файл из песочницы. До 2 МБ; для больших PDF/TXT используйте read_document."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put(
            "properties",
            JSONObject().put("name", JSONObject().put("type", "string").put("description", "Имя файла"))
        )
        put("required", org.json.JSONArray().put("name"))
    }

    override fun execute(args: JSONObject): String {
        val name = args.optString("name")
        val file = Sandbox.resolve(name)
        if (!file.exists()) return "Файл не найден: $name"
        if (file.length() > Sandbox.MAX_READ_BYTES) {
            return "Ошибка: файл больше 2 МБ — прочитайте его как документ (read_document)."
        }
        return file.readText().take(20_000)
    }
}
