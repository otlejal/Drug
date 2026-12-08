package com.example.hellocompose.ui

import android.Manifest
import com.example.hellocompose.ui.components.OcFilterChip
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.R
import com.example.hellocompose.reminders.Reminder
import com.example.hellocompose.reminders.ReminderKind
import com.example.hellocompose.reminders.ReminderNotifier
import com.example.hellocompose.reminders.ReminderPermissions
import com.example.hellocompose.reminders.ReminderRepository
import com.example.hellocompose.reminders.ReminderSchedule
import com.example.hellocompose.reminders.ReminderScheduler
import com.example.hellocompose.reminders.RepeatMode
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun RemindersPage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reminders by ReminderRepository.reminders.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var permissionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }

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

    val active = reminders
        .filter { it.enabled }
        .sortedWith(compareByDescending<Reminder> { it.pending }.thenBy { it.triggerAt })
    val completed = reminders
        .filterNot { it.enabled }
        .sortedByDescending { it.lastCompletedAt }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!notifications) {
            item(key = "perm_notifications") {
                PermissionCard(
                    title = "Уведомления выключены",
                    text = "Без разрешения напоминания не смогут появиться в шторке.",
                    action = "Разрешить",
                    onAction = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            ReminderPermissions.openAppSettings(context)
                        }
                    },
                    onSettings = { ReminderPermissions.openAppSettings(context) }
                )
            }
        }
        if (!exactAlarms) {
            item(key = "perm_exact") {
                PermissionCard(
                    title = "Точные напоминания выключены",
                    text = "Время может сдвигаться. На MIUI также включи автозапуск и «Без ограничений».",
                    action = "Настроить",
                    onAction = { ReminderPermissions.requestExactAlarms(context) },
                    onSettings = { ReminderPermissions.openAppSettings(context) }
                )
            }
        }

        if (active.isEmpty() && completed.isEmpty()) {
            item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Пока нет напоминаний", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Нажми «＋» и создай напоминание или таймер. " +
                            "Или скажи: «Друг, напомни в 18:00 позвонить маме».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(active, key = { it.id }) { reminder ->
            ReminderCard(
                reminder = reminder,
                now = now,
                onToggle = { enabled -> toggle(context, reminder, enabled) },
                onDelete = { remove(context, reminder) },
                onComplete = { complete(context, reminder) },
                onSnooze = { snooze(context, reminder) }
            )
        }

        if (completed.isNotEmpty()) {
            item(key = "completed_header") {
                Text(
                    "Выполненные",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                )
            }
            items(completed, key = { it.id }) { reminder ->
                ReminderCard(
                    reminder = reminder,
                    now = now,
                    onToggle = { enabled -> toggle(context, reminder, enabled) },
                    onDelete = { remove(context, reminder) }
                )
            }
        }
    }
}

private fun toggle(context: Context, reminder: Reminder, enabled: Boolean) {
    if (!enabled) {
        ReminderNotifier.cancel(context, reminder)
        ReminderScheduler.cancel(context, reminder)
        ReminderRepository.setEnabled(reminder.id, false)
        return
    }
    val now = System.currentTimeMillis()
    val next = if (reminder.recurring) ReminderSchedule.nextAfter(now, reminder) else null
    val target = when {
        next != null -> next
        reminder.triggerAt > now -> reminder.triggerAt
        else -> now + 60_000L
    }
    val updated = ReminderRepository.setEnabled(reminder.id, true, target) ?: return
    ReminderScheduler.schedule(context, updated)
}

private fun remove(context: Context, reminder: Reminder) {
    ReminderNotifier.cancel(context, reminder)
    ReminderScheduler.cancel(context, reminder)
    ReminderRepository.delete(reminder.id)
}

private fun complete(context: Context, reminder: Reminder) {
    ReminderNotifier.cancel(context, reminder)
    ReminderRepository.complete(reminder.id)?.let { ReminderScheduler.schedule(context, it) }
}

