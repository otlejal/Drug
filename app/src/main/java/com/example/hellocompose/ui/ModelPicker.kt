package com.example.hellocompose.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.ui.components.OcDivider
import com.example.hellocompose.ui.theme.OcSpacing
import com.example.hellocompose.ui.theme.OcTheme

/**
 * Выбор модели для ветки или расписания: поиск, группировка по провайдерам,
 * отдельный пункт «как в настройках».
 */
@Composable
fun ModelPickerDialog(
    settings: JarvisSettings,
    selectedProviderId: String,
    selectedModel: String,
    onDismiss: () -> Unit,
    onPick: (providerId: String, modelId: String) -> Unit,
    onManageProviders: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    val colors = OcTheme.colors
    val providers = settings.allProviders.map { provider ->
        provider to provider.models.filter { model ->
            query.isBlank() ||
                provider.name.contains(query, ignoreCase = true) ||
                model.id.contains(query, ignoreCase = true) ||
                model.title.contains(query, ignoreCase = true)
        }
    }.filter { it.second.isNotEmpty() || (query.isBlank() && it.first.models.isEmpty()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = colors.bgBase,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = OcSpacing.md)) {
                Text(
                    text = "Модель",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textBase,
                    modifier = Modifier.padding(horizontal = OcSpacing.lg)
                )
                Text(
                    text = "Для этой ветки или расписания",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = OcSpacing.lg)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Найти модель или провайдера") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = OcSpacing.lg, vertical = OcSpacing.sm)
                )
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    item {
                        ModelRow(
                            title = "Как в настройках",
                            subtitle = "${settings.resolvedProvider.name} · ${settings.resolvedModel.title}",
                            selected = selectedProviderId.isBlank() && selectedModel.isBlank()
                        ) {
                            onPick("", "")
                        }
                    }
                    providers.forEach { (provider, models) ->
                        item(key = "p-${provider.id}") {
                            OcDivider()
                            Text(
                                text = provider.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textFaint,
                                modifier = Modifier.padding(
                                    start = OcSpacing.lg,
                                    end = OcSpacing.lg,
                                    top = OcSpacing.sm,
                                    bottom = OcSpacing.xs
                                )
                            )
                        }
                        if (models.isEmpty()) {
                            item(key = "empty-${provider.id}") {
                                Text(
                                    text = "Нет моделей. Добавь их в настройках провайдера.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textFaint,
                                    modifier = Modifier.padding(horizontal = OcSpacing.lg, vertical = OcSpacing.sm)
                                )
                            }
                        }
                        items(models, key = { "m-${provider.id}-${it.id}" }) { model ->
                            ModelRow(
                                title = model.title,
                                subtitle = model.id,
                                selected = provider.id == selectedProviderId && model.id == selectedModel
                            ) {
                                onPick(provider.id, model.id)
                            }
                        }
                    }
                }
                OcDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = OcSpacing.sm),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (onManageProviders != null) {
                        TextButton(onClick = onManageProviders) { Text("Провайдеры") }
                    }
                    TextButton(onClick = onDismiss) { Text("Закрыть") }
                }
            }
        }
    }
}

@Composable
private fun ModelRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = OcTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = OcSpacing.lg, vertical = OcSpacing.sm)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textBase
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.textFaint
            )
        }
        if (selected) {
            Text("✓", color = colors.textAccent, style = MaterialTheme.typography.titleMedium)
        }
    }
}
