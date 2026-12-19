package com.example

import com.example.core.cast.CastController
import com.example.core.filesystem.MediaVisibilityEngine
import com.example.core.media.MediaContainerSupport
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class GitHubIssuesFixesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun mediaContainerSupport_routesExtensionlessContentUriByDisplayNameOrMime() {
        assertFalse(MediaContainerSupport.shouldUseFfmpegExtractor("content://media/external/video/media/42"))
        assertTrue(
            MediaContainerSupport.shouldUseFfmpegExtractor(
                path = "content://media/external/video/media/42",
                displayName = "classic_anime.rmvb"
            )
        )
        assertTrue(
            MediaContainerSupport.shouldUseFfmpegExtractor(
                path = "content://media/external/video/media/42",
                mimeType = "video/x-ms-wmv; codecs=wmv3"
            )
        )
        assertFalse(
            MediaContainerSupport.shouldUseFfmpegExtractor(
                path = "content://media/external/video/media/99",
                displayName = "holiday.mp4",
                mimeType = "video/mp4"
            )
        )
    }

    @Test
    fun mediaVisibilityEngine_handlesSymlinkCyclesSafely() {
        val root = tempFolder.newFolder("storage")
        val sub = File(root, "private_media").apply { mkdirs() }
        assertTrue(MediaVisibilityEngine.hideFromMediaScanners(sub))
        runCatching {
            Files.createSymbolicLink(File(sub, "loop_back").toPath(), root.toPath())
        }
        val hidden = MediaVisibilityEngine.findHiddenFolders(root, maxDepth = 6, maxFolders = 200)
        assertEquals(1, hidden.size)
        assertEquals(sub.canonicalPath, hidden.first().canonicalPath)
    }

    @Test
    fun castController_distinguishesAudioAndVideoMedia() {
        val song = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Music/track.flac",
            parentUriOrPath = "/storage/emulated/0/Music",
            displayName = "track.flac",
            sizeBytes = 1024L,
            lastModifiedEpochMs = 0L,
            isDirectory = false,
            mimeType = "audio/flac"
        )
        val clip = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Movies/movie.mkv",
            parentUriOrPath = "/storage/emulated/0/Movies",
            displayName = "movie.mkv",
            sizeBytes = 2048L,
            lastModifiedEpochMs = 0L,
            isDirectory = false,
            mimeType = ""
        )
        assertTrue(CastController.isAudioMedia(song))
        assertEquals("audio/flac", CastController.resolveCastMimeType(song))
        assertFalse(CastController.isAudioMedia(clip))
        assertEquals("video/x-matroska", CastController.resolveCastMimeType(clip))
    }
}