private fun snooze(context: Context, reminder: Reminder) {
    ReminderNotifier.cancel(context, reminder)
    ReminderRepository.snooze(reminder.id, 10)?.let { ReminderScheduler.schedule(context, it) }
}

@Composable
private fun PermissionCard(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit,
    onSettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAction) { Text(action) }
                TextButton(onClick = onSettings) { Text("Настройки") }
            }
        }
    }
}

@Composable
private fun ReminderCard(
    reminder: Reminder,
    now: Long,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onComplete: (() -> Unit)? = null,
    onSnooze: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 9.dp, bottom = 9.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    reminder.text,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    color = if (reminder.enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    ReminderSchedule.describe(reminder, now),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (reminder.pending && reminder.enabled) {
                    Text(
                        "Не выполнено — нажми «Готово» в уведомлении",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (onComplete != null && onSnooze != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = onComplete) { Text("Готово") }
                            TextButton(onClick = onSnooze) { Text("Отложить") }
                        }
                    }
                }
                if (reminder.isTimer && reminder.enabled && !reminder.pending && reminder.triggerAt > now) {
                    Text(
                        "Осталось ${ReminderSchedule.formatRemaining(reminder.triggerAt - now)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Switch(
                checked = reminder.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("reminder_toggle_${reminder.id}")
            )
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "Удалить напоминание",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ReminderDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ReminderKind.REMINDER) }
    var useCustomTime by remember { mutableStateOf(false) }
    var customAt by remember { mutableStateOf(System.currentTimeMillis() + 10 * 60_000L) }
    var quickMinutes by remember { mutableIntStateOf(10) }
    var timerMinutes by remember { mutableIntStateOf(5) }
    var repeat by remember { mutableStateOf(RepeatMode.NONE) }
    var weekdays by remember { mutableStateOf(setOf<Int>()) }
    var intervalMinutes by remember { mutableIntStateOf(60) }
    var sound by remember { mutableStateOf(true) }
    var voice by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val openedAt = remember { System.currentTimeMillis() }

    val formatter = remember { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()) }
    val selectedAt = if (useCustomTime) customAt else openedAt + quickMinutes * 60_000L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (kind == ReminderKind.TIMER) "Новый таймер" else "Новое напоминание")
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (kind == ReminderKind.TIMER) "Что напомнить?" else "О чём напомнить?") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("reminder_text")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OcFilterChip(
                        selected = kind == ReminderKind.REMINDER,
                        onClick = { kind = ReminderKind.REMINDER },
                        label = { Text("Напоминание") }
                    )
                    OcFilterChip(
                        selected = kind == ReminderKind.TIMER,
                        onClick = { kind = ReminderKind.TIMER },
                        label = { Text("Таймер") }
                    )
                }

                if (kind == ReminderKind.TIMER) {
                    Text("Длительность", fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1, 5, 10, 15, 30, 60).forEach { minutes ->
                            OcFilterChip(
                                selected = timerMinutes == minutes,
                                onClick = { timerMinutes = minutes },
                                label = { Text("$minutes мин") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = timerMinutes.toString(),
                        onValueChange = { timerMinutes = it.toIntOrNull()?.coerceIn(1, 24 * 60) ?: timerMinutes },
                        label = { Text("Свои минуты") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text("Когда", fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1, 5, 10, 30, 60).forEach { minutes ->
                            OcFilterChip(
                                selected = !useCustomTime && quickMinutes == minutes,
                                onClick = {
                                    useCustomTime = false
                                    quickMinutes = minutes
                                },
                                label = {
                                    Text(if (minutes >= 60) "${minutes / 60} ч" else "$minutes мин")
                                }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            pickDateTime(context, selectedAt) {
                                customAt = it
                                useCustomTime = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (useCustomTime) "Время: ${formatter.format(Date(customAt))}"
                            else "Через $quickMinutes мин · ${formatter.format(Date(selectedAt))}"
                        )
                    }

                    Text("Повтор", fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            RepeatMode.NONE to "Нет",
                            RepeatMode.DAILY to "Каждый день",
                            RepeatMode.WEEKDAYS to "Будни",
                            RepeatMode.WEEKLY to "Свои дни",
                            RepeatMode.INTERVAL to "Интервал"
                        ).forEach { (mode, label) ->
                            OcFilterChip(
                                selected = repeat == mode,
                                onClick = { repeat = mode },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (repeat == RepeatMode.WEEKLY) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val names = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
                            names.forEachIndexed { index, name ->
                                val day = index + 1
                                OcFilterChip(
                                    selected = weekdays.contains(day),
                                    onClick = {
                                        weekdays = if (weekdays.contains(day)) weekdays - day
                                        else weekdays + day
                                    },
                                    label = { Text(name) }
                                )
                            }
                        }
                    }
                    if (repeat == RepeatMode.INTERVAL) {
                        OutlinedTextField(
                            value = intervalMinutes.toString(),
                            onValueChange = {
                                intervalMinutes = it.toIntOrNull()?.coerceIn(1, 24 * 60) ?: intervalMinutes
                            },
                            label = { Text("Каждые, минут") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Со звуком", modifier = Modifier.weight(1f))
                    Switch(checked = sound, onCheckedChange = { sound = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Проговаривать голосом", modifier = Modifier.weight(1f))
                    Switch(checked = voice, onCheckedChange = { voice = it })
                }
                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val value = text.trim()
                if (value.isBlank()) {
                    error = "Введи текст"
                    return@TextButton
                }
                val now = System.currentTimeMillis()
                val reminder = if (kind == ReminderKind.TIMER) {
                    Reminder(
                        id = UUID.randomUUID().toString(),
                        text = value,
                        kind = ReminderKind.TIMER,
                        triggerAt = now + timerMinutes * 60_000L,
                        sound = sound,
                        voice = voice
                    )
                } else {
                    val base = if (useCustomTime) customAt else now + quickMinutes * 60_000L
                    val minuteOfDay = minuteOfDay(base)
                    val trigger = if (repeat == RepeatMode.NONE) {
                        base
                    } else {
                        ReminderSchedule.firstTrigger(
                            now = now,
                            repeat = repeat,
                            minuteOfDay = minuteOfDay,
                            repeatDays = weekdays,
                            intervalMinutes = intervalMinutes
                        )
                    }
                    if (repeat == RepeatMode.NONE && trigger <= now) {
                        error = "Это время уже прошло"
                        return@TextButton
                    }
                    Reminder(
                        id = UUID.randomUUID().toString(),
                        text = value,
                        kind = ReminderKind.REMINDER,
                        triggerAt = trigger,
                        repeat = repeat,
                        repeatDays = if (repeat == RepeatMode.WEEKLY) weekdays else emptySet(),
                        minuteOfDay = if (repeat == RepeatMode.NONE) -1 else minuteOfDay,
                        intervalMinutes = if (repeat == RepeatMode.INTERVAL) intervalMinutes else 0,
                        sound = sound,
                        voice = voice
                    )
                }
                val saved = ReminderRepository.add(reminder)
                ReminderScheduler.schedule(context, saved)
                if (!ReminderPermissions.notificationsGranted(context)) {
                    Toast.makeText(context, "Разреши уведомления, иначе напоминание не покажется", Toast.LENGTH_LONG).show()
                }
                onSaved()
                onDismiss()
            }) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private fun minuteOfDay(at: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = at }
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

private fun pickDateTime(context: Context, initial: Long, onPicked: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = initial }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    val picked = Calendar.getInstance().apply {
                        set(Calendar.YEAR, year)
                        set(Calendar.MONTH, month)
                        set(Calendar.DAY_OF_MONTH, day)
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onPicked(picked.timeInMillis)
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                true
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}
