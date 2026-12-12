package com.example.hellocompose.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.view.KeyEvent
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.hellocompose.MainActivity
import com.example.hellocompose.R
import com.example.hellocompose.ai.AgentRunner
import com.example.hellocompose.ai.AgentTrace
import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.ai.ConversationCompactor
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.chat.BranchTitler
import com.example.hellocompose.chat.MessageStep
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.mic.MicDevices
import com.example.hellocompose.memory.FactAutoCapture
import com.example.hellocompose.security.SecretRedactor
import com.example.hellocompose.model.ModelInstaller
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.prompts.PromptPresetStore
import com.example.hellocompose.speech.BargeInPhrases
import com.example.hellocompose.speech.LoudnessGate
import com.example.hellocompose.speech.ModelRepository
import com.example.hellocompose.speech.Speaker
import com.example.hellocompose.speech.SpeechDictionary
import com.example.hellocompose.speech.SpeechModels
import com.example.hellocompose.speech.SpeechText
import com.example.hellocompose.speech.VoiceActivityDetector
import com.example.hellocompose.tile.JarvisTileService
import com.example.hellocompose.widget.WidgetUpdater
import com.example.hellocompose.wake.WakeWordMatcher
import com.example.hellocompose.wake.WakeWordTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import timber.log.Timber
import kotlin.math.abs

