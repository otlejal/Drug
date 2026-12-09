package com.example.hellocompose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.unit.sp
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

    val filtered = if (search.isBlank()) branches else branches.filter { item ->
        item.title.contains(search, ignoreCase = true) ||
            item.messages.any { it.text.contains(search, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = OcSpacing.lg, end = OcSpacing.sm, top = OcSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "ДРУГ",
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = colors.textBase,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier
                    .clickable(onClick = onOpenSettings)
                    .testTag("open_settings")
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(33.dp)
                        .background(colors.layer02, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = colors.iconMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "Настройки",
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }
        }

        DrawerAction(Icons.Outlined.EditNote, "Заметки и задачи", "open_notes", onOpenNotes)
        DrawerAction(Icons.Outlined.Schedule, "Расписание агента", "open_schedules", onOpenSchedules)

        TextField(
            value = search,
            onValueChange = onSearchChange,
            placeholder = { Text("Поиск по веткам") },
            leadingIcon = {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.iconMuted)
            },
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

        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(filtered, key = { it.id }) { item ->
                val selected = item.id == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                        .background(
                            if (selected) colors.layer02 else Color.Transparent,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectBranch(item.id) }
                        .padding(
                            start = OcSpacing.md,
                            end = OcSpacing.xs,
                            top = OcSpacing.sm,
                            bottom = OcSpacing.sm
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title,
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = colors.textBase,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${formatter.format(Date(item.createdAt))} · " +
                                messagesLabel(item.messages.size),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = colors.textMuted
                        )
                    }
                    IconButton(
                        onClick = { onDeleteBranch(item.id) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Удалить",
                            tint = colors.textFaint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.borderBase)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onNewBranch)
                .testTag("new_branch")
                .padding(horizontal = OcSpacing.lg, vertical = OcSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(33.dp)
                    .background(colors.layer02, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = null,
                    tint = colors.iconMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(11.dp))
            Text(
                "Новая ветка",
                fontSize = 14.5.sp,
                color = colors.textBase
            )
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
    val colors = OcTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = OcSpacing.lg, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(33.dp)
                .background(colors.layer02, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.iconMuted, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(11.dp))
        Text(
            title,
            fontSize = 14.5.sp,
            color = colors.textBase,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textFaint,
            modifier = Modifier.size(18.dp)
        )
    }
}

/** «2 сообщения», «12 сообщений», «0». */
private fun messagesLabel(count: Int): String {
    if (count == 0) return "0"
    val word = when {
        count % 10 == 1 && count % 100 != 11 -> "сообщение"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "сообщения"
        else -> "сообщений"
    }
    return "$count $word"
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
