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
 * Thin coroutine wrapper around the system TextToSpeech engine (ru-RU).
 */
class Speaker(context: Context) {

    /** TTS voice name from settings; applied lazily before speaking. */
    @Volatile
    var preferredVoice: String? = null

    /** Route speech through SCO (Bluetooth headset/watch) instead of the phone speaker. */
    @Volatile
    var useVoiceCommunication: Boolean = false

    private var appliedVoice: String? = null
    private var appliedCommunication: Boolean? = null

    private var ready = CompletableDeferred<Boolean>()
    private var utteranceDone: CompletableDeferred<Unit>? = null

    @Volatile
    private var stopRequested = false

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status -> onInit(status) }

    private fun onInit(status: Int) {
        val ok = status == TextToSpeech.SUCCESS
        if (ok) {
            val ru = Locale("ru", "RU")
            val result = tts.setLanguage(ru)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Timber.w("ru-RU TTS not available, falling back to default locale")
                tts.setLanguage(Locale.getDefault())
            }
            tts.setSpeechRate(1.0f)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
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
     * Озвучивает текст. При [chunked] режет его на предложения: первое звучит,
     * пока синтезируется остальное, — ответ начинается раньше.
     */
    suspend fun speak(text: String, chunked: Boolean = true) {
        if (!ready.await()) {
            Timber.w("TTS not ready, skipping speech")
            return
        }
        applyPreferredVoice()
        applyAudioRoute()
        stopRequested = false
        val chunks = if (chunked) SpeechChunks.split(text) else listOf(text)
        if (chunks.isEmpty()) return
        try {
            for ((index, chunk) in chunks.withIndex()) {
                if (stopRequested) break
                val done = CompletableDeferred<Unit>()
                utteranceDone = done
                val result = tts.speak(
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
        } finally {
            utteranceDone = null
        }
    }

    fun stop() {
        stopRequested = true
        tts.stop()
        utteranceDone?.complete(Unit)
    }

    private fun applyAudioRoute() {
        val desired = useVoiceCommunication
        if (appliedCommunication == desired) return
        runCatching {
            tts.setAudioAttributes(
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

    private fun applyPreferredVoice() {
        val name = preferredVoice
        if (name == appliedVoice) return
        if (name.isNullOrBlank()) {
            runCatching { tts.defaultVoice?.let { tts.voice = it } }
                .onSuccess {
                    appliedVoice = null
                    Timber.i("TTS voice reset to system default")
                }
                .onFailure { Timber.w(it, "Cannot reset TTS voice") }
            return
        }
        val voice = runCatching { tts.voices?.firstOrNull { it.name == name } }.getOrNull() ?: return
        runCatching { tts.voice = voice }
            .onSuccess {
                appliedVoice = name
                Timber.i("TTS voice set to %s", name)
            }
            .onFailure { Timber.w(it, "Cannot set TTS voice %s", name) }
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
