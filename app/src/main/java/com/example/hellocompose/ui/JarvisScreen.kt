package com.example.hellocompose.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.ai.AgentPrompt
import com.example.hellocompose.BuildConfig
import com.example.hellocompose.backup.BackupCrypto
import com.example.hellocompose.backup.BackupManager
import com.example.hellocompose.data.AgentProfile
import com.example.hellocompose.data.AgentProfileHistory
import com.example.hellocompose.data.AiProtocol
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.customtools.CustomToolStore
import com.example.hellocompose.python.PythonSandbox
import com.example.hellocompose.data.agentProfile
import com.example.hellocompose.data.withAgentProfile
import com.example.hellocompose.memory.EntityRepository
import com.example.hellocompose.memory.EntityTypes
import com.example.hellocompose.memory.MemoryRepository
import com.example.hellocompose.phone.PhoneFiles
import com.example.hellocompose.prompts.PromptPreset
import com.example.hellocompose.prompts.PromptPresetStore
import com.example.hellocompose.metrics.MetricsSampler
import com.example.hellocompose.metrics.MetricsSnapshot
import com.example.hellocompose.mic.MicDevices
import com.example.hellocompose.proactive.ProactiveScheduler
import com.example.hellocompose.proactive.ProactiveState
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.schedule.AgentScheduleRepository
import com.example.hellocompose.service.JarvisPhase
import com.example.hellocompose.service.JarvisStatus
import com.example.hellocompose.skills.SkillRegistry
import com.example.hellocompose.speech.SpeechModel
import com.example.hellocompose.speech.VoiceCatalog
import com.example.hellocompose.ui.components.OcBadge
import com.example.hellocompose.ui.components.OcCard
import com.example.hellocompose.ui.components.OcDivider
import com.example.hellocompose.ui.components.OcListRow
import com.example.hellocompose.ui.components.OcMenuButton
import com.example.hellocompose.ui.components.OcSectionHeader
import com.example.hellocompose.ui.components.OcSegmented
import com.example.hellocompose.ui.components.OcSwitchRow
import com.example.hellocompose.ui.theme.AccentPresets
import com.example.hellocompose.ui.theme.OcTheme
import com.example.hellocompose.ui.theme.accentColor
import com.example.hellocompose.ui.theme.parseAccentHex
import com.example.hellocompose.widget.WidgetTheme
import com.example.hellocompose.wake.WakeWordMatcher
import com.example.hellocompose.widget.TasksWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Stateless UI so it can be rendered in Compose tests without Android services.
 */
