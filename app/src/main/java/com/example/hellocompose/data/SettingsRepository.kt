package com.example.hellocompose.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.hellocompose.speech.SpeechModels
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "jarvis_settings")

data class JarvisSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val apiKey: String = "",
    val model: String = DEFAULT_MODEL,
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    /** Основной мастер-промпт из библиотеки: чат, голос и расписания. */
    val promptPresetId: String = "",
    /** "auto" | "changes" | "ask_all". */
    val agentAutonomy: String = "auto",
    val agentMaxSteps: Int = 8,
    val agentMaxSeconds: Int = 90,
    val agentMaxToolCalls: Int = 12,
    /** Тариф для оценки стоимости в журнале запусков, $ за 1 млн токенов. */
    val inputPricePerMillion: String = "0.30",
    val outputPricePerMillion: String = "1.20",
    val wakeWord: String = DEFAULT_WAKE_WORD,
    val autoOpen: Boolean = false,
    val openUiOnVoiceCommand: Boolean = false,
    /** "auto" — голосовой запрос говорит, текст молчит; "always"; "never". */
    val voiceReplyMode: String = "auto",
    /** После голосового ответа слушать продолжение без кодового слова. */
    val followUpEnabled: Boolean = true,
    /** Сколько секунд слушать продолжение диалога после ответа. */
    val followUpSeconds: Int = 10,
    /** Пауза тишины (мс), завершающая запись команды. */
    val commandSilenceMs: Int = 1200,
    /** Перебивать озвучку голосом: стоп-слова и/или громкая речь. */
    val voiceInterruptEnabled: Boolean = true,
    /** Любая громкая речь обрывает ответ; выключается, если ловит эхо динамика. */
    val voiceInterruptLoud: Boolean = true,
    /** Слова-остановки через запятую. Пусто — значения по умолчанию. */
    val voiceStopWords: String = "стоп, тихо, замолчи, хватит",
    /** Порог громкости для перебивания громкой речью (RMS). */
    val voiceInterruptRms: Int = 1500,
    /** Сколько миллисекунд держать громкую речь, прежде чем оборвать ответ. */
    val voiceInterruptHoldMs: Int = 300,
    /** Задержка после старта TTS, когда эхо ещё не слушаем. */
    val bargeInGuardMs: Int = 400,
    /** Длительность одного аудиочанка распознавания, мс. */
    val chunkMs: Int = 100,
    /** Минимальная длительность записи команды, мс. */
    val commandMinMs: Int = 700,
    /** Максимальная длительность записи команды, с. */
    val commandMaxSeconds: Int = 15,
    /** Пауза после ответа, прежде чем принимать продолжение, мс. */
    val followUpCooldownMs: Int = 800,
    /** Кулдаун после срабатывания кодового слова, мс. */
    val wakeCooldownMs: Int = 4000,
    /** Не чаще одного срабатывания кодового слова за этот интервал, мс. */
    val wakeMinIntervalMs: Int = 4000,
    /** Сколько помнить громкость перед срабатыванием кодового слова, мс. */
    val wakeLoudWindowMs: Int = 1500,
    /** Системное эхоподавление (AEC) на микрофоне. */
    val echoCancellation: Boolean = true,
    /** Системное шумоподавление (NS) на микрофоне. */
    val noiseSuppression: Boolean = true,
    /** Детектор речи (VAD) вместо простого порога громкости. */
    val vadEnabled: Boolean = true,
    /** Чувствительность VAD: множитель порога к шуму ×10 (20…60). */
    val vadSensitivity: Int = 30,
    /** Сколько миллисекунд тишины VAD ждёт перед «речь закончилась». */
    val vadHangoverMs: Int = 300,
    /** Словарь замен: «слышит = писать», по правилу на строку. */
    val speechReplacements: String = "",
    /** Озвучивать ответ по предложениям, начиная раньше. */
    val ttsSentenceChunks: Boolean = true,
    /** Утренняя сводка: просроченные задачи, напоминания и открытые задачи. */
    val proactiveEnabled: Boolean = false,
    /** Время утренней сводки в минутах от полуночи. */
    val proactiveMinute: Int = 9 * 60,
    /** Вечерний дайджест: итоги дня и планы на завтра. */
    val eveningDigestEnabled: Boolean = false,
    val eveningDigestMinute: Int = 20 * 60,
    /** Событийные триггеры: просроченные задачи и календарь. */
    val triggersEnabled: Boolean = true,
    val triggerOverdueTasks: Boolean = true,
    val triggerCalendarSoon: Boolean = true,
    /** GPS: напоминать, когда пользователь рядом с сохранённым местом. */
    val triggerNearbyPlaces: Boolean = false,
    /** Bluetooth: напоминать, когда подключается устройство. */
    val triggerBluetooth: Boolean = false,
    /** Пусто — любое устройство; иначе часть названия. */
    val triggerBluetoothName: String = "",
    /** «В машине»: автомобильный док или Bluetooth-аудио машины. */
    val triggerCar: Boolean = false,
    /** Тихие часы для проактивных уведомлений (не для будильников/таймеров). */
    val quietHoursEnabled: Boolean = true,
    val quietStartMinute: Int = 23 * 60,
    val quietEndMinute: Int = 8 * 60,
    /** Автоматически выделять и запоминать факты из диалога. */
    val memoryAutoCapture: Boolean = true,
    /** Сетевые инструменты агента: поиск, чтение страниц, SSH и MCP. */
    val securityAllowNetwork: Boolean = true,
    /** Всегда спрашивать подтверждение перед загрузкой файла по SSH. */
    val securityConfirmSshUploads: Boolean = true,
    /** Спрашивать подтверждение перед записью и удалением файлов телефона. */
    val securityConfirmPhoneWrites: Boolean = true,
    /** Разрешить HTML-карточкам грузить картинки и стили из интернета. */
    val securityHtmlNetwork: Boolean = false,
    /** Выполнять JavaScript в HTML-карточках. */
    val securityHtmlScripts: Boolean = true,
    /** Запретить скриншоты и показ в recent apps (FLAG_SECURE). */
    val securityScreenProtection: Boolean = false,
    /** Тема виджета: "dark" | "light". */
    val widgetTheme: String = "dark",
    val voiceName: String = "",
    /** Пакет движка синтеза; пусто — системный движок по умолчанию. */
    val ttsEngine: String = "",
    /** 0 = unload models when the service stops, 5/15 = minutes, -1 = keep until process death. */
    val modelKeepAliveMinutes: Int = 0,
    /** RMS gate for wake word / command capture. Higher = less sensitive. */
    val wakeRmsThreshold: Int = 500,
    /** "toggle" = on/off, "command" = one request, "ignore" = do nothing. */
    val mediaButtonAction: String = "toggle",
    /** MCP server URLs, one per line (Streamable HTTP). */
    val mcpServers: String = "",
    /** JSON map tool -> "off" | "ask" | "allow". */
    val toolModes: String = "",
    /** Пользовательские инструменты create_tool. */
    val customToolsEnabled: Boolean = true,
    /** Встроенный Python (Chaquopy) для инструмента python_exec. */
    val pythonEnabled: Boolean = false,
    /** Разрешить Python-коду открывать сеть. */
    val pythonAllowNetwork: Boolean = false,
    /** Разрешить Python-коду запускать процессы и системные команды. */
    val pythonAllowProcesses: Boolean = false,
    /** Таймаут python_exec, секунды. */
    val pythonTimeoutSeconds: Int = 10,
    /** Максимальный размер кода python_exec, символов. */
    val pythonMaxCodeChars: Int = 20_000,
    /** Максимальный вывод python_exec, символов. */
    val pythonMaxOutputChars: Int = 16_000,
    /** Максимальный текст ошибки python_exec, символов. */
    val pythonMaxErrorChars: Int = 4_000,
    val modelId: String = SpeechModels.DEFAULT_ID,
    val inputDeviceKey: String = "",
    /** Первый запуск: экран настройки уже пройден или пропущен. */
    val onboardingDone: Boolean = false,
    /** "dark" | "light". */
    val themeMode: String = "dark",
    /** Акцентный цвет тёмной темы, #RRGGBB. */
    val accentDark: String = "#3B5CF6",
    /** Акцентный цвет светлой темы, #RRGGBB. */
    val accentLight: String = "#3B5CF6",
    /** JSON с настройками поведения AgentProfile. */
    val agentProfile: String = "",
    /** Несколько провайдеров; пустой список означает «взять legacy-поля». */
    val providers: List<AiProvider> = emptyList(),
    val activeProviderId: String = "",
    val activeModel: String = ""
) {
    /** Все провайдеры: сохранённые или один из старых полей. */
    val allProviders: List<AiProvider>
        get() = providers.ifEmpty {
            listOf(
                ProviderPresets.legacy(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    model = model,
                    inputPrice = inputPricePerMillion,
                    outputPrice = outputPricePerMillion
                )
            )
        }

    val resolvedProvider: AiProvider
        get() {
            val all = allProviders
            return all.firstOrNull { it.id == activeProviderId } ?: all.first()
        }

    val resolvedModel: AiModel
        get() {
            val provider = resolvedProvider
            return provider.model(activeModel)
                ?: provider.models.firstOrNull()
                ?: AiModel(model, model, inputPricePerMillion, outputPricePerMillion)
        }

    val resolvedBaseUrl: String get() = resolvedProvider.baseUrl
    val resolvedApiKey: String get() = resolvedProvider.apiKey
    val resolvedModelId: String get() = resolvedModel.id
    val resolvedProviderId: String get() = resolvedProvider.id

    /** Ветка или расписание может работать своей моделью, не меняя глобальную. */
    fun forSelection(providerId: String?, model: String?): JarvisSettings {
        val all = allProviders
        val provider = providerId?.takeIf { id -> all.any { it.id == id } }
            ?.let { id -> all.first { it.id == id } }
            ?: resolvedProvider
        val targetModel = model?.takeIf { id -> provider.models.any { it.id == id } }
            ?: provider.models.firstOrNull()?.id
            ?: resolvedModelId
        return copy(
            activeProviderId = provider.id,
            activeModel = targetModel,
            baseUrl = provider.baseUrl,
            apiKey = provider.apiKey,
            model = targetModel
        )
    }

    fun providerById(id: String?): AiProvider? =
        id?.let { wanted -> allProviders.firstOrNull { it.id == wanted } }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_MODEL = "deepseek-chat"
        const val DEFAULT_WAKE_WORD = "джарвис"
        const val DEFAULT_SYSTEM_PROMPT =
            "Ты — Друг, спокойный и надёжный личный ассистент. " +
                "Говори по-русски, обращайся к пользователю на «вы», уважительно и по-человечески, " +
                "без канцелярита и лишнего пафоса. Будь тёплым, но не навязчивым; юмор — " +
                "уместный и короткий. Сначала помоги делом, потом объясняй."
        /** Старый дефолт: заменяем только если пользователь его не менял. */
        const val LEGACY_SYSTEM_PROMPT =
            "Ты — Друг, голосовой ассистент как у Железного человека. " +
                "Отвечай по-русски, кратко и по делу (1–3 предложения), без markdown и списков, " +
                "потому что ответ будет прочитан вслух."
    }
}

