package com.example.hellocompose.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import kotlin.coroutines.resume

/**
 * Lists installed Russian TTS voices so the user can pick the speaking voice.
 */
object VoiceCatalog {

    data class Option(val id: String, val label: String)

    suspend fun load(context: Context): List<Option> = suspendCancellableCoroutine { cont ->
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            val result = if (status == TextToSpeech.SUCCESS) {
                runCatching {
                    (engine?.voices ?: emptySet())
                        .filter { it.locale.language == "ru" }
                        .map { voice ->
                            val network = if (voice.isNetworkConnectionRequired) " · сеть" else ""
                            Option(voice.name, "${voice.locale.displayName} · ${voice.name}$network")
                        }
                        .sortedBy { it.label }
                }.onFailure { Timber.e(it, "Cannot read TTS voices") }
                    .getOrDefault(emptyList())
            } else {
                Timber.e("TTS init failed while listing voices: %d", status)
                emptyList()
            }
            runCatching { engine?.shutdown() }
            if (cont.isActive) cont.resume(result)
        }
    }
}
