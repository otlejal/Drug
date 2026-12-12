package com.example.hellocompose

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.ai.ToolPolicy
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.data.AgentProfileHistory
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.data.agentProfile
import com.example.hellocompose.device.TorchController
import com.example.hellocompose.metrics.MetricsSampler
import com.example.hellocompose.metrics.MetricsSnapshot
import com.example.hellocompose.mic.MicDevices
import com.example.hellocompose.model.ModelDownloadState
import com.example.hellocompose.model.ModelInstaller
import com.example.hellocompose.service.JarvisService
import com.example.hellocompose.service.JarvisState
import com.example.hellocompose.service.UiPrefs
import com.example.hellocompose.proactive.ProactiveScheduler
import com.example.hellocompose.speech.ModelRepository
import com.example.hellocompose.speech.Speaker
import com.example.hellocompose.speech.SpeechModels
import com.example.hellocompose.speech.VoiceCatalog
import com.example.hellocompose.ui.ChatShell
import com.example.hellocompose.ui.JarvisScreen
import com.example.hellocompose.ui.NotesScreen
import androidx.glance.appwidget.updateAll
import com.example.hellocompose.ui.FilesScreen
import com.example.hellocompose.ui.OnboardingScreen
import com.example.hellocompose.ui.ProvidersScreen
import com.example.hellocompose.ui.RunsScreen
import com.example.hellocompose.ui.SchedulesScreen
import com.example.hellocompose.ui.SshServersScreen
import com.example.hellocompose.ui.TriggersScreen
import com.example.hellocompose.ui.UpdatesScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import com.example.hellocompose.ui.theme.accentColor
import com.example.hellocompose.widget.JarvisWidget
import com.example.hellocompose.widget.TasksWidget
import com.example.hellocompose.triggers.TriggerScheduler
import com.example.hellocompose.update.UpdateInstaller
import com.example.hellocompose.voice.VoiceEngineInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val startRequests = MutableStateFlow(0)
    private val notesRequests = MutableStateFlow(0)
    private val newTaskRequests = MutableStateFlow(0)
    private val remindersRequests = MutableStateFlow(0)
    private val updateRequests = MutableStateFlow(0)
    private val branchRequests = MutableStateFlow(0)
    private val draftRequests = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val repository = SettingsRepository(applicationContext)
        handleStartIntent(intent)
        setContent {
            JarvisApp(
                repository,
                startRequests,
                notesRequests,
                newTaskRequests,
                remindersRequests,
                updateRequests,
                branchRequests,
                draftRequests
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleStartIntent(intent)
    }

    private fun handleStartIntent(intent: Intent?) {
        if (intent == null) return
        val fromWidget = intent.getBooleanExtra(EXTRA_START, false)
        val fromAssistant = intent.action == Intent.ACTION_ASSIST ||
            intent.action == Intent.ACTION_VOICE_COMMAND
        if (fromWidget || fromAssistant) {
            startRequests.value += 1
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_NOTES, false)) {
            notesRequests.value += 1
        }
        if (intent.getBooleanExtra(EXTRA_NEW_TASK, false)) {
            notesRequests.value += 1
            newTaskRequests.value += 1
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_REMINDERS, false)) {
            notesRequests.value += 1
            remindersRequests.value += 1
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_UPDATES, false)) {
            updateRequests.value += 1
        }
        intent.getStringExtra(EXTRA_OPEN_BRANCH)
            ?.takeIf { it.isNotBlank() }
            ?.let { branchId ->
                ChatRepository.activeBranchId.value = branchId
                branchRequests.value += 1
            }
        intent.getStringExtra(EXTRA_DRAFT)
            ?.takeIf { it.isNotBlank() }
            ?.let { draftRequests.value = it }
    }

    companion object {
        const val EXTRA_START = "com.example.hellocompose.EXTRA_START"
        const val EXTRA_OPEN_NOTES = "com.example.hellocompose.EXTRA_OPEN_NOTES"
        const val EXTRA_NEW_TASK = "com.example.hellocompose.EXTRA_NEW_TASK"
        const val EXTRA_OPEN_REMINDERS = "com.example.hellocompose.EXTRA_OPEN_REMINDERS"
        const val EXTRA_OPEN_UPDATES = "com.example.hellocompose.EXTRA_OPEN_UPDATES"
        const val EXTRA_OPEN_BRANCH = "com.example.hellocompose.EXTRA_OPEN_BRANCH"
        const val EXTRA_DRAFT = "com.example.hellocompose.EXTRA_DRAFT"

        fun startIntent(context: android.content.Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_START, true)
            }
    }
}