interface SettingsSource {
    suspend fun current(): JarvisSettings
}

class SettingsRepository(private val context: Context) : SettingsSource {

    private val secrets = SecretStore(context)

    object Keys {
        val baseUrl = stringPreferencesKey("base_url")
        val apiKey = stringPreferencesKey("api_key")
        val model = stringPreferencesKey("model")
        val systemPrompt = stringPreferencesKey("system_prompt")
        val promptPresetId = stringPreferencesKey("prompt_preset_id")
        val agentAutonomy = stringPreferencesKey("agent_autonomy")
        val agentMaxSteps = intPreferencesKey("agent_max_steps")
        val agentMaxSeconds = intPreferencesKey("agent_max_seconds")
        val agentMaxToolCalls = intPreferencesKey("agent_max_tool_calls")
        val inputPricePerMillion = stringPreferencesKey("input_price_per_million")
        val outputPricePerMillion = stringPreferencesKey("output_price_per_million")
        val wakeWord = stringPreferencesKey("wake_word")
        val autoOpen = booleanPreferencesKey("auto_open")
        val openUiVoiceCommand = booleanPreferencesKey("open_ui_voice_command")
        /** Старый переключатель; читается только для миграции. */
        val legacySpeakEnabled = booleanPreferencesKey("speak_enabled")
        val voiceReplyMode = stringPreferencesKey("voice_reply_mode")
        val followUpEnabled = booleanPreferencesKey("follow_up_enabled")
        val followUpSeconds = intPreferencesKey("follow_up_seconds")
        val commandSilenceMs = intPreferencesKey("command_silence_ms")
        val voiceInterruptEnabled = booleanPreferencesKey("voice_interrupt_enabled")
        val voiceInterruptLoud = booleanPreferencesKey("voice_interrupt_loud")
        val voiceStopWords = stringPreferencesKey("voice_stop_words")
        val voiceInterruptRms = intPreferencesKey("voice_interrupt_rms")
        val voiceInterruptHoldMs = intPreferencesKey("voice_interrupt_hold_ms")
        val bargeInGuardMs = intPreferencesKey("barge_in_guard_ms")
        val chunkMs = intPreferencesKey("audio_chunk_ms")
        val commandMinMs = intPreferencesKey("command_min_ms")
        val commandMaxSeconds = intPreferencesKey("command_max_seconds")
        val followUpCooldownMs = intPreferencesKey("follow_up_cooldown_ms")
        val wakeCooldownMs = intPreferencesKey("wake_cooldown_ms")
        val wakeMinIntervalMs = intPreferencesKey("wake_min_interval_ms")
        val wakeLoudWindowMs = intPreferencesKey("wake_loud_window_ms")
        val echoCancellation = booleanPreferencesKey("audio_echo_cancel")
        val noiseSuppression = booleanPreferencesKey("audio_noise_suppress")
        val vadEnabled = booleanPreferencesKey("vad_enabled")
        val vadSensitivity = intPreferencesKey("vad_sensitivity")
        val vadHangoverMs = intPreferencesKey("vad_hangover_ms")
        val speechReplacements = stringPreferencesKey("speech_replacements")
        val ttsSentenceChunks = booleanPreferencesKey("tts_sentence_chunks")
        val ttsEngine = stringPreferencesKey("tts_engine")
        val proactiveEnabled = booleanPreferencesKey("proactive_enabled")
        val proactiveMinute = intPreferencesKey("proactive_minute")
        val eveningDigestEnabled = booleanPreferencesKey("evening_digest_enabled")
        val eveningDigestMinute = intPreferencesKey("evening_digest_minute")
        val triggersEnabled = booleanPreferencesKey("triggers_enabled")
        val triggerOverdueTasks = booleanPreferencesKey("trigger_overdue_tasks")
        val triggerCalendarSoon = booleanPreferencesKey("trigger_calendar_soon")
        val triggerNearbyPlaces = booleanPreferencesKey("trigger_nearby_places")
        val triggerBluetooth = booleanPreferencesKey("trigger_bluetooth")
        val triggerBluetoothName = stringPreferencesKey("trigger_bluetooth_name")
        val triggerCar = booleanPreferencesKey("trigger_car")
        val memoryAutoCapture = booleanPreferencesKey("memory_auto_capture")
        val securityAllowNetwork = booleanPreferencesKey("security_allow_network")
        val securityConfirmSshUploads = booleanPreferencesKey("security_confirm_ssh_uploads")
        val securityConfirmPhoneWrites = booleanPreferencesKey("security_confirm_phone_writes")
        val securityHtmlNetwork = booleanPreferencesKey("security_html_network")
        val securityHtmlScripts = booleanPreferencesKey("security_html_scripts")
        val securityScreenProtection = booleanPreferencesKey("security_screen_protection")
        val widgetTheme = stringPreferencesKey("widget_theme")
        val quietHoursEnabled = booleanPreferencesKey("quiet_hours_enabled")
        val quietStartMinute = intPreferencesKey("quiet_start_minute")
        val quietEndMinute = intPreferencesKey("quiet_end_minute")
        val keepModels = intPreferencesKey("model_keep_alive_minutes")
        val wakeRms = intPreferencesKey("wake_rms_threshold")
        val mediaButton = stringPreferencesKey("media_button_action")
        val mcpServers = stringPreferencesKey("mcp_servers")
        val toolModes = stringPreferencesKey("tool_modes")
        val customToolsEnabled = booleanPreferencesKey("custom_tools_enabled")
        val pythonEnabled = booleanPreferencesKey("python_enabled")
        val pythonAllowNetwork = booleanPreferencesKey("python_allow_network")
        val pythonAllowProcesses = booleanPreferencesKey("python_allow_processes")
        val pythonTimeoutSeconds = intPreferencesKey("python_timeout_seconds")
        val pythonMaxCodeChars = intPreferencesKey("python_max_code_chars")
        val pythonMaxOutputChars = intPreferencesKey("python_max_output_chars")
        val pythonMaxErrorChars = intPreferencesKey("python_max_error_chars")
        val voiceName = stringPreferencesKey("voice_name")
        val modelId = stringPreferencesKey("model_id")
        val inputDeviceKey = stringPreferencesKey("input_device_key")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val themeMode = stringPreferencesKey("theme_mode")
        val accentDark = stringPreferencesKey("accent_dark")
        val accentLight = stringPreferencesKey("accent_light")
        val agentProfile = stringPreferencesKey("agent_profile")
        val providers = stringPreferencesKey("ai_providers")
        val activeProviderId = stringPreferencesKey("active_provider_id")
        val activeModel = stringPreferencesKey("active_model")
        val themeRedesign = booleanPreferencesKey("theme_redesign_applied")
    }

