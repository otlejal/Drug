package com.example.hellocompose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.ui.SshServersScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SshScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsServersPageAndAddDialog() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                SshServersScreen(onBack = {})
            }
        }

        composeRule.onNodeWithText("SSH-серверы").assertIsDisplayed()
        composeRule.onNodeWithTag("ssh_add").performScrollTo().performClick()

        composeRule.onNodeWithText("Новый SSH-сервер").assertIsDisplayed()
        composeRule.onNodeWithTag("ssh_name").assertExists()
        composeRule.onNodeWithTag("ssh_host").assertExists()
        composeRule.onNodeWithTag("ssh_user").assertExists()
        composeRule.onNodeWithTag("ssh_password").assertExists()

        composeRule.onNodeWithText("Ключ").performClick()
        composeRule.onNodeWithTag("ssh_key").assertExists()
        composeRule.onNodeWithText("Ключ и пароль хранятся в Android Keystore и никогда не уходят в ИИ.")
            .assertExists()
    }
}
