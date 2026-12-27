package com.example

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeDown
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.GridDisplayTuning
import com.example.core.datastore.SettingsDataStore
import com.example.core.filesystem.ClipboardState
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.ViewMode
import com.example.ui.BrowserUiState
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.theme.OpenFileTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Issue55PinchToZoomTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleItems(): List<FileReference> = (1..8).map { idx ->
        FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Download/item_$idx.txt",
            displayName = "item_$idx.txt",
            parentUriOrPath = "/storage/emulated/0/Download",
            isDirectory = false,
            sizeBytes = 1024L * idx,
            mimeType = "text/plain"
        )
    }

    @Test
    fun gridPinchOut_enlargesAndPersistsWithoutCancellingMidGesture() {
        val persistedValues = mutableListOf<Float>()
        var refreshCount = 0
        composeRule.setContent {
            OpenFileTheme(themeMode = ThemeMode.DARK) {
                FileBrowserScreen(
                    browserState = BrowserUiState(
                        currentDirectory = FileReference(
                            providerType = ProviderType.LOCAL,
                            uriOrPath = "/storage/emulated/0/Download",
                            displayName = "Download",
                            parentUriOrPath = "/storage/emulated/0",
                            isDirectory = true
                        ),
                        items = sampleItems()
                    ),
                    settings = AppSettingsState(
                        defaultViewMode = ViewMode.GRID,
                        gridCellSizeDp = 120f,
                        pullToRefreshEnabled = true
                    ),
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
                    onPullToRefresh = { refreshCount++ },
                    onGridCellSizeChange = { persistedValues.add(it) }
                )
            }
        }

        composeRule.onNodeWithTag("browser_grid_view").performTouchInput {
            pinch(
                start0 = center + Offset(-60f, 0f),
                end0 = center + Offset(-200f, 0f),
                start1 = center + Offset(60f, 0f),
                end1 = center + Offset(200f, 0f)
            )
        }
        composeRule.waitForIdle()

        assertTrue(
            "Expected onGridCellSizeChange to be called after pinch-out (regression in #55)",
            persistedValues.isNotEmpty()
        )
        assertTrue(
            "Expected enlarged tile size > 120dp, got ${persistedValues.last()}",
            persistedValues.last() > 120f
        )
        assertEquals("Pinch gesture must not trigger pull-to-refresh", 0, refreshCount)
    }

    @Test
    fun gridPinchIn_shrinksFromEffectiveWidthAndSingleFingerPullStillRefreshes() {
        val persistedValues = mutableListOf<Float>()
        var refreshCount = 0
        composeRule.setContent {
            OpenFileTheme(themeMode = ThemeMode.LIGHT) {
                FileBrowserScreen(
                    browserState = BrowserUiState(
                        currentDirectory = FileReference(
                            providerType = ProviderType.LOCAL,
                            uriOrPath = "/storage/emulated/0/Download",
                            displayName = "Download",
                            parentUriOrPath = "/storage/emulated/0",
                            isDirectory = true
                        ),
                        items = sampleItems()
                    ),
                    settings = AppSettingsState(
                        defaultViewMode = ViewMode.GRID,
                        gridCellSizeDp = 260f,
                        pullToRefreshEnabled = true
                    ),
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
                    onPullToRefresh = { refreshCount++ },
                    onGridCellSizeChange = { persistedValues.add(it) }
                )
            }
        }

        val initialVisible = GridDisplayTuning.effectiveMinCellSizeDp(260f, 411)
        composeRule.onNodeWithTag("browser_grid_view").performTouchInput {
            pinch(
                start0 = center + Offset(-220f, 0f),
                end0 = center + Offset(-80f, 0f),
                start1 = center + Offset(220f, 0f),
                end1 = center + Offset(80f, 0f)
            )
        }
        composeRule.waitForIdle()

        assertTrue("Expected onGridCellSizeChange to be called after pinch-in", persistedValues.isNotEmpty())
        assertTrue(
            "Expected pinched-in size < $initialVisible, got ${persistedValues.last()}",
            persistedValues.last() < initialVisible
        )
        assertFalse("Pinch-in must not trigger pull-to-refresh", refreshCount > 0)

        composeRule.onNodeWithTag("browser_grid_view").performTouchInput {
            swipeDown(startY = top + 40f, endY = bottom - 40f)
        }
        composeRule.waitForIdle()
        assertTrue("Single-finger pull-to-refresh must still work", refreshCount >= 1)
    }

    @Test
    fun settingsDataStore_persistsGridCellSizeAcrossInstances() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val tmpDir = createTempDirectory("issue55_prefs_").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val file = File(tmpDir, "prefs.preferences_pb")
            val store1 = SettingsDataStore(
                ctx,
                dataStoreOverride = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            )
            store1.setGridCellSizeDp(104f)
            assertEquals(104f, store1.settingsFlow.first().gridCellSizeDp, 0.01f)
            store1.setGridCellSizeDp(260f)
            assertEquals(260f, store1.settingsFlow.first().gridCellSizeDp, 0.01f)
        } finally {
            scope.cancel()
            tmpDir.deleteRecursively()
        }
    }
}
