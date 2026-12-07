package com.example.hellocompose

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.chat.ChatDrafts
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.chat.HtmlArtifacts
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.ui.ChatShell
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ChatUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private var branchId = ""
    private var htmlPath = ""

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        ChatRepository.init(context)
        ChatDrafts.init(context)
        val branch = ChatRepository.createBranch("Ветка UI-теста")
        branchId = branch.id
        ChatRepository.addMessage(branchId, "user", "Привет", autoTitle = false)
        val artifact = HtmlArtifacts.save(
            context,
            "<h1>Карточка</h1><p>Внутри HTML</p>",
            "Тестовая карточка"
        )
        htmlPath = artifact.path
        ChatRepository.addMessage(
            branchId,
            "assistant",
            "Вот карточка",
            autoTitle = false,
            htmlPath = artifact.path,
            htmlTitle = artifact.title
        )
        ChatDrafts.set(branchId, "Черновик UI-теста")
        ChatRepository.activeBranchId.value = branchId
    }

    @After
    fun tearDown() {
        ChatRepository.activeBranchId.value = null
        ChatDrafts.clear(branchId)
        ChatRepository.deleteBranch(branchId)
        if (htmlPath.isNotBlank()) {
            runCatching { File(context.filesDir, htmlPath).delete() }
        }
    }

    @Test
    fun showsHtmlCardFullscreenAndDraft() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                ChatShell(
                    settings = JarvisSettings(apiKey = "sk-test"),
                    onOpenSettings = {},
                    onOpenNotes = {},
                    onOpenSchedules = {},
                    onSaveToolModes = {}
                )
            }
        }

        composeRule.onAllNodesWithText("Ветка UI-теста")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Черновик UI-теста").assertIsDisplayed()
        composeRule.onNodeWithText("Тестовая карточка").assertIsDisplayed()

        composeRule.onNodeWithTag("html_fullscreen").performClick()
        composeRule.onNodeWithText("Закрыть").assertIsDisplayed().performClick()
    }
}
