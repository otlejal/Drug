package com.example.hellocompose.voice

import java.io.BufferedOutputStream
import java.io.File

/** Минимальный WAV (PCM 16 бит, моно) для прослушивания модели. */
object Wav {

    fun write(file: File, samples: FloatArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        BufferedOutputStream(file.outputStream()).use { out ->
            fun i32(value: Int) {
                out.write(value and 0xFF)
                out.write((value shr 8) and 0xFF)
                out.write((value shr 16) and 0xFF)
                out.write((value shr 24) and 0xFF)
            }

            fun i16(value: Int) {
                out.write(value and 0xFF)
                out.write((value shr 8) and 0xFF)
            }

            out.write("RIFF".toByteArray())
            i32(36 + dataSize)
            out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray())
            i32(16)
            i16(1)
            i16(1)
            i32(sampleRate)
            i32(sampleRate * 2)
            i16(2)
            i16(16)
            out.write("data".toByteArray())
            i32(dataSize)
            samples.forEach { sample ->
                i16((sample.coerceIn(-1f, 1f) * 32767f).toInt())
            }
        }
    }
}
