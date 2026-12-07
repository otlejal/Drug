package com.example.hellocompose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.chat.Branch
import com.example.hellocompose.ui.JarvisDrawerContent
import com.example.hellocompose.ui.theme.JarvisTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JarvisDrawerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val branches = listOf(
        Branch("alpha", "Альфа", createdAt = 0L, messages = emptyList()),
        Branch("beta", "Бета", createdAt = 0L, messages = emptyList())
    )

    @Test
    fun showsActionsAndBranches() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                JarvisDrawerContent(
                    branches = branches,
                    selectedId = "alpha",
                    search = "",
                    onSearchChange = {},
                    onOpenSettings = {},
                    onOpenNotes = {},
                    onOpenSchedules = {},
                    onNewBranch = {},
                    onSelectBranch = {},
                    onDeleteBranch = {}
                )
            }
        }

        composeRule.onNodeWithText("ДРУГ").assertIsDisplayed()
        composeRule.onNodeWithText("Заметки и задачи").assertIsDisplayed()
        composeRule.onNodeWithText("Расписание агента").assertIsDisplayed()
        composeRule.onNodeWithTag("new_branch").assertIsDisplayed()
        composeRule.onNodeWithText("Альфа").assertIsDisplayed()
        composeRule.onNodeWithText("Бета").assertIsDisplayed()
    }

    @Test
    fun filtersBranchesBySearch() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                JarvisDrawerContent(
                    branches = branches,
                    selectedId = null,
                    search = "Альфа",
                    onSearchChange = {},
                    onOpenSettings = {},
                    onOpenNotes = {},
                    onOpenSchedules = {},
                    onNewBranch = {},
                    onSelectBranch = {},
                    onDeleteBranch = {}
                )
            }
        }

        assertTrue(
            "Бета не должна попадать в отфильтрованный список",
            composeRule.onAllNodesWithText("Бета").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun newBranchButtonIsClickable() {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                JarvisDrawerContent(
                    branches = emptyList(),
                    selectedId = null,
                    search = "",
                    onSearchChange = {},
                    onOpenSettings = {},
                    onOpenNotes = {},
                    onOpenSchedules = {},
                    onNewBranch = {},
                    onSelectBranch = {},
                    onDeleteBranch = {}
                )
            }
        }

        composeRule.onNodeWithTag("new_branch").assertHasClickAction()
    }
}
