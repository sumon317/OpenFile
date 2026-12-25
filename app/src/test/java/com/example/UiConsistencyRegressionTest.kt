package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.core.database.BookmarkEntity
import com.example.core.model.FileReference
import com.example.core.model.ProviderCapability
import com.example.core.model.ProviderType
import com.example.ui.components.FileItemGridCard
import com.example.ui.screens.BookmarksScreen
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.OpenFileDarkroomTheme
import com.example.ui.theme.OpenFileTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.colorSchemeForPreset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiConsistencyRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun makeFile() = FileReference(
        providerType = ProviderType.LOCAL,
        uriOrPath = "/storage/emulated/0/Projects",
        displayName = "Projects",
        parentUriOrPath = "/storage/emulated/0",
        isDirectory = true,
        sizeBytes = 0L,
        lastModifiedEpochMs = 1_700_000_000_000L,
        mimeType = "inode/directory",
        extension = "",
        capabilities = setOf(ProviderCapability.STREAM_READ)
    )

    @Test
    fun gridCard_showsFavoriteIndicatorForBookmarkedFolder() {
        composeRule.setContent {
            FileItemGridCard(
                file = makeFile(),
                isSelected = false,
                showThumbnails = false,
                onClick = {},
                onLongClick = {},
                onProperties = {},
                isBookmarked = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Favorited").assertIsDisplayed()
    }

    @Test
    fun favoritesHeader_usesSingularFolderAndFileLabels() {
        val folderBookmark = BookmarkEntity(
            id = 1L,
            title = "Projects",
            providerType = ProviderType.LOCAL.name,
            uriOrPath = "/storage/emulated/0/Projects",
            isDirectory = true,
            mimeType = "inode/directory"
        )
        composeRule.setContent {
            BookmarksScreen(
                bookmarks = listOf(folderBookmark),
                onOpenBookmark = {},
                onRenameBookmark = { _, _ -> },
                onDeleteBookmark = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1 favorite folder • 0 favorite files").assertIsDisplayed()
    }

    @Test
    fun darkroomTheme_keepsDarkSurfacesAndDarkPresetAccentInLightMode() {
        var resolvedPrimary: Color? = null
        var resolvedDialogSurface: Color? = null
        var resolvedTertiary: Color? = null
        val expectedDarkSunset = colorSchemeForPreset(AppThemePreset.SUNSET_EMBER, useDark = true)

        composeRule.setContent {
            OpenFileTheme(
                themeMode = ThemeMode.LIGHT,
                dynamicColor = false,
                themePreset = AppThemePreset.SUNSET_EMBER
            ) {
                OpenFileDarkroomTheme {
                    resolvedPrimary = MaterialTheme.colorScheme.primary
                    resolvedDialogSurface = MaterialTheme.colorScheme.surfaceContainerHigh
                    resolvedTertiary = MaterialTheme.colorScheme.tertiary
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(expectedDarkSunset.primary, resolvedPrimary)
        assertEquals(expectedDarkSunset.tertiary, resolvedTertiary)
        assertEquals(Color(0xFF1C202B), resolvedDialogSurface)
    }

    @Test
    fun wordLookupToolbar_reportsSelectionActiveAndClearsOnDismiss() {
        val activeEvents = mutableListOf<Boolean>()
        var clearCount = 0
        var toolbarRef: androidx.compose.ui.platform.TextToolbar? = null

        composeRule.setContent {
            com.example.ui.components.WordLookupTextToolbarProvider(
                onLookupSelectedText = {},
                onSearchInDocument = {},
                onSelectionActiveChange = { activeEvents.add(it) },
                onClearSelection = { clearCount++ }
            ) {
                toolbarRef = androidx.compose.ui.platform.LocalTextToolbar.current
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            toolbarRef?.showMenu(
                rect = androidx.compose.ui.geometry.Rect(10f, 10f, 100f, 40f),
                onCopyRequested = {},
                onPasteRequested = null,
                onCutRequested = null,
                onSelectAllRequested = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("text_selection_action_bar").assertIsDisplayed()
        assertEquals(true, activeEvents.lastOrNull())

        composeRule.onNodeWithTag("selection_dismiss_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, clearCount)
        assertEquals(false, activeEvents.lastOrNull())
    }
}