class JarvisService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var ai: AiClient
    private lateinit var speaker: Speaker
    private lateinit var modelInstaller: ModelInstaller

    private var loopJob: Job? = null
    private var tone: ToneGenerator? = null
    private var mediaSession: MediaSession? = null

    @Volatile
    private var commandRequested = false

    @Volatile
    private var finishCaptureRequested = false

    @Volatile
    private var running = false

    @Volatile
    private var foregroundReady = false

    /** Окно, в котором после голосового ответа можно говорить без кодового слова. */
    @Volatile
    private var followUpUntil = 0L

    @Volatile
    private var followUpStartAt = 0L

    private var lastKeepAliveMinutes = 0

    /** Последние сохранённые настройки; обновляются без перезапуска сервиса. */
    @Volatile
    private var liveSettings: JarvisSettings = JarvisSettings()

    /** Компактная модель для распознавания стоп-слов во время озвучки. */
    @Volatile
    private var bargeInModel: Model? = null

    /** Системные эффекты микрофона; живут столько же, сколько AudioRecord. */
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var effectsSessionId = 0
    private var effectsEcho = false
    private var effectsNoise = false

    override fun onCreate() {
        super.onCreate()
        instanceRef = this
        settingsRepository = SettingsRepository(this)
        ai = AiClient(settingsRepository)
        speaker = Speaker(this)
        modelInstaller = ModelInstaller(this)
        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 60) }.getOrNull()
        scope.launch {
            settingsRepository.settings.collect { s ->
                liveSettings = s
                speaker.preferredVoice = s.voiceName
                speaker.setEngine(s.ttsEngine)
                lastKeepAliveMinutes = s.modelKeepAliveMinutes
            }
        }
        setupMediaSession()
        createChannel()
        startForegroundWithNotification(getString(R.string.notif_loading))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foregroundReady) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            if (pendingCommand) {
                pendingCommand = false
                commandRequested = true
            }
            running = true
            JarvisState.update { it.copy(running = true, phase = JarvisPhase.LOADING, error = null) }
            loopJob = scope.launch { runLoop() }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        ListeningRegistry.set(this, false)
        loopJob?.cancel()
        releaseAudioEffects()
        releaseAudioRouting()
        speaker.shutdown()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        scope.cancel()
        tone?.release()
        tone = null
        if (instanceRef === this) instanceRef = null
        ModelRepository.scheduleUnload(lastKeepAliveMinutes)
        JarvisState.update {
            it.copy(
                running = false,
                phase = if (it.phase == JarvisPhase.ERROR) JarvisPhase.ERROR else JarvisPhase.STOPPED
            )
        }
        refreshSurfaces()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- main loop

    private suspend fun runLoop() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            fail("Нет разрешения на микрофон")
            return
        }
        val initial = settingsRepository.current()
        liveSettings = initial

        speaker.preferredVoice = initial.voiceName
        lastKeepAliveMinutes = initial.modelKeepAliveMinutes
        ModelRepository.touch()

        // Wake word: always the compact model (fast, always resident).
        val wakeModelId = SpeechModels.WAKE_WORD_MODEL_ID
        if (!modelInstaller.isReady(wakeModelId)) {
            fail("Модель кодового слова не скачана. Скачай «Русский · компактная» в приложении.")
            return
        }

        // Query: the selected model, with fallback to the compact one.
        val requestedId = initial.modelId
        var activeQueryModelId = if (modelInstaller.isReady(requestedId)) requestedId else wakeModelId
        if (activeQueryModelId != requestedId) {
            Timber.w("Query model '%s' is not installed, falling back to '%s'", requestedId, activeQueryModelId)
        }

        updateNotification(getString(R.string.notif_loading_model))

        val wakeModel = loadModel(modelInstaller.modelDir(wakeModelId).absolutePath) ?: run {
            fail("Не удалось загрузить модель кодового слова")
            return
        }
        bargeInModel = wakeModel
        val queryModel = if (activeQueryModelId == wakeModelId) {
            wakeModel
        } else {
            loadModel(modelInstaller.modelDir(activeQueryModelId).absolutePath) ?: wakeModel
        }

        // Grammar keeps the wake word reliable; false triggers are filtered by the
        // RMS gate and the 4 s cooldown below.
        var activeWakeWord = initial.wakeWord
        var wakeRecognizer = Recognizer(wakeModel, SAMPLE_RATE.toFloat(), wakeGrammar(activeWakeWord))
        var commandRecognizer = Recognizer(queryModel, SAMPLE_RATE.toFloat())
        var wakeTracker = WakeWordTracker(activeWakeWord)
        var vadStartFactor = initial.vadSensitivity / 10.0
        var vadHangover = initial.vadHangoverMs.toLong()
        var vad = VoiceActivityDetector(startFactor = vadStartFactor, hangoverMs = vadHangover)

        speaker.useVoiceCommunication = false
        var activeInputKey = initial.inputDeviceKey
        var audio = openAudio(activeInputKey) ?: run {
            fail("Микрофон недоступен (занят другим приложением?)")
            return
        }

        try {
            audio.startRecording()
            setPhase(JarvisPhase.LISTENING_WAKE)
            updateNotification(getString(R.string.notif_listening))

            fun newCommandRecognizer(id: String): Recognizer? {
                val model = if (id == wakeModelId) {
                    wakeModel
                } else {
                    loadModel(modelInstaller.modelDir(id).absolutePath) ?: return null
                }
                return runCatching { Recognizer(model, SAMPLE_RATE.toFloat()) }.getOrNull()
            }

            val buffer = ByteArray(MAX_CHUNK_BYTES)
            var capturing = false
            var followUpCapture = false
            var captureStartedAt = 0L
            var lastVoiceAt = 0L
            var speechMs = 0L
            var ignoreWakeUntil = 0L
            var wakeNeedsReset = false
            var lastBeepAt = 0L
            var lastWakeLogAt = 0L
            var lastWakeLoudAt = 0L

            while (scope.isActive && running) {
                val chunkMs = liveSettings.chunkMs.coerceIn(40, MAX_CHUNK_MS)
                val read = audio.read(buffer, 0, chunkBytes(chunkMs))
                if (read <= 0) {
                    delay(20)
                    continue
                }

                val nowLive = SystemClock.elapsedRealtime()
                val wakeRms = liveSettings.wakeRmsThreshold.toDouble()
                val level = rms(buffer, read)
                val speechActive = if (liveSettings.vadEnabled) {
                    vad.feed(level, chunkMs.toLong())
                } else {
                    level > wakeRms
                }
                if (!capturing && nowLive >= followUpUntil) {
                    val desiredWakeWord = liveSettings.wakeWord
                    if (desiredWakeWord != activeWakeWord) {
                        val newRecognizer = runCatching {
                            Recognizer(wakeModel, SAMPLE_RATE.toFloat(), wakeGrammar(desiredWakeWord))
                        }.getOrNull()
                        if (newRecognizer != null) {
                            runCatching { wakeRecognizer.close() }
                            wakeRecognizer = newRecognizer
                            wakeTracker = WakeWordTracker(desiredWakeWord)
                            activeWakeWord = desiredWakeWord
                            wakeNeedsReset = false
                            Timber.i("Wake word switched to '%s'", desiredWakeWord)
                        } else {
                            activeWakeWord = desiredWakeWord
                            Timber.w("Cannot create recognizer for wake word '%s'", desiredWakeWord)
                        }
                    }

                    val desiredModelId = liveSettings.modelId
                    val wantedModelId = if (modelInstaller.isReady(desiredModelId)) {
                        desiredModelId
                    } else {
                        wakeModelId
                    }
                    if (wantedModelId != activeQueryModelId) {
                        val newRecognizer = newCommandRecognizer(wantedModelId)
                        if (newRecognizer != null) {
                            runCatching { commandRecognizer.close() }
                            commandRecognizer = newRecognizer
                            activeQueryModelId = wantedModelId
                            Timber.i("Query model switched to '%s'", wantedModelId)
                        } else {
                            activeQueryModelId = wantedModelId
                            Timber.w("Cannot switch query model to '%s'", wantedModelId)
                        }
                    }

                    val desiredInputKey = liveSettings.inputDeviceKey
                    if (desiredInputKey != activeInputKey) {
                        runCatching { audio.stop() }
                        releaseAudioEffects()
                        val newAudio = openAudio(desiredInputKey)
                        if (newAudio != null) {
                            runCatching { audio.release() }
                            audio = newAudio
                            activeInputKey = desiredInputKey
                            runCatching { audio.startRecording() }
                            Timber.i("Input device switched to '%s'", desiredInputKey)
                        } else {
                            activeInputKey = desiredInputKey
                            runCatching { audio.startRecording() }
                            Timber.w("Cannot switch to input device '%s'", desiredInputKey)
                        }
                    }

                    val desiredVadFactor = liveSettings.vadSensitivity / 10.0
                    val desiredVadHangover = liveSettings.vadHangoverMs.toLong()
                    if (desiredVadFactor != vadStartFactor || desiredVadHangover != vadHangover) {
                        vadStartFactor = desiredVadFactor
                        vadHangover = desiredVadHangover
                        vad = VoiceActivityDetector(
                            startFactor = vadStartFactor,
                            hangoverMs = vadHangover
                        )
                        Timber.i("VAD switched: x%.1f, hangover %d ms", vadStartFactor, vadHangover)
                    }

                    if (liveSettings.echoCancellation != effectsEcho ||
                        liveSettings.noiseSuppression != effectsNoise
                    ) {
                        applyAudioEffects(
                            audio,
                            liveSettings.echoCancellation,
                            liveSettings.noiseSuppression
                        )
                    }
                }

                if (!capturing && commandRequested) {
                    commandRequested = false
                    wakeRecognizer.reset()
                    wakeTracker.reset()
                    commandRecognizer.reset()
                    capturing = true
                    followUpCapture = false
                    captureStartedAt = SystemClock.elapsedRealtime()
                    lastVoiceAt = captureStartedAt
                    speechMs = 0
                    beep()
                    setPhase(JarvisPhase.CAPTURING)
                    JarvisState.update { it.copy(partial = "") }
                }

                if (!capturing) {
                    val nowWake = SystemClock.elapsedRealtime()
                    val inFollowUp = nowWake < followUpUntil
                    if (inFollowUp) {
                        if (nowWake >= followUpStartAt &&
                            level > wakeRms
                        ) {
                            followUpUntil = 0
                            wakeRecognizer.reset()
                            wakeTracker.reset()
                            commandRecognizer.reset()
                            capturing = true
                            followUpCapture = true
                            captureStartedAt = nowWake
                            lastVoiceAt = nowWake
                            speechMs = 0
                            lastBeepAt = nowWake
                            beep(nowWake)
                            setPhase(JarvisPhase.CAPTURING)
                            JarvisState.update { it.copy(partial = "") }
                            Timber.i("Follow-up captured without wake word")
                        }
                    } else if (nowWake >= ignoreWakeUntil) {
                        if (wakeNeedsReset) {
                            wakeRecognizer.reset()
                            wakeTracker.reset()
                            wakeNeedsReset = false
                        }
                        val endpoint = wakeRecognizer.acceptWaveForm(buffer, read)
                        if (level > wakeRms) {
                            lastWakeLoudAt = nowWake
                        }

                        val partial = extract(wakeRecognizer.partialResult, "partial")
                        var detected = false
                        if (partial.isNotEmpty()) {
                            JarvisState.update { it.copy(partial = partial) }
                            if (nowWake - lastWakeLogAt > 700) {
                                lastWakeLogAt = nowWake
                                Timber.d("Wake partial: %s", partial)
                            }
                            detected = wakeTracker.onPartial(partial, nowWake)
                        }

                        // Result() ends the utterance in Vosk: only ask for it on endpoint,
                        // otherwise the phrase is finalized every 100 ms chunk and gets lost.
                        if (endpoint) {
                            val finalText = extract(wakeRecognizer.result, "text")
                            detected = wakeTracker.onFinal(finalText, nowWake) || detected
                        }

                        val rateLimited = nowWake - lastBeepAt <
                            liveSettings.wakeMinIntervalMs.coerceIn(500, 15000)
                        val loudRecently = nowWake - lastWakeLoudAt <=
                            liveSettings.wakeLoudWindowMs.coerceIn(500, 5000)
                        if (!rateLimited && loudRecently && detected) {
                            Timber.i("Wake word detected: '%s'", partial)
                            wakeRecognizer.reset()
                            wakeTracker.reset()
                            commandRecognizer.reset()
                            capturing = true
                            followUpCapture = false
                            captureStartedAt = SystemClock.elapsedRealtime()
                            lastVoiceAt = captureStartedAt
                            speechMs = 0
                            lastBeepAt = nowWake
                            beep(nowWake)
                            setPhase(JarvisPhase.CAPTURING)
                            JarvisState.update { it.copy(partial = "") }
                            maybeOpenUi(liveSettings)
                        }
                    }
                } else {
                    commandRecognizer.acceptWaveForm(buffer, read)
                    val now = SystemClock.elapsedRealtime()
                    if (speechActive) {
                        lastVoiceAt = now
                        speechMs += chunkMs
                    }
                    val silenceMs = now - lastVoiceAt
                    val elapsedMs = now - captureStartedAt
                    val silenceRequired = liveSettings.commandSilenceMs.coerceIn(400, 5000).toLong()
                    val minCapture = liveSettings.commandMinMs.coerceIn(300, 5000).toLong()
                    val maxCapture = liveSettings.commandMaxSeconds.coerceIn(3, 120) * 1_000L
                    val finished = (silenceMs > silenceRequired && elapsedMs > minCapture) ||
                        elapsedMs > maxCapture ||
                        finishCaptureRequested

                    if (finished) {
                        finishCaptureRequested = false
                        val text = extract(commandRecognizer.finalResult, "text").trim()
                        commandRecognizer.reset()
                        capturing = false
                        setPhase(JarvisPhase.LISTENING_WAKE)
                        JarvisState.update { it.copy(partial = "") }

                        if (text.isBlank() || speechMs < 200) {
                            Timber.d("Empty query, back to listening")
                            if (followUpCapture) {
                                followUpStartAt = SystemClock.elapsedRealtime() + 600
                                followUpUntil = followUpStartAt + 5_000
                            }
                        } else {
                            handleQuery(text, audio)
                            runCatching { wakeRecognizer.reset() }
                            runCatching { commandRecognizer.reset() }
                        }
                        followUpCapture = false
                        ignoreWakeUntil = SystemClock.elapsedRealtime() +
                            liveSettings.wakeCooldownMs.coerceIn(500, 15000)
                        wakeTracker.reset()
                        wakeNeedsReset = true
                    }
                }
            }
        } finally {
            runCatching { audio.stop() }
            releaseAudioEffects()
            audio.release()
            runCatching { wakeRecognizer.close() }
            runCatching { commandRecognizer.close() }
        }
    }

    private suspend fun handleQuery(
        rawText: String,
        audio: AudioRecord
    ) {
        val settings = PromptPresetStore.withPrompt(
            runCatching { settingsRepository.current() }.getOrDefault(liveSettings),
            null
        )
        // Пользовательский словарь: имена и термины, которые Vosk слышит неверно.
        val text = SpeechDictionary.apply(settings.speechReplacements, rawText)
        Timber.i("Query: %s", text)
        JarvisState.update {
            it.copy(phase = JarvisPhase.THINKING, lastQuery = text, partial = "")
        }
        updateNotification(getString(R.string.notif_thinking))

        val activeBranchId = ChatRepository.activeBranchId.value
        val history = activeBranchId
            ?.let { ChatRepository.history(it) }
            ?: ChatRepository.History("", emptyList())

        val wakeWord = WakeWordMatcher.normalize(settings.wakeWord)
        val withoutWake = text.trim().replaceFirst(
            Regex("^" + Regex.escape(wakeWord) + "[\\s,.:!\\-]*", RegexOption.IGNORE_CASE),
            ""
        )
        val lower = withoutWake.lowercase()

        val localAnswer: String? = when {
            lower.startsWith("запиши заметку") || lower.startsWith("заметка") -> {
                val content = stripPrefix(withoutWake, "запиши заметку", "заметку", "заметка")
                NotesRepository.addNote(content.ifBlank { withoutWake })
                "Записал заметку."
            }
            lower.startsWith("поставь задачу") || lower.startsWith("задача") ||
                lower.startsWith("напомни") -> {
                val content = stripPrefix(withoutWake, "поставь задачу", "задачу", "задача", "напомни")
                NotesRepository.addTask(content.ifBlank { withoutWake })
                "Добавил задачу."
            }
            else -> null
        }

        var writtenFiles: List<String> = emptyList()
        var agentSteps: List<MessageStep> = emptyList()
        var agentStatus = AgentTrace.STATUS_DONE
        var htmlPath: String? = null
        var htmlTitle = ""
        var htmlExpanded = false
        var speechText: String? = null
        var promptTokens = 0
        var completionTokens = 0
        var generationMs = 0L
        val answer = localAnswer ?: try {
            val result = AgentRunner.run(
                client = ai,
                settings = settings,
                question = withoutWake,
                history = history.messages,
                summary = history.summary,
                allowAsk = false,
                traceKey = activeBranchId ?: "voice",
                source = "voice",
                branchId = activeBranchId
            )
            writtenFiles = result.files
            agentSteps = result.steps
                .filter {
                    it.kind == AgentRunner.Step.Kind.TOOL ||
                        it.kind == AgentRunner.Step.Kind.PLAN ||
                        it.kind == AgentRunner.Step.Kind.SYSTEM
                }
                .map {
                    MessageStep(
                        kind = it.kind.name,
                        title = it.title,
                        detail = it.detail,
                        args = it.args,
                        durationMs = it.durationMs,
                        ok = it.ok,
                        links = it.links
                    )
                }
            agentStatus = result.status
            htmlPath = result.html?.path
            htmlTitle = result.html?.title.orEmpty()
            htmlExpanded = result.html?.expand == true
            speechText = result.speech
            promptTokens = result.promptTokens
            completionTokens = result.completionTokens
            generationMs = result.generationMs
            result.text
        } catch (e: Exception) {
            Timber.e(e, "AI request failed")
            val message = SecretRedactor.redact(e.message ?: "неизвестная ошибка")
            JarvisState.update { it.copy(phase = JarvisPhase.ERROR, error = message) }
            "Не удалось получить ответ. $message"
        }

        if (localAnswer == null &&
            (agentStatus == AgentTrace.STATUS_DONE || agentStatus == AgentTrace.STATUS_BUDGET)
        ) {
            scope.launch {
                runCatching { FactAutoCapture.capture(ai, settings, withoutWake, answer) }
            }
        }

        // Persist before speaking so the UI shows the answer immediately.
        JarvisState.update {
            it.copy(
                lastAnswer = answer,
                lastPromptTokens = promptTokens,
                lastCompletionTokens = completionTokens,
                lastGenerationMs = generationMs
            )
        }
        val savedBranch = runCatching {
            ChatRepository.addExchange(
                question = text,
                answer = answer,
                imagePath = writtenFiles.firstOrNull(),
                steps = agentSteps,
                traceStatus = agentStatus,
                htmlPath = htmlPath,
                htmlTitle = htmlTitle,
                htmlExpanded = htmlExpanded,
                voiceText = speechText.orEmpty(),
                promptTokens = promptTokens,
                completionTokens = completionTokens,
                generationMs = generationMs
            )
        }.onFailure { Timber.e(it, "Cannot save conversation branch") }.getOrNull()

        if (agentStatus == AgentTrace.STATUS_DONE || agentStatus == AgentTrace.STATUS_BUDGET) {
            AgentTrace.clear(activeBranchId ?: "voice")
        }

        // Длинные ветки сжимаем в сводку в фоне, не задерживая ответ.
        if (savedBranch != null && localAnswer == null) {
            scope.launch {
                runCatching { ConversationCompactor.maybeCompact(ai, settings, savedBranch.id) }
                    .onFailure { Timber.w(it, "Compaction failed") }
            }
        }
        // Первый обмен — короткая тема вместо длинного первого запроса.
        savedBranch?.let { branch ->
            scope.launch {
                runCatching { BranchTitler.maybeRename(ai, settings, branch.id, withoutWake, answer) }
                    .onFailure { Timber.w(it, "Branch title failed") }
            }
        }

        val live = runCatching { settingsRepository.current() }.getOrDefault(settings)
        speaker.preferredVoice = live.voiceName
        speaker.setEngine(live.ttsEngine)
        lastKeepAliveMinutes = live.modelKeepAliveMinutes
        if (live.voiceReplyMode != "never") {
            val spoken = SpeechText.fromMarkdown(
                speechText?.trim()?.takeIf { it.isNotEmpty() } ?: answer
            )
            JarvisState.update {
                it.copy(phase = JarvisPhase.SPEAKING, lastAnswer = answer, error = null)
            }
            updateNotification(getString(R.string.notif_speaking))
            val interrupted = if (live.voiceInterruptEnabled) {
                // Микрофон остаётся открытым: слушаем стоп-слова и громкую речь.
                speakInterruptible(audio, spoken, live)
            } else {
                runCatching { audio.stop() }
                runCatching { speaker.speak(spoken, live.ttsSentenceChunks) }
                runCatching { audio.startRecording() }
                false
            }
            if (interrupted) {
                // Пользователь оборвал ответ голосом: просто замолкаем и ждём кодовое слово.
                followUpUntil = 0
                updateNotification(getString(R.string.notif_listening))
            } else if (live.followUpEnabled) {
                // После TTS даём короткую паузу на хвост эха, затем ждём продолжение.
                followUpStartAt = SystemClock.elapsedRealtime() +
                    live.followUpCooldownMs.coerceIn(0, 3000)
                followUpUntil = followUpStartAt +
                    live.followUpSeconds.coerceIn(3, 60) * 1_000L
            } else {
                followUpUntil = 0
            }
        } else {
            followUpUntil = 0
            JarvisState.update { it.copy(lastAnswer = answer, error = null) }
            Timber.i("Speech output disabled, answer shown only")
        }

        if (running) setPhase(JarvisPhase.LISTENING_WAKE)
    }

    /**
     * Озвучивает ответ, одновременно слушая микрофон.
     *
     * Возвращает true, если пользователь перебил ответ голосом: стоп-словом или
     * достаточно громкой речью ([JarvisSettings.voiceInterruptLoud]). Микрофон при
     * этом не останавливается, поэтому после возврата основной цикл просто
     * продолжает читать те же чанки.
     */
    private suspend fun speakInterruptible(
        audio: AudioRecord,
        text: String,
        settings: JarvisSettings
    ): Boolean {
        val stopWords = BargeInPhrases.parse(settings.voiceStopWords)
        val recognizer = bargeInModel?.let { model ->
            runCatching {
                Recognizer(model, SAMPLE_RATE.toFloat(), BargeInPhrases.grammar(stopWords))
            }.getOrNull()
        }
        if (recognizer == null) {
            Timber.w("Barge-in recognizer unavailable, speaking without interruption")
            runCatching { speaker.speak(text, settings.ttsSentenceChunks) }
            return false
        }

        val finished = CompletableDeferred<Unit>()
        val speechJob = scope.launch {
            runCatching { speaker.speak(text, settings.ttsSentenceChunks) }
            finished.complete(Unit)
        }

        val buffer = ByteArray(MAX_CHUNK_BYTES)
        val chunkMs = settings.chunkMs.coerceIn(40, MAX_CHUNK_MS)
        val startedAt = SystemClock.elapsedRealtime()
        val loudGate = LoudnessGate(
            requiredMs = settings.voiceInterruptHoldMs.coerceIn(100, 2000).toLong(),
            chunkMs = chunkMs.toLong()
        )
        val guardMs = settings.bargeInGuardMs.coerceIn(0, 2000).toLong()
        val loudThreshold = settings.voiceInterruptRms.coerceIn(300, 4000).toDouble()
        var interrupted = false

        try {
            while (scope.isActive && running && !finished.isCompleted) {
                val read = audio.read(buffer, 0, chunkBytes(chunkMs))
                if (read <= 0) {
                    delay(20)
                    continue
                }
                val level = rms(buffer, read)
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                val endpoint = recognizer.acceptWaveForm(buffer, read)
                val partial = extract(recognizer.partialResult, "partial")

                // Первые миллисекунды TTS — хвост эха и щелчок старта: не слушаем.
                if (elapsed < guardMs) {
                    loudGate.reset()
                    if (endpoint) runCatching { recognizer.result }
                    continue
                }

                if (settings.voiceInterruptLoud && loudGate.feed(level, loudThreshold)) {
                    interrupted = true
                    Timber.i("Barge-in: loud speech (%.0f > %.0f)", level, loudThreshold)
                    break
                }

                if (level > liveSettings.wakeRmsThreshold.toDouble() &&
                    partial.isNotBlank() &&
                    BargeInPhrases.matches(partial, stopWords)
                ) {
                    interrupted = true
                    Timber.i("Barge-in: stop word '%s'", partial)
                    break
                }

                if (endpoint) {
                    val finalText = extract(recognizer.result, "text")
                    if (BargeInPhrases.matches(finalText, stopWords)) {
                        interrupted = true
                        Timber.i("Barge-in: stop word '%s'", finalText)
                        break
                    }
                }
            }
        } finally {
            if (interrupted) runCatching { speaker.stop() }
            speechJob.join()
            runCatching { recognizer.close() }
        }

        if (interrupted) beep()
        return interrupted
    }

    private fun stopSpeakingInternal() {
        runCatching { speaker.stop() }
        followUpUntil = 0
        if (running) setPhase(JarvisPhase.LISTENING_WAKE)
        updateNotification(getString(R.string.notif_listening))
    }

    // ---------------------------------------------------------------- helpers

    private fun loadModel(path: String): Model? = ModelRepository.get(path)

    private fun openAudio(inputKey: String): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuffer, MAX_CHUNK_BYTES * 4)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        speaker.useVoiceCommunication = false
        applyPreferredInput(record, inputKey)
        applyAudioEffects(record, liveSettings.echoCancellation, liveSettings.noiseSuppression)
        return record
    }

    /**
     * Включает системные эхоподавление и шумоподавление для текущей сессии записи.
     * На части устройств эффекты недоступны или применяются только к
     * VOICE_COMMUNICATION — тогда просто логируем и работаем без них.
     */
    private fun applyAudioEffects(record: AudioRecord, echo: Boolean, noise: Boolean) {
        if (record.audioSessionId == effectsSessionId && echo == effectsEcho && noise == effectsNoise) {
            return
        }
        releaseAudioEffects()
        if (echo && AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching { AcousticEchoCanceler.create(record.audioSessionId) }
                .getOrNull()
            val enabled = runCatching { echoCanceler?.enabled = true }.isSuccess
            Timber.i("AEC: %s (enabled=%s)", echoCanceler != null, enabled)
        }
        if (noise && NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching { NoiseSuppressor.create(record.audioSessionId) }
                .getOrNull()
            val enabled = runCatching { noiseSuppressor?.enabled = true }.isSuccess
            Timber.i("NS: %s (enabled=%s)", noiseSuppressor != null, enabled)
        }
        effectsSessionId = record.audioSessionId
        effectsEcho = echo
        effectsNoise = noise
    }

    private fun releaseAudioEffects() {
        runCatching { echoCanceler?.enabled = false }
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.enabled = false }
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        effectsSessionId = 0
        effectsEcho = false
        effectsNoise = false
    }

    private fun applyPreferredInput(record: AudioRecord, key: String) {
        if (key.isBlank()) {
            speaker.useVoiceCommunication = false
            releaseAudioRouting()
            return
        }
        val manager = getSystemService(AudioManager::class.java) ?: return
        val device = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { MicDevices.keyOf(it) == key }
        }.getOrNull() ?: run {
            Timber.w("Selected microphone not found: %s", key)
            return
        }
        val applied = runCatching { record.setPreferredDevice(device) }.getOrDefault(false)
        Timber.i("Preferred mic: %s -> %s (applied=%s)", key, device.productName, applied)

        val isBluetooth = device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        speaker.useVoiceCommunication = isBluetooth
        if (isBluetooth) {
            runCatching {
                manager.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    manager.setCommunicationDevice(device)
                } else {
                    @Suppress("DEPRECATION")
                    manager.startBluetoothSco()
                    @Suppress("DEPRECATION")
                    manager.isBluetoothScoOn = true
                }
            }.onFailure { Timber.w(it, "Bluetooth routing failed") }
        } else {
            releaseAudioRouting()
        }
    }

    private fun releaseAudioRouting() {
        runCatching {
            val manager = getSystemService(AudioManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                manager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                manager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                manager.isBluetoothScoOn = false
            }
            manager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun wakeGrammar(wakeWord: String): String {
        val word = WakeWordMatcher.normalize(wakeWord).ifEmpty { "джарвис" }
        return "[\"$word\", \"[unk]\"]"
    }

    private fun extract(json: String, key: String): String =
        runCatching { JSONObject(json).optString(key, "") }.getOrDefault("")

    private fun stripPrefix(text: String, vararg prefixes: String): String {
        val lower = text.lowercase()
        val prefix = prefixes.firstOrNull { lower.startsWith(it) } ?: return text
        return text.substring(prefix.length).trim(' ', ',', '.', ':', '!', '-')
    }

    private fun rms(buffer: ByteArray, length: Int): Double {
        if (length < 2) return 0.0
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val sample = ((buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xFF)).toShort()
            sum += (sample * sample).toDouble()
            count++
            i += 2
        }
        return if (count == 0) 0.0 else kotlin.math.sqrt(sum / count)
    }

    private fun setupMediaSession() {
        val session = MediaSession(this, "Jarvis")
        session.setCallback(object : MediaSession.Callback() {
            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                if (event != null && event.action == KeyEvent.ACTION_DOWN) {
                    when (event.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_HEADSETHOOK,
                        KeyEvent.KEYCODE_MEDIA_PLAY,
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            onMediaButton()
                            return true
                        }
                    }
                }
                return super.onMediaButtonEvent(mediaButtonIntent)
            }

            override fun onPlay() = onMediaButton()

            override fun onPause() = onMediaButton()
        })
        session.setFlags(
            MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE
                )
                .setState(PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
        session.isActive = true
        runCatching {
            session.setMediaButtonReceiver(
                PendingIntent.getBroadcast(
                    this,
                    3,
                    Intent(this, JarvisMediaButtonReceiver::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
        }
        mediaSession = session
        Timber.i("MediaSession active")
    }

    private fun onMediaButton() {
        when (UiPrefs.mediaButtonAction(this)) {
            "command" -> {
                Timber.i("Media button: one-shot command")
                commandRequested = true
                beep()
            }
            "ignore" -> Timber.i("Media button ignored by setting")
            else -> {
                Timber.i("Media button: turning listening off")
                stopSelf()
            }
        }
    }

    private fun beep(at: Long = SystemClock.elapsedRealtime()) {
        Timber.i("Beep at %d", at)
        runCatching { tone?.startTone(ToneGenerator.TONE_PROP_ACK, 140) }
    }

    private fun maybeOpenUi(settings: JarvisSettings) {
        if (!settings.autoOpen) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Timber.w("autoOpen is on but overlay permission is missing")
            return
        }
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }.onFailure { Timber.e(it, "startActivity from background failed") }
    }

    private fun setPhase(phase: JarvisPhase) {
        JarvisState.update { it.copy(phase = phase, running = true) }
        ListeningRegistry.set(this, true)
        updatePlaybackState(playing = true)
        refreshSurfaces()
    }

    private fun updatePlaybackState(playing: Boolean) {
        val session = mediaSession ?: return
        runCatching {
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or
                            PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE
                    )
                    .setState(
                        if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        1f
                    )
                    .build()
            )
        }
    }

    private fun refreshSurfaces() {
        val tile = runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, JarvisTileService::class.java)
            )
        }
        Timber.d("Tile refresh requested: %s", tile.isSuccess)
        WidgetUpdater.request(this)
    }

    private fun fail(message: String) {
        Timber.e("Jarvis stopped: %s", message)
        ListeningRegistry.set(this, false)
        JarvisState.update { it.copy(running = false, phase = JarvisPhase.ERROR, error = message) }
        updateNotification(message)
        stopSelf()
    }

    // ---------------------------------------------------------------- notification

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            channel.setShowBadge(false)
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val actionIntent = if (running) {
            PendingIntent.getBroadcast(
                this,
                1,
                Intent(this, JarvisControlReceiver::class.java)
                    .setAction(JarvisControlReceiver.ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else {
            PendingIntent.getActivity(
                this,
                2,
                MainActivity.startIntent(this),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_jarvis)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                0,
                if (running) getString(R.string.notif_stop) else getString(R.string.notif_start),
                actionIntent
            )
            .build()
    }

    private fun startForegroundWithNotification(text: String) {
        val notification = buildNotification(text)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foregroundReady = true
            ListeningRegistry.set(this, true)
        } catch (e: Exception) {
            Timber.e(e, "startForeground failed (background start?)")
            JarvisState.update {
                it.copy(
                    running = false,
                    phase = JarvisPhase.ERROR,
                    error = "Микрофон нельзя включить из фона. Открой приложение и нажми «Включить»."
                )
            }
            stopSelf()
        }
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private object ModelCachePlaceholder

    companion object {
        private const val CHANNEL_ID = "jarvis_listening"
        private const val NOTIFICATION_ID = 42
        private const val SAMPLE_RATE = 16000
        /** 16 кГц PCM16 mono = 32 байта на миллисекунду. */
        private const val BYTES_PER_MS = 32
        private const val MAX_CHUNK_MS = 200
        private const val MAX_CHUNK_BYTES = MAX_CHUNK_MS * BYTES_PER_MS
        private fun chunkBytes(ms: Int): Int = ms.coerceIn(40, MAX_CHUNK_MS) * BYTES_PER_MS

        @Volatile
        private var pendingCommand = false

        @Volatile
        private var instanceRef: JarvisService? = null

        /** Stops the current TTS utterance (button / media key). */
        fun stopSpeaking(context: Context) {
            instanceRef?.stopSpeakingInternal()
        }

        /** Entry point for the media-button broadcast fallback. */
        fun onMediaButtonPressed(context: Context) {
            val service = instanceRef
            if (service != null && service.running) {
                service.onMediaButton()
                return
            }
            when (UiPrefs.mediaButtonAction(context)) {
                "command" -> requestCommand(context)
                "ignore" -> Timber.i("Media button ignored (service not running)")
                else -> start(context)
            }
        }

        /** Headset button / assistant gesture: start listening for one command. */
        fun requestCommand(context: Context) {
            val service = instanceRef
            if (service != null && service.running) {
                service.commandRequested = true
                service.beep()
            } else {
                pendingCommand = true
                start(context)
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, JarvisService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure {
                    Timber.e(it, "startForegroundService failed")
                    JarvisState.update { status ->
                        status.copy(
                            running = false,
                            phase = JarvisPhase.ERROR,
                            error = "Не удалось запустить прослушивание. Открой приложение."
                        )
                    }
                }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, JarvisService::class.java))
        }
    }
}
