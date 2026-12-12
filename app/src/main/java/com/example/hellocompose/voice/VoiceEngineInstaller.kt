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

    const val PACKAGE = "com.example.hellocompose.voice"
    const val SETTINGS_ACTIVITY = "com.example.hellocompose.voice.SettingsActivity"
    const val VERSION_NAME = "1.0"

    private const val APK_URL =
        "https://github.com/otlejal/Drug/raw/main/dist/DrugVoice-1.0.apk"
    private const val APK_FILE = "DrugVoice-1.0.apk"
    private const val SHA256 = "A540CBE873B47144996AE3A1E7920F7B9B076A70A0183ADE59506AC49305CF57"
    private const val MAX_MB = 120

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

    /** Скачивает APK движка в cache/updates и проверяет SHA-256. */
    suspend fun download(context: Context, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, APK_FILE)
            val part = File(dir, "$APK_FILE.part")
            if (target.isFile && sha256(target) == SHA256) return@withContext target

            target.delete()
            part.delete()
            val request = Request.Builder().url(APK_URL).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} при скачивании движка")
                }
                val body = response.body ?: throw IOException("Пустое тело ответа")
                val total = body.contentLength()
                if (total > MAX_MB * 1024L * 1024L) {
                    throw IOException("Файл движка больше $MAX_MB МБ")
                }
                body.byteStream().use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var written = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            if (total > 0) {
                                onProgress(((written * 100) / total).toInt().coerceIn(0, 99))
                            }
                        }
                    }
                }
            }
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            val actual = sha256(target)
            if (SHA256 != "PENDING" && actual != SHA256) {
                target.delete()
                throw IOException("Хеш движка не совпал")
            }
            onProgress(100)
            target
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
