package com.example.core.cast

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Tiny single-file HTTP server used to hand local media to a Cast receiver on the TV.
 *
 * The receiver fetches the file over the local network, so this supports `HEAD`, `GET`
 * and single `Range` requests (the receiver needs ranges for seeking). Each instance
 * requires a random per-session path token so arbitrary LAN scans cannot read the file.
 */
class LocalHttpFileServer(
    private val file: File,
    private val contentType: String,
    private val bindAddress: String? = null,
    private val artworkFile: File? = null,
    private val artworkContentType: String? = null
) {
    private val sessionToken: String = UUID.randomUUID().toString()
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerPool: ExecutorService? = null

    val port: Int
        @Synchronized get() = serverSocket?.localPort ?: -1

    /** Starts the server on an ephemeral port and returns it. */
    @Synchronized
    fun start(): Int {
        serverSocket?.let { return it.localPort }
        val bindInet = bindAddress?.trim()?.takeIf { it.isNotBlank() && it != "0.0.0.0" }?.let {
            runCatching { java.net.InetAddress.getByName(it) }.getOrNull()
        }
        val socket = if (bindInet != null) ServerSocket(0, 16, bindInet) else ServerSocket(0)
        serverSocket = socket
        val threadIdx = AtomicInteger(1)
        val pool = java.util.concurrent.ThreadPoolExecutor(
            MAX_CONCURRENT_CLIENTS,
            MAX_CONCURRENT_CLIENTS,
            30L,
            java.util.concurrent.TimeUnit.SECONDS,
            java.util.concurrent.ArrayBlockingQueue(16),
            { r ->
                Thread(r, "openfile-cast-http-worker-${threadIdx.getAndIncrement()}").apply {
                    isDaemon = true
                }
            },
            java.util.concurrent.ThreadPoolExecutor.AbortPolicy()
        )
        workerPool = pool
        acceptThread = thread(isDaemon = true, name = "openfile-cast-http") {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    runCatching {
                        pool.execute { handleClient(client) }
                    }.onFailure {
                        runCatching { client.close() }
                    }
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
        runCatching { workerPool?.shutdownNow() }
        serverSocket = null
        workerPool = null
        acceptThread = null
    }

    /** Public URL of the file for a receiver that can reach this device at [host]. */
    fun url(host: String): String {
        val encoded = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
        return "http://$host:$port/$sessionToken/$encoded"
    }

    /** Public URL of the cover artwork served alongside this media file, if available. */
    fun artworkUrl(host: String): String? {
        val art = artworkFile?.takeIf { it.exists() && it.isFile && it.length() > 0L } ?: return null
        val encoded = URLEncoder.encode(art.name, "UTF-8").replace("+", "%20")
        return "http://$host:$port/$sessionToken/artwork/$encoded"
    }

    private fun handleClient(client: Socket) {
        try {
            client.use { sock ->
                sock.soTimeout = 10_000
                val input = BufferedInputStream(sock.getInputStream())
                val output = BufferedOutputStream(sock.getOutputStream())

                val headerDeadlineMs = System.currentTimeMillis() + 10_000L
                val requestLine = readLine(input, headerDeadlineMs) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    writeSimpleResponse(output, "400 Bad Request")
                    return
                }
                val method = parts[0].uppercase()
                if (method != "GET" && method != "HEAD") {
                    writeSimpleResponse(output, "405 Method Not Allowed")
                    return
                }

                val rawPath = parts[1].substringBefore('?')
                val trimmed = rawPath.removePrefix("/")
                val pathToken = trimmed.substringBefore('/')
                val subPath = trimmed.substringAfter('/', missingDelimiterValue = "")
                val tokenValid = rawPath.startsWith("/") &&
                    java.security.MessageDigest.isEqual(
                        pathToken.toByteArray(Charsets.UTF_8),
                        sessionToken.toByteArray(Charsets.UTF_8)
                    )
                if (!tokenValid) {
                    writeSimpleResponse(output, "404 Not Found")
                    return
                }

                val isArtworkRequest = subPath.startsWith("artwork/")
                val servedFile = if (isArtworkRequest) {
                    artworkFile?.takeIf { it.exists() && it.isFile }
                } else {
                    file
                }
                if (servedFile == null) {
                    writeSimpleResponse(output, "404 Not Found")
                    return
                }
                val servedContentType = if (isArtworkRequest) {
                    artworkContentType?.ifBlank { "image/jpeg" } ?: "image/jpeg"
                } else {
                    contentType
                }

                var rangeHeader: String? = null
                var headerCount = 0
                while (true) {
                    if (System.currentTimeMillis() > headerDeadlineMs) {
                        writeSimpleResponse(output, "408 Request Timeout")
                        return
                    }
                    val header = readLine(input, headerDeadlineMs) ?: break
                    if (header.isEmpty()) break
                    headerCount++
                    if (headerCount > MAX_HEADER_COUNT) {
                        writeSimpleResponse(output, "431 Request Header Fields Too Large")
                        return
                    }
                    if (header.startsWith("Range:", ignoreCase = true) && rangeHeader == null) {
                        rangeHeader = header.substringAfter(':').trim()
                    }
                }

                val fileLength = servedFile.length()
                var rangeStart = 0L
                var rangeEnd = (fileLength - 1).coerceAtLeast(0L)
                var isRange = false

                if (rangeHeader != null) {
                    val parsed = parseSingleByteRange(rangeHeader, fileLength)
                    if (parsed == null) {
                        writeRangeNotSatisfiable(output, fileLength)
                        return
                    }
                    isRange = true
                    rangeStart = parsed.first
                    rangeEnd = parsed.second
                }

                val length = if (fileLength == 0L) 0L else (rangeEnd - rangeStart + 1)
                val status = if (isRange) "206 Partial Content" else "200 OK"
                val safeContentType = servedContentType.filter { it != '\r' && it != '\n' && it.code >= 0x20 && it.code != 0x7F }
                    .ifBlank { "application/octet-stream" }
                val headerText = buildString {
                    append("HTTP/1.1 $status\r\n")
                    append("Content-Type: $safeContentType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $length\r\n")
                    if (isRange) {
                        append("Content-Range: bytes $rangeStart-$rangeEnd/$fileLength\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                output.write(headerText.toByteArray(Charsets.US_ASCII))

                if (method != "HEAD" && length > 0L) {
                    servedFile.inputStream().use { stream ->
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
        } catch (_: Throwable) {
            // Protect worker pool threads from malformed client input.
        }
    }

    /**
     * Parses a single `bytes=...` range header safely. Returns null when the header is
     * malformed or cannot be satisfied for [fileLength].
     */
    private fun parseSingleByteRange(value: String, fileLength: Long): Pair<Long, Long>? {
        if (fileLength <= 0L) return null
        if (!value.startsWith("bytes=", ignoreCase = true)) return null
        val spec = value.substring(6).trim()
        if (spec.contains(',')) return null // Multi-range not supported
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val startStr = spec.substring(0, dash).trim()
        val endStr = spec.substring(dash + 1).trim()
        if (startStr.isEmpty() && endStr.isEmpty()) return null

        val start: Long
        val end: Long
        if (startStr.isEmpty()) {
            val suffix = endStr.toLongOrNull() ?: return null
            if (suffix <= 0L) return null
            start = (fileLength - suffix).coerceAtLeast(0L)
            end = fileLength - 1
        } else {
            start = startStr.toLongOrNull() ?: return null
            if (start < 0L || start >= fileLength) return null
            end = if (endStr.isEmpty()) {
                fileLength - 1
            } else {
                val parsedEnd = endStr.toLongOrNull() ?: return null
                if (parsedEnd < start) return null
                minOf(parsedEnd, fileLength - 1)
            }
        }
        return start to end
    }

    private fun writeSimpleResponse(output: BufferedOutputStream, status: String) {
        val text = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(text.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun writeRangeNotSatisfiable(output: BufferedOutputStream, fileLength: Long) {
        val text = buildString {
            append("HTTP/1.1 416 Range Not Satisfiable\r\n")
            append("Content-Range: bytes */$fileLength\r\n")
            append("Content-Length: 0\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(text.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun readLine(input: InputStream, deadlineMs: Long): String? {
        val sb = StringBuilder()
        while (true) {
            if (System.currentTimeMillis() > deadlineMs) {
                throw IOException("HTTP request header timeout")
            }
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            when (b) {
                '\r'.code -> {
                    input.mark(1)
                    val next = input.read()
                    if (next != '\n'.code && next != -1) {
                        input.reset()
                    }
                    return sb.toString()
                }
                '\n'.code -> return sb.toString()
                else -> {
                    if (sb.length >= MAX_HEADER_LINE_LENGTH) {
                        throw IOException("HTTP header line exceeds maximum length")
                    }
                    sb.append(b.toChar())
                }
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

    companion object {
        private const val MAX_CONCURRENT_CLIENTS = 8
        private const val MAX_HEADER_LINE_LENGTH = 4096
        private const val MAX_HEADER_COUNT = 64
    }
}
