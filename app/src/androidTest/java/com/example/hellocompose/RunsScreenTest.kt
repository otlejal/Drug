package com.example.hellocompose

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.runs.RunRecord
import com.example.hellocompose.runs.RunRepository
import com.example.hellocompose.ui.RunsScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RunsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private var runId = ""

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        RunRepository.init(context)
        val run = RunRecord(
            goal = "UI-тест запуска",
            answer = "Ответ для UI-теста",
            status = "DONE",
            startedAt = System.currentTimeMillis() - 2_000,
            finishedAt = System.currentTimeMillis(),
            model = "deepseek-chat",
            provider = "DeepSeek",
            steps = emptyList()
        )
        runId = run.id
        RunRepository.record(run)
    }

    @After
    fun tearDown() {
        if (runId.isNotBlank()) RunRepository.remove(runId)
    }

    @Test
    fun showsRunAndClearDialog() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                RunsScreen(
                    settings = JarvisSettings(),
                    onBack = {},
                    onOpenChat = {},
                    onOpenNotes = {},
                    onOpenSettings = {},
                    onOpenSchedules = {}
                )
            }
        }

        composeRule.onNodeWithText("Запуски").assertIsDisplayed()
        composeRule.onNodeWithText("UI-тест запуска").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("run_$runId").performClick()
        composeRule.onNodeWithText("Ответ для UI-теста").assertIsDisplayed()

        composeRule.onNodeWithText("Очистить журнал").performScrollTo().performClick()
        composeRule.onNodeWithText("Очистить журнал?").assertIsDisplayed()
        composeRule.onNodeWithText("Отмена").performClick()
    }
}
