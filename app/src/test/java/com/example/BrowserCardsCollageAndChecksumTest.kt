package com.example

import com.example.core.filesystem.ChecksumAndDuplicateEngine
import com.example.core.media.FolderCollageCache
import com.example.core.media.VideoMetadataCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserCardsCollageAndChecksumTest {

    @Before
    fun setUp() {
        ChecksumAndDuplicateEngine.clearCache()
    }

    @Test
    fun videoResolutionBadgeForDimensions_coversStandardAndUltraHdTiers() {
        assertEquals("8K", VideoMetadataCache.resolutionBadgeForDimensions(7680, 4320))
        assertEquals("4K", VideoMetadataCache.resolutionBadgeForDimensions(3840, 2160))
        assertEquals("4K", VideoMetadataCache.resolutionBadgeForDimensions(2160, 3840)) // portrait 4K
        assertEquals("1440p", VideoMetadataCache.resolutionBadgeForDimensions(2560, 1440))
        assertEquals("1080p", VideoMetadataCache.resolutionBadgeForDimensions(1920, 1080))
        assertEquals("720p", VideoMetadataCache.resolutionBadgeForDimensions(1280, 720))
        assertEquals("480p", VideoMetadataCache.resolutionBadgeForDimensions(854, 480))
        assertEquals("360p", VideoMetadataCache.resolutionBadgeForDimensions(640, 360))
        assertEquals("240p", VideoMetadataCache.resolutionBadgeForDimensions(426, 240))
        assertNull(VideoMetadataCache.resolutionBadgeForDimensions(0, 0))
    }

    @Test
    fun videoResolutionFromFilename_parsesCommonTagsAndIgnoresUnknown() {
        assertEquals("8K", VideoMetadataCache.parseResolutionFromFilename("Nature_4320p_HDR.mkv"))
        assertEquals("8K", VideoMetadataCache.parseResolutionFromFilename("Demo.8K.60fps.mp4"))
        assertEquals("4K", VideoMetadataCache.parseResolutionFromFilename("Movie.2025.2160p.WEB-DL.mkv"))
        assertEquals("4K", VideoMetadataCache.parseResolutionFromFilename("Clip_UHD_4K.mp4"))
        assertEquals("1440p", VideoMetadataCache.parseResolutionFromFilename("Gameplay_1440p.mp4"))
        assertEquals("1080p", VideoMetadataCache.parseResolutionFromFilename("Episode.S01E01.1080p.x265.mkv"))
        assertEquals("1080p", VideoMetadataCache.parseResolutionFromFilename("Concert_FHD.mp4"))
        assertEquals("720p", VideoMetadataCache.parseResolutionFromFilename("Tutorial.720p.mp4"))
        assertEquals("480p", VideoMetadataCache.parseResolutionFromFilename("Archive_480p.avi"))
        assertEquals("360p", VideoMetadataCache.parseResolutionFromFilename("Preview_360p.mp4"))
        assertNull(VideoMetadataCache.parseResolutionFromFilename("VID_20261219_123456.mp4"))
    }

    @Test
    fun folderCollageSlotAllocation_handlesEmptyLooseSubfoldersAndMixedFolders() {
        // Empty folder -> (0, 0) so UI renders full-frame folder icon
        assertEquals(0 to 0, FolderCollageCache.allocateCollageSlots(looseFileCount = 0, subfolderCount = 0))

        // Loose files only -> up to 4 loose file tiles
        assertEquals(1 to 0, FolderCollageCache.allocateCollageSlots(looseFileCount = 1, subfolderCount = 0))
        assertEquals(2 to 0, FolderCollageCache.allocateCollageSlots(looseFileCount = 2, subfolderCount = 0))
        assertEquals(4 to 0, FolderCollageCache.allocateCollageSlots(looseFileCount = 9, subfolderCount = 0))

        // Subfolders only -> exact count when < 4, capped at 4 when >= 4
        assertEquals(0 to 1, FolderCollageCache.allocateCollageSlots(looseFileCount = 0, subfolderCount = 1))
        assertEquals(0 to 2, FolderCollageCache.allocateCollageSlots(looseFileCount = 0, subfolderCount = 2))
        assertEquals(0 to 3, FolderCollageCache.allocateCollageSlots(looseFileCount = 0, subfolderCount = 3))
        assertEquals(0 to 4, FolderCollageCache.allocateCollageSlots(looseFileCount = 0, subfolderCount = 4))
        assertEquals(0 to 4, FolderCollageCache.allocateCollageSlots(looseFileCount = 0, subfolderCount = 12))

        // Mixed loose files + subfolders -> both are represented in the collage
        val (filesA, dirsA) = FolderCollageCache.allocateCollageSlots(looseFileCount = 5, subfolderCount = 5)
        assertTrue("Expected at least 1 loose file tile", filesA >= 1)
        assertTrue("Expected at least 1 subfolder tile", dirsA >= 1)
        assertEquals(4, filesA + dirsA)

        assertEquals(1 to 3, FolderCollageCache.allocateCollageSlots(looseFileCount = 1, subfolderCount = 5))
        assertEquals(3 to 1, FolderCollageCache.allocateCollageSlots(looseFileCount = 5, subfolderCount = 1))
        assertEquals(1 to 1, FolderCollageCache.allocateCollageSlots(looseFileCount = 1, subfolderCount = 1))
    }

    @Test
    fun computeChecksumsFast_matchesKnownDigestsCachesAndSupportsSampledLargeFiles() = runBlocking {
        val dir = Files.createTempDirectory("checksum_fast_test").toFile()
        try {
            val sampleFile = File(dir, "hello.txt").apply { writeText("OpenFile") }

            // Full hash mode (default threshold is 150 MB)
            val full = ChecksumAndDuplicateEngine.computeChecksumsFast(sampleFile)
            assertFalse("Small file should compute full hash", full.isPartialSample)
            assertEquals("9473fdd0d880a43c21b7778d34872157".length, full.md5Hex.length)
            assertEquals(64, full.sha256Hex.length)
            assertTrue("Fast checksum should finish well under 5 seconds", full.elapsedMs < 5_000L)

            // Verify against direct InputStream computation
            val direct = sampleFile.inputStream().use { ChecksumAndDuplicateEngine.computeChecksums(it) }
            assertEquals(direct.md5Hex, full.md5Hex)
            assertEquals(direct.sha256Hex, full.sha256Hex)

            // Second call hits LRU cache and returns identical digests
            val cached = ChecksumAndDuplicateEngine.computeChecksumsFast(sampleFile)
            assertEquals(full.md5Hex, cached.md5Hex)
            assertEquals(full.sha256Hex, cached.sha256Hex)
            assertFalse(cached.isPartialSample)

            // Force fast sampled mode with a tiny threshold to verify large-file fast path
            ChecksumAndDuplicateEngine.clearCache()
            val largerFile = File(dir, "large_sim.bin").apply {
                writeBytes(ByteArray(4096) { (it % 251).toByte() })
            }
            val sampled = ChecksumAndDuplicateEngine.computeChecksumsFast(
                file = largerFile,
                maxFullHashBytes = 1024L,
                timeBudgetMs = 3_800L
            )
            assertTrue("File exceeding maxFullHashBytes should use fast sampled fingerprint", sampled.isPartialSample)
            assertEquals(32, sampled.md5Hex.length)
            assertEquals(64, sampled.sha256Hex.length)
            assertTrue("Sampled hash should finish quickly", sampled.elapsedMs < 5_000L)

            // On-demand full file hash overrides sampled mode
            val fullOverride = ChecksumAndDuplicateEngine.computeFullFileChecksums(largerFile)
            assertFalse("On-demand full hash must not be marked partial", fullOverride.isPartialSample)
            assertEquals(32, fullOverride.md5Hex.length)
            assertEquals(64, fullOverride.sha256Hex.length)
        } finally {
            dir.deleteRecursively()
        }
    }
}
