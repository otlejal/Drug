package com.example.hellocompose.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.ai.AgentRunner
import com.example.hellocompose.ai.AgentTrace
import com.example.hellocompose.ai.AiClient
import com.example.hellocompose.ai.ConversationCompactor
import com.example.hellocompose.ai.ToolApproval
import com.example.hellocompose.ai.ToolPolicy
import com.example.hellocompose.chat.Branch
import com.example.hellocompose.chat.ChatDrafts
import com.example.hellocompose.chat.ChatImages
import com.example.hellocompose.chat.ChatMessage
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.chat.HtmlArtifacts
import com.example.hellocompose.chat.MessageStep
import com.example.hellocompose.customtools.CustomToolStore
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.ui.components.OcMenuButton
import com.example.hellocompose.ui.components.OcSegmented
import com.example.hellocompose.ui.components.OcTopBar
import com.example.hellocompose.ui.theme.MonoFamily
import com.example.hellocompose.ui.theme.OcTheme
import com.example.hellocompose.documents.DocumentAttachment
import com.example.hellocompose.documents.DocumentImporter
import com.example.hellocompose.mcp.McpClient
import com.example.hellocompose.memory.FactAutoCapture
import com.example.hellocompose.runs.PendingRun
import com.example.hellocompose.runs.RunRecovery
import com.example.hellocompose.security.SecretRedactor
import com.example.hellocompose.service.JarvisService
import com.example.hellocompose.skills.Skill
import com.example.hellocompose.skills.SkillRegistry
import com.example.hellocompose.speech.Speaker
import com.example.hellocompose.speech.SpeechText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ChatShell(
    settings: JarvisSettings,
    onOpenSettings: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSchedules: () -> Unit,
    onOpenProviders: () -> Unit = {},
    onSaveToolModes: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val branches by ChatRepository.branches.collectAsStateWithLifecycle()
    var selectedId by remember {
        mutableStateOf(ChatRepository.activeBranchId.value ?: ChatDrafts.lastBranch())
    }
    val externalActiveId by ChatRepository.activeBranchId.collectAsStateWithLifecycle()
    LaunchedEffect(externalActiveId) {
        val id = externalActiveId
        if (id != null && id != selectedId) selectedId = id
    }
    var search by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Branch?>(null) }
    var renameText by remember { mutableStateOf("") }
    var toolsDialog by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    val approval by ToolApproval.current.collectAsStateWithLifecycle()

    DisposableEffect(selectedId) {
        ChatRepository.activeBranchId.value = selectedId
        if (selectedId != null) ChatDrafts.setLastBranch(selectedId)
        onDispose { ChatRepository.activeBranchId.value = null }
    }

    val branch = selectedId?.let { id -> branches.firstOrNull { it.id == id } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = com.example.hellocompose.ui.theme.OcTheme.colors.bgBase,
                drawerContentColor = com.example.hellocompose.ui.theme.OcTheme.colors.textBase
            ) {
                JarvisDrawerContent(
                    branches = branches,
                    selectedId = selectedId,
                    search = search,
                    onSearchChange = { search = it },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        onOpenSettings()
                    },
                    onOpenNotes = {
                        scope.launch { drawerState.close() }
                        onOpenNotes()
                    },
                    onOpenSchedules = {
                        scope.launch { drawerState.close() }
                        onOpenSchedules()
                    },
                    onNewBranch = {
                        val created = ChatRepository.createBranch("Новая ветка")
                        selectedId = created.id
                        scope.launch { drawerState.close() }
                    },
                    onSelectBranch = { id ->
                        selectedId = id
                        scope.launch { drawerState.close() }
                    },
                    onDeleteBranch = { id ->
                        ChatRepository.deleteBranch(id)
                        if (selectedId == id) selectedId = null
                    }
                )
            }
        }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OcMenuButton(
                    onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier.testTag("open_drawer")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = branch?.title ?: "Ветки диалога",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (branch != null) {
                        val provider = settings.providerById(branch.providerId)
                        val model = provider?.model(branch.model)
                        val label = if (branch.providerId.isBlank() && branch.model.isBlank()) {
                            "${settings.resolvedProvider.name} · ${settings.resolvedModel.title}"
                        } else {
                            "${provider?.name ?: "Провайдер"} · ${model?.title ?: branch.model}"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.clickable { showModelPicker = true }
                        )
                    }
                }
                if (branch != null) {
                    var menuExpanded by remember { mutableStateOf(false) }
                    TextButton(onClick = {
                        ToolPolicy.load(settings.toolModes)
                        toolsDialog = true
                    }) { Text("🛠") }
                    Box {
                        TextButton(onClick = { menuExpanded = true }) { Text("⋮") }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Переименовать") },
                                onClick = {
                                    menuExpanded = false
                                    renameTarget = branch
                                    renameText = branch.title
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Поделиться") },
                                onClick = {
                                    menuExpanded = false
                                    shareBranch(context, branch)
                                }
                            )
                        }
                    }
                }
            }
            Divider()

            if (branch == null) {
                EmptyState(onNew = {
                    val created = ChatRepository.createBranch("Новая ветка")
                    selectedId = created.id
                })
            } else {
                BranchChat(branch = branch, settings = settings)
            }
        }
    }

    if (toolsDialog) {
        ToolsDialog(
            mcpServers = settings.mcpServers,
            onDismiss = { toolsDialog = false },
            onSave = onSaveToolModes
        )
    }

    approval?.let { request ->
        val profileChange = request.tool == "update_agent_profile" ||
            request.tool == "reset_agent_profile"
        AlertDialog(
            onDismissRequest = { ToolApproval.resolve(request.id, false) },
            title = {
                Text(if (profileChange) "Изменить поведение агента?" else "Разрешить инструмент?")
            },
            text = {
                Text(
                    if (profileChange) profileApprovalText(request.tool, request.arguments)
                    else "${request.tool}\n\n${request.arguments}"
                )
            },
            confirmButton = {
                TextButton(onClick = { ToolApproval.resolve(request.id, true) }) {
                    Text("Разрешить")
                }
            },
            dismissButton = {
                TextButton(onClick = { ToolApproval.resolve(request.id, false) }) {
                    Text("Запретить")
                }
            }
        )
    }

    renameTarget?.let { target ->        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Переименовать ветку") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ChatRepository.renameBranch(target.id, renameText)
                    renameTarget = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Отмена") }
            }
        )
    }
    if (showModelPicker && branch != null) {
        ModelPickerDialog(
            settings = settings,
            selectedProviderId = branch.providerId,
            selectedModel = branch.model,
            onDismiss = { showModelPicker = false },
            onPick = { providerId, modelId ->
                ChatRepository.setModel(branch.id, providerId, modelId)
                showModelPicker = false
            },
            onManageProviders = {
                showModelPicker = false
                onOpenProviders()
            }
        )
    }
}

