package com.example.hellocompose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.ui.OnboardingScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsProviderLoadModelsButton() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                OnboardingScreen(
                    settings = JarvisSettings(),
                    installedModelIds = emptySet(),
                    downloadProgress = null,
                    onSave = {},
                    onSkip = {},
                    onDownloadModel = {},
                    onPreviewVoice = {}
                )
            }
        }
        composeRule.onNodeWithText("Загрузить модели").assertIsDisplayed()
        composeRule.onNodeWithText("Base URL").assertIsDisplayed()
    }
}
