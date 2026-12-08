package com.example.hellocompose.ui

import android.Manifest
import com.example.hellocompose.ui.components.OcFilterChip
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.data.AiModel
import com.example.hellocompose.data.AiProvider
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.ProviderPresets
import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.model.ModelDownloadState
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.speech.SpeechModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OnboardingScreen(
    settings: JarvisSettings,
    installedModelIds: Set<String>,
    downloadProgress: Int?,
    onSave: (JarvisSettings) -> Unit,
    onSkip: () -> Unit,
    onDownloadModel: (String) -> Unit,
    onPreviewVoice: (String) -> Unit
) {
    val context = LocalContext.current
    var apiKey by remember { mutableStateOf(settings.resolvedApiKey) }
    var baseUrl by remember { mutableStateOf(settings.resolvedBaseUrl) }
    var protocol by remember { mutableStateOf(settings.resolvedProvider.protocol) }
    var providerName by remember { mutableStateOf(settings.resolvedProvider.name) }
    var modelName by remember { mutableStateOf(settings.resolvedModelId) }
    var models by remember { mutableStateOf(settings.resolvedProvider.models) }
    var modelsExpanded by remember { mutableStateOf(false) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelsMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var modelId by remember {
        mutableStateOf(settings.modelId.ifBlank { SpeechModels.DEFAULT_ID })
    }
    var error by remember { mutableStateOf("") }
    var permissionTick by remember { mutableIntStateOf(0) }
    val activeDownload by ModelDownloadState.activeModel.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micGranted = remember(permissionTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }
    val notificationsGranted = remember(permissionTick) {
        ReminderPermissions.notificationsGranted(context)
    }
    val exactAlarms = remember(permissionTick) {
        ReminderPermissions.exactAlarmsGranted(context)
    }
    val batteryUnrestricted = remember(permissionTick) {
        val pm = context.getSystemService(PowerManager::class.java)
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    val compactReady = SpeechModels.WAKE_WORD_MODEL_ID in installedModelIds
    val selectedReady = modelId in installedModelIds

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionTick++ }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "ДРУГ",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .background(
                    MaterialTheme.colorScheme.primaryContainer,
                    RoundedCornerShape(50)
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
        Text(
            "Привет, я Друг",
            fontSize = 25.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Настроим за минуту: подключим ИИ, скачаем компактную модель и выдадим разрешения. " +
                "Потом всё это можно изменить в настройках.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OnboardingCard("1. Подключение к ИИ") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProviderPresets.all.take(3).forEach { preset ->
                    OcFilterChip(
                        selected = providerName == preset.name &&
                            protocol == preset.protocol &&
                            baseUrl == preset.baseUrl,
                        onClick = {
                            providerName = preset.name
                            protocol = preset.protocol
                            baseUrl = preset.baseUrl
                            models = preset.models
                            modelName = preset.models.firstOrNull()?.id.orEmpty()
                            modelsMessage = ""
                            error = ""
                        },
                        label = { Text(preset.name) }
                    )
                }
            }
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it; error = "" },
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        loadingModels = true
                        modelsMessage = ""
                        val cleanUrl = baseUrl.trim().ifBlank { JarvisSettings.DEFAULT_BASE_URL }
                        val provider = AiProvider(
                            id = "onboarding",
                            name = providerName.ifBlank { AiProvider.hostName(cleanUrl) },
                            protocol = protocol,
                            baseUrl = cleanUrl,
                            apiKey = apiKey.trim(),
                            models = models
                        )
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) { AiClient().listModels(provider) }
                            }.onSuccess { fetched ->
                                val known = models.associateBy { it.id }
                                val merged = fetched.map { fresh ->
                                    val old = known[fresh.id]
                                    if (old == null) fresh else fresh.copy(
                                        name = old.name.ifBlank { fresh.name },
                                        inputPrice = old.inputPrice,
                                        outputPrice = old.outputPrice
                                    )
                                }
                                models = merged
                                if (merged.isNotEmpty() && merged.none { it.id == modelName }) {
                                    modelName = merged.first().id
                                }
                                modelsMessage = "Загружено моделей: ${merged.size}"
                            }.onFailure {
                                modelsMessage = "Не удалось загрузить: ${it.message}"
                            }
                            loadingModels = false
                        }
                    },
                    enabled = !loadingModels && apiKey.isNotBlank() && baseUrl.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (loadingModels) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Загрузить модели")
                    }
                }
                Box {
                    OutlinedButton(
                        onClick = { modelsExpanded = true },
                        enabled = models.isNotEmpty()
                    ) { Text("Выбрать") }
                    DropdownMenu(
                        expanded = modelsExpanded,
                        onDismissRequest = { modelsExpanded = false }
                    ) {
                        models.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(item.title)
                                        Text(
                                            item.id,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    modelName = item.id
                                    modelsExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            if (modelsMessage.isNotBlank()) {
                Text(
                    text = modelsMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text("Модель") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "DeepSeek, OpenAI, Anthropic или любой OpenAI-совместимый API. " +
                    "Ключ хранится только на телефоне.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OnboardingCard("2. Голос и слух") {
            SpeechModels.ALL.forEach { model ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = modelId == model.id,
                        onClick = { modelId = model.id }
                    )
                    Column(Modifier.weight(1f)) {
                        Text(model.title, fontWeight = FontWeight.SemiBold)
                        Text(
                            model.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (model.id == SpeechModels.WAKE_WORD_MODEL_ID && !compactReady) {
                            Text(
                                "Обязательна для кодового слова",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Text(
                        if (model.id in installedModelIds) "✓" else "—",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = { onDownloadModel(model.id) },
                    enabled = downloadProgress == null && model.id !in installedModelIds,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            model.id in installedModelIds -> "Уже скачана"
                            activeDownload == model.id && downloadProgress != null ->
                                "Скачиваю $downloadProgress%"
                            activeDownload != null ->
                                "Сначала закончится другая загрузка"
                            model.approxMb >= 1000 -> "Скачать · ~1 ГБ"
                            else -> "Скачать · ${model.approxMb} МБ"
                        }
                    )
                }
            }
            if (!compactReady) {
                Text(
                    "Компактная модель нужна для кодового слова, даже если для запросов " +
                        "выбрана полная. Без неё голосовое управление не запустится.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (!selectedReady) {
                Text(
                    "Выбранная модель ещё не скачана — запросы пойдут через компактную.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "Лучше по Wi-Fi. Полная модель ~1 ГБ, заметно точнее на сложной речи.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { onPreviewVoice(settings.voiceName) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("🔊 Проверить голос: «Привет, я друг!»") }
        }

        OnboardingCard("3. Разрешения") {
            PermissionRow(
                title = "Микрофон",
                granted = micGranted,
                action = "Разрешить",
                onAction = {
                    val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33) {
                        permissions += Manifest.permission.POST_NOTIFICATIONS
                    }
                    permissionLauncher.launch(permissions.toTypedArray())
                }
            )
            PermissionRow(
                title = "Уведомления",
                granted = notificationsGranted,
                action = "Разрешить",
                onAction = {
                    if (Build.VERSION.SDK_INT >= 33) {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
                        )
                    } else {
                        ReminderPermissions.openAppSettings(context)
                    }
                }
            )
            PermissionRow(
                title = "Точные напоминания",
                granted = exactAlarms,
                action = "Настроить",
                onAction = { ReminderPermissions.requestExactAlarms(context) }
            )
            PermissionRow(
                title = "Работа в фоне",
                granted = batteryUnrestricted,
                action = "Разрешить",
                onAction = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                }
            )
            Text(
                "На Xiaomi/HyperOS дополнительно включи «Автозапуск» и «Без ограничений» " +
                    "в настройках приложения — иначе система может останавливать сервис.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        }

        Button(
            onClick = {
                if (apiKey.isBlank()) {
                    error = "Введи API key, иначе ИИ не сможет отвечать"
                    return@Button
                }
                val cleanUrl = baseUrl.trim().ifBlank { JarvisSettings.DEFAULT_BASE_URL }
                val cleanModel = modelName.trim()
                    .ifBlank { models.firstOrNull()?.id ?: JarvisSettings.DEFAULT_MODEL }
                val finalModels = buildList {
                    addAll(models)
                    if (none { it.id == cleanModel }) {
                        add(AiModel(cleanModel, cleanModel))
                    }
                }
                val provider = AiProvider(
                    id = "onboarding",
                    name = providerName.ifBlank { AiProvider.hostName(cleanUrl) },
                    protocol = protocol,
                    baseUrl = cleanUrl,
                    apiKey = apiKey.trim(),
                    models = finalModels
                )
                onSave(
                    settings.copy(
                        apiKey = apiKey.trim(),
                        baseUrl = cleanUrl,
                        model = cleanModel,
                        providers = listOf(provider),
                        activeProviderId = provider.id,
                        activeModel = cleanModel,
                        modelId = if (modelId in installedModelIds) modelId
                        else SpeechModels.DEFAULT_ID,
                        onboardingDone = true
                    )
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Начать") }

        TextButton(
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Настроить позже") }

        Text(
            "Если модель не скачана, текстовый чат будет работать, а голосовое управление — нет.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OnboardingCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant
        ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    action: String,
    onAction: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (granted) "✓" else "—",
            color = if (granted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(title, modifier = Modifier.weight(1f).padding(start = 10.dp))
        if (!granted) TextButton(onClick = onAction) { Text(action) }
        else Text("Есть", style = MaterialTheme.typography.bodySmall)
    }
}
