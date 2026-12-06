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

    fun list(): List<File> = root().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
}

class WriteFileSkill : Skill {
    override val name = "write_file"
    override val category = "Файлы"
    override val description =
        "Сохранить текстовый файл в песочнице приложения и показать его пользователю."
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
        val file = Sandbox.resolve(name)
        file.writeText(content)
        Timber.i("Sandbox file written: %s", file.absolutePath)
        return "Файл сохранён: ${file.name}"
    }
}

class ListFilesSkill : Skill {
    override val name = "list_files"
    override val category = "Файлы"
    override val description = "Показать файлы в песочнице приложения."
    override val parameters = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject())
    }

    override fun execute(args: JSONObject): String {
        val files = Sandbox.list()
        return if (files.isEmpty()) "Файлов нет."
        else files.take(20).joinToString("; ") { it.name }
    }
}

class ReadFileSkill : Skill {
    override val name = "read_file"
    override val category = "Файлы"
    override val description = "Прочитать текстовый файл из песочницы."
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
        return file.readText().take(20_000)
    }
}
