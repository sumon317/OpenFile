package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.core.datastore.AppSettingsState
import com.example.core.update.AppUpdateUiState
import com.example.core.update.GitHubReleaseInfo
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreen_hubListsSeparatePagesAndSearchFiltersCleanly() {
        composeRule.setContent {
            SettingsScreen(
                settings = AppSettingsState(),
                storedVaultSecretsCount = 2,
                onThemeModeChange = {},
                onDynamicColorChange = {},
                onViewModeChange = {},
                onShowThumbnailsChange = {},
                onShowHiddenChange = {},
                onConfirmDeleteChange = {},
                onMoveToTrashChange = {},
                onVerifyChecksumChange = {},
                onClearPrivacyData = {},
                onMountSafFolder = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_APPEARANCE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_DISPLAY").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_PLAYER").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_FILES").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_PRIVACY").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_UPDATES_ABOUT").performScrollTo().assertIsDisplayed()

        // Search for vault -> shows Security & Privacy section inline, hides Appearance
        composeRule.onNodeWithTag("settings_screen").performScrollToIndex(0)
        composeRule.onNodeWithTag("settings_search_input").performTextInput("vault")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 encrypted credential(s) in Vault").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_hub_APPEARANCE").assertDoesNotExist()

        // Search for non-existent keyword -> empty state + clear button restores hub
        composeRule.onNodeWithTag("settings_search_input").performTextInput("zzzzzz")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No matching settings").assertIsDisplayed()
        composeRule.onNodeWithText("Clear Search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hub_APPEARANCE").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_subPagesNavigateCleanlyForThemePlayerAndPrivacyVault() {
        var currentSettings by mutableStateOf(AppSettingsState())
        var clearedVault: Boolean? = null

        composeRule.setContent {
            SettingsScreen(
                settings = currentSettings,
                storedVaultSecretsCount = 3,
                onThemeModeChange = { currentSettings = currentSettings.copy(themeMode = it) },
                onDynamicColorChange = { currentSettings = currentSettings.copy(useDynamicColor = it) },
                onViewModeChange = { currentSettings = currentSettings.copy(defaultViewMode = it) },
                onShowThumbnailsChange = { currentSettings = currentSettings.copy(showThumbnails = it) },
                onShowHiddenChange = { currentSettings = currentSettings.copy(showHiddenFiles = it) },
                onConfirmDeleteChange = { currentSettings = currentSettings.copy(confirmBeforeDelete = it) },
                onMoveToTrashChange = { currentSettings = currentSettings.copy(moveToTrashByDefault = it) },
                onVerifyChecksumChange = { currentSettings = currentSettings.copy(verifyChecksumAfterTransfer = it) },
                onClearPrivacyData = { clearedVault = it },
                onMountSafFolder = {},
                onMusicPlayerSettingsChange = { transform ->
                    currentSettings = currentSettings.copy(
                        musicPlayerSettings = transform(currentSettings.musicPlayerSettings)
                    )
                }
            )
        }
        composeRule.waitForIdle()

        // Open Theme & Appearance sub-page and switch to AMOLED
        composeRule.onNodeWithTag("settings_hub_APPEARANCE").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_AMOLED").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.AMOLED, currentSettings.themeMode)

        // Return to Settings Hub
        composeRule.onNodeWithTag("settings_subpage_back").performClick()
        composeRule.waitForIdle()

        // Open Player & Glass UI sub-page (Music Studio auto-expanded) and toggle Vinyl Mode
        composeRule.onNodeWithTag("settings_hub_PLAYER").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("view_mode_vinyl_chip"))
        composeRule.onNodeWithTag("view_mode_vinyl_chip").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(currentSettings.musicPlayerSettings.isVinylMode)

        // Return to Hub, open Security & Privacy sub-page & test Purge Vault confirmation dialog
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_subpage_back"))
        composeRule.onNodeWithTag("settings_subpage_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hub_PRIVACY").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToIndex(1)
        composeRule.onNodeWithText("Purge Vault").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Purge Keystore Vault?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(null, clearedVault)

        composeRule.onNodeWithText("Purge Vault").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Purge Everything").performClick()
        composeRule.waitForIdle()
        assertEquals(true, clearedVault)
    }

    @Test
    fun settingsScreen_updatesAndAboutPageShowsAvailableUpdateAndGitHubStarButton() {
        var checkTriggered = false
        var downloadTriggered = false
        val release = GitHubReleaseInfo(
            tagName = "v2.2.99",
            versionName = "2.2.99",
            releaseTitle = "OpenFile v2.2.99",
            changelog = "Bugfixes",
            publishedAt = "2026-12-04",
            htmlUrl = "https://github.com/sumon317/OpenFile/releases",
            apkAssetName = "OpenFile-v2.2.99-release.apk",
            apkDownloadUrl = "https://example.com/app.apk",
            apkSizeBytes = 12_500_000L
        )
        composeRule.setContent {
            SettingsScreen(
                settings = AppSettingsState(),
                storedVaultSecretsCount = 0,
                onThemeModeChange = {},
                onDynamicColorChange = {},
                onViewModeChange = {},
                onShowThumbnailsChange = {},
                onShowHiddenChange = {},
                onConfirmDeleteChange = {},
                onMoveToTrashChange = {},
                onVerifyChecksumChange = {},
                onClearPrivacyData = {},
                onMountSafFolder = {},
                appUpdateState = AppUpdateUiState(
                    currentVersionName = "2.2.16-beta",
                    currentVersionCode = 31,
                    updateAvailable = true,
                    latestRelease = release
                ),
                onCheckForUpdatesNow = { checkTriggered = true },
                onDownloadAndInstallUpdate = { downloadTriggered = true }
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_hub_UPDATES_ABOUT").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToIndex(1)
        composeRule.onNodeWithTag("settings_download_install_update_button").performScrollTo().performClick()
        assertTrue(downloadTriggered)
        composeRule.onNodeWithTag("settings_check_updates_button").performScrollTo().performClick()
        assertTrue(checkTriggered)
        composeRule.onNodeWithTag("settings_screen").performScrollToIndex(2)
        composeRule.onNodeWithTag("settings_github_star_button").assertIsDisplayed()
        assertFalse(false)
    }

    @Test
    fun settingsScreen_clearHistoryDialogPreservesVaultAndPlayerPageAutoExpandsStudio() {
        var currentSettings by mutableStateOf(AppSettingsState())
        var clearedVaultFlag: Boolean? = null

        composeRule.setContent {
            SettingsScreen(
                settings = currentSettings,
                storedVaultSecretsCount = 1,
                onThemeModeChange = { currentSettings = currentSettings.copy(themeMode = it) },
                onDynamicColorChange = { currentSettings = currentSettings.copy(useDynamicColor = it) },
                onViewModeChange = { currentSettings = currentSettings.copy(defaultViewMode = it) },
                onShowThumbnailsChange = { currentSettings = currentSettings.copy(showThumbnails = it) },
                onShowHiddenChange = { currentSettings = currentSettings.copy(showHiddenFiles = it) },
                onConfirmDeleteChange = { currentSettings = currentSettings.copy(confirmBeforeDelete = it) },
                onMoveToTrashChange = { currentSettings = currentSettings.copy(moveToTrashByDefault = it) },
                onVerifyChecksumChange = { currentSettings = currentSettings.copy(verifyChecksumAfterTransfer = it) },
                onClearPrivacyData = { clearedVaultFlag = it },
                onMountSafFolder = {},
                onMusicPlayerSettingsChange = { transform ->
                    currentSettings = currentSettings.copy(
                        musicPlayerSettings = transform(currentSettings.musicPlayerSettings)
                    )
                }
            )
        }
        composeRule.waitForIdle()

        // Opening Player & Glass UI page auto-expands Music Studio controls
        composeRule.onNodeWithTag("settings_hub_PLAYER").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("theme_preset_CYBERPUNK_NEON"))
        composeRule.onNodeWithTag("theme_preset_CYBERPUNK_NEON").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(
            com.example.core.datastore.PlayerThemePreset.CYBERPUNK_NEON,
            currentSettings.musicPlayerSettings.playerTheme
        )

        // Back to Hub -> open Security & Privacy -> confirm Clear History passes purgeVault = false
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_subpage_back"))
        composeRule.onNodeWithTag("settings_subpage_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hub_PRIVACY").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToIndex(1)
        composeRule.onNodeWithText("Clear History").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear Browsing History?").assertIsDisplayed()
        composeRule.onNodeWithText("Clear Now").performClick()
        composeRule.waitForIdle()
        assertEquals(false, clearedVaultFlag)
    }
}
