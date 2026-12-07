package com.example.hellocompose.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.ssh.SshClient
import com.example.hellocompose.ssh.SshServer
import com.example.hellocompose.ssh.SshServerStore
import com.example.hellocompose.ui.components.OcCard
import com.example.hellocompose.ui.components.OcChip
import com.example.hellocompose.ui.components.OcSectionHeader
import com.example.hellocompose.ui.components.OcTopBar
import com.example.hellocompose.ui.theme.OcSpacing
import com.example.hellocompose.ui.theme.OcTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Настройки SSH: список серверов, добавление и правка, проверка подключения.
 * Пароли и ключи шифруются Android Keystore; агент видит только имя и адрес.
 */
@Composable
fun SshServersScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val servers by SshServerStore.servers.collectAsStateWithLifecycle()
    val statuses = remember { mutableStateMapOf<String, String>() }
    var editing by remember { mutableStateOf<SshServer?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SshServer?>(null) }

    LaunchedEffect(Unit) { SshServerStore.init(context) }

    fun runTest(server: SshServer) {
        statuses[server.id] = "Проверяю…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                SshClient.test(server.copy(enabled = true))
            }
            statuses[server.id] = result ?: "Подключение работает"
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OcTopBar(
            title = "SSH-серверы",
            subtitle = "Команды, файлы и ключи",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("ssh_list"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(OcSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
        ) {
            item {
                OcCard {
                    Column(Modifier.padding(OcSpacing.lg)) {
                        Text(
                            "Агент может выполнять команды и передавать файлы по SFTP через " +
                                "ssh_exec, ssh_upload и ssh_download. Пароли и ключи лежат " +
                                "только на телефоне и шифруются Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OcTheme.colors.textMuted
                        )
                        Text(
                            "При первом подключении отпечаток ключа сервера запоминается. " +
                                "Если он изменится, подключение будет заблокировано.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OcTheme.colors.textMuted,
                            modifier = Modifier.padding(top = OcSpacing.xs)
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OcSectionHeader("Серверы", modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { adding = true },
                        modifier = Modifier.testTag("ssh_add")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text("Добавить")
                    }
                }
            }

            if (servers.isEmpty()) {
                item {
                    Text(
                        "Пока нет серверов. Добавьте VPS, домашний сервер или NAS — и агент " +
                            "сможет выполнять там команды по вашей просьбе.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OcTheme.colors.textMuted,
                        modifier = Modifier.padding(horizontal = OcSpacing.sm)
                    )
                }
            }

            items(servers, key = { it.id }) { server ->
                SshServerCard(
                    server = server,
                    status = statuses[server.id],
                    onToggle = { SshServerStore.setEnabled(server.id, it) },
                    onTest = { runTest(server) },
                    onEdit = { editing = server },
                    onDelete = { deleting = server }
                )
            }

            item {
                Text(
                    "Совет: для серверов без пароля используйте ключ RSA, ECDSA или Ed25519. " +
                        "Ключ хранится в зашифрованном виде и не попадает в промпт.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OcTheme.colors.textFaint,
                    modifier = Modifier.padding(OcSpacing.sm)
                )
            }
        }
    }

    if (adding || editing != null) {
        SshServerDialog(
            initial = editing,
            onDismiss = { adding = false; editing = null },
            onSave = { server ->
                val error = server.validate()
                if (error == null) {
                    if (editing == null) SshServerStore.add(server)
                    else SshServerStore.update(server)
                    adding = false
                    editing = null
                }
                error
            }
        )
    }

    deleting?.let { server ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить сервер?") },
            text = { Text("«${server.displayName}» и сохранённые ключи будут удалены.") },
            confirmButton = {
                TextButton(onClick = {
                    SshServerStore.delete(server.id)
                    statuses.remove(server.id)
                    deleting = null
                }) { Text("Удалить", color = OcTheme.colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun SshServerCard(
    server: SshServer,
    status: String?,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    OcCard {
        Column(Modifier.padding(vertical = OcSpacing.sm)) {
            Row(
                modifier = Modifier.padding(start = OcSpacing.lg, end = OcSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Terminal,
                    contentDescription = null,
                    tint = OcTheme.colors.textAccent,
                    modifier = Modifier.padding(end = OcSpacing.md)
                )
                Column(Modifier.weight(1f)) {
                    Text(server.displayName, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        server.address,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = OcTheme.colors.textFaint
                    )
                    Text(
                        buildString {
                            append(if (server.keyAuth) "Вход по ключу" else "Вход по паролю")
                            if (server.workingDir.isNotBlank()) append(" · ${server.workingDir}")
                            if (server.hostKey.isNotBlank()) append(" · ключ сервера закреплён")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = OcTheme.colors.textMuted
                    )
                }
                Switch(checked = server.enabled, onCheckedChange = onToggle)
            }
            if (!status.isNullOrBlank()) {
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.startsWith("Подключение работает")) OcTheme.colors.success
                    else OcTheme.colors.textMuted,
                    modifier = Modifier.padding(horizontal = OcSpacing.lg, vertical = OcSpacing.xs)
                )
            }
            Row(
                modifier = Modifier.padding(start = OcSpacing.md, end = OcSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onTest) { Text("Проверить") }
                TextButton(onClick = onEdit) { Text("Изменить") }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Удалить",
                        tint = OcTheme.colors.danger
                    )
                }
            }
        }
    }
}

@Composable
private fun SshServerDialog(    initial: SshServer?,
    onDismiss: () -> Unit,
    onSave: (SshServer) -> String?
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var host by remember(initial) { mutableStateOf(initial?.host.orEmpty()) }
    var port by remember(initial) { mutableStateOf((initial?.port ?: 22).toString()) }
    var username by remember(initial) { mutableStateOf(initial?.username.orEmpty()) }
    var keyAuth by remember(initial) { mutableStateOf(initial?.keyAuth == true) }
    var password by remember(initial) { mutableStateOf(initial?.password.orEmpty()) }
    var privateKey by remember(initial) { mutableStateOf(initial?.privateKey.orEmpty()) }
    var passphrase by remember(initial) { mutableStateOf(initial?.passphrase.orEmpty()) }
    var workingDir by remember(initial) { mutableStateOf(initial?.workingDir.orEmpty()) }
    var enabled by remember(initial) { mutableStateOf(initial?.enabled ?: true) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новый SSH-сервер" else "SSH-сервер") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название, например VPS") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ssh_name")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it.trim() },
                        label = { Text("Хост или IP") },
                        singleLine = true,
                        modifier = Modifier.weight(2f).testTag("ssh_host")
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Порт") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim() },
                    label = { Text("Пользователь") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ssh_user")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)) {
                    OcChip(
                        text = "Пароль",
                        selected = !keyAuth,
                        onClick = { keyAuth = false }
                    )
                    OcChip(
                        text = "Ключ",
                        selected = keyAuth,
                        onClick = { keyAuth = true }
                    )
                }
                if (keyAuth) {
                    OutlinedTextField(
                        value = privateKey,
                        onValueChange = { privateKey = it },
                        label = { Text("Приватный ключ (PEM/OpenSSH)") },
                        minLines = 4,
                        maxLines = 10,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().testTag("ssh_key")
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Парольная фраза ключа (если есть)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                } else {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("ssh_password")
                    )
                }
                OutlinedTextField(
                    value = workingDir,
                    onValueChange = { workingDir = it },
                    label = { Text("Рабочая папка (необязательно)") },
                    placeholder = { Text("/home/user") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Включён",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Text(
                    "Ключ и пароль хранятся в Android Keystore и никогда не уходят в ИИ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OcTheme.colors.textMuted
                )
                if (error.isNotBlank()) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = OcTheme.colors.danger
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val server = (initial ?: SshServer()).copy(
                    name = name.trim(),
                    host = host.trim(),
                    port = port.toIntOrNull() ?: 22,
                    username = username.trim(),
                    auth = if (keyAuth) SshServer.AUTH_KEY else SshServer.AUTH_PASSWORD,
                    password = if (keyAuth) "" else password,
                    privateKey = if (keyAuth) privateKey.trim() else "",
                    passphrase = if (keyAuth) passphrase else "",
                    workingDir = workingDir.trim(),
                    enabled = enabled
                )
                val result = onSave(server)
                error = result.orEmpty()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
