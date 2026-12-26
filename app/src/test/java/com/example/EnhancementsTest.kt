package com.example

import com.example.core.datastore.GridDisplayTuning
import com.example.core.document.EpubBookReader
import com.example.core.document.EpubCoverExtractor
import com.example.core.document.EpubReaderTheme
import com.example.core.media.AudioTagEditor
import com.example.core.media.AudioTagPatch
import com.example.core.media.MediaSummaryKind
import com.example.core.media.MultiMediaSummaryEngine
import com.example.core.media.VideoAudioExtractor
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

    // ---- #38 AudioTagEditor ----

    @Test
    fun audioTagEditor_roundTripsId3v23AndPreservesOtherFieldsAndAudioBytes() {
        val mp3File = File.createTempFile("test_tags_", ".mp3")
        val oggFile = File.createTempFile("test_skip_", ".ogg")
        try {
            val audioPayload = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 1, 2, 3, 4, 5, 6)
            mp3File.writeBytes(audioPayload)

            val res1 = AudioTagEditor.applyBatchPatch(
                listOf(mp3File, oggFile),
                AudioTagPatch(artist = "OpenFile Artist", album = "Test Album", genre = "Electronic", year = "2026")
            )
            assertEquals(1, res1.updatedCount)
            assertEquals(1, res1.skippedUnsupported)
            assertTrue(res1.failedFiles.isEmpty())

            val tags1 = AudioTagEditor.readMp3Tags(mp3File)
            assertEquals("OpenFile Artist", tags1.artist)
            assertEquals("Test Album", tags1.album)
            assertEquals("Electronic", tags1.genre)
            assertEquals("2026", tags1.year)

            // Partial patch: blank fields must keep existing values intact.
            val res2 = AudioTagEditor.applyBatchPatch(listOf(mp3File), AudioTagPatch(album = "Updated Album"))
            assertEquals(1, res2.updatedCount)
            val tags2 = AudioTagEditor.readMp3Tags(mp3File)
            assertEquals("OpenFile Artist", tags2.artist)
            assertEquals("Updated Album", tags2.album)
            assertEquals("Electronic", tags2.genre)
            assertEquals("2026", tags2.year)

            // Verify raw audio frame bytes are preserved at end of file.
            val bytes = mp3File.readBytes()
            assertTrue(bytes.size > audioPayload.size)
            assertArrayEquals(audioPayload, bytes.copyOfRange(bytes.size - audioPayload.size, bytes.size))
        } finally {
            mp3File.delete()
            oggFile.delete()
        }
    }

    // ---- #38 VideoAudioExtractor pure helpers ----

    @Test
    fun videoAudioExtractor_mapsContainersAndAvoidsCollisions() {
        val dir = kotlin.io.path.createTempDirectory("extract_test_").toFile()
        try {
            val out1 = VideoAudioExtractor.buildUniqueOutputFile(dir, "my:video.mp4", "m4a")
            assertEquals("my_video_audio.m4a", out1.name)
            out1.writeText("x")
            val out2 = VideoAudioExtractor.buildUniqueOutputFile(dir, "my:video.mp4", "m4a")
            assertEquals("my_video_audio_1.m4a", out2.name)
            assertNull(VideoAudioExtractor.resolveOutputContainer("audio/unknown-codec"))
        } finally {
            dir.deleteRecursively()
        }
    }

    // ---- #40 Phase 3 EpubBookReader ----

    @Test
    fun epubBookReader_parsesSpineTocAndDetectsArabicRtl() {
        val epubFile = File.createTempFile("test_book_", ".epub")
        try {
            ZipOutputStream(FileOutputStream(epubFile)).use { zip ->
                zip.putNextEntry(ZipEntry("META-INF/container.xml"))
                zip.write(
                    """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                )
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
                zip.write(
                    """
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Sample Handbook</dc:title>
                        <dc:creator>OpenFile Team</dc:creator>
                        <dc:language>en</dc:language>
                      </metadata>
                      <manifest>
                        <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
                        <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="c2" href="ch2_ar.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine>
                        <itemref idref="c1"/>
                        <itemref idref="c2"/>
                      </spine>
                    </package>
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                )
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("OEBPS/nav.xhtml"))
                zip.write(
                    """<html><body><nav><ol><li><a href="ch1.xhtml">Introduction</a></li><li><a href="ch2_ar.xhtml">الفصل الثاني</a></li></ol></nav></body></html>"""
                        .toByteArray(Charsets.UTF_8)
                )
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
                zip.write("""<html><body><h1>Intro</h1><script>alert(1)</script><p>Hello reader</p></body></html>""".toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("OEBPS/ch2_ar.xhtml"))
                zip.write("""<html><body><h1>مرحبا</h1><p>هذا نص عربي لاختبار اتجاه القراءة من اليمين إلى اليسار.</p></body></html>""".toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val book = EpubBookReader.loadBookFromFile(epubFile)!!
            assertEquals("Sample Handbook", book.title)
            assertEquals("OpenFile Team", book.author)
            assertEquals(2, book.chapters.size)
            assertEquals("Introduction", book.chapters[0].title)
            assertEquals("الفصل الثاني", book.chapters[1].title)

            val ltrHtml = EpubBookReader.prepareChapterHtml(
                "<html><body><script>bad()</script><p>Hello world</p></body></html>",
                "OEBPS/ch1.xhtml",
                EpubReaderTheme.DAY,
                18,
                "en"
            )
            assertTrue(ltrHtml.contains("""dir="ltr""""))
            assertFalse(ltrHtml.contains("<script>"))
            assertTrue(ltrHtml.contains("https://${EpubBookReader.VIRTUAL_HOST}/OEBPS/"))

            val rtlHtml = EpubBookReader.prepareChapterHtml(
                "<html><body><p>هذا نص عربي لاختبار اتجاه القراءة</p></body></html>",
                "OEBPS/ch2_ar.xhtml",
                EpubReaderTheme.WARM,
                20,
                "en"
            )
            assertTrue(rtlHtml.contains("""dir="rtl""""))
            assertTrue(rtlHtml.contains(EpubReaderTheme.WARM.bgHex))
        } finally {
            epubFile.delete()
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
