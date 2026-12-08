package com.example.hellocompose.update

import org.json.JSONObject

/**
 * Описание опубликованной сборки из `dist/latest.json` в репозитории.
 *
 * Файл создаётся скриптом `scripts/latest.ps1` и лежит рядом с APK. Приложение
 * сравнивает [versionCode] со своим и, если он больше, предлагает скачать APK
 * по [apkUrl] и проверяет его по [sha256].
 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val publishedAt: String = "",
    val notes: String = ""
) {
    fun isNewerThan(currentVersionCode: Int): Boolean = versionCode > currentVersionCode

    fun toJson(): String = JSONObject().apply {
        put("versionCode", versionCode)
        put("versionName", versionName)
        put("apkUrl", apkUrl)
        put("sha256", sha256)
        put("sizeBytes", sizeBytes)
        put("publishedAt", publishedAt)
        put("notes", notes)
    }.toString()

    companion object {
        /** Больше 250 МБ обновление быть не может — защита от подмены. */
        const val MAX_APK_BYTES: Long = 250L * 1024 * 1024

        private val SHA256 = Regex("^[0-9a-fA-F]{64}$")
        private val ALLOWED_HOSTS = listOf(
            "github.com",
            "raw.githubusercontent.com",
            "objects.githubusercontent.com",
            "media.githubusercontent.com"
        )

        fun parse(raw: String): UpdateInfo? {
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
            val code = json.optInt("versionCode", 0)
            val name = json.optString("versionName").trim()
            val url = json.optString("apkUrl").trim()
            val sha = json.optString("sha256").trim()
            val size = json.optLong("sizeBytes", 0L)
            if (code <= 0 || name.isBlank()) return null
            if (size <= 0 || size > MAX_APK_BYTES) return null
            if (!isAllowedUrl(url)) return null
            if (!SHA256.matches(sha)) return null
            return UpdateInfo(
                versionCode = code,
                versionName = name,
                apkUrl = url,
                sha256 = sha.lowercase(),
                sizeBytes = size,
                publishedAt = json.optString("publishedAt").trim(),
                notes = json.optString("notes").trim()
            )
        }

        /** Скачиваем только по HTTPS и только с GitHub. */
        fun isAllowedUrl(url: String): Boolean {
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            return ALLOWED_HOSTS.any { allowed -> host == allowed || host.endsWith(".$allowed") }
        }
    }
}
