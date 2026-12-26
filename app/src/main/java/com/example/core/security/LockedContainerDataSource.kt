package com.example.core.security

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.min

/**
 * Seekable Media3 [DataSource] that decrypts `.oflock` AES-256-GCM chunks lazily in RAM
 * without extracting the container to `cache/oflock_unlocked` (#22).
 *
 * URI format: `oflock-stream://<sessionId>/<urlEncodedOriginalName>`
 */
@UnstableApi
class LockedContainerDataSource : BaseDataSource(/* isNetwork = */ false) {

    companion object {
        const val SCHEME = "oflock-stream"

        fun buildUri(session: LockedContainerStreamSession): Uri {
            return Uri.Builder()
                .scheme(SCHEME)
                .authority(session.sessionId)
                .appendPath(session.originalName)
                .build()
        }

        fun extractSessionId(uri: Uri?): String? {
            if (uri == null || !uri.scheme.equals(SCHEME, ignoreCase = true)) return null
            return uri.authority?.takeIf { it.isNotBlank() }
        }
    }

    private var currentUri: Uri? = null
    private var session: LockedContainerStreamSession? = null
    private var raf: RandomAccessFile? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    // Tiny 2-chunk in-memory LRU cache (~512 KB max) to make sequential reads & micro-seeks fast
    private val chunkCache = LinkedHashMap<Int, ByteArray>(4, 0.75f, true)

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        val sessionId = extractSessionId(uri)
            ?: throw IOException("Invalid oflock-stream URI: $uri")
        val resolved = LockedStreamSessionRegistry.get(sessionId)
            ?: throw IOException("Unlocked streaming session expired or revoked")
        if (!resolved.lockedFile.exists() || !resolved.lockedFile.isFile) {
            throw IOException("Locked container file not found: ${resolved.lockedFile.name}")
        }

        val startPos = dataSpec.position
        if (startPos < 0L || startPos > resolved.plaintextSize) {
            throw IOException("Requested stream position $startPos out of bounds (size=${resolved.plaintextSize})")
        }

        val available = resolved.plaintextSize - startPos
        val toRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            min(available, dataSpec.length)
        } else {
            available
        }

        raf = RandomAccessFile(resolved.lockedFile, "r")
        session = resolved
        currentUri = uri
        position = startPos
        bytesRemaining = toRead
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT
        val activeSession = session ?: throw IOException("Streaming session not open")
        val activeRaf = raf ?: throw IOException("Container handle closed")

        val maxToRead = min(length.toLong(), bytesRemaining).toInt()
        val readCount = try {
            FilePasswordEngine.readDecryptedRange(
                session = activeSession,
                raf = activeRaf,
                plaintextOffset = position,
                dest = buffer,
                destOffset = offset,
                length = maxToRead,
                chunkCache = chunkCache
            )
        } catch (t: Throwable) {
            throw IOException("Failed to decrypt streaming chunk: ${t.message}", t)
        }

        if (readCount <= 0) return C.RESULT_END_OF_INPUT
        position += readCount.toLong()
        bytesRemaining -= readCount.toLong()
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        session = null
        // Zero out cached plaintext chunks in RAM before dropping references
        chunkCache.values.forEach { it.fill(0) }
        chunkCache.clear()
        try {
            raf?.close()
        } catch (_: Throwable) {
        } finally {
            raf = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}

/**
 * Delegating Media3 [DataSource.Factory] that routes `oflock-stream://` URIs to
 * [LockedContainerDataSource] and all other URIs to [fallbackFactory].
 */
@UnstableApi
class LockedContainerAwareDataSourceFactory(
    private val fallbackFactory: DataSource.Factory
) : DataSource.Factory {
    override fun createDataSource(): DataSource {
        return RoutingDataSource(fallbackFactory.createDataSource())
    }

    private class RoutingDataSource(
        private val fallback: DataSource
    ) : DataSource {
        private var active: DataSource? = null
        private val listeners = mutableListOf<androidx.media3.datasource.TransferListener>()

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            listeners.add(transferListener)
            fallback.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val target: DataSource = if (dataSpec.uri.scheme.equals(LockedContainerDataSource.SCHEME, ignoreCase = true)) {
                LockedContainerDataSource().also { ds ->
                    listeners.forEach { ds.addTransferListener(it) }
                }
            } else {
                fallback
            }
            active = target
            return target.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = active?.uri

        override fun close() {
            try {
                active?.close()
            } finally {
                active = null
            }
        }
    }
}
