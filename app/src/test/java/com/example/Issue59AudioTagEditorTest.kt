package com.example

import com.example.core.media.AudioTagEditor
import com.example.core.media.AudioTagPatch
import com.example.core.media.SingleAudioTagEdit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class Issue59AudioTagEditorTest {

    private val fakePng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )
    private val fakeAudioTail = byteArrayOf(
        0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64,
        0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77
    )

    @Test
    fun applySingleTagEdit_writesAndRemovesCoverAndPreservesUnrelatedFramesAndAudio() {
        val dir = createTempDirectory("issue59_tags").toFile()
        try {
            val mp3 = File(dir, "sample.mp3")
            mp3.writeBytes(fakeAudioTail)

            // Seed unrelated genre & year frames first
            AudioTagEditor.writeMp3TagsAtomic(mp3, AudioTagPatch(genre = "Synthwave", year = "2026"))

            // Edit Title, Artist, Album + embed PNG cover art
            val writeResult = AudioTagEditor.applySingleTagEdit(
                file = mp3,
                edit = SingleAudioTagEdit(
                    title = "Midnight Drive",
                    artist = "Nova Pulse",
                    album = "Neon Horizons",
                    newCoverArtBytes = fakePng,
                    newCoverArtMimeType = "image/png"
                )
            )
            assertTrue("Expected tag write to succeed: ${writeResult.exceptionOrNull()}", writeResult.isSuccess)

            val read1 = AudioTagEditor.readMp3Tags(mp3)
            assertEquals("Midnight Drive", read1.title)
            assertEquals("Nova Pulse", read1.artist)
            assertEquals("Neon Horizons", read1.album)
            assertEquals("Synthwave", read1.genre)
            assertEquals("2026", read1.year)
            assertEquals("image/png", read1.coverArtMimeType)
            assertArrayEquals(fakePng, read1.coverArtBytes)

            // Verify raw trailing audio frame bytes remain intact
            val raw1 = mp3.readBytes()
            val tail1 = raw1.copyOfRange(raw1.size - fakeAudioTail.size, raw1.size)
            assertArrayEquals(fakeAudioTail, tail1)

            // Remove cover art cleanly while keeping tags and audio
            val removeResult = AudioTagEditor.applySingleTagEdit(
                file = mp3,
                edit = SingleAudioTagEdit(
                    title = "Midnight Drive",
                    artist = "Nova Pulse",
                    album = "Neon Horizons",
                    removeCoverArt = true
                )
            )
            assertTrue(removeResult.isSuccess)

            val read2 = AudioTagEditor.readMp3Tags(mp3)
            assertEquals("Midnight Drive", read2.title)
            assertNull(read2.coverArtBytes)
            val raw2 = mp3.readBytes()
            val tail2 = raw2.copyOfRange(raw2.size - fakeAudioTail.size, raw2.size)
            assertArrayEquals(fakeAudioTail, tail2)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun applySingleTagEdit_rejectsUnsupportedContainersGracefullyWithoutModifyingFile() {
        val dir = createTempDirectory("issue59_unsupported").toFile()
        try {
            val flac = File(dir, "track.flac")
            val original = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte(), 1, 2, 3)
            flac.writeBytes(original)

            val result = AudioTagEditor.applySingleTagEdit(
                file = flac,
                edit = SingleAudioTagEdit(title = "X", artist = "Y", album = "Z")
            )
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is UnsupportedOperationException)
            assertNotNull(result.exceptionOrNull()?.message?.contains("FLAC"))
            assertArrayEquals(original, flac.readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun exportCoverArt_defaultsToPngAndAvoidsOverwritingExistingFiles() {
        val dir = createTempDirectory("issue59_export").toFile()
        try {
            val first = AudioTagEditor.exportCoverArt(fakePng, "image/png", dir, "My Song").getOrThrow()
            val second = AudioTagEditor.exportCoverArt(fakePng, "image/png", dir, "My Song").getOrThrow()
            assertEquals("png", first.extension)
            assertEquals("png", second.extension)
            assertTrue(first.name != second.name)
            assertArrayEquals(fakePng, first.readBytes())
            assertArrayEquals(fakePng, second.readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }
}
