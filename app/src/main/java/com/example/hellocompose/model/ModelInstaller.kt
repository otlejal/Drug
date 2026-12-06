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
 * Supports .zip and .7z archives; each archive must contain one top-level folder.
 */
class ModelInstaller(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    fun modelsRoot(): File = File(context.filesDir, "models")

    fun modelDir(id: String): File = File(modelsRoot(), id)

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

    /** Old single-model layout: files/vosk-model-ru -> files/models/small-ru-0.22 */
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
        val unpackDir = File(context.cacheDir, "model-files")
        unpackDir.deleteRecursively()
        unpackDir.mkdirs()
        try {
            val base = model.fileBaseUrl!!.trimEnd('/')
            model.files.forEachIndexed { index, path ->
                val target = File(unpackDir, path)
                target.parentFile?.mkdirs()
                downloadTo("$base/$path", target)
                Timber.d("Downloaded %s (%d/%d)", path, index + 1, model.files.size)
                onProgress(((index + 1) * 100) / model.files.size)
            }
            val target = modelDir(model.id)
            target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!unpackDir.renameTo(target)) {
                unpackDir.copyRecursively(target, overwrite = true)
            }
            Timber.i("Model %s installed to %s", model.id, target.absolutePath)
            onProgress(100)
            return target
        } finally {
            unpackDir.deleteRecursively()
        }
    }

    private fun installFromArchive(model: SpeechModel, onProgress: (Int) -> Unit): File {
        val extension = if (model.isSevenZip) ".7z" else ".zip"
        val archive = File(context.cacheDir, "model-download$extension")
        val unpackDir = File(context.cacheDir, "model-unpack")
        unpackDir.deleteRecursively()
        unpackDir.mkdirs()

        try {
            downloadFile(model.url, archive, onProgress)
            if (model.isSevenZip) extract7z(archive, unpackDir) else extractZip(archive, unpackDir)

            val root = unpackDir.listFiles()?.firstOrNull { it.isDirectory }
                ?: throw IOException("В архиве нет папки модели")

            val target = modelDir(model.id)
            target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!root.renameTo(target)) {
                root.copyRecursively(target, overwrite = true)
            }
            Timber.i("Model %s installed to %s", model.id, target.absolutePath)
            onProgress(100)
            return target
        } finally {
            archive.delete()
            unpackDir.deleteRecursively()
        }
    }

    private fun downloadTo(url: String, target: File) {
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} для $url")
            val body = response.body ?: throw IOException("Пустое тело ответа")
            body.byteStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output, 128 * 1024) }
            }
        }
    }

    private fun downloadFile(url: String, target: File, onProgress: (Int) -> Unit) {
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} при скачивании модели")
            val body = response.body ?: throw IOException("Пустое тело ответа")
            val total = body.contentLength()
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var written = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        }
    }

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
                        val buffer = ByteArray(128 * 1024)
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
}
