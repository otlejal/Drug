package com.example.hellocompose.update

import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Загрузка `latest.json` и APK. Не зависит от Android: контекст и папка
 * передаются снаружи, поэтому логику можно проверять JVM-тестами.
 */
class UpdateChecker(
    private val client: OkHttpClient = defaultClient(),
    private val manifestUrl: String = DEFAULT_MANIFEST_URL,
    private val fallbackManifestUrl: String = FALLBACK_MANIFEST_URL,
    private val urlValidator: (String) -> Boolean = UpdateInfo::isAllowedUrl
) {

    /**
     * Возвращает описание последней сборки или null, если не удалось прочитать.
     *
     * Основной источник — GitHub API: он отдаёт ветку без задержки CDN.
     * Если API недоступен (лимит запросов, сеть), пробуем raw-ссылку.
     */
    fun fetch(): UpdateInfo? {
        fetchFrom(manifestUrl, "application/vnd.github.raw")?.let { return it }
        if (fallbackManifestUrl.isBlank()) return null
        return fetchFrom(fallbackManifestUrl, "application/json")
    }

    private fun fetchFrom(url: String, accept: String): UpdateInfo? {
        if (url.isBlank()) return null
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .header("Accept", accept)
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                if (body.length > MAX_MANIFEST_CHARS) return null
                UpdateInfo.parse(body)
            }
        }.getOrNull()
    }

    /**
     * Скачивает APK в [dest], проверяет размер и SHA-256.
     * [onProgress] получает значение 0..1.
     *
     * Прерванная загрузка не начинается заново: недокачанный файл лежит рядом
     * с `dest` как `.part`, следующий запрос идёт с `Range: bytes=N-`.
     * Внутри одного вызова есть несколько автоповторов.
     */
    fun download(
        info: UpdateInfo,
        dest: File,
        onProgress: (Float) -> Unit = {}
    ): File {
        require(urlValidator(info.apkUrl)) { "недопустимый адрес обновления" }
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")

        // Уже скачано и цело — не тратим трафик.
        if (dest.isFile) {
            if (DownloadResume.isComplete(dest.length(), info.sizeBytes) &&
                sha256(dest).equals(info.sha256, ignoreCase = true)
            ) {
                onProgress(1f)
                return dest
            }
            dest.delete()
        }

        var lastError: IOException? = null
        repeat(MAX_DOWNLOAD_ATTEMPTS) { attempt ->
            try {
                downloadOnce(info, part, onProgress)
                if (part.length() != info.sizeBytes) {
                    part.delete()
                    error("размер файла не совпал")
                }
                if (!sha256(part).equals(info.sha256, ignoreCase = true)) {
                    part.delete()
                    error("контрольная сумма не совпала")
                }
                dest.delete()
                if (!part.renameTo(dest)) {
                    part.copyTo(dest, overwrite = true)
                    part.delete()
                }
                onProgress(1f)
                return dest
            } catch (e: IOException) {
                lastError = e
                Timber.w(e, "Update download attempt %d failed", attempt + 1)
                if (attempt < MAX_DOWNLOAD_ATTEMPTS - 1) {
                    Thread.sleep(RETRY_DELAYS_MS[attempt])
                }
            }
        }
        throw lastError ?: IOException("не удалось скачать обновление")
    }

    private fun downloadOnce(info: UpdateInfo, part: File, onProgress: (Float) -> Unit) {
        val existing = DownloadResume.startOffset(part.length(), info.sizeBytes)
        if (existing == 0L && part.exists()) part.delete()
        if (existing > 0) {
            Timber.i("Resuming update download from %d bytes", existing)
            onProgress(DownloadResume.percent(existing, info.sizeBytes) / 100f)
        }

        val request = Request.Builder()
            .url(info.apkUrl)
            .header("Accept", "application/vnd.android.package-archive")
            .apply { if (existing > 0) header("Range", "bytes=$existing-") }
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 416 && existing > 0) {
                part.delete()
                throw IOException("диапазон не совпал, качаю заново")
            }
            if (!response.isSuccessful) throw IOException("сервер вернул HTTP ${response.code}")
            val body = response.body ?: throw IOException("пустой ответ")
            val declared = body.contentLength()
            if (declared > UpdateInfo.MAX_APK_BYTES) throw IOException("файл слишком большой")

            val append = response.code == 206 && existing > 0
            if (!append && part.exists()) part.delete()
            val already = if (append) existing else 0L

            body.byteStream().use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = already
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        total += read
                        if (total > UpdateInfo.MAX_APK_BYTES) throw IOException("файл слишком большой")
                        val percent = DownloadResume.percent(total, info.sizeBytes)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val DEFAULT_MANIFEST_URL =
            "https://api.github.com/repos/otlejal/Drug/contents/dist/latest.json?ref=main"
        const val FALLBACK_MANIFEST_URL =
            "https://raw.githubusercontent.com/otlejal/Drug/main/dist/latest.json"

        private const val MAX_MANIFEST_CHARS = 64_000
        private const val MAX_DOWNLOAD_ATTEMPTS = 4
        private val RETRY_DELAYS_MS = longArrayOf(1_000, 3_000, 8_000)

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.MINUTES)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
