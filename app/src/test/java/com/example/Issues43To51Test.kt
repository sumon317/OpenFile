package com.example

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.apps.AppManagerEngine
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.ImageBarSwipeUpAction
import com.example.core.datastore.ImageSwipeDownAction
import com.example.core.datastore.SelectionBarSwipeUpAction
import com.example.core.datastore.SettingsDataStore
import com.example.core.document.DocxThumbnailExtractor
import com.example.core.media.AudioCardMetadata
import com.example.core.media.AudioResumeStore
import com.example.core.media.VideoAudioExtractor
import com.example.core.model.ConflictResolution
import com.example.core.model.OpenAsCategory
import com.example.core.security.FilePasswordEngine
import com.example.core.security.WrongPasswordException
import com.example.ui.screens.SettingsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Issues43To51Test {

    @get:Rule
    val composeRule = createComposeRule()

    // ---- #43 AudioResumeStore & AudioCardMetadata ----

    @Test
    fun audioResumeStore_persistsClearsNearStartAndNearEnd() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val uri = "/storage/emulated/0/Music/podcast_episode.mp3"
        AudioResumeStore.clearProgress(ctx, uri)
        assertNull(AudioResumeStore.getProgress(ctx, uri))

        // Mid-track position persists
        AudioResumeStore.recordProgress(ctx, uri, positionMs = 45_000L, durationMs = 120_000L)
        val saved = AudioResumeStore.getProgress(ctx, uri)
        assertNotNull(saved)
        assertEquals(45_000L, saved!!.positionMs)
        assertEquals(120_000L, saved.durationMs)
        assertEquals("02:00", AudioCardMetadata(120_000L).formattedDuration)

        // Position below 3s clears
        AudioResumeStore.recordProgress(ctx, uri, positionMs = 1_500L, durationMs = 120_000L)
        assertNull(AudioResumeStore.getProgress(ctx, uri))

        // Position >= 95% clears
        AudioResumeStore.recordProgress(ctx, uri, positionMs = 60_000L, durationMs = 120_000L)
        assertNotNull(AudioResumeStore.getProgress(ctx, uri))
        AudioResumeStore.recordProgress(ctx, uri, positionMs = 115_000L, durationMs = 120_000L)
        assertNull(AudioResumeStore.getProgress(ctx, uri))
    }

    // ---- #44, #45, #48, #49 SettingsDataStore persistence & Gestures UI ----

    @Test
    fun settingsDataStore_persistsGestureAudioCoverFlowAndExportDirPrefs() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val tmpDir = createTempDirectory("settings_43_51_").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val testStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(tmpDir, "prefs.preferences_pb") }
            )
            val store = SettingsDataStore(ctx, dataStoreOverride = testStore)
            store.setAudioResumeEnabled(false)
            store.setPullToRefreshEnabled(false)
            store.setImageSwipeDownAction(ImageSwipeDownAction.DISABLED)
            store.setImageBarSwipeUpAction(ImageBarSwipeUpAction.SHARE)
            store.setSelectionBarSwipeUpAction(SelectionBarSwipeUpAction.COMPRESS)
            store.setLastAudioExportDir("/storage/emulated/0/Music/Extracted")
            store.updateMusicPlayerSettings { it.copy(coverFlowEnabled = true) }

            val loaded = store.settingsFlow.first()
            assertFalse(loaded.audioResumeEnabled)
            assertFalse(loaded.pullToRefreshEnabled)
            assertEquals(ImageSwipeDownAction.DISABLED, loaded.imageSwipeDownAction)
            assertEquals(ImageBarSwipeUpAction.SHARE, loaded.imageBarSwipeUpAction)
            assertEquals(SelectionBarSwipeUpAction.COMPRESS, loaded.selectionBarSwipeUpAction)
            assertEquals("/storage/emulated/0/Music/Extracted", loaded.lastAudioExportDir)
            assertTrue(loaded.musicPlayerSettings.coverFlowEnabled)
        } finally {
            scope.cancel()
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun settingsScreen_searchGestureDisplaysGesturesSection() {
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
                onMountSafFolder = {}
            )
        }
        composeRule.onNodeWithTag("settings_search_input").performTextInput("gesture")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasText("Pull-to-Refresh in File Browser"))
        composeRule.onNodeWithText("Pull-to-Refresh in File Browser").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasText("Image Viewer: Swipe Down"))
        composeRule.onNodeWithText("Image Viewer: Swipe Down").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasText("Selection Bar: Swipe Up"))
        composeRule.onNodeWithText("Selection Bar: Swipe Up").assertIsDisplayed()
    }

    // ---- #46 In-place .oflock v2 multi-entry container ----

    @Test
    fun oflockV2_multiEntrySupportsManifestStreamingSelectiveExtractAndRekey() = runBlocking {
        val root = createTempDirectory("oflock_v2_test_").toFile()
        try {
            val sub = File(root, "album").apply { mkdirs() }
            val fileA = File(root, "notes.txt").apply { writeText("Hello OpenFile v2") }
            val largeBytes = Random(42).nextBytes(310 * 1024) // spans > 1 encrypted 256 KB chunk
            val fileB = File(sub, "track.bin").apply { writeBytes(largeBytes) }
            val container = File(root, "vault.oflock")

            FilePasswordEngine.createMultiEntryContainer(
                sources = listOf(fileA, sub),
                outputFile = container,
                password = "secret-password",
                iterations = 10_000
            ).getOrThrow()

            val header = FilePasswordEngine.inspectLockedContainer(container)
            assertNotNull(header)
            assertEquals(2, header!!.version)
            assertTrue(header.isMultiEntry)

            // v1 single-file streaming cleanly rejects v2 containers
            assertTrue(FilePasswordEngine.openStreamingSession(container, "secret-password").isFailure)

            // Wrong password throws WrongPasswordException
            val badUnlock = FilePasswordEngine.openMultiEntryManifest(container, "wrong-password")
            assertTrue(badUnlock.exceptionOrNull() is WrongPasswordException)

            // Open manifest in RAM (zero extracted files)
            val session = FilePasswordEngine.openMultiEntryManifest(container, "secret-password").getOrThrow()
            assertEquals(2, session.entries.count { !it.isDirectory })
            val trackEntry = session.entries.first { it.displayName == "track.bin" }

            // Stream & randomly seek inside second entry across 256 KB chunk boundary
            val streamSession = FilePasswordEngine.openEntryStreamingSession(session, trackEntry)
            val outStreamBytes = ByteArray(largeBytes.size)
            RandomAccessFile(container, "r").use { raf ->
                val tail = ByteArray(1024)
                val tailOffset = (largeBytes.size - 1024).toLong()
                val tailRead = FilePasswordEngine.readDecryptedRange(streamSession, raf, tailOffset, tail, 0, tail.size)
                assertEquals(1024, tailRead)
                assertArrayEquals(largeBytes.copyOfRange(tailOffset.toInt(), largeBytes.size), tail)

                var pos = 0
                while (pos < outStreamBytes.size) {
                    val n = FilePasswordEngine.readDecryptedRange(
                        streamSession, raf, pos.toLong(), outStreamBytes, pos, minOf(40_000, outStreamBytes.size - pos)
                    )
                    if (n <= 0) break
                    pos += n
                }
                assertEquals(largeBytes.size, pos)
                assertArrayEquals(largeBytes, outStreamBytes)
            }

            // Selective extraction writes ONLY the selected file
            val dest = File(root, "extracted")
            val extracted = FilePasswordEngine.extractManifestEntries(
                manifestSession = session,
                entries = listOf(session.entries.first { it.displayName == "notes.txt" }),
                destDir = dest
            ).getOrThrow()
            assertEquals(1, extracted.size)
            assertEquals("Hello OpenFile v2", extracted.first().readText())
            assertFalse(File(dest, "album/track.bin").exists())

            // Rekey preserves v2 format and manifest
            FilePasswordEngine.changePassword(null, container, "secret-password", "new-password").getOrThrow()
            assertEquals(2, FilePasswordEngine.inspectLockedContainer(container)?.version)
            assertTrue(FilePasswordEngine.openMultiEntryManifest(container, "secret-password").isFailure)
            val rekeyed = FilePasswordEngine.openMultiEntryManifest(container, "new-password").getOrThrow()
            assertEquals(session.entries.size, rekeyed.entries.size)
        } finally {
            root.deleteRecursively()
        }
    }

    // ---- #47 DocxThumbnailExtractor path selection & zip-slip safety ----

    @Test
    fun docxThumbnailExtractor_prefersThumbnailAndBlocksZipSlip() {
        val preferred = DocxThumbnailExtractor.pickThumbnailEntryName(
            listOf("word/media/image2.png", "docProps/thumbnail.jpeg", "../evil.png")
        )
        assertEquals("docProps/thumbnail.jpeg", preferred)

        val fallback = DocxThumbnailExtractor.pickThumbnailEntryName(
            listOf("../outside.png", "word/media/image2.jpg", "word/media/image1.png")
        )
        assertEquals("word/media/image1.png", fallback)

        assertNull(DocxThumbnailExtractor.pickThumbnailEntryName(listOf("../evil.jpg", "word/document.xml")))
    }

    // ---- #50 "Open as" strict MIME launch ----

    @Test
    fun buildExternalOpenIntent_strictCategoryThrowsWhenUnhandledAndSucceedsWhenHandled() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val uri = Uri.parse("content://${ctx.packageName}.fileprovider/shared_open/file.bin")

        // No handler registered for audio/* -> strict mode throws ActivityNotFoundException
        try {
            AppManagerEngine.buildExternalOpenIntent(
                context = ctx,
                uri = uri,
                mimeType = OpenAsCategory.AUDIO.primaryMime,
                displayName = "file.bin",
                forceChooser = true,
                excludeSelf = true,
                candidateMimeTypesOverride = OpenAsCategory.AUDIO.candidateMimes,
                allowWildcardAnyFallback = OpenAsCategory.AUDIO.allowWildcardFallback
            )
            fail("Expected ActivityNotFoundException when no audio app matches")
        } catch (_: android.content.ActivityNotFoundException) {
            // Expected
        }

        // Register a non-self audio handler -> succeeds with temporary read grant & self excluded
        val ri = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.example.externalaudio"
                name = "com.example.externalaudio.Player"
                enabled = true
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = "com.example.externalaudio" }
            }
        }
        @Suppress("DEPRECATION")
        Shadows.shadowOf(ctx.packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/*"),
            ri
        )

        val chooser = AppManagerEngine.buildExternalOpenIntent(
            context = ctx,
            uri = uri,
            mimeType = OpenAsCategory.AUDIO.primaryMime,
            displayName = "file.bin",
            forceChooser = true,
            excludeSelf = true,
            candidateMimeTypesOverride = OpenAsCategory.AUDIO.candidateMimes,
            allowWildcardAnyFallback = OpenAsCategory.AUDIO.allowWildcardFallback
        )
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertTrue((chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    // ---- #51 VideoAudioExtractor collision policies & ETA ----

    @Test
    fun videoAudioExtractor_handlesCollisionPoliciesAndEta() {
        val dir = createTempDirectory("extract_collision_").toFile()
        try {
            val first = VideoAudioExtractor.resolveOutputFile(dir, "clip.mp4", "m4a", ConflictResolution.KEEP_BOTH)
            assertEquals("clip_audio.m4a", first?.name)
            first!!.writeText("existing")

            assertNull(VideoAudioExtractor.resolveOutputFile(dir, "clip.mp4", "m4a", ConflictResolution.SKIP))
            assertEquals(
                "clip_audio.m4a",
                VideoAudioExtractor.resolveOutputFile(dir, "clip.mp4", "m4a", ConflictResolution.OVERWRITE)?.name
            )
            assertEquals(
                "clip_audio_1.m4a",
                VideoAudioExtractor.resolveOutputFile(dir, "clip.mp4", "m4a", ConflictResolution.KEEP_BOTH)?.name
            )

            assertNull(VideoAudioExtractor.estimateEtaSeconds(200L, 0.5f))
            assertNull(VideoAudioExtractor.estimateEtaSeconds(2_000L, 0.01f))
            assertEquals(2L, VideoAudioExtractor.estimateEtaSeconds(2_000L, 0.5f))
        } finally {
            dir.deleteRecursively()
        }
    }
}
