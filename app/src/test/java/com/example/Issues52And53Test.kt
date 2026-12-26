package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.core.media.MultiMediaSummaryEngine
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.StorageVolumeInfo
import com.example.core.model.formatByteSize
import com.example.core.network.FtpServerRuntimeState
import com.example.ui.components.SelectionSummaryBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.OpenFileTheme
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
@Config(sdk = [36])
class Issues52And53Test {

    @get:Rule
    val composeRule = createComposeRule()

    // ---- #53 Unit Tests ----

    @Test
    fun computeRecursiveFolderStats_sumsNestedFoldersAndRespectsCap() = runBlocking {
        val root = createTempDirectory("issue53_stats_").toFile()
        try {
            val dirA = File(root, "DirA").apply { mkdirs() }
            val subA = File(dirA, "Sub").apply { mkdirs() }
            val dirB = File(root, "DirB").apply { mkdirs() }
            val emptyDir = File(root, "Empty").apply { mkdirs() }

            File(dirA, "a1.bin").writeBytes(ByteArray(1_200))
            File(subA, "a2.bin").writeBytes(ByteArray(800))
            File(dirB, "b1.bin").writeBytes(ByteArray(500))

            val stats = MultiMediaSummaryEngine.computeRecursiveFolderStats(listOf(dirA, dirB))
            assertEquals(2_500L, stats.totalBytes)
            assertEquals(3, stats.fileCount)
            assertEquals(1, stats.subfolderCount)
            assertFalse(stats.truncated)

            val emptyStats = MultiMediaSummaryEngine.computeRecursiveFolderStats(listOf(emptyDir))
            assertEquals(0L, emptyStats.totalBytes)
            assertEquals(0, emptyStats.fileCount)
            assertEquals(0, emptyStats.subfolderCount)
            assertFalse(emptyStats.truncated)

            val capped = MultiMediaSummaryEngine.computeRecursiveFolderStats(listOf(dirA, dirB), maxFiles = 2)
            assertEquals(2, capped.fileCount)
            assertTrue(capped.truncated)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun loadEnrichedSummary_handlesFoldersOnlyMixedAndNonLocalFolders() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val root = createTempDirectory("issue53_summary_").toFile()
        try {
            val dirA = File(root, "FolderA").apply { mkdirs() }
            val nested = File(dirA, "Nested").apply { mkdirs() }
            val dirB = File(root, "FolderB").apply { mkdirs() }
            File(dirA, "one.dat").writeBytes(ByteArray(1_024))
            File(nested, "two.dat").writeBytes(ByteArray(2_048))
            File(dirB, "three.dat").writeBytes(ByteArray(512))
            val loose = File(root, "loose.txt").apply { writeBytes(ByteArray(400)) }

            val refA = localDirRef(dirA)
            val refB = localDirRef(dirB)
            val refLoose = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = loose.absolutePath,
                displayName = loose.name,
                parentUriOrPath = root.absolutePath,
                isDirectory = false,
                sizeBytes = loose.length(),
                lastModifiedEpochMs = loose.lastModified(),
                mimeType = "text/plain"
            )

            val foldersOnly = MultiMediaSummaryEngine.loadEnrichedSummary(ctx, listOf(refA, refB))
            assertTrue(foldersOnly.folderScanComplete)
            assertEquals(0, foldersOnly.fileCount)
            assertEquals(2, foldersOnly.folderCount)
            assertEquals(3_584L, foldersOnly.recursiveFolderBytes)
            assertEquals(3, foldersOnly.recursiveFileCount)
            assertEquals(1, foldersOnly.recursiveSubfolderCount)

            val mixed = MultiMediaSummaryEngine.loadEnrichedSummary(ctx, listOf(refLoose, refA))
            assertTrue(mixed.folderScanComplete)
            assertEquals(400L, mixed.totalBytes)
            assertEquals(3_072L, mixed.recursiveFolderBytes)
            assertEquals(2, mixed.recursiveFileCount)
            assertEquals(1, mixed.recursiveSubfolderCount)

            val nonLocalFolder = FileReference(
                providerType = ProviderType.SAF,
                uriOrPath = "content://com.android.externalstorage.documents/tree/primary%3AFoo",
                displayName = "Foo",
                parentUriOrPath = null,
                isDirectory = true
            )
            val safSummary = MultiMediaSummaryEngine.loadEnrichedSummary(ctx, listOf(nonLocalFolder))
            assertFalse(safSummary.folderScanComplete)
        } finally {
            root.deleteRecursively()
        }
    }

    // ---- #53 Compose UI Tests ----

