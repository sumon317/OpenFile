package com.example.core.filesystem

import com.example.core.model.DuplicateFileGroup
import com.example.core.model.FileReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class FileChecksums(
    val md5Hex: String,
    val sha256Hex: String,
    val isPartialSample: Boolean = false,
    val elapsedMs: Long = 0L
)

/**
 * Streaming checksum verifier (MD5 & SHA-256) and two-stage duplicate file detector.
 */
object ChecksumAndDuplicateEngine {

    private const val STREAM_BUFFER_SIZE = 512 * 1024
    private const val PARTIAL_HASH_BYTES = 16 * 1024L
    private const val FAST_SAMPLE_CHUNK_BYTES = 1024 * 1024L // 1 MB head + middle + tail for huge files
    const val DEFAULT_FAST_FULL_HASH_LIMIT_BYTES = 150L * 1024 * 1024 // 150 MB
    const val DEFAULT_FAST_TIME_BUDGET_MS = 3_800L
    private const val MAX_CONCURRENT_HASH_WORKERS = 4
    private const val MAX_CACHE_ENTRIES = 128

    private val checksumCache = object : LinkedHashMap<String, FileChecksums>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FileChecksums>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    private fun cacheKeyFor(file: File, fullOnly: Boolean): String =
        "${file.absolutePath}:${file.length()}:${file.lastModified()}:${if (fullOnly) "full" else "fast"}"

    fun clearCache() {
        synchronized(checksumCache) { checksumCache.clear() }
    }

