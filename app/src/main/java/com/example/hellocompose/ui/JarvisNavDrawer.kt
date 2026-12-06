package com.example.hellocompose.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Divider
import androidx.compose.material3.DrawerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.chat.Branch
import com.example.hellocompose.chat.ChatRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Содержимое левого меню. Одно и то же в диалогах, заметках и настройках.
 */
@Composable
fun JarvisDrawerContent(
    branches: List<Branch>,
    selectedId: String?,
    search: String,
    onSearchChange: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSchedules: () -> Unit,
    onNewBranch: () -> Unit,
    onSelectBranch: (String) -> Unit,
    onDeleteBranch: (String) -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Друг",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onOpenSettings) { Text("Настройки") }
    }
    Divider()
    TextButton(
        onClick = onNewBranch,
        modifier = Modifier.fillMaxWidth().testTag("new_branch")
    ) { Text("＋ Новая ветка") }
    TextButton(
        onClick = onOpenNotes,
        modifier = Modifier.fillMaxWidth().testTag("open_notes")
    ) { Text("Заметки и задачи") }
    TextButton(
        onClick = onOpenSchedules,
        modifier = Modifier.fillMaxWidth().testTag("open_schedules")
    ) { Text("Расписание агента") }
    OutlinedTextField(
        value = search,
        onValueChange = onSearchChange,
        label = { Text("Поиск") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
    )
    Divider()

    val filtered = if (search.isBlank()) branches else branches.filter { item ->
        item.title.contains(search, ignoreCase = true) ||
            item.messages.any { it.text.contains(search, ignoreCase = true) }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(filtered, key = { it.id }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectBranch(item.id) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        fontWeight = if (item.id == selectedId) FontWeight.Bold
                        else FontWeight.Normal,
                        maxLines = 2
                    )
                    Text(
                        formatter.format(Date(item.createdAt)) + " · ${item.messages.size}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = { onDeleteBranch(item.id) }) { Text("✕") }
            }
        }
    }
}

/**
 * Боковое меню для экранов заметок и настроек: тот же вид, что и в диалогах.
 * Выбор ветки ведёт в диалоги.
 */
@Composable
fun JarvisNavDrawer(
    drawerState: DrawerState,
    gesturesEnabled: Boolean = true,
    onNavigate: (String) -> Unit,
    content: @Composable () -> Unit
) {
    val branches by ChatRepository.branches.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun closeThen(action: () -> Unit) {
        scope.launch { drawerState.close() }
        action()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = gesturesEnabled,
        drawerContent = {
            ModalDrawerSheet {
                JarvisDrawerContent(
                    branches = branches,
                    selectedId = null,
                    search = search,
                    onSearchChange = { search = it },
                    onOpenSettings = { closeThen { onNavigate("settings") } },
                    onOpenNotes = { closeThen { onNavigate("notes") } },
                    onOpenSchedules = { closeThen { onNavigate("schedules") } },
                    onNewBranch = {
                        val created = ChatRepository.createBranch("Новая ветка")
                        ChatRepository.activeBranchId.value = created.id
                        closeThen { onNavigate("chat") }
                    },
                    onSelectBranch = { id ->
                        ChatRepository.activeBranchId.value = id
                        closeThen { onNavigate("chat") }
                    },
                    onDeleteBranch = { ChatRepository.deleteBranch(it) }
                )
            }
        },
        content = content
    )
}
