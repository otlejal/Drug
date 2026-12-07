package com.example.hellocompose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.ui.FilesScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FilesScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsSandboxAndPhoneSections() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                FilesScreen(onBack = {})
            }
        }
        composeRule.onNodeWithText("Файлы").assertIsDisplayed()
        composeRule.onNodeWithText("Песочница ИИ").assertIsDisplayed()
        composeRule.onNodeWithTag("files_list").performScrollToNode(hasText("ФАЙЛЫ ТЕЛЕФОНА"))
        composeRule.onNodeWithText("ФАЙЛЫ ТЕЛЕФОНА").assertIsDisplayed()
        composeRule.onNodeWithTag("files_list").performScrollToNode(hasTestTag("files_choose_folder"))
        composeRule.onNodeWithTag("files_choose_folder").assertIsDisplayed()
    }
}