private fun shareAttachment(context: android.content.Context, relativePath: String) {
    runCatching {
        val file = File(context.filesDir, relativePath)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val mime = when {
            relativePath.endsWith(".jpg", true) || relativePath.endsWith(".jpeg", true) ||
                relativePath.endsWith(".png", true) -> "image/*"
            relativePath.endsWith(".txt", true) || relativePath.endsWith(".md", true) -> "text/plain"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Переслать"))
    }
}

private fun shareBranch(context: android.content.Context, branch: Branch) {    val text = buildString {
        appendLine(branch.title)
        branch.messages.forEach { message ->
            appendLine()
            appendLine((if (message.role == "user") "Вы: " else "Друг: ") + message.text)
            if (message.imagePath != null) appendLine("[изображение]")
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Поделиться веткой")) }
}

@Composable
private fun EmptyState(onNew: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Выбери ветку слева или создай новую.")
        Text(
            "Голосом: скажи кодовое слово с вопросом — ветка создастся автоматически.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = onNew, modifier = Modifier.padding(top = 12.dp)) {
            Text("＋ Новая ветка")
        }
    }
}

@Composable
private fun BranchChat(
    branch: Branch,
    settings: JarvisSettings
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember(branch.id) { mutableStateOf(ChatDrafts.get(branch.id)) }
    LaunchedEffect(branch.id) { input = ChatDrafts.get(branch.id) }
    var pendingImage by remember { mutableStateOf<String?>(null) }
    var pendingDocument by remember { mutableStateOf<DocumentAttachment?>(null) }
    var importingDocument by remember { mutableStateOf(false) }
    var attachMenuOpen by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var menuTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editText by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var traceOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val traces by AgentTrace.runs.collectAsStateWithLifecycle()
    val trace = traces[branch.id]

    val speaker = remember { Speaker(context) }
    val recoveredRun by RunRecovery.recovered.collectAsStateWithLifecycle()
    var speakingTs by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(settings.voiceName) { speaker.preferredVoice = settings.voiceName }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { speaker.stop() }
            runCatching { speaker.shutdown() }
        }
    }

    fun speakMessage(ts: Long, text: String) {
        if (text.isBlank()) return
        if (speakingTs == ts) {
            speaker.stop()
            speakingTs = null
            return
        }
        speaker.stop()
        speakingTs = ts
        scope.launch {
            runCatching {
                speaker.preferredVoice = settings.voiceName
                speaker.speak(text)
            }.onFailure { error = "Не удалось озвучить: ${it.message}" }
            if (speakingTs == ts) speakingTs = null
        }
    }

    fun autoSpeak(reply: AgentRunner.Result) {
        if (reply.status != AgentTrace.STATUS_DONE && reply.status != AgentTrace.STATUS_BUDGET) {
            return
        }
        val explicit = reply.speech?.trim()?.takeIf { it.isNotEmpty() }
        val shouldSpeak = when (settings.voiceReplyMode) {
            "always" -> true
            "never" -> false
            else -> explicit != null
        }
        if (!shouldSpeak) return
        val message = ChatRepository.branch(branch.id)?.messages?.lastOrNull()
            ?.takeIf { it.role == "assistant" } ?: return
        speakMessage(
            message.ts,
            SpeechText.fromMarkdown(explicit ?: reply.text)
        )
    }

    fun request(
        text: String,
        image: String?,
        history: ChatRepository.History,
        modelQuestion: String = text,
        onDone: (AgentRunner.Result) -> Unit
    ) {
        sending = true
        error = ""
        traceOpen = false
        job = scope.launch {
            try {
                val base64 = image?.let {
                    withContext(Dispatchers.IO) { ChatImages.base64(context, it) }
                }
                val runSettings = settings.forSelection(branch.providerId, branch.model)
                val result = AgentRunner.run(
                    client = AiClient(),
                    settings = runSettings,
                    question = modelQuestion,
                    imageBase64 = base64,
                    history = history.messages,
                    summary = history.summary,
                    allowAsk = true,
                    traceKey = branch.id,
                    branchId = branch.id
                )
                onDone(result)
                autoSpeak(result)
                if (result.status == AgentTrace.STATUS_DONE ||
                    result.status == AgentTrace.STATUS_BUDGET
                ) {
                    AgentTrace.clear(branch.id)
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            FactAutoCapture.capture(
                                AiClient(),
                                runSettings,
                                modelQuestion,
                                result.text
                            )
                        }
                    }
                }
                scope.launch(Dispatchers.IO) {
                    runCatching { ConversationCompactor.maybeCompact(AiClient(), runSettings, branch.id) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = SecretRedactor.redact(e.message ?: "неизвестная ошибка")
                error = message
                onDone(
                    AgentRunner.Result(
                        text = "Ошибка: $message",
                        files = emptyList(),
                        steps = emptyList(),
                        status = AgentTrace.STATUS_FAILED,
                        runId = ""
                    )
                )
            } finally {
                sending = false
                job = null
            }
        }
    }

    /** Повторяет прерванный запуск в текущей ветке, подсказывая, что уже сделано. */
    fun resumeRun(pending: PendingRun) {
        RunRecovery.dismiss()
        val done = pending.steps
            .filter { it.kind == "TOOL" && it.ok }
            .map { it.title }
            .distinct()
            .take(8)
        val prompt = buildString {
            append("Продолжи прерванный запуск. Исходная задача: ")
            append(pending.goal)
            if (done.isNotEmpty()) {
                append("\nУже выполнено: ")
                append(done.joinToString(", "))
            }
            append("\nПроверь результат и заверши задачу, не повторяя уже сделанное.")
        }
        val history = ChatRepository.history(branch.id)
        ChatRepository.addMessage(branch.id, "user", prompt)
        request(prompt, null, history) { reply ->
            ChatRepository.addMessage(
                branch.id,
                "assistant",
                reply.text,
                reply.files.firstOrNull(),
                reply.steps.toMessageSteps(),
                reply.status,
                htmlPath = reply.html?.path,
                htmlTitle = reply.html?.title.orEmpty(),
                voiceText = reply.speech.orEmpty(),
                promptTokens = reply.promptTokens,
                completionTokens = reply.completionTokens,
                generationMs = reply.generationMs
            )
        }
    }

    fun regenerateLastAssistant() {
        val messages = branch.messages
        val lastAssistant = messages.lastOrNull { it.role == "assistant" } ?: return
        val before = messages.takeWhile { it.ts < lastAssistant.ts }
        val lastUser = before.lastOrNull { it.role == "user" } ?: return
        val history = ChatRepository.History(
            summary = ChatRepository.history(branch.id).summary,
            messages = before.filter { it.ts < lastUser.ts }.takeLast(20)
                .map { it.role to it.text }
        )
        ChatRepository.deleteMessage(branch.id, lastAssistant.ts)
        request(lastUser.text, lastUser.imagePath, history) { reply ->
            ChatRepository.addMessage(
                branch.id,
                "assistant",
                reply.text,
                reply.files.firstOrNull(),
                reply.steps.toMessageSteps(),
                reply.status,
                htmlPath = reply.html?.path,
                htmlTitle = reply.html?.title.orEmpty(),
                voiceText = reply.speech.orEmpty(),
                promptTokens = reply.promptTokens,
                completionTokens = reply.completionTokens,
                generationMs = reply.generationMs
            )
        }
    }

    fun resendEdited(message: ChatMessage, newText: String) {
        val before = branch.messages.filter { it.ts < message.ts }.takeLast(20)
            .map { it.role to it.text }
        val history = ChatRepository.History(
            summary = ChatRepository.history(branch.id).summary,
            messages = before
        )
        ChatRepository.updateMessage(branch.id, message.ts, newText)
        ChatRepository.deleteMessagesAfter(branch.id, message.ts)
        request(newText, message.imagePath, history) { reply ->
            ChatRepository.addMessage(
                branch.id,
                "assistant",
                reply.text,
                reply.files.firstOrNull(),
                reply.steps.toMessageSteps(),
                reply.status,
                htmlPath = reply.html?.path,
                htmlTitle = reply.html?.title.orEmpty(),
                voiceText = reply.speech.orEmpty(),
                promptTokens = reply.promptTokens,
                completionTokens = reply.completionTokens,
                generationMs = reply.generationMs
            )
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                pendingImage = withContext(Dispatchers.IO) { ChatImages.import(context, uri) }
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                importingDocument = true
                error = ""
                pendingDocument = withContext(Dispatchers.IO) {
                    runCatching { DocumentImporter.import(context, uri) }
                        .onFailure {
                            error = "Не удалось прочитать документ: ${it.message}"
                        }
                        .getOrNull()
                }
                importingDocument = false
            }
        }
    }

    val showTrace = trace?.let { shouldShowTrace(it) } == true
    val listState = rememberLazyListState()
    LaunchedEffect(branch.messages.size, trace?.steps?.size) {
        val lastIndex = branch.messages.size - 1 + if (showTrace) 1 else 0
        if (lastIndex >= 0) listState.animateScrollToItem(lastIndex)
    }
    LaunchedEffect(trace?.streamText?.length) {
        if (showTrace && !trace?.streamText.isNullOrEmpty()) {
            val last = listState.layoutInfo.totalItemsCount - 1
            if (last >= 0) listState.scrollToItem(last)
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            recoveredRun
                ?.takeIf { it.branchId == null || it.branchId == branch.id }
                ?.let { pending ->
                    item(key = "recovered_run") {
                        RecoveredRunCard(
                            pending = pending,
                            onContinue = { resumeRun(pending) },
                            onDismiss = { RunRecovery.dismiss() }
                        )
                    }
                }
            items(branch.messages) { message ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MessageBubble(
                        message = message,
                        onLongPress = { menuTarget = message },
                        speaking = speakingTs == message.ts,
                        htmlNetwork = settings.securityHtmlNetwork,
                        htmlScripts = settings.securityHtmlScripts,
                        onSpeak = if (message.role == "assistant" && message.text.isNotBlank()) {
                            {
                                speakMessage(
                                    message.ts,
                                    message.voiceText.ifBlank {
                                        SpeechText.fromMarkdown(message.text)
                                    }
                                )
                            }
                        } else {
                            null
                        }
                    )
                    if (message.role == "assistant") {
                        if (message.steps.isNotEmpty()) {
                            MessageTrace(message)
                        }
                        MessageMetaLine(message)
                    }
                }
            }
            val streamText = trace?.streamText.orEmpty()
            if (showTrace && streamText.isNotBlank()) {
                item(key = "agent_stream") {
                    LiveAnswerBubble(streamText)
                }
            }
            if (showTrace) {
                item(key = "agent_run") {
                    trace?.let { run ->
                        AgentRunSummary(
                            steps = run.steps,
                            running = run.running,
                            status = run.status,
                            open = traceOpen,
                            onToggle = { traceOpen = !traceOpen },
                            onStop = { job?.cancel() }
                        )
                    }
                }
            }
        }

        menuTarget?.let { message ->
            AlertDialog(
                onDismissRequest = { menuTarget = null },
                title = { Text(if (message.role == "user") "Ваше сообщение" else "Ответ") },
                text = { Text(message.text.take(300)) },
                confirmButton = {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(message.text))
                        menuTarget = null
                    }) { Text("Копировать") }
                },
                dismissButton = {
                    Row {
                        if (message.role == "user") {
                            TextButton(onClick = {
                                editTarget = message
                                editText = message.text
                                menuTarget = null
                            }) { Text("Изменить") }
                        } else {
                            TextButton(onClick = {
                                menuTarget = null
                                regenerateLastAssistant()
                            }) { Text("Заново") }
                        }
                        TextButton(onClick = {
                            ChatRepository.deleteMessage(branch.id, message.ts)
                            menuTarget = null
                        }) { Text("Удалить") }
                    }
                }
            )
        }

        editTarget?.let { message ->
            AlertDialog(
                onDismissRequest = { editTarget = null },
                title = { Text("Изменить сообщение") },
                text = {
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        maxLines = 5
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val newText = editText.trim()
                        editTarget = null
                        if (newText.isNotEmpty()) resendEdited(message, newText)
                    }) { Text("Сохранить и ответить") }
                },
                dismissButton = {
                    TextButton(onClick = { editTarget = null }) { Text("Отмена") }
                }
            )
        }

        if (sending && !showTrace) {
            Text("Думаю…", style = MaterialTheme.typography.bodySmall)
        }
        if (error.isNotBlank()) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        pendingImage?.let { path ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📷 ${path.substringAfterLast('/')}", modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    ChatImages.delete(context, path)
                    pendingImage = null
                }) { Text("Убрать") }
            }
        }
        pendingDocument?.let { document ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "📄 ${document.name} · ${document.chars} симв.",
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = { pendingDocument = null }) { Text("Убрать") }
            }
        }
        if (importingDocument) {
            Text("Читаю документ…", style = MaterialTheme.typography.bodySmall)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = OcTheme.colors.layer01,
            border = BorderStroke(1.dp, OcTheme.colors.borderBase)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    TextButton(
                        onClick = { attachMenuOpen = true },
                        enabled = !sending && !importingDocument,
                        modifier = Modifier.testTag("chat_attach")
                    ) {
                        Text("📎", style = MaterialTheme.typography.titleLarge)
                    }
                    DropdownMenu(
                        expanded = attachMenuOpen,
                        onDismissRequest = { attachMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("📷 Фото") },
                            onClick = {
                                attachMenuOpen = false
                                picker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("📄 Документ") },
                            onClick = {
                                attachMenuOpen = false
                                documentPicker.launch(
                                    arrayOf("application/pdf", "text/plain", "text/*")
                                )
                            }
                        )
                    }
                }
                TextField(
                    value = input,
                    onValueChange = {
                        input = it
                        ChatDrafts.set(branch.id, it)
                    },
                    modifier = Modifier.weight(1f).testTag("chat_input"),
                    placeholder = { Text("Вопрос…") },
                    maxLines = 4,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )
                SendButton(
                enabled = !sending && !importingDocument,
                onClick = {
                    val text = input.trim()
                    if (text.isEmpty() && pendingImage == null && pendingDocument == null) {
                        return@SendButton
                    }
                    val document = pendingDocument
                    val requestText = text.ifBlank {
                        when {
                            document != null -> "Проанализируй документ «${document.name}»."
                            else -> "Что на изображении?"
                        }
                    }
                    val modelQuestion = if (document != null) {
                        buildString {
                            append(requestText)
                            append("\n\n[К сообщению приложен документ «")
                            append(document.name)
                            append("» (id=")
                            append(document.id)
                            append("). Прочитай его через read_document.]")
                        }
                    } else {
                        requestText
                    }
                    val image = pendingImage
                    val history = ChatRepository.history(branch.id)
                    ChatRepository.addMessage(
                        branch.id,
                        "user",
                        requestText,
                        image,
                        documentId = document?.id,
                        documentName = document?.name.orEmpty()
                    )
                    input = ""
                    ChatDrafts.clear(branch.id)
                    pendingImage = null
                    pendingDocument = null
                    request(requestText, image, history, modelQuestion) { reply ->
                        ChatRepository.addMessage(
                            branch.id,
                            "assistant",
                            reply.text,
                            reply.files.firstOrNull(),
                            reply.steps.toMessageSteps(),
                            reply.status,
                            htmlPath = reply.html?.path,
                            htmlTitle = reply.html?.title.orEmpty(),
                            voiceText = reply.speech.orEmpty(),
                            promptTokens = reply.promptTokens,
                            completionTokens = reply.completionTokens,
                            generationMs = reply.generationMs
                        )
                    }
                },
                onLongClick = {
                    JarvisService.requestCommand(context.applicationContext)
                }
            )
            }
        }
    }
}

