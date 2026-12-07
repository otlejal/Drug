package com.example.hellocompose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.ui.NotesScreen
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotesEditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val taskText = "задача для редактирования"
    private val noteTitle = "заметка для редактирования"

    @Before
    fun setUp() {
        NotesRepository.init(context)
        NotesRepository.addTask(taskText)
        NotesRepository.addNote("$noteTitle\nстарый текст заметки")
    }

    @After
    fun tearDown() {
        NotesRepository.tasks.value
            .filter { it.text == taskText || it.text == "задача изменена" }
            .forEach { NotesRepository.deleteTask(it.id) }
        NotesRepository.notes.value
            .filter { it.title == noteTitle || it.title == "заметка изменена" }
            .forEach { NotesRepository.deleteNote(it.id) }
    }

    private fun render() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                NotesScreen(onBack = {})
            }
        }
    }

    @Test
    fun longPressEditsTask() {
        render()
        composeRule.onNodeWithText(taskText).performTouchInput { longClick() }
        composeRule.onNodeWithText("Изменить задачу").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_task_text").performTextReplacement("задача изменена")
        composeRule.onNodeWithText("Сохранить").performClick()
        composeRule.onNodeWithText("задача изменена").assertIsDisplayed()
    }

    @Test
    fun longPressEditsNote() {
        render()
        // Заметка на второй странице.
        composeRule.onNodeWithTag("notes_pager").performTouchInput { swipeLeft() }
        composeRule.onNodeWithText(noteTitle).performTouchInput { longClick() }
        composeRule.onNodeWithText("Изменить заметку").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_note_text")
            .performTextReplacement("заметка изменена\nновый текст")
        composeRule.onNodeWithText("Сохранить").performClick()
        composeRule.onNodeWithText("заметка изменена").assertIsDisplayed()
    }
}
