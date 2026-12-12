package com.example.hellocompose.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.coroutines.resume

/**
 * Список установленных движков синтеза и их русских голосов.
 *
 * Движок — отдельное приложение с `TextToSpeechService` (Google, RHVoice,
 * SherpaTTS и т.п.). Пользователь выбирает движок, а внутри — голос.
 * Пустой id движка значит «системный по умолчанию».
 */
object VoiceCatalog {

    /** Установленный движок синтеза. */
    data class Engine(val id: String, val label: String, val isDefault: Boolean)

    /** Голос выбранного движка. */
    data class Option(val id: String, val label: String, val engine: String = "")

    private const val LOAD_TIMEOUT_MS = 5_000L

    /** Перечисляет установленные движки: системный по умолчанию идёт первым. */
    suspend fun engines(context: Context): List<Engine> =
        withTimeoutOrNull(LOAD_TIMEOUT_MS) { enginesInternal(context) } ?: emptyList()

    /**
     * Голоса движка [engine]; пустая строка — системный по умолчанию.
     * Сначала локальные голоса, потом требующие сети.
     */
    suspend fun load(context: Context, engine: String = ""): List<Option> =
        withTimeoutOrNull(LOAD_TIMEOUT_MS) { loadInternal(context, engine) } ?: emptyList()

    private suspend fun enginesInternal(context: Context): List<Engine> =
        suspendCancellableCoroutine { cont ->
            var instance: TextToSpeech? = null
            var resumed = false
            fun finish(result: List<Engine>) {
                if (resumed) return
                resumed = true
                if (cont.isActive) cont.resume(result)
            }
            val listener = TextToSpeech.OnInitListener { status ->
                val default = if (status == TextToSpeech.SUCCESS) {
                    runCatching { instance?.defaultEngine }.getOrNull()
                } else {
                    null
                }
                val installed = runCatching { instance?.engines }
                    .onFailure { Timber.e(it, "Cannot list TTS engines") }
                    .getOrNull()
                    .orEmpty()
                    .map { it.toEngine(default) }
                    .filter { it.id.isNotBlank() }
                runCatching { instance?.shutdown() }
                finish(order(installed, default))
            }
            instance = runCatching {
                TextToSpeech(context.applicationContext, listener)
            }.onFailure {
                Timber.e(it, "TTS init failed while listing engines")
                finish(emptyList())
            }.getOrNull()
            cont.invokeOnCancellation { runCatching { instance?.shutdown() } }
        }

    private suspend fun loadInternal(context: Context, engine: String): List<Option> =
        suspendCancellableCoroutine { cont ->
            var instance: TextToSpeech? = null
            var resumed = false
            fun finish(result: List<Option>) {
                if (resumed) return
                resumed = true
                if (cont.isActive) cont.resume(result)
            }
            val listener = TextToSpeech.OnInitListener { status ->
                val result = if (status == TextToSpeech.SUCCESS) {
                    runCatching {
                        val voices = instance?.voices.orEmpty()
                        val russian = voices.filter { it.locale.language == "ru" }
                        val source = if (russian.isNotEmpty()) russian else voices
                        source.map { voice ->
                            Option(
                                id = voice.name,
                                label = voiceLabel(
                                    name = voice.name,
                                    language = voice.locale.displayName,
                                    network = voice.isNetworkConnectionRequired
                                ),
                                engine = engine
                            )
                        }.sortedWith(compareBy({ it.label.contains("сеть") }, { it.label }))
                    }.onFailure { Timber.e(it, "Cannot read TTS voices") }
                        .getOrDefault(emptyList())
                } else {
                    Timber.e("TTS init failed for engine %s: %d", engine, status)
                    emptyList()
                }
                runCatching { instance?.shutdown() }
                finish(result)
            }
            instance = runCatching {
                TextToSpeech(context.applicationContext, listener, engine.ifBlank { null })
            }.onFailure {
                Timber.e(it, "Cannot create TTS engine %s", engine)
                finish(emptyList())
            }.getOrNull()
            cont.invokeOnCancellation { runCatching { instance?.shutdown() } }
        }

    private fun TextToSpeech.EngineInfo.toEngine(default: String?): Engine {
        val id = name.orEmpty()
        return Engine(
            id = id,
            label = label.orEmpty().ifBlank { id },
            isDefault = id == default
        )
    }

    /** Системный по умолчанию — первым, остальные по алфавиту. */
    fun order(engines: List<Engine>, defaultId: String?): List<Engine> =
        engines.sortedWith(
            compareByDescending<Engine> { it.id == defaultId }
                .thenBy { it.label.lowercase() }
        )

    /** Подпись голоса: «Русский (Россия) · ru-ru-x-…» и пометка «сеть». */
    fun voiceLabel(name: String, language: String, network: Boolean): String {
        val base = if (language.isBlank()) name else "$language · $name"
        return if (network) "$base · сеть" else base
    }
}
