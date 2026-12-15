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
}
