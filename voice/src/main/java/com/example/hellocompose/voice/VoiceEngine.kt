package com.example.hellocompose.voice

import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import timber.log.Timber
import java.io.File

/**
 * Обёртка над sherpa-onnx: держит одну загруженную модель в памяти и
 * синтезирует PCM во FloatArray.
 */
class VoiceEngine(private val store: ModelStore) {

    data class Audio(val samples: FloatArray, val sampleRate: Int)

    private var tts: OfflineTts? = null
    private var loadedId: String? = null

    @Synchronized
    fun synth(model: VoiceModel, text: String, speed: Float, stopped: () -> Boolean): Audio? {
        val engine = ensure(model) ?: return null
        if (stopped()) return null
        val config = GenerationConfig(
            sid = 0,
            speed = speed.coerceIn(0.5f, 3.0f),
            silenceScale = 0.2f
        )
        // Без callback: JNI-колбэк в sherpa-onnx несовместим с Kotlin 2.0
        // (NoSuchMethodError на invoke([F)Ljava/lang/Integer;).
        val audio = runCatching { engine.generateWithConfig(text, config) }
            .onFailure { Timber.e(it, "Synthesis failed for %s", model.id) }
            .getOrNull() ?: return null
        if (stopped() || audio.samples.isEmpty()) return null
        return Audio(audio.samples, audio.sampleRate)
    }

    @Synchronized
    fun release() {
        runCatching { tts?.release() }
        tts = null
        loadedId = null
    }

    private fun ensure(model: VoiceModel): OfflineTts? {
        if (loadedId == model.id && tts != null) return tts
        release()
        if (!store.isInstalled(model.id)) return null
        val dir = store.dir(model.id)
        val onnx = store.onnxFile(model.id) ?: return null
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = onnx.absolutePath,
                    tokens = File(dir, "tokens.txt").absolutePath,
                    dataDir = File(dir, "espeak-ng-data").absolutePath
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu"
            ),
            maxNumSentences = 1
        )
        return runCatching { OfflineTts(config = config) }
            .onSuccess {
                tts = it
                loadedId = model.id
                Timber.i("Voice model loaded: %s", model.id)
            }
            .onFailure { Timber.e(it, "Cannot load voice model %s", model.id) }
            .getOrNull()
    }
}
