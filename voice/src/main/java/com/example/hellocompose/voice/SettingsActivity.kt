package com.example.hellocompose.voice

import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Настройки движка: скачивание, удаление и прослушивание голосов.
 * Открывается из системных настроек TTS и из «Друга».
 */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(primary = Color(0xFF3B5CF6))
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    VoiceScreen()
                }
            }
        }
    }
}

@Composable
private fun VoiceScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { ModelStore(context) }

    var installed by remember { mutableStateOf(store.installed().map { it.id }.toSet()) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    fun refresh() {
        installed = store.installed().map { it.id }.toSet()
    }

    fun preview(model: VoiceModel) {
        error = ""
        busyId = model.id
        progress = 0
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val engine = VoiceEngine(store)
                    val audio = engine.synth(
                        model,
                        "Привет, я друг! Так звучит мой голос.",
                        1f
                    ) { false }
                    engine.release()
                    audio
                }
            }
            busyId = null
            val audio = result.getOrNull()
            if (audio == null) {
                error = "Не удалось синтезировать: ${result.exceptionOrNull()?.message ?: "модель не загрузилась"}"
                return@launch
            }
            val file = File(context.cacheDir, "voice-preview.wav")
            withContext(Dispatchers.IO) { Wav.write(file, audio.samples, audio.sampleRate) }
            runCatching {
                player?.release()
                val created = MediaPlayer()
                created.setDataSource(file.absolutePath)
                created.setOnPreparedListener { it.start() }
                created.prepareAsync()
                player = created
            }.onFailure { error = "Не удалось проиграть: ${it.message}" }
        }
    }

    fun download(model: VoiceModel) {
        error = ""
        busyId = model.id
        progress = 0
        scope.launch {
            val result = runCatching {
                store.install(model) { percent -> progress = percent }
            }
            busyId = null
            if (result.isSuccess) {
                refresh()
            } else {
                error = "Ошибка загрузки: ${result.exceptionOrNull()?.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Друг · Голос", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "Офлайн-синтез без интернета и без Google. Модели скачиваются один раз " +
                "и хранятся на телефоне; ненужные можно удалить.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Установлено голосов: ${installed.size}, занято ~${store.installedMb()} МБ.",
            style = MaterialTheme.typography.bodySmall
        )

        if (error.isNotBlank()) {
            Text(error, color = Color(0xFFB3261E), style = MaterialTheme.typography.bodySmall)
        }

        VoiceModels.ALL.forEach { model ->
            val isInstalled = model.id in installed
            val isBusy = busyId == model.id
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                model.name,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(model.details, style = MaterialTheme.typography.bodySmall)
                        }
                        if (isInstalled) {
                            Text("установлен", color = Color(0xFF1B7F3B), fontSize = 12.sp)
                        }
                    }
                    if (isBusy) {
                        if (progress > 0) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            CircularProgressIndicator(modifier = Modifier.width(24.dp))
                        }
                        Text(
                            if (progress > 0) "Загрузка: $progress%" else "Загрузка…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isInstalled) {
                                Button(onClick = { download(model) }) {
                                    Text("Скачать · ${model.approxMb} МБ")
                                }
                            } else {
                                OutlinedButton(onClick = { preview(model) }) {
                                    Text("Прослушать")
                                }
                                TextButton(onClick = {
                                    store.delete(model.id)
                                    refresh()
                                }) {
                                    Text("Удалить", color = Color(0xFFB3261E))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Как включить: «Друг» → Настройки → Голос → Движок синтеза → «Друг · Голос». " +
                "Или в системных настройках Android: Синтез речи → предпочитаемый движок.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Модели: Piper ru_RU (MIT), синтез sherpa-onnx. Качество зависит от записи: " +
                "это компактные модели для телефона, а не студийные нейросети.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF666666)
        )
    }
}
