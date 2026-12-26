package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.core.cast.CastController
import com.example.core.media.MultiMediaSummaryEngine
import com.example.core.media.isAudioFileReference
import com.example.core.media.isPlaylistFile
import com.example.core.media.isPlaylistFileReference
import com.example.core.media.isVideoFileReference
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Issue54M3uPlaylistTest {

    @Test
    fun playlistClassification_excludesM3uFromAudioAndVideo() {
        val m3uWithAudioMime = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Download/extract/videos.m3u",
            displayName = "videos.m3u",
            parentUriOrPath = "/storage/emulated/0/Download/extract",
            isDirectory = false,
            mimeType = "audio/x-mpegurl"
        )
        val m3u8NoExt = FileReference(
            providerType = ProviderType.SAF,
            uriOrPath = "content://example/item/1",
            displayName = "playlist",
            parentUriOrPath = null,
            isDirectory = false,
            mimeType = "application/vnd.apple.mpegurl; charset=utf-8"
        )
        val mp3 = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Music/song.mp3",
            displayName = "song.mp3",
            parentUriOrPath = "/storage/emulated/0/Music",
            isDirectory = false,
            mimeType = "audio/mpeg"
        )
        val mp4 = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Movies/clip.mp4",
            displayName = "clip.mp4",
            parentUriOrPath = "/storage/emulated/0/Movies",
            isDirectory = false,
            mimeType = "video/mp4"
        )

        assertTrue(isPlaylistFileReference(m3uWithAudioMime))
        assertFalse(isAudioFileReference(m3uWithAudioMime))
        assertFalse(isVideoFileReference(m3uWithAudioMime))

        assertTrue(isPlaylistFileReference(m3u8NoExt))
        assertFalse(isAudioFileReference(m3u8NoExt))
        assertTrue(isPlaylistFile("M3U8", "text/plain"))

        assertFalse(isPlaylistFileReference(mp3))
        assertTrue(isAudioFileReference(mp3))

        assertFalse(isPlaylistFileReference(mp4))
        assertTrue(isVideoFileReference(mp4))

        assertFalse(CastController.isAudioMedia(m3uWithAudioMime))
        assertTrue(CastController.isAudioMedia(mp3))
    }

    @Test
    fun parseM3uContent_handlesBomCrlfExtinfAndComments() {
        val raw = "\uFEFF#EXTM3U\r\n" +
            "#PLAYLIST:Road Trip\r\n" +
            "# some comment\r\n" +
            "#EXTINF:123,First Clip\r\n" +
            "/storage/emulated/0/Download/extract/clip 1.mp4\r\n" +
            "\r\n" +
            "#EXTINF:-1,Second Clip\r\n" +
            "relative/clip 2.mp4\r\n"
        val parsed = MultiMediaSummaryEngine.parseM3uContent(raw)
        assertEquals("Road Trip", parsed.title)
        assertEquals(2, parsed.entries.size)
        assertEquals("First Clip", parsed.entries[0].displayTitle)
        assertEquals("/storage/emulated/0/Download/extract/clip 1.mp4", parsed.entries[0].rawTarget)
        assertEquals("Second Clip", parsed.entries[1].displayTitle)
        assertEquals("relative/clip 2.mp4", parsed.entries[1].rawTarget)
    }

    @Test
    fun buildAndResolveM3u_roundTripsMp4AndSpecialFilenames() {
        val root = createTempDirectory("issue54_mp4_").toFile()
        try {
            val clip1 = File(root, "movie 1 #hd.mp4").apply { writeBytes(ByteArray(256)) }
            val clip2 = File(root, "sale%20clip.mp4").apply { writeBytes(ByteArray(512)) }
            val sub = File(root, "sub").apply { mkdirs() }
            val clip3 = File(sub, "encoded clip.mp4").apply { writeBytes(ByteArray(128)) }

            val exportedText = MultiMediaSummaryEngine.buildM3uPlaylistContent(
                items = listOf(localRef(clip1, "video/mp4"), localRef(clip2, "video/mp4")),
                playlistTitle = "My Videos"
            )
            val m3uFile = File(root, "videos.m3u")
            m3uFile.writeText(
                exportedText +
                    "#EXTINF:-1,Encoded\n" +
                    "file://${sub.absolutePath}/encoded%20clip.mp4\n" +
                    "sub/encoded clip.mp4\n",
                Charsets.UTF_8
            )

            val resolved = MultiMediaSummaryEngine.resolveLocalM3uPlaylist(m3uFile)
            assertFalse(resolved.unreadable)
            assertFalse(resolved.oversized)
            assertTrue(resolved.isPrimaryVideo)
            assertEquals("My Videos", resolved.title)
            assertEquals(0, resolved.missingCount)
            assertEquals(0, resolved.remoteCount)
            assertEquals(
                listOf(clip1.name, clip2.name, clip3.name, clip3.name),
                resolved.playableItems.map { it.displayName }
            )
            assertEquals(listOf("video/mp4", "video/mp4", "video/mp4", "video/mp4"), resolved.playableItems.map { it.mimeType })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun resolveLocalM3uPlaylist_skipsMissingRemoteAndNonMediaAndHandlesAudio() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val root = createTempDirectory("issue54_mixed_").toFile()
        try {
            val track1 = File(root, "track1.mp3").apply { writeBytes(ByteArray(100)) }
            val readme = File(root, "notes.txt").apply { writeText("not media") }
            val m3u = File(root, "mix.m3u").apply {
                writeText(
                    """
                    #EXTM3U
                    ${track1.absolutePath}
                    ${File(root, "deleted.mp4").absolutePath}
                    ${readme.absolutePath}
                    https://example.com/live.m3u8
                    """.trimIndent(),
                    Charsets.UTF_8
                )
            }

            val resolved = MultiMediaSummaryEngine.resolveM3uPlaylist(ctx, localRef(m3u, "audio/x-mpegurl"))
            assertFalse(resolved.isPrimaryVideo)
            assertEquals(listOf("track1.mp3"), resolved.playableItems.map { it.displayName })
            assertEquals("audio/mpeg", resolved.playableItems.first().mimeType)
            assertEquals(2, resolved.missingCount)
            assertEquals(1, resolved.remoteCount)

            val huge = File(root, "huge.m3u").apply { writeText("#EXTM3U\n" + "a".repeat(256)) }
            val oversized = MultiMediaSummaryEngine.resolveLocalM3uPlaylist(huge, maxFileBytes = 64L)
            assertTrue(oversized.oversized)
            assertTrue(oversized.playableItems.isEmpty())

            val missingPlaylist = MultiMediaSummaryEngine.resolveLocalM3uPlaylist(File(root, "ghost.m3u"))
            assertTrue(missingPlaylist.unreadable)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun localRef(file: File, mime: String) = FileReference(
        providerType = ProviderType.LOCAL,
        uriOrPath = file.absolutePath,
        displayName = file.name,
        parentUriOrPath = file.parent,
        isDirectory = false,
        sizeBytes = file.length(),
        lastModifiedEpochMs = file.lastModified(),
        mimeType = mime
    )
}