    val settings: Flow<JarvisSettings> = context.dataStore.data.map { p ->
        JarvisSettings(
            baseUrl = p[Keys.baseUrl] ?: JarvisSettings.DEFAULT_BASE_URL,
            apiKey = secrets.decrypt(p[Keys.apiKey] ?: ""),
            model = p[Keys.model] ?: JarvisSettings.DEFAULT_MODEL,
            systemPrompt = p[Keys.systemPrompt] ?: JarvisSettings.DEFAULT_SYSTEM_PROMPT,
            promptPresetId = p[Keys.promptPresetId] ?: "",
            agentAutonomy = p[Keys.agentAutonomy] ?: "auto",
            agentMaxSteps = p[Keys.agentMaxSteps] ?: 8,
            agentMaxSeconds = p[Keys.agentMaxSeconds] ?: 90,
            agentMaxToolCalls = p[Keys.agentMaxToolCalls] ?: 12,
            inputPricePerMillion = p[Keys.inputPricePerMillion] ?: "0.30",
            outputPricePerMillion = p[Keys.outputPricePerMillion] ?: "1.20",
            wakeWord = p[Keys.wakeWord] ?: JarvisSettings.DEFAULT_WAKE_WORD,
            autoOpen = p[Keys.autoOpen] ?: false,
            openUiOnVoiceCommand = p[Keys.openUiVoiceCommand] ?: false,
            voiceReplyMode = p[Keys.voiceReplyMode]
                ?: if (p[Keys.legacySpeakEnabled] == false) "never" else "auto",
            followUpEnabled = p[Keys.followUpEnabled] ?: true,
            followUpSeconds = (p[Keys.followUpSeconds] ?: 10).coerceIn(3, 60),
            commandSilenceMs = (p[Keys.commandSilenceMs] ?: 1200).coerceIn(400, 5000),
            voiceInterruptEnabled = p[Keys.voiceInterruptEnabled] ?: true,
            voiceInterruptLoud = p[Keys.voiceInterruptLoud] ?: true,
            voiceStopWords = p[Keys.voiceStopWords] ?: "стоп, тихо, замолчи, хватит",
            voiceInterruptRms = (p[Keys.voiceInterruptRms] ?: 1500).coerceIn(300, 4000),
            voiceInterruptHoldMs = (p[Keys.voiceInterruptHoldMs] ?: 300).coerceIn(100, 2000),
            bargeInGuardMs = (p[Keys.bargeInGuardMs] ?: 400).coerceIn(0, 2000),
            chunkMs = (p[Keys.chunkMs] ?: 100).coerceIn(40, 200),
            commandMinMs = (p[Keys.commandMinMs] ?: 700).coerceIn(300, 5000),
            commandMaxSeconds = (p[Keys.commandMaxSeconds] ?: 15).coerceIn(3, 120),
            followUpCooldownMs = (p[Keys.followUpCooldownMs] ?: 800).coerceIn(0, 3000),
            wakeCooldownMs = (p[Keys.wakeCooldownMs] ?: 4000).coerceIn(500, 15000),
            wakeMinIntervalMs = (p[Keys.wakeMinIntervalMs] ?: 4000).coerceIn(500, 15000),
            wakeLoudWindowMs = (p[Keys.wakeLoudWindowMs] ?: 1500).coerceIn(500, 5000),
            echoCancellation = p[Keys.echoCancellation] ?: true,
            noiseSuppression = p[Keys.noiseSuppression] ?: true,
            vadEnabled = p[Keys.vadEnabled] ?: true,
            vadSensitivity = (p[Keys.vadSensitivity] ?: 30).coerceIn(15, 60),
            vadHangoverMs = (p[Keys.vadHangoverMs] ?: 300).coerceIn(100, 1000),
            speechReplacements = p[Keys.speechReplacements] ?: "",
            ttsSentenceChunks = p[Keys.ttsSentenceChunks] ?: true,
            ttsEngine = p[Keys.ttsEngine] ?: "",
            proactiveEnabled = p[Keys.proactiveEnabled] ?: false,
            proactiveMinute = (p[Keys.proactiveMinute] ?: (9 * 60)).coerceIn(0, 1439),
            eveningDigestEnabled = p[Keys.eveningDigestEnabled] ?: false,
            eveningDigestMinute = (p[Keys.eveningDigestMinute] ?: (20 * 60)).coerceIn(0, 1439),
            triggersEnabled = p[Keys.triggersEnabled] ?: true,
            triggerOverdueTasks = p[Keys.triggerOverdueTasks] ?: true,
            triggerCalendarSoon = p[Keys.triggerCalendarSoon] ?: true,
            triggerNearbyPlaces = p[Keys.triggerNearbyPlaces] ?: false,
            triggerBluetooth = p[Keys.triggerBluetooth] ?: false,
            triggerBluetoothName = p[Keys.triggerBluetoothName] ?: "",
            triggerCar = p[Keys.triggerCar] ?: false,
            memoryAutoCapture = p[Keys.memoryAutoCapture] ?: true,
            securityAllowNetwork = p[Keys.securityAllowNetwork] ?: true,
            securityConfirmSshUploads = p[Keys.securityConfirmSshUploads] ?: true,
            securityConfirmPhoneWrites = p[Keys.securityConfirmPhoneWrites] ?: true,
            securityHtmlNetwork = p[Keys.securityHtmlNetwork] ?: false,
            securityHtmlScripts = p[Keys.securityHtmlScripts] ?: true,
            securityScreenProtection = p[Keys.securityScreenProtection] ?: false,
            widgetTheme = p[Keys.widgetTheme] ?: "dark",
            quietHoursEnabled = p[Keys.quietHoursEnabled] ?: true,
            quietStartMinute = (p[Keys.quietStartMinute] ?: (23 * 60)).coerceIn(0, 1439),
            quietEndMinute = (p[Keys.quietEndMinute] ?: (8 * 60)).coerceIn(0, 1439),
            voiceName = p[Keys.voiceName] ?: "",
            modelKeepAliveMinutes = p[Keys.keepModels] ?: 0,
            wakeRmsThreshold = p[Keys.wakeRms] ?: 500,
            mediaButtonAction = p[Keys.mediaButton] ?: "toggle",
            mcpServers = p[Keys.mcpServers] ?: "",
            toolModes = p[Keys.toolModes] ?: "",
            customToolsEnabled = p[Keys.customToolsEnabled] ?: true,
            pythonEnabled = p[Keys.pythonEnabled] ?: false,
            pythonAllowNetwork = p[Keys.pythonAllowNetwork] ?: false,
            pythonAllowProcesses = p[Keys.pythonAllowProcesses] ?: false,
            pythonTimeoutSeconds = (p[Keys.pythonTimeoutSeconds] ?: 10).coerceIn(1, 300),
            pythonMaxCodeChars = (p[Keys.pythonMaxCodeChars] ?: 20_000).coerceIn(1_000, 200_000),
            pythonMaxOutputChars = (p[Keys.pythonMaxOutputChars] ?: 16_000).coerceIn(500, 200_000),
            pythonMaxErrorChars = (p[Keys.pythonMaxErrorChars] ?: 4_000).coerceIn(500, 50_000),
            modelId = p[Keys.modelId] ?: SpeechModels.DEFAULT_ID,
            inputDeviceKey = p[Keys.inputDeviceKey] ?: "",
            onboardingDone = p[Keys.onboardingDone] ?: false,
            themeMode = p[Keys.themeMode] ?: "dark",
            accentDark = p[Keys.accentDark] ?: "#3B5CF6",
            accentLight = p[Keys.accentLight] ?: "#3B5CF6",
            agentProfile = p[Keys.agentProfile] ?: "",
            providers = AiProviderCodec.decode(p[Keys.providers] ?: "").map {
                it.copy(apiKey = secrets.decrypt(it.apiKey))
            },
            activeProviderId = p[Keys.activeProviderId] ?: "",
            activeModel = p[Keys.activeModel] ?: ""
        )
    }

