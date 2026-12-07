package com.example.hellocompose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.ui.TriggersScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TriggersScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsRulesQuietHoursAndPlaces() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                TriggersScreen(
                    settings = JarvisSettings(triggersEnabled = true),
                    onSettingsChange = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("Триггеры").assertIsDisplayed()
        composeRule.onNodeWithText("ПРАВИЛА").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("GPS: рядом с местом")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Bluetooth: подключение")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("В машине")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("triggers_list").performScrollToNode(hasText("МЕСТА"))
        composeRule.onNodeWithText("МЕСТА")
            .assertIsDisplayed()
    }
}
