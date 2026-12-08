package com.example.hellocompose.ui

import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.core.content.FileProvider
import com.example.hellocompose.phone.PhoneFiles
import com.example.hellocompose.skills.Sandbox
import com.example.hellocompose.ui.components.OcCard
import com.example.hellocompose.ui.components.OcSectionHeader
import com.example.hellocompose.ui.components.OcTopBar
import com.example.hellocompose.ui.theme.OcSpacing
import com.example.hellocompose.ui.theme.OcTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Экран «Файлы»: песочница ИИ и доступ к папке телефона через SAF.
 */
@Composable
fun FilesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var phoneEntries by remember { mutableStateOf<List<PhoneFiles.Entry>>(emptyList()) }
    var phoneError by remember { mutableStateOf("") }
    var folderStats by remember { mutableStateOf<PhoneFiles.FolderStats?>(null) }
    val files = remember(tick) { Sandbox.list() }
    val used = remember(tick, files) { files.sumOf { it.length() } }
    val phoneAccess = remember(tick) { PhoneFiles.hasAccess() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick += 1 }

    val treeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            PhoneFiles.setTree(uri)
            tick += 1
        }
    }

    LaunchedEffect(tick, phoneAccess) {
        if (!phoneAccess) {
            phoneEntries = emptyList()
            phoneError = ""
            folderStats = null
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            runCatching { PhoneFiles.list("") }
        }
        result.onSuccess {
            phoneEntries = it.take(50)
            phoneError = ""
        }.onFailure {
            phoneEntries = emptyList()
            phoneError = it.message.orEmpty()
        }
        folderStats = withContext(Dispatchers.IO) {
            runCatching { PhoneFiles.folderStats() }.getOrNull()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OcTopBar(
            title = "Файлы",
            subtitle = "Песочница и папка телефона",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("files_list"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(OcSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
        ) {
            item {
                OcCard {
                    Column(Modifier.padding(OcSpacing.lg)) {
                        Text("Песочница ИИ", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Здесь агент хранит созданные файлы. Лимит 20 МБ, до 5 МБ на файл. " +
                                "Существующие файлы не перезаписываются.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OcTheme.colors.textMuted
                        )
                        LimitRow("Один файл", "до ${Sandbox.formatSize(Sandbox.MAX_FILE_BYTES)}")
                        LimitRow(
                            "Вся песочница",
                            "${Sandbox.formatSize(used)} из ${Sandbox.formatSize(Sandbox.MAX_TOTAL_BYTES)}"
                        )
                        LimitRow("Файлов", "${files.size} из ${Sandbox.MAX_FILES}")
                        LimitRow("Перезапись", "создаёт копию")
                        Text(
                            "Занято: ${Sandbox.formatSize(used)} из " +
                                Sandbox.formatSize(Sandbox.MAX_TOTAL_BYTES) +
                                " · файлов: ${files.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = OcTheme.colors.textFaint,
                            modifier = Modifier.padding(top = OcSpacing.xs)
                        )
                        LinearProgressIndicator(
                            progress = {
                                (used.toFloat() / Sandbox.MAX_TOTAL_BYTES).coerceIn(0f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = OcTheme.colors.layer02
                        )
                    }
                }
            }

            item { OcSectionHeader("Файлы песочницы") }
            if (files.isEmpty()) {
                item {
                    Text(
                        "Пока пусто. Попросите агента сохранить файл — он появится здесь.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OcTheme.colors.textMuted,
                        modifier = Modifier.padding(horizontal = OcSpacing.sm)
                    )
                }
            }
            items(files, key = { it.name }) { file ->
                OcCard {
                    Row(
                        modifier = Modifier.padding(
                            start = OcSpacing.lg,
                            top = OcSpacing.md,
                            bottom = OcSpacing.md
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                file.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${Sandbox.formatSize(file.length())} · " +
                                    SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
                                        .format(Date(file.lastModified())),
                                style = MaterialTheme.typography.labelSmall,
                                color = OcTheme.colors.textFaint
                            )
                        }
                        TextButton(onClick = { shareFile(context, file) }) { Text("Поделиться") }
                        IconButton(onClick = { deleting = file }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Удалить",
                                tint = OcTheme.colors.danger
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OcSectionHeader("Файлы телефона", modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { treeLauncher.launch(null) },
                        modifier = Modifier.testTag("files_choose_folder")
                    ) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 4.dp).width(18.dp)
                        )
                        Text(if (phoneAccess) "Изменить" else "Выбрать папку")
                    }
                }
            }
            item {
                OcCard {
                    Column(Modifier.padding(OcSpacing.lg)) {
                        if (!phoneAccess) {
                            Text(
                                "Доступ не выдан. Выберите папку или включите «Доступ ко всем " +
                                    "файлам» — это специальное разрешение Android, его нужно " +
                                    "подтвердить в системных настройках.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OcTheme.colors.textMuted
                            )
                        } else {
                            Text(
                                "Доступ: ${PhoneFiles.displayName()}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            folderStats?.let { stats ->
                                Text(
                                    "Размер папки: " +
                                        (if (stats.capped) "≥ " else "") +
                                        Sandbox.formatSize(stats.bytes) +
                                        " · файлов: ${stats.files}" +
                                        (if (stats.capped) "+" else ""),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = OcTheme.colors.textMuted,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            Text(
                                "Агент может читать, записывать и удалять файлы в этом доступе. " +
                                    "Запись и удаление подтверждаются, если включено в " +
                                    "Настройки → Безопасность.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OcTheme.colors.textMuted,
                                modifier = Modifier.padding(top = OcSpacing.xs)
                            )
                            if (phoneError.isNotBlank()) {
                                Text(
                                    phoneError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OcTheme.colors.danger
                                )
                            }
                            Row(
                                modifier = Modifier.padding(top = OcSpacing.md),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (PhoneFiles.hasSafAccess() && !PhoneFiles.hasAllFilesAccess()) {
                                    OutlinedButton(
                                        onClick = {
                                            PhoneFiles.clear()
                                            tick += 1
                                        }
                                    ) { Text("Забрать доступ") }
                                }
                                if (Build.VERSION.SDK_INT >= 30) {
                                    OutlinedButton(
                                        onClick = { PhoneFiles.openAllFilesSettings(context) }
                                    ) { Text("Все файлы в настройках") }
                                }
                            }
                        }
                    }
                }
            }
            if (phoneAccess && phoneEntries.isNotEmpty()) {
                item { OcSectionHeader("В выбранной папке") }
                items(phoneEntries, key = { it.path }) { entry ->
                    OcCard {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = OcSpacing.lg,
                                vertical = OcSpacing.md
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.name + if (entry.isDirectory) "/" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (entry.isDirectory) "Папка"
                                    else Sandbox.formatSize(entry.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OcTheme.colors.textFaint
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { file ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить файл?") },
            text = { Text("«${file.name}» будет удалён из песочницы.") },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { file.delete() }
                    deleting = null
                    tick += 1
                }) { Text("Удалить", color = OcTheme.colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun LimitRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = OcTheme.colors.textMuted
        )
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = OcTheme.colors.textFaint
        )
    }
}

private fun shareFile(context: android.content.Context, file: File) {
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }.getOrNull() ?: return
    val mime = when (file.extension.lowercase()) {
        "txt", "md", "log", "csv", "json", "xml", "kt", "js", "py", "html", "css" -> "text/plain"
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        else -> "application/octet-stream"
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Поделиться")) }
}
