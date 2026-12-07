package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.wake.WakeWordMatcher
import com.example.hellocompose.wake.WakeWordTracker
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * Feeds real audio through the same Vosk loop the service uses:
 * continuous partials, Result() only on endpoint, and WakeWordTracker across segments.
 *
 * Requires the compact model in files/models/small-ru-0.22 (or the old files/vosk-model-ru).
 * Skipped (not failed) when the model is missing.
 */
@RunWith(AndroidJUnit4::class)
class WakeWordPipelineTest {

    @Test
    fun detectsContinuousUhtyzh() = assertDetected("uhtyzh.wav", "ух ты ж")

    @Test
    fun detectsUhtyzhWithPausesBetweenWords() = assertDetected("uhtyzh_paused.wav", "ух ты ж")

    @Test
    fun detectsJarvis() = assertDetected("jarvis_tts.wav", "джарвис")

    private fun assertDetected(asset: String, wakeWord: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val modelDir = findModelDir(context)
        assumeTrue("Vosk model is not installed on the device", modelDir != null)

        val pcm = readPcm(instrumentation.context.assets.open(asset).use { it.readBytes() })
        val model = Model(modelDir!!.absolutePath)
        val recognizer = Recognizer(model, SAMPLE_RATE.toFloat(), grammar(wakeWord))
        val tracker = WakeWordTracker(wakeWord)
        val transcript = StringBuilder()
        var detected = false
        var offset = 0
        var now = 0L

        try {
            while (offset < pcm.size && !detected) {
                val length = minOf(CHUNK_BYTES, pcm.size - offset)
                val chunk = pcm.copyOfRange(offset, offset + length)
                val endpoint = recognizer.acceptWaveForm(chunk, length)

                val partial = JSONObject(recognizer.partialResult).optString("partial")
                if (partial.isNotBlank()) {
                    transcript.append(partial).append(" | ")
                    detected = tracker.onPartial(partial, now)
                }

                if (endpoint) {
                    val text = JSONObject(recognizer.result).optString("text")
                    if (text.isNotBlank()) transcript.append("F:").append(text).append(" | ")
                    detected = tracker.onFinal(text, now) || detected
                }

                offset += length
                now += CHUNK_MS
            }
        } finally {
            recognizer.close()
            model.close()
        }

        assertTrue(
            "Wake word '$wakeWord' not detected in $asset. Transcript: $transcript",
            detected
        )
        android.util.Log.i("WakeWordPipelineTest", "$asset -> $transcript")
    }

    private fun findModelDir(context: android.content.Context): File? {
        val candidates = listOf(
            File(context.filesDir, "models/small-ru-0.22"),
            File(context.filesDir, "models/ru-0.42"),
            File(context.filesDir, "vosk-model-ru")
        )
        return candidates.firstOrNull { dir ->
            File(dir, "am").exists() || File(dir, "conf").exists()
        }
    }

    private fun grammar(wakeWord: String): String {
        val word = WakeWordMatcher.normalize(wakeWord).ifEmpty { "джарвис" }
        return "[\"$word\", \"[unk]\"]"
    }

    private fun readPcm(bytes: ByteArray): ByteArray {
        var i = 12
        while (i + 8 <= bytes.size) {
            val id = String(bytes, i, 4, Charsets.US_ASCII)
            val size = (bytes[i + 4].toInt() and 0xFF) or
                ((bytes[i + 5].toInt() and 0xFF) shl 8) or
                ((bytes[i + 6].toInt() and 0xFF) shl 16) or
                ((bytes[i + 7].toInt() and 0xFF) shl 24)
            if (id == "data") {
                val start = i + 8
                val end = minOf(start + size, bytes.size)
                return bytes.copyOfRange(start, end)
            }
            i += 8 + size + (size and 1)
        }
        return bytes
    }

    private companion object {
        const val SAMPLE_RATE = 16000
        const val CHUNK_MS = 100
        const val CHUNK_BYTES = 3200
    }
}
