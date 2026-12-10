package com.example.hellocompose

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.speech.RecognitionMetrics
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * Регрессия распознавания на реальных WAV-записях.
 *
 * WER сам по себе не показывает, дошли ли важные слова, поэтому проверяем
 * [RecognitionMetrics.keywordRecall] по ключевым сущностям. Ассеты — те же,
 * что у WakeWordPipelineTest; при смене модели/порогов видно, не просело ли
 * качество.
 *
 * Требует установленную Vosk-модель; без неё тест пропускается.
 */
@RunWith(AndroidJUnit4::class)
class RecognitionMetricsTest {

    @Test
    fun jarvisAudioKeepsKeyEntity() = assertRecognized("jarvis_tts.wav", "джарвис")

    @Test
    fun uhtyzhAudioKeepsKeyEntity() = assertRecognized("uhtyzh.wav", "ух ты ж")

    private fun assertRecognized(asset: String, keyword: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val modelDir = findModelDir(context)
        assumeTrue("Vosk model is not installed on the device", modelDir != null)

        val pcm = readPcm(instrumentation.context.assets.open(asset).use { it.readBytes() })
        val model = Model(modelDir!!.absolutePath)
        val recognizer = Recognizer(model, SAMPLE_RATE.toFloat())
        val transcript = try {
            var offset = 0
            while (offset < pcm.size) {
                val length = minOf(CHUNK_BYTES, pcm.size - offset)
                val chunk = pcm.copyOfRange(offset, offset + length)
                recognizer.acceptWaveForm(chunk, length)
                offset += length
            }
            JSONObject(recognizer.finalResult).optString("text")
        } finally {
            recognizer.close()
            model.close()
        }

        val score = RecognitionMetrics.score(
            reference = keyword,
            hypothesis = transcript,
            keywords = listOf(keyword)
        )
        android.util.Log.i(
            "RecognitionMetricsTest",
            "$asset -> '$transcript' wer=${"%.2f".format(score.wer)} " +
                "keywordRecall=${"%.2f".format(score.keywordRecall)} missing=${score.missingKeywords}"
        )
        assertTrue(
            "Ключевое слово '$keyword' потеряно. Текст: '$transcript', метрики: $score",
            score.keywordHit
        )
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
        const val CHUNK_BYTES = 3200
    }
}
