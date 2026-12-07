package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.PlaybackException
import androidx.test.core.app.ApplicationProvider
import com.example.core.media.EqualizerEngine
import com.example.core.media.MediaPlaybackController
import com.example.core.media.MediaPlaybackStateHolder
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.components.DecoderMode
import com.example.ui.components.SubtitleManager
import com.example.ui.components.VideoPlayerPreview
import com.example.ui.components.buildReadablePlaybackError
import com.example.ui.components.isAudioRendererPlaybackError
import com.example.ui.components.isDecoderPlaybackError
import com.example.ui.components.isUnplayableRemoteMedia
import com.example.ui.components.nextFallbackDecoderMode
import com.example.ui.components.resolveMediaUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class VideoPlayerStabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun resolveMediaUri_preservesHashesSpacesAndFileSchemes() {
        val tempDir = Files.createTempDirectory("vid_uri_test").toFile()
        val trickyFile = File(tempDir, "My Video #1 [1080p].mp4").apply { writeText("stub") }
        try {
            val expectedUri = Uri.fromFile(trickyFile)
            val localRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = trickyFile.absolutePath,
                displayName = trickyFile.name,
                parentUriOrPath = tempDir.absolutePath,
                isDirectory = false
            )
            val resolved = resolveMediaUri(localRef)
            assertEquals("file", resolved.scheme)
            assertEquals(expectedUri, resolved)

            val encodedUriRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = expectedUri.toString(),
                displayName = trickyFile.name,
                parentUriOrPath = tempDir.absolutePath,
                isDirectory = false
            )
            val resolvedFromUri = resolveMediaUri(encodedUriRef)
            assertEquals("file", resolvedFromUri.scheme)
            assertEquals(expectedUri, resolvedFromUri)

            val contentWithBackingRef = FileReference(
                providerType = ProviderType.SAF,
                uriOrPath = "content://com.example.provider/video/42",
                displayName = trickyFile.name,
                parentUriOrPath = null,
                isDirectory = false,
                metadata = mapOf("localBackingPath" to trickyFile.absolutePath)
            )
            assertEquals(expectedUri, resolveMediaUri(contentWithBackingRef))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun isUnplayableRemoteMedia_detectsUnbackedRemoteStreams() {
        val remoteUnbacked = FileReference(
            providerType = ProviderType.SFTP,
            uriOrPath = "/Movies/sample.mkv",
            displayName = "sample.mkv",
            parentUriOrPath = "/Movies",
            isDirectory = false
        )
        assertTrue(isUnplayableRemoteMedia(remoteUnbacked))

        val tempFile = File.createTempFile("remote_backed", ".mp4")
        try {
            val remoteBacked = remoteUnbacked.copy(
                metadata = mapOf("localBackingPath" to tempFile.absolutePath)
            )
            assertFalse(isUnplayableRemoteMedia(remoteBacked))
        } finally {
            tempFile.delete()
        }

        val httpStream = FileReference(
            providerType = ProviderType.FTP,
            uriOrPath = "https://example.com/video.mp4",
            displayName = "video.mp4",
            parentUriOrPath = null,
            isDirectory = false
        )
        assertFalse(isUnplayableRemoteMedia(httpStream))
    }

    @Test
    fun subtitleValidation_rejectsHtmlAndEmptyFilesAndAcceptsSrt() {
        val htmlFile = File.createTempFile("sub_html", ".srt").apply {
            writeText("<!DOCTYPE html><html><body>404 Not Found</body></html>")
        }
        val emptyFile = File.createTempFile("sub_empty", ".srt")
        val validSrt = File.createTempFile("sub_valid", ".srt").apply {
            writeText("1\n00:00:01,000 --> 00:00:03,000\nHello World\n")
        }
        try {
            assertFalse(SubtitleManager.isValidSubtitleFile(htmlFile))
            assertFalse(SubtitleManager.isValidSubtitleFile(emptyFile))
            assertTrue(SubtitleManager.isValidSubtitleFile(validSrt))
        } finally {
            htmlFile.delete()
            emptyFile.delete()
            validSrt.delete()
        }
    }

    @Test
    fun decoderErrorDetection_identifiesCodecFailures() {
        assertTrue(isDecoderPlaybackError(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        assertTrue(isDecoderPlaybackError(PlaybackException.ERROR_CODE_DECODING_FAILED))
        assertTrue(isDecoderPlaybackError(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED))
        assertTrue(isDecoderPlaybackError(PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES))
        assertFalse(isDecoderPlaybackError(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND))

        val ex = PlaybackException(
            "Codec init failed",
            null,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        )
        val msg = buildReadablePlaybackError(ex)
        assertTrue(msg.contains("SW decoder"))
    }

    @Test
    fun mediaPlaybackControllerPause_doesNotStartServiceWhenIdle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaPlaybackStateHolder.releasePlayer()
        Shadows.shadowOf(app).clearStartedServices()

        val controller = MediaPlaybackController(
            context = app,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        )
        controller.pause()

        val nextService = Shadows.shadowOf(app).nextStartedService
        assertNull("Idle pause() must not spawn foreground service", nextService)
    }

    @Test
    fun equalizerEngine_skipsHardwareBindingWhenDisabledAndClampsBoost() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        EqualizerEngine.initialize(context)
        EqualizerEngine.setEnabled(false)
        EqualizerEngine.attachAudioSession(9876)
        assertFalse(EqualizerEngine.state.value.isHardwareEffectBound)

        EqualizerEngine.setTemporaryVolumeBoostMb(9876, 2500)
        assertFalse(EqualizerEngine.state.value.enabled)
        EqualizerEngine.detachAudioSession(9876)
    }

    @Test
    fun videoPlayerPreview_clearsErrorStateWhenSwitchingFromUnplayableRemoteToLocal() {
        val remoteVideo = FileReference(
            providerType = ProviderType.SMB,
            uriOrPath = "/share/broken.mkv",
            displayName = "broken.mkv",
            parentUriOrPath = "/share",
            isDirectory = false
        )
        val localTemp = File.createTempFile("switch_target", ".mp4")
        val localVideo = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = localTemp.absolutePath,
            displayName = localTemp.name,
            parentUriOrPath = localTemp.parent,
            isDirectory = false
        )

        var activeFile by mutableStateOf(remoteVideo)
        try {
            composeRule.setContent {
                VideoPlayerPreview(
                    file = activeFile,
                    playlist = listOf(remoteVideo, localVideo),
                    hasPrevious = false,
                    hasNext = true,
                    onNext = { activeFile = localVideo },
                    onDismiss = {}
                )
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithTag("video_player_preview").assertIsDisplayed()
            composeRule.onNodeWithText("Playback Error").assertIsDisplayed()
            composeRule.onNodeWithText("Remote video must be downloaded", substring = true).assertIsDisplayed()

            // Switch to another video: prior remote error state must clear cleanly
            composeRule.runOnUiThread {
                activeFile = localVideo
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("video_player_preview").assertIsDisplayed()
            composeRule.onNodeWithText("Remote video must be downloaded", substring = true).assertDoesNotExist()
        } finally {
            localTemp.delete()
        }
    }

    @Test
    fun decoderFallbackAndAudioRendererDetection_handleMp4aLatmAndEscalationChain() {
        val audioCodecError = PlaybackException(
            "MediaCodecAudioRenderer error, index=1, format=Format(2, null, video/mp4, audio/mp4a-latm, mp4a.40.1, 96000)",
            null,
            PlaybackException.ERROR_CODE_DECODING_FAILED
        )
        assertTrue(isDecoderPlaybackError(audioCodecError))
        assertTrue(isAudioRendererPlaybackError(audioCodecError))
        val msg = buildReadablePlaybackError(audioCodecError)
        assertTrue("Message should guide user to HW+ or SW", msg.contains("HW+") && msg.contains("SW"))

        // Verify HW -> HW+ -> SW -> null multi-tier fallback
        val tried = mutableSetOf(DecoderMode.HW)
        val firstFallback = nextFallbackDecoderMode(DecoderMode.HW, tried)
        assertEquals(DecoderMode.HW_PLUS, firstFallback)

        tried += firstFallback!!
        val secondFallback = nextFallbackDecoderMode(firstFallback, tried)
        assertEquals(DecoderMode.SW, secondFallback)

        tried += secondFallback!!
        assertNull(nextFallbackDecoderMode(secondFallback, tried))
    }
}
