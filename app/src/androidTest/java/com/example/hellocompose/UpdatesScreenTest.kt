package com.example.hellocompose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hellocompose.ui.UpdatesContent
import com.example.hellocompose.ui.theme.JarvisTheme
import com.example.hellocompose.update.UpdateInfo
import com.example.hellocompose.update.UpdateUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdatesScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val info = UpdateInfo(
        versionCode = 39,
        versionName = "3.27-drug",
        apkUrl = "https://github.com/otlejal/Drug/raw/main/dist/Drug-3.27-drug.apk",
        sha256 = "a".repeat(64),
        sizeBytes = 81_855_155L,
        notes = "Автообновление"
    )

    private fun show(state: UpdateUiState, installAllowed: Boolean = true) {
        composeRule.setContent {
            JarvisTheme(darkTheme = true) {
                UpdatesContent(
                    state = state,
                    onBack = {},
                    onCheck = {},
                    onDownload = {},
                    onInstall = {},
                    onAutoCheck = {},
                    onAutoDownload = {},
                    onOpenPermission = {},
                    installAllowed = installAllowed
                )
            }
        }
    }

    @Test
    fun showsVersionAndCheckButton() {
        show(
            UpdateUiState(
                currentVersionName = "3.26-drug",
                currentVersionCode = 38
            )
        )
        composeRule.onNodeWithText("Обновления").assertIsDisplayed()
        composeRule.onNodeWithText("3.26-drug").assertIsDisplayed()
        composeRule.onNodeWithTag("updates_check").assertIsDisplayed()
        composeRule.onNodeWithTag("updates_auto_check").assertIsDisplayed()
    }

    @Test
    fun offersDownloadForNewVersion() {
        show(
            UpdateUiState(
                currentVersionName = "3.26-drug",
                currentVersionCode = 38,
                available = info,
                status = "Доступно обновление 3.27-drug"
            )
        )
        composeRule.onNodeWithText("Доступно 3.27-drug").assertIsDisplayed()
        composeRule.onNodeWithTag("updates_download").assertIsDisplayed()
    }

    @Test
    fun offersInstallWhenDownloaded() {
        show(
            UpdateUiState(
                currentVersionName = "3.26-drug",
                currentVersionCode = 38,
                available = info,
                readyToInstall = true,
                progress = 1f
            )
        )
        composeRule.onNodeWithTag("updates_install").assertIsDisplayed()
    }

    @Test
    fun showsPermissionCardWhenUnknownSourcesDisabled() {
        show(
            UpdateUiState(
                currentVersionName = "3.26-drug",
                currentVersionCode = 38
            ),
            installAllowed = false
        )
        composeRule.onNodeWithTag("updates_permission").assertIsDisplayed()
    }
}
