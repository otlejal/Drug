package com.example.hellocompose.model

import android.content.Context
import com.example.hellocompose.speech.SpeechModel
import com.example.hellocompose.speech.SpeechModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Downloads and unpacks Vosk models into filesDir/models/<id>.
 *
 * Загрузка возобновляемая: недокачанный файл лежит в filesDir/downloads с
 * расширением `.part`, при следующем запуске запрос идёт с `Range: bytes=N-`.
 * Внутри одной попытки есть несколько ретраев, поэтому короткий обрыв сети не
 * роняет загрузку.
 */
class ModelInstaller(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun modelsRoot(): File = File(context.filesDir, "models")

    fun modelDir(id: String): File = File(modelsRoot(), id)

    private fun downloadsRoot(): File = File(context.filesDir, "downloads").apply { mkdirs() }

    private fun archiveFile(model: SpeechModel): File {
        val extension = if (model.isSevenZip) ".7z" else ".zip"
        return File(downloadsRoot(), "${model.id}$extension")
    }

    private fun unpackDir(model: SpeechModel): File =
        File(downloadsRoot(), "${model.id}-files")

    fun isReady(id: String): Boolean {
        val dir = modelDir(id)
        return dir.isDirectory && (
            File(dir, "am").isDirectory ||
                File(dir, "conf").isDirectory ||
                File(dir, "graph").isDirectory
            )
    }

    fun installedIds(): Set<String> =
        SpeechModels.ALL.map { it.id }.filter { isReady(it) }.toSet()

    /** Старый single-model layout: files/vosk-model-ru -> files/models/small-ru-0.22 */
    fun migrateLegacy() {
        val legacy = File(context.filesDir, "vosk-model-ru")
        val target = modelDir(SpeechModels.DEFAULT_ID)
        if (legacy.isDirectory && !target.exists()) {
            modelsRoot().mkdirs()
            if (legacy.renameTo(target)) {
                Timber.i("Migrated legacy model to %s", target.absolutePath)
            } else {
                legacy.copyRecursively(target, overwrite = true)
                legacy.deleteRecursively()
            }
        }
    }

    suspend fun download(model: SpeechModel, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            migrateLegacy()
            if (model.isFileBased) {
                installFromFiles(model, onProgress)
            } else {
                installFromArchive(model, onProgress)
            }
        }

    private fun installFromFiles(model: SpeechModel, onProgress: (Int) -> Unit): File {
        val unpackDir = unpackDir(model).apply { mkdirs() }
        var installed = false
        try {
            val base = model.fileBaseUrl!!.trimEnd('/')
            val approxTotal = model.approxMb.coerceAtLeast(1) * 1024L * 1024L
            var completed = model.files.count { File(unpackDir, it).isFile }
            var completedBytes = model.files.sumOf { path ->
                File(unpackDir, path).takeIf { it.isFile }?.length() ?: 0L
            }
            var lastPercent = -1
            fun report(bytes: Long) {
                val percent = ((bytes * 100) / approxTotal).toInt().coerceIn(0, 99)
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            report(completedBytes)
            model.files.forEachIndexed { index, path ->
                val target = File(unpackDir, path)
                if (!target.isFile) {
                    target.parentFile?.mkdirs()
                    downloadFile("$base/$path", target) { written, _ ->
                        report(completedBytes + written)
                    }
                    completed++
                    completedBytes += target.length()
                    Timber.d("Downloaded %s (%d/%d)", path, completed, model.files.size)
                    report(completedBytes)
                }
            }
            val target = modelDir(model.id)
            target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!unpackDir.renameTo(target)) {
                unpackDir.copyRecursively(target, overwrite = true)
            }
            installed = true
            Timber.i("Model %s installed to %s", model.id, target.absolutePath)
            onProgress(100)
            return target
        } finally {
            // Успешную папку уже перенесли; недокачанную оставляем для продолжения.
            if (installed) unpackDir.deleteRecursively()
        }
    }

    private fun installFromArchive(model: SpeechModel, onProgress: (Int) -> Unit): File {
        val archive = archiveFile(model)
        val part = File(archive.parentFile, archive.name + ".part")
        val unpackDir = File(downloadsRoot(), "${model.id}-unpack")
        unpackDir.deleteRecursively()
        unpackDir.mkdirs()
        var installed = false

        try {
            if (!archive.isFile) {
                if (part.isFile && part.length() > 0) {
                    Timber.i("Resuming model %s from %d bytes", model.id, part.length())
                }
                var lastPercent = -1
                downloadFile(model.url, archive) { written, total ->
                    if (total != null && total > 0) {
                        val percent = ((written * 100) / total).toInt().coerceIn(0, 99)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent)
                        }
                    }
                }
            }
            onProgress(99)
            try {
                if (model.isSevenZip) extract7z(archive, unpackDir) else extractZip(archive, unpackDir)
            } catch (e: Exception) {
                // Битая или недокачанная версия архива: следующий раз скачаем заново.
                archive.delete()
                throw e
            }

            val root = unpackDir.listFiles()?.firstOrNull { it.isDirectory }
                ?: run {
                    archive.delete()
                    throw IOException("В архиве нет папки модели")
                }

            val target = modelDir(model.id)
            target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!root.renameTo(target)) {
                root.copyRecursively(target, overwrite = true)
            }
            installed = true
            Timber.i("Model %s installed to %s", model.id, target.absolutePath)
            archive.delete()
            onProgress(100)
            return target
        } finally {
            // Битой архив хранить смысла нет; недокачанный .part остаётся.
            if (unpackDir.exists()) unpackDir.deleteRecursively()
            if (installed) archive.delete()
        }
    }

    /**
     * Скачивает файл в [target], продолжая с `.part`, если он уже есть.
     * Повторяет попытку при сетевой ошибке; при фатальной — оставляет `.part`.
     */
    private fun downloadFile(url: String, target: File, onProgress: (Long, Long?) -> Unit) {
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, target.name + ".part")
        if (target.isFile && target.length() > 0) return
        if (target.isFile) target.delete()

        var lastError: IOException? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                downloadOnce(url, part, onProgress)
                if (part.isFile) {
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                }
                return
            } catch (e: IOException) {
                lastError = e
                Timber.w(e, "Download attempt %d failed for %s", attempt + 1, url)
                if (attempt < MAX_ATTEMPTS - 1) {
                    Thread.sleep(RETRY_DELAYS_MS[attempt])
                }
            }
        }
        throw lastError ?: IOException("Не удалось скачать $url")
    }

    private fun downloadOnce(url: String, part: File, onProgress: (Long, Long?) -> Unit) {
        val existing = if (part.isFile) part.length() else 0L
        val request = Request.Builder()
            .url(url)
            .apply { if (existing > 0) header("Range", "bytes=$existing-") }
            .build()

        http.newCall(request).execute().use { response ->
            if (response.code == 416 && existing > 0) {
                // Сервер больше не отдаёт этот диапазон: начинаем файл заново.
                part.delete()
                throw IOException("Диапазон не совпал, скачиваю заново")
            }
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} при скачивании модели")
            val body = response.body ?: throw IOException("Пустое тело ответа")

            val append = response.code == 206 && existing > 0
            if (!append && part.exists()) part.delete()
            val already = if (append) existing else 0L
            val total = when {
                body.contentLength() > 0 -> already + body.contentLength()
                else -> -1L
            }
            body.byteStream().use { input ->
                part.outputStream(append = append).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var written = already
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        onProgress(written, total.takeIf { it > 0 })
                    }
                }
            }
        }
    }

    private fun File.outputStream(append: Boolean): java.io.OutputStream =
        java.io.FileOutputStream(this, append)

    private fun extractZip(archive: File, dest: File) {
        ZipInputStream(archive.inputStream().buffered()).use { input ->
            var entry = input.nextEntry
            val destPath = dest.canonicalPath
            while (entry != null) {
                val target = safeTarget(dest, destPath, entry.name)
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out -> input.copyTo(out) }
                }
                input.closeEntry()
                entry = input.nextEntry
            }
        }
    }

    private fun extract7z(archive: File, dest: File) {
        SevenZFile(archive).use { sevenZ ->
            val destPath = dest.canonicalPath
            var entry = sevenZ.nextEntry
            while (entry != null) {
                val target = safeTarget(dest, destPath, entry.name)
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val read = sevenZ.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                entry = sevenZ.nextEntry
            }
        }
    }

    private fun safeTarget(dest: File, destPath: String, name: String): File {
        val target = File(dest, name)
        if (!target.canonicalPath.startsWith(destPath + File.separator)) {
            throw IOException("Небезопасный путь в архиве: $name")
        }
        return target
    }

    companion object {
        private const val BUFFER_SIZE = 128 * 1024
        private const val MAX_ATTEMPTS = 4
        private val RETRY_DELAYS_MS = longArrayOf(1_000, 3_000, 8_000)
    }
}
