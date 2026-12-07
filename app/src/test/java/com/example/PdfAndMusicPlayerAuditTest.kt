package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.core.media.MediaPlaybackController
import com.example.core.media.MediaPlaybackForegroundService
import com.example.core.media.MediaPlaybackStateHolder
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.components.AudioPlayerPreview
import com.example.ui.components.MiniPlayer
import com.example.ui.components.PdfDocumentViewer
import com.example.ui.components.PdfPageCache
import com.example.ui.components.PdfPageDimension
import com.example.ui.components.PdfPageTransform
import com.example.ui.components.PdfReadingPositionMemory
import com.example.ui.components.PdfReadingTheme
import com.example.ui.components.PdfScrollableViewport
import com.example.ui.components.applyPdfPanZoom
import com.example.ui.components.resolveOrCacheLocalFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfAndMusicPlayerAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pdfPageCacheEviction_doesNotEvictPrefixSimilarFiles() {
        PdfPageCache.clear()
        val bmpA = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val bmpB = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)

        PdfPageCache.put("/docs/report.pdf::0::800", bmpA)
        PdfPageCache.put("/docs/report.pdf.bak::0::800", bmpB)

        PdfPageCache.evictFile("/docs/report.pdf")
        assertNull(PdfPageCache.get("/docs/report.pdf::0::800"))
        assertNotNull(PdfPageCache.get("/docs/report.pdf.bak::0::800"))
    }

    @Test
    fun pdfReadingPositionMemory_storesAndRestoresPageIndices() {
        PdfReadingPositionMemory.put("/books/manual.pdf", 42)
        assertEquals(42, PdfReadingPositionMemory.get("/books/manual.pdf"))
        assertEquals(0, PdfReadingPositionMemory.get("/books/unknown.pdf"))
    }

    @Test
    fun resolveOrCacheLocalFile_handlesFileUriSchemesAndRemoteRejection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = Files.createTempDirectory("pdf_resolve_test").toFile()
        val pdfFile = File(tempDir, "Sample #1.pdf").apply { writeText("%PDF-1.4") }
        try {
            val fileUriRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = Uri.fromFile(pdfFile).toString(),
                displayName = pdfFile.name,
                parentUriOrPath = tempDir.absolutePath,
                isDirectory = false
            )
            val resolved = resolveOrCacheLocalFile(fileUriRef, context)
            assertNotNull(resolved)
            assertEquals(pdfFile.absolutePath, resolved?.absolutePath)

            val remoteRef = FileReference(
                providerType = ProviderType.SFTP,
                uriOrPath = "/remote/secret.pdf",
                displayName = "secret.pdf",
                parentUriOrPath = "/remote",
                isDirectory = false
            )
            assertNull(resolveOrCacheLocalFile(remoteRef, context))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pdfDocumentViewer_showsActionableErrorForUnbackedRemotePdf() {
        val remotePdf = FileReference(
            providerType = ProviderType.FTP,
            uriOrPath = "/docs/manual.pdf",
            displayName = "manual.pdf",
            parentUriOrPath = "/docs",
            isDirectory = false
        )
        var externalClicked = false
        composeRule.setContent {
            PdfDocumentViewer(
                file = remotePdf,
                onOpenExternal = { externalClicked = true }
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pdf_document_viewer").assertIsDisplayed()
        composeRule.onNodeWithText("Unable to Open PDF").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
        composeRule.onNodeWithText("Open External").performClick()
        assertTrue(externalClicked)
    }

    @Test
    fun mediaPlaybackController_largePlaylistAvoidsIntentBinderOverflow() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaPlaybackStateHolder.releasePlayer()
        Shadows.shadowOf(app).clearStartedServices()

        val largePlaylist = (0 until 2000).map { i ->
            FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/storage/emulated/0/Music/Folder/Track_$i.mp3",
                displayName = "Track_$i.mp3",
                parentUriOrPath = "/storage/emulated/0/Music/Folder",
                isDirectory = false,
                mimeType = "audio/mpeg"
            )
        }
        val controller = MediaPlaybackController(
            context = app,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        )
        controller.play(largePlaylist[500], largePlaylist, 500)

        assertEquals(2000, MediaPlaybackStateHolder.playlist.value.size)
        assertEquals(500, MediaPlaybackStateHolder.playlistIndex.value)
        val startedIntent = Shadows.shadowOf(app).nextStartedService
        assertNotNull(startedIntent)
        assertEquals(MediaPlaybackForegroundService.ACTION_SET_PLAYLIST, startedIntent.action)
        assertFalse(
            "Playlist arrays must not be stuffed into Binder Intent extras",
            startedIntent.hasExtra(MediaPlaybackForegroundService.EXTRA_PLAYLIST_PATHS)
        )
        MediaPlaybackStateHolder.releasePlayer()
    }

    @Test
    fun mediaPlaybackController_sleepTimerAndStopResetStateCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaPlaybackStateHolder.releasePlayer()
        val controller = MediaPlaybackController(
            context = app,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        )

        controller.setSleepTimer(15)
        assertEquals(15, MediaPlaybackStateHolder.sleepTimerMinutes.value)
        assertEquals(900, MediaPlaybackStateHolder.sleepTimerRemainingSeconds.value)

        controller.setSleepTimer(-1)
        assertEquals(-1, MediaPlaybackStateHolder.sleepTimerMinutes.value)
        assertEquals(0, MediaPlaybackStateHolder.sleepTimerRemainingSeconds.value)

        controller.stop()
        assertEquals(0, MediaPlaybackStateHolder.sleepTimerMinutes.value)
        assertNull(MediaPlaybackStateHolder.currentFile.value)
    }

    @Test
    fun audioPlayerPreview_clearsErrorWhenSwitchingTrackAndKeepsAudioExtensions() {
        MediaPlaybackStateHolder.releasePlayer()
        val remoteAudio = FileReference(
            providerType = ProviderType.SFTP,
            uriOrPath = "/music/remote_song.m4b",
            displayName = "remote_song.m4b",
            parentUriOrPath = "/music",
            isDirectory = false,
            mimeType = "audio/mp4"
        )
        val localTemp = File.createTempFile("audio_switch", ".oga")
        val localAudio = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = localTemp.absolutePath,
            displayName = localTemp.name,
            parentUriOrPath = localTemp.parent,
            isDirectory = false,
            mimeType = "audio/ogg"
        )

        var activeTrack by mutableStateOf(remoteAudio)
        try {
            composeRule.setContent {
                AudioPlayerPreview(
                    file = activeTrack,
                    playlist = listOf(remoteAudio, localAudio),
                    hasPrevious = false,
                    hasNext = true,
                    onNext = { activeTrack = localAudio },
                    onDismiss = {}
                )
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Retry").assertIsDisplayed()
            composeRule.onNodeWithText("Next Track").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("audio_player_preview").assertIsDisplayed()
            composeRule.onNodeWithTag("audio_seek_slider").assertIsDisplayed()
            composeRule.onNodeWithTag("audio_play_pause_button").assertIsDisplayed()
        } finally {
            MediaPlaybackStateHolder.releasePlayer()
            localTemp.delete()
        }
    }

    @Test
    fun miniPlayer_remainsVisibleWhenPausedAtZeroPosition() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaPlaybackStateHolder.releasePlayer()
        val controller = MediaPlaybackController(
            context = app,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        )
        val track = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/sdcard/Music/TestSong.mp3",
            displayName = "TestSong.mp3",
            parentUriOrPath = "/sdcard/Music",
            isDirectory = false,
            mimeType = "audio/mpeg"
        )
        MediaPlaybackStateHolder.updateCurrentFile(track)
        MediaPlaybackStateHolder.updateIsPlaying(false)
        MediaPlaybackStateHolder.updateCurrentPosition(0L)

        composeRule.setContent {
            MiniPlayer(
                controller = controller,
                onExpand = {},
                onDismiss = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TestSong").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Play").assertIsDisplayed()
        MediaPlaybackStateHolder.releasePlayer()
    }

    @Test
    fun pdfViewport_doubleTapZoomsAndResetZoomButtonRestoresScaleWithoutTogglingImmersive() {
        PdfPageCache.clear()
        val sampleBmp = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
        var immersiveToggled = false
        val transforms = mutableMapOf<Int, PdfPageTransform>()

        composeRule.setContent {
            val stateMap = remember { mutableStateMapOf<Int, PdfPageTransform>() }
            val isZoomed by remember { derivedStateOf { stateMap.values.any { it.scale > 1.05f } } }
            val listState = rememberLazyListState()
            PdfScrollableViewport(
                pageCount = 2,
                sessionKey = "test_pdf",
                listState = listState,
                targetWidthPx = 400,
                readingTheme = PdfReadingTheme.DAY,
                pageTransforms = stateMap,
                isAnyPageZoomed = isZoomed,
                isDraggingSlider = false,
                sliderPosition = 1f,
                dimensionFor = { PdfPageDimension(400, 600) },
                renderPage = { _, _ -> sampleBmp },
                onToggleImmersive = { immersiveToggled = true },
                modifier = Modifier.fillMaxSize()
            )
            transforms.clear()
            transforms.putAll(stateMap)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_page_0").assert(hasStateDescription("100%"))
        composeRule.onNodeWithTag("pdf_reset_zoom_button").assertDoesNotExist()

        composeRule.onNodeWithTag("pdf_page_0").performTouchInput {
            doubleClick(center)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_page_0").assert(hasStateDescription("220%"))
        composeRule.onNodeWithTag("pdf_reset_zoom_button").assertIsDisplayed()
        composeRule.onNodeWithText("Reset Zoom").assertIsDisplayed()

        // Tap Reset Zoom button -> must reset scale cleanly and must NOT toggle immersive mode
        composeRule.onNodeWithTag("pdf_reset_zoom_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_page_0").assert(hasStateDescription("100%"))
        composeRule.onNodeWithTag("pdf_reset_zoom_button").assertDoesNotExist()
        assertTrue(transforms.isEmpty())
        assertFalse(immersiveToggled)
    }

    @Test
    fun pdfViewport_pinchZoomAndMultiPageResetZoomRestoresAllPages() {
        val sampleBmp = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
        composeRule.setContent {
            val stateMap = remember {
                mutableStateMapOf(
                    0 to PdfPageTransform(scale = 2.0f, offsetX = 40f, offsetY = 30f),
                    1 to PdfPageTransform(scale = 2.5f, offsetX = -25f, offsetY = 15f)
                )
            }
            val isZoomed by remember { derivedStateOf { stateMap.values.any { it.scale > 1.05f } } }
            val listState = rememberLazyListState()
            PdfScrollableViewport(
                pageCount = 2,
                sessionKey = "test_multi_pdf",
                listState = listState,
                targetWidthPx = 400,
                readingTheme = PdfReadingTheme.DAY,
                pageTransforms = stateMap,
                isAnyPageZoomed = isZoomed,
                isDraggingSlider = false,
                sliderPosition = 1f,
                dimensionFor = { PdfPageDimension(400, 600) },
                renderPage = { _, _ -> sampleBmp },
                onToggleImmersive = {},
                modifier = Modifier.fillMaxSize()
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_page_0").assert(hasStateDescription("200%"))
        composeRule.onNodeWithTag("pdf_reset_zoom_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_page_0").assert(hasStateDescription("100%"))
        composeRule.onNodeWithTag("pdf_reset_zoom_button").assertDoesNotExist()

        // Verify applyPdfPanZoom resets below threshold and clamps offsets
        val zoomed = applyPdfPanZoom(
            current = PdfPageTransform(1f, 0f, 0f),
            zoomChange = 2.0f,
            panX = 5000f,
            panY = -5000f,
            viewportWidth = 400,
            viewportHeight = 600
        )
        assertEquals(2.0f, zoomed.scale, 0.01f)
        assertEquals(200f, zoomed.offsetX, 0.01f)
        assertEquals(-300f, zoomed.offsetY, 0.01f)

        val unzoomed = applyPdfPanZoom(
            current = zoomed,
            zoomChange = 0.4f,
            panX = 0f,
            panY = 0f,
            viewportWidth = 400,
            viewportHeight = 600
        )
        assertEquals(1f, unzoomed.scale, 0.01f)
        assertEquals(0f, unzoomed.offsetX, 0.01f)
        assertEquals(0f, unzoomed.offsetY, 0.01f)
    }

    @Test
    fun viewModel_audioStartsInMiniPlayerAndAutoplaysWhileVideoOpensFullScreen() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaPlaybackStateHolder.releasePlayer()
        val tempAudio = File.createTempFile("mini_auto", ".mp3").apply {
            writeBytes(byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00))
        }
        val tempVideo = File.createTempFile("video_full", ".mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
        }
        val vm = com.example.ui.OpenFileViewModel(app)
        try {
            val audioRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = tempAudio.absolutePath,
                displayName = tempAudio.name,
                parentUriOrPath = tempAudio.parent,
                isDirectory = false,
                sizeBytes = tempAudio.length(),
                mimeType = "audio/mpeg"
            )
            vm.onFileItemClicked(audioRef)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            // Audio must NOT open full-screen preview; must immediately start playing in Mini Player
            assertNull("Audio click must stay in Mini Player, not full-screen dialog", vm.previewState.value)
            assertNull(vm.previewFile.value)
            assertEquals(audioRef.uriOrPath, MediaPlaybackStateHolder.currentFile.value?.uriOrPath)
            assertTrue("Audio playback must auto-start immediately", MediaPlaybackStateHolder.isPlaying.value)
            assertEquals(true, MediaPlaybackStateHolder.activePlayer?.playWhenReady)

            // Tapping Mini Player expands full screen
            vm.openMediaPreview(audioRef)
            assertEquals(audioRef.uriOrPath, vm.previewState.value?.currentFile?.uriOrPath)
            vm.closePreviewDialog()

            // Video click MUST pause background audio and open full-screen video preview
            val videoRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = tempVideo.absolutePath,
                displayName = tempVideo.name,
                parentUriOrPath = tempVideo.parent,
                isDirectory = false,
                sizeBytes = tempVideo.length(),
                mimeType = "video/mp4"
            )
            vm.onFileItemClicked(videoRef)
            assertEquals(videoRef.uriOrPath, vm.previewState.value?.currentFile?.uriOrPath)
            assertFalse("Video launch must pause active background audio", MediaPlaybackStateHolder.isPlaying.value)
        } finally {
            vm.mediaPlaybackController.stop()
            MediaPlaybackStateHolder.releasePlayer()
            tempAudio.delete()
            tempVideo.delete()
        }
    }
}