@Composable
fun JarvisScreen(
    status: JarvisStatus,
    metrics: MetricsSnapshot?,
    settings: JarvisSettings,
    downloadProgress: Int?,
    testResult: String,
    models: List<SpeechModel>,
    installedModelIds: Set<String>,
    micOptions: List<MicDevices.Option>,
    onToggle: () -> Unit,
    onDownloadModel: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenOverlay: () -> Unit,
    onBecomeAssistant: () -> Unit,
    onBack: () -> Unit,
    onStopSpeaking: () -> Unit,
    voices: List<VoiceCatalog.Option>,
    onPreviewVoice: (String) -> Unit = {},
    ttsEngines: List<VoiceCatalog.Engine> = emptyList(),
    onTtsEngineChange: (String) -> Unit = {},
    onOpenEngineSettings: (String) -> Unit = {},
    onUninstallEngine: (String) -> Unit = {},
    onReloadVoices: () -> Unit = {},
    voiceEngineInstalled: Boolean = false,
    voiceEngineBusy: Boolean = false,
    voiceEngineProgress: Int = 0,
    voiceEngineError: String = "",
    onInstallVoiceEngine: () -> Unit = {},
    onOpenVoiceEngine: () -> Unit = {},
    onTestAi: () -> Unit,
    onSettingsChange: (JarvisSettings) -> Unit,
    onRefreshDevices: () -> Unit,
    onOpenNotes: () -> Unit = {},
    onOpenRuns: () -> Unit = {},
    onOpenSchedules: () -> Unit = {},
    onOpenProviders: () -> Unit = {},
    onOpenTriggers: () -> Unit = {},
    onOpenSsh: () -> Unit = {},
    onOpenFiles: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    torchPermissionGranted: Boolean = false,
    onRequestTorchPermission: () -> Unit = {},
    contactsCalendarGranted: Boolean = false,
    onRequestContactsCalendarPermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showPromptPreview by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var notificationTick by remember { mutableStateOf(0) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notificationTick++ }
    val notificationsGranted = remember(notificationTick) {
        ReminderPermissions.notificationsGranted(context)
    }
    var backupStatus by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<BackupManager.Backup?>(null) }
    var exportPasswordDialog by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf("") }
    var exportPasswordRepeat by remember { mutableStateOf("") }
    var exportPasswordError by remember { mutableStateOf("") }
    var pendingExportPassword by remember { mutableStateOf<CharArray?>(null) }
    var encryptedImportRaw by remember { mutableStateOf<String?>(null) }
    var importPassword by remember { mutableStateOf("") }
    var importPasswordError by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val password = pendingExportPassword
            pendingExportPassword = null
            scope.launch {
                runCatching {
                    val text = withContext(Dispatchers.IO) { BackupManager.export(context) }
                    val payload = withContext(Dispatchers.IO) {
                        if (password == null) text
                        else BackupCrypto.encrypt(text, String(password))
                    }
                    password?.fill('\u0000')
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("не удалось открыть файл")
                    }
                }.onSuccess {
                    backupStatus = if (password == null) {
                        "Резервная копия сохранена"
                    } else {
                        "Зашифрованная резервная копия сохранена. Пароль не сохраняется."
                    }
                }.onFailure {
                    backupStatus = "Ошибка экспорта: ${it.message}"
                }
            }
        } else {
            pendingExportPassword?.fill('\u0000')
            pendingExportPassword = null
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                            it.readText()
                        }
                    } ?: error("не удалось прочитать файл")
                    if (raw.length > 20_000_000) error("файл слишком большой")
                    if (BackupCrypto.isEncrypted(raw)) {
                        encryptedImportRaw = raw
                        importPassword = ""
                        importPasswordError = ""
                        backupStatus = ""
                    } else {
                        val parsed = BackupManager.parse(raw)
                            ?: error("это не резервная копия «Друга»")
                        pendingImport = parsed
                        backupStatus = ""
                    }
                }.onFailure {
                    backupStatus = "Ошибка импорта: ${it.message}"
                }
            }
        }
    }
    var phoneTick by remember { mutableStateOf(0) }
    val treeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            PhoneFiles.setTree(uri)
            phoneTick += 1
        }
    }
    LaunchedEffect(Unit) { PhoneFiles.init(context) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { phoneTick += 1 }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var currentCategory by remember { mutableStateOf<String?>(null) }
    var settingsQuery by remember { mutableStateOf("") }
    var pythonStatus by remember { mutableStateOf("") }
    val customTools by CustomToolStore.tools.collectAsStateWithLifecycle()
    BackHandler(enabled = currentCategory != null) { currentCategory = null }
    val expanded = remember {
        mutableStateMapOf(
            "Оформление" to false,
            "Виджет" to false,
            "Состояние" to true,
            "Прослушивание" to false,
            "Модель" to false,
            "Голос" to false,
            "ИИ" to false,
            "Агент" to false,
            "Проактивность" to false,
            "Поведение" to false,
            "Память" to false,
            "Данные" to false,
            "Мои инструменты" to false,
            "Python" to false,
            "Навыки и MCP" to false
        )
    }
    val categories = listOf(
        SettingsCategory("Оформление", Icons.Outlined.Palette, if (settings.themeMode == "light") "Светлая тема" else "Тёмная тема"),
        SettingsCategory("Виджет", Icons.Outlined.Widgets,
            if (settings.widgetTheme == "light") "Светлая тема" else "Тёмная тема"),
        SettingsCategory("Состояние", Icons.Outlined.Speed, "Режим, CPU и память"),
        SettingsCategory("Прослушивание", Icons.Outlined.Mic, "Кодовое слово: ${settings.wakeWord}"),
        SettingsCategory("Модель", Icons.Outlined.Memory, settings.modelId),
        SettingsCategory("Голос", Icons.Outlined.RecordVoiceOver, settings.voiceName.ifBlank { "Авто" }),
        SettingsCategory("Тонкая настройка", Icons.Outlined.Tune,
            "Чанк ${settings.chunkMs} мс · тишина ${settings.commandSilenceMs} мс"),
        SettingsCategory("ИИ", Icons.Outlined.SmartToy, "${settings.resolvedProvider.name} · ${settings.resolvedModel.title}"),
        SettingsCategory("Агент", Icons.Outlined.Psychology, autonomyLabel(settings.agentAutonomy)),
        SettingsCategory("Проактивность", Icons.Outlined.NotificationsActive,
            when {
                settings.proactiveEnabled || settings.eveningDigestEnabled ||
                    settings.triggersEnabled -> {
                    buildList {
                        if (settings.proactiveEnabled) {
                            add("утро ${formatMinute(settings.proactiveMinute)}")
                        }
                        if (settings.eveningDigestEnabled) {
                            add("вечер ${formatMinute(settings.eveningDigestMinute)}")
                        }
                        if (settings.triggersEnabled) add("триггеры")
                    }.joinToString(" · ")
                }
                else -> "Выключена"
            }),
        SettingsCategory("Триггеры", Icons.Outlined.LocationOn,
            when {
                !settings.triggersEnabled -> "Выключены"
                settings.triggerNearbyPlaces -> "Задачи, календарь и GPS"
                settings.triggerBluetooth || settings.triggerCar -> "Задачи, календарь и Bluetooth"
                else -> "Задачи и календарь"
            }),
        SettingsCategory("Поведение", Icons.Outlined.Tune, "Характер и стиль"),
        SettingsCategory("Промпты", Icons.Outlined.Bookmarks,
            PromptPresetStore.get(settings.promptPresetId)?.name ?: "Мастер-промпт"),
        SettingsCategory("Память", Icons.Outlined.Storage, "Факты и сводки"),
        SettingsCategory("Данные", Icons.Outlined.Storage, "Резервная копия"),
        SettingsCategory("Мои инструменты", Icons.Outlined.Build,
            if (customTools.isEmpty()) "Рецепты агента" else "${customTools.size} шт."),
        SettingsCategory("Python", Icons.Outlined.Code,
            if (settings.pythonEnabled) "Включён" else "Выключен"),
        SettingsCategory("SSH-серверы", Icons.Outlined.Terminal, "Команды и файлы"),
        SettingsCategory("Файлы", Icons.Outlined.FolderOpen, "Песочница и телефон"),
        SettingsCategory("Безопасность", Icons.Outlined.Security, "Сеть, доступ и HTML"),
        SettingsCategory("Навыки и MCP", Icons.Outlined.Extension,
            if (settings.mcpServers.isBlank()) "Локальные инструменты" else "MCP настроен"),
        SettingsCategory("Обновления", Icons.Outlined.SystemUpdate,
            "Версия ${BuildConfig.VERSION_NAME}")
    )
    val visibleCategories = if (settingsQuery.isBlank()) categories else categories.filter {
        it.title.contains(settingsQuery, ignoreCase = true)
    }

    fun navigate(target: String) {
        scope.launch { drawerState.close() }
        when (target) {
            "chat" -> onBack()
            "notes" -> onOpenNotes()
            "schedules" -> onOpenSchedules()
        }
    }

    JarvisNavDrawer(
        drawerState = drawerState,
        onNavigate = ::navigate
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (currentCategory == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OcMenuButton(
                        onClick = { scope.launch { drawerState.open() } },
                        modifier = Modifier.testTag("settings_menu")
                    )
                    Text(
                        text = "ДРУГ",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 26.sp,
                            lineHeight = 32.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
                Text(text = phaseText(status), style = MaterialTheme.typography.bodyLarge)
                OutlinedTextField(
                    value = settingsQuery,
                    onValueChange = { settingsQuery = it },
                    placeholder = { Text("Поиск по настройкам") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                visibleCategories.forEach { category ->
                    OcListRow(
                        title = category.title,
                        subtitle = category.summary,
                        icon = category.icon,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (category.title == "Триггеры") {
                                onOpenTriggers()
                            } else if (category.title == "SSH-серверы") {
                                onOpenSsh()
                            } else if (category.title == "Файлы") {
                                onOpenFiles()
                            } else if (category.title == "Обновления") {
                                onOpenUpdates()
                            } else {
                                currentCategory = category.title
                                settingsQuery = ""
                            }
                        }
                    )
                    OcDivider()
                }
                if (visibleCategories.isEmpty()) {
                    Text(
                        "Ничего не найдено",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { currentCategory = null }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = currentCategory.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Section("Оформление", expanded["Оформление"] == true, { toggleSection(expanded, "Оформление") }, visible = currentCategory == "Оформление") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Тёмная тема", modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.themeMode != "light",
                        onCheckedChange = {
                            onSettingsChange(
                                settings.copy(themeMode = if (it) "dark" else "light")
                            )
                        },
                        modifier = Modifier.testTag("theme_toggle")
                    )
                }
                Text("Цвет акцента в тёмной теме", style = MaterialTheme.typography.titleSmall)
                AccentRow(
                    selected = settings.accentDark,
                    onPick = { onSettingsChange(settings.copy(accentDark = it)) }
                )
                Text("Цвет акцента в светлой теме", style = MaterialTheme.typography.titleSmall)
                AccentRow(
                    selected = settings.accentLight,
                    onPick = { onSettingsChange(settings.copy(accentLight = it)) }
                )
            }

            Section("Виджет", expanded["Виджет"] == true, { toggleSection(expanded, "Виджет") }, visible = currentCategory == "Виджет") {
                Text(
                    "Тема виджетов «Друг» и «Задачи». Других настроек виджета нет.",
                    style = MaterialTheme.typography.bodySmall
                )
                listOf("dark" to "Тёмная", "light" to "Светлая").forEach { (value, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = settings.widgetTheme == value,
                            onClick = {
                                onSettingsChange(settings.copy(widgetTheme = value))
                            },
                            modifier = Modifier.testTag("widget_theme_$value")
                        )
                        Text(label)
                    }
                }
                Text(
                    "Применяется сразу к обоим виджетам на главном экране.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val palette = WidgetTheme.palette(settings.widgetTheme)
                val widgetBg = palette.background
                val widgetText = palette.text
                val widgetMuted = palette.muted
                val widgetAccent = palette.accent
                val widgetCheckbox = palette.checkbox
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = widgetBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "ДРУГ",
                                color = widgetText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (status.running) "Слушаю" else "Выключен",
                                color = widgetMuted,
                                fontSize = 12.sp
                            )
                            Box(
                                Modifier
                                    .padding(top = 4.dp)
                                    .background(widgetAccent, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    if (status.running) "Остановить" else "Слушать",
                                    color = widgetBg,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = widgetBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "3 задачи",
                                    color = widgetAccent,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("+", color = widgetText, fontSize = 26.sp)
                            }
                            listOf(
                                "Заехать к бабушке",
                                "Сдать отчёт",
                                "Позвонить врачу"
                            ).take(2).forEach { title ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier
                                            .size(24.dp)
                                            .background(widgetCheckbox, RoundedCornerShape(8.dp))
                                            .padding(2.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .background(widgetBg, RoundedCornerShape(6.dp))
                                        )
                                    }
                                    Text(
                                        title,
                                        color = widgetText,
                                        fontSize = 18.sp,
                                        maxLines = 1,
                                        modifier = Modifier.padding(start = 12.dp)
                                    )
                                }
                            }
                            Text(
                                "ещё 1",
                                color = widgetMuted,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            Section("Состояние", expanded["Состояние"] == true, { toggleSection(expanded, "Состояние") }, visible = currentCategory == "Состояние") {
                val colors = OcTheme.colors
                val wakeTitle = settings.wakeWord.trim()
                    .replaceFirstChar {
                        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                    }
                    .ifBlank { "Друг" }
                val micLabel = if (settings.inputDeviceKey.isBlank()) {
                    "Авто"
                } else {
                    micOptions.firstOrNull { it.key == settings.inputDeviceKey }?.label ?: "Авто"
                }

                OcCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.accentSoft
                        ) {
                            Text(
                                phaseText(status),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = colors.textAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            wakeTitle,
                            fontSize = 22.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textBase
                        )
                        Text(
                            "Микрофон: $micLabel",
                            fontSize = 11.5.sp,
                            color = colors.textMuted
                        )
                        Button(
                            onClick = onToggle,
                            modifier = Modifier.fillMaxWidth().testTag("state_toggle"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.layer02,
                                contentColor = colors.textBase
                            )
                        ) {
                            Text(
                                if (status.running) "Остановить прослушивание"
                                else "Включить прослушивание"
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCell(
                        value = metrics?.let {
                            "${MetricsSampler.formatPercent(it.cpuAppPercent)}%"
                        } ?: "—",
                        label = "CPU приложения",
                        modifier = Modifier.weight(1f)
                    )
                    StatCell(
                        value = metrics?.let {
                            "${MetricsSampler.formatPercent(it.cpuDevicePercent)}%"
                        } ?: "—",
                        label = "CPU устройства",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCell(
                        value = metrics?.let { "${it.pssMb} МБ" } ?: "—",
                        label = "PSS",
                        modifier = Modifier.weight(1f)
                    )
                    StatCell(
                        value = metrics?.gpuPercent?.let {
                            "${MetricsSampler.formatPercent(it.toDouble())}%"
                        } ?: "—",
                        label = "GPU · ${metrics?.gpuSource ?: "нет данных"}",
                        modifier = Modifier.weight(1f)
                    )
                }

                OcSectionHeader("Последний ответ")
                OcCard {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (status.lastQuery.isBlank() && status.lastAnswer.isBlank()) {
                            Text(
                                "Пока нет ответа",
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                        } else {
                            Text(
                                "Вопрос: ${status.lastQuery}",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = colors.textBase
                            )
                            Text(
                                "Ответ: ${status.lastAnswer}",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = colors.textBase
                            )
                            val meta = answerMeta(status)
                            if (meta.isNotBlank()) {
                                Text(
                                    meta,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    color = colors.textFaint
                                )
                            }
                        }
                        status.error?.let {
                            Text(
                                "Ошибка: $it",
                                fontSize = 12.sp,
                                color = colors.danger
                            )
                        }
                    }
                }

                OcSwitchRow(
                    title = "Открывать экран по команде",
                    checked = settings.openUiOnVoiceCommand,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(openUiOnVoiceCommand = it))
                    }
                )
                OcDivider()
                OcSwitchRow(
                    title = "Продолжать диалог",
                    checked = settings.followUpEnabled,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(followUpEnabled = it))
                    }
                )
                Text(
                    "Голосовой сервис работает в фоне через foreground-уведомление.",
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = colors.textFaint
                )
            }

            Section("Прослушивание", expanded["Прослушивание"] == true, { toggleSection(expanded, "Прослушивание") }, visible = currentCategory == "Прослушивание") {
                OutlinedTextField(
                    value = settings.wakeWord,
                    onValueChange = { onSettingsChange(settings.copy(wakeWord = it)) },
                    label = { Text("Кодовое слово") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wake_word")
                )
                val wakeWarning = wakeWordWarning(settings.wakeWord)
                Text(
                    text = wakeWarning?.let {
                        "$it Изменения применяются сразу."
                    } ?: "Лучше одно слово от двух слогов: «Джарвис», «Друг», «Компьютер». " +
                        "Изменения применяются сразу.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (wakeWarning != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onToggle,
                    modifier = Modifier.fillMaxWidth().testTag("toggle")
                ) {
                    Text(if (status.running) "Остановить прослушивание" else "Включить прослушивание")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onOpenBattery, Modifier.weight(1f)) { Text("Фон") }
                    OutlinedButton(onOpenOverlay, Modifier.weight(1f)) { Text("Поверх окон") }
                }
                OutlinedButton(onBecomeAssistant, Modifier.fillMaxWidth()) {
                    Text("Сделать ассистентом (кнопка наушников)")
                }

                Text("Порог громкости: ${settings.wakeRmsThreshold}",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.wakeRmsThreshold.toFloat(),
                    onValueChange = { onSettingsChange(settings.copy(wakeRmsThreshold = it.toInt())) },
                    valueRange = 100f..2000f,
                    steps = 18,
                    modifier = Modifier.fillMaxWidth().testTag("wake_threshold")
                )
                Text(
                    "Ниже — чувствительнее к тихой речи, выше — меньше ложных срабатываний",
                    style = MaterialTheme.typography.bodySmall
                )

                Text(
                    "Пауза тишины: ${String.format(Locale.getDefault(), "%.1f", settings.commandSilenceMs / 1000f)} с",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.commandSilenceMs.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(commandSilenceMs = it.toInt()))
                    },
                    valueRange = 500f..3000f,
                    steps = 24,
                    modifier = Modifier.fillMaxWidth().testTag("command_silence")
                )
                Text(
                    "Сколько тишины ждать, прежде чем закончить запись команды. " +
                        "Короче — быстрее ответ, длиннее — не обрывает долгую фразу.",
                    style = MaterialTheme.typography.bodySmall
                )

                Divider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Эхоподавление (AEC)")
                        Text(
                            "Гасит собственный голос из динамика, чтобы «стоп» не срабатывал сам.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.echoCancellation,
                        onCheckedChange = { onSettingsChange(settings.copy(echoCancellation = it)) },
                        modifier = Modifier.testTag("audio_aec")
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Шумоподавление (NS)")
                        Text(
                            "Убирает фон: вентилятор, улицу, гул техники.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.noiseSuppression,
                        onCheckedChange = { onSettingsChange(settings.copy(noiseSuppression = it)) },
                        modifier = Modifier.testTag("audio_ns")
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Определение речи (VAD)")
                        Text(
                            "Порог речи считается от уровня шума, а не от фиксированного числа. " +
                                "Выключено — работает старый порог громкости.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.vadEnabled,
                        onCheckedChange = { onSettingsChange(settings.copy(vadEnabled = it)) },
                        modifier = Modifier.testTag("vad_enabled")
                    )
                }

                Divider()
                OutlinedTextField(
                    value = settings.speechReplacements,
                    onValueChange = { onSettingsChange(settings.copy(speechReplacements = it)) },
                    label = { Text("Словарь: слышит = писать") },
                    placeholder = { Text("яндекс = Яндекс\nалису => Алису") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("speech_dictionary")
                )
                Text(
                    "По правилу на строку. Применяется к распознанному тексту до отправки в ИИ: " +
                        "имена, адреса, названия и термины.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Кнопка наушников", style = MaterialTheme.typography.titleSmall)
                listOf(
                    "toggle" to "Вкл/выкл прослушивание",
                    "command" to "Одна команда (записать и спросить)",
                    "ignore" to "Ничего не делать"
                ).forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("media_$value")
                    ) {
                        RadioButton(
                            selected = settings.mediaButtonAction == value,
                            onClick = { onSettingsChange(settings.copy(mediaButtonAction = value)) }
                        )
                        Text(label)
                    }
                }

                Divider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Микрофон", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRefreshDevices) { Text("Обновить") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("mic_auto")) {
                    RadioButton(
                        selected = settings.inputDeviceKey.isEmpty(),
                        onClick = { onSettingsChange(settings.copy(inputDeviceKey = "")) }
                    )
                    Text("Авто (как решит система)")
                }
                micOptions.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("mic_${option.key}")
                    ) {
                        RadioButton(
                            selected = settings.inputDeviceKey == option.key,
                            onClick = { onSettingsChange(settings.copy(inputDeviceKey = option.key)) }
                        )
                        Text(option.label)
                    }
                }
                Text(
                    "Bluetooth-микрофон требует разрешения «Устройства поблизости». " +
                        "Проводная гарнитура и USB работают без него.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Section("Модель", expanded["Модель"] == true, { toggleSection(expanded, "Модель") }, visible = currentCategory == "Модель") {
                val colors = OcTheme.colors
                var adjustThreshold by remember { mutableStateOf(false) }

                models.forEach { model ->
                    val installed = installedModelIds.contains(model.id)
                    val selected = settings.modelId == model.id
                    val downloading = selected && downloadProgress != null
                    OcCard(
                        onClick = { onSettingsChange(settings.copy(modelId = model.id)) },
                        borderColor = if (selected) colors.bgAccent else null,
                        modifier = Modifier.fillMaxWidth().testTag("model_${model.id}")
                    ) {
                        Column(
                            Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        model.title,
                                        fontSize = 14.5.sp,
                                        lineHeight = 19.sp,
                                        color = colors.textBase
                                    )
                                    Text(
                                        model.details,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        color = colors.textMuted
                                    )
                                }
                                OcBadge(
                                    text = when {
                                        downloading -> "${downloadProgress}%"
                                        installed -> "установлена"
                                        else -> "не скачана"
                                    },
                                    color = when {
                                        downloading -> colors.warning
                                        installed -> colors.success
                                        else -> colors.textMuted
                                    }
                                )
                            }
                            if (downloading) {
                                LinearProgressIndicator(
                                    progress = { (downloadProgress ?: 0) / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = colors.bgAccent,
                                    trackColor = colors.layer02
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onDownloadModel,
                    enabled = downloadProgress == null,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.layer02,
                        contentColor = colors.textBase
                    )
                ) {
                    Text(
                        if (downloadProgress != null) "Скачиваю $downloadProgress%"
                        else "Загрузить модели"
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Микрофон",
                        fontSize = 11.sp,
                        letterSpacing = 0.7.sp,
                        color = colors.textFaint,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRefreshDevices) {
                        Text("Обновить", fontSize = 12.sp)
                    }
                }
                OcSegmented(
                    options = listOf("" to "Авто") +
                        micOptions.map { it.key to shortMicLabel(it.label) },
                    selected = settings.inputDeviceKey,
                    onSelect = { onSettingsChange(settings.copy(inputDeviceKey = it)) },
                    modifier = Modifier.testTag("mic_segmented")
                )

                Text(
                    "Держать модель в памяти",
                    fontSize = 11.sp,
                    letterSpacing = 0.7.sp,
                    color = colors.textFaint
                )
                OcSegmented(
                    options = listOf(
                        "0" to "0",
                        "5" to "5 мин",
                        "15" to "15 мин",
                        "-1" to "Всегда"
                    ),
                    selected = settings.modelKeepAliveMinutes.toString(),
                    onSelect = {
                        onSettingsChange(settings.copy(modelKeepAliveMinutes = it.toInt()))
                    },
                    modifier = Modifier.testTag("keep_alive_segmented")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { adjustThreshold = !adjustThreshold }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Порог чувствительности",
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            color = colors.textBase
                        )
                        Text(
                            "RMS ${settings.wakeRmsThreshold}",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = colors.textMuted
                        )
                    }
                    OcBadge("настроить", color = colors.textMuted)
                }
                if (adjustThreshold) {
                    Slider(
                        value = settings.wakeRmsThreshold.toFloat(),
                        onValueChange = {
                            onSettingsChange(settings.copy(wakeRmsThreshold = it.toInt()))
                        },
                        valueRange = 100f..2000f,
                        steps = 18,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    "Модели скачиваются с докачкой. Кодовое слово: «${settings.wakeWord}».",
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = colors.textFaint
                )
            }

            Section("Голос", expanded["Голос"] == true, { toggleSection(expanded, "Голос") }, visible = currentCategory == "Голос") {
                Text("Когда озвучивать ответ", style = MaterialTheme.typography.titleSmall)
                listOf(
                    "auto" to "Авто: голосовой запрос — говорит, текст — молчит",
                    "always" to "Всегда озвучивать",
                    "never" to "Никогда (только кнопка 🔊)"
                ).forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("voice_mode_$value")
                    ) {
                        RadioButton(
                            selected = settings.voiceReplyMode == value,
                            onClick = {
                                onSettingsChange(settings.copy(voiceReplyMode = value))
                            }
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Продолжать диалог")
                        Text(
                            "После ответа слушать продолжение без кодового слова. " +
                                "Удобно в машине.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.followUpEnabled,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(followUpEnabled = it))
                        },
                        modifier = Modifier.testTag("follow_up_toggle")
                    )
                }
                if (settings.followUpEnabled) {
                    Text(
                        "Окно продолжения: ${settings.followUpSeconds} с",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = settings.followUpSeconds.toFloat(),
                        onValueChange = {
                            onSettingsChange(settings.copy(followUpSeconds = it.toInt()))
                        },
                        valueRange = 3f..30f,
                        steps = 26,
                        modifier = Modifier.fillMaxWidth().testTag("follow_up_seconds")
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Озвучивать по предложениям")
                        Text(
                            "Начинает говорить раньше, не дожидаясь синтеза всей реплики.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.ttsSentenceChunks,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(ttsSentenceChunks = it))
                        },
                        modifier = Modifier.testTag("tts_sentence_chunks")
                    )
                }
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Перебивать голосом")
                        Text(
                            "Микрофон слушает во время ответа: стоп-слово или громкая " +
                                "речь обрывают озвучку. После этого снова нужно кодовое слово.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.voiceInterruptEnabled,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(voiceInterruptEnabled = it))
                        },
                        modifier = Modifier.testTag("voice_interrupt_toggle")
                    )
                }
                if (settings.voiceInterruptEnabled) {
                    OutlinedTextField(
                        value = settings.voiceStopWords,
                        onValueChange = {
                            onSettingsChange(settings.copy(voiceStopWords = it))
                        },
                        label = { Text("Слова-остановки") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("voice_stop_words")
                    )
                    Text(
                        "Через запятую. Пусто — «стоп, тихо, замолчи, хватит».",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Любая громкая речь")
                            Text(
                                "Ответ обрывается, если говорить громче порога. " +
                                    "Выключи, если динамик ловит сам себя.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = settings.voiceInterruptLoud,
                            onCheckedChange = {
                                onSettingsChange(settings.copy(voiceInterruptLoud = it))
                            },
                            modifier = Modifier.testTag("voice_interrupt_loud")
                        )
                    }
                    if (settings.voiceInterruptLoud) {
                        Text(
                            "Порог перебивания: ${settings.voiceInterruptRms}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = settings.voiceInterruptRms.toFloat(),
                            onValueChange = {
                                onSettingsChange(settings.copy(voiceInterruptRms = it.toInt()))
                            },
                            valueRange = 400f..4000f,
                            steps = 35,
                            modifier = Modifier.fillMaxWidth().testTag("voice_interrupt_rms")
                        )
                        Text(
                            "Держать громко: ${settings.voiceInterruptHoldMs} мс",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = settings.voiceInterruptHoldMs.toFloat(),
                            onValueChange = {
                                onSettingsChange(settings.copy(voiceInterruptHoldMs = it.toInt()))
                            },
                            valueRange = 100f..1000f,
                            steps = 8,
                            modifier = Modifier.fillMaxWidth().testTag("voice_interrupt_hold")
                        )
                        Text(
                            "Ниже — реагирует на короткое «эй», выше — только на уверенную речь.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (status.phase == JarvisPhase.SPEAKING) {
                    OutlinedButton(
                        onClick = onStopSpeaking,
                        modifier = Modifier.fillMaxWidth().testTag("stop_speaking")
                    ) {
                        Text("Прекратить говорить")
                    }
                }
                Divider()
                Text("Движок синтеза", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Движок — отдельное приложение с голосами: RHVoice, SherpaTTS и другие. " +
                        "Голоса принадлежат движку, поэтому при смене движка голос сбрасывается. " +
                        "Ненужный движок можно удалить — кнопкой рядом или в настройках Android.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("tts_engine_default")
                ) {
                    RadioButton(
                        selected = settings.ttsEngine.isEmpty(),
                        onClick = { onTtsEngineChange("") }
                    )
                    Text("Системный по умолчанию", style = MaterialTheme.typography.bodySmall)
                }
                ttsEngines.forEach { engine ->
                    val selected = settings.ttsEngine == engine.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("tts_engine_${engine.id}")
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onTtsEngineChange(engine.id) }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(engine.label, style = MaterialTheme.typography.bodySmall)
                            Text(
                                engine.id + if (engine.isDefault) " · по умолчанию" else "",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        if (selected && !engine.isDefault) {
                            TextButton(onClick = { onUninstallEngine(engine.id) }) {
                                Text("Удалить")
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (settings.ttsEngine.isNotEmpty()) {
                        TextButton(onClick = { onOpenEngineSettings(settings.ttsEngine) }) {
                            Text("Настройки движка")
                        }
                    }
                    TextButton(onClick = onReloadVoices) { Text("Обновить список") }
                }
                if (ttsEngines.size <= 1) {
                    Text(
                        "Другие движки не найдены. Установи RHVoice или SherpaTTS — " +
                            "они появятся в этом списке.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                when {
                    voiceEngineInstalled -> TextButton(onClick = onOpenVoiceEngine) {
                        Text("Открыть «Друг · Голос»")
                    }
                    voiceEngineBusy -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { voiceEngineProgress / 100f },
                            modifier = Modifier.width(120.dp)
                        )
                        Text(
                            if (voiceEngineProgress > 0) "$voiceEngineProgress%" else "Загрузка…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    else -> {
                        Button(onClick = onInstallVoiceEngine) {
                            Text("Установить нейроголос")
                        }
                        Text(
                            "Отдельный движок «Друг · Голос»: 4 русских голоса Piper, " +
                                "модели качаются внутри и удаляются в любой момент.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (voiceEngineError.isNotBlank()) {
                            Text(
                                "Ошибка: $voiceEngineError",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("voice_auto")) {
                    RadioButton(
                        selected = settings.voiceName.isEmpty(),
                        onClick = {
                            onSettingsChange(settings.copy(voiceName = ""))
                            onPreviewVoice("")
                        }
                    )
                    Text("Авто (голос движка по умолчанию)")
                }
                voices.forEach { voice ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("voice_${voice.id}")
                    ) {
                        RadioButton(
                            selected = settings.voiceName == voice.id,
                            onClick = {
                                onSettingsChange(settings.copy(voiceName = voice.id))
                                onPreviewVoice(voice.id)
                            }
                        )
                        Text(voice.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextButton(
                    onClick = { onPreviewVoice(settings.voiceName) },
                    modifier = Modifier.testTag("voice_preview")
                ) { Text("🔊 Прослушать выбранный голос") }
                Text(
                    "При выборе голоса сразу звучит «Привет, я друг!».",
                    style = MaterialTheme.typography.bodySmall
                )
                if (voices.isEmpty()) {
                    Text(
                        "Русские голоса не найдены у выбранного движка. Попробуй другой " +
                            "движок или установи RHVoice / SherpaTTS.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Section("Тонкая настройка", expanded["Тонкая настройка"] == true, { toggleSection(expanded, "Тонкая настройка") }, visible = currentCategory == "Тонкая настройка") {
                Text(
                    "Аудиоцикл и тайминги. Меняй по одному параметру и проверяй живым " +
                        "голосом: на разных телефонах и микрофонах лучшие значения разные.",
                    style = MaterialTheme.typography.bodySmall
                )
                Divider()

                Text("Длительность чанка: ${settings.chunkMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.chunkMs.toFloat(),
                    onValueChange = { onSettingsChange(settings.copy(chunkMs = it.toInt())) },
                    valueRange = 40f..200f,
                    steps = 7,
                    modifier = Modifier.fillMaxWidth().testTag("tune_chunk")
                )
                Text(
                    "Меньше — быстрее реакция и выше нагрузка, больше — стабильнее на слабом телефоне.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Минимальная запись: ${settings.commandMinMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.commandMinMs.toFloat(),
                    onValueChange = { onSettingsChange(settings.copy(commandMinMs = it.toInt())) },
                    valueRange = 300f..2000f,
                    steps = 16,
                    modifier = Modifier.fillMaxWidth().testTag("tune_min_capture")
                )
                Text(
                    "Короткие команды («стоп», «да») не обрываются раньше времени.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Максимальная запись: ${settings.commandMaxSeconds} с",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.commandMaxSeconds.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(commandMaxSeconds = it.toInt()))
                    },
                    valueRange = 5f..60f,
                    steps = 10,
                    modifier = Modifier.fillMaxWidth().testTag("tune_max_capture")
                )
                Text(
                    "Дольше этого команда не записывается, даже если не было паузы.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Пауза перед продолжением: ${settings.followUpCooldownMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.followUpCooldownMs.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(followUpCooldownMs = it.toInt()))
                    },
                    valueRange = 0f..3000f,
                    steps = 29,
                    modifier = Modifier.fillMaxWidth().testTag("tune_followup_cooldown")
                )
                Text(
                    "Сколько подождать после конца речи, прежде чем слушать продолжение. " +
                        "Больше — меньше шансов поймать эхо.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Кулдаун после ответа: ${settings.wakeCooldownMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.wakeCooldownMs.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(wakeCooldownMs = it.toInt()))
                    },
                    valueRange = 500f..10000f,
                    steps = 18,
                    modifier = Modifier.fillMaxWidth().testTag("tune_wake_cooldown")
                )
                Text(
                    "Кодовое слово не срабатывает сразу после ответа — эхо и хвост речи.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Повтор кодового слова не чаще: ${settings.wakeMinIntervalMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.wakeMinIntervalMs.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(wakeMinIntervalMs = it.toInt()))
                    },
                    valueRange = 500f..10000f,
                    steps = 18,
                    modifier = Modifier.fillMaxWidth().testTag("tune_wake_interval")
                )
                Text(
                    "Защита от двойного срабатывания на одну и ту же фразу.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Окно громкости: ${settings.wakeLoudWindowMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.wakeLoudWindowMs.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(wakeLoudWindowMs = it.toInt()))
                    },
                    valueRange = 500f..3000f,
                    steps = 9,
                    modifier = Modifier.fillMaxWidth().testTag("tune_wake_window")
                )
                Text(
                    "Сколько помнить, что было громко, когда Vosk выдал кодовое слово.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Защита от эха при перебивании: ${settings.bargeInGuardMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.bargeInGuardMs.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(bargeInGuardMs = it.toInt()))
                    },
                    valueRange = 0f..2000f,
                    steps = 19,
                    modifier = Modifier.fillMaxWidth().testTag("tune_barge_guard")
                )
                Text(
                    "Первые миллисекунды озвучки не слушаем: щелчок старта TTS и его эхо.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text(
                    "Чувствительность VAD: ×${String.format(Locale.getDefault(), "%.1f", settings.vadSensitivity / 10.0)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.vadSensitivity.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(vadSensitivity = it.toInt()))
                    },
                    valueRange = 15f..60f,
                    steps = 8,
                    modifier = Modifier.fillMaxWidth().testTag("tune_vad_sensitivity")
                )
                Text(
                    "Во сколько раз речь должна быть громче фона. Ниже — слышит тихую речь " +
                        "и шум, выше — только уверенную.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Удержание речи VAD: ${settings.vadHangoverMs} мс",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.vadHangoverMs.toFloat(),
                    onValueChange = {
                        onSettingsChange(settings.copy(vadHangoverMs = it.toInt()))
                    },
                    valueRange = 100f..1000f,
                    steps = 8,
                    modifier = Modifier.fillMaxWidth().testTag("tune_vad_hangover")
                )
                Text(
                    "Пауза внутри фразы, которую VAD ещё считает речью.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Section("ИИ", expanded["ИИ"] == true, { toggleSection(expanded, "ИИ") }, visible = currentCategory == "ИИ") {
                val provider = settings.resolvedProvider
                val model = settings.resolvedModel
                OcCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = provider.name,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = AiProtocol.title(provider.protocol),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(model.title, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${provider.models.size} моделей · " +
                                if (provider.apiKey.isBlank()) "ключ не задан" else "ключ сохранён",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenProviders,
                    modifier = Modifier.fillMaxWidth().testTag("providers")
                ) {
                    Text("Провайдеры и модели")
                }
                OutlinedTextField(
                    value = settings.systemPrompt,
                    onValueChange = {
                        onSettingsChange(settings.copy(systemPrompt = it.take(4_000)))
                    },
                    label = { Text("Мастер-промпт") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("system_prompt")
                )
                Text(
                    "${settings.systemPrompt.length}/4000 символов. Это характер, тон и " +
                        "предпочтения агента по умолчанию. Если в «Промптах» выбран основной " +
                        "пресет, он важнее этого поля. Фиксированные правила безопасности " +
                        "добавляются автоматически и не отключаются.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showPromptPreview = true },
                        modifier = Modifier.weight(1f).testTag("prompt_preview")
                    ) { Text("Предпросмотр") }
                    OutlinedButton(
                        onClick = {
                            onSettingsChange(
                                settings.copy(
                                    systemPrompt = JarvisSettings.DEFAULT_SYSTEM_PROMPT
                                )
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("prompt_reset")
                    ) { Text("Сбросить") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Открывать экран по слову", modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.autoOpen,
                        onCheckedChange = { onSettingsChange(settings.copy(autoOpen = it)) }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Открывать экран по кнопке наушников", modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.openUiOnVoiceCommand,
                        onCheckedChange = { onSettingsChange(settings.copy(openUiOnVoiceCommand = it)) },
                        modifier = Modifier.testTag("open_ui_voice_command")
                    )
                }
                OutlinedButton(
                    onClick = onTestAi,
                    modifier = Modifier.fillMaxWidth().testTag("test_ai")
                ) {
                    Text("Проверить ИИ")
                }
                if (testResult.isNotBlank()) {
                    Text(testResult, style = MaterialTheme.typography.bodySmall)
                }
            }

            Section("Агент", expanded["Агент"] == true, { toggleSection(expanded, "Агент") }, visible = currentCategory == "Агент") {
                val runs by com.example.hellocompose.runs.RunRepository.runs.collectAsStateWithLifecycle()
                val schedules by AgentScheduleRepository.schedules.collectAsStateWithLifecycle()
                val activeSchedules = schedules.count { it.enabled }
                OutlinedButton(
                    onClick = onOpenRuns,
                    modifier = Modifier.fillMaxWidth().testTag("open_runs")
                ) {
                    Text(if (runs.isEmpty()) "Журнал запусков" else "Журнал запусков (${runs.size})")
                }
                Text(
                    "Шаги, ошибки, токены и оценка стоимости каждого запуска.",
                    style = MaterialTheme.typography.bodySmall
                )

                OutlinedButton(
                    onClick = onOpenSchedules,
                    modifier = Modifier.fillMaxWidth().testTag("open_schedules")
                ) {
                    Text(
                        if (activeSchedules == 0) "Расписание агента"
                        else "Расписание агента ($activeSchedules)"
                    )
                }
                Text(
                    "Например: каждый день в 9:00 собрать сводку задач. " +
                        "Результат придёт уведомлением и сохранится в отдельной ветке.",
                    style = MaterialTheme.typography.bodySmall
                )

                OutlinedButton(
                    onClick = onRequestTorchPermission,
                    enabled = !torchPermissionGranted,
                    modifier = Modifier.fillMaxWidth().testTag("torch_permission")
                ) {
                    Text(
                        if (torchPermissionGranted) "Фонарик: доступ к камере есть"
                        else "Разрешить фонарик (камера)"
                    )
                }

                OutlinedButton(
                    onClick = onRequestContactsCalendarPermission,
                    enabled = !contactsCalendarGranted,
                    modifier = Modifier.fillMaxWidth().testTag("contacts_calendar_permission")
                ) {
                    Text(
                        if (contactsCalendarGranted) "Контакты, звонки, SMS и календарь: доступ есть"
                        else "Разрешить контакты, звонки, SMS и календарь"
                    )
                }
                Text(
                    "Нужно для поиска контактов, прямых звонков, SMS и событий календаря.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Автономность", style = MaterialTheme.typography.titleSmall)
                OcSegmented(
                    options = listOf(
                        "ask_all" to "Спрашивать всё",
                        "changes" to "Только изменения",
                        "auto" to "Автономно"
                    ),
                    selected = settings.agentAutonomy,
                    onSelect = {
                        onSettingsChange(settings.copy(agentAutonomy = it))
                    }
                )
                Text(
                    "«Спросить» в фоновом голосовом режиме без UI запрещает действие. " +
                        "«Автономно» использует настройки каждого инструмента.",
                    style = MaterialTheme.typography.bodySmall
                )

                val unlimitedSteps = settings.agentMaxSteps <= 0
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Максимум шагов")
                        Text(
                            if (unlimitedSteps) {
                                "Без ограничения: агент остановится сам, когда задача выполнена."
                            } else {
                                "${settings.agentMaxSteps} шагов"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = unlimitedSteps,
                        onCheckedChange = { on ->
                            onSettingsChange(settings.copy(agentMaxSteps = if (on) 0 else 8))
                        },
                        modifier = Modifier.testTag("agent_unlimited_steps")
                    )
                }
                if (!unlimitedSteps) {
                    Slider(
                        value = settings.agentMaxSteps.toFloat(),
                        onValueChange = {
                            onSettingsChange(settings.copy(agentMaxSteps = it.toInt().coerceIn(1, 30)))
                        },
                        valueRange = 1f..30f,
                        steps = 28,
                        modifier = Modifier.fillMaxWidth().testTag("agent_steps")
                    )
                }

                val unlimitedSeconds = settings.agentMaxSeconds <= 0
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Максимум секунд")
                        Text(
                            if (unlimitedSeconds) {
                                "Без ограничения по времени. Это главный предохранитель — " +
                                    "лучше оставить лимит, если шаги тоже без ограничения."
                            } else {
                                "${settings.agentMaxSeconds} секунд"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = unlimitedSeconds,
                        onCheckedChange = { on ->
                            onSettingsChange(settings.copy(agentMaxSeconds = if (on) 0 else 90))
                        },
                        modifier = Modifier.testTag("agent_unlimited_seconds")
                    )
                }
                if (!unlimitedSeconds) {
                    Slider(
                        value = settings.agentMaxSeconds.toFloat(),
                        onValueChange = {
                            onSettingsChange(settings.copy(agentMaxSeconds = it.toInt().coerceIn(10, 300)))
                        },
                        valueRange = 10f..300f,
                        steps = 28,
                        modifier = Modifier.fillMaxWidth().testTag("agent_seconds")
                    )
                }

                val unlimitedCalls = settings.agentMaxToolCalls <= 0
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Максимум вызовов инструментов")
                        Text(
                            if (unlimitedCalls) {
                                "Без ограничения: столько вызовов, сколько нужно задаче."
                            } else {
                                "${settings.agentMaxToolCalls} вызовов"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = unlimitedCalls,
                        onCheckedChange = { on ->
                            onSettingsChange(settings.copy(agentMaxToolCalls = if (on) 0 else 12))
                        },
                        modifier = Modifier.testTag("agent_unlimited_calls")
                    )
                }
                if (!unlimitedCalls) {
                    Slider(
                        value = settings.agentMaxToolCalls.toFloat(),
                        onValueChange = {
                            onSettingsChange(settings.copy(agentMaxToolCalls = it.toInt().coerceIn(1, 50)))
                        },
                        valueRange = 1f..50f,
                        steps = 48,
                        modifier = Modifier.fillMaxWidth().testTag("agent_calls")
                    )
                }
                Text(
                    "Счётчик шагов — это раунды «модель → инструмент». Слишком большой лимит " +
                        "без ограничения времени может долго тратить токены.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Тариф для оценки стоимости", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = settings.inputPricePerMillion,
                        onValueChange = {
                            onSettingsChange(
                                settings.copy(inputPricePerMillion = priceInput(it))
                            )
                        },
                        label = { Text("Вход, $/1M") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = settings.outputPricePerMillion,
                        onValueChange = {
                            onSettingsChange(
                                settings.copy(outputPricePerMillion = priceInput(it))
                            )
                        },
                        label = { Text("Выход, $/1M") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "Стоимость в журнале — оценка по этим ценам. " +
                        "Модель по умолчанию — deepseek-chat; тариф можно изменить.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Section("Проактивность", expanded["Проактивность"] == true, { toggleSection(expanded, "Проактивность") }, visible = currentCategory == "Проактивность") {
                OcCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Утренняя сводка")
                        Text(
                            "Просроченные задачи и напоминания, план на день и открытые задачи. " +
                                "Считается локально, без ИИ и без расхода токенов.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.proactiveEnabled,
                        onCheckedChange = { enabled ->
                            onSettingsChange(settings.copy(proactiveEnabled = enabled))
                            if (enabled &&
                                Build.VERSION.SDK_INT >= 33 &&
                                !notificationsGranted
                            ) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        modifier = Modifier.testTag("proactive_toggle")
                    )
                }
                if (settings.proactiveEnabled) {
                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    onSettingsChange(
                                        settings.copy(proactiveMinute = hour * 60 + minute)
                                    )
                                },
                                settings.proactiveMinute / 60,
                                settings.proactiveMinute % 60,
                                true
                            ).show()
                        },
                        modifier = Modifier.testTag("proactive_time")
                    ) {
                        Text(
                            "Время сводки: %02d:%02d".format(
                                settings.proactiveMinute / 60,
                                settings.proactiveMinute % 60
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = { ProactiveScheduler.runNow(context) },
                        modifier = Modifier.fillMaxWidth().testTag("proactive_test")
                    ) {
                        Text("Проверить сейчас")
                    }
                    if (!notificationsGranted) {
                        Text(
                            "Уведомления выключены — сводка не сможет появиться.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { ReminderPermissions.openAppSettings(context) }) {
                            Text("Открыть настройки уведомлений")
                        }
                    }
                }
                    }
                }
                OcCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Вечерний дайджест")
                        Text(
                            "Что осталось на сегодня и что запланировано на завтра. " +
                                "Только локальные данные, без ИИ.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.eveningDigestEnabled,
                        onCheckedChange = { enabled ->
                            onSettingsChange(settings.copy(eveningDigestEnabled = enabled))
                            if (enabled &&
                                Build.VERSION.SDK_INT >= 33 &&
                                !notificationsGranted
                            ) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        modifier = Modifier.testTag("evening_toggle")
                    )
                }
                if (settings.eveningDigestEnabled) {
                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    onSettingsChange(
                                        settings.copy(eveningDigestMinute = hour * 60 + minute)
                                    )
                                },
                                settings.eveningDigestMinute / 60,
                                settings.eveningDigestMinute % 60,
                                true
                            ).show()
                        },
                        modifier = Modifier.testTag("evening_time")
                    ) {
                        Text(
                            "Время дайджеста: %02d:%02d".format(
                                settings.eveningDigestMinute / 60,
                                settings.eveningDigestMinute % 60
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            ProactiveScheduler.runNow(context, ProactiveState.KIND_EVENING)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("evening_test")
                    ) {
                        Text("Проверить вечерний сейчас")
                    }
                    if (!notificationsGranted) {
                        Text(
                            "Уведомления выключены — дайджест не сможет появиться.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                    }
                }
                OutlinedButton(
                    onClick = onOpenTriggers,
                    modifier = Modifier.fillMaxWidth().testTag("open_triggers")
                ) {
                    Text("Триггеры: задачи, календарь и места")
                }
                Text(
                    "Просроченные задачи, события за 15 минут и GPS-места. " +
                        "Тихие часы и журнал срабатываний — на отдельной странице.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Section("Поведение", expanded["Поведение"] == true, { toggleSection(expanded, "Поведение") }, visible = currentCategory == "Поведение") {
                val profile = settings.agentProfile()
                val profileChanges by AgentProfileHistory.changes.collectAsStateWithLifecycle()

                Text("Обращение", style = MaterialTheme.typography.titleSmall)
                OcSegmented(
                    options = listOf("vy" to "На «вы»", "ty" to "На «ты»"),
                    selected = profile.address,
                    onSelect = {
                        onSettingsChange(settings.withAgentProfile(profile.copy(address = it)))
                    }
                )

                Text("Длина ответа", style = MaterialTheme.typography.titleSmall)
                OcSegmented(
                    options = listOf("full" to "Полно", "short" to "Кратко"),
                    selected = profile.answerLength,
                    onSelect = {
                        onSettingsChange(
                            settings.withAgentProfile(profile.copy(answerLength = it))
                        )
                    }
                )

                Text("HTML для сводок", style = MaterialTheme.typography.titleSmall)
                OcSegmented(
                    options = listOf(
                        "always" to "Всегда",
                        "on_request" to "По просьбе",
                        "off" to "Выкл"
                    ),
                    selected = profile.htmlSummaries,
                    onSelect = {
                        onSettingsChange(
                            settings.withAgentProfile(profile.copy(htmlSummaries = it))
                        )
                    }
                )

                Text("Уточнения", style = MaterialTheme.typography.titleSmall)
                OcSegmented(
                    options = listOf(
                        "critical" to "Критичные",
                        "always" to "Всегда",
                        "never" to "Никогда"
                    ),
                    selected = profile.clarify,
                    onSelect = {
                        onSettingsChange(
                            settings.withAgentProfile(profile.copy(clarify = it))
                        )
                    }
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Примеры в промпте", modifier = Modifier.weight(1f))
                    Switch(
                        checked = profile.useExamples,
                        onCheckedChange = {
                            onSettingsChange(
                                settings.withAgentProfile(profile.copy(useExamples = it))
                            )
                        },
                        modifier = Modifier.testTag("agent_examples")
                    )
                }

                OutlinedTextField(
                    value = profile.extraInstructions,
                    onValueChange = {
                        onSettingsChange(
                            settings.withAgentProfile(
                                profile.copy(extraInstructions = it)
                            )
                        )
                    },
                    label = { Text("Дополнительные инструкции") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("agent_extra")
                )
                Text(
                    "Добавляются перед фиксированными правилами. Не могут отключить " +
                        "подтверждения, права инструментов и песочницу HTML.",
                    style = MaterialTheme.typography.bodySmall
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showPromptPreview = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("Мастер-промпт") }
                    OutlinedButton(
                        onClick = {
                            onSettingsChange(settings.withAgentProfile(AgentProfile.DEFAULT))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Сбросить") }
                }

                profileChanges.firstOrNull()?.let { change ->
                    Text(
                        "Последнее изменение: " +
                            (if (change.by == "agent") "агент" else "пользователь") +
                            " · " + android.text.format.DateFormat.format("dd.MM HH:mm", change.at) +
                            if (change.reason.isNotBlank()) " · ${change.reason}" else "",
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = {
                        AgentProfileHistory.undoLast()?.let { before ->
                            onSettingsChange(settings.withAgentProfile(before))
                        }
                    }) { Text("Отменить последнее изменение") }
                }
            }

            Section("Промпты", expanded["Промпты"] == true, { toggleSection(expanded, "Промпты") }, visible = currentCategory == "Промпты") {
                val promptPresets by PromptPresetStore.presets.collectAsStateWithLifecycle()
                var editorOpen by remember { mutableStateOf(false) }
                var editorId by remember { mutableStateOf<String?>(null) }
                var editorName by remember { mutableStateOf("") }
                var editorPrompt by remember { mutableStateOf("") }
                var editorEmoji by remember { mutableStateOf("🤖") }
                var editorError by remember { mutableStateOf("") }
                var menuPreset by remember { mutableStateOf<PromptPreset?>(null) }

                fun openEditor(preset: PromptPreset?) {
                    editorId = preset?.id
                    editorName = preset?.name ?: ""
                    editorPrompt = preset?.prompt ?: ""
                    editorEmoji = preset?.emoji ?: "🤖"
                    editorError = ""
                    editorOpen = true
                }

                Text(
                    "Смайлик — это пресет. Нажмите на него в шапке чата, чтобы выбрать. " +
                        "«Основной» применяется к голосу, расписаниям и новым веткам.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = { openEditor(null) },
                    modifier = Modifier.fillMaxWidth().testTag("preset_add")
                ) { Text("＋ Добавить промпт") }

                promptPresets.forEach { preset ->
                    val isMain = settings.promptPresetId == preset.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { menuPreset = preset }
                            .padding(vertical = 8.dp)
                            .testTag("preset_row_${preset.id}")
                    ) {
                        Text(preset.emoji, fontSize = 20.sp)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(preset.name, style = MaterialTheme.typography.titleSmall)
                                if (preset.builtin) OcBadge("встроенный")
                                if (isMain) OcBadge("основной")
                            }
                            Text(
                                preset.prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "⋯",
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Divider()
                }

                menuPreset?.let { preset ->
                    val isMain = settings.promptPresetId == preset.id
                    AlertDialog(
                        onDismissRequest = { menuPreset = null },
                        title = { Text("${preset.emoji} ${preset.name}") },
                        text = {
                            Column {
                                Text(
                                    preset.prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 5,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                if (preset.builtin) {
                                    Text(
                                        "Встроенный пресет: изменить нельзя, только дублировать.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Divider(Modifier.padding(vertical = 6.dp))
                                TextButton(
                                    enabled = !isMain,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        onSettingsChange(
                                            settings.copy(promptPresetId = preset.id)
                                        )
                                        menuPreset = null
                                    }
                                ) { Text(if (isMain) "Уже основной" else "Сделать основным") }
                                if (!preset.builtin) {
                                    TextButton(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            openEditor(preset)
                                            menuPreset = null
                                        }
                                    ) { Text("Изменить") }
                                }
                                TextButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        PromptPresetStore.duplicate(preset.id)
                                        menuPreset = null
                                    }
                                ) { Text("Дублировать") }
                                if (!preset.builtin) {
                                    TextButton(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            PromptPresetStore.delete(preset.id)
                                            if (isMain) {
                                                onSettingsChange(settings.copy(promptPresetId = ""))
                                            }
                                            menuPreset = null
                                        }
                                    ) {
                                        Text(
                                            "Удалить",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { menuPreset = null }) { Text("Закрыть") }
                        }
                    )
                }

                if (editorOpen) {
                    AlertDialog(
                        onDismissRequest = { editorOpen = false },
                        title = {
                            Text(if (editorId == null) "Новый промпт" else "Изменить промпт")
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = editorEmoji,
                                        onValueChange = { editorEmoji = it.take(8) },
                                        label = { Text("Смайлик") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(0.35f)
                                            .testTag("preset_emoji")
                                    )
                                    OutlinedTextField(
                                        value = editorName,
                                        onValueChange = { editorName = it.take(60) },
                                        label = { Text("Название") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(0.65f)
                                            .testTag("preset_name")
                                    )
                                }
                                OutlinedTextField(
                                    value = editorPrompt,
                                    onValueChange = { editorPrompt = it.take(8_000) },
                                    label = { Text("Мастер-промпт") },
                                    minLines = 6,
                                    modifier = Modifier.fillMaxWidth().testTag("preset_prompt")
                                )
                                if (editorError.isNotBlank()) {
                                    Text(
                                        editorError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val saved = PromptPresetStore.save(
                                    id = editorId,
                                    name = editorName,
                                    prompt = editorPrompt,
                                    emoji = editorEmoji
                                )
                                if (saved == null) {
                                    editorError = "Нужны название и текст промпта."
                                } else {
                                    editorOpen = false
                                }
                            }) { Text("Сохранить") }
                        },
                        dismissButton = {
                            TextButton(onClick = { editorOpen = false }) { Text("Отмена") }
                        }
                    )
                }
            }

            Section("Память", expanded["Память"] == true, { toggleSection(expanded, "Память") }, visible = currentCategory == "Память") {
                val facts by MemoryRepository.facts.collectAsStateWithLifecycle()
                Text(
                    "Факты, которые агент помнит между диалогами. Скажи: «запомни, что …».",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Запоминать автоматически")
                        Text(
                            "После ответа агент отдельным запросом выделяет устойчивые факты " +
                                "и дописывает их в память. Тратит немного токенов.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.memoryAutoCapture,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(memoryAutoCapture = it))
                        },
                        modifier = Modifier.testTag("memory_auto_capture")
                    )
                }
                if (facts.isEmpty()) {
                    Text("Пока пусто.", style = MaterialTheme.typography.bodySmall)
                } else {
                    facts.take(20).forEach { fact ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                fact.text,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = { MemoryRepository.remove(fact.id) }) {
                                Text("✕")
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { MemoryRepository.clear() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Очистить память") }
                }

                Divider()
                val entities by EntityRepository.entities.collectAsStateWithLifecycle()
                Text("Сущности", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Люди, проекты, места и привычки со связями. Скажи: «Запомни, что " +
                        "Аня работает над проектом X».",
                    style = MaterialTheme.typography.bodySmall
                )
                if (entities.isEmpty()) {
                    Text("Пока пусто.", style = MaterialTheme.typography.bodySmall)
                } else {
                    entities.take(20).forEach { entity ->
                        OcCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${EntityTypes.label(entity.type)} · ${entity.name}",
                                        fontSize = 14.5.sp,
                                        lineHeight = 19.sp
                                    )
                                    if (entity.summary.isNotBlank()) {
                                        Text(
                                            entity.summary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    if (entity.relations.isNotEmpty()) {
                                        Text(
                                            "Связи: " + entity.relations.joinToString("; ") {
                                                it.target + if (it.label.isBlank()) "" else " (${it.label})"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                TextButton(onClick = { EntityRepository.remove(entity.id) }) {
                                    Text("✕")
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { EntityRepository.clear() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Очистить сущности") }
                }
            }

            Section("Безопасность", expanded["Безопасность"] == true, { toggleSection(expanded, "Безопасность") }, visible = currentCategory == "Безопасность") {
                val safAccess = remember(phoneTick) { PhoneFiles.hasSafAccess() }
                val allFilesAccess = remember(phoneTick) { PhoneFiles.hasAllFilesAccess() }
                Text(
                    "Сеть, доступ к файлам и HTML. Опасные пункты подписаны — включайте осознанно.",
                    style = MaterialTheme.typography.bodySmall
                )
                SecuritySwitchRow(
                    title = "Сетевые инструменты агента",
                    subtitle = "Поиск, чтение страниц, SSH и MCP. Выключите, чтобы агент не выходил в сеть.",
                    checked = settings.securityAllowNetwork,
                    onChange = {
                        onSettingsChange(settings.copy(securityAllowNetwork = it))
                    }
                )
                SecuritySwitchRow(
                    title = "Подтверждать отправку файлов по SSH",
                    subtitle = "Даже в автономном режиме ssh_upload спросит разрешение.",
                    checked = settings.securityConfirmSshUploads,
                    onChange = {
                        onSettingsChange(settings.copy(securityConfirmSshUploads = it))
                    }
                )
                SecuritySwitchRow(
                    title = "Подтверждать изменения файлов телефона",
                    subtitle = "Запись и удаление в выбранной папке.",
                    checked = settings.securityConfirmPhoneWrites,
                    onChange = {
                        onSettingsChange(settings.copy(securityConfirmPhoneWrites = it))
                    }
                )
                SecuritySwitchRow(
                    title = "HTML: загрузка из интернета",
                    subtitle = "Картинки, шрифты и стили с внешних сайтов. Это канал утечки данных.",
                    checked = settings.securityHtmlNetwork,
                    onChange = {
                        onSettingsChange(settings.copy(securityHtmlNetwork = it))
                    }
                )
                if (settings.securityHtmlNetwork) {
                    Text(
                        "Включено: HTML-карточка сможет обращаться к внешним сайтам. " +
                            "Не показывайте так карточки с приватными данными.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                SecuritySwitchRow(
                    title = "HTML: JavaScript",
                    subtitle = "Интерактивные карточки. Выключите для максимальной безопасности.",
                    checked = settings.securityHtmlScripts,
                    onChange = {
                        onSettingsChange(settings.copy(securityHtmlScripts = it))
                    }
                )
                SecuritySwitchRow(
                    title = "Защита от скриншотов",
                    subtitle = "Скрывает содержимое в списке недавних и запрещает снимки экрана (FLAG_SECURE).",
                    checked = settings.securityScreenProtection,
                    onChange = {
                        onSettingsChange(settings.copy(securityScreenProtection = it))
                    }
                )
                Text(
                    "Файлы телефона",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    when {
                        allFilesAccess -> "Доступ: всё хранилище (специальное разрешение Android)."
                        safAccess -> "Папка: ${PhoneFiles.displayName()}"
                        else -> "Доступ не выдан. Выберите папку или включите доступ ко всем файлам."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { treeLauncher.launch(null) },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (safAccess) "Изменить папку" else "Выбрать папку") }
                    if (safAccess && !allFilesAccess) {
                        OutlinedButton(
                            onClick = {
                                PhoneFiles.clear()
                                phoneTick += 1
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Забрать доступ") }
                    }
                }
                if (Build.VERSION.SDK_INT >= 30) {
                    OutlinedButton(
                        onClick = { PhoneFiles.openAllFilesSettings(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (allFilesAccess) "Настроить доступ ко всем файлам"
                            else "Доступ ко всем файлам"
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenFiles,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Открыть экран «Файлы»") }
                Text(
                    "Android запрещает выбрать корень хранилища через SAF на версии 11+. " +
                        "Для всего хранилища включите «Доступ ко всем файлам» в системных " +
                        "настройках. Папки Android/data и obb система может не отдать и тогда.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Section("Данные", expanded["Данные"] == true, { toggleSection(expanded, "Данные") }, visible = currentCategory == "Данные") {
                Text(
                    "Резервная копия заметок, задач, диалогов и журнала запусков. " +
                        "Импорт заменит текущие данные после подтверждения. " +
                        "Файл можно зашифровать паролем — пароль нигде не хранится.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = {
                        pendingExportPassword = null
                        exportLauncher.launch("Drug-backup-${System.currentTimeMillis()}.json")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("backup_export")
                ) {
                    Text("Экспорт в JSON")
                }
                OutlinedButton(
                    onClick = {
                        exportPassword = ""
                        exportPasswordRepeat = ""
                        exportPasswordError = ""
                        exportPasswordDialog = true
                    },
                    modifier = Modifier.fillMaxWidth().testTag("backup_export_encrypted")
                ) {
                    Text("Экспорт с паролем")
                }
                OutlinedButton(
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/json", "text/plain", "application/octet-stream")
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("backup_import")
                ) {
                    Text("Импорт из файла")
                }
                if (backupStatus.isNotBlank()) {
                    Text(backupStatus, style = MaterialTheme.typography.bodySmall)
                }
            }

            Section("Навыки и MCP", expanded["Навыки и MCP"] == true, { toggleSection(expanded, "Навыки и MCP") }, visible = currentCategory == "Навыки и MCP") {
                Text(
                    "Встроенные навыки: " + SkillRegistry.all().joinToString(", ") { it.name },
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = settings.mcpServers,
                    onValueChange = { onSettingsChange(settings.copy(mcpServers = it)) },
                    label = { Text("MCP-серверы (URL, по одному в строке)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Пример: http://192.168.1.10:8080/mcp — инструменты сервера станут доступны ИИ",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "MCP-серверу доверяет пользователь. Инструменты MCP по умолчанию " +
                        "спрашивают подтверждение; разрешать без вопросов — только для своих серверов.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Section("Мои инструменты", expanded["Мои инструменты"] == true, { toggleSection(expanded, "Мои инструменты") }, visible = currentCategory == "Мои инструменты") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Пользовательские инструменты")
                        Text(
                            "JSON-рецепты из шагов http, read_file, write_file, add_note и " +
                                "add_task. Агент создаёт их сам через create_tool; запуск по " +
                                "умолчанию требует подтверждения.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.customToolsEnabled,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(customToolsEnabled = it))
                        },
                        modifier = Modifier.testTag("custom_tools_toggle")
                    )
                }
                Text(
                    "Скажи: «Собери инструмент, который забирает курс с сайта и сохраняет " +
                        "заметку». Или удали инструмент здесь.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (customTools.isEmpty()) {
                    Text("Пока пусто.", style = MaterialTheme.typography.bodySmall)
                } else {
                    customTools.forEach { tool ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tool.name, style = MaterialTheme.typography.bodyMedium)
                                Text(tool.description, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    tool.stepsSummary(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { CustomToolStore.delete(tool.name) }) {
                                Text("✕")
                            }
                        }
                    }
                }
            }

            Section("Python", expanded["Python"] == true, { toggleSection(expanded, "Python") }, visible = currentCategory == "Python") {
                val colors = OcTheme.colors
                OcSwitchRow(
                    title = "Встроенный Python",
                    subtitle = "инструмент python_exec",
                    checked = settings.pythonEnabled,
                    onCheckedChange = {
                        pythonStatus = ""
                        onSettingsChange(settings.copy(pythonEnabled = it))
                    },
                    modifier = Modifier.testTag("python_toggle")
                )
                OcDivider()
                val allPython = settings.pythonAllowNetwork && settings.pythonAllowProcesses
                OcSwitchRow(
                    title = "Дать Python все права",
                    subtitle = "сеть и процессы сразу",
                    checked = allPython,
                    onCheckedChange = {
                        onSettingsChange(
                            settings.copy(
                                pythonEnabled = if (it) true else settings.pythonEnabled,
                                pythonAllowNetwork = it,
                                pythonAllowProcesses = it
                            )
                        )
                    },
                    modifier = Modifier.testTag("python_all_toggle")
                )
                OcDivider()
                OcSwitchRow(
                    title = "Разрешить сеть",
                    subtitle = "в обход сетевых настроек агента",
                    checked = settings.pythonAllowNetwork,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(pythonAllowNetwork = it))
                    },
                    modifier = Modifier.testTag("python_network_toggle")
                )
                OcDivider()
                OcSwitchRow(
                    title = "Разрешить процессы",
                    subtitle = "subprocess и команды ОС",
                    checked = settings.pythonAllowProcesses,
                    onCheckedChange = {
                        onSettingsChange(settings.copy(pythonAllowProcesses = it))
                    },
                    modifier = Modifier.testTag("python_processes_toggle")
                )

                Text(
                    "Лимиты",
                    fontSize = 11.sp,
                    letterSpacing = 0.7.sp,
                    color = colors.textFaint,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberSettingField(
                        label = "Таймаут, с",
                        value = settings.pythonTimeoutSeconds,
                        range = 1..300,
                        onValueChange = {
                            onSettingsChange(settings.copy(pythonTimeoutSeconds = it))
                        },
                        tag = "python_timeout_limit",
                        modifier = Modifier.weight(1f)
                    )
                    NumberSettingField(
                        label = "Код, символов",
                        value = settings.pythonMaxCodeChars,
                        range = 1_000..200_000,
                        onValueChange = {
                            onSettingsChange(settings.copy(pythonMaxCodeChars = it))
                        },
                        tag = "python_code_limit",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberSettingField(
                        label = "Вывод, символов",
                        value = settings.pythonMaxOutputChars,
                        range = 500..200_000,
                        onValueChange = {
                            onSettingsChange(settings.copy(pythonMaxOutputChars = it))
                        },
                        tag = "python_output_limit",
                        modifier = Modifier.weight(1f)
                    )
                    NumberSettingField(
                        label = "Ошибка, символов",
                        value = settings.pythonMaxErrorChars,
                        range = 500..50_000,
                        onValueChange = {
                            onSettingsChange(settings.copy(pythonMaxErrorChars = it))
                        },
                        tag = "python_error_limit",
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        pythonStatus = "Проверяю…"
                        scope.launch {
                            pythonStatus = withContext(Dispatchers.IO) {
                                PythonSandbox.selfTest()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("python_test"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.layer02,
                        contentColor = colors.textBase
                    )
                ) { Text("Проверить Python") }
                if (pythonStatus.isNotBlank()) {
                    OcCard {
                        Text(
                            pythonStatus,
                            modifier = Modifier.padding(12.dp),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = colors.textMuted
                        )
                    }
                }
                Text(
                    "Это не песочница ОС: код видит файлы приложения. " +
                        "Запуск по подтверждению.",
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = colors.textFaint
                )
            }

            if (currentCategory == null) {
                Text(
                    "Изменения сохраняются автоматически",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    pendingImport?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Импорт резервной копии") },
            text = {
                Text(
                    BackupManager.describe(backup.counts) +
                        "\n\nТекущие заметки, задачи, диалоги и журнал будут заменены."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = backup
                    pendingImport = null
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) { BackupManager.restore(context, chosen) }
                        }.onSuccess {
                            runCatching { TasksWidget().updateAll(context) }
                            backupStatus = "Данные импортированы"
                        }.onFailure {
                            backupStatus = "Ошибка импорта: ${it.message}"
                        }
                    }
                }) { Text("Заменить") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("Отмена") }
            }
        )
    }

    if (exportPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                exportPasswordDialog = false
                exportPassword = ""
                exportPasswordRepeat = ""
                exportPasswordError = ""
            },
            title = { Text("Пароль для резервной копии") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Пароль нигде не сохраняется. Без него зашифрованный файл " +
                            "не открыть — сохраните его отдельно.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = exportPassword,
                        onValueChange = { exportPassword = it },
                        label = { Text("Пароль, минимум ${BackupCrypto.MIN_PASSWORD} символов") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportPasswordRepeat,
                        onValueChange = { exportPasswordRepeat = it },
                        label = { Text("Повторите пароль") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (exportPasswordError.isNotBlank()) {
                        Text(
                            exportPasswordError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        exportPassword.length < BackupCrypto.MIN_PASSWORD ->
                            exportPasswordError =
                                "Пароль должен быть не короче ${BackupCrypto.MIN_PASSWORD} символов"
                        exportPassword != exportPasswordRepeat ->
                            exportPasswordError = "Пароли не совпадают"
                        else -> {
                            pendingExportPassword = exportPassword.toCharArray()
                            exportPasswordDialog = false
                            exportPassword = ""
                            exportPasswordRepeat = ""
                            exportPasswordError = ""
                            exportLauncher.launch(
                                "Drug-backup-${System.currentTimeMillis()}.json"
                            )
                        }
                    }
                }) { Text("Экспортировать") }
            },
            dismissButton = {
                TextButton(onClick = {
                    exportPasswordDialog = false
                    exportPassword = ""
                    exportPasswordRepeat = ""
                    exportPasswordError = ""
                }) { Text("Отмена") }
            }
        )
    }

    encryptedImportRaw?.let { raw ->
        AlertDialog(
            onDismissRequest = {
                encryptedImportRaw = null
                importPassword = ""
                importPasswordError = ""
            },
            title = { Text("Зашифрованная копия") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Введите пароль, которым шифровали файл.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = importPassword,
                        onValueChange = { importPassword = it },
                        label = { Text("Пароль") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (importPasswordError.isNotBlank()) {
                        Text(
                            importPasswordError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val password = importPassword
                    if (password.isEmpty()) {
                        importPasswordError = "Введите пароль"
                    } else {
                        scope.launch {
                            val plain = withContext(Dispatchers.IO) {
                                BackupCrypto.decrypt(raw, password)
                            }
                            if (plain == null) {
                                importPasswordError = "Неверный пароль или повреждённый файл"
                            } else {
                                val parsed = runCatching { BackupManager.parse(plain) }.getOrNull()
                                if (parsed == null) {
                                    importPasswordError = "Это не резервная копия «Друга»"
                                } else {
                                    encryptedImportRaw = null
                                    importPassword = ""
                                    importPasswordError = ""
                                    pendingImport = parsed
                                }
                            }
                        }
                    }
                }) { Text("Расшифровать") }
            },
            dismissButton = {
                TextButton(onClick = {
                    encryptedImportRaw = null
                    importPassword = ""
                    importPasswordError = ""
                }) { Text("Отмена") }
            }
        )
    }

    if (showPromptPreview) {
        AlertDialog(
            onDismissRequest = { showPromptPreview = false },
            title = { Text("Мастер-промпт") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        AgentPrompt.preview(PromptPresetStore.withPrompt(settings, null)),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPromptPreview = false }) { Text("Закрыть") }
            }
        )
    }
}

private fun toggleSection(expanded: MutableMap<String, Boolean>, key: String) {
    expanded[key] = !(expanded[key] ?: false)
}

@Composable
private fun Section(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    visible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!visible) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun AccentRow(selected: String, onPick: (String) -> Unit) {
    val presetHexes = AccentPresets.map { it.first }
    var custom by remember(selected) {
        mutableStateOf(
            if (selected.uppercase() in presetHexes) "" else selected.uppercase()
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AccentPresets.forEach { (hex, _) ->
                val color = accentColor(hex)
                val isSelected = hex.equals(selected, ignoreCase = true)
                Box(
                    Modifier
                        .size(34.dp)
                        .background(color, CircleShape)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onPick(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Text(
                            "✓",
                            color = if (color.luminance() > 0.5f) Color.Black else Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = custom,
                onValueChange = { raw ->
                    custom = accentHexInput(raw)
                    parseAccentHex(custom)?.let(onPick)
                },
                label = { Text("Свой HEX") },
                placeholder = { Text("#3B5CF6") },
                singleLine = true,
                isError = custom.isNotEmpty() && parseAccentHex(custom) == null,
                supportingText = {
                    if (custom.isNotEmpty() && parseAccentHex(custom) == null) {
                        Text("Формат: #RRGGBB")
                    }
                },
                modifier = Modifier.weight(1f).testTag("accent_hex")
            )
            val preview = parseAccentHex(custom)?.let { accentColor(it) }
            if (preview != null) {
                Box(
                    Modifier
                        .padding(start = 12.dp)
                        .size(30.dp)
                        .background(preview, CircleShape)
                )
            }
        }
    }
}

/** Оставляет в поле HEX только допустимые символы и ставит решётку. */
private fun accentHexInput(raw: String): String {
    val digits = raw
        .filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
        .take(6)
        .uppercase()
    return if (digits.isEmpty()) "" else "#$digits"
}

/** Числовое поле настроек: показывает диапазон и сохраняет введённое значение. */
@Composable
private fun NumberSettingField(
    label: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    var text by remember { mutableStateOf(value.toString()) }
    val number = text.toIntOrNull()
    val invalid = text.isNotEmpty() && (number == null || number !in range)
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(6)
            text = digits
            digits.toIntOrNull()?.let(onValueChange)
        },
        label = { Text(label) },
        singleLine = true,
        isError = invalid,
        supportingText = { Text("${range.first}–${range.last}") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.testTag(tag)
    )
}

/** Оставляет в поле тарифа только цифры и десятичный разделитель. */
private fun priceInput(raw: String): String =
    raw.filter { it.isDigit() || it == '.' || it == ',' }.take(8)

/** Подсказывает, почему выбранная фраза может плохо распознаваться. */
private fun wakeWordWarning(raw: String): String? {
    val words = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    val normalized = WakeWordMatcher.normalize(raw)
    if (normalized.any { it in 'a'..'z' }) {
        return "Русская модель может не знать латинское слово. Лучше «Джарвис» или «Друг»."
    }
    if (words.size > 2) {
        return "Слишком много слов: Vosk может разделить фразу паузой."
    }
    if (words.any { it.length <= 2 }) {
        return "Короткие слова («ух», «ты», «ж») Vosk часто теряет или склеивает. Лучше «Джарвис» или «Друг»."
    }
    if (words.size == 2) {
        return "Два слова: не делайте длинную паузу между ними."
    }
    return null
}

private data class SettingsCategory(
    val title: String,
    val icon: ImageVector,
    val summary: String
)

private fun autonomyLabel(value: String): String = when (value) {
    "ask_all" -> "Спрашивать всё"
    "changes" -> "Только изменения"
    else -> "Автономно"
}

private fun formatMinute(minute: Int): String =
    "%02d:%02d".format(minute / 60, minute % 60)

private fun phaseText(status: JarvisStatus): String = when {
    status.error != null -> "Остановлен: ${status.error}"
    !status.running && status.phase == JarvisPhase.STOPPED -> "Выключен"
    status.phase == JarvisPhase.LOADING -> "Загружаю модель…"
    status.phase == JarvisPhase.LISTENING_WAKE -> "Слушаю кодовое слово"
    status.phase == JarvisPhase.CAPTURING -> "Говори, я слушаю…"
    status.phase == JarvisPhase.THINKING -> "Думаю…"
    status.phase == JarvisPhase.SPEAKING -> "Отвечаю…"
    else -> "Работает"
}

private fun answerMeta(status: JarvisStatus): String {
    if (status.lastGenerationMs <= 0L && status.lastCompletionTokens == 0) return ""
    val seconds = status.lastGenerationMs / 1000.0
    val rate = if (seconds > 0) status.lastCompletionTokens / seconds else 0.0
    return "${decimalOne(seconds)} с · ${status.lastCompletionTokens} ток · " +
        "${decimalOne(rate)} ток/с"
}

private fun decimalOne(value: Double): String =
    String.format(Locale.US, "%.1f", value).replace('.', ',')

/** Короткая подпись для сегментов микрофона. */
private fun shortMicLabel(label: String): String = when {
    label.startsWith("Микрофон телефона") -> "Телефон"
    label.startsWith("Гарнитура") -> "Гарнитура"
    label.startsWith("USB") -> "USB"
    label.startsWith("Bluetooth LE") -> "BT LE"
    label.startsWith("Bluetooth") -> "Bluetooth"
    else -> label.substringBefore(" ·")
}

@Composable
private fun StatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    OcCard(modifier = modifier) {
        Column(
            Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                value,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = OcTheme.colors.textBase
            )
            Text(
                label,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = OcTheme.colors.textMuted
            )
        }
    }
}

@Composable
private fun SecuritySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