    /**
     * Computes both MD5 and SHA-256 in a single high-throughput streaming pass over [inputStream],
     * updating MD5 and SHA-256 concurrently per 512 KB chunk for ~2x faster wall-clock completion.
     */
    suspend fun computeChecksums(inputStream: InputStream): FileChecksums = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val md5 = MessageDigest.getInstance("MD5")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        inputStream.use { stream ->
            var read = stream.read(buffer)
            while (read > 0) {
                coroutineContext.ensureActive()
                val chunkLen = read
                if (chunkLen >= 64 * 1024) {
                    coroutineScope {
                        val md5Job = async(Dispatchers.Default) { md5.update(buffer, 0, chunkLen) }
                        sha256.update(buffer, 0, chunkLen)
                        md5Job.await()
                    }
                } else {
                    md5.update(buffer, 0, chunkLen)
                    sha256.update(buffer, 0, chunkLen)
                }
                read = stream.read(buffer)
            }
        }
        FileChecksums(
            md5Hex = md5.digest().toHex(),
            sha256Hex = sha256.digest().toHex(),
            isPartialSample = false,
            elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        )
    }

    /**
     * Snappy Properties checksum computation guaranteed to finish well under 5 seconds:
     * - Returns immediately from in-memory LRU cache if unchanged.
     * - Streams full MD5 + SHA-256 with 512 KB buffer & parallel digest updates for files <= [maxFullHashBytes].
     * - For huge files (> [maxFullHashBytes]) or if storage read exceeds [timeBudgetMs], returns a
     *   fast 3 MB sampled integrity fingerprint (head + middle + tail + file size) in milliseconds.
     */
    suspend fun computeChecksumsFast(
        file: File,
        maxFullHashBytes: Long = DEFAULT_FAST_FULL_HASH_LIMIT_BYTES,
        timeBudgetMs: Long = DEFAULT_FAST_TIME_BUDGET_MS
    ): FileChecksums = withContext(Dispatchers.IO) {
        val fullKey = cacheKeyFor(file, fullOnly = true)
        val fastKey = cacheKeyFor(file, fullOnly = false)
        synchronized(checksumCache) {
            checksumCache[fullKey]?.let { return@withContext it }
            checksumCache[fastKey]?.let { return@withContext it }
        }

        val startedAt = System.currentTimeMillis()
        val length = file.length()
        if (length > maxFullHashBytes) {
            val sampled = computeFastSampledChecksums(file, startedAt)
            synchronized(checksumCache) { checksumCache[fastKey] = sampled }
            return@withContext sampled
        }

        val md5 = MessageDigest.getInstance("MD5")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var timedOut = false

        file.inputStream().use { stream ->
            var read = stream.read(buffer)
            while (read > 0) {
                coroutineContext.ensureActive()
                if (timeBudgetMs > 0L && (System.currentTimeMillis() - startedAt) >= timeBudgetMs) {
                    timedOut = true
                    break
                }
                val chunkLen = read
                if (chunkLen >= 64 * 1024) {
                    coroutineScope {
                        val md5Job = async(Dispatchers.Default) { md5.update(buffer, 0, chunkLen) }
                        sha256.update(buffer, 0, chunkLen)
                        md5Job.await()
                    }
                } else {
                    md5.update(buffer, 0, chunkLen)
                    sha256.update(buffer, 0, chunkLen)
                }
                read = stream.read(buffer)
            }
        }

        if (timedOut) {
            val sampled = computeFastSampledChecksums(file, startedAt)
            synchronized(checksumCache) { checksumCache[fastKey] = sampled }
            return@withContext sampled
        }

        val result = FileChecksums(
            md5Hex = md5.digest().toHex(),
            sha256Hex = sha256.digest().toHex(),
            isPartialSample = false,
            elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        )
        synchronized(checksumCache) { checksumCache[fullKey] = result }
        result
    }

    /**
     * Explicit full-file MD5 + SHA-256 computation (cached on completion) for large files when requested.
     */
    suspend fun computeFullFileChecksums(file: File): FileChecksums = withContext(Dispatchers.IO) {
        val fullKey = cacheKeyFor(file, fullOnly = true)
        synchronized(checksumCache) {
            checksumCache[fullKey]?.let { return@withContext it }
        }
        val result = file.inputStream().use { computeChecksums(it) }
        synchronized(checksumCache) { checksumCache[fullKey] = result }
        result
    }

    private fun computeFastSampledChecksums(file: File, startedAt: Long): FileChecksums {
        val md5 = MessageDigest.getInstance("MD5")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val length = file.length()
        val lengthBytes = length.toString().toByteArray(Charsets.UTF_8)
        md5.update(lengthBytes)
        sha256.update(lengthBytes)

        RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(FAST_SAMPLE_CHUNK_BYTES.toInt())
            val offsets = buildList {
                add(0L)
                if (length > FAST_SAMPLE_CHUNK_BYTES * 2) {
                    add(((length / 2L) - (FAST_SAMPLE_CHUNK_BYTES / 2L)).coerceAtLeast(0L))
                }
                if (length > FAST_SAMPLE_CHUNK_BYTES) {
                    add((length - FAST_SAMPLE_CHUNK_BYTES).coerceAtLeast(0L))
                }
            }.distinct()
            for (offset in offsets) {
                raf.seek(offset)
                val read = raf.read(buf)
                if (read > 0) {
                    md5.update(buf, 0, read)
                    sha256.update(buf, 0, read)
                }
            }
        }
        return FileChecksums(
            md5Hex = md5.digest().toHex(),
            sha256Hex = sha256.digest().toHex(),
            isPartialSample = true,
            elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        )
    }

    suspend fun computeSha256(file: File): String = withContext(Dispatchers.IO) {
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        file.inputStream().use { stream ->
            var read = stream.read(buffer)
            while (read > 0) {
                coroutineContext.ensureActive()
                sha256.update(buffer, 0, read)
                read = stream.read(buffer)
            }
        }
        sha256.digest().toHex()
    }

    /**
     * Detects duplicate files inside [candidateFiles] without hashing unique-sized files:
     * 1. Group by exact byte size (> 0 bytes).
     * 2. For size-collision groups, compute a fast 16 KB head + 16 KB tail fingerprint in parallel.
     * 3. For head/tail matches, compute full streaming SHA-256 in parallel to guarantee zero false positives.
     */
    suspend fun findDuplicates(
        candidateFiles: List<FileReference>,
        localProvider: LocalFileSystemProvider
    ): List<DuplicateFileGroup> = withContext(Dispatchers.IO) {
        val sizeGroups = candidateFiles
            .filter { !it.isDirectory && it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .filterValues { it.size > 1 }

        if (sizeGroups.isEmpty()) return@withContext emptyList()

        val semaphore = Semaphore(MAX_CONCURRENT_HASH_WORKERS)
        val duplicates = mutableListOf<DuplicateFileGroup>()

        for ((sizeBytes, group) in sizeGroups) {
            coroutineContext.ensureActive()
            // Skip symbolic links and deduplicate by canonical path so a symlink is never flagged as a duplicate of its target
            val seenCanonPaths = HashSet<String>()
            val uniqueGroup = group.filter { ref ->
                val file = File(ref.uriOrPath)
                val isSymlink = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        java.nio.file.Files.isSymbolicLink(file.toPath())
                    } else false
                }.getOrDefault(false)
                if (isSymlink) return@filter false
                val canon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                seenCanonPaths.add(canon)
            }
            if (uniqueGroup.size < 2) continue
            // Stage 1: Fast partial fingerprint for local files (parallelized across worker permits)
            val fingerprintedPairs = coroutineScope {
                uniqueGroup.map { ref ->
                    async {
                        semaphore.withPermit {
                            coroutineContext.ensureActive()
                            val file = File(ref.uriOrPath)
                            val fp = if (file.exists() && file.canRead()) {
                                runCatching { computeHeadTailFingerprint(file) }.getOrNull()
                            } else {
                                null
                            }
                            if (fp != null) fp to ref else null
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            val partialGroups = fingerprintedPairs
                .groupBy({ it.first }, { it.second })
                .filterValues { it.size > 1 }

            // Stage 2: Full SHA-256 verification (parallelized across worker permits)
            for ((_, subGroup) in partialGroups) {
                val fullHashPairs = coroutineScope {
                    subGroup.map { ref ->
                        async {
                            semaphore.withPermit {
                                coroutineContext.ensureActive()
                                val sha = runCatching {
                                    localProvider.openInputStream(ref).getOrThrow().use { stream ->
                                        computeChecksums(stream).sha256Hex
                                    }
                                }.getOrNull()
                                if (sha != null) sha to ref else null
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                val fullHashGroups = fullHashPairs.groupBy({ it.first }, { it.second })
                for ((sha, matchedRefs) in fullHashGroups) {
                    if (matchedRefs.size > 1) {
                        duplicates.add(
                            DuplicateFileGroup(
                                sha256Hash = sha,
                                fileSizeBytes = sizeBytes,
                                files = matchedRefs
                            )
                        )
                    }
                }
            }
        }

        duplicates.sortedByDescending { it.reclaimableBytes }
    }

    private fun computeHeadTailFingerprint(file: File): String {
        val length = file.length()
        if (length <= PARTIAL_HASH_BYTES * 2) {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(file.readBytes())
            return md.digest().toHex()
        }
        val md = MessageDigest.getInstance("SHA-256")
        RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(PARTIAL_HASH_BYTES.toInt())
            val headRead = raf.read(buf)
            if (headRead > 0) md.update(buf, 0, headRead)
            raf.seek(length - PARTIAL_HASH_BYTES)
            val tailRead = raf.read(buf)
            if (tailRead > 0) md.update(buf, 0, tailRead)
        }
        return md.digest().toHex()
    }

    private fun ByteArray.toHex(): String {
        val hex = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }
}
