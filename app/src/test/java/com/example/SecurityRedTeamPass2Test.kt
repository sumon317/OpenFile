package com.example

import com.example.core.document.DocumentFormatDetector
import com.example.core.document.DocumentReaderEngine
import com.example.core.document.SpreadsheetParser
import com.example.core.media.LrcParser
import com.example.core.network.RemoteNetworkClients
import com.example.core.security.FilePasswordEngine
import com.example.core.storage.AppCacheManager
import com.example.core.update.AppUpdateEngine
import com.example.ui.components.SubtitleManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicLong

/**
 * Pass 2 adversarial red-team regression tests verifying trust-boundary fixes
 * across document parsers, subtitle downloads, update ranking, cache symlink safety,
 * remote path validation, and crypto temp cleanup.
 */
class SecurityRedTeamPass2Test {

    @Test
    fun documentFormatDetector_enforcesCumulativeDecompressionBudget() {
        val counter = AtomicLong(0L)
        val payload = ByteArray(1024) { 'A'.code.toByte() }
        val s1 = DocumentFormatDetector.createSafeBoundedStream(
            rawStream = ByteArrayInputStream(payload),
            maxBytes = 2048L,
            cumulativeCounter = counter,
            maxTotalBytes = 1500L
        )
        assertEquals(1024, s1.readBytes().size)

        val s2 = DocumentFormatDetector.createSafeBoundedStream(
            rawStream = ByteArrayInputStream(payload),
            maxBytes = 2048L,
            cumulativeCounter = counter,
            maxTotalBytes = 1500L
        )
        try {
            s2.readBytes()
            fail("Expected cumulative decompression budget to abort second stream")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("budget"))
        }
    }

    @Test
    fun documentReaderEngine_capsMarkdownInlineRecursionDepth() {
        val nested = "**".repeat(60) + "deep" + "**".repeat(60)
        val parsed = DocumentReaderEngine.parseMarkdownInlines(nested)
        assertTrue(parsed.isNotEmpty())
        assertTrue(parsed.joinToString("") { it.text }.contains("deep"))
    }

    @Test
    fun spreadsheetParser_boundsCsvRowsAndColumnsBeforeBuffering() {
        val tmp = Files.createTempFile("redteam_csv_", ".csv").toFile()
        try {
            val sb = StringBuilder()
            for (r in 0 until 20) {
                sb.append((0 until 5).joinToString(",") { "c${r}_$it" }).append('\n')
            }
            tmp.writeText(sb.toString())
            val wb = SpreadsheetParser.parseDelimited(tmp, ',')
            assertEquals(1, wb.sheets.size)
            assertEquals(20, wb.sheets.first().rowCount)
            assertEquals(5, wb.sheets.first().colCount)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun subtitleManager_requiresHttpsUrls() {
        assertTrue(SubtitleManager.isSafeSubtitleUrl("https://dl.subdl.com/subtitle/123.zip"))
        assertFalse(SubtitleManager.isSafeSubtitleUrl("http://dl.subdl.com/subtitle/123.zip"))
        assertFalse(SubtitleManager.isSafeSubtitleUrl("file:///data/data/com.example/files/secret"))
        assertFalse(SubtitleManager.isSafeSubtitleUrl("javascript:alert(1)"))
    }

    @Test
    fun lrcParser_capsOutputLines() {
        val massive = buildString {
            for (i in 0 until LrcParser.MAX_LRC_LINES + 500) {
                append("[00:01.00]line $i\n")
            }
        }
        val parsed = LrcParser.parse(massive)
        assertTrue(parsed.size <= LrcParser.MAX_LRC_LINES)
    }

    @Test
    fun appUpdateEngine_filtersPrereleasesAndComparesNumericPrereleaseSemVer() {
        assertTrue(AppUpdateEngine.isNewerVersion("v2.0.0-rc.10", "2.0.0-rc.2"))
        assertFalse(AppUpdateEngine.isNewerVersion("v2.0.0-rc.2", "2.0.0-rc.10"))
        assertTrue(AppUpdateEngine.isNewerVersion("v2.0.0", "2.0.0-rc.10"))

        val json = """
            [
              {
                "tag_name": "v9.0.0-beta.1",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/sumon317/OpenFile/releases/tag/v9.0.0-beta.1",
                "assets": [
                  {
                    "name": "OpenFile-v9.0.0-beta.1-arm64-v8a-release.apk",
                    "browser_download_url": "https://github.com/sumon317/OpenFile/releases/download/v9.0.0-beta.1/OpenFile-v9.0.0-beta.1-arm64-v8a-release.apk",
                    "size": 12345
                  }
                ]
              },
              {
                "tag_name": "v2.5.0",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/sumon317/OpenFile/releases/tag/v2.5.0",
                "assets": [
                  {
                    "name": "OpenFile-v2.5.0-arm64-v8a-release.apk",
                    "browser_download_url": "https://github.com/sumon317/OpenFile/releases/download/v2.5.0/OpenFile-v2.5.0-arm64-v8a-release.apk",
                    "size": 12345
                  }
                ]
              }
            ]
        """.trimIndent()
        val selected = AppUpdateEngine.parseReleasesArrayJson(json, deviceAbis = listOf("arm64-v8a"))
        assertNotNull(selected)
        assertEquals("v2.5.0", selected?.tagName)
        assertFalse(selected?.isPrerelease ?: true)
    }

    @Test
    fun remoteNetworkClients_rejectsControlCharsAndTraversalInRemotePaths() {
        assertEquals("/docs/report.pdf", RemoteNetworkClients.validateRemotePath("/docs/report.pdf"))
        for (bad in listOf("/docs/../etc/passwd", "/a\r\nDELE /b", "/a\u0000b", "   ")) {
            try {
                RemoteNetworkClients.validateRemotePath(bad)
                fail("Expected invalid remote path to throw: $bad")
            } catch (_: Exception) {
                // Expected
            }
        }
    }

    @Test
    fun appCacheManager_clearAllDoesNotDeleteSymlinkTargetOutsideCache() {
        val tempRoot = Files.createTempDirectory("redteam_cache_test_").toFile()
        val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
        val outsideDir = File(tempRoot, "outside").apply { mkdirs() }
        val preciousFile = File(outsideDir, "precious.txt").apply { writeText("keep") }
        val symlinkInCache = File(cacheDir, "escape_link").toPath()
        try {
            Files.createSymbolicLink(symlinkInCache, outsideDir.toPath())
            AppCacheManager.clearAll(cacheDir)
            assertTrue("Precious file outside cache must not be deleted", preciousFile.exists())
            assertFalse("Symlink entry inside cache should be unlinked", Files.exists(symlinkInCache, java.nio.file.LinkOption.NOFOLLOW_LINKS))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun filePasswordEngine_cleanupRemovesAllTempPrefixes() {
        val cacheDir = Files.createTempDirectory("redteam_fpe_cleanup_").toFile()
        try {
            val f1 = File(cacheDir, "oflock_dir_1234.zip").apply { writeText("tmp") }
            val d2 = File(cacheDir, "oflock_rekey_abcd").apply { mkdirs() }
            val d3 = File(cacheDir, "protected_cache").apply { mkdirs() }
            FilePasswordEngine.cleanupTempUnlockedFiles(cacheDir)
            assertFalse(f1.exists())
            assertFalse(d2.exists())
            assertFalse(d3.exists())
        } finally {
            cacheDir.deleteRecursively()
        }
    }
}
