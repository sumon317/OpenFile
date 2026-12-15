package com.example.core.cast

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import kotlin.concurrent.thread

/**
 * Tiny single-file HTTP server used to hand local media to a Cast receiver on the TV.
 *
 * The receiver fetches the file over the local network, so this supports `HEAD`, `GET`
 * and single `Range` requests (the receiver needs ranges for seeking).
 */
class LocalHttpFileServer(
    private val file: File,
    private val contentType: String
) {
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    val port: Int
        @Synchronized get() = serverSocket?.localPort ?: -1

    /** Starts the server on an ephemeral port and returns it. */
    @Synchronized
    fun start(): Int {
        serverSocket?.let { return it.localPort }
        val socket = ServerSocket(0)
        serverSocket = socket
        acceptThread = thread(isDaemon = true, name = "openfile-cast-http") {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    thread(isDaemon = true) { handleClient(client) }
                } catch (_: IOException) {
                    break
                }
            }
        }
        return socket.localPort
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }

    /** Public URL of the file for a receiver that can reach this device at [host]. */
    fun url(host: String): String {
        val encoded = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
        return "http://$host:$port/$encoded"
    }

    private fun handleClient(client: Socket) {
        try {
            client.use { sock ->
                sock.soTimeout = 10_000
                val input = BufferedInputStream(sock.getInputStream())
                val output = BufferedOutputStream(sock.getOutputStream())

                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()

                var rangeStart = 0L
                var rangeEnd = file.length() - 1
                var isRange = false
                while (true) {
                    val header = readLine(input) ?: break
                    if (header.isEmpty()) break
                    if (header.startsWith("Range:", ignoreCase = true)) {
                        val match = Regex("bytes=(\\d*)-(\\d*)").find(header)
                        if (match != null) {
                            val start = match.groupValues[1]
                            val end = match.groupValues[2]
                            isRange = true
                            if (start.isNotEmpty()) rangeStart = start.toLong()
                            if (end.isNotEmpty()) rangeEnd = end.toLong()
                            if (start.isEmpty() && end.isNotEmpty()) {
                                rangeStart = (file.length() - end.toLong()).coerceAtLeast(0L)
                                rangeEnd = file.length() - 1
                            }
                        }
                    }
                }

                val fileLength = file.length()
                rangeEnd = rangeEnd.coerceIn(0L, (fileLength - 1).coerceAtLeast(0L))
                rangeStart = rangeStart.coerceIn(0L, rangeEnd)
                val length = rangeEnd - rangeStart + 1

                val status = if (isRange) "206 Partial Content" else "200 OK"
                val headerText = buildString {
                    append("HTTP/1.1 $status\r\n")
                    append("Content-Type: $contentType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $length\r\n")
                    if (isRange) {
                        append("Content-Range: bytes $rangeStart-$rangeEnd/$fileLength\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                output.write(headerText.toByteArray(Charsets.US_ASCII))

                if (method != "HEAD" && fileLength > 0) {
                    file.inputStream().use { stream ->
                        stream.skipFully(rangeStart)
                        var remaining = length
                        val buffer = ByteArray(64 * 1024)
                        while (remaining > 0) {
                            val read = stream.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            remaining -= read
                        }
                    }
                }
                output.flush()
            }
        } catch (_: IOException) {
            // Receiver aborted the connection - nothing to do.
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            when (b) {
                '\r'.code -> {
                    input.read()
                    return sb.toString()
                }
                '\n'.code -> return sb.toString()
                else -> sb.append(b.toChar())
            }
        }
    }

    private fun InputStream.skipFully(count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else if (read() == -1) {
                return
            } else {
                remaining--
            }
        }
    }
}
