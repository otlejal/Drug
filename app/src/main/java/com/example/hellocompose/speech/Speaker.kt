package com.example.hellocompose.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.IOException
import java.util.Locale
import java.util.UUID

/**
 * Обёртка над системным TextToSpeech (ru-RU) с выбором движка.
 *
 * Пустой [engine] — системный движок по умолчанию. Движок можно поменять на
 * лету через [setEngine]: старый освобождается, новый инициализируется в фоне.
 */
class Speaker(context: Context, engine: String = "") {

    private val appContext = context.applicationContext

    /** TTS voice name from settings; applied lazily before speaking. */
    @Volatile
    var preferredVoice: String? = null

    /** Route speech through SCO (Bluetooth headset/watch) instead of the phone speaker. */
    @Volatile
    var useVoiceCommunication: Boolean = false

    @Volatile
    private var engineName: String = engine

    @Volatile
    private var tts: TextToSpeech = build(engine)

    private var appliedVoice: String? = null
    private var appliedCommunication: Boolean? = null

    private var ready = CompletableDeferred<Boolean>()
    private var utteranceDone: CompletableDeferred<Unit>? = null

    @Volatile
    private var stopRequested = false

    private fun build(name: String): TextToSpeech {
        val ref = arrayOfNulls<TextToSpeech>(1)
        fun create(enginePackage: String?): TextToSpeech =
            TextToSpeech(
                appContext,
                TextToSpeech.OnInitListener { status -> onInit(ref[0], status) },
                enginePackage
            )

        val created = runCatching { create(name.ifBlank { null }) }
            .getOrElse {
                Timber.w(it, "TTS engine %s unavailable, falling back to default", name)
                create(null)
            }
        ref[0] = created
        return created
    }

    private fun onInit(instance: TextToSpeech?, status: Int) {
        // Пока движок инициализировался, его могли заменить — старый ответ игнорируем.
        if (instance == null || instance !== tts) return
        val ok = status == TextToSpeech.SUCCESS
        if (ok) {
            val ru = Locale("ru", "RU")
            val result = instance.setLanguage(ru)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Timber.w("ru-RU TTS not available, falling back to default locale")
                instance.setLanguage(Locale.getDefault())
            }
            instance.setSpeechRate(1.0f)
            instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    utteranceDone?.complete(Unit)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    utteranceDone?.completeExceptionally(IOException("TTS error"))
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    utteranceDone?.completeExceptionally(IOException("TTS error $errorCode"))
                }
            })
        } else {
            Timber.e("TextToSpeech init failed: %d", status)
        }
        if (!ready.isCompleted) ready.complete(ok)
    }

    /**
     * Переключает движок синтеза. Повторный вызов с тем же именем ничего не делает.
     * Голос сбрасывается: имена голосов у разных движков не совпадают.
     */
    @Synchronized
    fun setEngine(name: String) {
        if (name == engineName) return
        engineName = name
        appliedVoice = null
        appliedCommunication = null
        stopRequested = true
        val previous = tts
        ready = CompletableDeferred()
        tts = build(name)
        runCatching {
            previous.stop()
            previous.shutdown()
        }
        Timber.i("TTS engine switched to %s", name.ifBlank { "default" })
    }

    /**
     * Озвучивает текст. При [chunked] режет его на предложения: первое звучит,
     * пока синтезируется остальное, — ответ начинается раньше.
     */
    suspend fun speak(text: String, chunked: Boolean = true) {
        if (!ready.await()) {
            Timber.w("TTS not ready, skipping speech")
            return
        }
        val engine = tts
        applyPreferredVoice(engine)
        applyAudioRoute(engine)
        stopRequested = false
        val chunks = if (chunked) SpeechChunks.split(text) else listOf(text)
        if (chunks.isEmpty()) return
        try {
            for ((index, chunk) in chunks.withIndex()) {
                if (stopRequested) break
                val done = CompletableDeferred<Unit>()
                utteranceDone = done
                val result = engine.speak(
                    chunk,
                    if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                    null,
                    UUID.randomUUID().toString()
                )
                if (result != TextToSpeech.SUCCESS) {
                    Timber.w("TTS speak failed: %d", result)
                    break
                }
                val finished = withTimeoutOrNull(60_000) { done.await() }
                if (finished == null) {
                    Timber.w("TTS timeout, continuing")
                    break
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "TTS interrupted")
        } finally {
            utteranceDone = null
        }
    }

    fun stop() {
        stopRequested = true
        runCatching { tts.stop() }
        utteranceDone?.complete(Unit)
    }

    private fun applyAudioRoute(engine: TextToSpeech) {
        val desired = useVoiceCommunication
        if (appliedCommunication == desired) return
        runCatching {
            engine.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(
                        if (desired) android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION
                        else android.media.AudioAttributes.USAGE_MEDIA
                    )
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            appliedCommunication = desired
            Timber.i("TTS route: %s", if (desired) "voice communication (BT)" else "media")
        }.onFailure { Timber.w(it, "Cannot set TTS audio attributes") }
    }

    private fun applyPreferredVoice(engine: TextToSpeech) {
        val name = preferredVoice
        if (name == appliedVoice) return
        if (name.isNullOrBlank()) {
            runCatching { engine.defaultVoice?.let { engine.voice = it } }
                .onSuccess {
                    appliedVoice = null
                    Timber.i("TTS voice reset to system default")
                }
                .onFailure { Timber.w(it, "Cannot reset TTS voice") }
            return
        }
        val voice = runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull() ?: return
        runCatching { engine.voice = voice }
            .onSuccess {
                appliedVoice = name
                Timber.i("TTS voice set to %s", name)
            }
            .onFailure { Timber.w(it, "Cannot set TTS voice %s", name) }
    }

    fun shutdown() {
        runCatching {
            tts.stop()
            tts.shutdown()
        }
    }
}
