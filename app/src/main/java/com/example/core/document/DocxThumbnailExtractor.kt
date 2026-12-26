package com.example.core.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Best-effort, bounded, zip-slip-safe embedded thumbnail extractor for OOXML `.docx` files (#47).
 * Checks `docProps/thumbnail.*` first, then falls back to the first safe raster image under `word/media/`.
 */
object DocxThumbnailExtractor {

    private const val MAX_ENTRIES = 5_000
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    private const val CACHE_DIR_NAME = "docx_covers"

    private val THUMBNAIL_CANDIDATES = listOf(
        "docProps/thumbnail.jpeg",
        "docProps/thumbnail.jpg",
        "docProps/thumbnail.png",
        "docProps/thumbnail.webp"
    )
    private val RASTER_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    /**
     * Pure JVM helper selecting the best candidate image entry path inside a `.docx` zip.
     */
    internal fun pickThumbnailEntryName(entryNames: List<String>): String? {
        val safeNames = entryNames.mapNotNull { EpubCoverExtractor.sanitizeZipEntryPath(it) }
        val lowerMap = safeNames.associateBy { it.lowercase() }
        for (candidate in THUMBNAIL_CANDIDATES) {
            lowerMap[candidate.lowercase()]?.let { return it }
        }
        return safeNames
            .filter { name ->
                val lower = name.lowercase()
                lower.startsWith("word/media/") &&
                    lower.substringAfterLast('.', "") in RASTER_EXTENSIONS
            }
            .minByOrNull { it.lowercase() }
    }

    fun loadThumbnailBitmap(context: Context, file: FileReference, targetPx: Int = 240): Bitmap? {
        if (file.isDirectory || !file.extension.equals("docx", ignoreCase = true)) return null
        val cacheDir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
        val cacheKey = hashKey("${file.uriOrPath}:${file.lastModifiedEpochMs}:${file.sizeBytes}:$targetPx")
        val cachedFile = File(cacheDir, "$cacheKey.jpg")
        if (cachedFile.exists() && cachedFile.length() > 0L) {
            return runCatching { BitmapFactory.decodeFile(cachedFile.absolutePath) }.getOrNull()
        }

        val localPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (file.providerType == ProviderType.LOCAL) file.uriOrPath else null
        val localFile = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile && it.canRead() }
            ?: return null

        val bytes = extractThumbnailBytes(localFile) ?: return null
        val bitmap = decodeDownsampledBitmap(bytes, targetPx) ?: return null
        runCatching {
            val tmpFile = File(cacheDir, ".$cacheKey.tmp")
            FileOutputStream(tmpFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (!tmpFile.renameTo(cachedFile)) {
                tmpFile.copyTo(cachedFile, overwrite = true)
                tmpFile.delete()
            }
            com.example.core.storage.AppCacheManager.pruneSubdir(
                subdir = cacheDir,
                maxBytes = 24L * 1024L * 1024L,
                maxFiles = 400
            )
        }
        return bitmap
    }

    internal fun extractThumbnailBytes(docxFile: File): ByteArray? = runCatching {
        ZipFile(docxFile).use { zip ->
            val names = mutableListOf<String>()
            val entries = zip.entries()
            while (entries.hasMoreElements() && names.size < MAX_ENTRIES) {
                val entry: ZipEntry = entries.nextElement()
                if (!entry.isDirectory) {
                    names.add(entry.name)
                }
            }
            val selectedName = pickThumbnailEntryName(names) ?: return@use null
            val entry = zip.getEntry(selectedName) ?: return@use null
            if (entry.isDirectory) return@use null
            zip.getInputStream(entry).use { input ->
                val buffer = ByteArray(8 * 1024)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) return@use null
                    out.write(buffer, 0, read)
                }
                out.toByteArray().takeIf { it.isNotEmpty() }
            }
        }
    }.getOrNull()

    private fun decodeDownsampledBitmap(bytes: ByteArray, targetPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDim / (sampleSize * 2) >= targetPx.coerceAtLeast(64)) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()

    private fun hashKey(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
}
