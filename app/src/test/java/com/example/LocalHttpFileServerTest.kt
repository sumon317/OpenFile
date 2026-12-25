package com.example

import com.example.core.cast.LocalHttpFileServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files

class LocalHttpFileServerTest {

    @Test
    fun servesFullFileRangeAndHeadRequests() {
        val file = Files.createTempFile("cast_media", ".mp4").toFile()
        file.writeBytes(ByteArray(1000) { (it % 251).toByte() })
        val expected = file.readBytes()
        val server = LocalHttpFileServer(file, "video/mp4")
        try {
            val port = server.start()
            assertTrue("Server should listen on an ephemeral port", port > 0)
            val url = URL(server.url("127.0.0.1"))

            // Full GET
            val full = url.openConnection() as HttpURLConnection
            full.requestMethod = "GET"
            assertEquals(200, full.responseCode)
            assertEquals("video/mp4", full.contentType)
            assertTrue(full.inputStream.readBytes().contentEquals(expected))

            // Range GET (what the Cast receiver uses for seeking)
            val ranged = url.openConnection() as HttpURLConnection
            ranged.setRequestProperty("Range", "bytes=100-199")
            assertEquals(206, ranged.responseCode)
            assertTrue(ranged.inputStream.readBytes().contentEquals(expected.copyOfRange(100, 200)))

            // HEAD
            val head = url.openConnection() as HttpURLConnection
            head.requestMethod = "HEAD"
            assertEquals(200, head.responseCode)
            assertEquals("1000", head.getHeaderField("Content-Length"))
        } finally {
            server.stop()
            file.delete()
        }
    }

    @Test
    fun rejectsWrongTokenAndMalformedRangesAndHandlesEmptyFiles() {
        val file = Files.createTempFile("cast_media_edge", ".mp4").toFile()
        file.writeBytes(ByteArray(256) { it.toByte() })
        val server = LocalHttpFileServer(file, "video/mp4")
        try {
            val port = server.start()
            val validUrl = URL(server.url("127.0.0.1"))

            // Unauthorized / missing session token path -> 404
            val wrongPath = URL("http://127.0.0.1:$port/wrong-token/file.mp4").openConnection() as HttpURLConnection
            wrongPath.requestMethod = "GET"
            assertEquals(404, wrongPath.responseCode)

            // Malformed Range header -> 416 (must not crash worker thread)
            val badRange = validUrl.openConnection() as HttpURLConnection
            badRange.setRequestProperty("Range", "bytes=999999999999999999999999-abc")
            assertEquals(416, badRange.responseCode)

            // Server still healthy after malformed Range
            val okAfterBad = validUrl.openConnection() as HttpURLConnection
            okAfterBad.requestMethod = "HEAD"
            assertEquals(200, okAfterBad.responseCode)
            assertEquals("256", okAfterBad.getHeaderField("Content-Length"))
        } finally {
            server.stop()
            file.delete()
        }

        // Empty (0-byte) file -> 200 OK with Content-Length: 0
        val emptyFile = Files.createTempFile("cast_empty", ".mp4").toFile()
        val emptyServer = LocalHttpFileServer(emptyFile, "video/mp4")
        try {
            emptyServer.start()
            val emptyUrl = URL(emptyServer.url("127.0.0.1"))
            val conn = emptyUrl.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            assertEquals(200, conn.responseCode)
            assertEquals("0", conn.getHeaderField("Content-Length"))
            assertEquals(0, conn.inputStream.readBytes().size)
        } finally {
            emptyServer.stop()
            emptyFile.delete()
        }
    }

    @Test
    fun servesArtworkWithValidTokenAndReturns404WithoutArtworkOrWrongToken() {
        val media = Files.createTempFile("cast_song", ".mp3").toFile()
        val art = Files.createTempFile("cast_art", ".png").toFile()
        val artBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
        media.writeBytes(byteArrayOf(1, 2, 3))
        art.writeBytes(artBytes)

        val server = LocalHttpFileServer(
            file = media,
            contentType = "audio/mpeg",
            artworkFile = art,
            artworkContentType = "image/png"
        )
        try {
            val port = server.start()
            val artUrl = URL(server.artworkUrl("127.0.0.1")!!)
            val conn = artUrl.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            assertEquals(200, conn.responseCode)
            assertEquals("image/png", conn.contentType)
            assertTrue(conn.inputStream.readBytes().contentEquals(artBytes))

            val badToken = URL("http://127.0.0.1:$port/wrong-token/artwork/${art.name}").openConnection() as HttpURLConnection
            badToken.requestMethod = "GET"
            assertEquals(404, badToken.responseCode)
        } finally {
            server.stop()
            media.delete()
            art.delete()
        }

        val noArtServer = LocalHttpFileServer(media, "audio/mpeg")
        try {
            val port = noArtServer.start()
            assertEquals(null, noArtServer.artworkUrl("127.0.0.1"))
            val validToken = noArtServer.url("127.0.0.1").substringAfter(":$port/").substringBefore("/")
            val missing = URL("http://127.0.0.1:$port/$validToken/artwork/cover.jpg").openConnection() as HttpURLConnection
            missing.requestMethod = "GET"
            assertEquals(404, missing.responseCode)
        } finally {
            noArtServer.stop()
        }
    }
}
