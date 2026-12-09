package com.example.hellocompose

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.ui.theme.JarvisTheme
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.customtools.CustomToolStore
import com.example.hellocompose.memory.EntityRepository
import com.example.hellocompose.metrics.MetricsSnapshot
import com.example.hellocompose.service.JarvisPhase
import com.example.hellocompose.service.JarvisStatus
import com.example.hellocompose.speech.SpeechModels
import com.example.hellocompose.ui.JarvisScreen
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import org.json.JSONObject
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class JarvisScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        EntityRepository.clear()
        CustomToolStore.clear()
    }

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
        settings: JarvisSettings = JarvisSettings(apiKey = "sk-test"),
        onToggle: () -> Unit = {},
        onSettingsChange: (JarvisSettings) -> Unit = {}
    ) {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                JarvisScreen(
                    status = status,
                    metrics = metrics,
                    settings = settings,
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
                    onRefreshDevices = {}
                )
            }
        }
    }

    @Test
    fun showsTitleAndListeningState() {
        render()
        composeRule.onAllNodesWithText("ДРУГ")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Слушаю кодовое слово").assertIsDisplayed()
    }

    @Test
    fun showsSecuritySettings() {
        render()
        composeRule.onNodeWithText("Безопасность").performScrollTo().performClick()
        composeRule.onNodeWithText("Сетевые инструменты агента")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("HTML: загрузка из интернета")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Файлы телефона")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Защита от скриншотов")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun showsEncryptedBackupOption() {
        render()
        composeRule.onNodeWithText("Данные").performScrollTo().performClick()
        composeRule.onNodeWithText("Экспорт с паролем")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Импорт из файла")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun backupPasswordDialogValidates() {
        render()
        composeRule.onNodeWithText("Данные").performScrollTo().performClick()
        composeRule.onNodeWithText("Экспорт с паролем").performScrollTo().performClick()
        composeRule.onNodeWithText("Пароль для резервной копии").assertIsDisplayed()
        composeRule.onNodeWithText("Экспортировать").performClick()
        composeRule.onNodeWithText("Пароль должен быть не короче 8 символов")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Отмена").performClick()
    }

    @Test
    fun showsProactiveSettings() {
        render(settings = JarvisSettings(apiKey = "sk-test", proactiveEnabled = true))
        composeRule.onNodeWithText("Проактивность").performScrollTo().performClick()
        composeRule.onNodeWithText("Утренняя сводка").assertIsDisplayed()
        composeRule.onNodeWithText("Время сводки: 09:00").assertIsDisplayed()
        composeRule.onNodeWithText("Проверить сейчас")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun showsEveningDigestSettings() {
        render(settings = JarvisSettings(apiKey = "sk-test", eveningDigestEnabled = true))
        composeRule.onNodeWithText("Проактивность").performScrollTo().performClick()
        composeRule.onNodeWithText("Вечерний дайджест")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Время дайджеста: 20:00").assertIsDisplayed()
        composeRule.onNodeWithText("Проверить вечерний сейчас")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun showsEntityMemory() {
        EntityRepository.upsert("project", "Проект UI", "тестовый проект")
        render()
        composeRule.onNodeWithText("Память").performScrollTo().performClick()
        composeRule.onNodeWithText("Сущности").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("проект · Проект UI").assertIsDisplayed()
        composeRule.onNodeWithText("тестовый проект").assertIsDisplayed()
    }

    @Test
    fun changesWidgetTheme() {
        var changed: JarvisSettings? = null
        render(onSettingsChange = { changed = it })

        composeRule.onNodeWithText("Виджет").performScrollTo().performClick()
        composeRule.onNodeWithText("Тема виджетов «Друг» и «Задачи». Других настроек виджета нет.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("widget_theme_light").performClick()
        composeRule.runOnIdle {
            org.junit.Assert.assertEquals("light", changed?.widgetTheme)
        }
    }

    @Test
    fun showsBehaviorSettings() {
        render()
        composeRule.onNodeWithText("Поведение").performScrollTo().performClick()
        composeRule.onNodeWithText("Обращение").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Длина ответа").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Мастер-промпт")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun showsMetrics() {
        render()
        composeRule.onNodeWithText("Состояние").performClick()
        composeRule.onNodeWithText("42%").assertIsDisplayed()
        composeRule.onNodeWithText("CPU приложения").assertIsDisplayed()
        composeRule.onNodeWithText("31%").assertIsDisplayed()
        composeRule.onNodeWithText("GPU · MTK sysfs").assertIsDisplayed()
        composeRule.onNodeWithText("210 МБ").assertIsDisplayed()
        composeRule.onNodeWithText("PSS").assertIsDisplayed()
    }

    @Test
    fun toggleButtonInvokesCallback() {
        var clicked = false
        render(onToggle = { clicked = true })
        composeRule.onNodeWithText("Прослушивание").performClick()
        composeRule.onNodeWithTag("toggle")
            .performScrollTo()
            .performClick()
        assertTrue(clicked)
    }

    @Test
    fun modelListIsShown() {
        render()
        composeRule.onNodeWithText("Модель").performClick()
        composeRule.onNodeWithText("Русский · компактная")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Русский · полная")
            .performScrollTo()
            .assertIsDisplayed()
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
        composeRule.onNodeWithText("Состояние").performClick()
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
        composeRule.onNodeWithText("Состояние").performClick()
        composeRule.onNodeWithText("Вопрос: сколько времени").assertIsDisplayed()
        composeRule.onNodeWithText("Ответ: Сейчас три часа дня.").assertIsDisplayed()
    }

    @Test
    fun testAiButtonOnlyOnAiPage() {
        render()
        composeRule.onNodeWithText("Проверить ИИ").assertDoesNotExist()
        composeRule.onNodeWithText("ИИ").performClick()
        composeRule.onNodeWithText("Проверить ИИ")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun showsTriggerSettings() {
        render()
        composeRule.onNodeWithText("Проактивность").performClick()
        composeRule.onNodeWithText("Триггеры: задачи, календарь и места")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun warnsAboutShortWakePhrase() {
        render(settings = JarvisSettings(apiKey = "sk-test", wakeWord = "ух ты ж"))
        composeRule.onNodeWithText("Прослушивание").performClick()
        composeRule.onNodeWithText("Слишком много слов", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appliesCustomAccentHex() {
        var latest: JarvisSettings? = null
        render(onSettingsChange = { latest = it })
        composeRule.onNodeWithText("Оформление").performScrollTo().performClick()
        composeRule.onAllNodesWithTag("accent_hex").onFirst()
            .performScrollTo()
            .performTextInput("#123456")
        composeRule.waitForIdle()
        org.junit.Assert.assertEquals("#123456", latest?.accentDark)
    }

    @Test
    fun showsCustomToolsSection() {
        CustomToolStore.clear()
        val error = CustomToolStore.save(
            JSONObject()
                .put("name", "weather_demo")
                .put("description", "Демо-инструмент для проверки списка")
                .put(
                    "steps",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "add_note")
                            .put("text", "Погода: {{input}}")
                    )
                )
        )
        org.junit.Assert.assertNull(error)

        render()
        composeRule.onNodeWithText("Мои инструменты").performScrollTo().performClick()
        composeRule.onNodeWithText("weather_demo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("custom_tools_toggle").assertIsDisplayed()
    }

    @Test
    fun showsPythonSettings() {
        render(
            settings = JarvisSettings(
                apiKey = "sk-test",
                pythonEnabled = true,
                pythonAllowNetwork = true
            )
        )
        composeRule.onNodeWithText("Python").performScrollTo().performClick()
        composeRule.onNodeWithText("Встроенный Python").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("python_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("python_network_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("python_processes_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("python_all_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("python_timeout_limit").onFirst()
            .performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("python_code_limit").onFirst()
            .performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("python_output_limit").onFirst()
            .performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("python_error_limit").onFirst()
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("python_test").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun capturesSettingsScreenshot() {
        render()
        composeRule.waitForIdle()

        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val file = File(
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "settings.png"
        )
        FileOutputStream(file).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        assertTrue(bitmap.width > 0 && file.length() > 0)
    }
}
