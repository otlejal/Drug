package com.example.hellocompose.ui

import android.Manifest
import com.example.hellocompose.ui.components.OcFilterChip
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.ui.components.OcScreenHeader
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.schedule.AgentSchedule
import com.example.hellocompose.schedule.AgentScheduleRepository
import com.example.hellocompose.schedule.ScheduleNotifier
import com.example.hellocompose.schedule.ScheduleRepeat
import com.example.hellocompose.schedule.ScheduleScheduler
import com.example.hellocompose.schedule.ScheduleTime
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Расписания агента: «каждый день в 9:00 собери сводку задач».
 * Точное время ставит AlarmManager, запуск выполняет WorkManager.
 */
@Composable
fun SchedulesScreen(
    settings: JarvisSettings,
    onBack: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSettings: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val schedules by AgentScheduleRepository.schedules.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var editorTarget by remember { mutableStateOf<AgentSchedule?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<AgentSchedule?>(null) }
    var permissionTick by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifications = remember(permissionTick) {
        ReminderPermissions.notificationsGranted(context)
    }
    val exactAlarms = remember(permissionTick) {
        ReminderPermissions.exactAlarmsGranted(context)
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }

    fun navigate(target: String) {
        scope.launch { drawerState.close() }
        when (target) {
            "chat" -> onOpenChat()
            "notes" -> onOpenNotes()
            "settings" -> onOpenSettings()
            "schedules" -> Unit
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
                title = "Расписание",
                subtitle = "Задачи агента по времени",
                onMenu = { scope.launch { drawerState.open() } },
                actions = {
                    TextButton(
                        onClick = {
                            editorTarget = null
                            editorOpen = true
                        },
                        modifier = Modifier.testTag("add_schedule")
                    ) { Text("＋", fontSize = 22.sp) }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!notifications) {
                    item(key = "notifications") {
                        PermissionHint(
                            title = "Уведомления выключены",
                            text = "Задачи будут выполняться, но результат не появится в шторке.",
                            action = "Разрешить",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    notificationLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                } else {
                                    ReminderPermissions.openAppSettings(context)
                                }
                            }
                        )
                    }
                }
                if (!exactAlarms) {
                    item(key = "exact") {
                        PermissionHint(
                            title = "Точное время выключено",
                            text = "Запуск может сдвинуться. На MIUI включи автозапуск " +
                                "и «Без ограничений».",
                            action = "Настроить",
                            onAction = { ReminderPermissions.requestExactAlarms(context) }
                        )
                    }
                }

                if (schedules.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Пока нет расписаний", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Например: каждый день в 9:00 собрать незавершённые задачи. " +
                                    "Агент выполнит задачу в фоне и пришлёт результат.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    editorTarget = null
                                    editorOpen = true
                                },
                                modifier = Modifier.padding(top = 8.dp)
                            ) { Text("＋ Создать расписание") }
                        }
                    }
                }

                items(schedules, key = { it.id }) { schedule ->
                    ScheduleCard(
                        schedule = schedule,
                        onEdit = {
                            editorTarget = schedule
                            editorOpen = true
                        },
                        onToggle = { enabled ->
                            val updated = AgentScheduleRepository.setEnabled(schedule.id, enabled)
                            if (updated != null) {
                                if (enabled) {
                                    ScheduleScheduler.scheduleNext(context, updated)
                                    if (!notifications) {
                                        Toast.makeText(
                                            context,
                                            "Разреши уведомления, чтобы видеть результат",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                } else {
                                    ScheduleScheduler.cancel(context, schedule.id)
                                }
                            }
                        },
                        onRunNow = {
                            ScheduleScheduler.runNow(context, schedule.id)
                            Toast.makeText(
                                context,
                                "Запускаю «${schedule.title}». Результат придёт уведомлением.",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        onDelete = { deleteTarget = schedule }
                    )
                }

                item {
                    if (schedules.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                editorTarget = null
                                editorOpen = true
                            },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        ) { Text("＋ Новое расписание") }
                    }
                }
            }
        }
    }

    if (editorOpen) {
        ScheduleEditor(
            initial = editorTarget,
            settings = settings,
            onDismiss = { editorOpen = false },
            onSave = { item ->
                val saved = if (editorTarget == null) {
                    AgentScheduleRepository.add(item)
                } else {
                    AgentScheduleRepository.update(item)
                    item
                }
                ScheduleScheduler.scheduleNext(context, saved)
                editorOpen = false
                if (!notifications) {
                    Toast.makeText(
                        context,
                        "Расписание сохранено, но уведомления выключены",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    deleteTarget?.let { schedule ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить расписание?") },
            text = { Text("«${schedule.title}» больше не будет запускаться. История в ветке сохранится.") },
            confirmButton = {
                Button(onClick = {
                    ScheduleScheduler.cancel(context, schedule.id)
                    ScheduleNotifier.cancel(context, schedule.id)
                    AgentScheduleRepository.delete(schedule.id)
                    deleteTarget = null
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun PermissionHint(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun ScheduleCard(
    schedule: AgentSchedule,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit
) {
    val next = remember(schedule) {
        if (schedule.enabled) ScheduleTime.nextAt(System.currentTimeMillis(), schedule) else 0L
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        schedule.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        schedule.describeTime(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Switch(
                    checked = schedule.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("schedule_${schedule.id}")
                )
            }

            Text(
                schedule.prompt,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                if (schedule.enabled) {
                    "Следующий запуск: ${ScheduleTime.describeNext(next)}"
                } else {
                    "Выключено"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (schedule.lastRunAt > 0) {
                Text(
                    "Последний: ${formatRunTime(schedule.lastRunAt)} · " +
                        statusLabel(schedule.lastStatus),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (schedule.lastStatus == "FAILED") {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (schedule.lastAnswer.isNotBlank()) {
                    Text(
                        schedule.lastAnswer,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(8.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEdit) { Text("Изменить") }
                TextButton(onClick = onRunNow) { Text("Запустить") }
                TextButton(onClick = onDelete) { Text("Удалить") }
            }
        }
    }
}

@Composable
private fun ScheduleEditor(
    initial: AgentSchedule?,
    settings: JarvisSettings,
    onDismiss: () -> Unit,
    onSave: (AgentSchedule) -> Unit
) {
    val context = LocalContext.current
    var title by remember(initial) {
        mutableStateOf(initial?.title ?: "Утренняя сводка")
    }
    var prompt by remember(initial) {
        mutableStateOf(
            initial?.prompt
                ?: "Собери незавершённые задачи и коротко скажи, что важно сегодня."
        )
    }
    var hour by remember(initial) { mutableIntStateOf(initial?.hour ?: 9) }
    var minute by remember(initial) { mutableIntStateOf(initial?.minute ?: 0) }
    var repeat by remember(initial) {
        mutableStateOf(initial?.repeat ?: ScheduleRepeat.DAILY)
    }
    var days by remember(initial) {
        mutableStateOf(initial?.days ?: emptySet<Int>())
    }
    var error by remember { mutableStateOf("") }
    var providerId by remember(initial) { mutableStateOf(initial?.providerId.orEmpty()) }
    var model by remember(initial) { mutableStateOf(initial?.model.orEmpty()) }
    var showModelPicker by remember { mutableStateOf(false) }

    fun pickTime() {
        TimePickerDialog(
            context,
            { _, h, m ->
                hour = h
                minute = m
            },
            hour,
            minute,
            true
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новое расписание" else "Изменить расписание") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Что сделать") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("schedule_prompt")
                )
                OutlinedButton(onClick = ::pickTime, modifier = Modifier.fillMaxWidth()) {
                    Text("Время: ${AgentSchedule.formatTime(hour * 60 + minute)}")
                }

                Text("Повтор", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OcFilterChip(
                        selected = repeat == ScheduleRepeat.DAILY,
                        onClick = { repeat = ScheduleRepeat.DAILY },
                        label = { Text("Ежедневно") }
                    )
                    OcFilterChip(
                        selected = repeat == ScheduleRepeat.WEEKDAYS,
                        onClick = { repeat = ScheduleRepeat.WEEKDAYS },
                        label = { Text("Будни") }
                    )
                    OcFilterChip(
                        selected = repeat == ScheduleRepeat.CUSTOM,
                        onClick = { repeat = ScheduleRepeat.CUSTOM },
                        label = { Text("Свои дни") }
                    )
                }

                if (repeat == ScheduleRepeat.CUSTOM) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
                            .forEachIndexed { index, label ->
                                val day = index + 1
                                OcFilterChip(
                                    selected = day in days,
                                    onClick = {
                                        days = if (day in days) days - day else days + day
                                    },
                                    label = { Text(label) }
                                )
                            }
                    }
                }

                val selectedProvider = settings.providerById(providerId)
                val selectedModel = selectedProvider?.model(model)
                OutlinedButton(
                    onClick = { showModelPicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Модель: " + if (providerId.isBlank() && model.isBlank()) {
                            "как в настройках"
                        } else {
                            "${selectedProvider?.name ?: "Провайдер"} · ${selectedModel?.title ?: model}"
                        }
                    )
                }

                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isBlank()) {
                    error = "Введи название"
                    return@TextButton
                }
                if (prompt.isBlank()) {
                    error = "Введи задачу для агента"
                    return@TextButton
                }
                if (repeat == ScheduleRepeat.CUSTOM && days.isEmpty()) {
                    error = "Выбери хотя бы один день"
                    return@TextButton
                }
                val item = (initial ?: AgentSchedule(
                    title = title,
                    prompt = prompt,
                    hour = hour,
                    minute = minute
                )).copy(
                    title = title.trim(),
                    prompt = prompt.trim(),
                    hour = hour,
                    minute = minute,
                    repeat = repeat,
                    days = if (repeat == ScheduleRepeat.CUSTOM) days else emptySet(),
                    providerId = providerId,
                    model = model
                )
                onSave(item)
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )

    if (showModelPicker) {
        ModelPickerDialog(
            settings = settings,
            selectedProviderId = providerId,
            selectedModel = model,
            onDismiss = { showModelPicker = false },
            onPick = { provider, chosen ->
                providerId = provider
                model = chosen
                showModelPicker = false
            }
        )
    }
}

private fun formatRunTime(ts: Long): String =
    SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(ts))

private fun statusLabel(status: String): String = when (status) {
    "DONE" -> "готово"
    "BUDGET" -> "лимит"
    "CANCELLED" -> "остановлено"
    "FAILED" -> "ошибка"
    else -> status.lowercase(Locale.getDefault())
}
