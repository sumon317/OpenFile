package com.example

import com.example.core.filesystem.RootFileSystemProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RootFileSystemProviderTest {

    @Test
    fun shellSingleQuote_escapesEmbeddedSingleQuotesSafely() {
        assertEquals("'/data/local/tmp/it'\\''s a file.txt'", RootFileSystemProvider.shellSingleQuote("/data/local/tmp/it's a file.txt"))
        assertEquals("'/Android/obb/com.game'", RootFileSystemProvider.shellSingleQuote("/Android/obb/com.game"))
    }

    @Test
    fun normalizeRootPath_handlesRootAndTrailingSlashes() {
        assertEquals("/", RootFileSystemProvider.normalizeRootPath("/"))
        assertEquals("/", RootFileSystemProvider.normalizeRootPath(""))
        assertEquals("/data/data", RootFileSystemProvider.normalizeRootPath("/data/data/"))
        assertEquals("/system/app", RootFileSystemProvider.normalizeRootPath("system\\app\\"))
    }

    @Test
    fun validateShellPath_rejectsControlCharsAndRelativePaths() {
        assertThrows(IllegalArgumentException::class.java) {
            RootFileSystemProvider.validateShellPath("relative/path")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RootFileSystemProvider.validateShellPath("/data/\nrm -rf /")
        }
    }

    @Test
    fun parseLsEntries_respectsHiddenFlagAndDirectories() {
        val output = """
            .hidden_dir/
            .nomedia
            data/
            obb/
            main.1.obb
            .
            ..
        """.trimIndent()

        val visible = RootFileSystemProvider.parseLsEntries(output, showHidden = false)
        assertEquals(
            listOf("data" to true, "obb" to true, "main.1.obb" to false),
            visible
        )

        val all = RootFileSystemProvider.parseLsEntries(output, showHidden = true)
        assertEquals(
            listOf(
                ".hidden_dir" to true,
                ".nomedia" to false,
                "data" to true,
                "obb" to true,
                "main.1.obb" to false
            ),
            all
        )
    }
}
