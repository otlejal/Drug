package com.example.hellocompose.voice

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Установка отдельного движка «Друг · Голос» из нашего репозитория.
 *
 * Сам синтез нельзя «докачать» как модель: Android требует установленный APK
 * со службой TTS. Поэтому движок скачивается и ставится системным установщиком,
 * а голоса внутри него — уже обычные скачиваемые файлы.
 */
object VoiceEngineInstaller {

    private const val TAG = "VoiceEngine"
    const val PACKAGE = "com.example.hellocompose.voice"
    const val SETTINGS_ACTIVITY = "com.example.hellocompose.voice.SettingsActivity"
    const val VERSION_NAME = "1.0"

    private const val APK_URL =
        "https://github.com/otlejal/Drug/raw/main/dist/DrugVoice-1.0.apk"
    private const val APK_FILE = "DrugVoice-1.0.apk"
    private const val SHA256 = "A540CBE873B47144996AE3A1E7920F7B9B076A70A0183ADE59506AC49305CF57"
    private const val MAX_MB = 120
    private const val MAX_ATTEMPTS = 4

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    fun isInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE, 0)
    }.isSuccess

    /** Открывает настройки движка (модели и удаление голосов). */
    fun openSettings(context: Context) {
        val direct = Intent()
            .setClassName(PACKAGE, SETTINGS_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(direct) }
            .onFailure {
                Timber.w(it, "Cannot open voice engine settings")
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$PACKAGE")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
    }

    /**
     * Скачивает APK движка в `files/downloads` и проверяет SHA-256.
     *
     * Прерванная загрузка продолжается с `.part` по `Range`, а не начинается
     * заново: файл переживает закрытие приложения и очистку кэша.
     */
    suspend fun download(context: Context, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "downloads").apply { mkdirs() }
            val target = File(dir, APK_FILE)
            val part = File(dir, "$APK_FILE.part")

            if (target.isFile) {
                if (SHA256 != "PENDING" && sha256(target).equals(SHA256, ignoreCase = true)) {
                    return@withContext target
                }
                target.delete()
            }

            var lastError: IOException? = null
            for (attempt in 0 until MAX_ATTEMPTS) {
                try {
                    val resumedFrom = downloadOnce(part, onProgress)
                    if (part.length() > MAX_MB * 1024L * 1024L) {
                        part.delete()
                        error("Файл движка больше $MAX_MB МБ")
                    }
                    if (SHA256 != "PENDING") {
                        val actual = sha256(part)
                        if (!actual.equals(SHA256, ignoreCase = true)) {
                            android.util.Log.w(
                                TAG,
                                "Hash mismatch after resume from $resumedFrom: $actual"
                            )
                            part.delete()
                            if (resumedFrom > 0) {
                                // Докачанный файл оказался битым — качаем целиком.
                                continue
                            }
                            error("Хеш движка не совпал")
                        }
                    }
                    android.util.Log.i(
                        TAG,
                        "Downloaded ${part.length()} bytes from offset $resumedFrom"
                    )
                    target.delete()
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                    onProgress(100)
                    return@withContext target
                } catch (e: IOException) {
                    lastError = e
                    android.util.Log.w(TAG, "Attempt ${attempt + 1} failed: ${e.message}")
                    if (attempt < MAX_ATTEMPTS - 1) {
                        Thread.sleep(1_000L * (attempt + 1))
                    }
                }
            }
            throw lastError ?: IOException("Не удалось скачать движок")
        }

    private fun downloadOnce(part: File, onProgress: (Int) -> Unit): Long {
        val existing = if (part.isFile) part.length() else 0L
        val start = if (existing > MAX_MB * 1024L * 1024L) {
            part.delete()
            0L
        } else {
            existing
        }
        if (start > 0) android.util.Log.i(TAG, "Resuming engine download from $start")
        val request = Request.Builder()
            .url(APK_URL)
            .apply { if (start > 0) header("Range", "bytes=$start-") }
            .build()

        http.newCall(request).execute().use { response ->
            if (response.code == 416 && start > 0) {
                part.delete()
                throw IOException("Диапазон не совпал, качаю заново")
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} при скачивании движка")
            }
            val body = response.body ?: throw IOException("Пустое тело ответа")
            val declared = body.contentLength()
            if (declared > MAX_MB * 1024L * 1024L) {
                throw IOException("Файл движка больше $MAX_MB МБ")
            }
            val append = response.code == 206 && start > 0
            val contentRange = response.header("Content-Range")
            if (append && contentRange != null && !contentRange.startsWith("bytes $start-")) {
                part.delete()
                throw IOException("Неожиданный Content-Range: $contentRange")
            }
            if (!append && part.exists()) part.delete()
            val already = if (append) start else 0L
            val total = if (declared > 0) already + declared else -1L
            body.byteStream().use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var written = already
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (written > MAX_MB * 1024L * 1024L) {
                            throw IllegalStateException("Файл движка больше $MAX_MB МБ")
                        }
                        if (total > 0) {
                            onProgress(((written * 100) / total).toInt().coerceIn(0, 99))
                        }
                    }
                }
            }
            return already
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
