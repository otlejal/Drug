package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.wake.WakeWordMatcher
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * End-to-end check of the offline recognition stack with real audio:
 * jarvis_tts.wav ("джарвис") -> Vosk -> WakeWordMatcher.
 *
 * Requires the model to be present in files/vosk-model-ru (see docs/JARVIS.md).
 * Skipped (not failed) when the model is missing.
 */
@RunWith(AndroidJUnit4::class)
class VoskWakeWordTest {

    @Test
    fun recognizesWakeWordInRealAudio() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val modelDir = listOf(
            File(context.filesDir, "models/small-ru-0.22"),
            File(context.filesDir, "models/ru-0.42"),
            File(context.filesDir, "vosk-model-ru")
        ).firstOrNull { dir -> File(dir, "am").exists() || File(dir, "conf").exists() }
        assumeTrue("Vosk model is not installed on the device", modelDir != null)

        val pcm = readPcmFromTestAsset()

        val model = Model(modelDir!!.absolutePath)
        val recognizer = Recognizer(model, 16000f)
        try {
            var offset = 0
            while (offset < pcm.size) {
                val length = minOf(CHUNK_BYTES, pcm.size - offset)
                val chunk = pcm.copyOfRange(offset, offset + length)
                recognizer.acceptWaveForm(chunk, chunk.size)
                offset += length
            }
            val raw = recognizer.finalResult
            val text = JSONObject(raw).optString("text")
            assertTrue("Transcript was: '$text'", WakeWordMatcher.contains(text, "джарвис"))
        } finally {
            recognizer.close()
            model.close()
        }
    }

    private companion object {
        const val CHUNK_BYTES = 4000
    }

    private fun readPcmFromTestAsset(): ByteArray {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val bytes = assets.open("jarvis_tts.wav").use { it.readBytes() }
        // Find the "data" chunk of a RIFF/WAVE file and return raw PCM after it.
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
}
