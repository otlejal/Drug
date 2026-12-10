package com.example.hellocompose.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.runs.RunRecord
import com.example.hellocompose.runs.RunRepository
import com.example.hellocompose.runs.RunStats
import com.example.hellocompose.runs.RunStep
import kotlinx.coroutines.launch
import com.example.hellocompose.ui.components.OcChip
import com.example.hellocompose.ui.components.OcScreenHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Журнал запусков агента: цель, статус, шаги, ошибки, токены и оценка стоимости.
 * Данные берутся из [RunRepository] — последние 100 запусков.
 */
@Composable
fun RunsScreen(
    settings: JarvisSettings,
    onBack: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSchedules: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val runs by RunRepository.runs.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("all") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val inputPrice = settings.inputPricePerMillion.priceOr(0.30)
    val outputPrice = settings.outputPricePerMillion.priceOr(1.20)

    fun navigate(target: String) {
        scope.launch { drawerState.close() }
        when (target) {
            "chat" -> onOpenChat()
            "notes" -> onOpenNotes()
            "settings" -> onOpenSettings()
            "schedules" -> onOpenSchedules()
        }
    }

    JarvisNavDrawer(drawerState = drawerState, onNavigate = ::navigate) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            OcScreenHeader(
                title = "Запуски",
                subtitle = "Журнал агента: шаги, токены и стоимость",
                onMenu = { scope.launch { drawerState.open() } }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    StatsCard(runs = runs, inputPrice = inputPrice, outputPrice = outputPrice)
                }
                item {
                    ErrorsCard(runs = runs)
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterButton("all", "Все", filter) { filter = it }
                        FilterButton("done", "Успешные", filter) { filter = it }
                        FilterButton("problems", "Проблемы", filter) { filter = it }
                    }
                }

                val visible = when (filter) {
                    "done" -> runs.filter {
                        it.status == "DONE" || it.status == "BUDGET"
                    }
                    "problems" -> runs.filter {
                        it.status == "FAILED" || it.status == "CANCELLED"
                    }
                    else -> runs
                }

                if (visible.isEmpty()) {
                    item {
                        Text(
                            if (runs.isEmpty()) {
                                "Пока нет запусков. Спросите агента о чём-нибудь — " +
                                    "здесь появятся шаги, токены и ошибки."
                            } else {
                                "В этой категории пусто."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(visible, key = { it.id }) { run ->
                        RunCard(
                            run = run,
                            inputPrice = inputPrice,
                            outputPrice = outputPrice,
                            expanded = expandedId == run.id,
                            onToggle = {
                                expandedId = if (expandedId == run.id) null else run.id
                            }
                        )
                    }
                }

                item {
                    if (runs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { confirmClear = true },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        ) { Text("Очистить журнал") }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Очистить журнал?") },
            text = { Text("Будут удалены все записи о запусках. История чатов не пострадает.") },
            confirmButton = {
                Button(onClick = {
                    RunRepository.clear()
                    confirmClear = false
                    expandedId = null
                }) { Text("Очистить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun ErrorsCard(runs: List<RunRecord>) {
    val stats = remember(runs) { RunStats.compute(runs) }
    Card(
        modifier = Modifier.fillMaxWidth().testTag("error_dashboard"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Дашборд ошибок", style = MaterialTheme.typography.titleMedium)
            if (stats.total == 0) {
                Text(
                    "Пока нет запусков — статистика появится после первого ответа.",
                    style = MaterialTheme.typography.bodySmall
                )
                return@Column
            }
            Text(
                "Успешно: ${(stats.successRate * 100).toInt()}% · ошибки: ${stats.failed} · " +
                    "по лимиту: ${stats.budget} · остановлено: ${stats.cancelled}" +
                    if (stats.interrupted > 0) " · прервано: ${stats.interrupted}" else "",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Упавших шагов: ${stats.failedSteps}",
                style = MaterialTheme.typography.bodySmall
            )
            if (stats.toolFailures.isNotEmpty()) {
                Text(
                    "Чаще ломаются",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                stats.toolFailures.forEach { failure ->
                    Text(
                        "• ${failure.tool} ×${failure.count}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (stats.errors.isNotEmpty()) {
                Text(
                    "Частые ошибки",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                stats.errors.forEach { error ->
                    Text(
                        "• ${error.message} ×${error.count}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (stats.failed == 0 && stats.cancelled == 0 && stats.toolFailures.isEmpty()) {
                Text(
                    "Ошибок не было — все запуски завершились штатно.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatsCard(runs: List<RunRecord>, inputPrice: Double, outputPrice: Double) {
    val done = runs.count { it.status == "DONE" }
    val budget = runs.count { it.status == "BUDGET" }
    val failed = runs.count { it.status == "FAILED" }
    val cancelled = runs.count { it.status == "CANCELLED" }
    val tokens = runs.sumOf { it.totalTokens }
    val cost = runs.sumOf { it.costUsd(inputPrice, outputPrice) }
    val usageKnown = runs.any { it.usageReported }

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Всего запусков: ${runs.size}", style = MaterialTheme.typography.titleMedium)
            if (runs.isNotEmpty()) {
                Text(
                    "Успешно: $done · по лимиту: $budget · ошибок: $failed · остановлено: $cancelled",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    if (usageKnown) {
                        "Токены: ${formatTokens(tokens)} · оценка ${formatCost(cost)}"
                    } else {
                        "Токены: провайдер не вернул usage"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                "Журнал хранит последние 100 запусков и не синхронизируется наружу.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun FilterButton(
    value: String,
    label: String,
    selected: String,
    onSelect: (String) -> Unit
) {
    OcChip(
        text = label,
        selected = selected == value,
        onClick = { onSelect(value) }
    )
}

@Composable
private fun RunCard(
    run: RunRecord,
    inputPrice: Double,
    outputPrice: Double,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(12.dp)
                .testTag("run_${run.id}"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(run.status)
                Text(
                    run.goal.ifBlank { "Без цели" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Text(
                    if (expanded) "Скрыть" else "Шаги",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text(
                "${formatTime(run.startedAt)} · ${formatDuration(run.durationMs)} · " +
                    "${run.steps.size} шагов · ${run.toolCalls} инстр. · " +
                    when (run.source) {
                        "voice" -> "голос"
                        "schedule" -> "расписание"
                        else -> "чат"
                    },
                style = MaterialTheme.typography.bodySmall
            )

            Text(
                buildString {
                    if (run.usageReported) {
                        append("Токены: ${formatTokens(run.totalTokens)}")
                        append(" (вход ${formatTokens(run.promptTokens)} / выход ")
                        append("${formatTokens(run.completionTokens)})")
                        append(" · ≈ ${formatCost(run.costUsd(inputPrice, outputPrice))}")
                    } else {
                        append("Токены: нет данных")
                    }
                    if (run.provider.isNotBlank()) append(" · ${run.provider}")
                    if (run.model.isNotBlank()) append(" · ${run.model}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (expanded) {
                Divider(Modifier.padding(vertical = 4.dp))

                if (run.answer.isNotBlank()) {
                    Text(
                        "Ответ",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(run.answer, style = MaterialTheme.typography.bodyMedium)
                }

                if (run.steps.isNotEmpty()) {
                    Text(
                        "Шаги",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    run.steps.forEach { step -> StepRow(step, uriHandler) }
                }

                if (run.error.isNotBlank()) {
                    Text(
                        "Ошибка: ${run.error}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun StepRow(step: RunStep, uriHandler: androidx.compose.ui.platform.UriHandler) {
    Row(verticalAlignment = Alignment.Top) {
        Text(stepIcon(step.kind), modifier = Modifier.padding(end = 6.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    step.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (step.ok) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (step.durationMs > 0) {
                    Text(
                        formatDuration(step.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (step.detail.isNotBlank()) {
                Text(
                    step.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            step.links.forEach { link ->
                val host = runCatching { Uri.parse(link).host }.getOrNull() ?: link
                Text(
                    "🔗 $host",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable {
                        runCatching { uriHandler.openUri(link) }
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(status: String) {
    val (label, color) = when (status) {
        "DONE" -> "Готово" to MaterialTheme.colorScheme.primary
        "BUDGET" -> "Лимит" to MaterialTheme.colorScheme.tertiary
        "CANCELLED" -> "Стоп" to MaterialTheme.colorScheme.onSurfaceVariant
        "INTERRUPTED" -> "Прервано" to MaterialTheme.colorScheme.tertiary
        "FAILED" -> "Ошибка" to MaterialTheme.colorScheme.error
        else -> status to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

private fun stepIcon(kind: String): String = when (kind) {
    "TOOL" -> "🔧"
    "PLAN" -> "💭"
    "SYSTEM" -> "⚙️"
    "GOAL" -> "🎯"
    "ANSWER" -> "💬"
    else -> "•"
}

private fun String.priceOr(fallback: Double): Double =
    replace(',', '.').trim().toDoubleOrNull()?.takeIf { it >= 0 } ?: fallback

private fun formatTime(ts: Long): String {
    if (ts <= 0) return "—"
    return SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(ts))
}

private fun formatDuration(ms: Long): String {
    val seconds = (ms / 1_000).coerceAtLeast(0)
    return if (seconds < 60) "$seconds с" else "${seconds / 60} мин ${seconds % 60} с"
}

private fun formatTokens(count: Int): String =
    "%,d".format(Locale.US, count).replace(',', ' ')

private fun formatCost(value: Double): String = when {
    value <= 0.0 -> "\$0"
    value < 0.01 -> String.format(Locale.US, "\$%.4f", value)
    else -> String.format(Locale.US, "\$%.2f", value)
}
