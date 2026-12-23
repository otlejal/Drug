package com.example.hellocompose

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.chat.ChatDrafts
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.chat.HtmlArtifacts
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.ui.ChatShell
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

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

        composeRule.onNodeWithTag("html_share").assertIsDisplayed()
        composeRule.onNodeWithTag("html_fullscreen").performClick()
        composeRule.onNodeWithTag("html_share_fullscreen").assertIsDisplayed()
        composeRule.onNodeWithText("Закрыть").assertIsDisplayed().performClick()
    }

    @Test
    fun htmlArtifactIsShareableViaFileProvider() {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.files",
            File(context.filesDir, htmlPath)
        )
        assertTrue(uri.toString().startsWith("content://"))
        assertTrue(uri.toString().contains("/html/"))
    }

    @Test
    fun autoExpandsHtmlWhenAgentRequests() {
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

        ChatRepository.addMessage(
            branchId,
            "assistant",
            "Открываю виджет",
            autoTitle = false,
            htmlPath = htmlPath,
            htmlTitle = "Авто-карточка",
            htmlExpanded = true
        )

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Закрыть").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Закрыть").assertIsDisplayed().performClick()
    }

    @Test
    fun showsAnswerSpeedAndTokens() {
        ChatRepository.addMessage(
            branchId,
            "assistant",
            "Ответ со статистикой",
            autoTitle = false,
            completionTokens = 142,
            generationMs = 8_400
        )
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

        composeRule.onNodeWithText("142 ток", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("8,4 с", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("17 ток/с", substring = true).assertIsDisplayed()
    }

    @Test
    fun capturesMessageMetaScreenshot() {
        val shotBranch = ChatRepository.createBranch("добавь задачу заехать бабушке")
        try {
            ChatRepository.addMessage(
                shotBranch.id,
                "user",
                "добавь задачу заехать бабушке",
                autoTitle = false
            )
            ChatRepository.addMessage(
                shotBranch.id,
                "assistant",
                "Готово. Задача добавлена в список дел:\n\n" +
                    "Заехать к бабушке — без срока\n\n" +
                    "Срок не указал, чтобы не придумывать дату за вас.",
                autoTitle = false,
                completionTokens = 142,
                generationMs = 8_400
            )
            ChatRepository.activeBranchId.value = shotBranch.id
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
            composeRule.waitForIdle()

            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val file = File(context.getExternalFilesDir(null), "chat-meta.png")
            FileOutputStream(file).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            assertTrue(bitmap.width > 0 && file.length() > 0)
        } finally {
            ChatRepository.activeBranchId.value = branchId
            ChatRepository.deleteBranch(shotBranch.id)
        }
    }
}