@Composable
fun JarvisApp(
    repository: SettingsRepository,
    startRequests: MutableStateFlow<Int> = remember { MutableStateFlow(0) },
    notesRequests: MutableStateFlow<Int> = remember { MutableStateFlow(0) },
    newTaskRequests: MutableStateFlow<Int> = remember { MutableStateFlow(0) },
    remindersRequests: MutableStateFlow<Int> = remember { MutableStateFlow(0) },
    updateRequests: MutableStateFlow<Int> = remember { MutableStateFlow(0) },
    branchRequests: MutableStateFlow<Int> = remember { MutableStateFlow(0) },
    draftRequests: MutableStateFlow<String?> = remember { MutableStateFlow(null) }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Отдельный TTS для предпрослушивания голоса в настройках.
    val previewSpeaker = remember { Speaker(context.applicationContext) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            previewJob?.cancel()
            previewSpeaker.shutdown()
        }
    }
    fun previewVoice(voiceId: String) {
        previewJob?.cancel()
        previewSpeaker.stop()
        previewSpeaker.preferredVoice = voiceId.ifBlank { null }
        previewJob = scope.launch {
            runCatching { previewSpeaker.speak("Привет, я друг!") }
        }
    }

    val status by JarvisState.status.collectAsStateWithLifecycle()
    val savedSettings by repository.settings.collectAsStateWithLifecycle(initialValue = JarvisSettings())
    var editedSettings by remember { mutableStateOf<JarvisSettings?>(null) }
    val settings = editedSettings ?: savedSettings

    LaunchedEffect(settings.ttsEngine) { previewSpeaker.setEngine(settings.ttsEngine) }

    val activityWindow = (LocalView.current.context as? Activity)?.window
    LaunchedEffect(savedSettings.securityScreenProtection) {
        if (activityWindow == null) return@LaunchedEffect
        if (savedSettings.securityScreenProtection) {
            activityWindow.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activityWindow.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    LaunchedEffect(savedSettings.widgetTheme) {
        runCatching { JarvisWidget().updateAll(context) }
        runCatching { TasksWidget().updateAll(context) }
    }

    // Настройки применяются сами: после короткой паузы сохраняем последнюю версию.
    LaunchedEffect(savedSettings, editedSettings) {
        val edited = editedSettings
        if (edited != null && savedSettings == edited) editedSettings = null
    }
    LaunchedEffect(settings) {
        if (settings == savedSettings) return@LaunchedEffect
        delay(350)
        if (settings == savedSettings) return@LaunchedEffect
        val oldProfile = savedSettings.agentProfile()
        val newProfile = settings.agentProfile()
        if (oldProfile != newProfile) {
            AgentProfileHistory.record(
                before = oldProfile,
                after = newProfile,
                by = "user",
                reason = "Изменено в настройках"
            )
        }
        repository.save(settings)
        UiPrefs.setOpenUiOnVoiceCommand(context, settings.openUiOnVoiceCommand)
        UiPrefs.setMediaButtonAction(context, settings.mediaButtonAction)
        UiPrefs.setProactive(context, settings.proactiveEnabled, settings.proactiveMinute)
        ProactiveScheduler.reschedule(context)
    }
    val darkTheme = settings.themeMode != "light"
    val accent = accentColor(if (darkTheme) settings.accentDark else settings.accentLight)
    val view = LocalView.current

    LaunchedEffect(savedSettings.triggersEnabled) {
        TriggerScheduler.sync(context, savedSettings.triggersEnabled)
    }

    LaunchedEffect(darkTheme) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val installer = remember { ModelInstaller(context) }
    var installedIds by remember { mutableStateOf(emptySet<String>()) }
    val downloadProgress by ModelDownloadState.progress.collectAsStateWithLifecycle()
    val downloadFinished by ModelDownloadState.finished.collectAsStateWithLifecycle()
    val downloadError by ModelDownloadState.error.collectAsStateWithLifecycle()
    var testResult by remember { mutableStateOf("") }
    var metrics by remember { mutableStateOf<MetricsSnapshot?>(null) }
    var micOptions by remember { mutableStateOf<List<MicDevices.Option>>(emptyList()) }
    var voices by remember { mutableStateOf<List<VoiceCatalog.Option>>(emptyList()) }
    var ttsEngines by remember { mutableStateOf<List<VoiceCatalog.Engine>>(emptyList()) }
    var voiceEngineInstalled by remember { mutableStateOf(false) }
    var voiceEngineBusy by remember { mutableStateOf(false) }
    var voiceEngineProgress by remember { mutableStateOf(0) }
    var voiceEngineError by remember { mutableStateOf("") }

    fun installVoiceEngine() {
        if (!UpdateInstaller.canInstall(context)) {
            testResult = "Разреши установку из этого приложения"
            UpdateInstaller.openInstallPermission(context)
            return
        }
        if (voiceEngineBusy) return
        voiceEngineBusy = true
        voiceEngineProgress = 0
        voiceEngineError = ""
        scope.launch {
            val result = runCatching {
                VoiceEngineInstaller.download(context) { percent -> voiceEngineProgress = percent }
            }
            voiceEngineBusy = false
            result.onSuccess { apk ->
                runCatching { UpdateInstaller.install(context, apk) }
                    .onSuccess { testResult = "Открыт установщик «Друг · Голос»" }
                    .onFailure {
                        android.util.Log.e("VoiceEngine", "install intent failed", it)
                        voiceEngineError = it.message ?: "не удалось открыть установщик"
                        testResult = "Не удалось открыть установщик: ${it.message}"
                    }
            }.onFailure {
                android.util.Log.e("VoiceEngine", "download failed", it)
                voiceEngineError = it.message ?: "неизвестная ошибка"
                testResult = "Движок не скачался: ${it.message}"
            }
        }
    }

    fun refreshTts(engine: String) {
        scope.launch {
            val installed = withContext(Dispatchers.IO) { VoiceCatalog.engines(context) }
            ttsEngines = installed
            voiceEngineInstalled = VoiceEngineInstaller.isInstalled(context)
            val available = engine.isEmpty() || installed.any { it.id == engine }
            if (!available) {
                repository.save(savedSettings.copy(ttsEngine = "", voiceName = ""))
                voices = withContext(Dispatchers.IO) { VoiceCatalog.load(context, "") }
            } else {
                voices = withContext(Dispatchers.IO) { VoiceCatalog.load(context, engine) }
            }
        }
    }

    LaunchedEffect(settings.ttsEngine) { refreshTts(settings.ttsEngine) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshTts(savedSettings.ttsEngine) }

    LaunchedEffect(downloadFinished) {
        if (downloadFinished > 0) {
            installedIds = withContext(Dispatchers.IO) { installer.installedIds() }
            testResult = "Модель установлена"
        }
    }
    LaunchedEffect(downloadError) {
        downloadError?.let { testResult = "Ошибка загрузки модели: $it" }
    }

    LaunchedEffect(Unit) {
        repository.migrateDefaults()
        withContext(Dispatchers.IO) { installer.migrateLegacy() }
        installedIds = withContext(Dispatchers.IO) { installer.installedIds() }
        micOptions = MicDevices.list(context)
        val sampler = MetricsSampler(context)
        while (true) {
            metrics = withContext(Dispatchers.IO) { sampler.sample() }
            delay(2000)
        }
    }

    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val torchPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraGranted = granted
        if (granted) TorchController.refresh(context)
        testResult = if (granted) {
            "Доступ к камере выдан — фонарик доступен"
        } else {
            "Без доступа к камере фонарик не работает"
        }
    }

    var contactsCalendarGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val contactsCalendarLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        contactsCalendarGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        testResult = if (contactsCalendarGranted) {
            "Доступ к контактам, звонкам, SMS и календарю выдан"
        } else {
            "Без доступа к контактам/звонкам/SMS/календарю часть инструментов не работает"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            JarvisService.start(context)
        } else {
            testResult = "Без разрешения на микрофон прослушивание невозможно"
        }
    }

    fun startListening() {
        if (status.running) return
        scope.launch {
            val ready = settings.modelId in installedIds ||
                withContext(Dispatchers.IO) { installer.isReady(settings.modelId) }
            if (!ready) {
                testResult = "Сначала скачай выбранную модель"
                return@launch
            }
            val permissions = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                permissions += Manifest.permission.RECORD_AUDIO
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                permissions += Manifest.permission.POST_NOTIFICATIONS
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                settings.inputDeviceKey.startsWith("${AudioDeviceInfo.TYPE_BLUETOOTH_SCO}:") &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                permissions += Manifest.permission.BLUETOOTH_CONNECT
            }
            if (permissions.isNotEmpty()) {
                permissionLauncher.launch(permissions.toTypedArray())
            } else {
                JarvisService.start(context)
            }
        }
    }

    fun toggleListening() {
        if (status.running) {
            JarvisService.stop(context)
        } else {
            startListening()
        }
    }

    val startRequest by startRequests.collectAsStateWithLifecycle()
    val openNotesRequest by notesRequests.collectAsStateWithLifecycle()
    val newTaskRequest by newTaskRequests.collectAsStateWithLifecycle()
    val remindersRequest by remindersRequests.collectAsStateWithLifecycle()
    val updateRequest by updateRequests.collectAsStateWithLifecycle()
    val branchRequest by branchRequests.collectAsStateWithLifecycle()
    val draftRequest by draftRequests.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var showRuns by remember { mutableStateOf(false) }
    var showSchedules by remember { mutableStateOf(false) }
    var showProviders by remember { mutableStateOf(false) }
    var showTriggers by remember { mutableStateOf(false) }
    var showSsh by remember { mutableStateOf(false) }
    var showFiles by remember { mutableStateOf(false) }
    var showUpdates by remember { mutableStateOf(false) }
    var pendingNewTask by remember { mutableStateOf(false) }
    var pendingRemindersPage by remember { mutableStateOf(false) }

    LaunchedEffect(openNotesRequest) {
        if (openNotesRequest > 0) showNotes = true
    }
    LaunchedEffect(newTaskRequest) {
        if (newTaskRequest > 0) {
            pendingNewTask = true
            showNotes = true
        }
    }
    LaunchedEffect(remindersRequest) {
        if (remindersRequest > 0) {
            pendingRemindersPage = true
            showNotes = true
        }
    }
    LaunchedEffect(updateRequest) {
        if (updateRequest > 0) {
            showNotes = false
            showRuns = false
            showSchedules = false
            showProviders = false
            showTriggers = false
            showSsh = false
            showFiles = false
            showUpdates = true
        }
    }
    LaunchedEffect(startRequest) {
        if (startRequest > 0) startListening()
    }
    LaunchedEffect(branchRequest) {
        if (branchRequest > 0) {
            showSettings = false
            showNotes = false
            showRuns = false
            showSchedules = false
        }
    }
    LaunchedEffect(draftRequest) {
        if (!draftRequest.isNullOrBlank()) {
            showSettings = false
            showNotes = false
            showRuns = false
            showSchedules = false
            showProviders = false
            showTriggers = false
            showSsh = false
            showFiles = false
            showUpdates = false
        }
    }

    LaunchedEffect(savedSettings.openUiOnVoiceCommand) {
        UiPrefs.setOpenUiOnVoiceCommand(context, savedSettings.openUiOnVoiceCommand)
    }
    LaunchedEffect(savedSettings.mediaButtonAction) {
        UiPrefs.setMediaButtonAction(context, savedSettings.mediaButtonAction)
    }
    LaunchedEffect(savedSettings.toolModes) {
        ToolPolicy.load(savedSettings.toolModes)
        UiPrefs.setToolModes(context, savedSettings.toolModes)
    }
    LaunchedEffect(
        savedSettings.proactiveEnabled,
        savedSettings.proactiveMinute,
        savedSettings.eveningDigestEnabled,
        savedSettings.eveningDigestMinute
    ) {
        UiPrefs.setProactive(
            context,
            savedSettings.proactiveEnabled,
            savedSettings.proactiveMinute
        )
        UiPrefs.setEveningDigest(
            context,
            savedSettings.eveningDigestEnabled,
            savedSettings.eveningDigestMinute
        )
        ProactiveScheduler.reschedule(context)
    }

    LaunchedEffect(settings.modelKeepAliveMinutes, installedIds, settings.modelId) {
        if (settings.modelKeepAliveMinutes != 0 && installedIds.isNotEmpty()) {
            val paths = listOf(
                installer.modelDir(SpeechModels.WAKE_WORD_MODEL_ID).absolutePath,
                installer.modelDir(settings.modelId).absolutePath
            ).distinct()
            ModelRepository.preload(paths)
        }
    }

    val showOnboarding = !savedSettings.onboardingDone && savedSettings.resolvedApiKey.isBlank()

    JarvisTheme(darkTheme = darkTheme, accent = accent) {
        if (showOnboarding) {
            OnboardingScreen(
                settings = savedSettings,
                installedModelIds = installedIds,
                downloadProgress = downloadProgress,
                onSave = { updated ->
                    scope.launch {
                        repository.save(updated)
                        editedSettings = null
                    }
                },
                onSkip = {
                    scope.launch {
                        repository.save(savedSettings.copy(onboardingDone = true))
                    }
                },
                onDownloadModel = { id ->
                    ModelDownloadState.start(context, SpeechModels.byId(id))
                },
                onPreviewVoice = ::previewVoice
            )
        } else {
            when {
            showNotes -> NotesScreen(
                onBack = {
                    showNotes = false
                    pendingNewTask = false
                },
                openAddDialog = pendingNewTask,
                onAddDialogOpened = { pendingNewTask = false },
                onOpenSettings = {
                    showNotes = false
                    pendingNewTask = false
                    pendingRemindersPage = false
                    showSettings = true
                },
                onOpenSchedules = {
                    showNotes = false
                    pendingNewTask = false
                    pendingRemindersPage = false
                    showSettings = false
                    showSchedules = true
                },
                openRemindersPage = pendingRemindersPage,
                onRemindersPageOpened = { pendingRemindersPage = false }
            )

            showSchedules -> SchedulesScreen(
                settings = settings,
                onBack = {
                    showSchedules = false
                },
                onOpenChat = {
                    showSchedules = false
                    showSettings = false
                },
                onOpenNotes = {
                    showSchedules = false
                    showSettings = false
                    showNotes = true
                },
                onOpenSettings = {
                    showSchedules = false
                    showSettings = true
                }
            )

            showProviders -> ProvidersScreen(
                settings = settings,
                onSettingsChange = { editedSettings = it },
                onBack = {
                    showProviders = false
                    showSettings = true
                }
            )

            showTriggers -> TriggersScreen(
                settings = settings,
                onSettingsChange = { editedSettings = it },
                onBack = {
                    showTriggers = false
                    showSettings = true
                }
            )

            showSsh -> SshServersScreen(
                onBack = {
                    showSsh = false
                    showSettings = true
                }
            )

            showFiles -> FilesScreen(
                onBack = {
                    showFiles = false
                    showSettings = true
                }
            )

            showUpdates -> UpdatesScreen(
                onBack = { showUpdates = false }
            )

            showRuns -> RunsScreen(
                settings = settings,
                onBack = {
                    showRuns = false
                    showSettings = true
                },
                onOpenChat = {
                    showRuns = false
                    showSettings = false
                },
                onOpenNotes = {
                    showRuns = false
                    showSettings = false
                    showNotes = true
                },
                onOpenSettings = {
                    showRuns = false
                    showSettings = true
                },
                onOpenSchedules = {
                    showRuns = false
                    showSettings = false
                    showSchedules = true
                }
            )

            !showSettings -> ChatShell(
                settings = settings,
                pendingDraft = draftRequest,
                onDraftConsumed = { draftRequests.value = null },
                onOpenSettings = { showSettings = true },
                onOpenNotes = { showNotes = true },
                onOpenSchedules = { showSchedules = true },
                onOpenProviders = {
                    showSettings = false
                    showProviders = true
                },
                onSaveToolModes = { json ->
                    scope.launch {
                        repository.save(settings.copy(toolModes = json))
                        ToolPolicy.load(json)
                        UiPrefs.setToolModes(context, json)
                    }
                }
            )

            else -> JarvisScreen(
                status = status,
                metrics = metrics,
                settings = settings,
                downloadProgress = downloadProgress,
                testResult = testResult,
                models = SpeechModels.ALL,
                installedModelIds = installedIds,
                micOptions = micOptions,
                onToggle = { toggleListening() },
                onDownloadModel = {
                    ModelDownloadState.start(context, SpeechModels.byId(settings.modelId))
                },
                onOpenBattery = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }.onFailure { testResult = "Не удалось открыть настройки батареи" }
                },
                onOpenOverlay = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }.onFailure { testResult = "Не удалось открыть настройки оверлея" }
                },
                onBecomeAssistant = {
                    runCatching {
                        context.startActivity(Intent("android.settings.VOICE_INPUT_SETTINGS"))
                    }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                            .onFailure { testResult = "Не удалось открыть настройки ассистента" }
                    }
                },
                onBack = { showSettings = false },
                onOpenNotes = {
                    showSettings = false
                    showNotes = true
                },
                onOpenRuns = { showRuns = true },
                onOpenSchedules = { showSchedules = true },
                onOpenProviders = {
                    showSettings = false
                    showProviders = true
                },
                onOpenTriggers = {
                    showSettings = false
                    showTriggers = true
                },
                onOpenSsh = {
                    showSettings = false
                    showSsh = true
                },
                onOpenFiles = {
                    showSettings = false
                    showFiles = true
                },
                onOpenUpdates = {
                    showUpdates = true
                },
                torchPermissionGranted = cameraGranted,
                onRequestTorchPermission = {
                    torchPermissionLauncher.launch(Manifest.permission.CAMERA)
                },
                contactsCalendarGranted = contactsCalendarGranted,
                onRequestContactsCalendarPermission = {
                    contactsCalendarLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_CONTACTS,
                            Manifest.permission.CALL_PHONE,
                            Manifest.permission.SEND_SMS,
                            Manifest.permission.READ_CALENDAR,
                            Manifest.permission.WRITE_CALENDAR
                        )
                    )
                },
                onStopSpeaking = { JarvisService.stopSpeaking(context) },
                voices = voices,
                onPreviewVoice = ::previewVoice,
                ttsEngines = ttsEngines,
                onTtsEngineChange = { engine ->
                    editedSettings = settings.copy(ttsEngine = engine, voiceName = "")
                },
                onOpenEngineSettings = { pkg ->
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:$pkg")
                            )
                        )
                    }.onFailure { testResult = "Не удалось открыть настройки движка" }
                },
                onUninstallEngine = { pkg ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
                    }.onFailure { testResult = "Не удалось открыть удаление движка" }
                },
                onReloadVoices = { refreshTts(settings.ttsEngine) },
                voiceEngineInstalled = voiceEngineInstalled,
                voiceEngineBusy = voiceEngineBusy,
                voiceEngineProgress = voiceEngineProgress,
                voiceEngineError = voiceEngineError,
                onInstallVoiceEngine = { installVoiceEngine() },
                onOpenVoiceEngine = { VoiceEngineInstaller.openSettings(context) },
                onTestAi = {
                    scope.launch {
                        testResult = "Проверяю подключение…"
                        repository.save(settings)
                        testResult = runCatching {
                            "ИИ ответил: " + AiClient(repository).ask("Ответь одним словом: готов")
                        }.getOrElse { "Ошибка: ${it.message}" }
                    }
                },
                onSettingsChange = { editedSettings = it },
                onRefreshDevices = {
                    micOptions = MicDevices.list(context)
                    testResult = "Список микрофонов обновлён"
                }
            )
            }
        }
    }
}
