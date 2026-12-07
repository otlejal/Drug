package com.example.hellocompose.skills

import com.example.hellocompose.phone.PhoneFiles
import com.example.hellocompose.phone.PhoneFilesException
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private fun phoneSchema(required: List<String>, props: JSONObject.() -> Unit = {}): JSONObject =
    JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply(props))
        put("required", JSONArray().apply { required.forEach { put(it) } })
    }

private fun phoneString(description: String) =
    JSONObject().put("type", "string").put("description", description)

private fun phoneError(e: Exception): String =
    "Ошибка доступа к файлам: ${e.message ?: "неизвестная ошибка"}"

/** Список файлов в папке, которую пользователь открыл приложению. */
class ListPhoneFilesSkill : Skill {
    override val name = "list_phone_files"
    override val category = "Файлы"
    override val description =
        "Показать файлы и папки в выбранной пользователем папке телефона. " +
            "Путь — относительно выбранной папки, пусто — её корень."
    override val parameters = phoneSchema(emptyList()) {
        put("path", phoneString("Относительный путь к папке, необязательно"))
    }

    override fun execute(args: JSONObject): String {
        val path = args.optString("path").trim()
        return try {
            val entries = PhoneFiles.list(path)
            if (entries.isEmpty()) return "Папка пуста."
            buildString {
                append("Файлы телефона (${PhoneFiles.displayName()}):\n")
                entries.take(100).forEach { entry ->
                    append("- ").append(entry.path)
                    if (entry.isDirectory) append("/")
                    else append(" · ").append(formatSize(entry.size))
                    append("\n")
                }
            }.trimEnd()
        } catch (e: PhoneFilesException) {
            phoneError(e)
        } catch (e: Exception) {
            phoneError(e)
        }
    }
}

/** Чтение текстового файла из папки телефона. */
class ReadPhoneFileSkill : Skill {
    override val name = "read_phone_file"
    override val category = "Файлы"
    override val description =
        "Прочитать текстовый файл из выбранной папки телефона. Путь относительный, " +
            "до 2 МБ и 20 000 символов."
    override val parameters = phoneSchema(listOf("path")) {
        put("path", phoneString("Относительный путь к файлу"))
    }

    override fun execute(args: JSONObject): String {
        val path = args.optString("path").trim()
        if (path.isEmpty()) return "Укажите путь к файлу."
        return try {
            PhoneFiles.read(path)
        } catch (e: PhoneFilesException) {
            phoneError(e)
        } catch (e: Exception) {
            phoneError(e)
        }
    }
}

/** Запись текстового файла в папку телефона (с подтверждением в настройках). */
class WritePhoneFileSkill : Skill {
    override val name = "write_phone_file"
    override val category = "Файлы"
    override val description =
        "Записать текстовый файл в выбранную папку телефона. Путь включает имя файла, " +
            "промежуточные папки создаются. До 5 МБ. Может перезаписать существующий файл."
    override val parameters = phoneSchema(listOf("path", "content")) {
        put("path", phoneString("Относительный путь, например Documents/report.md"))
        put("content", phoneString("Текст файла"))
    }

    override fun execute(args: JSONObject): String {
        val path = args.optString("path").trim()
        if (path.isEmpty()) return "Укажите путь к файлу."
        return try {
            val (saved, size) = PhoneFiles.write(path, args.optString("content"))
            "Файл записан: $saved (${formatSize(size)})."
        } catch (e: PhoneFilesException) {
            phoneError(e)
        } catch (e: Exception) {
            phoneError(e)
        }
    }
}

/** Удаление файла из папки телефона (только файлы). */
class DeletePhoneFileSkill : Skill {
    override val name = "delete_phone_file"
    override val category = "Файлы"
    override val description =
        "Удалить файл из выбранной папки телефона. Папки не удаляются. " +
            "Требует подтверждения, если оно включено в настройках безопасности."
    override val parameters = phoneSchema(listOf("path")) {
        put("path", phoneString("Относительный путь к файлу"))
    }

    override fun execute(args: JSONObject): String {
        val path = args.optString("path").trim()
        if (path.isEmpty()) return "Укажите путь к файлу."
        return try {
            PhoneFiles.delete(path)
            "Файл удалён: $path"
        } catch (e: PhoneFilesException) {
            phoneError(e)
        } catch (e: Exception) {
            phoneError(e)
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format(Locale.US, "%.1f МБ", bytes / 1024.0 / 1024.0)
}
