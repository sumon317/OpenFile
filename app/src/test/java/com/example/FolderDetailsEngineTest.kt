package com.example

import com.example.core.media.FolderDetailsEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FolderDetailsEngineTest {

    @Test
    fun analyze_computesDirectRecursiveHiddenBreakdownAndSummary() = runTest {
        val root = Files.createTempDirectory("folder_details_test").toFile()
        try {
            val img = File(root, "photo.jpg").apply {
                writeBytes(ByteArray(2048))
                setLastModified(1_700_000_000_000L)
            }
            File(root, ".nomedia").apply {
                writeBytes(ByteArray(12))
                setLastModified(1_700_000_100_000L)
            }
            val sub = File(root, "videos").apply { mkdirs() }
            File(sub, "clip.mp4").apply {
                writeBytes(ByteArray(6144))
                setLastModified(1_700_000_200_000L)
            }
            val nested = File(sub, "docs").apply { mkdirs() }
            File(nested, "notes.pdf").apply {
                writeBytes(ByteArray(512))
                setLastModified(1_700_000_300_000L)
            }

            val details = FolderDetailsEngine.analyze(root)
            assertEquals(2, details.directFiles)
            assertEquals(1, details.directSubfolders)
            assertEquals(4, details.recursiveFiles)
            assertEquals(2, details.recursiveSubfolders)
            assertEquals(1, details.hiddenItems)
            assertEquals(2048L + 12L + 6144L + 512L, details.totalSizeBytes)
            assertEquals("clip.mp4", details.largestFileName)
            assertEquals(6144L, details.largestFileSizeBytes)
            assertEquals(1_700_000_300_000L, details.newestModifiedEpochMs)
            assertEquals(img.lastModified(), details.oldestModifiedEpochMs)
            assertFalse(details.truncated)

            // Largest category first (Videos > Images > Documents > Other)
            assertEquals("Videos", details.categoryBreakdown.first().label)
            val summary = details.formatSummary("Sample")
            assertTrue(summary.contains("Folder: Sample"))
            assertTrue(summary.contains("Total (recursive): 4 files, 2 subfolders"))
            assertTrue(summary.contains("Largest file: clip.mp4"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun analyze_enforcesMaxEntriesSafetyLimit() = runTest {
        val root = Files.createTempDirectory("folder_details_cap_test").toFile()
        try {
            repeat(15) { i -> File(root, "file_$i.txt").writeText("hello") }
            val details = FolderDetailsEngine.analyze(root, maxEntries = 5)
            assertTrue(details.truncated)
            assertTrue(details.recursiveFiles <= 5)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun analyze_ignoresSymlinkLoopsSafely() = runTest {
        val root = Files.createTempDirectory("folder_details_symlink_test").toFile()
        try {
            File(root, "real.jpg").writeBytes(ByteArray(128))
            val link = File(root, "loop_link").toPath()
            runCatching { Files.createSymbolicLink(link, root.toPath()) }

            val details = FolderDetailsEngine.analyze(root)
            assertEquals(1, details.recursiveFiles)
            assertEquals(0, details.recursiveSubfolders)
            assertFalse(details.truncated)
        } finally {
            root.deleteRecursively()
        }
    }
}
