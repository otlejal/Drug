package com.example.hellocompose.phone

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.documentfile.provider.DocumentFile
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File

/** Понятная ошибка доступа к файлам телефона. */
class PhoneFilesException(message: String) : Exception(message)

/**
 * Доступ к файлам пользователя:
 *  - SAF: пользователь выбирает папку, приложение получает постоянный доступ только к ней;
 *  - «Все файлы» (Android 11+): специальное разрешение на всё общее хранилище.
 * Без root, но второе требует ручного включения в системных настройках.
 */
object PhoneFiles {

    private const val PREFS = "phone_files"
    private const val KEY_TREE = "tree_uri"
    private const val MAX_READ_BYTES = 2L * 1024 * 1024
    private const val MAX_WRITE_BYTES = 5L * 1024 * 1024
    private const val MAX_LIST = 300
    private const val MAX_STATS_FILES = 5_000
    private const val MAX_STATS_DEPTH = 5

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences

    private enum class Mode { NONE, SAF, ALL_FILES }

    data class Entry(
        val name: String,
        val path: String,
        val isDirectory: Boolean,
        val size: Long
    )

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun treeUri(): Uri? = prefs.getString(KEY_TREE, null)
        ?.let { runCatching { Uri.parse(it) }.getOrNull() }

    fun hasSafAccess(): Boolean {
        if (!::appContext.isInitialized) return false
        val uri = treeUri() ?: return false
        return runCatching {
            appContext.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission
            }
        }.getOrDefault(false)
    }

    /** «Все файлы»: специальное разрешение Android 11+. */
    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()

    fun hasAccess(): Boolean = hasSafAccess() || hasAllFilesAccess()

    /** Открывает системный экран «Доступ ко всем файлам». */
    fun openAllFilesSettings(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        val appIntent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        runCatching { context.startActivity(appIntent) }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }.onFailure { Timber.w(it, "Cannot open all-files settings") }
        }
    }

    private fun mode(): Mode = when {
        hasAllFilesAccess() -> Mode.ALL_FILES
        hasSafAccess() -> Mode.SAF
        else -> Mode.NONE
    }

    fun displayName(): String = when (mode()) {
        Mode.ALL_FILES -> "Всё хранилище"
        Mode.SAF -> {
            val uri = treeUri()
            val name = uri?.let { runCatching { DocumentFile.fromTreeUri(appContext, it)?.name }.getOrNull() }
            name?.takeIf { it.isNotBlank() } ?: uri?.lastPathSegment ?: "Выбранная папка"
        }
        Mode.NONE -> "Папка не выбрана"
    }

    fun setTree(uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.onFailure { Timber.w(it, "Cannot persist tree permission") }
        prefs.edit().putString(KEY_TREE, uri.toString()).apply()
    }

    fun clear() {
        runCatching {
            treeUri()?.let { uri ->
                appContext.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        prefs.edit().remove(KEY_TREE).apply()
    }

    fun list(relativePath: String): List<Entry> = when (mode()) {
        Mode.SAF -> listSaf(relativePath)
        Mode.ALL_FILES -> listFiles(relativePath)
        Mode.NONE -> throw noAccess()
    }

    data class FolderStats(
        val bytes: Long,
        val files: Int,
        /** Достигнут лимит обхода: размер и число файлов могут быть больше. */
        val capped: Boolean
    )

    /** Размер выбранной папки и число файлов. Обход ограничен, чтобы не зависнуть. */
    fun folderStats(relativePath: String = ""): FolderStats = when (mode()) {
        Mode.SAF -> statsSaf(relativePath)
        Mode.ALL_FILES -> statsFiles(relativePath)
        Mode.NONE -> throw noAccess()
    }

    private fun statsSaf(relativePath: String): FolderStats {
        val root = resolveDirectory(relativePath)
        var bytes = 0L
        var files = 0
        var capped = false
        val queue = java.util.ArrayDeque<Pair<DocumentFile, Int>>()
        queue.add(root to 0)
        while (queue.isNotEmpty() && !capped) {
            val (dir, depth) = queue.removeFirst()
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            for (child in children) {
                if (files >= MAX_STATS_FILES) {
                    capped = true
                    break
                }
                if (child.isDirectory) {
                    if (depth < MAX_STATS_DEPTH) queue.add(child to depth + 1)
                } else if (child.isFile) {
                    bytes += child.length()
                    files += 1
                }
            }
        }
        return FolderStats(bytes, files, capped)
    }

    private fun statsFiles(relativePath: String): FolderStats {
        val root = resolveFile(relativePath)
        var bytes = 0L
        var files = 0
        var capped = false
        val queue = java.util.ArrayDeque<Pair<File, Int>>()
        queue.add(root to 0)
        while (queue.isNotEmpty() && !capped) {
            val (dir, depth) = queue.removeFirst()
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            for (child in children) {
                if (files >= MAX_STATS_FILES) {
                    capped = true
                    break
                }
                if (child.isDirectory) {
                    if (depth < MAX_STATS_DEPTH) queue.add(child to depth + 1)
                } else if (child.isFile) {
                    bytes += child.length()
                    files += 1
                }
            }
        }
        return FolderStats(bytes, files, capped)
    }

    private fun listSaf(relativePath: String): List<Entry> {
        val dir = resolveDirectory(relativePath)
        val entries = runCatching { dir.listFiles() }
            .getOrElse { throw PhoneFilesException("Не удалось прочитать папку: ${it.message}") }
            .sortedWith(compareByDescending<DocumentFile> { it.isDirectory }.thenBy { it.name.orEmpty() })
            .take(MAX_LIST)
            .mapNotNull { file ->
                val name = file.name ?: return@mapNotNull null
                Entry(
                    name = name,
                    path = joinPath(relativePath, name),
                    isDirectory = file.isDirectory,
                    size = if (file.isFile) file.length() else 0L
                )
            }
        return entries
    }

    fun read(relativePath: String, maxChars: Int = 20_000): String = when (mode()) {
        Mode.SAF -> readSaf(relativePath, maxChars)
        Mode.ALL_FILES -> readFile(relativePath, maxChars)
        Mode.NONE -> throw noAccess()
    }

    private fun readSaf(relativePath: String, maxChars: Int): String {
        val path = splitPath(relativePath) ?: throw PhoneFilesException("Некорректный путь")
        if (path.isEmpty()) throw PhoneFilesException("Укажите файл")
        val dir = resolveDirectory(path.dropLast(1).joinToString("/"))
        val name = path.last()
        val file = dir.findFile(name) ?: throw PhoneFilesException("Файл не найден: $relativePath")
        if (!file.isFile) throw PhoneFilesException("Это папка, а не файл: $relativePath")
        if (file.length() > MAX_READ_BYTES) {
            throw PhoneFilesException("Файл больше 2 МБ — откройте его в другом приложении")
        }
        val bytes = runCatching {
            appContext.contentResolver.openInputStream(file.uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (out.size() < MAX_READ_BYTES) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: throw PhoneFilesException("Нет доступа к файлу")
        }.getOrElse {
            if (it is PhoneFilesException) throw it
            throw PhoneFilesException("Не удалось прочитать файл: ${it.message}")
        }
        if (bytes.any { it == 0.toByte() }) {
            throw PhoneFilesException("Похоже на бинарный файл — текст не читается")
        }
        return String(bytes, Charsets.UTF_8).take(maxChars)
    }

    /** Пишет текст в файл, создавая папки. Возвращает путь и размер. */
    fun write(relativePath: String, content: String): Pair<String, Long> = when (mode()) {
        Mode.SAF -> writeSaf(relativePath, content)
        Mode.ALL_FILES -> writeFile(relativePath, content)
        Mode.NONE -> throw noAccess()
    }

    private fun writeSaf(relativePath: String, content: String): Pair<String, Long> {
        val parts = splitPath(relativePath) ?: throw PhoneFilesException("Некорректный путь")
        if (parts.isEmpty()) throw PhoneFilesException("Укажите имя файла")
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_WRITE_BYTES) {
            throw PhoneFilesException("Файл больше 5 МБ — запись отменена")
        }
        var dir = rootDirectory()
        for (part in parts.dropLast(1)) {
            val existing = dir.findFile(part)
            dir = when {
                existing == null -> dir.createDirectory(part)
                    ?: throw PhoneFilesException("Не удалось создать папку: $part")
                existing.isDirectory -> existing
                else -> throw PhoneFilesException("На пути файл, а не папка: $part")
            }
        }
        val name = parts.last()
        val existing = dir.findFile(name)
        val file = when {
            existing == null -> dir.createFile(mimeFor(name), name)
                ?: throw PhoneFilesException("Не удалось создать файл: $name")
            existing.isFile -> existing
            else -> throw PhoneFilesException("Это папка, а не файл: $name")
        }
        runCatching {
            appContext.contentResolver.openOutputStream(file.uri, "wt")?.use { out ->
                out.write(bytes)
            } ?: throw PhoneFilesException("Нет доступа для записи")
        }.getOrElse {
            if (it is PhoneFilesException) throw it
            throw PhoneFilesException("Не удалось записать файл: ${it.message}")
        }
        return joinPath(parts.dropLast(1).joinToString("/"), name) to bytes.size.toLong()
    }

    /** Удаляет только файлы: папки удалять запрещено. */
    fun delete(relativePath: String) = when (mode()) {
        Mode.SAF -> deleteSaf(relativePath)
        Mode.ALL_FILES -> deleteFile(relativePath)
        Mode.NONE -> throw noAccess()
    }

    private fun deleteSaf(relativePath: String) {
        val path = splitPath(relativePath) ?: throw PhoneFilesException("Некорректный путь")
        if (path.isEmpty()) throw PhoneFilesException("Укажите файл")
        val dir = resolveDirectory(path.dropLast(1).joinToString("/"))
        val file = dir.findFile(path.last()) ?: throw PhoneFilesException("Файл не найден")
        if (file.isDirectory) {
            throw PhoneFilesException("Удалять папки нельзя — удаляйте файлы по одному")
        }
        if (!file.delete()) throw PhoneFilesException("Не удалось удалить файл")
    }

    private fun noAccess(): PhoneFilesException = PhoneFilesException(
        "Нет доступа к файлам. Настройки → Безопасность → Файлы телефона: выберите папку " +
            "или включите «Доступ ко всем файлам»."
    )

    private fun storageRoot(): File = Environment.getExternalStorageDirectory()

    /** Файл внутри общего хранилища; выход за корень запрещён. */
    private fun resolveFile(relativePath: String): File {
        val parts = splitPath(relativePath) ?: throw PhoneFilesException("Некорректный путь")
        val root = runCatching { storageRoot().canonicalFile }.getOrElse { throw noAccess() }
        var file = root
        for (part in parts) file = File(file, part)
        val canonical = runCatching { file.canonicalFile }
            .getOrElse { throw PhoneFilesException("Некорректный путь") }
        val rootPath = root.path
        if (canonical != root && !canonical.path.startsWith(rootPath + File.separator)) {
            throw PhoneFilesException("Путь выходит за пределы хранилища")
        }
        return canonical
    }

    private fun listFiles(relativePath: String): List<Entry> {
        val dir = resolveFile(relativePath)
        if (!dir.exists()) throw PhoneFilesException("Папка не найдена: $relativePath")
        if (!dir.isDirectory) throw PhoneFilesException("Это файл, а не папка: $relativePath")
        val children = dir.listFiles()
            ?: throw PhoneFilesException("Не удалось прочитать папку")
        return children
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name })
            .take(MAX_LIST)
            .map {
                Entry(
                    name = it.name,
                    path = joinPath(relativePath, it.name),
                    isDirectory = it.isDirectory,
                    size = if (it.isFile) it.length() else 0L
                )
            }
    }

    private fun readFile(relativePath: String, maxChars: Int): String {
        val file = resolveFile(relativePath)
        if (!file.exists()) throw PhoneFilesException("Файл не найден: $relativePath")
        if (!file.isFile) throw PhoneFilesException("Это папка, а не файл: $relativePath")
        if (file.length() > MAX_READ_BYTES) {
            throw PhoneFilesException("Файл больше 2 МБ — откройте его в другом приложении")
        }
        val bytes = runCatching { file.readBytes() }
            .getOrElse { throw PhoneFilesException("Не удалось прочитать файл: ${it.message}") }
        if (bytes.any { it == 0.toByte() }) {
            throw PhoneFilesException("Похоже на бинарный файл — текст не читается")
        }
        return String(bytes, Charsets.UTF_8).take(maxChars)
    }

    private fun writeFile(relativePath: String, content: String): Pair<String, Long> {
        val parts = splitPath(relativePath) ?: throw PhoneFilesException("Некорректный путь")
        if (parts.isEmpty()) throw PhoneFilesException("Укажите имя файла")
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_WRITE_BYTES) {
            throw PhoneFilesException("Файл больше 5 МБ — запись отменена")
        }
        val file = resolveFile(relativePath)
        runCatching {
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }.getOrElse {
            throw PhoneFilesException("Не удалось записать файл: ${it.message}")
        }
        return joinPath(parts.dropLast(1).joinToString("/"), parts.last()) to bytes.size.toLong()
    }

    private fun deleteFile(relativePath: String) {
        val file = resolveFile(relativePath)
        if (!file.exists()) throw PhoneFilesException("Файл не найден: $relativePath")
        if (file.isDirectory) {
            throw PhoneFilesException("Удалять папки нельзя — удаляйте файлы по одному")
        }
        if (!file.delete()) throw PhoneFilesException("Не удалось удалить файл")
    }

    private fun rootDirectory(): DocumentFile {
        if (!hasSafAccess()) throw noAccess()
        val uri = treeUri() ?: throw noAccess()
        return DocumentFile.fromTreeUri(appContext, uri)
            ?: throw PhoneFilesException("Не удалось открыть выбранную папку")
    }

    private fun resolveDirectory(relativePath: String): DocumentFile {
        var dir = rootDirectory()
        val parts = splitPath(relativePath) ?: throw PhoneFilesException("Некорректный путь")
        for (part in parts) {
            val next = dir.findFile(part)
                ?: throw PhoneFilesException("Папка не найдена: $part")
            if (!next.isDirectory) throw PhoneFilesException("Это файл, а не папка: $part")
            dir = next
        }
        return dir
    }

    /** null — путь некорректный; пустой список — корень выбранной папки. */
    internal fun splitPath(path: String): List<String>? {
        val clean = path.trim().replace('\\', '/').trimStart('/')
        if (clean.isEmpty()) return emptyList()
        val parts = clean.split('/').filter { it.isNotBlank() }
        if (parts.size > 32) return null
        if (parts.any { it == "." || it == ".." }) return null
        if (parts.any { it.length > 200 }) return null
        return parts
    }

    internal fun joinPath(parent: String, name: String): String {
        val cleanParent = parent.trim().trim('/')
        return if (cleanParent.isEmpty()) name else "$cleanParent/$name"
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "txt", "md", "log", "csv", "json", "xml", "yaml", "yml", "kt", "java", "js", "py",
        "html", "css", "sh", "ini", "conf" -> "text/plain"
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
}
