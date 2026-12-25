package com.example

import com.example.core.datastore.GridDisplayTuning
import com.example.core.document.EpubCoverExtractor
import com.example.core.media.MediaSummaryKind
import com.example.core.media.MultiMediaSummaryEngine
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EnhancementsTest {

    // ---- #34 GridDisplayTuning ----

    @Test
    fun gridDisplayTuning_clampsAndKeepsTwoColumnPhoneFloor() {
        assertEquals(GridDisplayTuning.DEFAULT_CELL_SIZE_DP, GridDisplayTuning.clampCellSize(Float.NaN), 0.01f)
        assertEquals(88f, GridDisplayTuning.clampCellSize(20f), 0.01f)
        assertEquals(260f, GridDisplayTuning.clampCellSize(500f), 0.01f)
        assertTrue(GridDisplayTuning.isDefault(140f))
        assertFalse(GridDisplayTuning.isDefault(180f))

        // On a 390dp phone portrait, 260dp must cap down so 2 columns remain (390 - 34) / 2 = 178dp.
        assertEquals(178f, GridDisplayTuning.effectiveMinCellSizeDp(260f, 390), 0.01f)
        // On a 1024dp tablet landscape, 260dp stays untouched so user zoom persists accurately.
        assertEquals(260f, GridDisplayTuning.effectiveMinCellSizeDp(260f, 1024), 0.01f)
        // Denser zoom (100dp) stays untouched on both phone and tablet.
        assertEquals(100f, GridDisplayTuning.effectiveMinCellSizeDp(100f, 390), 0.01f)
    }

    // ---- #38 & #39 MultiMediaSummaryEngine ----

    @Test
    fun multiMediaSummary_buildsAudioCountsSizeLocationAndM3u() {
        val tracks = listOf(
            FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/storage/emulated/0/Music/Rock/a.mp3",
                displayName = "Track A.mp3",
                parentUriOrPath = "/storage/emulated/0/Music/Rock",
                isDirectory = false,
                sizeBytes = 4_000_000L,
                lastModifiedEpochMs = 1_700_000_000_000L,
                mimeType = "audio/mpeg"
            ),
            FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/storage/emulated/0/Music/Rock/b.mp3",
                displayName = "Track B.mp3",
                parentUriOrPath = "/storage/emulated/0/Music/Rock",
                isDirectory = false,
                sizeBytes = 6_000_000L,
                lastModifiedEpochMs = 1_700_000_500_000L,
                mimeType = "audio/mpeg"
            )
        )
        val summary = MultiMediaSummaryEngine.buildBaseSummary(tracks)
        assertEquals(MediaSummaryKind.AUDIO, summary.mediaKind)
        assertEquals(2, summary.totalCount)
        assertEquals(2, summary.fileCount)
        assertEquals(0, summary.folderCount)
        assertEquals(10_000_000L, summary.totalBytes)
        assertEquals("MP3", summary.extensionsSummary)
        assertEquals("Internal Storage › Music › Rock", summary.locationLabel)
        assertEquals(1_700_000_500_000L, summary.latestModifiedMs)

        assertEquals("11m 42s", MultiMediaSummaryEngine.formatDurationHuman((11 * 60 + 42) * 1000L))
        assertEquals("1h 2m 5s", MultiMediaSummaryEngine.formatDurationHuman((3600 + 125) * 1000L))
        assertEquals("Unknown", MultiMediaSummaryEngine.formatDurationHuman(0L))
        assertTrue(MultiMediaSummaryEngine.formatExactBytes(12_897_434L).contains("12,897,434 bytes"))

        val m3u = MultiMediaSummaryEngine.buildM3uPlaylistContent(tracks, "Road Trip")
        assertTrue(m3u.startsWith("#EXTM3U"))
        assertTrue(m3u.contains("#PLAYLIST:Road Trip"))
        assertTrue(m3u.contains("#EXTINF:-1,Track A.mp3"))
        assertTrue(m3u.contains("/storage/emulated/0/Music/Rock/b.mp3"))
        assertEquals("Road_Trip.m3u", MultiMediaSummaryEngine.sanitizePlaylistFileName("Road:Trip"))
        assertEquals("mix.m3u8", MultiMediaSummaryEngine.sanitizePlaylistFileName("mix.m3u8"))
    }

    // ---- #40 EpubCoverExtractor ----

    @Test
    fun epubCoverExtractor_parsesEpub2AndEpub3AndRejectsZipSlip() {
        val fakeCover = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)

        val epub3File = File.createTempFile("test_epub3_", ".epub")
        val epub2File = File.createTempFile("test_epub2_", ".epub")
        try {
            writeTestEpub(
                file = epub3File,
                opfPath = "OEBPS/content.opf",
                opfXml = """
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata></metadata>
                      <manifest>
                        <item id="cov" href="images/cover%20art.png" media-type="image/png" properties="cover-image"/>
                      </manifest>
                    </package>
                """.trimIndent(),
                coverEntryPath = "OEBPS/images/cover art.png",
                coverBytes = fakeCover
            )
            assertArrayEquals(fakeCover, EpubCoverExtractor.extractCoverBytesFromFile(epub3File))

            writeTestEpub(
                file = epub2File,
                opfPath = "content.opf",
                opfXml = """
                    <package version="2.0">
                      <metadata>
                        <meta name="cover" content="img-cover"/>
                      </metadata>
                      <manifest>
                        <item id="img-cover" href="cover.png" media-type="image/png"/>
                      </manifest>
                    </package>
                """.trimIndent(),
                coverEntryPath = "cover.png",
                coverBytes = fakeCover
            )
            assertArrayEquals(fakeCover, EpubCoverExtractor.extractCoverBytesFromFile(epub2File))

            // Security checks: zip-slip and absolute paths must be rejected.
            assertNull(EpubCoverExtractor.sanitizeZipEntryPath("../secret.png"))
            assertNull(EpubCoverExtractor.sanitizeZipEntryPath("/etc/passwd"))
            assertNull(EpubCoverExtractor.resolveRelativeZipPath("OEBPS", "../../outside.jpg"))
        } finally {
            epub3File.delete()
            epub2File.delete()
        }
    }

    private fun writeTestEpub(
        file: File,
        opfPath: String,
        opfXml: String,
        coverEntryPath: String,
        coverBytes: ByteArray
    ) {
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(opfPath))
            zip.write(opfXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(coverEntryPath))
            zip.write(coverBytes)
            zip.closeEntry()
        }
    }
}