/** Показывать трейс: идёт работа, была ошибка/отмена или были инструменты. */
private fun shouldShowTrace(run: AgentTrace.Run): Boolean =
    run.running ||
        run.status != AgentTrace.STATUS_DONE ||
        run.steps.any {
            it.kind == AgentRunner.Step.Kind.TOOL || it.kind == AgentRunner.Step.Kind.PLAN
        }

@Composable
private fun MessageTrace(message: ChatMessage) {
    var open by remember(message.ts) { mutableStateOf(false) }
    val steps = remember(message.steps) { message.steps.map { it.toAgentStep() } }
    AgentRunSummary(
        steps = steps,
        running = false,
        status = message.traceStatus,
        open = open,
        onToggle = { open = !open },
        onStop = {}
    )
}

/** Время сообщения и скорость ответа: «18:42 · 142 ток · 8,4 с · 17 ток/с». */
@Composable
private fun MessageMetaLine(message: ChatMessage) {
    val text = com.example.hellocompose.chat.MessageMeta.line(message)
    if (text.isBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFamily),
        color = if (OcTheme.colors.isDark) OcTheme.colors.textFaint else OcTheme.colors.textMuted,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
    )
}

@Composable
private fun AgentRunSummary(
    steps: List<AgentRunner.Step>,
    running: Boolean,
    status: String,
    open: Boolean,
    onToggle: () -> Unit,
    onStop: () -> Unit
) {
    val toolSteps = steps.filter { it.kind == AgentRunner.Step.Kind.TOOL }
    val visibleSteps = steps.filter {
        it.kind == AgentRunner.Step.Kind.TOOL ||
            it.kind == AgentRunner.Step.Kind.PLAN ||
            it.kind == AgentRunner.Step.Kind.SYSTEM
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !running && visibleSteps.isNotEmpty()) { onToggle() }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (running) {
                ShimmerText("Работает")
                if (toolSteps.isNotEmpty()) {
                    Text(
                        " · ${toolSteps.size} ${pluralSteps(toolSteps.size)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    summaryText(status, toolSteps),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.weight(1f))
            if (running) {
                TextButton(onClick = onStop, modifier = Modifier.testTag("agent_stop")) {
                    Text("Стоп")
                }
            } else if (visibleSteps.isNotEmpty()) {
                Text(
                    if (open) "▾" else "▸",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (running || open) {
            visibleSteps.forEach { step -> AgentStepRow(step) }
        }
    }
}

@Composable
private fun AgentStepRow(step: AgentRunner.Step) {
    val thought = step.kind == AgentRunner.Step.Kind.PLAN
    val command = if (thought) step.detail else stepCommand(step)

    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            if (thought) "Мысль" else toolLabel(step.title),
            style = MaterialTheme.typography.labelSmall,
            color = if (step.ok) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(end = 10.dp)
        )
        Column(Modifier.weight(1f)) {
            if (command.isNotBlank()) {
                Text(
                    command,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!thought && step.args.isNotBlank() && step.detail.isNotBlank()) {
                Text(
                    "→ ${step.detail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (step.links.isNotEmpty()) {
                val uriHandler = LocalUriHandler.current
                Column(Modifier.padding(top = 2.dp)) {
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
        if (step.durationMs > 0) {
            Text(
                formatDuration(step.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

/** Переливающийся индикатор работы внизу диалога. */
@Composable
private fun ShimmerText(text: String) {
    val transition = rememberInfiniteTransition(label = "agent_shimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "agent_shimmer_progress"
    )
    val base = MaterialTheme.colorScheme.onSurfaceVariant
    val highlight = MaterialTheme.colorScheme.onSurface

    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = base,
        modifier = Modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val band = size.width * 0.7f
                val center = size.width * progress
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, highlight, Color.Transparent),
                        start = Offset(center - band / 2f, 0f),
                        end = Offset(center + band / 2f, size.height)
                    ),
                    blendMode = BlendMode.SrcAtop
                )
            }
    )
}

private fun summaryText(status: String, tools: List<AgentRunner.Step>): String {
    val count = tools.size
    return when {
        status == AgentTrace.STATUS_CANCELLED -> "Остановлено · $count ${pluralSteps(count)}"
        status == AgentTrace.STATUS_BUDGET -> "Лимит шагов · $count ${pluralSteps(count)}"
        status == AgentTrace.STATUS_FAILED -> "Ошибка · $count ${pluralSteps(count)}"
        count > 0 -> "Использовано $count ${pluralSteps(count)}"
        else -> "Использовано 1 мысль"
    }
}

private fun List<AgentRunner.Step>.toMessageSteps(): List<MessageStep> =
    filter {
        it.kind == AgentRunner.Step.Kind.TOOL ||
            it.kind == AgentRunner.Step.Kind.PLAN ||
            it.kind == AgentRunner.Step.Kind.SYSTEM
    }.map {
        MessageStep(
            kind = it.kind.name,
            title = it.title,
            detail = it.detail,
            args = it.args,
            durationMs = it.durationMs,
            ok = it.ok,
            links = it.links
        )
    }

private fun MessageStep.toAgentStep(): AgentRunner.Step = AgentRunner.Step(
    index = 0,
    kind = runCatching { AgentRunner.Step.Kind.valueOf(kind) }
        .getOrDefault(AgentRunner.Step.Kind.TOOL),
    title = title,
    detail = detail,
    args = args,
    durationMs = durationMs,
    ok = ok,
    links = links
)

private fun pluralSteps(n: Int): String = when {
    n % 10 == 1 && n % 100 != 11 -> "шаг"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "шага"
    else -> "шагов"
}

private fun formatDuration(ms: Long): String =
    if (ms < 1_000) "<1 с" else "${(ms / 1_000f).roundToInt()} с"

/** Человеческая команда шага вместо сырого JSON. */
private fun profileApprovalText(tool: String, raw: String): String {
    if (tool == "reset_agent_profile") {
        return "Вернуть заводские настройки поведения: «вы», полный ответ, " +
            "HTML для сводок всегда, уточнения только критичные, без примеров."
    }
    val o = runCatching { JSONObject(raw) }.getOrNull() ?: return raw
    val lines = buildList {
        o.optString("address").takeIf { it.isNotBlank() }?.let {
            add("Обращение: " + if (it == "ty") "на «ты»" else "на «вы»")
        }
        o.optString("answerLength").takeIf { it.isNotBlank() }?.let {
            add("Длина ответа: " + if (it == "short") "краткая" else "полная")
        }
        o.optString("htmlSummaries").takeIf { it.isNotBlank() }?.let {
            add("HTML для сводок: " + when (it) {
                "off" -> "выключить"
                "on_request" -> "только по просьбе"
                else -> "всегда"
            })
        }
        o.optString("clarify").takeIf { it.isNotBlank() }?.let {
            add("Уточнения: " + when (it) {
                "always" -> "всегда"
                "never" -> "не спрашивать"
                else -> "только критичные"
            })
        }
        if (o.has("useExamples")) {
            add("Примеры в промпте: " + if (o.optBoolean("useExamples")) "вкл" else "выкл")
        }
        o.optString("extraInstructions").takeIf { it.isNotBlank() }?.let {
            add("Доп. инструкции: ${it.take(200)}")
        }
    }
    val reason = o.optString("reason").trim()
    return buildString {
        append("Агент предлагает изменить настройки:\n")
        if (lines.isEmpty()) append(raw) else append(lines.joinToString("\n"))
        if (reason.isNotBlank()) append("\n\nПричина: $reason")
        append("\n\nПравила безопасности и права инструментов останутся прежними.")
    }
}

private fun stepCommand(step: AgentRunner.Step): String {
    if (step.args.isBlank()) return step.detail
    val obj = runCatching { JSONObject(step.args) }.getOrNull() ?: return step.args
    val text = obj.optString("text")
    val name = obj.optString("name")
    return when (step.title) {
        "add_task", "add_note", "complete_task", "remember_fact", "forget_fact" ->
            text.ifBlank { step.args }
        "speak" -> text.ifBlank { step.detail }
        "write_file", "read_file" -> name.ifBlank { step.args }
        "open_app" -> name.ifBlank { step.args }
        "fetch_url", "open_url" -> obj.optString("url").ifBlank { step.args }
        "web_search" -> obj.optString("query").ifBlank { step.args }
        "search_history" -> obj.optString("query").ifBlank { step.args }
        "list_tasks", "list_notes", "list_files", "list_facts", "device_info" -> ""
        else -> step.args
    }
}

private fun toolLabel(name: String): String = when {
    name.startsWith("mcp__") -> name.substringAfterLast("__")
    name == "add_task" || name == "complete_task" -> "Задача"
    name == "add_note" -> "Заметка"
    name == "list_tasks" -> "Задачи"
    name == "list_notes" -> "Заметки"
    name == "write_file" || name == "read_file" -> "Файл"
    name == "list_files" -> "Файлы"
    name == "device_info" -> "Устройство"
    name == "remember_fact" || name == "list_facts" || name == "forget_fact" -> "Память"
    name == "search_history" -> "История"
    name == "list_events" || name == "create_event" -> "Календарь"
    name == "search_contacts" -> "Контакты"
    name == "call_contact" -> "Звонок"
    name == "send_sms" -> "SMS"
    name == "fetch_url" -> "Страница"
    name == "web_search" -> "Поиск"
    name == "open_app" -> "Приложение"
    name == "open_url" -> "Ссылка"
    name == "set_alarm" -> "Будильник"
    name == "set_volume" -> "Громкость"
    name == "share_text" -> "Поделиться"
    name == "copy_clipboard" -> "Буфер"
    name == "media_control" -> "Медиа"
    name == "speak" -> "Озвучка"
    else -> name
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SendButton(
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(
                if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
            .testTag("chat_send"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "→",
            style = MaterialTheme.typography.titleLarge,
            color = if (enabled) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LiveAnswerBubble(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            "Друг",
            style = MaterialTheme.typography.labelSmall,
            color = OcTheme.colors.textFaint
        )
        MarkdownText(text, modifier = Modifier.fillMaxWidth())
        Text(
            "▍",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    onLongPress: () -> Unit,
    speaking: Boolean = false,
    onSpeak: (() -> Unit)? = null,
    htmlNetwork: Boolean = false,
    htmlScripts: Boolean = true
) {
    val context = LocalContext.current
    val colors = OcTheme.colors
    val isUser = message.role == "user"
    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        if (message.text.isNotBlank()) {
            MarkdownText(message.text, modifier = Modifier.fillMaxWidth())
        }
        message.imagePath?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "📎 ${it.substringAfterLast('/')}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { shareAttachment(context, it) }) {
                    Text("Переслать")
                }
            }
        }
        if (message.documentName.isNotBlank()) {
            Text(
                "📄 ${message.documentName}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textAccent
            )
        }
        if (message.htmlPath != null) {
            HtmlCard(message, htmlNetwork = htmlNetwork, htmlScripts = htmlScripts)
        }
        if (!isUser && onSpeak != null && message.text.isNotBlank()) {
            TextButton(
                onClick = onSpeak,
                modifier = Modifier.testTag("message_speak_${message.ts}")
            ) {
                Text(
                    if (speaking) "⏹ Остановить" else "🔊 Озвучить",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (isUser) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress),
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.userBubbleBg
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Вы",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.userBubbleText.copy(alpha = 0.7f)
                    )
                    body()
                    val time = com.example.hellocompose.chat.MessageMeta.time(message.ts)
                    if (time.isNotBlank()) {
                        Text(
                            time,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.userBubbleText.copy(alpha = 0.7f),
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = {}, onLongClick = onLongPress)
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "Друг",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textFaint
            )
            body()
        }
    }
}

/**
 * HTML-карточка агента. JavaScript разрешён для интерактивности, но страница
 * заперта в WebView: CSP, без сети, файлов, навигации и моста в приложение.
 */
@Composable
private fun HtmlCard(
    message: ChatMessage,
    htmlNetwork: Boolean,
    htmlScripts: Boolean
) {
    val context = LocalContext.current
    val path = message.htmlPath ?: return
    var html by remember(path) { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(path) {
        html = withContext(Dispatchers.IO) { HtmlArtifacts.read(context, path) }
    }

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = String.format(
        Locale.US,
        "#%06X",
        MaterialTheme.colorScheme.primary.toArgb() and 0xFFFFFF
    )
    val rendered = remember(html, dark, accent, htmlNetwork) {
        html?.let { HtmlArtifacts.withBaseStyle(it, dark, accent, allowNetwork = htmlNetwork) }
    }
    val title = message.htmlTitle.ifBlank { "HTML" }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { expanded = true },
                    enabled = rendered != null,
                    modifier = Modifier.testTag("html_fullscreen")
                ) { Text("Развернуть") }
            }
            Divider()
            if (rendered == null) {
                Text(
                    "HTML недоступен",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            } else {
                HtmlWebView(
                    html = rendered,
                    allowNetwork = htmlNetwork,
                    allowScripts = htmlScripts,
                    modifier = Modifier.fillMaxWidth().height(360.dp)
                )
            }
        }
    }

    if (expanded && rendered != null) {
        HtmlFullscreenDialog(
            title = title,
            html = rendered,
            allowNetwork = htmlNetwork,
            allowScripts = htmlScripts,
            onDismiss = { expanded = false }
        )
    }
}

@Composable
private fun HtmlFullscreenDialog(
    title: String,
    html: String,
    allowNetwork: Boolean,
    allowScripts: Boolean,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) { Text("Закрыть") }
                }
                Divider()
                HtmlWebView(
                    html = html,
                    allowNetwork = allowNetwork,
                    allowScripts = allowScripts,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HtmlWebView(
    html: String,
    allowNetwork: Boolean,
    allowScripts: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = allowScripts
            settings.domStorageEnabled = true
            settings.databaseEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = !allowNetwork
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.setGeolocationEnabled(false)
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            if (Build.VERSION.SDK_INT >= 21) {
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            isVerticalScrollBarEnabled = true
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setDownloadListener { _, _, _, _, _ -> }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean = true

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    url: String?
                ): Boolean = true
            }
        }
    }
    DisposableEffect(webView) {
        onDispose { webView.destroy() }
    }
    AndroidView(
        factory = { webView },
        update = { view ->
            view.settings.javaScriptEnabled = allowScripts
            view.settings.blockNetworkLoads = !allowNetwork
            val tag = "$allowNetwork|$allowScripts|$html"
            if (view.tag != tag) {
                view.tag = tag
                view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        modifier = modifier
    )
}

@Composable
private fun ToolsDialog(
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
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                Text(
                    "Категорию можно включить целиком или настроить каждый инструмент: " +
                        "Выкл · Спросить · Да.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            ToolPolicy.setCategory(SkillRegistry.names().toList(), "allow")
                            CustomToolStore.all().forEach { ToolPolicy.set(it.name, "allow") }
                            onSave(ToolPolicy.toJson())
                        }
                    ) { Text("Разрешить все") }
                    TextButton(
                        onClick = {
                            ToolPolicy.setCategory(SkillRegistry.names().toList(), "ask")
                            ToolPolicy.set("speak", "allow")
                            CustomToolStore.all().forEach { ToolPolicy.set(it.name, "ask") }
                            onSave(ToolPolicy.toJson())
                        }
                    ) { Text("Спросить всё") }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(top = 8.dp)
                ) {
                    grouped.forEach { (category, list) ->
                        item(key = "category_$category") {
                            val allAllowed = remember(revision, category, list) {
                                list.all { ToolPolicy.mode(it.name) == "allow" }
                            }
                            val open = expanded[category] == true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expanded[category] = !open }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (open) "▾" else "▸",
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Text(
                                    category,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${list.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Switch(
                                    checked = allAllowed,
                                    onCheckedChange = { on ->
                                        ToolPolicy.setCategory(
                                            list.map { it.name },
                                            if (on) "allow" else "off"
                                        )
                                        onSave(ToolPolicy.toJson())
                                    }
                                )
                            }
                        }
                        if (expanded[category] == true) {
                            items(list, key = { it.name }) { skill ->
                                ToolPermissionRow(
                                    name = skill.name,
                                    description = skill.description,
                                    revision = revision
                                ) { onSave(ToolPolicy.toJson()) }
                            }
                        }
                    }

                    if (mcpServers.isNotBlank()) {
                        item(key = "mcp_category") {
                            val allAllowed = mcpTools.isNotEmpty() &&
                                mcpTools.all { ToolPolicy.mode(it.alias) == "allow" }
                            val open = expanded["MCP"] == true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expanded["MCP"] = !open }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (open) "▾" else "▸",
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Text(
                                    "MCP",
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { mcpReload += 1 }) {
                                    Text(if (mcpLoading) "…" else "↻")
                                }
                                Text(
                                    if (mcpLoading) "…" else "${mcpTools.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Switch(
                                    checked = allAllowed,
                                    enabled = mcpTools.isNotEmpty() && !mcpLoading,
                                    onCheckedChange = { on ->
                                        ToolPolicy.setCategory(
                                            mcpTools.map { it.alias },
                                            if (on) "allow" else "off"
                                        )
                                        onSave(ToolPolicy.toJson())
                                    }
                                )
                            }
                        }
                        if (expanded["MCP"] == true) {
                            if (mcpLoading) {
                                item(key = "mcp_loading") {
                                    Text(
                                        "Подключаю MCP-серверы…",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                            if (mcpError.isNotBlank()) {
                                item(key = "mcp_error") {
                                    Text(
                                        "Ошибка MCP: $mcpError",
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            mcpServersStatus.forEach { server ->
                                item(key = "mcp_server_${server.url}") {
                                    McpServerRow(server)
                                }
                                items(
                                    mcpTools.filter { it.serverUrl == server.url },
                                    key = { it.alias }
                                ) { tool ->
                                    ToolPermissionRow(
                                        name = tool.name,
                                        description = tool.description,
                                        revision = revision,
                                        policyKey = tool.alias
                                    ) { onSave(ToolPolicy.toJson()) }
                                }
                            }
                            if (!mcpLoading && mcpTools.isEmpty() && mcpError.isBlank()) {
                                item(key = "mcp_empty") {
                                    Text(
                                        "Серверы подключены, но инструментов нет.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "mcp_hint") {
                            Text(
                                "MCP-серверы добавляются в Настройки → Навыки и MCP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun McpServerRow(server: McpClient.ServerStatus) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            server.url.removePrefix("https://").removePrefix("http://").take(48),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            if (server.error != null) "Ошибка: ${server.error.take(140)}"
            else "Инструментов: ${server.toolCount}",
            style = MaterialTheme.typography.bodySmall,
            color = if (server.error != null) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ToolPermissionRow(
    name: String,
    description: String,
    revision: Int,
    policyKey: String = name,
    onChanged: () -> Unit
) {
    val current = remember(revision, policyKey) { ToolPolicy.mode(policyKey) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(name, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2
        )
        OcSegmented(
            options = listOf("off" to "Выкл", "ask" to "Спросить", "allow" to "Да"),
            selected = current,
            onSelect = {
                ToolPolicy.set(policyKey, it)
                onChanged()
            },
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/** Баннер «запуск прерван»: продолжить или скрыть. */
@Composable
private fun RecoveredRunCard(
    pending: PendingRun,
    onContinue: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("recovered_run_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Запуск прерван",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                pending.goal.ifBlank { "Без цели" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Приложение закрылось во время работы. Можно продолжить с того же места.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onContinue) { Text("Продолжить") }
                TextButton(onClick = onDismiss) { Text("Скрыть") }
            }
        }
    }
}
