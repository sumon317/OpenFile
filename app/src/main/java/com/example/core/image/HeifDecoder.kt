package com.example.core.image

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import coil.ImageLoader
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.fetch.SourceResult
import coil.request.Options
import coil.size.Dimension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Coil decoder for HEIF/HEIC (and AVIF) images backed by the platform [ImageDecoder].
 *
 * Hardened for low-RAM devices (e.g. 3 GB RAM Galaxy A20, #31):
 * 1. Dedicated concurrency semaphore (1 permit on low-RAM / <=192 MB heap, 2 otherwise)
 *    independent of Coil's `BitmapFactory` parallelism limit.
 * 2. Cooperative cancellation before and after waiting for a decode slot so scrolled-off
 *    thumbnails never start heavy native HEIC decodes.
 * 3. `MEMORY_POLICY_LOW_RAM` so opaque HEIC thumbnails decode in `RGB_565` (half memory).
 * 4. Bounded, symlink-safe disk thumbnail cache (24 MB / 400 files) for thumbnail-sized
 *    requests so revisiting or re-scrolling a HEIC folder never re-decodes full frames.
 * 5. Safe `OutOfMemoryError` containment so a pathological HEIC cannot crash the app or
 *    drive LMKD to kill the launcher.
 */
class HeifDecoder(
    private val source: SourceResult,
    private val options: Options
) : Decoder {

    override suspend fun decode(): DecodeResult? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@withContext null
        currentCoroutineContext().ensureActive()
        if (!looksLikeHeif()) return@withContext null

        val isLowRam = isLowRamDevice(options.context)
        val requested = options.size
        val rawTargetW = (requested.width as? Dimension.Pixels)?.px ?: MAX_PREVIEW_EDGE
        val rawTargetH = (requested.height as? Dimension.Pixels)?.px ?: MAX_PREVIEW_EDGE
        val isThumb = isThumbnailRequest(rawTargetW, rawTargetH)
        val maxEdge = if (isThumb && isLowRam) LOW_RAM_THUMB_EDGE else if (isThumb) THUMB_EDGE_CAP else MAX_PREVIEW_EDGE
        val targetW = rawTargetW.coerceIn(1, maxEdge)
        val targetH = rawTargetH.coerceIn(1, maxEdge)

        val file = source.source.fileOrNull()?.toFile()
        val readableFile = file?.takeIf { it.exists() && it.canRead() && !isSymbolicLink(it) }
        val cacheDir = File(options.context.cacheDir, THUMB_DISK_CACHE_DIR)
        val thumbKey = if (isThumb && readableFile != null) {
            val canon = runCatching { readableFile.canonicalPath }.getOrDefault(readableFile.absolutePath)
            diskCacheKey(canon, readableFile.length(), readableFile.lastModified(), maxEdge)
        } else {
            null
        }

        // Fast path: serve previously cached thumbnail without touching ImageDecoder.
        if (thumbKey != null) {
            readCachedThumbnail(cacheDir, thumbKey, isLowRam)?.let { cachedBmp ->
                return@withContext DecodeResult(
                    drawable = BitmapDrawable(options.context.resources, cachedBmp),
                    isSampled = true
                )
            }
        }

        currentCoroutineContext().ensureActive()
        val semaphore = semaphoreFor(options.context)
        semaphore.withPermit {
            currentCoroutineContext().ensureActive()
            // Re-check disk cache in case another request populated it while we waited.
            if (thumbKey != null) {
                readCachedThumbnail(cacheDir, thumbKey, isLowRam)?.let { cachedBmp ->
                    return@withPermit DecodeResult(
                        drawable = BitmapDrawable(options.context.resources, cachedBmp),
                        isSampled = true
                    )
                }
            }

            val decoderSource = if (readableFile != null) {
                ImageDecoder.createSource(readableFile)
            } else {
                val bytes = readBoundedBytes(source.source.source(), MAX_HEIF_BYTES) ?: return@withPermit null
                ImageDecoder.createSource(ByteBuffer.wrap(bytes))
            }

            val bitmap = try {
                ImageDecoder.decodeBitmap(decoderSource) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    if (isThumb || isLowRam) {
                        decoder.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_LOW_RAM)
                    }
                    val (dstW, dstH) = computeTargetSize(info.size.width, info.size.height, targetW, targetH)
                    if (dstW < info.size.width || dstH < info.size.height) {
                        decoder.setTargetSize(dstW, dstH)
                    }
                }
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Throwable) {
                null
            } ?: return@withPermit null

            if (thumbKey != null) {
                writeCachedThumbnail(cacheDir, thumbKey, bitmap)
            }

            DecodeResult(
                drawable = BitmapDrawable(options.context.resources, bitmap),
                isSampled = true
            )
        }
    }

    private fun readBoundedBytes(buffered: okio.BufferedSource, maxBytes: Int): ByteArray? = runCatching {
        buffered.use { src ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = src.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return@runCatching null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }.getOrNull()

    private fun looksLikeHeif(): Boolean = runCatching {
        val peeked = source.source.source().peek()
        if (!peeked.request(12L)) return@runCatching false
        peeked.skip(4L)
        val header = peeked.readByteArray(8L)
        if (String(header, 0, 4, Charsets.US_ASCII) != "ftyp") return@runCatching false
        String(header, 4, 4, Charsets.US_ASCII).trim() in HEIF_BRANDS
    }.getOrDefault(false)

    /** Registers [HeifDecoder] with Coil's ImageLoader. */
    class Factory : Decoder.Factory {
        override fun create(result: SourceResult, options: Options, imageLoader: ImageLoader): Decoder =
            HeifDecoder(result, options)
    }

    companion object {
        /** Disk cache folder inside `cacheDir` (automatically covered by AppCacheManager). */
        const val THUMB_DISK_CACHE_DIR = "heif_thumb_disk_cache"
        private const val THUMB_CACHE_MAX_BYTES = 24L * 1024L * 1024L
        private const val THUMB_CACHE_MAX_FILES = 400
        private const val THUMB_REQUEST_LIMIT = 512
        private const val THUMB_EDGE_CAP = 384
        private const val LOW_RAM_THUMB_EDGE = 256
        private const val MAX_PREVIEW_EDGE = 2048
        private const val MAX_HEIF_BYTES = 32 * 1024 * 1024

        /** HEIF/HEIC major brands plus AVIF (decodable through ImageDecoder on newer APIs). */
        private val HEIF_BRANDS = setOf(
            "heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs",
            "mif1", "msf1", "avif", "avis"
        )

        private val lowRamSemaphore = Semaphore(1)
        private val standardSemaphore = Semaphore(2)

        /** Recommended decode parallelism given device memory posture (#31). */
        fun recommendedParallelism(isLowRamDevice: Boolean, memoryClassMb: Int): Int =
            if (isLowRamDevice || memoryClassMb in 1..192) 1 else 2

        /** Returns true when a request is small enough to qualify for thumbnail disk caching & caps. */
        fun isThumbnailRequest(targetWidth: Int, targetHeight: Int): Boolean =
            max(targetWidth, targetHeight) in 1..THUMB_REQUEST_LIMIT

        /** Computes aspect-preserving target dimensions without upscaling. */
        fun computeTargetSize(srcW: Int, srcH: Int, targetW: Int, targetH: Int): Pair<Int, Int> {
            if (srcW <= 0 || srcH <= 0) return 1 to 1
            val scale = minOf(
                targetW.coerceAtLeast(1).toFloat() / srcW.toFloat(),
                targetH.coerceAtLeast(1).toFloat() / srcH.toFloat(),
                1f
            )
            val w = (srcW * scale).roundToInt().coerceAtLeast(1)
            val h = (srcH * scale).roundToInt().coerceAtLeast(1)
            return w to h
        }

        /** Deterministic, path-traversal-safe SHA-256 disk cache key. */
        fun diskCacheKey(canonicalPath: String, sizeBytes: Long, lastModifiedMs: Long, edgeBucket: Int): String {
            val raw = "heif_v1|$canonicalPath|$sizeBytes|$lastModifiedMs|$edgeBucket"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(32)
        }

        fun isLowRamDevice(context: Context): Boolean = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            am.isLowRamDevice || am.memoryClass <= 192
        }.getOrDefault(false)

        private fun semaphoreFor(context: Context): Semaphore {
            val am = runCatching { context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
            val permits = recommendedParallelism(
                isLowRamDevice = am?.isLowRamDevice ?: false,
                memoryClassMb = am?.memoryClass ?: 256
            )
            return if (permits <= 1) lowRamSemaphore else standardSemaphore
        }

        private fun isSymbolicLink(file: File): Boolean = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Files.isSymbolicLink(file.toPath())
            } else {
                val parentCanon = file.parentFile?.canonicalFile ?: return@runCatching false
                File(parentCanon, file.name).canonicalFile != File(parentCanon, file.name)
            }
        }.getOrDefault(false)

        private fun safeCacheFile(cacheDir: File, key: String): File? {
            if (!key.matches(Regex("^[a-f0-9]{16,64}$"))) return null
            if (!cacheDir.exists()) return null
            val rootCanon = runCatching { cacheDir.canonicalPath }.getOrNull() ?: return null
            val candidate = File(cacheDir, "$key.jpg")
            if (isSymbolicLink(candidate)) return null
            val candCanon = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
            val prefix = rootCanon.trimEnd(File.separatorChar) + File.separator
            return if (candCanon.startsWith(prefix)) candidate else null
        }

        private fun readCachedThumbnail(cacheDir: File, key: String, isLowRam: Boolean): Bitmap? = runCatching {
            val f = safeCacheFile(cacheDir, key) ?: return@runCatching null
            if (!f.exists() || !f.isFile || f.length() <= 0L) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = if (isLowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(f.absolutePath, opts)?.also {
                runCatching { f.setLastModified(System.currentTimeMillis()) }
            }
        }.getOrNull()

        private fun writeCachedThumbnail(cacheDir: File, key: String, bitmap: Bitmap) {
            if (!key.matches(Regex("^[a-f0-9]{16,64}$"))) return
            runCatching {
                if (!cacheDir.exists()) cacheDir.mkdirs()
                if (isSymbolicLink(cacheDir)) return@runCatching
                val rootCanon = cacheDir.canonicalPath
                val prefix = rootCanon.trimEnd(File.separatorChar) + File.separator
                val target = File(cacheDir, "$key.jpg")
                if (!target.canonicalPath.startsWith(prefix) || isSymbolicLink(target)) return@runCatching

                val tmp = File(cacheDir, ".tmp_${UUID.randomUUID().toString().take(8)}")
                try {
                    FileOutputStream(tmp).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                        fos.flush()
                    }
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                } catch (_: Throwable) {
                    runCatching { tmp.delete() }
                }
                pruneDiskCache(cacheDir, prefix)
            }
        }

        @Synchronized
        private fun pruneDiskCache(cacheDir: File, prefix: String) {
            val files = cacheDir.listFiles()
                ?.filter { it.isFile && !isSymbolicLink(it) && runCatching { it.canonicalPath.startsWith(prefix) }.getOrDefault(false) }
                ?: return
            var totalBytes = files.sumOf { it.length() }
            var remaining = files.size
            if (totalBytes <= THUMB_CACHE_MAX_BYTES && remaining <= THUMB_CACHE_MAX_FILES) return
            for (f in files.sortedBy { it.lastModified() }) {
                if (totalBytes <= THUMB_CACHE_MAX_BYTES && remaining <= THUMB_CACHE_MAX_FILES) break
                val len = f.length()
                if (runCatching { f.delete() }.getOrDefault(false)) {
                    totalBytes -= len
                    remaining -= 1
                }
            }
        }
    }
}