    override suspend fun current(): JarvisSettings = settings.first()

    suspend fun save(value: JarvisSettings) {
        context.dataStore.edit { p ->
            p[Keys.baseUrl] = value.resolvedBaseUrl
            p[Keys.apiKey] = secrets.encrypt(value.resolvedApiKey)
            p[Keys.model] = value.resolvedModelId
            p[Keys.systemPrompt] = value.systemPrompt
            p[Keys.promptPresetId] = value.promptPresetId
            p[Keys.agentAutonomy] = value.agentAutonomy
            p[Keys.agentMaxSteps] = value.agentMaxSteps
            p[Keys.agentMaxSeconds] = value.agentMaxSeconds
            p[Keys.agentMaxToolCalls] = value.agentMaxToolCalls
            p[Keys.inputPricePerMillion] = value.inputPricePerMillion
            p[Keys.outputPricePerMillion] = value.outputPricePerMillion
            p[Keys.wakeWord] = value.wakeWord
            p[Keys.autoOpen] = value.autoOpen
            p[Keys.openUiVoiceCommand] = value.openUiOnVoiceCommand
            p[Keys.voiceReplyMode] = value.voiceReplyMode
            p[Keys.followUpEnabled] = value.followUpEnabled
            p[Keys.followUpSeconds] = value.followUpSeconds
            p[Keys.commandSilenceMs] = value.commandSilenceMs
            p[Keys.voiceInterruptEnabled] = value.voiceInterruptEnabled
            p[Keys.voiceInterruptLoud] = value.voiceInterruptLoud
            p[Keys.voiceStopWords] = value.voiceStopWords
            p[Keys.voiceInterruptRms] = value.voiceInterruptRms
            p[Keys.voiceInterruptHoldMs] = value.voiceInterruptHoldMs
            p[Keys.bargeInGuardMs] = value.bargeInGuardMs
            p[Keys.chunkMs] = value.chunkMs
            p[Keys.commandMinMs] = value.commandMinMs
            p[Keys.commandMaxSeconds] = value.commandMaxSeconds
            p[Keys.followUpCooldownMs] = value.followUpCooldownMs
            p[Keys.wakeCooldownMs] = value.wakeCooldownMs
            p[Keys.wakeMinIntervalMs] = value.wakeMinIntervalMs
            p[Keys.wakeLoudWindowMs] = value.wakeLoudWindowMs
            p[Keys.echoCancellation] = value.echoCancellation
            p[Keys.noiseSuppression] = value.noiseSuppression
            p[Keys.vadEnabled] = value.vadEnabled
            p[Keys.vadSensitivity] = value.vadSensitivity
            p[Keys.vadHangoverMs] = value.vadHangoverMs
            p[Keys.speechReplacements] = value.speechReplacements
            p[Keys.ttsSentenceChunks] = value.ttsSentenceChunks
            p[Keys.ttsEngine] = value.ttsEngine
            p[Keys.proactiveEnabled] = value.proactiveEnabled
            p[Keys.proactiveMinute] = value.proactiveMinute
            p[Keys.eveningDigestEnabled] = value.eveningDigestEnabled
            p[Keys.eveningDigestMinute] = value.eveningDigestMinute
            p[Keys.triggersEnabled] = value.triggersEnabled
            p[Keys.triggerOverdueTasks] = value.triggerOverdueTasks
            p[Keys.triggerCalendarSoon] = value.triggerCalendarSoon
            p[Keys.triggerNearbyPlaces] = value.triggerNearbyPlaces
            p[Keys.triggerBluetooth] = value.triggerBluetooth
            p[Keys.triggerBluetoothName] = value.triggerBluetoothName
            p[Keys.triggerCar] = value.triggerCar
            p[Keys.memoryAutoCapture] = value.memoryAutoCapture
            p[Keys.securityAllowNetwork] = value.securityAllowNetwork
            p[Keys.securityConfirmSshUploads] = value.securityConfirmSshUploads
            p[Keys.securityConfirmPhoneWrites] = value.securityConfirmPhoneWrites
            p[Keys.securityHtmlNetwork] = value.securityHtmlNetwork
            p[Keys.securityHtmlScripts] = value.securityHtmlScripts
            p[Keys.securityScreenProtection] = value.securityScreenProtection
            p[Keys.widgetTheme] = value.widgetTheme
            p[Keys.quietHoursEnabled] = value.quietHoursEnabled
            p[Keys.quietStartMinute] = value.quietStartMinute
            p[Keys.quietEndMinute] = value.quietEndMinute
            p[Keys.legacySpeakEnabled] = value.voiceReplyMode != "never"
            p[Keys.voiceName] = value.voiceName
            p[Keys.keepModels] = value.modelKeepAliveMinutes
            p[Keys.wakeRms] = value.wakeRmsThreshold
            p[Keys.mediaButton] = value.mediaButtonAction
            p[Keys.mcpServers] = value.mcpServers
            p[Keys.toolModes] = value.toolModes
            p[Keys.customToolsEnabled] = value.customToolsEnabled
            p[Keys.pythonEnabled] = value.pythonEnabled
            p[Keys.pythonAllowNetwork] = value.pythonAllowNetwork
            p[Keys.pythonAllowProcesses] = value.pythonAllowProcesses
            p[Keys.pythonTimeoutSeconds] = value.pythonTimeoutSeconds.coerceIn(1, 300)
            p[Keys.pythonMaxCodeChars] = value.pythonMaxCodeChars.coerceIn(1_000, 200_000)
            p[Keys.pythonMaxOutputChars] = value.pythonMaxOutputChars.coerceIn(500, 200_000)
            p[Keys.pythonMaxErrorChars] = value.pythonMaxErrorChars.coerceIn(500, 50_000)
            p[Keys.modelId] = value.modelId
            p[Keys.inputDeviceKey] = value.inputDeviceKey
            p[Keys.onboardingDone] = value.onboardingDone
            p[Keys.themeMode] = value.themeMode
            p[Keys.accentDark] = value.accentDark
            p[Keys.accentLight] = value.accentLight
            p[Keys.agentProfile] = value.agentProfile
            p[Keys.providers] = AiProviderCodec.encode(
                value.allProviders.map { provider ->
                    provider.copy(apiKey = secrets.encrypt(provider.apiKey))
                }
            )
            p[Keys.activeProviderId] = value.resolvedProviderId
            p[Keys.activeModel] = value.resolvedModelId
            p[Keys.themeRedesign] = true
        }
    }

    /** Одноразовые миграции: старый характер и старый оранжевый акцент. */
    suspend fun migrateDefaults() {
        val prefs = context.dataStore.data.first()
        val current = current()
        var next = current
        val legacyFormat = current.systemPrompt.contains("1–3 предложения") &&
            current.systemPrompt.contains("без markdown")
        if (current.systemPrompt == JarvisSettings.LEGACY_SYSTEM_PROMPT || legacyFormat) {
            next = next.copy(systemPrompt = JarvisSettings.DEFAULT_SYSTEM_PROMPT)
        }
        if (prefs[Keys.themeRedesign] != true) {
            // Старый заводской акцент был оранжевым; новый дизайн — синий.
            if (next.accentDark.equals("#FFA000", ignoreCase = true)) next = next.copy(accentDark = "#3B5CF6")
            if (next.accentLight.equals("#FFA000", ignoreCase = true)) next = next.copy(accentLight = "#3B5CF6")
        }
        if (next != current) {
            save(next)
        } else if (prefs[Keys.themeRedesign] != true) {
            context.dataStore.edit { it[Keys.themeRedesign] = true }
        }
    }
}
