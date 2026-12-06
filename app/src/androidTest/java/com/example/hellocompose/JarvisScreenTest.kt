package com.example.hellocompose

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.metrics.MetricsSnapshot
import com.example.hellocompose.service.JarvisPhase
import com.example.hellocompose.service.JarvisStatus
import com.example.hellocompose.speech.SpeechModels
import com.example.hellocompose.ui.JarvisScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JarvisScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val metrics = MetricsSnapshot(
        cpuAppPercent = 42.0,
        cpuDevicePercent = 8.0,
        cores = 8,
        pssMb = 210,
        heapMb = 45,
        threads = 23,
        gpuPercent = 31,
        gpuSource = "MTK sysfs"
    )

    private fun render(
        status: JarvisStatus = JarvisStatus(running = true, phase = JarvisPhase.LISTENING_WAKE),
        onToggle: () -> Unit = {},
        onSettingsChange: (JarvisSettings) -> Unit = {}
    ) {
        composeRule.setContent {
            MaterialTheme {
                JarvisScreen(
                    status = status,
                    metrics = metrics,
                    settings = JarvisSettings(apiKey = "sk-test"),
                    downloadProgress = null,
                    testResult = "",
                    models = SpeechModels.ALL,
                    installedModelIds = setOf(SpeechModels.DEFAULT_ID),
                    micOptions = emptyList(),
                    onToggle = onToggle,
                    onDownloadModel = {},
                    onOpenBattery = {},
                    onOpenOverlay = {},
                    onBecomeAssistant = {},
                    onBack = {},
                    onStopSpeaking = {},
                    voices = emptyList(),
                    onTestAi = {},
                    onSettingsChange = onSettingsChange,
                    onSave = {},
                    onRefreshDevices = {}
                )
            }
        }
    }

    @Test
    fun showsTitleAndListeningState() {
        render()
        composeRule.onNodeWithText("ДЖАРВИС").assertIsDisplayed()
        composeRule.onNodeWithText("Слушаю: скажи «Джарвис»").assertIsDisplayed()
    }

    @Test
    fun showsMetrics() {
        render()
        composeRule.onNodeWithText("CPU приложения: 42% (1 ядро = 100%, ядер 8)").assertIsDisplayed()
        composeRule.onNodeWithText("GPU: 31% (MTK sysfs)").assertIsDisplayed()
        composeRule.onNodeWithText("RAM: 210 МБ · heap 45 МБ · потоков 23").assertIsDisplayed()
    }

    @Test
    fun toggleButtonInvokesCallback() {
        var clicked = false
        render(onToggle = { clicked = true })
        composeRule.onNodeWithTag("toggle").performClick()
        assertTrue(clicked)
    }

    @Test
    fun modelListIsShown() {
        render()
        composeRule.onNodeWithText("Русский · компактная").assertIsDisplayed()
        composeRule.onNodeWithText("Русский · полная").assertIsDisplayed()
    }

    @Test
    fun errorIsVisible() {
        render(
            status = JarvisStatus(
                running = false,
                phase = JarvisPhase.ERROR,
                error = "Нет разрешения на микрофон"
            )
        )
        composeRule.onNodeWithText("Ошибка: Нет разрешения на микрофон").assertIsDisplayed()
    }

    @Test
    fun showsLastAnswer() {
        render(
            status = JarvisStatus(
                running = true,
                phase = JarvisPhase.LISTENING_WAKE,
                lastQuery = "сколько времени",
                lastAnswer = "Сейчас три часа дня."
            )
        )
        composeRule.onNodeWithText("Вопрос: сколько времени").assertIsDisplayed()
        composeRule.onNodeWithText("Ответ: Сейчас три часа дня.").assertIsDisplayed()
    }
}
