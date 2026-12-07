package com.example.hellocompose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.chat.Branch
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.ui.theme.OcSpacing
import com.example.hellocompose.ui.theme.OcTheme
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
    val colors = OcTheme.colors
    val formatter = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(start = OcSpacing.lg, end = OcSpacing.sm, top = OcSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "ДРУГ",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textBase,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("open_settings")
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = "Настройки", tint = colors.iconMuted)
        }
    }

    DrawerAction(Icons.Outlined.EditNote, "Заметки и задачи", "open_notes", onOpenNotes)
    DrawerAction(Icons.Outlined.Schedule, "Расписание агента", "open_schedules", onOpenSchedules)

    TextField(
        value = search,
        onValueChange = onSearchChange,
        placeholder = { Text("Поиск по веткам") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.iconMuted) },
        singleLine = true,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.layer02,
            unfocusedContainerColor = colors.layer02,
            disabledContainerColor = colors.layer02,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = OcSpacing.md, vertical = OcSpacing.sm)
    )
    DrawerAction(Icons.Outlined.Add, "Новая ветка", "new_branch", onNewBranch)
    HorizontalDivider(thickness = 1.dp, color = colors.borderBase)

    val filtered = if (search.isBlank()) branches else branches.filter { item ->
        item.title.contains(search, ignoreCase = true) ||
            item.messages.any { it.text.contains(search, ignoreCase = true) }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(filtered, key = { it.id }) { item ->
            val selected = item.id == selectedId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OcSpacing.sm, vertical = 1.dp)
                    .background(
                        if (selected) colors.accentSoft else Color.Transparent,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelectBranch(item.id) }
                    .padding(start = OcSpacing.md, end = OcSpacing.xs, top = OcSpacing.sm, bottom = OcSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) colors.textAccent else colors.textBase,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${formatter.format(Date(item.createdAt))} · ${item.messages.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textFaint
                    )
                }
                IconButton(onClick = { onDeleteBranch(item.id) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Удалить",
                        tint = colors.iconMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerAction(
    icon: ImageVector,
    title: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = OcSpacing.lg, vertical = OcSpacing.md)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = OcTheme.colors.iconMuted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(OcSpacing.md))
        Text(title, style = MaterialTheme.typography.bodyMedium, color = OcTheme.colors.textBase)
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
            ModalDrawerSheet(
                drawerContainerColor = OcTheme.colors.bgBase,
                drawerContentColor = OcTheme.colors.textBase
            ) {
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
