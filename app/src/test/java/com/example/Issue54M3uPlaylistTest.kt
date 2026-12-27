package com.example

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.apps.AppManagerEngine
import com.example.core.cast.CastController
import com.example.core.media.MediaPlaybackStateHolder
import com.example.core.media.MultiMediaSummaryEngine
import com.example.core.media.isAudioFileReference
import com.example.core.media.isPlaylistFile
import com.example.core.media.isPlaylistFileReference
import com.example.core.media.isVideoFileReference
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.OpenFileViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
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
            // Exported local paths must use RFC 3986 file:// URIs so libVLC/VLC don't prepend fd://N/
            assertTrue(exportedText.contains("file://"))
            assertTrue(exportedText.contains("movie%201%20%23hd.mp4"))
            assertTrue(exportedText.contains("sale%2520clip.mp4"))

            val legacyRewritten = MultiMediaSummaryEngine.normalizeM3uForExternalPlayer(
                "#EXTM3U\n#EXTINF:-1,clip\n${clip1.absolutePath}\n"
            )
            assertNotNull(legacyRewritten)
            assertTrue(legacyRewritten!!.contains("file://"))
            assertTrue(legacyRewritten.contains("movie%201%20%23hd.mp4"))
            assertEquals(null, MultiMediaSummaryEngine.normalizeM3uForExternalPlayer(exportedText))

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

    @Test
    fun onFileItemClicked_routesVideoAudioAndBrokenM3uIntoBuiltInFlow() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val root = createTempDirectory("issue54_vm_").toFile()
        val vm = OpenFileViewModel(ctx)
        try {
            val clip1 = File(root, "clip1.mp4").apply { writeBytes(ByteArray(64)) }
            val clip2 = File(root, "clip2.mp4").apply { writeBytes(ByteArray(64)) }
            val videoM3u = File(root, "videos.m3u").apply {
                writeText(
                    "#EXTM3U\n${clip1.absolutePath}\n${clip2.absolutePath}\n",
                    Charsets.UTF_8
                )
            }
            val song1 = File(root, "song1.mp3").apply { writeBytes(ByteArray(64)) }
            val song2 = File(root, "song2.mp3").apply { writeBytes(ByteArray(64)) }
            val audioM3u = File(root, "audio.m3u").apply {
                writeText(
                    "#EXTM3U\n${song1.absolutePath}\n${song2.absolutePath}\n",
                    Charsets.UTF_8
                )
            }
            val brokenM3u = File(root, "broken.m3u").apply {
                writeText("#EXTM3U\n${File(root, "missing.mp4").absolutePath}\n", Charsets.UTF_8)
            }

            // 1. Video playlist tapped directly -> built-in VideoPlayerPreview queue
            vm.onFileItemClicked(localRef(videoM3u, "audio/x-mpegurl"))
            waitUntil { vm.previewState.value?.currentFile?.uriOrPath == clip1.absolutePath }
            assertEquals(clip1.absolutePath, vm.previewState.value?.currentFile?.uriOrPath)
            assertEquals(
                listOf(clip1.absolutePath, clip2.absolutePath),
                vm.previewState.value?.siblingMedia?.map { it.uriOrPath }
            )
            vm.closePreviewDialog()

            // 2. Broken playlist tapped directly -> falls back to text viewer (never external error)
            val brokenRef = localRef(brokenM3u, "audio/x-mpegurl")
            vm.onFileItemClicked(brokenRef)
            waitUntil { vm.previewState.value?.currentFile?.uriOrPath == brokenM3u.absolutePath }
            assertEquals(brokenM3u.absolutePath, vm.previewState.value?.currentFile?.uriOrPath)
            vm.closePreviewDialog()

            // 3. Audio playlist tapped directly -> starts built-in audio queue
            MediaPlaybackStateHolder.releasePlayer()
            vm.onFileItemClicked(localRef(audioM3u, "audio/x-mpegurl"))
            waitUntil { MediaPlaybackStateHolder.currentFile.value?.uriOrPath == song1.absolutePath }
            assertEquals(song1.absolutePath, MediaPlaybackStateHolder.currentFile.value?.uriOrPath)
            assertEquals(
                listOf(song1.absolutePath, song2.absolutePath),
                MediaPlaybackStateHolder.playlist.value.map { it.uriOrPath }
            )
        } finally {
            vm.mediaPlaybackController.stop()
            MediaPlaybackStateHolder.releasePlayer()
            root.deleteRecursively()
        }
    }

    @Test
    fun buildExternalOpenIntent_excludesSelfEvenWhenForceChooserFalse() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val uri = Uri.parse("content://${ctx.packageName}.fileprovider/external_files/Download/videos.m3u")
        val pm = Shadows.shadowOf(ctx.packageManager)

        fun resolveInfo(pkg: String, cls: String) = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = cls
                enabled = true
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
        }

        val probe = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/x-mpegurl")
        @Suppress("DEPRECATION")
        pm.addResolveInfoForIntent(probe, resolveInfo(ctx.packageName, "com.example.MainActivity"))
        @Suppress("DEPRECATION")
        pm.addResolveInfoForIntent(probe, resolveInfo("org.videolan.vlc", "org.videolan.vlc.StartActivity"))

        // Single external match -> targets VLC directly with read grant, never OpenFile self-loop
        val singleIntent = AppManagerEngine.buildExternalOpenIntent(
            context = ctx,
            uri = uri,
            mimeType = "audio/x-mpegurl",
            displayName = "videos.m3u",
            forceChooser = false,
            excludeSelf = true
        )
        assertEquals(Intent.ACTION_VIEW, singleIntent.action)
        assertEquals("org.videolan.vlc", singleIntent.component?.packageName)
        assertTrue((singleIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(singleIntent.clipData)

        // Two external matches without system default -> wraps in chooser excluding OpenFile
        @Suppress("DEPRECATION")
        pm.addResolveInfoForIntent(probe, resolveInfo("com.example.otherplayer", "com.example.otherplayer.Play"))
        val multiIntent = AppManagerEngine.buildExternalOpenIntent(
            context = ctx,
            uri = uri,
            mimeType = "audio/x-mpegurl",
            displayName = "videos.m3u",
            forceChooser = false,
            excludeSelf = true
        )
        assertEquals(Intent.ACTION_CHOOSER, multiIntent.action)
        assertTrue((multiIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    private fun waitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(20L)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue("Timed out waiting for condition", condition())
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
