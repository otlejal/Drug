package com.example.hellocompose.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.ai.ToolPolicy
import com.example.hellocompose.customtools.CustomToolStore
import com.example.hellocompose.mcp.McpClient
import com.example.hellocompose.skills.SkillRegistry
import com.example.hellocompose.ui.components.OcBadge
import com.example.hellocompose.ui.components.OcCard
import com.example.hellocompose.ui.components.OcDivider
import com.example.hellocompose.ui.components.OcSegmented
import com.example.hellocompose.ui.components.OcTopBar
import com.example.hellocompose.ui.theme.OcTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * «Инструменты ИИ»: категории с бейджем состояния и компактные сегменты
 * Выкл / Спросить / Да для каждого инструмента.
 */
@Composable
fun ToolsScreen(
    mcpServers: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val revision by ToolPolicy.revision.collectAsStateWithLifecycle()
    val grouped = SkillRegistry.categories()
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    var mcpLoading by remember { mutableStateOf(mcpServers.isNotBlank()) }
    var mcpReload by remember { mutableStateOf(0) }
    var mcpDiscovery by remember { mutableStateOf<McpClient.Discovery?>(null) }
    var mcpError by remember { mutableStateOf("") }

    LaunchedEffect(mcpServers, mcpReload) {
        if (mcpServers.isBlank()) {
            mcpDiscovery = null
            mcpLoading = false
            return@LaunchedEffect
        }
        mcpLoading = true
        mcpError = ""
        val result = withContext(Dispatchers.IO) {
            runCatching { McpClient().discoverStatus(mcpServers.lines()) }
        }
        mcpDiscovery = result.getOrNull()
        mcpError = result.exceptionOrNull()?.message ?: ""
        mcpLoading = false
    }

    val mcpTools = mcpDiscovery?.tools ?: emptyList()
    val mcpServersStatus = mcpDiscovery?.servers ?: emptyList()
    val colors = OcTheme.colors

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column {
                OcTopBar(
                    title = "Инструменты ИИ",
                    subtitle = "Выкл · Спросить · Да",
                    onBack = onDismiss
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ToolsSmallButton("Разрешить все") {
                            ToolPolicy.setCategory(SkillRegistry.names().toList(), "allow")
                            CustomToolStore.all().forEach { ToolPolicy.set(it.name, "allow") }
                            onSave(ToolPolicy.toJson())
                        }
                        ToolsSmallButton("Спросить всё") {
                            ToolPolicy.setCategory(SkillRegistry.names().toList(), "ask")
                            ToolPolicy.set("speak", "allow")
                            CustomToolStore.all().forEach { ToolPolicy.set(it.name, "ask") }
                            onSave(ToolPolicy.toJson())
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f).padding(top = 8.dp)
                    ) {
                        grouped.forEach { (category, list) ->
                            val open = expanded[category] == true
                            item(key = "category_$category") {
                                ToolCategoryRow(
                                    title = category,
                                    subtitle = "${list.size} ${toolsWord(list.size)}",
                                    modes = list.map { ToolPolicy.mode(it.name) },
                                    open = open,
                                    onToggle = { expanded[category] = !open }
                                )
                            }
                            if (open) {
                                item(key = "box_$category") {
                                    OcCard {
                                        Column(
                                            Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                        ) {
                                            list.forEachIndexed { index, skill ->
                                                if (index > 0) OcDivider()
                                                ToolPermissionRow(
                                                    name = skill.name,
                                                    revision = revision
                                                ) { onSave(ToolPolicy.toJson()) }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val mcpOpen = expanded["MCP"] == true
                        item(key = "mcp_category") {
                            if (mcpServers.isBlank()) {
                                ToolCategoryRow(
                                    title = "MCP",
                                    subtitle = "Не настроен",
                                    modes = emptyList(),
                                    open = mcpOpen,
                                    onToggle = { expanded["MCP"] = !mcpOpen }
                                )
                            } else {
                                ToolCategoryRow(
                                    title = "MCP",
                                    subtitle = when {
                                        mcpLoading -> "Подключаю…"
                                        mcpTools.isEmpty() -> "0 ${toolsWord(0)}"
                                        else -> "${mcpServersStatus.size} ${serversWord(mcpServersStatus.size)} · " +
                                            "${mcpTools.size} ${toolsWord(mcpTools.size)}"
                                    },
                                    modes = mcpTools.map { ToolPolicy.mode(it.alias) },
                                    open = mcpOpen,
                                    onToggle = { expanded["MCP"] = !mcpOpen }
                                )
                            }
                        }
                        if (mcpOpen) {
                            item(key = "mcp_box") {
                                OcCard {
                                    Column(Modifier.padding(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "MCP-серверы",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textBase,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(onClick = { mcpReload += 1 }) {
                                                Text(
                                                    if (mcpLoading) "…" else "Обновить",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                        if (mcpLoading) {
                                            Text(
                                                "Подключаю…",
                                                fontSize = 11.5.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                        if (mcpError.isNotBlank()) {
                                            Text(
                                                "Ошибка: ${mcpError.take(160)}",
                                                fontSize = 11.5.sp,
                                                color = colors.danger
                                            )
                                        }
                                        mcpServersStatus.forEach { server ->
                                            Text(
                                                server.url
                                                    .removePrefix("https://")
                                                    .removePrefix("http://")
                                                    .take(48),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textBase,
                                                modifier = Modifier.padding(top = 6.dp)
                                            )
                                            Text(
                                                if (server.error != null) {
                                                    "Ошибка: ${server.error.take(140)}"
                                                } else {
                                                    "${server.toolCount} ${toolsWord(server.toolCount)}"
                                                },
                                                fontSize = 11.sp,
                                                color = if (server.error != null) {
                                                    colors.danger
                                                } else {
                                                    colors.textMuted
                                                }
                                            )
                                            mcpTools
                                                .filter { it.serverUrl == server.url }
                                                .forEach { tool ->
                                                    OcDivider()
                                                    ToolPermissionRow(
                                                        name = tool.name,
                                                        revision = revision,
                                                        policyKey = tool.alias
                                                    ) { onSave(ToolPolicy.toJson()) }
                                                }
                                        }
                                        if (!mcpLoading && mcpError.isBlank() &&
                                            mcpServers.isNotBlank() && mcpTools.isEmpty()
                                        ) {
                                            Text(
                                                "Серверы подключены, но инструментов нет.",
                                                fontSize = 11.5.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                        Text(
                                            "MCP-серверы добавляются в Настройки → Навыки и MCP.",
                                            fontSize = 11.sp,
                                            color = colors.textFaint,
                                            modifier = Modifier.padding(top = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        "«Разрешить все» — для доверенного личного использования. " +
                            "MCP-серверам доверяет пользователь.",
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = colors.textFaint,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolsSmallButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = OcTheme.colors.layer02,
            contentColor = OcTheme.colors.textBase
        )
    ) {
        Text(text, fontSize = 12.sp)
    }
}

@Composable
private fun ToolCategoryRow(
    title: String,
    subtitle: String,
    modes: List<String>,
    open: Boolean,
    onToggle: () -> Unit
) {
    val colors = OcTheme.colors
    val label = when {
        modes.isEmpty() || modes.all { it == "off" } -> "Выкл"
        modes.all { it == "allow" } -> "Да"
        else -> "Спросить"
    }
    val color = when (label) {
        "Да" -> colors.success
        "Спросить" -> colors.warning
        else -> colors.textMuted
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tool_category_$title")
            .clickable { onToggle() }
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                color = colors.textBase
            )
            Text(
                subtitle,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = colors.textMuted
            )
        }
        OcBadge(label, color = color)
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = if (open) Icons.Outlined.KeyboardArrowUp
            else Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            tint = colors.textFaint
        )
    }
    OcDivider()
}

@Composable
private fun ToolPermissionRow(
    name: String,
    revision: Int,
    policyKey: String = name,
    onChanged: () -> Unit
) {
    val current = remember(revision, policyKey) { ToolPolicy.mode(policyKey) }
    val colors = OcTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = colors.textBase,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        OcSegmented(
            options = listOf("off" to "Выкл", "ask" to "Спросить", "allow" to "Да"),
            selected = current,
            onSelect = {
                ToolPolicy.set(policyKey, it)
                onChanged()
            },
            modifier = Modifier.width(156.dp)
        )
    }
}

private fun toolsWord(count: Int): String {
    val word = when {
        count % 10 == 1 && count % 100 != 11 -> "инструмент"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "инструмента"
        else -> "инструментов"
    }
    return word
}

private fun serversWord(count: Int): String {
    val word = when {
        count % 10 == 1 && count % 100 != 11 -> "сервер"
        count % 10 in 2..4 && count % 100 !in 12..14 -> "сервера"
        else -> "серверов"
    }
    return word
}
