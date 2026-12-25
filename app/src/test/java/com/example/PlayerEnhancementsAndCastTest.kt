package com.example

import androidx.media3.common.Player
import com.example.core.cast.CastController
import com.example.core.datastore.PlayerUiTuning
import com.example.core.media.MediaPlaybackStateHolder
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerEnhancementsAndCastTest {

    private fun fakeAudio(index: Int): FileReference = FileReference(
        uriOrPath = "/storage/emulated/0/Music/track_$index.mp3",
        displayName = "track_$index.mp3",
        parentUriOrPath = "/storage/emulated/0/Music",
        mimeType = "audio/mpeg",
        sizeBytes = 1024L * (index + 1),
        lastModifiedEpochMs = 1_700_000_000_000L + index,
        isDirectory = false,
        providerType = ProviderType.LOCAL,
        extension = "mp3"
    )

    @Test
    fun shuffleOrderPersistsAndPreviousReturnsToExactPriorTrack() {
        val playlist = (0 until 8).map { fakeAudio(it) }
        val rng = Random(42)
        MediaPlaybackStateHolder.updateShuffleMode(0)
        MediaPlaybackStateHolder.updatePlaylist(playlist, 2)
        MediaPlaybackStateHolder.updateShuffleMode(1)

        val order = MediaPlaybackStateHolder.ensureShuffleOrder(
            playlist = playlist,
            currentIndex = 2,
            forceRebuild = true,
            random = rng
        )

        assertEquals(playlist.size, order.size)
        assertEquals(2, order.first())
        assertEquals((0 until playlist.size).toSet(), order.toSet())

        // Step forward twice in shuffle mode: A -> B -> C
        val trackA = order[0]
        val trackB = MediaPlaybackStateHolder.computeNextIndexInSession(
            playlist = playlist,
            currentIndex = trackA,
            repeatModeVal = Player.REPEAT_MODE_OFF,
            shuffleModeVal = 1
        )
        assertEquals(order[1], trackB)
        assertNotEquals(trackA, trackB)

        val trackC = MediaPlaybackStateHolder.computeNextIndexInSession(
            playlist = playlist,
            currentIndex = trackB,
            repeatModeVal = Player.REPEAT_MODE_OFF,
            shuffleModeVal = 1
        )
        assertEquals(order[2], trackC)

        // Pressing Previous from C must return to B, and from B must return to A
        val backToB = MediaPlaybackStateHolder.computePreviousIndexInSession(
            playlist = playlist,
            currentIndex = trackC,
            repeatModeVal = Player.REPEAT_MODE_OFF,
            shuffleModeVal = 1
        )
        assertEquals(trackB, backToB)

        val backToA = MediaPlaybackStateHolder.computePreviousIndexInSession(
            playlist = playlist,
            currentIndex = backToB,
            repeatModeVal = Player.REPEAT_MODE_OFF,
            shuffleModeVal = 1
        )
        assertEquals(trackA, backToA)

        // Queue display order matches persisted shuffle order
        assertEquals(order, MediaPlaybackStateHolder.orderedIndicesForDisplay(playlist, trackB))

        // Cleanup shared state
        MediaPlaybackStateHolder.updateShuffleMode(0)
    }

    @Test
    fun animationSpeedScalingAndLabelsWorkAcrossRange() {
        assertEquals(0, PlayerUiTuning.scaledDurationMs(300, 0.0f))
        assertEquals(600, PlayerUiTuning.scaledDurationMs(300, 0.5f))
        assertEquals(300, PlayerUiTuning.scaledDurationMs(300, 1.0f))
        assertEquals(150, PlayerUiTuning.scaledDurationMs(300, 2.0f))

        assertEquals("Instant (Off)", PlayerUiTuning.animationSpeedLabel(0.0f))
        assertTrue(PlayerUiTuning.animationSpeedLabel(0.5f).startsWith("Smooth"))
        assertEquals("Normal (1.0x)", PlayerUiTuning.animationSpeedLabel(1.0f))
        assertTrue(PlayerUiTuning.animationSpeedLabel(2.0f).startsWith("Snappy"))
    }

    @Test
    fun playerTransparencyAlphaAndLabelsBehaveConsistently() {
        assertEquals(1.0f, PlayerUiTuning.surfaceAlpha(enabled = false, transparency = 0.70f), 0.001f)
        assertEquals(1.0f, PlayerUiTuning.surfaceAlpha(enabled = true, transparency = 0.0f), 0.001f)
        assertEquals(0.55f, PlayerUiTuning.surfaceAlpha(enabled = true, transparency = 0.45f), 0.001f)
        assertEquals(0.15f, PlayerUiTuning.surfaceAlpha(enabled = true, transparency = 0.99f), 0.001f)

        assertEquals("Solid (0%)", PlayerUiTuning.transparencyLabel(false, 0.50f))
        assertEquals("Subtle (22%)", PlayerUiTuning.transparencyLabel(true, 0.22f))
        assertEquals("Frosted (45%)", PlayerUiTuning.transparencyLabel(true, 0.45f))
        assertEquals("Glass (70%)", PlayerUiTuning.transparencyLabel(true, 0.70f))

        assertEquals(0.22f, PlayerUiTuning.nextTransparencyPreset(true, 0.0f), 0.001f)
        assertEquals(0.45f, PlayerUiTuning.nextTransparencyPreset(true, 0.22f), 0.001f)
        assertEquals(0.70f, PlayerUiTuning.nextTransparencyPreset(true, 0.45f), 0.001f)
        assertEquals(0.0f, PlayerUiTuning.nextTransparencyPreset(true, 0.70f), 0.001f)
    }

    @Test
    fun castMimeTypeResolvesCommonAudioAndVideoContainers() {
        fun ref(name: String, ext: String, mime: String = "*/*") = FileReference(
            uriOrPath = "/storage/emulated/0/Download/$name",
            displayName = name,
            parentUriOrPath = "/storage/emulated/0/Download",
            mimeType = mime,
            sizeBytes = 4096L,
            lastModifiedEpochMs = 1_700_000_000_000L,
            isDirectory = false,
            providerType = ProviderType.LOCAL,
            extension = ext
        )

        assertEquals("video/x-matroska", CastController.resolveCastMimeType(ref("movie.mkv", "mkv")))
        assertEquals("video/webm", CastController.resolveCastMimeType(ref("clip.webm", "webm")))
        assertEquals("audio/flac", CastController.resolveCastMimeType(ref("lossless.flac", "flac")))
        assertEquals("audio/mp4", CastController.resolveCastMimeType(ref("song.m4a", "m4a", "application/octet-stream")))
        assertEquals("video/mp4", CastController.resolveCastMimeType(ref("sample.mp4", "mp4", "video/mp4")))
    }

    @Test
    fun castMetadataHelpers_cleanTitleDetectMimeAndFindFolderCover() {
        assertEquals("My Favorite Song", CastController.cleanTitleFromFileName("My_Favorite__Song.mp3"))
        assertEquals("sample audio", CastController.cleanTitleFromFileName("sample_audio.flac"))

        val jpeg = ByteArray(16).apply { this[0] = 0xFF.toByte(); this[1] = 0xD8.toByte(); this[2] = 0xFF.toByte() }
        val png = ByteArray(16).apply { this[0] = 0x89.toByte(); this[1] = 0x50; this[2] = 0x4E; this[3] = 0x47 }
        val webp = "RIFF0000WEBPVP8 ".toByteArray(Charsets.US_ASCII)
        val gif = "GIF89a0000000000".toByteArray(Charsets.US_ASCII)
        assertEquals("image/jpeg", CastController.detectImageMimeType(jpeg))
        assertEquals("image/png", CastController.detectImageMimeType(png))
        assertEquals("image/webp", CastController.detectImageMimeType(webp))
        assertEquals("image/gif", CastController.detectImageMimeType(gif))
        assertEquals(null, CastController.detectImageMimeType(byteArrayOf(1, 2, 3)))

        val dir = java.nio.file.Files.createTempDirectory("cast_cover_test").toFile()
        try {
            val cover = java.io.File(dir, "Cover.PNG").apply { writeBytes(png) }
            val other = java.io.File(dir, "random.jpg").apply { writeBytes(jpeg) }
            assertEquals(cover.canonicalPath, CastController.findFolderCoverArt(dir)?.canonicalPath)
            cover.delete()
            assertEquals(null, CastController.findFolderCoverArt(dir))
            other.delete()
        } finally {
            dir.deleteRecursively()
        }
    }
}
