package com.example.hellocompose.voice

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Скачивание, распаковка и удаление голосов в `filesDir/voice-models/<id>`.
 *
 * Загрузка с докачкой: недокачанный файл лежит в `filesDir/voice-downloads`
 * с расширением `.part`, следующий запрос идёт с `Range: bytes=N-`.
 */
class ModelStore(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun root(): File = File(context.filesDir, "voice-models").apply { mkdirs() }

    fun dir(id: String): File = File(root(), id)

    fun onnxFile(id: String): File? = dir(id).listFiles()
        ?.filter { it.isFile && it.name.endsWith(".onnx") }
        ?.maxByOrNull { it.length() }

    fun isInstalled(id: String): Boolean {
        val modelDir = dir(id)
        return modelDir.isDirectory &&
            File(modelDir, "tokens.txt").isFile &&
            File(modelDir, "espeak-ng-data").isDirectory &&
            onnxFile(id) != null
    }

    fun installed(): List<VoiceModel> = VoiceModels.ALL.filter { isInstalled(it.id) }

    fun installedMb(): Long =
        installed().sumOf { model -> dir(model.id).walkTopDown().filter { it.isFile }.sumOf { it.length() } } /
            (1024 * 1024)

    fun delete(id: String): Boolean {
        val ok = dir(id).deleteRecursively()
        Timber.i("Voice model %s deleted: %s", id, ok)
        return ok
    }

    suspend fun install(model: VoiceModel, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val downloads = File(context.filesDir, "voice-downloads").apply { mkdirs() }
            val archive = File(downloads, "${model.id}.tar.bz2")
            val part = File(downloads, "${model.id}.tar.bz2.part")
            val unpack = File(downloads, "${model.id}-unpack").apply {
                deleteRecursively()
                mkdirs()
            }
            var installed = false
            try {
                if (!archive.isFile || archive.length() == 0L) {
                    download(model.url, archive, part) { bytes, total ->
                        if (total != null && total > 0) {
                            onProgress(((bytes * 100) / total).toInt().coerceIn(0, 98))
                        }
                    }
                }
                onProgress(99)
                extractTarBz2(archive, unpack)
                val source = unpack.listFiles()?.firstOrNull { it.isDirectory } ?: unpack
                val target = dir(model.id)
                target.deleteRecursively()
                target.parentFile?.mkdirs()
                if (!source.renameTo(target)) {
                    source.copyRecursively(target, overwrite = true)
                    source.deleteRecursively()
                }
                installed = true
                archive.delete()
                onProgress(100)
                Timber.i("Voice model %s installed to %s", model.id, target.absolutePath)
                target
            } finally {
                if (unpack.exists()) unpack.deleteRecursively()
                if (installed) {
                    archive.delete()
                    part.delete()
                }
            }
        }

    private fun download(
        url: String,
        target: File,
        part: File,
        onProgress: (Long, Long?) -> Unit
    ) {
        var lastError: IOException? = null
        repeat(4) { attempt ->
            try {
                downloadOnce(url, part, onProgress)
                if (part.isFile) {
                    target.delete()
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                }
                return
            } catch (e: IOException) {
                lastError = e
                Timber.w(e, "Voice download attempt %d failed: %s", attempt + 1, url)
                if (attempt < 3) Thread.sleep(1_000L * (attempt + 1))
            }
        }
        throw lastError ?: IOException("Не удалось скачать голос")
    }

    private fun downloadOnce(url: String, part: File, onProgress: (Long, Long?) -> Unit) {
        val existing = if (part.isFile) part.length() else 0L
        val request = Request.Builder()
            .url(url)
            .apply { if (existing > 0) header("Range", "bytes=$existing-") }
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 416 && existing > 0) {
                part.delete()
                throw IOException("Диапазон не совпал, качаю заново")
            }
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} при скачивании голоса")
            val body = response.body ?: throw IOException("Пустое тело ответа")
            val append = response.code == 206 && existing > 0
            if (!append && part.exists()) part.delete()
            val already = if (append) existing else 0L
            val total = if (body.contentLength() > 0) already + body.contentLength() else -1L
            body.byteStream().use { input ->
                part.outputStream(append = append).use { output ->
                    val buffer = ByteArray(128 * 1024)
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

    private fun extractTarBz2(archive: File, dest: File) {
        val destPath = dest.canonicalPath
        BZip2CompressorInputStream(BufferedInputStream(archive.inputStream()), true).use { bz ->
            TarArchiveInputStream(bz).use { tar ->
                var entry = tar.nextEntry
                while (entry != null) {
                    val target = File(dest, entry.name)
                    if (!target.canonicalPath.startsWith(destPath + File.separator)) {
                        throw IOException("Небезопасный путь в архиве: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { out -> tar.copyTo(out) }
                    }
                    entry = tar.nextEntry
                }
            }
        }
    }
}
