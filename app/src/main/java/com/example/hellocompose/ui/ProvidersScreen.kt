package com.example.hellocompose.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.data.AiModel
import com.example.hellocompose.data.AiProtocol
import com.example.hellocompose.data.AiProvider
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.ProviderPresets
import com.example.hellocompose.ui.components.OcBadge
import com.example.hellocompose.ui.components.OcCard
import com.example.hellocompose.ui.components.OcChip
import com.example.hellocompose.ui.components.OcDivider
import com.example.hellocompose.ui.components.OcListRow
import com.example.hellocompose.ui.components.OcTopBar
import com.example.hellocompose.ui.theme.OcSpacing
import com.example.hellocompose.ui.theme.OcTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Управление провайдерами и их моделями. Каждый провайдер хранит свой ключ,
 * адрес API и список моделей; активная пара «провайдер + модель» используется
 * чатом, голосом и расписаниями по умолчанию.
 */
@Composable
fun ProvidersScreen(
    settings: JarvisSettings,
    onSettingsChange: (JarvisSettings) -> Unit,
    onBack: () -> Unit
) {
    var editing by remember { mutableStateOf<AiProvider?>(null) }
    var adding by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<AiProvider?>(null) }
    BackHandler {
        if (editing != null || adding) {
            editing = null
            adding = false
        } else {
            onBack()
        }
    }

    if (editing != null || adding) {
        val initial = editing ?: ProviderPresets.deepSeek.copy(id = UUID.randomUUID().toString(), name = "", apiKey = "")
        ProviderEditor(
            initial = initial,
            isNew = adding,
            settings = settings,
            onSave = { updated, makeActive ->
                val updatedSettings = settings.saveProvider(updated, makeActive)
                onSettingsChange(updatedSettings)
                editing = null
                adding = false
            },
            onDelete = if (adding || settings.allProviders.size <= 1) null else ({ pendingDelete = it }),
            onBack = { editing = null; adding = false }
        )
        pendingDelete?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Удалить провайдера?") },
                text = { Text("«${target.name}» и его модели исчезнут из настроек. Ключ не сохранится.") },
                confirmButton = {
                    TextButton(onClick = {
                        val left = settings.allProviders.filterNot { it.id == target.id }
                        if (left.isNotEmpty()) {
                            val keepActive = left.firstOrNull { it.id == settings.resolvedProviderId }
                                ?: left.first()
                            val model = keepActive.models.firstOrNull { it.id == settings.activeModel }?.id
                                ?: keepActive.models.firstOrNull()?.id.orEmpty()
                            onSettingsChange(
                                settings.copy(
                                    providers = left,
                                    activeProviderId = keepActive.id,
                                    activeModel = model
                                )
                            )
                        }
                        pendingDelete = null
                        editing = null
                    }) { Text("Удалить", color = OcTheme.colors.danger) }
                },
                dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена") } }
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OcTopBar(
            title = "Провайдеры",
            subtitle = "Ключи, адреса API и модели",
            onBack = onBack,
            actions = {
                IconButton(onClick = { adding = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить провайдера", tint = OcTheme.colors.iconBase)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(OcSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
        ) {
            item {
                Text(
                    text = "Активный провайдер и модель используются по умолчанию. " +
                        "В ветке диалога и в расписании можно выбрать другую модель.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OcTheme.colors.textMuted,
                    modifier = Modifier.padding(bottom = OcSpacing.xs)
                )
            }
            items(settings.allProviders, key = { it.id }) { provider ->
                ProviderCard(
                    provider = provider,
                    active = provider.id == settings.resolvedProviderId,
                    activeModel = if (provider.id == settings.resolvedProviderId) settings.resolvedModelId else "",
                    onEdit = { editing = provider },
                    onActivate = {
                        val model = provider.models.firstOrNull()?.id.orEmpty()
                        onSettingsChange(
                            settings.copy(
                                providers = settings.allProviders,
                                activeProviderId = provider.id,
                                activeModel = model
                            )
                        )
                    }
                )
            }
            item {
                OutlinedButton(
                    onClick = { adding = true },
                    modifier = Modifier.fillMaxWidth().padding(top = OcSpacing.xs)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(OcSpacing.sm))
                    Text("Добавить провайдера")
                }
            }
        }
    }
}

@Composable
private fun ProviderCard(
    provider: AiProvider,
    active: Boolean,
    activeModel: String,
    onEdit: () -> Unit,
    onActivate: () -> Unit
) {
    val colors = OcTheme.colors
    OcCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onEdit,
        borderColor = if (active) colors.bgAccent else null
    ) {
        Column(modifier = Modifier.padding(OcSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = provider.name.ifBlank { "Без названия" },
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textBase
                        )
                        if (active) {
                            Spacer(Modifier.width(OcSpacing.sm))
                            OcBadge("активный", colors.success)
                        }
                    }
                    Text(
                        text = provider.baseUrl,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.textFaint,
                        maxLines = 1
                    )
                    Text(
                        text = "${AiProtocol.title(provider.protocol)} · ${modelCount(provider.models.size)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                if (!active) {
                    TextButton(onClick = onActivate) { Text("Выбрать") }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Изменить", tint = colors.iconMuted)
                }
            }
            if (provider.models.isNotEmpty()) {
                Spacer(Modifier.height(OcSpacing.sm))
                OcDivider()
                provider.models.take(4).forEach { model ->
                    val selected = active && model.id == activeModel
                    OcListRow(
                        title = model.title,
                        subtitle = model.id,
                        value = if (selected) "✓" else null,
                        onClick = onEdit
                    )
                }
                if (provider.models.size > 4) {
                    Text(
                        text = "и ещё ${provider.models.size - 4}…",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textFaint,
                        modifier = Modifier.padding(start = OcSpacing.lg, top = OcSpacing.xs)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderEditor(
    initial: AiProvider,
    isNew: Boolean,
    settings: JarvisSettings,
    onSave: (AiProvider, Boolean) -> Unit,
    onDelete: ((AiProvider) -> Unit)?,
    onBack: () -> Unit
) {
    val colors = OcTheme.colors
    var name by remember { mutableStateOf(initial.name) }
    var protocol by remember { mutableStateOf(initial.protocol) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    val models = remember { mutableStateListOf<AiModel>().apply { addAll(initial.models) } }
    var makeActive by remember { mutableStateOf(initial.id == settings.resolvedProviderId || isNew) }
    var editingModel by remember { mutableStateOf<AiModel?>(null) }
    var addingModel by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun provider(): AiProvider = AiProvider(
        id = initial.id,
        name = name.trim().ifBlank { AiProvider.hostName(baseUrl) },
        protocol = protocol,
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        models = models.toList()
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OcTopBar(
            title = if (isNew) "Новый провайдер" else name.ifBlank { "Провайдер" },
            subtitle = AiProtocol.title(protocol),
            onBack = onBack,
            actions = {
                TextButton(
                    onClick = { onSave(provider(), makeActive) },
                    enabled = baseUrl.isNotBlank()
                ) { Text("Сохранить") }
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(OcSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(OcSpacing.md)
        ) {
            if (isNew) {
                Text("Быстрый выбор", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)
                ) {
                    ProviderPresets.all.take(3).forEach { preset ->
                        OcChip(
                            text = preset.name,
                            onClick = {
                                name = preset.name
                                protocol = preset.protocol
                                baseUrl = preset.baseUrl
                                models.clear()
                                models.addAll(preset.models)
                            }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)) {
                    ProviderPresets.all.drop(3).forEach { preset ->
                        OcChip(
                            text = preset.name,
                            onClick = {
                                name = preset.name
                                protocol = preset.protocol
                                baseUrl = preset.baseUrl
                                models.clear()
                                models.addAll(preset.models)
                            }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)) {
                OcChip(
                    text = "OpenAI-совместимый",
                    selected = protocol == AiProtocol.OPENAI,
                    onClick = { protocol = AiProtocol.OPENAI }
                )
                OcChip(
                    text = "Anthropic",
                    selected = protocol == AiProtocol.ANTHROPIC,
                    onClick = { protocol = AiProtocol.ANTHROPIC }
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Название") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (protocol == AiProtocol.ANTHROPIC) {
                    "Ключ уходит в заголовке x-api-key. Адрес обычно https://api.anthropic.com."
                } else {
                    "Ключ уходит в Authorization: Bearer. Адрес обычно заканчивается на /v1."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textFaint
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)
            ) {
                OutlinedButton(
                    onClick = {
                        busy = true
                        message = ""
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) { AiClient().listModels(provider()) }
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
                                models.clear()
                                models.addAll(merged)
                                message = "Загружено моделей: ${merged.size}"
                            }.onFailure {
                                message = "Не удалось: ${it.message}"
                            }
                            busy = false
                        }
                    },
                    enabled = !busy && baseUrl.isNotBlank() && apiKey.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(OcSpacing.sm))
                    Text("Загрузить модели")
                }
                OutlinedButton(
                    onClick = { addingModel = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(OcSpacing.sm))
                    Text("Добавить")
                }
            }
            if (message.isNotBlank()) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            }

            Text(
                text = "Модели (${models.size})",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted
            )
            if (models.isEmpty()) {
                Text(
                    text = "Список пуст. Загрузи модели кнопкой выше или добавь вручную.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textFaint
                )
            }
            models.forEach { model ->
                OcCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(start = OcSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(vertical = OcSpacing.sm)) {
                            Text(model.title, style = MaterialTheme.typography.bodyMedium, color = colors.textBase)
                            Text(
                                text = "${model.id} · $${model.inputPrice.ifBlank { "—" }} / " +
                                    "$${model.outputPrice.ifBlank { "—" }} за 1M",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textFaint
                            )
                        }
                        IconButton(onClick = { editingModel = model }) {
                            Icon(Icons.Default.Edit, contentDescription = "Изменить", tint = colors.iconMuted)
                        }
                        IconButton(onClick = { models.remove(model) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = colors.danger)
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                CheckboxLike(checked = makeActive, onClick = { makeActive = !makeActive })
                Spacer(Modifier.width(OcSpacing.sm))
                Column {
                    Text("Сделать активным", style = MaterialTheme.typography.bodyMedium, color = colors.textBase)
                    Text(
                        "Модель по умолчанию: ${models.firstOrNull()?.title ?: "не выбрана"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            }

            if (onDelete != null && !isNew) {
                OutlinedButton(
                    onClick = { onDelete(initial) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Удалить провайдера", color = colors.danger) }
            }
            Spacer(Modifier.height(OcSpacing.xl))
        }
    }

    if (addingModel) {
        ModelDialog(
            model = null,
            onDismiss = { addingModel = false },
            onSave = { model ->
                if (models.none { it.id == model.id }) models.add(model)
                addingModel = false
            }
        )
    }
    editingModel?.let { model ->
        ModelDialog(
            model = model,
            onDismiss = { editingModel = null },
            onSave = { updated ->
                val index = models.indexOfFirst { it.id == model.id }
                if (index >= 0) models[index] = updated
                editingModel = null
            }
        )
    }
}

@Composable
private fun ModelDialog(
    model: AiModel?,
    onDismiss: () -> Unit,
    onSave: (AiModel) -> Unit
) {
    var id by remember { mutableStateOf(model?.id ?: "") }
    var name by remember { mutableStateOf(model?.name ?: "") }
    var input by remember { mutableStateOf(model?.inputPrice ?: "") }
    var output by remember { mutableStateOf(model?.outputPrice ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (model == null) "Новая модель" else "Модель") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)) {
                OutlinedTextField(
                    value = id,
                    onValueChange = { id = it },
                    label = { Text("ID модели") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Подпись (необязательно)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    label = { Text("Вход, $ за 1M") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = output,
                    onValueChange = { output = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    label = { Text("Выход, $ за 1M") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanId = id.trim()
                    if (cleanId.isNotBlank()) {
                        onSave(
                            AiModel(
                                id = cleanId,
                                name = name.trim(),
                                inputPrice = input.replace(',', '.').trim(),
                                outputPrice = output.replace(',', '.').trim()
                            )
                        )
                    }
                },
                enabled = id.isNotBlank()
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun CheckboxLike(checked: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = { onClick() })
}

private fun modelCount(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "$count модель"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "$count модели"
    else -> "$count моделей"
}

/** Сохраняет провайдера и при необходимости делает его активным. */private fun JarvisSettings.saveProvider(updated: AiProvider, makeActive: Boolean): JarvisSettings {
    val list = allProviders.map { if (it.id == updated.id) updated else it }
        .let { if (it.any { p -> p.id == updated.id }) it else it + updated }
    val activeId = if (makeActive) updated.id else resolvedProviderId
    val active = list.firstOrNull { it.id == activeId } ?: list.first()
    val wasActive = updated.id == resolvedProviderId
    val model = if (makeActive && !wasActive) {
        updated.models.firstOrNull()?.id.orEmpty()
    } else {
        active.models.firstOrNull { it.id == activeModel }?.id
            ?: active.models.firstOrNull()?.id.orEmpty()
    }
    return copy(
        providers = list,
        activeProviderId = active.id,
        activeModel = model,
        baseUrl = active.baseUrl,
        apiKey = active.apiKey,
        model = model
    )
}
