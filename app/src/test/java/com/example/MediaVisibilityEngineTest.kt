package com.example

import com.example.core.filesystem.MediaVisibilityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MediaVisibilityEngineTest {

    @Test
    fun hideAndShowToggleTheNoMediaMarker() {
        val dir = Files.createTempDirectory("nomedia_test").toFile()
        try {
            assertFalse(MediaVisibilityEngine.hasNoMedia(dir))

            assertTrue(MediaVisibilityEngine.hideFromMediaScanners(dir))
            assertTrue(MediaVisibilityEngine.hasNoMedia(dir))
            assertTrue(File(dir, MediaVisibilityEngine.NOMEDIA_FILE_NAME).exists())

            assertTrue(MediaVisibilityEngine.showInMediaScanners(dir))
            assertFalse(MediaVisibilityEngine.hasNoMedia(dir))
            assertFalse(File(dir, MediaVisibilityEngine.NOMEDIA_FILE_NAME).exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun toggleReturnsTheNewHiddenState() {
        val dir = Files.createTempDirectory("nomedia_toggle").toFile()
        try {
            assertEquals(true, MediaVisibilityEngine.toggleMediaVisibility(dir))
            assertEquals(false, MediaVisibilityEngine.toggleMediaVisibility(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun operationsOnNonDirectoryFailGracefully() {
        val file = File.createTempFile("not_a_dir", ".txt")
        try {
            assertFalse(MediaVisibilityEngine.hasNoMedia(file))
            assertFalse(MediaVisibilityEngine.hideFromMediaScanners(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun findHiddenFoldersWalksNestedDirectories() {
        val root = Files.createTempDirectory("nomedia_scan").toFile()
        try {
            val hidden = File(root, "private").apply { mkdirs() }
            File(hidden, ".nomedia").createNewFile()
            val deeper = File(root, "a/b/c").apply { mkdirs() }
            File(deeper, ".nomedia").createNewFile()
            File(root, "visible").mkdirs()

            val found = MediaVisibilityEngine.findHiddenFolders(root).map { it.canonicalPath }.toSet()
            assertEquals(setOf(hidden.canonicalPath, deeper.canonicalPath), found)
        } finally {
            root.deleteRecursively()
        }
    }
}
