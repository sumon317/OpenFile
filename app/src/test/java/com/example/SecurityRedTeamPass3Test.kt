package com.example

import com.example.core.document.CellFormatter
import com.example.core.document.Ole2DocumentReader
import com.example.core.image.BackgroundRemoverEngine
import com.example.core.image.SubjectAlphaMask
import com.example.core.media.LrcParser
import com.example.core.network.RemoteNetworkClients
import com.example.core.storage.AppCacheManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Pass 3 defensive red-team regression tests verifying trust-boundary fixes
 * across OLE2/spreadsheet parsers, remote path/credential validation,
 * cache symlink containment, image mask allocation caps, and LRC bounds.
 */
class SecurityRedTeamPass3Test {

    @Test
    fun ole2ExtractReadableText_capsLinesAndLineLength() {
        val sb = StringBuilder()
        repeat(12_000) { idx ->
            sb.append("Line ").append(idx).append(" payload\n")
        }
        val lines = Ole2DocumentReader.extractReadableText(sb.toString().toByteArray(Charsets.US_ASCII))
        assertTrue("Expected extracted lines to be capped at 10,000, got ${lines.size}", lines.size <= 10_000)

        val giantLine = ("A".repeat(40_000) + "\n").toByteArray(Charsets.US_ASCII)
        val giantLines = Ole2DocumentReader.extractReadableText(giantLine)
        assertTrue(giantLines.isNotEmpty())
        assertTrue("Expected single line to be capped at 16,384 chars", giantLines.first().length <= 16_384)
    }

    @Test
    fun cellFormatter_rejectsOutOfRangeAndNonFiniteExcelSerialDates() {
        assertEquals("#NUM!", CellFormatter.formatExcelDate(Double.NaN, "yyyy-mm-dd", false))
        assertEquals("#NUM!", CellFormatter.formatExcelDate(Double.POSITIVE_INFINITY, "yyyy-mm-dd", false))
        assertEquals("#NUM!", CellFormatter.formatExcelDate(1e12, "yyyy-mm-dd", false))
        assertEquals("#NUM!", CellFormatter.formatExcelDate(-1.0, "yyyy-mm-dd", false))
        val valid = CellFormatter.formatExcelDate(45000.0, "yyyy-mm-dd", false)
        assertFalse(valid == "#NUM!")
    }

    @Test
    fun remoteNetworkClients_validatesPathsAndShareNames() {
        assertEquals("/docs/report.pdf", RemoteNetworkClients.validateRemotePath("/docs/report.pdf"))
        assertTrue(RemoteNetworkClients.isSafeRemoteEntryName("Public"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("../admin$"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("share\r\nCWD /"))

        val unsafePaths = listOf(
            "/docs/../../etc/passwd",
            "/docs/file\r\nDELE /important",
            "/docs/file\u0000.txt"
        )
        for (bad in unsafePaths) {
            try {
                RemoteNetworkClients.validateRemotePath(bad)
                fail("Expected SecurityException for unsafe remote path: $bad")
            } catch (_: SecurityException) {
                // Expected
            }
        }
    }

    @Test
    fun backgroundRemover_rejectsOversizedMaskDimensions() {
        try {
            SubjectAlphaMask.createFullForeground(10_000, 10_000)
            fail("Expected IllegalArgumentException for oversized mask allocation")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        try {
            BackgroundRemoverEngine.computeSmartBackdropMask(IntArray(4), 10_000, 10_000)
            fail("Expected IllegalArgumentException for oversized backdrop mask")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        val small = BackgroundRemoverEngine.computeSmartBackdropMask(IntArray(16) { 0xFFFFFFFF.toInt() }, 4, 4)
        assertEquals(4, small.width)
        assertEquals(4, small.height)
    }

    @Test
    fun lrcParser_stopsAtMaxLineCap() {
        val sb = StringBuilder()
        repeat(12_000) { idx ->
            val min = (idx / 60) % 99
            val sec = idx % 60
            sb.append(String.format("[%02d:%02d.00]lyric %d\n", min, sec, idx))
        }
        val parsed = LrcParser.parse(sb.toString())
        assertTrue("Expected LRC parser to cap lines at ${LrcParser.MAX_LRC_LINES}", parsed.size <= LrcParser.MAX_LRC_LINES)
    }

    @Test
    fun appCacheManager_ephemeralBytesAndPrune_doNotEscapeViaSymlink() {
        val tempRoot = Files.createTempDirectory("openfile_cache_p3_test").toFile()
        val outsideDir = Files.createTempDirectory("openfile_outside_p3_test").toFile()
        try {
            val secretOutside = File(outsideDir, "secret.bin").apply { writeBytes(ByteArray(4096) { 7 }) }
            val managedDir = File(tempRoot, "zip_entry_preview").apply { mkdirs() }
            val localFile = File(managedDir, "ok.tmp").apply { writeBytes(ByteArray(128) { 1 }) }
            val link = File(managedDir, "escape_link.bin")
            Files.createSymbolicLink(link.toPath(), secretOutside.toPath())

            val counted = AppCacheManager.ephemeralCacheBytes(tempRoot)
            assertEquals("Symlink outside cacheDir must not be counted", 128L, counted)

            AppCacheManager.prune(tempRoot, limitBytes = 0L)
            assertTrue("Outside symlink target must remain untouched after prune", secretOutside.exists())
            assertFalse("Local cache file should be pruned", localFile.exists())
        } finally {
            tempRoot.deleteRecursively()
            outsideDir.deleteRecursively()
        }
    }
}
