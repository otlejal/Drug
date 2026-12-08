package com.example.hellocompose.ui

import android.app.DatePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.R
import com.example.hellocompose.notes.NoteItem
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.notes.TaskItem
import com.example.hellocompose.ui.components.OcScreenHeader
import com.example.hellocompose.ui.theme.OcTheme
import com.example.hellocompose.widget.TasksWidget
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun NotesScreen(
    onBack: () -> Unit,
    openAddDialog: Boolean = false,
    onAddDialogOpened: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenSchedules: () -> Unit = {},
    openRemindersPage: Boolean = false,
    onRemindersPageOpened: () -> Unit = {}
) {
    val context = LocalContext.current
    val tasks by NotesRepository.tasks.collectAsStateWithLifecycle()
    val notes by NotesRepository.notes.collectAsStateWithLifecycle()

    LaunchedEffect(tasks) {
        runCatching { TasksWidget().updateAll(context) }
    }

    // 0 = задачи, 1 = заметки, 2 = напоминания.
    val pagerState = rememberPagerState(initialPage = 0) { 3 }
    var addDialog by remember { mutableStateOf(false) }
    var reminderDialog by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var dueAt by remember { mutableStateOf(0L) }
    var editTaskTarget by remember { mutableStateOf<TaskItem?>(null) }
    var editNoteTarget by remember { mutableStateOf<NoteItem?>(null) }
    var editText by remember { mutableStateOf("") }

    LaunchedEffect(openAddDialog) {
        if (openAddDialog) {
            pagerState.scrollToPage(0)
            input = ""
            dueAt = 0L
            addDialog = true
            onAddDialogOpened()
        }
    }

    LaunchedEffect(openRemindersPage) {
        if (openRemindersPage) {
            pagerState.scrollToPage(2)
            onRemindersPageOpened()
        }
    }

    val formatter = remember { SimpleDateFormat("d MMM HH:mm", Locale.getDefault()) }
    val page = pagerState.currentPage

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    fun navigate(target: String) {
        scope.launch { drawerState.close() }
        when (target) {
            "chat" -> onBack()
            "settings" -> onOpenSettings()
            "schedules" -> onOpenSchedules()
        }
    }

    JarvisNavDrawer(
        drawerState = drawerState,
        // Закрытый drawer на «Заметках» не должен перехватывать свайпы страниц,
        // но открытый — должен закрываться свайпом.
        gesturesEnabled = drawerState.isOpen,
        onNavigate = ::navigate
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(page, drawerState) {
                    // 0 = задачи. Свайп вправо открывает меню только там.
                    // На заметках свайп вправо остаётся листанием назад к задачам.
                    if (page != 0) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        var total = 0f
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = change.position.x - change.previousPosition.x
                            total += dx
                            if (abs(total) > viewConfiguration.touchSlop) {
                                if (total > 0) {
                                    change.consume()
                                    scope.launch { drawerState.open() }
                                    break
                                } else {
                                    // влево — пусть листает на заметки
                                    break
                                }
                            }
                            if (!change.pressed) break
                        }
                    }
                }
        ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            OcScreenHeader(
                title = when (page) {
                    0 -> "Задачи"
                    1 -> "Заметки"
                    else -> "Напоминания"
                },
                onMenu = { scope.launch { drawerState.open() } }
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .background(OcTheme.colors.layer01, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf("Задачи", "Заметки", "Напоминания").forEachIndexed { index, label ->
                    val selected = page == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (selected) OcTheme.colors.bgBase else Color.Transparent,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = if (selected) OcTheme.colors.textBase else OcTheme.colors.textMuted
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("notes_pager")
            ) { pageIndex ->
                when (pageIndex) {
                    0 -> TasksPage(tasks, formatter) { task ->
                        editText = task.text
                        editTaskTarget = task
                    }
                    1 -> NotesPage(notes, formatter) { note ->
                        editText = buildString {
                            append(note.title)
                            if (note.body.isNotBlank()) {
                                append('\n')
                                append(note.body)
                            }
                        }
                        editNoteTarget = note
                    }
                    else -> RemindersPage()
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (page == 2) {
                    reminderDialog = true
                } else {
                    input = ""
                    dueAt = 0L
                    addDialog = true
                }
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 24.dp)
                .testTag("notes_add")
        ) { Text("＋", fontSize = 24.sp) }
    }
    }

    if (reminderDialog) {
        ReminderDialog(onDismiss = { reminderDialog = false })
    }

    if (addDialog) {
        AlertDialog(
            onDismissRequest = { addDialog = false },
            title = { Text(if (page == 0) "Новая задача" else "Новая заметка") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text(if (page == 0) "Что сделать?" else "Текст заметки") },
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (page == 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    val cal = Calendar.getInstance().apply {
                                        if (dueAt > 0) timeInMillis = dueAt
                                    }
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, day ->
                                            val picked = Calendar.getInstance().apply {
                                                set(year, month, day, 23, 59, 59)
                                                set(Calendar.MILLISECOND, 999)
                                            }
                                            dueAt = picked.timeInMillis
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                }
                            ) {
                                Text(
                                    if (dueAt > 0) {
                                        "Срок: " + DateFormat.format("dd.MM.yyyy", dueAt)
                                    } else {
                                        "Срок: нет"
                                    }
                                )
                            }
                            if (dueAt > 0) {
                                TextButton(onClick = { dueAt = 0L }) { Text("Убрать") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = input.trim()
                    addDialog = false
                    if (value.isNotBlank()) {
                        if (page == 0) NotesRepository.addTask(value, dueAt)
                        else NotesRepository.addNote(value)
                    }
                    dueAt = 0L
                }) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    addDialog = false
                    dueAt = 0L
                }) { Text("Отмена") }
            }
        )
    }

    editTaskTarget?.let { task ->
        AlertDialog(
            onDismissRequest = { editTaskTarget = null },
            title = { Text("Изменить задачу") },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("edit_task_text")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = editText.trim()
                    if (value.isNotBlank()) NotesRepository.updateTask(task.id, value)
                    editTaskTarget = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { editTaskTarget = null }) { Text("Отмена") }
            }
        )
    }

    editNoteTarget?.let { note ->
        AlertDialog(
            onDismissRequest = { editNoteTarget = null },
            title = { Text("Изменить заметку") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        minLines = 4,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth().testTag("edit_note_text")
                    )
                    Text(
                        "Первая строка — заголовок, остальное — текст заметки.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = editText.trim()
                    if (value.isNotBlank()) NotesRepository.updateNote(note.id, value)
                    editNoteTarget = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { editNoteTarget = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun TasksPage(
    tasks: List<TaskItem>,
    formatter: SimpleDateFormat,
    onEditTask: (TaskItem) -> Unit
) {
    val active = tasks.filterNot { it.done }
    val completed = tasks.filter { it.done }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(active, key = { it.id }) { task ->
            TaskCard(
                task = task,
                formatter = formatter,
                onToggle = { NotesRepository.toggleTask(task.id) },
                onEdit = { onEditTask(task) },
                onDelete = { NotesRepository.deleteTask(task.id) }
            )
        }
        if (completed.isNotEmpty()) {
            item {
                Text(
                    "∧ Завершено ${completed.size}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
            }
            items(completed, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    formatter = formatter,
                    onToggle = { NotesRepository.toggleTask(task.id) },
                    onEdit = { onEditTask(task) },
                    onDelete = { NotesRepository.deleteTask(task.id) }
                )
            }
        }
    }
}

@Composable
private fun NotesPage(
    notes: List<NoteItem>,
    formatter: SimpleDateFormat,
    onEditNote: (NoteItem) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(notes, key = { it.id }) { note ->
            NoteCard(
                note = note,
                formatter = formatter,
                onEdit = { onEditNote(note) },
                onDelete = { NotesRepository.deleteNote(note.id) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskCard(
    task: TaskItem,
    formatter: SimpleDateFormat,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onToggle, onLongClick = onEdit)
                .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .background(
                        if (task.done) MaterialTheme.colorScheme.surfaceVariant
                        else Color.Transparent,
                        RoundedCornerShape(7.dp)
                    )
                    .border(
                        1.5.dp,
                        if (task.done) Color.Transparent
                        else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(7.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (task.done) "✓" else "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 16.sp
                )
            }
            Column(
                Modifier.weight(1f).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    task.text,
                    color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
                val overdue = !task.done && task.dueAt > 0 &&
                    task.dueAt < System.currentTimeMillis()
                Text(
                    buildString {
                        append(formatter.format(Date(task.createdAt)))
                        if (task.dueAt > 0) {
                            append(" · срок ")
                            append(DateFormat.format("dd.MM.yyyy HH:mm", task.dueAt))
                        }
                    },
                    color = if (overdue) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "Удалить задачу",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: NoteItem,
    formatter: SimpleDateFormat,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = {}, onLongClick = onEdit)
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                Modifier.weight(1f).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    note.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (note.body.isNotBlank()) {
                    Text(
                        note.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4
                    )
                }
                Text(
                    formatter.format(Date(note.createdAt)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "Удалить заметку",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
