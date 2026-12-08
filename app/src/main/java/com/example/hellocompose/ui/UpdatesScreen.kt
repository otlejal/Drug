package com.example.hellocompose.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hellocompose.update.UpdateInstaller
import com.example.hellocompose.update.UpdateUiState
import com.example.hellocompose.update.Updater
import com.example.hellocompose.ui.components.OcBadge
import com.example.hellocompose.ui.components.OcCard
import com.example.hellocompose.ui.components.OcDivider
import com.example.hellocompose.ui.components.OcSwitchRow
import com.example.hellocompose.ui.components.OcTopBar
import com.example.hellocompose.ui.theme.OcSpacing
import com.example.hellocompose.ui.theme.OcTheme
import java.util.Locale

/**
 * Экран «Обновления»: версия, авто-проверка, загрузка APK с GitHub и запуск
 * системного установщика. Молчаливая установка без root в Android невозможна,
 * поэтому последний шаг всегда подтверждает пользователь.
 */
@Composable
fun UpdatesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var installAllowed by remember { mutableStateOf(UpdateInstaller.canInstall(context)) }

    LaunchedEffect(Unit) { Updater.init(context) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        installAllowed = UpdateInstaller.canInstall(context)
    }

    val state by Updater.state.collectAsStateWithLifecycle()
    UpdatesContent(
        state = state,
        installAllowed = installAllowed,
        onBack = onBack,
        onCheck = { Updater.check(context, manual = true) },
        onDownload = { Updater.download(context) },
        onInstall = { Updater.install(context) },
        onAutoCheck = { Updater.setAutoCheck(context, it) },
        onAutoDownload = { Updater.setAutoDownload(context, it) },
        onOpenPermission = { UpdateInstaller.openInstallPermission(context) }
    )
}

/** Stateless-версия для Compose-тестов. */
@Composable
fun UpdatesContent(
    state: UpdateUiState,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onAutoCheck: (Boolean) -> Unit,
    onAutoDownload: (Boolean) -> Unit,
    onOpenPermission: () -> Unit,
    installAllowed: Boolean = true
) {
    val colors = OcTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        OcTopBar(
            title = "Обновления",
            subtitle = "Версия ${state.currentVersionName}",
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(OcSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(OcSpacing.md)
        ) {
            OcCard {
                Column(
                    Modifier.padding(OcSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        "Установлено",
                        fontSize = 11.5.sp,
                        color = colors.textMuted
                    )
                    Text(
                        state.currentVersionName.ifBlank { "—" },
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textBase
                    )
                    Text(
                        "Код сборки ${state.currentVersionCode} · обновления с GitHub",
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }
            }

            OcCard {
                Column {
                    OcSwitchRow(
                        title = "Проверять автоматически",
                        subtitle = "При запуске и раз в 12 часов",
                        checked = state.autoCheck,
                        onCheckedChange = onAutoCheck,
                        modifier = Modifier.testTag("updates_auto_check")
                    )
                    OcDivider()
                    OcSwitchRow(
                        title = "Скачивать сразу",
                        subtitle = "В фоне, без установки",
                        checked = state.autoDownload,
                        onCheckedChange = onAutoDownload,
                        modifier = Modifier.testTag("updates_auto_download")
                    )
                }
            }

            UpdateStatusCard(
                state = state,
                onCheck = onCheck,
                onDownload = onDownload,
                onInstall = onInstall
            )

            if (!installAllowed) {
                OcCard {
                    Column(
                        Modifier.padding(OcSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
                    ) {
                        Text(
                            "Установка из «Друга»",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textBase
                        )
                        Text(
                            "Android просит разрешить установку APK из этого приложения. " +
                                "Без этого шага системный установщик не откроется.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = colors.textMuted
                        )
                        Button(
                            onClick = onOpenPermission,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("updates_permission")
                        ) {
                            Text("Разрешить установку")
                        }
                    }
                }
            }

            Text(
                "Файл скачивается только с GitHub по HTTPS и проверяется по SHA-256. " +
                    "Подпись новой сборки должна совпадать с установленной.",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = colors.textFaint,
                modifier = Modifier.padding(horizontal = OcSpacing.xs)
            )
        }
    }
}

@Composable
private fun UpdateStatusCard(
    state: UpdateUiState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit
) {
    val colors = OcTheme.colors
    OcCard {
        Column(
            Modifier.padding(OcSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(OcSpacing.sm)
        ) {
            val info = state.available
            when {
                state.checking -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            "Проверяю обновления…",
                            fontSize = 14.5.sp,
                            color = colors.textBase
                        )
                    }
                }

                info == null -> {
                    Text(
                        if (state.status.isBlank()) {
                            "Проверьте, есть ли новая версия."
                        } else {
                            state.status
                        },
                        fontSize = 14.5.sp,
                        lineHeight = 19.sp,
                        color = colors.textBase
                    )
                    if (state.error.isNotBlank()) {
                        Text(
                            state.error,
                            fontSize = 12.sp,
                            color = colors.danger
                        )
                    }
                    Button(
                        onClick = onCheck,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("updates_check")
                    ) {
                        Text("Проверить обновление")
                    }
                }

                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(OcSpacing.sm)
                    ) {
                        Text(
                            "Доступно ${info.versionName}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textBase,
                            modifier = Modifier.weight(1f)
                        )
                        OcBadge("новое", color = colors.bgAccent)
                    }
                    Text(
                        "${formatSize(info.sizeBytes)} · ${state.currentVersionName} → ${info.versionName}",
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                    if (info.notes.isNotBlank()) {
                        Text(
                            info.notes,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = colors.textBase
                        )
                    }
                    if (state.downloading) {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("updates_progress"),
                            color = colors.bgAccent,
                            trackColor = colors.layer02
                        )
                        Text(
                            "Скачиваю… ${(state.progress * 100).toInt()}%",
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }
                    if (state.error.isNotBlank()) {
                        Text(
                            state.error,
                            fontSize = 12.sp,
                            color = colors.danger
                        )
                    }
                    if (state.readyToInstall) {
                        Button(
                            onClick = onInstall,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("updates_install")
                        ) {
                            Text("Установить")
                        }
                    } else {
                        Button(
                            onClick = onDownload,
                            enabled = !state.downloading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("updates_download")
                        ) {
                            Text(if (state.downloading) "Скачиваю…" else "Скачать обновление")
                        }
                    }
                    TextButton(
                        onClick = onCheck,
                        enabled = !state.downloading,
                        modifier = Modifier.testTag("updates_check_again")
                    ) {
                        Text("Проверить снова")
                    }
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "—"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f МБ", mb).replace('.', ',')
}
