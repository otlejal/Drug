package com.example.hellocompose.voice

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import timber.log.Timber
import java.util.Locale

/**
 * Системный TTS-движок «Друг · Голос».
 *
 * Регистрируется в Android через `TTS_SERVICE`, поэтому его видят и «Друг»,
 * и любое другое приложение. Голоса — это установленные модели ModelStore.
 */
class EngineService : TextToSpeechService() {

    private lateinit var store: ModelStore
    private lateinit var engine: VoiceEngine

    private val lock = Any()

    @Volatile
    private var stopped = false

    override fun onCreate() {
        super.onCreate()
        store = ModelStore(this)
        engine = VoiceEngine(store)
        Timber.i("Voice engine created, installed: %s", store.installed().map { it.id })
    }

    override fun onDestroy() {
        engine.release()
        super.onDestroy()
    }

    override fun onGetLanguage(): Array<String> = arrayOf("rus", "RUS", "")

    override fun onIsLanguageAvailable(language: String?, country: String?, variant: String?): Int {
        val lang = language.orEmpty().lowercase()
        if (lang != "ru" && lang != "rus") return TextToSpeech.LANG_NOT_SUPPORTED
        return if (country.isNullOrBlank()) {
            TextToSpeech.LANG_AVAILABLE
        } else {
            TextToSpeech.LANG_COUNTRY_AVAILABLE
        }
    }

    override fun onLoadLanguage(language: String?, country: String?, variant: String?): Int {
        val result = onIsLanguageAvailable(language, country, variant)
        return if (result == TextToSpeech.LANG_NOT_SUPPORTED) result else TextToSpeech.LANG_AVAILABLE
    }

    override fun onGetVoices(): List<Voice> = store.installed().map { model ->
        Voice(
            model.voiceName,
            Locale("ru", "RU"),
            Voice.QUALITY_HIGH,
            Voice.LATENCY_NORMAL,
            false,
            emptySet()
        )
    }

    override fun onGetDefaultVoiceNameFor(
        language: String?,
        country: String?,
        variant: String?
    ): String? = onGetVoices().firstOrNull()?.name

    override fun onIsValidVoiceName(voiceName: String?): Int {
        val model = VoiceModels.byVoiceName(voiceName.orEmpty()) ?: return TextToSpeech.ERROR
        return if (store.isInstalled(model.id)) TextToSpeech.SUCCESS else TextToSpeech.ERROR
    }

    override fun onLoadVoice(voiceName: String?): Int = onIsValidVoiceName(voiceName)

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        val text = request.text?.trim().orEmpty()
        if (text.isEmpty()) {
            callback.error()
            return
        }

        val requested = VoiceModels.byVoiceName(request.voiceName.orEmpty())
            ?: store.installed().firstOrNull()
            ?: run {
                Timber.w("No voice installed, requested: %s", request.voiceName)
                callback.error()
                return
            }

        stopped = false
        // speechRate приходит в процентах: 100 — обычная скорость.
        val speed = (request.speechRate.takeIf { it > 0 } ?: 100) / 100f
        val audio = synchronized(lock) {
            engine.synth(requested, text, speed) { stopped }
        }
        if (audio == null || stopped) {
            callback.error()
            return
        }

        val started = callback.start(
            audio.sampleRate,
            AudioFormat.ENCODING_PCM_16BIT,
            1
        )
        if (started != TextToSpeech.SUCCESS) {
            callback.error()
            return
        }

        val chunkSamples = 2048
        val bytes = ByteArray(chunkSamples * 2)
        var index = 0
        while (index < audio.samples.size) {
            if (stopped) break
            val count = minOf(chunkSamples, audio.samples.size - index)
            var written = 0
            for (i in 0 until count) {
                val value = (audio.samples[index + i].coerceIn(-1f, 1f) * 32767f).toInt()
                bytes[written++] = (value and 0xFF).toByte()
                bytes[written++] = ((value shr 8) and 0xFF).toByte()
            }
            if (callback.audioAvailable(bytes, 0, written) != TextToSpeech.SUCCESS) {
                callback.error()
                return
            }
            index += count
        }
        callback.done()
    }

    override fun onStop() {
        stopped = true
    }
}
