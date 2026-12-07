package com.example.hellocompose

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Настройки должны сохраняться сами, без кнопки «Сохранить». */
@RunWith(AndroidJUnit4::class)
class SettingsAutoSaveTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = SettingsRepository(context)

    @Before
    fun setUp() = runBlocking {
        repository.save(
            JarvisSettings(
                onboardingDone = true,
                apiKey = "sk-test",
                wakeWord = "джарвис"
            )
        )
    }

    @After
    fun tearDown() = runBlocking {
        repository.save(JarvisSettings(onboardingDone = true))
    }

    @Test
    fun wakeWordPersistsWithoutSaveButton() {
        composeRule.setContent { JarvisApp(repository) }
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithTag("open_drawer").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("open_drawer").performClick()
        composeRule.onNodeWithTag("open_settings").performClick()
        composeRule.onNodeWithText("Прослушивание").performScrollTo().performClick()
        composeRule.onNodeWithTag("wake_word")
            .performScrollTo()
            .performTextReplacement("робот")
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)

        val saved = runBlocking {
            withTimeout(5_000) {
                repository.settings.first { it.wakeWord == "робот" }
            }
        }
        assertEquals("робот", saved.wakeWord)
        composeRule.onNodeWithText("Сохранить").assertDoesNotExist()
    }
}