    @Test
    fun selectionSummarySheet_foldersOnlyShowsRecursiveTotalNotDirectZero() {
        val root = createTempDirectory("issue53_ui_folders_").toFile()
        try {
            val dirA = File(root, "DCIM_A").apply { mkdirs() }
            val subA = File(dirA, "Sub").apply { mkdirs() }
            val dirB = File(root, "DCIM_B").apply { mkdirs() }
            File(dirA, "f1.bin").writeBytes(ByteArray(1_024))
            File(subA, "f2.bin").writeBytes(ByteArray(2_048))
            File(dirB, "f3.bin").writeBytes(ByteArray(1_024))

            val expectedTotal = MultiMediaSummaryEngine.formatExactBytes(4_096L)
            composeRule.setContent {
                OpenFileTheme(themeMode = ThemeMode.DARK) {
                    SelectionSummaryBottomSheet(
                        selectedItems = listOf(localDirRef(dirA), localDirRef(dirB)),
                        onInspectItem = {},
                        onDismiss = {}
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText(expectedTotal).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Files Size (direct)").assertDoesNotExist()
            composeRule.onNodeWithText("Total Size").assertIsDisplayed()
            composeRule.onNodeWithText(expectedTotal).assertIsDisplayed()
            composeRule.onNodeWithText("Folder Contents").assertIsDisplayed()
            composeRule.onNodeWithText("3 files • 1 subfolder").assertIsDisplayed()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun selectionSummarySheet_mixedShowsCombinedLooseAndFolderContents() {
        val root = createTempDirectory("issue53_ui_mixed_").toFile()
        try {
            val dir = File(root, "Album").apply { mkdirs() }
            val nested = File(dir, "Raw").apply { mkdirs() }
            File(dir, "p1.bin").writeBytes(ByteArray(2_048))
            File(nested, "p2.bin").writeBytes(ByteArray(2_048))
            val loose = File(root, "notes.txt").apply { writeBytes(ByteArray(1_024)) }

            val looseRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = loose.absolutePath,
                displayName = loose.name,
                parentUriOrPath = root.absolutePath,
                isDirectory = false,
                sizeBytes = loose.length(),
                lastModifiedEpochMs = loose.lastModified(),
                mimeType = "text/plain"
            )
            val expectedCombined = MultiMediaSummaryEngine.formatExactBytes(5_120L)
            val expectedLoose = MultiMediaSummaryEngine.formatExactBytes(1_024L)
            val expectedFolderDetail = "2 files • 1 subfolder (${formatByteSize(4_096L)})"

            composeRule.setContent {
                OpenFileTheme(themeMode = ThemeMode.DARK) {
                    SelectionSummaryBottomSheet(
                        selectedItems = listOf(looseRef, localDirRef(dir)),
                        onInspectItem = {},
                        onDismiss = {}
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText(expectedCombined).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Files Size (direct)").assertDoesNotExist()
            composeRule.onNodeWithText("Total Size").assertIsDisplayed()
            composeRule.onNodeWithText(expectedCombined).assertIsDisplayed()
            composeRule.onNodeWithText("Loose Files Size").assertIsDisplayed()
            composeRule.onNodeWithText(expectedLoose).assertIsDisplayed()
            composeRule.onNodeWithText("Folder Contents").assertIsDisplayed()
            composeRule.onNodeWithText(expectedFolderDetail).assertIsDisplayed()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun selectionSummarySheet_nonLocalFolderShowsUnavailableNotZero() {
        val safFolder = FileReference(
            providerType = ProviderType.SAF,
            uriOrPath = "content://com.android.externalstorage.documents/tree/primary%3ACloud",
            displayName = "Cloud",
            parentUriOrPath = null,
            isDirectory = true
        )
        composeRule.setContent {
            OpenFileTheme(themeMode = ThemeMode.LIGHT) {
                SelectionSummaryBottomSheet(
                    selectedItems = listOf(safFolder),
                    onInspectItem = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Unavailable").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("0 B (0 bytes)").assertDoesNotExist()
    }

    // ---- #52 Compose UI Test ----

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun homeScreen_storageCardsDisplayConsistentNormalHighAndCriticalTiers() {
        val normalVol = makeVolume(id = "normal", title = "Archive Drive", usedBytes = 50L, totalBytes = 100L)
        val highVol = makeVolume(id = "high", title = "Internal 90", usedBytes = 90L, totalBytes = 100L)
        val critVol = makeVolume(id = "crit", title = "Internal 99", usedBytes = 99L, totalBytes = 100L)

        composeRule.setContent {
            OpenFileTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    volumes = listOf(normalVol, highVol, critVol),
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
        }

        composeRule.onNodeWithTag("home_screen_list").performScrollToNode(hasTestTag("volume_card_normal"))
        composeRule.onNodeWithTag("storage_usage_bar_normal").assertIsDisplayed()
        composeRule.onNodeWithText("50%", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("high_storage_badge_normal", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("critical_storage_badge_normal", useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag("home_screen_list").performScrollToNode(hasTestTag("volume_card_high"))
        composeRule.onNodeWithTag("storage_usage_bar_high").assertIsDisplayed()
        composeRule.onNodeWithTag("high_storage_badge_high", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("90% HIGH", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("critical_storage_badge_high", useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag("home_screen_list").performScrollToNode(hasTestTag("volume_card_crit"))
        composeRule.onNodeWithTag("storage_usage_bar_crit").assertIsDisplayed()
        composeRule.onNodeWithTag("critical_storage_badge_crit", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("⚠ 99% CRITICAL", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("high_storage_badge_crit", useUnmergedTree = true).assertDoesNotExist()
    }

    private fun localDirRef(dir: File): FileReference = FileReference(
        providerType = ProviderType.LOCAL,
        uriOrPath = dir.absolutePath,
        displayName = dir.name,
        parentUriOrPath = dir.parent,
        isDirectory = true,
        lastModifiedEpochMs = dir.lastModified()
    )

    private fun makeVolume(id: String, title: String, usedBytes: Long, totalBytes: Long): StorageVolumeInfo {
        val avail = (totalBytes - usedBytes).coerceAtLeast(0L)
        return StorageVolumeInfo(
            id = id,
            title = title,
            subtitle = "${formatByteSize(usedBytes)} used of ${formatByteSize(totalBytes)}",
            rootReference = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/storage/$id",
                displayName = title,
                parentUriOrPath = null,
                isDirectory = true
            ),
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            availableBytes = avail
        )
    }
}
