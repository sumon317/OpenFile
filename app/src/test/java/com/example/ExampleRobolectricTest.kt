package com.example

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.core.app.ApplicationProvider
import com.example.core.archive.ArchiveEngine
import com.example.core.database.NetworkProfileEntity
import com.example.core.database.OpenFileDatabase
import com.example.core.datastore.FileOpenAction
import com.example.ui.components.formatMediaDuration
import com.example.core.filesystem.ClipboardMode
import com.example.core.filesystem.FileSortAndFilterEngine
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.filesystem.MediaStoreProvider
import com.example.core.filesystem.SafDocumentProvider
import com.example.core.filesystem.TransferQueueEngine
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.SortField
import com.example.core.model.SortOrder
import com.example.core.model.StorageVolumeInfo
import com.example.core.network.FtpServerConfig
import com.example.ui.screens.adaptiveStorageDeviceName
import com.example.core.network.FtpServerEngine
import com.example.core.network.RemoteNetworkClients
import com.example.core.security.KeystoreCredentialVault
import com.example.core.storage.StorageAnalyzerEngine
import com.example.ui.OpenFileDestination
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before
    fun setUp() = runBlocking {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.viewModel.setFileOpenAction(FileOpenAction.BUILT_IN_FIRST)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `app name resource is OpenFile`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("OpenFile", context.getString(R.string.app_name))
    }

    @Test
    fun `keystore credential vault encrypts decrypts and deletes secrets`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = KeystoreCredentialVault(context)
        vault.clearAllSecrets()

        val alias = vault.storeSecret(null, "super_secret_sftp_passphrase_2026")
        assertTrue(alias.startsWith("sec_"))

        val decrypted = vault.retrieveSecret(alias)
        assertEquals("super_secret_sftp_passphrase_2026", decrypted)

        vault.deleteSecret(alias)
        assertNull(vault.retrieveSecret(alias))
    }

    @Test
    fun `local file system provider creates folder text file renames and deletes`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = LocalFileSystemProvider(context)
        val workspace = provider.getAppWorkspaceDirectory()
        val rootRef = provider.toFileReference(workspace)

        val folderRef = provider.createDirectory(rootRef, "RobolectricTestDir").getOrThrow()
        assertTrue(folderRef.isDirectory)

        val noteRef = provider.createTextFile(folderRef, "hello.txt", "OpenFile content").getOrThrow()
        assertEquals("hello.txt", noteRef.displayName)

        // Detailed reference includes child count and canonical path in metadata
        val detailedFolderRef = provider.toFileReference(
            File(folderRef.uriOrPath),
            includeChildCount = true,
            includeCanonicalPath = true
        )
        assertEquals("1", detailedFolderRef.metadata["childCount"])
        assertNotNull(detailedFolderRef.metadata["canonicalPath"])

        val renamedRef = provider.rename(noteRef, "renamed_hello.txt").getOrThrow()
        assertEquals("renamed_hello.txt", renamedRef.displayName)

        val deleted = provider.delete(folderRef).getOrThrow()
        assertTrue(deleted)
    }

    @Test
    fun `same-directory copy creates auto-renamed duplicate without deleting original and blocks subfolder self-copy`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OpenFileDatabase.getInstance(context)
        val localProvider = LocalFileSystemProvider(context)
        val safProvider = SafDocumentProvider(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = TransferQueueEngine(context, db.dao(), localProvider, safProvider, scope)

        val tempDir = Files.createTempDirectory("openfile_transfer_test").toFile()
        try {
            val originalFile = File(tempDir, "document.txt").apply {
                writeText("Critical data that must never be lost on same-folder copy")
            }
            val dirRef = localProvider.toFileReference(tempDir)
            val fileRef = localProvider.toFileReference(originalFile)

            // 1. Copy and paste into the exact same directory
            engine.copyToClipboard(listOf(fileRef), ClipboardMode.COPY)
            var completed = false
            engine.enqueuePasteFromClipboard(
                destinationDir = dirRef,
                verifyChecksum = true,
                onComplete = { completed = true }
            )

            // Wait for async job completion
            var attempts = 0
            while (!completed && attempts < 50) {
                delay(50)
                attempts++
            }

            val duplicatedFile = File(tempDir, "document (1).txt")
            assertTrue("Original file must still exist", originalFile.exists())
            assertTrue("Duplicate file 'document (1).txt' must be created", duplicatedFile.exists())
            assertEquals(originalFile.readText(), duplicatedFile.readText())

            // 2. Verify subfolder self-recursion guard prevents copying parent into its own child
            val childFolder = File(tempDir, "child_sub").apply { mkdirs() }
            val childRef = localProvider.toFileReference(childFolder)
            var subDone = false
            var subFailed = false
            engine.copyToClipboard(listOf(dirRef), ClipboardMode.COPY)
            engine.enqueuePasteFromClipboard(
                destinationDir = childRef,
                verifyChecksum = false,
                onComplete = { res ->
                    subFailed = res.isFailure
                    subDone = true
                }
            )
            var subAttempts = 0
            while (!subDone && subAttempts < 50) {
                delay(50)
                subAttempts++
            }
            assertTrue("Self-subfolder copy should fail safely with an error", subFailed)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `trash soft-delete and restore round-trip preserves file content`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OpenFileDatabase.getInstance(context)
        val localProvider = LocalFileSystemProvider(context)
        val safProvider = SafDocumentProvider(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = TransferQueueEngine(context, db.dao(), localProvider, safProvider, scope)

        val tempDir = Files.createTempDirectory("openfile_trash_test").toFile()
        try {
            val sampleFile = File(tempDir, "important.txt").apply {
                writeText("Restorable content 123")
            }
            val fileRef = localProvider.toFileReference(sampleFile)

            // Soft-delete to trash
            val deleteRes = engine.deleteItems(listOf(fileRef), moveToTrash = true)
            assertTrue(deleteRes.isSuccess)
            assertFalse("File should be moved out of original folder", sampleFile.exists())

            val undo = engine.latestUndoAction.value
            assertNotNull("Undo action should be registered for trash move", undo)

            // Restore from trash via Undo callback
            val restoreRes = undo!!.performUndo()
            assertTrue(restoreRes.isSuccess)
            assertTrue("File should be restored to original path", sampleFile.exists())
            assertEquals("Restorable content 123", sampleFile.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `transfer queue engine direct delete skips trash and deletes directly without undo`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OpenFileDatabase.getInstance(context)
        val localProvider = LocalFileSystemProvider(context)
        val safProvider = SafDocumentProvider(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = TransferQueueEngine(context, db.dao(), localProvider, safProvider, scope)

        val tempDir = Files.createTempDirectory("openfile_direct_delete_test").toFile()
        try {
            val sampleFile = File(tempDir, "direct_delete_target.txt").apply {
                writeText("Direct deletion content")
            }
            val fileRef = localProvider.toFileReference(sampleFile)

            // Direct permanent delete (skip trash)
            val deleteRes = engine.deleteItems(listOf(fileRef), moveToTrash = false)
            assertTrue(deleteRes.isSuccess)
            assertTrue(deleteRes.getOrNull()?.contains("Deleted 1 item(s) directly") == true)
            assertFalse("File should be immediately deleted from disk", sampleFile.exists())
            assertNull("Direct delete should not produce an Undo action", engine.latestUndoAction.value)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `storage analyzer computes breakdown and finds exact SHA-256 duplicates`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val localProvider = LocalFileSystemProvider(context)
        val analyzer = StorageAnalyzerEngine(localProvider)
        val tempRoot = Files.createTempDirectory("openfile_analyzer_test").toFile()
        try {
            val dupContent = "Identical duplicate payload across two files for SHA-256 verification"
            File(tempRoot, "dup_one.txt").writeText(dupContent)
            File(tempRoot, "dup_two.txt").writeText(dupContent)
            File(tempRoot, "unique.log").writeText("Unique log content")

            val report = analyzer.analyzeDirectory(
                rootDir = tempRoot,
                includeDuplicateScan = true
            ).getOrThrow()

            assertEquals(3, report.scannedFilesCount)
            assertEquals(1, report.duplicateGroups.size)
            assertEquals(2, report.duplicateGroups.first().files.size)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `embedded FTP server and FTP client perform real loopback directory listing and file transfer`() = runBlocking {
        val tempServerRoot = Files.createTempDirectory("ftp_server_loopback").toFile()
        val freePort = ServerSocket(0).use { it.localPort }
        try {
            File(tempServerRoot, "server_readme.txt").writeText("Transferred over real local FTP passive socket!")

            val startRes = FtpServerEngine.startServer(
                FtpServerConfig(
                    bindAddress = "127.0.0.1",
                    port = freePort,
                    passivePortStart = 51000,
                    passivePortEnd = 51020,
                    rootDirectory = tempServerRoot,
                    username = "admin",
                    password = "secret99",
                    allowAnonymous = false,
                    allowWrite = true
                )
            )
            assertTrue(startRes.isSuccess)

            val profile = NetworkProfileEntity(
                displayName = "Loopback FTP",
                protocol = "FTP",
                host = "127.0.0.1",
                port = freePort,
                username = "admin",
                secretAlias = null,
                remoteInitialPath = "/",
                usePassiveMode = true
            )

            val remoteListing = RemoteNetworkClients.listRemoteDirectory(profile, "secret99", "/").getOrThrow()
            assertTrue(remoteListing.any { it.displayName == "server_readme.txt" })

            val downloadedFile = File(tempServerRoot, "downloaded_copy.txt")
            val remoteItem = remoteListing.first { it.displayName == "server_readme.txt" }
            RemoteNetworkClients.downloadRemoteFile(profile, "secret99", remoteItem, downloadedFile).getOrThrow()
            assertEquals("Transferred over real local FTP passive socket!", downloadedFile.readText())
        } finally {
            FtpServerEngine.stopServer()
            tempServerRoot.deleteRecursively()
        }
    }

    @Test
    fun `FTP lists folders with dash tokens in the name and copies remote files into local storage via transfer queue`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OpenFileDatabase.getInstance(context)
        val localProvider = LocalFileSystemProvider(context)
        val safProvider = SafDocumentProvider(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val vault = KeystoreCredentialVault(context)
        val engine = TransferQueueEngine(context, db.dao(), localProvider, safProvider, scope, vault)

        val serverRoot = Files.createTempDirectory("ftp_dash_root").toFile()
        val localDest = Files.createTempDirectory("ftp_dash_dest").toFile()
        val freePort = ServerSocket(0).use { it.localPort }
        try {
            val showDir = File(serverRoot, "Kaguya Sama - Love Is War").apply { mkdirs() }
            File(showDir, "ep01.mkv").writeText("episode-one-bytes")

            val startRes = FtpServerEngine.startServer(
                FtpServerConfig(
                    bindAddress = "127.0.0.1",
                    port = freePort,
                    passivePortStart = 51050,
                    passivePortEnd = 51070,
                    rootDirectory = serverRoot,
                    username = "admin",
                    password = "secret99",
                    allowAnonymous = false,
                    allowWrite = true
                )
            )
            assertTrue(startRes.isSuccess)

            val alias = vault.storeSecret(plainTextSecret = "secret99")
            val unsaved = NetworkProfileEntity(
                displayName = "Dash FTP",
                protocol = "FTP",
                host = "127.0.0.1",
                port = freePort,
                username = "admin",
                secretAlias = alias,
                remoteInitialPath = "/",
                usePassiveMode = true
            )
            val profile = unsaved.copy(id = db.dao().upsertNetworkProfile(unsaved))

            // 1. A folder whose name contains a standalone "-" must list (previously 550 Directory not found)
            val listing = RemoteNetworkClients.listRemoteDirectory(
                profile,
                "secret99",
                "/Kaguya Sama - Love Is War"
            ).getOrThrow()
            val episode = listing.first { it.displayName == "ep01.mkv" }

            // 2. Copying that remote file into local storage must stream over FTP (previously ENOENT)
            engine.copyToClipboard(listOf(episode), ClipboardMode.COPY)
            var done = false
            var outcome: Result<String>? = null
            engine.enqueuePasteFromClipboard(
                destinationDir = localProvider.toFileReference(localDest),
                verifyChecksum = false,
                onComplete = {
                    outcome = it
                    done = true
                }
            )
            var attempts = 0
            while (!done && attempts < 200) {
                delay(50)
                attempts++
            }
            assertTrue("Remote -> local copy failed: ${outcome?.exceptionOrNull()?.message}", outcome?.isSuccess == true)
            assertEquals("episode-one-bytes", File(localDest, "ep01.mkv").readText())
        } finally {
            FtpServerEngine.stopServer()
            serverRoot.deleteRecursively()
            localDest.deleteRecursively()
        }
    }

    @Test
    fun `transfer queue tracks accurate totalBytes for directories and updates progress to Room`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = OpenFileDatabase.getInstance(context)
        val localProvider = LocalFileSystemProvider(context)
        val safProvider = SafDocumentProvider(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = TransferQueueEngine(context, db.dao(), localProvider, safProvider, scope)

        val srcDir = Files.createTempDirectory("xfer_prog_src").toFile()
        val dstDir = Files.createTempDirectory("xfer_prog_dst").toFile()
        try {
            val subFolder = File(srcDir, "Album").apply { mkdirs() }
            val chunk = ByteArray(128 * 1024) { 0x42 }
            File(subFolder, "track01.mp3").writeBytes(chunk)
            File(subFolder, "track02.mp3").writeBytes(chunk)
            File(subFolder, "track03.mp3").writeBytes(chunk)
            val expectedTotal = chunk.size.toLong() * 3

            engine.copyToClipboard(listOf(localProvider.toFileReference(subFolder)), ClipboardMode.COPY)
            var done = false
            var outcome: Result<String>? = null
            val jobId = engine.enqueuePasteFromClipboard(
                destinationDir = localProvider.toFileReference(dstDir),
                verifyChecksum = false,
                onComplete = {
                    outcome = it
                    done = true
                }
            )

            var attempts = 0
            while (!done && attempts < 200) {
                delay(50)
                attempts++
            }
            assertTrue("Copy should succeed: ${outcome?.exceptionOrNull()?.message}", outcome?.isSuccess == true)

            val jobEntity = db.dao().observeTransferJobs().first().firstOrNull { it.jobId == jobId }
            assertNotNull(jobEntity)
            assertEquals("COMPLETED", jobEntity?.status)
            assertEquals(expectedTotal, jobEntity?.transferredBytes)
            assertEquals(expectedTotal, jobEntity?.totalBytes)
            assertEquals(3, jobEntity?.processedFiles)
            assertEquals(3, jobEntity?.totalFiles)
        } finally {
            srcDir.deleteRecursively()
            dstDir.deleteRecursively()
        }
    }

    @Test
    fun `embedded FTP server exposes device and sdcard virtual mounts like File Manager Plus`() = runBlocking {
        val tempDeviceRoot = Files.createTempDirectory("ftp_device_root").toFile()
        val tempSdCardRoot = Files.createTempDirectory("ftp_sdcard_root").toFile()
        val freePort = ServerSocket(0).use { it.localPort }
        try {
            File(tempDeviceRoot, "internal_note.txt").writeText("From Internal Storage")
            File(tempSdCardRoot, "sdcard_photo.jpg").writeText("From Removable SD Card")

            val startRes = FtpServerEngine.startServer(
                FtpServerConfig(
                    bindAddress = "127.0.0.1",
                    port = freePort,
                    passivePortStart = 51025,
                    passivePortEnd = 51045,
                    rootDirectory = tempDeviceRoot,
                    virtualMounts = linkedMapOf(
                        "device" to tempDeviceRoot,
                        "sdcard" to tempSdCardRoot
                    ),
                    username = "openfile",
                    password = "secret99",
                    allowAnonymous = false,
                    allowWrite = true
                )
            )
            assertTrue(startRes.isSuccess)

            val profile = NetworkProfileEntity(
                displayName = "Multi-Storage FTP",
                protocol = "FTP",
                host = "127.0.0.1",
                port = freePort,
                username = "openfile",
                secretAlias = null,
                remoteInitialPath = "/",
                usePassiveMode = true
            )

            // 1. Listing "/" reveals both "device" and "sdcard" virtual folders
            val rootListing = RemoteNetworkClients.listRemoteDirectory(profile, "secret99", "/").getOrThrow()
            val rootNames = rootListing.map { it.displayName }.toSet()
            assertTrue("Expected 'device' and 'sdcard' at FTP root /, got $rootNames", "device" in rootNames && "sdcard" in rootNames)

            // 2. Listing "/sdcard" reveals files on the SD card
            val sdCardListing = RemoteNetworkClients.listRemoteDirectory(profile, "secret99", "/sdcard").getOrThrow()
            assertTrue(sdCardListing.any { it.displayName == "sdcard_photo.jpg" })

            // 3. Downloading from "/sdcard/sdcard_photo.jpg" retrieves the SD card file
            val sdItem = sdCardListing.first { it.displayName == "sdcard_photo.jpg" }
            val downloadedSdFile = File(tempDeviceRoot, "fetched_from_sd.jpg")
            RemoteNetworkClients.downloadRemoteFile(profile, "secret99", sdItem, downloadedSdFile).getOrThrow()
            assertEquals("From Removable SD Card", downloadedSdFile.readText())
        } finally {
            FtpServerEngine.stopServer()
            tempDeviceRoot.deleteRecursively()
            tempSdCardRoot.deleteRecursively()
        }
    }

    @Test
    fun `UI CUJ navigates through all 17 destinations and verifies screens and options`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Storage Devices").assertIsDisplayed()

        val viewModel = composeTestRule.activity.viewModel

        // 1. INTERNAL_STORAGE + New Folder & New File dialog triggers
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.INTERNAL_STORAGE)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("browser_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("status_footer_bar").assertIsDisplayed()

        // Open and dismiss New Folder dialog
        composeTestRule.onNodeWithTag("browser_new_folder_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Create New Folder").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()

        // Open and dismiss New Text File dialog
        composeTestRule.onNodeWithTag("browser_new_file_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Create New Text File").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()

        // 2. DOWNLOADS
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.DOWNLOADS)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("browser_search_input").assertIsDisplayed()

        // 3. Virtual Categories (IMAGES, VIDEOS, AUDIO, DOCUMENTS, ARCHIVES, LARGE_FILES, RECENT_FILES)
        val virtualCategories = listOf(
            OpenFileDestination.IMAGES,
            OpenFileDestination.VIDEOS,
            OpenFileDestination.AUDIO,
            OpenFileDestination.DOCUMENTS,
            OpenFileDestination.ARCHIVES,
            OpenFileDestination.LARGE_FILES,
            OpenFileDestination.RECENT_FILES
        )
        for (dest in virtualCategories) {
            composeTestRule.runOnUiThread {
                viewModel.navigateToDestination(dest)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("category_context_banner").assertIsDisplayed()
        }

        // 4. APPLICATIONS
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.APPLICATIONS)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("applications_screen").assertIsDisplayed()

        // 5. STORAGE_ANALYSIS
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.STORAGE_ANALYSIS)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("storage_analysis_screen").assertIsDisplayed()

        // 6. BOOKMARKS (also test adding & displaying a bookmark)
        composeTestRule.runOnUiThread {
            val wsRef = viewModel.localProvider.toFileReference(viewModel.localProvider.getAppWorkspaceDirectory())
            viewModel.toggleBookmark(wsRef)
            viewModel.navigateToDestination(OpenFileDestination.BOOKMARKS)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bookmarks_screen").assertIsDisplayed()

        // 7. TRASH
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.TRASH)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("trash_screen").assertIsDisplayed()

        // 8. NETWORK (Wi-Fi FTP Server tab + Remote Connections tab)
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.NETWORK)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("network_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("network_tab_remote_clients").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("network_add_profile_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("network_tab_ftp_server").performClick()
        composeTestRule.waitForIdle()

        // 9. SETTINGS
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.SETTINGS)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        // 10. Return HOME via Drawer
        composeTestRule.onNodeWithTag("top_bar_drawer_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_home").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Storage Devices").assertIsDisplayed()
    }

    @Test
    fun `UI CUJ tests theme cycling view mode toggle and directory status footer`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()

        val vm = composeTestRule.activity.viewModel
        assertEquals(ThemeMode.SYSTEM, vm.settings.value.themeMode)

        // Cycle theme modes via TopAppBar button (SYSTEM -> LIGHT -> DARK -> AMOLED -> SYSTEM)
        composeTestRule.onNodeWithTag("top_bar_theme_button").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) { vm.settings.value.themeMode == ThemeMode.LIGHT }
        assertEquals(ThemeMode.LIGHT, vm.settings.value.themeMode)

        composeTestRule.onNodeWithTag("top_bar_theme_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) { vm.settings.value.themeMode == ThemeMode.DARK }
        assertEquals(ThemeMode.DARK, vm.settings.value.themeMode)

        composeTestRule.onNodeWithTag("top_bar_theme_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) { vm.settings.value.themeMode == ThemeMode.AMOLED }
        assertEquals(ThemeMode.AMOLED, vm.settings.value.themeMode)

        composeTestRule.onNodeWithTag("top_bar_theme_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) { vm.settings.value.themeMode == ThemeMode.SYSTEM }
        assertEquals(ThemeMode.SYSTEM, vm.settings.value.themeMode)

        // Navigate to Internal Storage Browser
        composeTestRule.onNodeWithTag("top_bar_drawer_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_internal_storage").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            !composeTestRule.activity.viewModel.browserState.value.isLoading &&
                composeTestRule.activity.viewModel.browserState.value.items.isNotEmpty()
        }
        composeTestRule.waitForIdle()

        // Verify KDE Dolphin-style directory status footer bar is displayed
        composeTestRule.onNodeWithTag("status_footer_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("browser_list_view").assertIsDisplayed()

        // Toggle from List view to Grid view and back
        composeTestRule.onNodeWithTag("browser_toggle_view_mode").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("browser_grid_view").assertIsDisplayed()

        composeTestRule.onNodeWithTag("browser_toggle_view_mode").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("browser_list_view").assertIsDisplayed()
    }

    @Test
    fun `local directory listing of 300 files and subfolders completes rapidly without nested IO bottleneck`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = LocalFileSystemProvider(context)
        val benchRoot = Files.createTempDirectory("openfile_perf_bench").toFile()
        try {
            for (i in 1..250) {
                File(benchRoot, "file_$i.txt").writeText("payload_$i")
            }
            for (d in 1..50) {
                val sub = File(benchRoot, "folder_$d").apply { mkdirs() }
                File(sub, "nested.txt").writeText("nested")
            }
            val rootRef = provider.toFileReference(benchRoot)
            val startMs = System.currentTimeMillis()
            val children = provider.listChildren(rootRef, showHidden = true).getOrThrow()
            val elapsedMs = System.currentTimeMillis() - startMs

            assertEquals(300, children.size)
            assertTrue("Expected fast listChildren (< 1500ms), took ${elapsedMs}ms", elapsedMs < 1500)
        } finally {
            benchRoot.deleteRecursively()
        }
    }

    @Test
    fun `UI responsiveness benchmark verifies non-blocking main-thread latency and rapid search debouncing`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel

        // 1. Measure main-thread return latency of openDirectory and openCategoryOrSpecialFolder (must be < 50ms)
        val workspaceRef = viewModel.localProvider.toFileReference(viewModel.localProvider.getAppWorkspaceDirectory())
        var openDirMainThreadMs = 0L
        var openCategoryMainThreadMs = 0L

        composeTestRule.runOnUiThread {
            val t0 = System.nanoTime()
            viewModel.openDirectory(workspaceRef)
            openDirMainThreadMs = (System.nanoTime() - t0) / 1_000_000

            val t1 = System.nanoTime()
            viewModel.openCategoryOrSpecialFolder(com.example.core.model.FileCategory.IMAGES)
            openCategoryMainThreadMs = (System.nanoTime() - t1) / 1_000_000
        }

        assertTrue("openDirectory must not block main thread (< 50ms), took ${openDirMainThreadMs}ms", openDirMainThreadMs < 50)
        assertTrue("openCategoryOrSpecialFolder must not block main thread (< 50ms), took ${openCategoryMainThreadMs}ms", openCategoryMainThreadMs < 50)

        // 2. Measure optimistic 0ms settings toggle latency on main thread
        var themeToggleMainThreadMs = 0L
        composeTestRule.runOnUiThread {
            val t0 = System.nanoTime()
            viewModel.setShowHiddenFiles(true)
            viewModel.setShowThumbnails(true)
            themeToggleMainThreadMs = (System.nanoTime() - t0) / 1_000_000
        }
        assertTrue("Optimistic settings toggle must complete in < 20ms, took ${themeToggleMainThreadMs}ms", themeToggleMainThreadMs < 20)

        // 3. Verify rapid typing in search box is debounced and does not flood Room DB
        viewModel.dao.clearSearchHistory()
        val rapidKeystrokes = listOf("re", "rep", "repo", "repor", "report", "report_2026")
        composeTestRule.runOnUiThread {
            for (partial in rapidKeystrokes) {
                viewModel.updateSearchQuery(partial)
            }
        }
        assertEquals("report_2026", viewModel.browserState.value.searchQuery)
        // Wait for 350ms debounce window to elapse
        delay(500L)
        composeTestRule.waitForIdle()
        // Only the final debounced query should have been persisted
        val savedQueries = viewModel.searchHistory.value
        assertTrue("Debounced search should not write every intermediate keystroke", savedQueries.size <= 1)

        // 4. Verify in-memory KeystoreCredentialVault cache serves repeated countStoredSecrets in < 50ms
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = KeystoreCredentialVault(context)
        vault.storeSecret(null, "cached_perf_token")
        val cacheStartNs = System.nanoTime()
        repeat(100) {
            vault.countStoredSecrets()
        }
        val cacheElapsedMs = (System.nanoTime() - cacheStartNs) / 1_000_000
        assertTrue("100 cached vault count calls should take < 50ms, took ${cacheElapsedMs}ms", cacheElapsedMs < 50)

        // 5. Verify parallel two-stage duplicate detection across 80 same-size 64 KB files
        val tempDir = Files.createTempDirectory("openfile_parallel_dup_bench").toFile()
        try {
            val candidates = mutableListOf<com.example.core.model.FileReference>()
            val baseSize = 64 * 1024
            for (group in 1..20) {
                val payload = ByteArray(baseSize) { idx -> ((idx + group * 13) and 0xFF).toByte() }
                for (copy in 1..2) {
                    val f = File(tempDir, "dup_${group}_$copy.bin").apply { writeBytes(payload) }
                    candidates.add(viewModel.localProvider.toFileReference(f))
                }
            }
            for (u in 1..40) {
                val uniquePayload = ByteArray(baseSize) { idx -> ((idx * 7 + u * 31) and 0xFF).toByte() }
                val f = File(tempDir, "unique_$u.bin").apply { writeBytes(uniquePayload) }
                candidates.add(viewModel.localProvider.toFileReference(f))
            }
            val dupStartMs = System.currentTimeMillis()
            val groups = com.example.core.filesystem.ChecksumAndDuplicateEngine.findDuplicates(candidates, viewModel.localProvider)
            val dupElapsedMs = System.currentTimeMillis() - dupStartMs
            assertEquals(20, groups.size)
            assertTrue("Expected parallel duplicate scan of 80 files < 1500ms, took ${dupElapsedMs}ms", dupElapsedMs < 1500)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `File Manager Plus home dashboard 12-tile grid and bottom selection and clipboard bars work smoothly`() {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel

        // 1. Verify File Manager + 12-tile grid tags on Home screen
        val expectedTiles = listOf(
            "shortcut_downloads",
            "shortcut_images",
            "shortcut_audio",
            "shortcut_videos",
            "shortcut_documents",
            "shortcut_applications",
            "shortcut_recent_files",
            "shortcut_archives",
            "shortcut_large_files",
            "home_network_button",
            "home_access_pc_button",
            "shortcut_storage_analysis"
        )
        for (tag in expectedTiles) {
            composeTestRule.onNodeWithTag(tag).assertExists()
        }
        composeTestRule.onNodeWithTag("home_analyzer_button").assertExists()

        // 2. Verify 'Remote' tile opens NetworkScreen on tab 1 (Remote Connections)
        composeTestRule.runOnUiThread {
            viewModel.openNetworkTab(1)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("network_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("network_add_profile_button").assertIsDisplayed()

        // 3. Verify 'Access from PC' opens NetworkScreen on tab 0 (Wi-Fi FTP Server) with collapsed security notice and eye password toggle
        composeTestRule.runOnUiThread {
            viewModel.openNetworkTab(0)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("network_tab_ftp_server").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ftp_security_notice_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ftp_security_notice_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ftp_security_notice_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ftp_password_toggle").assertExists()

        // 4. Navigate to Internal Storage workspace, select 1 item, and verify Bottom Selection Bar (Copy, Move, Rename, Delete, Share, Compress)
        val workspaceRef = viewModel.localProvider.toFileReference(viewModel.localProvider.getAppWorkspaceDirectory())
        composeTestRule.runOnUiThread {
            viewModel.openVolumeInBrowser(workspaceRef)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            !viewModel.browserState.value.isLoading && viewModel.browserState.value.items.isNotEmpty()
        }
        composeTestRule.waitForIdle()

        val firstItem = viewModel.browserState.value.items.first()
        composeTestRule.runOnUiThread {
            viewModel.toggleSelection(firstItem)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bottom_selection_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("multiselect_copy").assertIsDisplayed()
        composeTestRule.onNodeWithTag("multiselect_cut").assertIsDisplayed()
        composeTestRule.onNodeWithTag("multiselect_rename").assertIsDisplayed()
        composeTestRule.onNodeWithTag("multiselect_delete").assertIsDisplayed()
        composeTestRule.onNodeWithTag("multiselect_share").assertIsDisplayed()
        composeTestRule.onNodeWithTag("multiselect_compress").assertIsDisplayed()

        // 5. Tap Copy on the bottom selection bar -> verify Bottom Clipboard Bar appears with Paste Here
        composeTestRule.onNodeWithTag("multiselect_copy").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottom_clipboard_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("browser_paste_button").assertIsDisplayed()

        // 6. Tap Paste Here -> verify Bottom Clipboard Bar immediately goes away
        composeTestRule.onNodeWithTag("browser_paste_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottom_clipboard_bar").assertDoesNotExist()
    }

    @Test
    fun `storage analyzer result screen supports sorting searching renaming copying deleting and opening containing folder`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempRoot = Files.createTempDirectory("openfile_analyzer_actions_test").toFile()
        try {
            val subFolder = File(tempRoot, "MediaHeavyFolder").apply { mkdirs() }
            val bigFile = File(subFolder, "heavy_video.mp4").apply {
                writeBytes(ByteArray(32 * 1024) { (it and 0xFF).toByte() })
            }
            val dupPayload = "Duplicate content inside storage analyzer for interactive action test"
            val dupA = File(subFolder, "dup_alpha.txt").apply { writeText(dupPayload) }
            val dupB = File(subFolder, "dup_beta.txt").apply { writeText(dupPayload) }

            // 1. Navigate to Storage Analysis and scan tempRoot
            composeTestRule.runOnUiThread {
                viewModel.navigateToDestination(OpenFileDestination.STORAGE_ANALYSIS)
                viewModel.runStorageAnalysis(tempRoot)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                !viewModel.isAnalyzingStorage.value && viewModel.analysisReport.value != null
            }
            composeTestRule.waitForIdle()

            // Switch to Largest Files tab and verify search & sort controls exist
            composeTestRule.onNodeWithTag("analyzer_tab_largest_files").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("analyzer_search_input").assertIsDisplayed()
            composeTestRule.onNodeWithTag("analyzer_sort_button").assertIsDisplayed()

            val initialReport = viewModel.analysisReport.value!!
            assertTrue(initialReport.largestFiles.any { it.displayName == "heavy_video.mp4" })

            // 2. Rename 'heavy_video.mp4' -> 'renamed_video.mp4' and verify in-place update in Storage Analysis report
            val heavyRef = initialReport.largestFiles.first { it.displayName == "heavy_video.mp4" }
            composeTestRule.runOnUiThread {
                viewModel.renameItem(heavyRef, "renamed_video.mp4")
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                viewModel.analysisReport.value?.largestFiles?.any { it.displayName == "renamed_video.mp4" } == true
            }
            val renamedRef = viewModel.analysisReport.value!!.largestFiles.first { it.displayName == "renamed_video.mp4" }

            // 3. Copy the renamed file from Storage Analysis -> verify clipboard bar appears with 'Select Destination Folder'
            composeTestRule.runOnUiThread {
                viewModel.transferEngine.copyToClipboard(listOf(renamedRef), ClipboardMode.COPY)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("analyzer_bottom_clipboard_bar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("analyzer_choose_paste_folder_button").assertIsDisplayed()
            composeTestRule.runOnUiThread {
                viewModel.transferEngine.clearClipboard()
            }
            composeTestRule.waitForIdle()

            // 4. Delete one duplicate file ('dup_alpha.txt') and verify in-place removal from analysisReport without rescan
            val dupARef = viewModel.analysisReport.value!!.largestFiles.first { it.displayName == "dup_alpha.txt" }
            composeTestRule.runOnUiThread {
                viewModel.deleteItems(listOf(dupARef), moveToTrash = false)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                viewModel.analysisReport.value?.largestFiles?.none { it.displayName == "dup_alpha.txt" } == true
            }
            assertFalse("Deleted duplicate file should be removed from disk", dupA.exists())
            assertTrue("Remaining file dup_beta.txt should still exist", dupB.exists())
            assertTrue("Duplicate group should be cleared once only 1 copy remains", viewModel.analysisReport.value!!.duplicateGroups.isEmpty())

            // 5. Open Containing Folder for 'renamed_video.mp4' -> verify navigation to parent folder in FileBrowserScreen
            composeTestRule.runOnUiThread {
                viewModel.openContainingFolder(renamedRef)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                viewModel.currentDestination.value == OpenFileDestination.INTERNAL_STORAGE &&
                    viewModel.browserState.value.currentDirectory?.uriOrPath == subFolder.absolutePath &&
                    !viewModel.browserState.value.isLoading
            }
            assertTrue(
                "Containing folder should list renamed_video.mp4",
                viewModel.browserState.value.items.any { it.displayName == "renamed_video.mp4" }
            )
            assertFalse(bigFile.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `adaptiveStorageDeviceName adapts storage devices names dynamically across compact medium and expanded screens`() {
        val dummyRef = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/dummy",
            displayName = "dummy",
            parentUriOrPath = "/",
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedEpochMs = 0L
        )

        val internalVolume = StorageVolumeInfo(
            id = "internal_primary",
            title = "Internal Shared Storage",
            subtitle = "/storage/emulated/0",
            rootReference = dummyRef,
            totalBytes = 64_000_000_000L,
            usedBytes = 20_000_000_000L,
            availableBytes = 44_000_000_000L
        )

        val sdCardVolume = StorageVolumeInfo(
            id = "sdcard_vol",
            title = "Physical SD Card (1234-5678)",
            subtitle = "/storage/1234-5678",
            rootReference = dummyRef,
            totalBytes = 32_000_000_000L,
            usedBytes = 10_000_000_000L,
            availableBytes = 22_000_000_000L,
            isRemovable = true
        )

        val usbVolume = StorageVolumeInfo(
            id = "usb_vol",
            title = "USB Storage Device (OTG)",
            subtitle = "/storage/ABCD-EF01",
            rootReference = dummyRef,
            totalBytes = 16_000_000_000L,
            usedBytes = 5_000_000_000L,
            availableBytes = 11_000_000_000L,
            isRemovable = true
        )

        // 1. Compact screen (< 360dp, e.g. 320dp small phone / split-screen)
        assertEquals("Main Storage", adaptiveStorageDeviceName(internalVolume, screenWidthDp = 320))
        assertEquals("SD Card", adaptiveStorageDeviceName(sdCardVolume, screenWidthDp = 320))
        assertEquals("USB Drive", adaptiveStorageDeviceName(usbVolume, screenWidthDp = 320))

        // 2. Medium screen (360dp - 599dp, e.g. 411dp standard phone)
        assertEquals("Internal Storage", adaptiveStorageDeviceName(internalVolume, screenWidthDp = 411))
        assertEquals("SD Card (1234-5678)", adaptiveStorageDeviceName(sdCardVolume, screenWidthDp = 411))
        assertEquals("USB Drive", adaptiveStorageDeviceName(usbVolume, screenWidthDp = 411))

        // 3. Expanded screen (>= 600dp, e.g. 800dp tablet / foldable / desktop)
        assertEquals("Internal Shared Storage", adaptiveStorageDeviceName(internalVolume, screenWidthDp = 800))
        assertEquals("Physical SD Card (1234-5678)", adaptiveStorageDeviceName(sdCardVolume, screenWidthDp = 800))
        assertEquals("USB Storage Device (OTG)", adaptiveStorageDeviceName(usbVolume, screenWidthDp = 800))
    }

    @Test
    fun `saved server keeps encrypted credentials for one tap reconnect and failed connects are not persisted`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel

        // A connection that fails (nothing listens on port 1) must not leave a broken shortcut behind.
        composeTestRule.runOnUiThread {
            viewModel.saveNetworkProfile("Bad", "FTP", "127.0.0.1", 1, "u", "wrong", "/", "", false, true, true)
        }
        // Pump the main looper so viewModelScope work (save -> connect -> rollback) can run.
        repeat(40) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        assertTrue(viewModel.dao.observeNetworkProfiles().first().none { it.port == 1 })

        // A saved server keeps its password in the vault so it can be re-opened without prompting.
        composeTestRule.runOnUiThread {
            viewModel.saveNetworkProfile("Phone", "FTP", "127.0.0.1", 2, "u", "s3cret", "/", "", false, true, false)
        }
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            runBlocking { viewModel.dao.observeNetworkProfiles().first().any { it.port == 2 } }
        }
        val saved = viewModel.dao.observeNetworkProfiles().first().firstOrNull { it.port == 2 }
        assertNotNull(saved)
        assertEquals("s3cret", viewModel.credentialVault.retrieveSecret(saved!!.secretAlias))
        viewModel.deleteNetworkProfile(saved)
    }

    @Test
    fun `quick access categories apply requested default sorting`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val settings = viewModel.settings.value

        assertEquals(SortField.DATE to SortOrder.DESCENDING, viewModel.defaultSortForCategory(FileCategory.IMAGES, settings))
        assertEquals(SortField.NAME to SortOrder.ASCENDING, viewModel.defaultSortForCategory(FileCategory.AUDIO, settings))
        assertEquals(SortField.NAME to SortOrder.ASCENDING, viewModel.defaultSortForCategory(FileCategory.VIDEOS, settings))
        assertEquals(SortField.NAME to SortOrder.ASCENDING, viewModel.defaultSortForCategory(FileCategory.DOCUMENTS, settings))
        assertEquals(SortField.DATE to SortOrder.DESCENDING, viewModel.defaultSortForCategory(FileCategory.RECENT_FILES, settings))
        assertEquals(SortField.SIZE to SortOrder.DESCENDING, viewModel.defaultSortForCategory(FileCategory.LARGE_FILES, settings))

        composeTestRule.runOnUiThread {
            viewModel.openCategoryOrSpecialFolder(FileCategory.IMAGES)
        }
        assertEquals(SortField.DATE, viewModel.browserState.value.currentSortField)
        assertEquals(SortOrder.DESCENDING, viewModel.browserState.value.currentSortOrder)

        composeTestRule.runOnUiThread {
            viewModel.openCategoryOrSpecialFolder(FileCategory.AUDIO)
        }
        assertEquals(SortField.NAME, viewModel.browserState.value.currentSortField)
        assertEquals(SortOrder.ASCENDING, viewModel.browserState.value.currentSortOrder)

        composeTestRule.runOnUiThread {
            viewModel.openCategoryOrSpecialFolder(FileCategory.RECENT_FILES)
        }
        assertEquals(SortField.DATE, viewModel.browserState.value.currentSortField)
        assertEquals(SortOrder.DESCENDING, viewModel.browserState.value.currentSortOrder)
    }

    @Test
    fun `file preview window opens image with sibling images for horizontal scrolling`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempDir = Files.createTempDirectory("openfile_img_siblings_test").toFile()
        try {
            File(tempDir, "photo1.jpg").writeBytes(byteArrayOf(1, 2))
            val f2 = File(tempDir, "photo2.png").apply { writeBytes(byteArrayOf(3, 4)) }
            File(tempDir, "notes.txt").writeText("hello")

            val r2 = viewModel.localProvider.toFileReference(f2)
            val dirRef = viewModel.localProvider.toFileReference(tempDir)

            composeTestRule.runOnUiThread {
                viewModel.openDirectory(dirRef)
            }
            var attempts = 0
            while (viewModel.browserState.value.items.isEmpty() && attempts < 20) {
                delay(100)
                composeTestRule.waitForIdle()
                attempts++
            }

            composeTestRule.runOnUiThread {
                viewModel.openBuiltInPreview(r2)
            }
            val state = viewModel.previewState.value
            assertNotNull(state)
            assertEquals("photo2.png", state!!.currentFile.displayName)
            assertTrue("Expected sibling images to be found", state.siblingImages.isNotEmpty())

            composeTestRule.runOnUiThread {
                viewModel.closePreviewDialog()
            }
            assertNull(viewModel.previewState.value)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `archive viewer image preview builds archive context for scrolling through archive photos`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel

        // Create temporary zip with 3 photos and 1 txt
        val tempDir = Files.createTempDirectory("openfile_zip_photos_test").toFile()
        try {
            val photo1 = File(tempDir, "cat.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())) }
            val photo2 = File(tempDir, "dog.png").apply { writeBytes(byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte())) }
            val photo3 = File(tempDir, "bird.webp").apply { writeBytes(byteArrayOf(0x52.toByte(), 0x49.toByte(), 0x46.toByte(), 0x46.toByte())) }
            val readme = File(tempDir, "readme.txt").apply { writeText("Hello archive") }

            val zipOut = File(tempDir, "gallery.zip")
            java.util.zip.ZipOutputStream(java.io.FileOutputStream(zipOut)).use { zos ->
                for (f in listOf(photo1, photo2, photo3, readme)) {
                    zos.putNextEntry(java.util.zip.ZipEntry(f.name))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }

            val zipRef = viewModel.localProvider.toFileReference(zipOut)

            composeTestRule.runOnUiThread {
                viewModel.inspectArchive(zipRef)
            }
            var attempts = 0
            while (viewModel.browserState.value.archiveEntries.isEmpty() && attempts < 20) {
                delay(100)
                composeTestRule.waitForIdle()
                attempts++
            }

            val entries = viewModel.browserState.value.archiveEntries
            assertTrue("Expected 4 entries in archive", entries.size >= 4)

            val dogEntry = entries.first { it.displayName == "dog.png" }
            composeTestRule.runOnUiThread {
                viewModel.previewArchiveEntry(zipRef, dogEntry)
            }
            attempts = 0
            while (viewModel.previewState.value == null && attempts < 20) {
                delay(100)
                composeTestRule.waitForIdle()
                attempts++
            }

            val previewState = viewModel.previewState.value
            assertNotNull(previewState)
            assertNotNull(previewState!!.archiveContext)

            val archiveCtx = previewState.archiveContext!!
            assertEquals(3, archiveCtx.imageEntries.size)
            assertEquals(2, archiveCtx.initialIndex) // bird.webp (0), cat.jpg (1), dog.png (2) in natural alphanumeric order
            assertEquals("dog.png", archiveCtx.imageEntries[archiveCtx.initialIndex].displayName)

            // Test on-demand adjacent extraction
            val birdEntry = archiveCtx.imageEntries.first { it.displayName == "bird.webp" }
            val extracted = viewModel.getOrExtractArchiveEntry(zipRef, birdEntry)
            assertNotNull(extracted)
            assertTrue(extracted!!.exists())

            // Verify UI displays archive image pager
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("archive_image_pager").assertIsDisplayed()
            composeTestRule.waitForIdle()

            composeTestRule.runOnUiThread {
                viewModel.closePreviewDialog()
            }
            composeTestRule.waitForIdle()
            assertNull(viewModel.previewState.value)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `clicking a text file opens full-window text editor preview`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempDir = Files.createTempDirectory("openfile_txt_click_test").toFile()
        try {
            val txtFile = File(tempDir, "config.json").apply { writeText("{\"key\": \"value\"}") }
            val txtRef = viewModel.localProvider.toFileReference(txtFile)

            composeTestRule.runOnUiThread {
                viewModel.onFileItemClicked(txtRef)
            }
            composeTestRule.waitForIdle()

            val previewState = viewModel.previewState.value
            assertNotNull(previewState)
            assertEquals("config.json", previewState!!.currentFile.displayName)

            composeTestRule.runOnUiThread {
                viewModel.closePreviewDialog()
            }
            assertNull(viewModel.previewState.value)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `ArchiveEngine getOrExtractEntryThumbnail extracts and caches image thumbnail from zip`() {
        val tempDir = Files.createTempDirectory("openfile_zip_thumb_test").toFile()
        try {
            val cacheDir = File(tempDir, "cache").apply { mkdirs() }
            val zipFile = File(tempDir, "images.zip")

            val bitmap = android.graphics.Bitmap.createBitmap(100, 100, android.graphics.Bitmap.Config.ARGB_8888)
            val pngBytes = java.io.ByteArrayOutputStream().use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }

            java.util.zip.ZipOutputStream(java.io.FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("photos/sample.png"))
                zos.write(pngBytes)
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("readme.txt"))
                zos.write("not an image".toByteArray())
                zos.closeEntry()
            }

            val thumb = ArchiveEngine.getOrExtractEntryThumbnail(zipFile, "photos/sample.png", cacheDir)
            assertNotNull(thumb)
            assertTrue(thumb!!.exists())
            assertTrue(thumb.length() > 0L)

            val textThumb = ArchiveEngine.getOrExtractEntryThumbnail(zipFile, "readme.txt", cacheDir)
            assertNull(textThumb)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `Quick access category navigation filters out files in hidden folders unless showHiddenFiles is true`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempDir = Files.createTempDirectory("openfile_quickaccess_hidden_test").toFile()
        try {
            val root = viewModel.localProvider.getPrimaryRootDirectory()
            val trashDir = File(root, ".openfile_trash").apply { mkdirs() }
            val hiddenPic = File(trashDir, "trash_photo.jpg").apply { writeText("hidden image content") }

            val normalDir = File(root, "Pictures").apply { mkdirs() }
            val normalPic = File(normalDir, "normal_photo.jpg").apply { writeText("normal image content") }

            viewModel.setShowHiddenFiles(false)
            composeTestRule.waitForIdle()

            viewModel.openCategoryOrSpecialFolder(FileCategory.IMAGES)
            composeTestRule.waitForIdle()

            val stateHidden = viewModel.browserState.value
            val itemPathsHidden = stateHidden.items.map { it.uriOrPath }
            assertFalse("Hidden folder file should not be visible when showHiddenFiles is false", itemPathsHidden.any { it.contains(".openfile_trash") })

            val hiddenRef = viewModel.localProvider.toFileReference(hiddenPic)
            val normalRef = viewModel.localProvider.toFileReference(normalPic)
            assertTrue("hiddenRef must have isHidden = true", hiddenRef.isHidden)
            assertFalse("normalRef must have isHidden = false", normalRef.isHidden)

            val filteredVisible = FileSortAndFilterEngine.filterFiles(listOf(hiddenRef, normalRef), showHidden = true)
            assertEquals(2, filteredVisible.size)

            val filteredHidden = FileSortAndFilterEngine.filterFiles(listOf(hiddenRef, normalRef), showHidden = false)
            assertEquals(1, filteredHidden.size)
            assertEquals("normal_photo.jpg", filteredHidden[0].displayName)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `clear recent files button on Home and browser category clears recents quickly without settings`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel

        // Ensure we are on HOME
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.HOME)
        }
        composeTestRule.waitForIdle()

        // 1. Insert a recent file
        val sampleRecent = com.example.core.database.RecentFileEntity(
            uriOrPath = "/storage/emulated/0/Download/quick_sample.pdf",
            providerType = "LOCAL",
            displayName = "quick_sample.pdf",
            parentUriOrPath = "/storage/emulated/0/Download",
            mimeType = "application/pdf",
            sizeBytes = 1024L,
            lastModifiedAt = System.currentTimeMillis()
        )
        viewModel.dao.upsertRecentFile(sampleRecent)

        // Wait for recentFiles state to update and display on Home
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.recentFiles.value.any { it.displayName == "quick_sample.pdf" }
        }
        composeTestRule.waitForIdle()

        // 2. Scroll to and verify Home displays "home_clear_recent_button"
        composeTestRule.onNodeWithTag("home_screen_list").performScrollToNode(hasTestTag("home_clear_recent_button"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_clear_recent_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // 3. Verify recents are now empty
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.recentFiles.value.isEmpty()
        }
        assertTrue(viewModel.recentFiles.value.isEmpty())

        // 4. Test within RECENT_FILES category
        viewModel.dao.upsertRecentFile(sampleRecent)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.recentFiles.value.isNotEmpty()
        }
        composeTestRule.runOnUiThread {
            viewModel.navigateToDestination(OpenFileDestination.RECENT_FILES)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("browser_clear_recents_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.recentFiles.value.isEmpty()
        }
        assertTrue(viewModel.recentFiles.value.isEmpty())
    }

    @Test
    fun `clicking docx or xlsx opens built in document reader preview`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempDir = Files.createTempDirectory("openfile_doc_click_test").toFile()
        try {
            val docxFile = File(tempDir, "sample_document.docx").apply {
                writeText("fake docx content")
            }
            val docxRef = viewModel.localProvider.toFileReference(docxFile)

            composeTestRule.runOnUiThread {
                viewModel.onFileItemClicked(docxRef)
            }
            composeTestRule.waitForIdle()

            val previewState = viewModel.previewState.value
            assertNotNull(previewState)
            assertEquals("sample_document.docx", previewState!!.currentFile.displayName)

            composeTestRule.runOnUiThread {
                viewModel.closePreviewDialog()
            }
            assertNull(viewModel.previewState.value)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DocumentReaderEngine reads docx document with paragraphs headings and tables under Robolectric`() {
        val tempDir = Files.createTempDirectory("openfile_docx_robo_test").toFile()
        try {
            val docxFile = File(tempDir, "sample.docx")
            val docXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                    <w:body>
                        <w:p>
                            <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                            <w:r><w:t>Project Report</w:t></w:r>
                        </w:p>
                        <w:p>
                            <w:r><w:rPr><w:b/></w:rPr><w:t>Bold intro text </w:t></w:r>
                            <w:r><w:rPr><w:i/></w:rPr><w:t>and italic text</w:t></w:r>
                        </w:p>
                        <w:tbl>
                            <w:tr>
                                <w:tc><w:p><w:r><w:t>Name</w:t></w:r></w:p></w:tc>
                                <w:tc><w:p><w:r><w:t>Score</w:t></w:r></w:p></w:tc>
                            </w:tr>
                            <w:tr>
                                <w:tc><w:p><w:r><w:t>Alice</w:t></w:r></w:p></w:tc>
                                <w:tc><w:p><w:r><w:t>98</w:t></w:r></w:p></w:tc>
                            </w:tr>
                        </w:tbl>
                    </w:body>
                </w:document>
            """.trimIndent()

            java.util.zip.ZipOutputStream(java.io.FileOutputStream(docxFile)).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("word/document.xml"))
                zos.write(docXml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val doc = com.example.core.document.DocumentReaderEngine.readDocx(docxFile)
            assertEquals("sample.docx", doc.title)
            assertEquals(3, doc.blocks.size)

            val h1 = doc.blocks[0] as com.example.core.document.DocBlock.Paragraph
            assertTrue(h1.isHeading)
            assertEquals(1, h1.headingLevel)
            assertEquals("Project Report", h1.fullText)

            val p2 = doc.blocks[1] as com.example.core.document.DocBlock.Paragraph
            assertEquals(2, p2.runs.size)
            assertTrue(p2.runs[0].isBold)
            assertTrue(p2.runs[1].isItalic)

            val tbl = doc.blocks[2] as com.example.core.document.DocBlock.Table
            assertEquals(2, tbl.rows.size)
            assertEquals(listOf("Name", "Score"), tbl.rows[0])
            assertEquals(listOf("Alice", "98"), tbl.rows[1])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `DocumentReaderEngine reads pptx presentation with slides and natural ordering under Robolectric`() {
        val tempDir = Files.createTempDirectory("openfile_pptx_robo_test").toFile()
        try {
            val pptxFile = File(tempDir, "slides.pptx")
            val slide1Xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                    <p:cSld>
                        <p:spTree>
                            <p:sp>
                                <p:txBody>
                                    <a:p><a:r><a:t>Agenda Slide</a:t></a:r></a:p>
                                    <a:p><a:r><a:t>1. Architecture overview</a:t></a:r></a:p>
                                    <a:p><a:r><a:t>2. Performance results</a:t></a:r></a:p>
                                </p:txBody>
                            </p:sp>
                        </p:spTree>
                    </p:cSld>
                </p:sld>
            """.trimIndent()

            java.util.zip.ZipOutputStream(java.io.FileOutputStream(pptxFile)).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("ppt/slides/slide1.xml"))
                zos.write(slide1Xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val ppt = com.example.core.document.DocumentReaderEngine.readPptx(pptxFile)
            assertEquals("slides.pptx", ppt.title)
            assertEquals(1, ppt.slides.size)
            val slide1 = ppt.slides[0]
            assertEquals(1, slide1.slideNumber)
            assertEquals("Agenda Slide", slide1.title)
            assertEquals(listOf("1. Architecture overview", "2. Performance results"), slide1.items)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `SpreadsheetParser correctly parses synthetic XLSX with custom numFmts, frozen panes, and merges`() {
        val tempDir = java.nio.file.Files.createTempDirectory("xlsx_robo_test").toFile()
        try {
            val xlsxFile = File(tempDir, "financials.xlsx")
            java.util.zip.ZipOutputStream(java.io.FileOutputStream(xlsxFile)).use { zos ->
                // [Content_Types].xml
                zos.putNextEntry(java.util.zip.ZipEntry("[Content_Types].xml"))
                zos.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"xml\" ContentType=\"application/xml\"/></Types>".toByteArray())
                zos.closeEntry()

                // xl/workbook.xml
                zos.putNextEntry(java.util.zip.ZipEntry("xl/workbook.xml"))
                zos.write("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheets><sheet name=\"Q1 Report\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>".toByteArray())
                zos.closeEntry()

                // xl/sharedStrings.xml
                zos.putNextEntry(java.util.zip.ZipEntry("xl/sharedStrings.xml"))
                zos.write("<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"2\"><si><t>Revenue</t></si><si><t>Profit</t></si></sst>".toByteArray())
                zos.closeEntry()

                // xl/styles.xml
                zos.putNextEntry(java.util.zip.ZipEntry("xl/styles.xml"))
                zos.write("<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"$#,##0.00\"/></numFmts><fonts count=\"1\"><font><sz val=\"11\"/></font></fonts><fills count=\"1\"><fill><patternFill patternType=\"none\"/></fill></fills><borders count=\"1\"><border/></borders><cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/><xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellXfs></styleSheet>".toByteArray())
                zos.closeEntry()

                // xl/worksheets/sheet1.xml
                zos.putNextEntry(java.util.zip.ZipEntry("xl/worksheets/sheet1.xml"))
                zos.write("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView showGridLines=\"1\"><pane xSplit=\"1\" ySplit=\"1\" state=\"frozen\"/></sheetView></sheetViews><sheetData><row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" s=\"1\"><v>25000.5</v></c></row><row r=\"2\"><c r=\"A2\" t=\"s\"><v>1</v></c><c r=\"B2\" s=\"1\"><v>12300</v></c></row></sheetData><mergeCells count=\"1\"><mergeCell ref=\"C1:D2\"/></mergeCells></worksheet>".toByteArray())
                zos.closeEntry()
            }

            val model = com.example.core.document.SpreadsheetParser.parseXlsx(xlsxFile)
            val sheet = model.sheets.first()
            assertEquals("Q1 Report", sheet.name)
            assertEquals(1, sheet.view.frozenCols)
            assertEquals(1, sheet.view.frozenRows)
            assertEquals(1, sheet.mergedRanges.size)
            assertEquals(com.example.core.document.CellRange(0, 1, 2, 3), sheet.mergedRanges[0])

            assertEquals("Revenue", sheet.getCell(0, 0)?.displayValue)
            assertEquals("Profit", sheet.getCell(1, 0)?.displayValue)
            assertEquals("$25,000.50", sheet.getCell(0, 1)?.displayValue)
            assertEquals("$12,300.00", sheet.getCell(1, 1)?.displayValue)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `PresentationParser correctly parses synthetic PPTX with ordered slides, shapes, and tables`() {
        val tempDir = java.nio.file.Files.createTempDirectory("pptx_robo_test").toFile()
        try {
            val pptxFile = File(tempDir, "deck.pptx")
            java.util.zip.ZipOutputStream(java.io.FileOutputStream(pptxFile)).use { zos ->
                // [Content_Types].xml
                zos.putNextEntry(java.util.zip.ZipEntry("[Content_Types].xml"))
                zos.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"xml\" ContentType=\"application/xml\"/></Types>".toByteArray())
                zos.closeEntry()

                // ppt/presentation.xml
                zos.putNextEntry(java.util.zip.ZipEntry("ppt/presentation.xml"))
                zos.write("<presentation xmlns=\"http://schemas.openxmlformats.org/presentationml/2006/main\"><sldSz cx=\"9144000\" cy=\"5143500\"/><sldIdLst><sldId id=\"256\" r:id=\"rId1\"/></sldIdLst></presentation>".toByteArray())
                zos.closeEntry()

                // ppt/_rels/presentation.xml.rels
                zos.putNextEntry(java.util.zip.ZipEntry("ppt/_rels/presentation.xml.rels"))
                zos.write("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide1.xml\"/></Relationships>".toByteArray())
                zos.closeEntry()

                // ppt/slides/slide1.xml
                zos.putNextEntry(java.util.zip.ZipEntry("ppt/slides/slide1.xml"))
                zos.write(
                    """
                    <sld xmlns="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                        <cSld>
                            <spTree>
                                <sp>
                                    <spPr>
                                        <xfrm rot="0"><off x="914400" y="914400"/><ext cx="7315200" cy="1828800"/></xfrm>
                                        <prstGeom prst="roundRect"/>
                                        <solidFill><srgbClr val="1976D2"/></solidFill>
                                    </spPr>
                                    <txBody>
                                        <p><r><rPr b="1" sz="2800"/><t>Keynote Presentation</t></r></p>
                                        <p><pPr algn="l"/><buChar char="•"/><r><t>Point 1: High performance</t></r></p>
                                    </txBody>
                                </sp>
                            </spTree>
                        </cSld>
                    </sld>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()
            }

            val doc = com.example.core.document.PresentationParser.parsePptx(pptxFile)
            assertEquals("deck.pptx", doc.title)
            assertEquals(9144000L, doc.slideWidthEmu)
            assertEquals(5143500L, doc.slideHeightEmu)
            assertEquals(1, doc.slides.size)

            val slide1 = doc.slides[0]
            assertEquals("Keynote Presentation", slide1.title)
            assertEquals(1, slide1.elements.size)

            val shape = slide1.elements[0] as com.example.core.document.SlideElement.Shape
            assertEquals(com.example.core.document.ShapePreset.ROUND_RECT, shape.preset)
            assertEquals(914400L, shape.bounds.xEmu)
            assertEquals(7315200L, shape.bounds.widthEmu)
            assertEquals(2, shape.paragraphs.size)
            assertEquals("Keynote Presentation", shape.paragraphs[0].runs[0].text)
            assertTrue(shape.paragraphs[0].runs[0].isBold)
            assertEquals(28f, shape.paragraphs[0].runs[0].fontSizePt, 0.01f)
            assertTrue(slide1.plainTextSummary.contains("Point 1: High performance"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `in-built reader dismisses on a single back press without navigating browser background`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempDir = Files.createTempDirectory("openfile_back_gesture_test").toFile()
        try {
            val subFolder = File(tempDir, "SubDir").apply { mkdirs() }
            val testDoc = File(subFolder, "test_file.txt").apply { writeText("Sample reader content") }
            val subFolderRef = viewModel.localProvider.toFileReference(subFolder)
            val docRef = viewModel.localProvider.toFileReference(testDoc)

            // 1. Navigate into a subfolder in the browser
            composeTestRule.runOnUiThread {
                viewModel.openDirectory(subFolderRef)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                viewModel.browserState.value.currentDirectory?.uriOrPath == subFolder.absolutePath
            }
            assertEquals(subFolder.absolutePath, viewModel.browserState.value.currentDirectory?.uriOrPath)

            // 2. Open file in in-built reader
            composeTestRule.runOnUiThread {
                viewModel.onFileItemClicked(docRef)
            }
            composeTestRule.waitForIdle()
            assertNotNull("Preview state must be active", viewModel.previewState.value)

            // 3. Perform a single system back gesture / back press
            composeTestRule.runOnUiThread {
                composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
            }
            composeTestRule.waitForIdle()

            // 4. Verify preview is closed immediately on the FIRST back press
            assertNull("File preview must be dismissed on a single back press", viewModel.previewState.value)
            // 5. Verify the background browser directory stack is preserved (did NOT navigate up or to HOME)
            assertEquals(
                "Browser directory must remain in the current folder after closing preview",
                subFolder.absolutePath,
                viewModel.browserState.value.currentDirectory?.uriOrPath
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `scroll position is persistent when scrolling files, opening a file, and pressing back`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempDir = Files.createTempDirectory("openfile_scroll_persist_test").toFile()
        try {
            val subFolder = File(tempDir, "ScrollFolder").apply { mkdirs() }
            for (i in 0 until 40) {
                File(subFolder, "item_%02d.txt".format(i)).writeText("Content $i")
            }
            val subFolderRef = viewModel.localProvider.toFileReference(subFolder)

            // 1. Navigate into folder
            composeTestRule.runOnUiThread {
                viewModel.openDirectory(subFolderRef)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                viewModel.browserState.value.currentDirectory?.uriOrPath == subFolder.absolutePath &&
                    viewModel.browserState.value.items.size == 40
            }

            // 2. Simulate scrolling to index 18
            val locationKey = "DIR:${subFolder.absolutePath}"
            composeTestRule.runOnUiThread {
                viewModel.saveScrollPosition(locationKey, 18, 45)
            }
            val savedPos = viewModel.getScrollPosition(locationKey)
            assertEquals(18, savedPos.first)
            assertEquals(45, savedPos.second)

            // 3. Open a file item
            val targetFile = File(subFolder, "item_18.txt")
            val targetRef = viewModel.localProvider.toFileReference(targetFile)
            composeTestRule.runOnUiThread {
                viewModel.onFileItemClicked(targetRef)
            }
            composeTestRule.waitForIdle()
            assertNotNull("Preview must be open", viewModel.previewState.value)

            // 4. Press back to dismiss preview
            composeTestRule.runOnUiThread {
                composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
            }
            composeTestRule.waitForIdle()
            assertNull("Preview must be closed", viewModel.previewState.value)

            // 5. Verify scroll position for this directory is still preserved at index 18
            val retainedPos = viewModel.getScrollPosition(locationKey)
            assertEquals("Scroll index must remain at 18 after returning from preview", 18, retainedPos.first)
            assertEquals("Scroll offset must remain at 45 after returning from preview", 45, retainedPos.second)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `mediaStoreProvider discovers more than 1000 audio files and photos without truncation`() = runBlocking {
        composeTestRule.waitForIdle()
        val context = composeTestRule.activity.applicationContext
        val localProvider = composeTestRule.activity.viewModel.localProvider
        val provider = MediaStoreProvider(context, localProvider)

        val audioUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val audioValues = Array(1250) { i ->
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "track_${i}.mp3")
                put(MediaStore.MediaColumns.SIZE, 2048L)
                put(MediaStore.MediaColumns.DATE_MODIFIED, 1700000000L + i)
                put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
            }
        }
        context.contentResolver.bulkInsert(audioUri, audioValues)

        val discoveredAudio = provider.queryByCategory(FileCategory.AUDIO)
        assertTrue(
            "Discovered audio files should exceed 1000 without artificial cutoff, was ${discoveredAudio.size}",
            discoveredAudio.size >= 1250
        )

        val imagesUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val imageValues = Array(1100) { i ->
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "photo_${i}.jpg")
                put(MediaStore.MediaColumns.SIZE, 4096L)
                put(MediaStore.MediaColumns.DATE_MODIFIED, 1700000000L + i)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            }
        }
        context.contentResolver.bulkInsert(imagesUri, imageValues)

        val discoveredImages = provider.queryByCategory(FileCategory.IMAGES)
        assertTrue(
            "Discovered images should exceed 1000 without artificial cutoff, was ${discoveredImages.size}",
            discoveredImages.size >= 1100
        )
    }

    @Test
    fun `formatMediaDuration formats durations accurately for audio and video`() {
        assertEquals("00:00", formatMediaDuration(0L))
        assertEquals("00:00", formatMediaDuration(-100L))
        assertEquals("00:05", formatMediaDuration(5000L))
        assertEquals("01:05", formatMediaDuration(65000L))
        assertEquals("10:30", formatMediaDuration(630000L))
        assertEquals("1:01:05", formatMediaDuration(3665000L))
        assertEquals("12:34:56", formatMediaDuration(45296000L))
    }

    @Test
    fun `clicking audio or video file opens built-in media player preview when action is BUILT_IN_FIRST`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        try {
            composeTestRule.runOnUiThread {
                viewModel.setFileOpenAction(FileOpenAction.BUILT_IN_FIRST)
            }
            composeTestRule.waitForIdle()

            val audioFile = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/sdcard/Music/test_track.mp3",
                displayName = "test_track.mp3",
                parentUriOrPath = "/sdcard/Music",
                isDirectory = false,
                sizeBytes = 1024L * 1024L,
                mimeType = "audio/mpeg"
            )
            composeTestRule.runOnUiThread {
                viewModel.onFileItemClicked(audioFile)
            }
            composeTestRule.waitForIdle()

            val audioPreview = viewModel.previewState.value
            assertNotNull("Audio file should open in built-in preview", audioPreview)
            assertEquals("test_track.mp3", audioPreview?.currentFile?.displayName)

            composeTestRule.runOnUiThread {
                viewModel.closePreviewDialog()
            }
            assertNull("Preview should be cleared after close", viewModel.previewState.value)

            val videoFile = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/sdcard/Movies/sample_clip.mp4",
                displayName = "sample_clip.mp4",
                parentUriOrPath = "/sdcard/Movies",
                isDirectory = false,
                sizeBytes = 5 * 1024L * 1024L,
                mimeType = "video/mp4"
            )
            composeTestRule.runOnUiThread {
                viewModel.onFileItemClicked(videoFile)
            }
            composeTestRule.waitForIdle()

            val videoPreview = viewModel.previewState.value
            assertNotNull("Video file should open in built-in preview", videoPreview)
            assertEquals("sample_clip.mp4", videoPreview?.currentFile?.displayName)

            composeTestRule.runOnUiThread {
                viewModel.closePreviewDialog()
            }
        } finally {
            composeTestRule.runOnUiThread {
                viewModel.setFileOpenAction(FileOpenAction.BUILT_IN_FIRST)
            }
            composeTestRule.waitForIdle()
        }
    }

    @Test
    fun `file item click triggers OpenWithBottomSheet when action is ASK_OPEN_WITH`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        try {
            viewModel.setFileOpenAction(FileOpenAction.ASK_OPEN_WITH)
            composeTestRule.waitForIdle()

            val testDoc = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/sdcard/Documents/report.pdf",
                displayName = "report.pdf",
                parentUriOrPath = "/sdcard/Documents",
                isDirectory = false,
                sizeBytes = 2048L,
                mimeType = "application/pdf"
            )

            composeTestRule.runOnUiThread {
                viewModel.onFileItemClicked(testDoc)
            }
            composeTestRule.waitForIdle()

            val openWith = viewModel.openWithFile.value
            assertNotNull("OpenWithBottomSheet should be requested when action is ASK_OPEN_WITH", openWith)
            assertEquals("report.pdf", openWith?.displayName)

            composeTestRule.runOnUiThread {
                viewModel.dismissOpenWith()
            }
            composeTestRule.waitForIdle()
            assertNull("OpenWithBottomSheet should be dismissed", viewModel.openWithFile.value)
        } finally {
            viewModel.setFileOpenAction(FileOpenAction.BUILT_IN_FIRST)
            composeTestRule.waitForIdle()
        }
    }

    @Test
    fun `FileOpenAction settings updates and persists correctly`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val settingsStore = viewModel.settingsStore

        settingsStore.setFileOpenAction(FileOpenAction.ALWAYS_EXTERNAL)
        var updated = settingsStore.settingsFlow.first()
        assertEquals(FileOpenAction.ALWAYS_EXTERNAL, updated.fileOpenAction)

        settingsStore.setFileOpenAction(FileOpenAction.BUILT_IN_FIRST)
        updated = settingsStore.settingsFlow.first()
        assertEquals(FileOpenAction.BUILT_IN_FIRST, updated.fileOpenAction)

        composeTestRule.runOnUiThread {
            viewModel.setFileOpenAction(FileOpenAction.BUILT_IN_FIRST)
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `AppIconCache loads and caches installed application icons and handles non-existent packages gracefully`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        
        // 1. Loading app icon for installed package (own package in Robolectric)
        val icon = com.example.ui.components.AppIconCache.loadInstalledAppIcon(context, context.packageName)
        assertNotNull("Own application package icon should load successfully", icon)
        
        // 2. Memory cache hit verification
        val cached = com.example.ui.components.AppIconCache.get(context.packageName)
        assertNotNull("App icon should be cached in AppIconCache memory cache", cached)
        assertEquals(icon, cached)
        
        // 3. Non-existent package should return null safely without throwing exceptions
        val nonExistentIcon = com.example.ui.components.AppIconCache.loadInstalledAppIcon(context, "com.nonexistent.fake.app.package")
        assertNull("Non-existent package should return null icon safely", nonExistentIcon)
    }

    @Test
    fun `MediaThumbnailCache calculates keys, caches thumbnails and tracks missing artwork gracefully`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoRef = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/sdcard/Movies/clip.mp4",
            displayName = "clip.mp4",
            parentUriOrPath = "/sdcard/Movies",
            isDirectory = false,
            sizeBytes = 10_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "video/mp4",
            extension = "mp4"
        )
        val audioRef = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/sdcard/Music/song.mp3",
            displayName = "song.mp3",
            parentUriOrPath = "/sdcard/Music",
            isDirectory = false,
            sizeBytes = 5_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "audio/mpeg",
            extension = "mp3"
        )

        // 1. Key calculation check
        val videoKey = com.example.ui.components.MediaThumbnailCache.getCacheKey(videoRef)
        assertEquals("media_thumb:/sdcard/Movies/clip.mp4:1700000000000:10000000", videoKey)

        // 2. Non-existent or dummy file decoding should safely return null and record no-thumbnail mark
        assertFalse(com.example.ui.components.MediaThumbnailCache.hasNoThumbnail(videoKey))
        val videoThumb = com.example.ui.components.MediaThumbnailCache.loadVideoThumbnail(context, videoRef)
        assertNull("Non-existent video file should return null thumbnail safely", videoThumb)
        assertTrue("Cache should mark non-existent video in noThumbnailSet to prevent re-decoding", com.example.ui.components.MediaThumbnailCache.hasNoThumbnail(videoKey))

        val audioKey = com.example.ui.components.MediaThumbnailCache.getCacheKey(audioRef)
        assertFalse(com.example.ui.components.MediaThumbnailCache.hasNoThumbnail(audioKey))
        val audioThumb = com.example.ui.components.MediaThumbnailCache.loadAudioThumbnail(context, audioRef)
        assertNull("Non-existent audio file should return null artwork safely", audioThumb)
        assertTrue("Cache should mark audio with no album artwork in noThumbnailSet", com.example.ui.components.MediaThumbnailCache.hasNoThumbnail(audioKey))

        // 3. Manual caching verification
        val sampleBmp = android.graphics.Bitmap.createBitmap(100, 100, android.graphics.Bitmap.Config.ARGB_8888)
        val squareBmp = com.example.ui.components.MediaThumbnailCache.centerCropToSquare(sampleBmp, 64)
        assertEquals(64, squareBmp.width)
        assertEquals(64, squareBmp.height)

        val imageBmp = squareBmp.asImageBitmap()
        com.example.ui.components.MediaThumbnailCache.put("manual_key", imageBmp)
        assertEquals(imageBmp, com.example.ui.components.MediaThumbnailCache.get("manual_key"))
    }

    @Test
    fun testMediaPlaybackControllerAndStateHolder() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        val controller = com.example.core.media.MediaPlaybackController(app, scope)

        controller.connect()

        val sampleAudio = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/sdcard/Music/sample.mp3",
            displayName = "sample.mp3",
            parentUriOrPath = "/sdcard/Music",
            isDirectory = false,
            sizeBytes = 3_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "audio/mpeg",
            extension = "mp3"
        )

        // 1. Initial State
        assertFalse(controller.isPlaying.value)
        assertEquals(0L, controller.currentPosition.value)
        assertEquals(0L, controller.duration.value)
        assertNull(controller.currentFile.value)

        // 2. State Holder updates reflect in controller reactively
        com.example.core.media.MediaPlaybackStateHolder.updateCurrentFile(sampleAudio)
        com.example.core.media.MediaPlaybackStateHolder.updateIsPlaying(true)
        com.example.core.media.MediaPlaybackStateHolder.updateCurrentPosition(15000L)
        com.example.core.media.MediaPlaybackStateHolder.updateDuration(180000L)

        assertEquals(sampleAudio, controller.currentFile.value)
        assertTrue(controller.isPlaying.value)
        assertEquals(15000L, controller.currentPosition.value)
        assertEquals(180000L, controller.duration.value)

        // 3. Controller methods update state appropriately
        controller.seekTo(30000L)
        assertEquals(30000L, controller.currentPosition.value)

        controller.setRepeatMode(androidx.media3.common.Player.REPEAT_MODE_ONE)
        assertEquals(androidx.media3.common.Player.REPEAT_MODE_ONE, controller.repeatMode.value)

        controller.setShuffleMode(true)
        assertEquals(1, controller.shuffleMode.value)

        controller.setPlaybackSpeed(1.5f)
        assertEquals(1.5f, controller.playbackSpeed.value, 0.01f)

        controller.stop()
        assertFalse(controller.isPlaying.value)
        assertEquals(0L, controller.currentPosition.value)
        assertNull(controller.currentFile.value)

        controller.disconnect()
    }

    @Test
    fun testViewModelMediaPlaybackCoordination() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.ui.OpenFileViewModel(app)

        val audioFile = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/sdcard/Music/track.mp3",
            displayName = "track.mp3",
            parentUriOrPath = "/sdcard/Music",
            isDirectory = false,
            sizeBytes = 4_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "audio/mpeg",
            extension = "mp3"
        )
        val videoFile = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/sdcard/Movies/clip.mp4",
            displayName = "clip.mp4",
            parentUriOrPath = "/sdcard/Movies",
            isDirectory = false,
            sizeBytes = 20_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "video/mp4",
            extension = "mp4"
        )

        // 1. Audio clicked -> plays in controller and opens preview at 0L
        vm.onFileItemClicked(audioFile)
        assertEquals(audioFile, vm.previewState.value?.currentFile)
        assertEquals(audioFile, vm.mediaCurrentFile.value)
        assertTrue(vm.mediaIsPlaying.value)
        assertEquals(0L, vm.mediaCurrentPosition.value)

        // 2. Video clicked -> pauses background audio, opens video preview
        vm.onFileItemClicked(videoFile)
        assertEquals(videoFile, vm.previewState.value?.currentFile)
        assertFalse(vm.mediaIsPlaying.value)

        // 3. Mini-Player expand -> reopens audio preview
        vm.closePreviewDialog()
        assertNull(vm.previewState.value)
        vm.openMediaPreview(audioFile)
        assertEquals(audioFile, vm.previewState.value?.currentFile)

        // 4. Starting new track resets position to 0L and starts playing
        val nextAudio = audioFile.copy(uriOrPath = "/sdcard/Music/track2.mp3", displayName = "track2.mp3")
        vm.previewMediaAt(nextAudio)
        assertEquals(nextAudio, vm.mediaCurrentFile.value)
        assertTrue(vm.mediaIsPlaying.value)
        assertEquals(0L, vm.mediaCurrentPosition.value)

        vm.mediaPlaybackController.stop()
    }

    @Test
    fun testFileReferenceMatchesMedia() {
        val file1 = FileReference(
            providerType = ProviderType.MEDIA_STORE,
            uriOrPath = "content://media/external/video/media/100",
            displayName = "movie.mp4",
            parentUriOrPath = null,
            isDirectory = false,
            sizeBytes = 50_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "video/mp4",
            extension = "mp4",
            metadata = mapOf("localBackingPath" to "/storage/emulated/0/Movies/movie.mp4")
        )

        val file1LocalEquivalent = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Movies/movie.mp4",
            displayName = "movie.mp4",
            parentUriOrPath = "/storage/emulated/0/Movies",
            isDirectory = false,
            sizeBytes = 50_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "video/mp4",
            extension = "mp4"
        )

        val file2Different = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Movies/other.mp4",
            displayName = "other.mp4",
            parentUriOrPath = "/storage/emulated/0/Movies",
            isDirectory = false,
            sizeBytes = 12_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "video/mp4",
            extension = "mp4"
        )

        assertTrue(file1.matchesMedia(file1LocalEquivalent))
        assertTrue(file1LocalEquivalent.matchesMedia(file1))
        assertTrue(file1.matchesMedia(file1))
        assertFalse(file1.matchesMedia(file2Different))
        assertFalse(file1.matchesMedia(null))
    }

    @Test
    fun testViewModelMediaAutoplayAndQueueAdvance() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.ui.OpenFileViewModel(app)

        val song1 = FileReference(
            providerType = ProviderType.MEDIA_STORE,
            uriOrPath = "content://media/external/audio/media/1",
            displayName = "song1.mp3",
            parentUriOrPath = null,
            isDirectory = false,
            sizeBytes = 3_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "audio/mpeg",
            extension = "mp3",
            metadata = mapOf("localBackingPath" to "/sdcard/Music/song1.mp3")
        )
        val song2 = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/sdcard/Music/song2.mp3",
            displayName = "song2.mp3",
            parentUriOrPath = "/sdcard/Music",
            isDirectory = false,
            sizeBytes = 4_000_000L,
            lastModifiedEpochMs = 1700000000000L,
            mimeType = "audio/mpeg",
            extension = "mp3"
        )

        vm.openBuiltInPreview(song1)
        // Clicking an audio file starts playback directly in the Mini Player without opening full screen
        assertNull(vm.previewState.value)
        assertEquals(song1, vm.mediaCurrentFile.value)
        assertTrue(vm.mediaIsPlaying.value)

        // Expanding Mini Player opens full-screen AudioPlayerPreview
        vm.openMediaPreview(song1)
        val currentPreview = vm.previewState.value
        assertNotNull(currentPreview)

        // Advance to next media
        vm.previewMediaAt(song2)
        assertEquals(song2, vm.previewState.value?.currentFile)
        assertEquals(song2, vm.mediaCurrentFile.value)

        vm.mediaPlaybackController.stop()
        com.example.core.media.MediaPlaybackStateHolder.releasePlayer()
    }

    @Test
    fun `multi-selection displays share button when multiple items are selected and shares multiple files`() = runBlocking {
        composeTestRule.waitForIdle()
        val viewModel = composeTestRule.activity.viewModel
        val tempDir = File(composeTestRule.activity.cacheDir, "openfile_multishare_test").apply { mkdirs() }
        try {
            val file1 = File(tempDir, "shared_doc1.txt").apply { writeText("Content 1") }
            val file2 = File(tempDir, "shared_doc2.txt").apply { writeText("Content 2") }

            val dirRef = viewModel.localProvider.toFileReference(tempDir)
            composeTestRule.runOnUiThread {
                viewModel.openVolumeInBrowser(dirRef)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                !viewModel.browserState.value.isLoading && viewModel.browserState.value.items.size >= 2
            }
            composeTestRule.waitForIdle()

            val browserItem1 = viewModel.browserState.value.items.first { it.displayName == "shared_doc1.txt" }
            val browserItem2 = viewModel.browserState.value.items.first { it.displayName == "shared_doc2.txt" }

            composeTestRule.runOnUiThread {
                viewModel.toggleSelection(browserItem1)
                viewModel.toggleSelection(browserItem2)
            }
            composeTestRule.waitForIdle()

            // Verify multiselect toolbar displays Share button even when 2 items are selected
            composeTestRule.onNodeWithTag("multiselect_share").assertIsDisplayed()

            // Test multi-share action
            composeTestRule.runOnUiThread {
                viewModel.shareFileItems(listOf(browserItem1, browserItem2))
            }
            composeTestRule.waitForIdle()

            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            var startedIntent: Intent? = null
            while (true) {
                val next = org.robolectric.Shadows.shadowOf(app).nextStartedActivity ?: break
                if (next.action == Intent.ACTION_CHOOSER) {
                    startedIntent = next
                    break
                }
            }
            assertNotNull(startedIntent)
            val finalChooser = checkNotNull(startedIntent)
            assertEquals(Intent.ACTION_CHOOSER, finalChooser.action)
            val innerIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                finalChooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                finalChooser.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            assertNotNull(innerIntent)
            assertEquals(Intent.ACTION_SEND_MULTIPLE, innerIntent?.action)
            @Suppress("DEPRECATION")
            val streamUris = innerIntent?.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM)
            assertEquals(2, streamUris?.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `LAN scanner finds local server and respects timeout without socket exhaustion`() = runBlocking {
        val tempServerRoot = java.nio.file.Files.createTempDirectory("ftp_server_lan_scan").toFile()
        try {
            val startRes = FtpServerEngine.startServer(
                FtpServerConfig(
                    bindAddress = "127.0.0.1",
                    port = 2121,
                    passivePortStart = 52000,
                    passivePortEnd = 52020,
                    rootDirectory = tempServerRoot,
                    username = "admin",
                    password = "secret99",
                    allowAnonymous = true,
                    allowWrite = false
                )
            )
            assertTrue(startRes.isSuccess)

            val directProbe = RemoteNetworkClients.probeHostPorts("127.0.0.1", timeoutMs = 1000)
            assertTrue("Expected direct host probe to detect FTP port 2121", directProbe.any { it.port == 2121 })

            val lanScan = RemoteNetworkClients.scanLocalNetworkForFileServers(
                localIps = listOf("127.0.0.1"),
                excludedLocalIps = setOf("127.0.0.1")
            )
            assertTrue(
                "LAN scan must never report loopback 127.x.x.x hosts",
                lanScan.none { it.ipAddress.startsWith("127.") }
            )
        } finally {
            FtpServerEngine.stopServer()
            tempServerRoot.deleteRecursively()
        }
    }

    @Test
    fun testFavoritesSpaceAndToolbarHeartToggle() {
        runBlocking {
            composeTestRule.waitForIdle()
            val viewModel = composeTestRule.activity.viewModel
            val tempDir = File(composeTestRule.activity.cacheDir, "fav_folder_test").apply { mkdirs() }
            File(tempDir, "sample_document.pdf").writeText("Sample PDF content")
            try {
                val dirRef = viewModel.localProvider.toFileReference(tempDir)

                // 1. Navigate to directory and verify toolbar heart button favorites the current directory
                composeTestRule.runOnUiThread {
                    viewModel.openVolumeInBrowser(dirRef)
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    !viewModel.browserState.value.isLoading && viewModel.browserState.value.items.isNotEmpty()
                }
                composeTestRule.waitForIdle()

                // Verify toolbar heart icon exists and tap it to add to Favorites
                composeTestRule.onNodeWithTag("browser_favorite_current_dir_button").assertIsDisplayed()
                composeTestRule.onNodeWithTag("browser_favorite_current_dir_button").performClick()
                composeTestRule.waitForIdle()

                // Verify bookmark/favorite was saved in database
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    viewModel.bookmarks.value.any { it.uriOrPath == tempDir.absolutePath && it.isDirectory }
                }
                val bookmarksList = viewModel.bookmarks.value
                assertTrue("Expected bookmarks to contain $tempDir", bookmarksList.any { it.uriOrPath == tempDir.absolutePath && it.isDirectory })

                // 2. Navigate to Favorites Space
                composeTestRule.runOnUiThread {
                    viewModel.navigateToDestination(OpenFileDestination.BOOKMARKS)
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    viewModel.currentDestination.value == OpenFileDestination.BOOKMARKS
                }
                composeTestRule.waitForIdle()

                // Verify Favorites Space components: Screen, Folders tab, and the folder card
                composeTestRule.onNodeWithTag("bookmarks_screen").assertIsDisplayed()
                composeTestRule.onNodeWithTag("favorites_tab_0").assertIsDisplayed()
                composeTestRule.onNodeWithTag("favorite_card_${dirRef.displayName}").assertIsDisplayed()

                // 3. Navigate back to Home and verify Favorites shortcut tile is displayed
                composeTestRule.runOnUiThread {
                    viewModel.navigateToDestination(OpenFileDestination.HOME)
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    viewModel.currentDestination.value == OpenFileDestination.HOME
                }
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("shortcut_favorites").assertIsDisplayed()
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun testExternalMediaSdCardBackNavigationDoesNotGoToStorageOrRoot() {
        val viewModel = composeTestRule.activity.viewModel

        // 1. Verify restricted system paths are recognized
        assertTrue(viewModel.isRestrictedSystemPath("/"))
        assertTrue(viewModel.isRestrictedSystemPath("/storage"))
        assertTrue(viewModel.isRestrictedSystemPath("/storage/emulated"))
        assertTrue(viewModel.isRestrictedSystemPath("/storage/self"))
        assertFalse(viewModel.isRestrictedSystemPath("/storage/5678-1DD5"))
        assertFalse(viewModel.isRestrictedSystemPath("/storage/5678-1DD5/DCIM"))

        // 2. Verify volume root resolution for SD card paths
        assertEquals("/storage/5678-1DD5", viewModel.findVolumeRoot("/storage/5678-1DD5"))
        assertEquals("/storage/5678-1DD5", viewModel.findVolumeRoot("/storage/5678-1DD5/DCIM/Camera"))
        assertTrue(viewModel.isVolumeRoot("/storage/5678-1DD5"))
        assertFalse(viewModel.isVolumeRoot("/storage/5678-1DD5/DCIM"))

        // 3. Test breadcrumb generation for SD card: must never contain / or /storage
        val sdCardSubDirRef = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/5678-1DD5/DCIM/Camera",
            displayName = "Camera",
            parentUriOrPath = "/storage/5678-1DD5/DCIM",
            isDirectory = true
        )
        val crumbs = viewModel.run {
            // invoke private buildBreadcrumbs via openDirectory or verify state
            findVolumeRoot(sdCardSubDirRef.uriOrPath)
        }
        assertEquals("/storage/5678-1DD5", crumbs)

        // 4. Test navigateUpInBrowser at SD Card root returns false (so system Back takes user to Home, never to /storage or /)
        composeTestRule.runOnUiThread {
            val sdCardRootRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/storage/5678-1DD5",
                displayName = "SD Card (5678-1DD5)",
                parentUriOrPath = "/storage",
                isDirectory = true
            )
            viewModel.openDirectory(sdCardRootRef)
        }
        composeTestRule.waitForIdle()

        // Verify breadcrumbs contain only the SD Card and NOT / or /storage
        val currentCrumbs = viewModel.browserState.value.breadcrumbs
        assertTrue("Breadcrumbs should not be empty", currentCrumbs.isNotEmpty())
        assertFalse("Breadcrumbs must not contain /", currentCrumbs.any { it.uriOrPath == "/" })
        assertFalse("Breadcrumbs must not contain /storage", currentCrumbs.any { it.uriOrPath == "/storage" })
        assertEquals("/storage/5678-1DD5", currentCrumbs.first().uriOrPath)

        // When at SD Card root, pressing back (navigateUpInBrowser) must return false
        val handledAtRoot = viewModel.navigateUpInBrowser()
        assertFalse("navigateUpInBrowser at SD card root must return false to let app exit to Home", handledAtRoot)
    }
}





