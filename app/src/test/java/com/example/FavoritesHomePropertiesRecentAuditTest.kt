package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.example.core.database.BookmarkEntity
import com.example.core.datastore.AppSettingsState
import com.example.core.filesystem.ClipboardMode
import com.example.core.filesystem.ClipboardState
import com.example.core.filesystem.RecentFilesEngine
import com.example.core.filesystem.RecentFilesFilter
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderCapability
import com.example.core.model.ProviderType
import com.example.core.network.FtpServerRuntimeState
import com.example.ui.BrowserUiState
import com.example.ui.components.FilePropertiesModalSheet
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.screens.HomeScreen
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
class FavoritesHomePropertiesRecentAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun makeRef(
        path: String,
        name: String = path.substringAfterLast('/'),
        isDir: Boolean = false,
        size: Long = 1024L,
        modifiedMs: Long = 1_700_000_000_000L,
        isHidden: Boolean = false
    ) = FileReference(
        providerType = ProviderType.LOCAL,
        uriOrPath = path,
        displayName = name,
        parentUriOrPath = path.substringBeforeLast('/', ""),
        isDirectory = isDir,
        sizeBytes = size,
        lastModifiedEpochMs = modifiedMs,
        mimeType = if (isDir) "inode/directory" else "application/pdf",
        extension = if (isDir) "" else name.substringAfterLast('.', ""),
        isHidden = isHidden,
        capabilities = setOf(ProviderCapability.STREAM_READ, ProviderCapability.STREAM_WRITE, ProviderCapability.DELETE)
    )

    @Test
    fun recentFilesEngine_excludesSystemJunkMergesOpenedAndFiltersAccurately() {
        val now = 1_750_000_000_000L
        val day = RecentFilesEngine.DAY_MS

        val todayPhoto = makeRef("/storage/emulated/0/DCIM/Camera/today.jpg", modifiedMs = now - 2 * 3600_000L)
        val weekDoc = makeRef("/storage/emulated/0/Documents/week.pdf", modifiedMs = now - 4 * day)
        val monthClip = makeRef("/storage/emulated/0/Movies/month.mp4", modifiedMs = now - 20 * day)
        val ancientFile = makeRef("/storage/emulated/0/Documents/ancient.pdf", modifiedMs = now - 90 * day)
        val openedOldBook = makeRef("/storage/emulated/0/Books/classic.pdf", modifiedMs = now - 200 * day)
        val trashedFile = makeRef("/storage/emulated/0/DCIM/.trashed-123-img.jpg", modifiedMs = now - 1000L)
        val androidDataCache = makeRef("/storage/emulated/0/Android/data/com.foo/cache/tmp.bin", modifiedMs = now - 1000L)
        val dirEntry = makeRef("/storage/emulated/0/Documents", isDir = true, modifiedMs = now - 1000L)

        val merged = RecentFilesEngine.mergeDeviceAndOpened(
            deviceFiles = listOf(todayPhoto, weekDoc, monthClip, ancientFile, trashedFile, androidDataCache, dirEntry),
            openedFiles = listOf(openedOldBook to (now - 60_000L)),
            nowEpochMs = now,
            showHidden = false
        )

        // Excludes ancient (>30d), trashed, Android/data, and directories; includes openedOldBook at the top
        val paths = merged.map { it.uriOrPath }
        assertEquals(
            listOf(openedOldBook.uriOrPath, todayPhoto.uriOrPath, weekDoc.uriOrPath, monthClip.uriOrPath),
            paths
        )

        // Filter: OPENED -> only openedOldBook
        val openedOnly = RecentFilesEngine.applyFilter(merged, RecentFilesFilter.OPENED, now)
        assertEquals(listOf(openedOldBook.uriOrPath), openedOnly.map { it.uriOrPath })

        // Filter: TODAY -> openedOldBook (accessed 1 min ago) + todayPhoto
        val todayOnly = RecentFilesEngine.applyFilter(merged, RecentFilesFilter.TODAY, now)
        assertEquals(listOf(openedOldBook.uriOrPath, todayPhoto.uriOrPath), todayOnly.map { it.uriOrPath })

        // Filter: WEEK -> openedOldBook, todayPhoto, weekDoc
        val weekOnly = RecentFilesEngine.applyFilter(merged, RecentFilesFilter.WEEK, now)
        assertEquals(
            listOf(openedOldBook.uriOrPath, todayPhoto.uriOrPath, weekDoc.uriOrPath),
            weekOnly.map { it.uriOrPath }
        )

        // Filter: MONTH -> all 4
        val monthOnly = RecentFilesEngine.applyFilter(merged, RecentFilesFilter.MONTH, now)
        assertEquals(4, monthOnly.size)
    }

    @Test
    fun bookmarksScreen_usesLoveIconNoArrowAndSupportsLongPressActions() {
        var unfavorited: BookmarkEntity? = null
        var copiedItems: Pair<List<BookmarkEntity>, ClipboardMode>? = null
        var propertiesTarget: BookmarkEntity? = null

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
                onDeleteBookmark = { unfavorited = it },
                onCopyBookmarks = { items, mode -> copiedItems = items to mode },
                onOpenBookmarkProperties = { propertiesTarget = it }
            )
        }
        composeRule.waitForIdle()

        // Arrow button removed, love unfavorite icon present
        composeRule.onNodeWithContentDescription("Open folder").assertDoesNotExist()
        composeRule.onNodeWithTag("favorite_unfav_Projects").assertIsDisplayed()

        // Long-press triggers multi-select header and bottom action bar
        composeRule.onNodeWithTag("favorite_card_Projects").performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("favorites_selection_header").assertIsDisplayed()
        composeRule.onNodeWithText("1 item selected").assertIsDisplayed()
        composeRule.onNodeWithTag("favorites_bottom_selection_bar").assertIsDisplayed()

        // Trigger Copy action
        composeRule.onNodeWithTag("favorites_action_copy").performClick()
        composeRule.waitForIdle()
        assertEquals(ClipboardMode.COPY, copiedItems?.second)
        assertEquals(1, copiedItems?.first?.size)

        // Long-press again and trigger Properties
        composeRule.onNodeWithTag("favorite_card_Projects").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favorites_action_properties").performClick()
        composeRule.waitForIdle()
        assertEquals(folderBookmark.id, propertiesTarget?.id)

        // Clicking love icon directly removes from favorites
        composeRule.onNodeWithTag("favorite_unfav_Projects").performClick()
        composeRule.waitForIdle()
        assertEquals(folderBookmark.id, unfavorited?.id)
    }

    @Test
    fun homeScreen_removesDownloadsAndDuplicateFavoriteFoldersSection() {
        composeRule.setContent {
            HomeScreen(
                volumes = emptyList(),
                bookmarks = emptyList(),
                recentFiles = emptyList(),
                ftpState = FtpServerRuntimeState(),
                onVolumeClick = {},
                onRequestSafAccess = {},
                onNavigateDestination = {},
                onBookmarkClick = {},
                onRecentFileClick = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("shortcut_recent_files").assertIsDisplayed()
        composeRule.onNodeWithTag("shortcut_favorites").assertIsDisplayed()
        composeRule.onNodeWithTag("shortcut_storage_analysis").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("shortcut_downloads").assertDoesNotExist()
        composeRule.onNodeWithText("Favorite Folders").assertDoesNotExist()
        composeRule.onNodeWithTag("home_view_all_favorites_button").assertDoesNotExist()
    }

    @Test
    fun propertiesSheet_omitsAdvertisedProviderCapabilities() {
        val sampleFile = makeRef("/storage/emulated/0/Documents/report.pdf")
        composeRule.setContent {
            FilePropertiesModalSheet(
                file = sampleFile,
                checksums = null,
                apkInfo = null,
                onDismiss = {},
                onInstallApk = {},
                onOpenExternal = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("report.pdf").assertIsDisplayed()
        composeRule.onNodeWithText("Advertised Provider Capabilities").assertDoesNotExist()
        composeRule.onNodeWithText("STREAM_READ").assertDoesNotExist()
    }

    @Test
    fun recentFilesPage_showsFilterChipsRefreshAndAccurateEmptyState() {
        var selectedFilter = RecentFilesFilter.OPENED
        var refreshClicks = 0

        composeRule.setContent {
            FileBrowserScreen(
                browserState = BrowserUiState(
                    activeCategoryFilter = FileCategory.RECENT_FILES,
                    recentFilesFilter = selectedFilter,
                    items = emptyList()
                ),
                settings = AppSettingsState(),
                bookmarks = emptyList(),
                clipboard = ClipboardState(),
                onCrumbClick = {},
                onFileClick = {},
                onFileLongClick = {},
                onSearchQueryChange = {},
                onToggleViewMode = {},
                onChangeSort = { _, _ -> },
                onCreateFolder = {},
                onCreateTextFile = { _, _ -> },
                onRenameItem = { _, _ -> },
                onCopyItems = { _, _ -> },
                onPasteHere = {},
                onClearClipboard = {},
                onDeleteItems = { _, _ -> },
                onToggleBookmark = {},
                onShareItem = {},
                onOpenProperties = {},
                onSelectAll = {},
                onClearSelection = {},
                onCompressSelected = { _, _ -> },
                onExtractArchive = { _, _ -> },
                onCloseArchiveInspector = {},
                onDownloadRemoteItem = {},
                onRecentFilterChange = { selectedFilter = it },
                onRefreshRecentFiles = { refreshClicks++ }
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Recent & New Files").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_filter_ALL").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_filter_OPENED").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_filter_TODAY").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_filter_WEEK").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_filter_MONTH").assertIsDisplayed()
        composeRule.onNodeWithText("No recently opened files").assertIsDisplayed()
        composeRule.onNodeWithText("This folder is empty").assertDoesNotExist()

        composeRule.onNodeWithTag("browser_refresh_recents_button").performClick()
        assertEquals(1, refreshClicks)

        composeRule.onNodeWithTag("recent_filter_TODAY").performClick()
        assertEquals(RecentFilesFilter.TODAY, selectedFilter)
        assertFalse(selectedFilter == RecentFilesFilter.OPENED)
        assertTrue(refreshClicks == 1)
    }
}
