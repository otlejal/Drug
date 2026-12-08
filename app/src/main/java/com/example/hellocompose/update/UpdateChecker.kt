package com.example.hellocompose.update

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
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
     */
    fun download(
        info: UpdateInfo,
        dest: File,
        onProgress: (Float) -> Unit = {}
    ): File {
        require(urlValidator(info.apkUrl)) { "недопустимый адрес обновления" }
        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()

        val request = Request.Builder()
            .url(info.apkUrl)
            .header("Accept", "application/vnd.android.package-archive")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("сервер вернул HTTP ${response.code}")
            val body = response.body ?: error("пустой ответ")
            val declared = body.contentLength()
            if (declared > UpdateInfo.MAX_APK_BYTES) error("файл слишком большой")

            body.byteStream().use { input ->
                dest.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        total += read
                        if (total > UpdateInfo.MAX_APK_BYTES) error("файл слишком большой")
                        val percent = ((total * 100) / info.sizeBytes)
                            .toInt()
                            .coerceIn(0, 100)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
        }

        if (dest.length() != info.sizeBytes) {
            dest.delete()
            error("размер файла не совпал")
        }
        val actual = sha256(dest)
        if (!actual.equals(info.sha256, ignoreCase = true)) {
            dest.delete()
            error("контрольная сумма не совпала")
        }
        onProgress(1f)
        return dest
    }

    companion object {
        const val DEFAULT_MANIFEST_URL =
            "https://api.github.com/repos/otlejal/Drug/contents/dist/latest.json?ref=main"
        const val FALLBACK_MANIFEST_URL =
            "https://raw.githubusercontent.com/otlejal/Drug/main/dist/latest.json"

        private const val MAX_MANIFEST_CHARS = 64_000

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
