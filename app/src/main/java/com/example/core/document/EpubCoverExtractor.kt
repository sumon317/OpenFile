package com.example.core.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Lightweight, read-only, streaming EPUB cover artwork extractor (#40 Phase 1).
 *
 * Security & memory guards:
 * - Never extracts the whole EPUB to disk.
 * - Rejects zip-slip / absolute / parent-traversal paths inside container.xml and OPF manifests.
 * - Bounds XML metadata reads ([MAX_XML_BYTES]), cover image size ([MAX_COVER_BYTES]), and ZIP entry count ([MAX_ENTRIES]).
 * - Persists compact JPEG cover thumbnails under `cacheDir/epub_covers/`.
 */
object EpubCoverExtractor {

    private const val TAG = "EpubCoverExtractor"
    private const val MAX_ENTRIES = 5_000
    private const val MAX_XML_BYTES = 2 * 1024 * 1024 // 2 MB
    private const val MAX_COVER_BYTES = 8 * 1024 * 1024 // 8 MB
    private const val CACHE_DIR_NAME = "epub_covers"

    /** Pure JVM: parses `full-path` from `META-INF/container.xml`. */
    fun parseContainerOpfPath(containerXml: String): String? {
        val rootfileRegex = Regex("""<[^>]*\brootfile\b[^>]*>""", RegexOption.IGNORE_CASE)
        val attrRegex = Regex("""\bfull-path\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        for (tag in rootfileRegex.findAll(containerXml)) {
            val rawPath = attrRegex.find(tag.value)?.groupValues?.getOrNull(1)?.trim()
            val normalized = sanitizeZipEntryPath(rawPath)
            if (normalized != null) return normalized
        }
        return null
    }

    /** Pure JVM: parses the OPF package document and returns the safe ZIP-relative cover image path. */
    fun parseCoverImagePath(opfXml: String, opfZipPath: String): String? {
        val opfDir = opfZipPath.substringBeforeLast('/', "")
        val itemRegex = Regex("""<[^>]*\bitem\b[^>]*>""", RegexOption.IGNORE_CASE)
        val metaRegex = Regex("""<[^>]*\bmeta\b[^>]*>""", RegexOption.IGNORE_CASE)

        val manifestById = LinkedHashMap<String, ManifestItem>()
        var epub3CoverHref: String? = null
        var fallbackIdCoverHref: String? = null

        for (match in itemRegex.findAll(opfXml)) {
            val tag = match.value
            val id = extractXmlAttr(tag, "id") ?: ""
            val href = extractXmlAttr(tag, "href") ?: continue
            val mediaType = extractXmlAttr(tag, "media-type").orEmpty().lowercase()
            val properties = extractXmlAttr(tag, "properties").orEmpty().lowercase()
            val isImage = mediaType.startsWith("image/") ||
                href.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase() in
                setOf("jpg", "jpeg", "png", "webp", "gif")
            if (id.isNotEmpty()) {
                manifestById[id] = ManifestItem(id = id, href = href, mediaType = mediaType, isImage = isImage)
            }
            if (isImage && properties.split(Regex("\\s+")).contains("cover-image")) {
                epub3CoverHref = href
                break
            }
            if (isImage && fallbackIdCoverHref == null &&
                (id.equals("cover-image", ignoreCase = true) || id.equals("cover", ignoreCase = true))
            ) {
                fallbackIdCoverHref = href
            }
        }

        if (epub3CoverHref != null) {
            return resolveRelativeZipPath(opfDir, epub3CoverHref)
        }

        // EPUB 2: <meta name="cover" content="cover-id" />
        var coverMetaId: String? = null
        for (match in metaRegex.findAll(opfXml)) {
            val tag = match.value
            val name = extractXmlAttr(tag, "name")
            if (name.equals("cover", ignoreCase = true)) {
                coverMetaId = extractXmlAttr(tag, "content")?.trim()?.takeIf { it.isNotEmpty() }
                if (coverMetaId != null) break
            }
        }
        if (coverMetaId != null) {
            val byId = manifestById[coverMetaId]
            if (byId != null && byId.isImage) {
                return resolveRelativeZipPath(opfDir, byId.href)
            }
            // Some non-compliant EPUBs store the filename directly in content=""
            if (coverMetaId.contains('.')) {
                return resolveRelativeZipPath(opfDir, coverMetaId)
            }
        }

        if (fallbackIdCoverHref != null) {
            return resolveRelativeZipPath(opfDir, fallbackIdCoverHref)
        }
        return null
    }

    /** Pure JVM: normalizes a relative path against [baseDir] and blocks zip-slip escapes. */
    fun resolveRelativeZipPath(baseDir: String, rawHref: String): String? {
        val stripped = rawHref.substringBefore('#').substringBefore('?').trim()
        if (stripped.isEmpty()) return null
        val decoded = runCatching { URLDecoder.decode(stripped, "UTF-8") }.getOrDefault(stripped)
        if (decoded.startsWith("/") || decoded.contains('\\')) return null
        val combined = if (baseDir.isBlank()) decoded else "$baseDir/$decoded"
        return sanitizeZipEntryPath(combined)
    }

    /** Pure JVM: rejects absolute paths, backslashes, null bytes, and `..` directory traversal. */
    fun sanitizeZipEntryPath(rawPath: String?): String? {
        if (rawPath.isNullOrBlank()) return null
        if (rawPath.indexOf('\u0000') >= 0) return null
        if (rawPath.startsWith("/") || rawPath.startsWith("\\")) return null
        val parts = rawPath.replace('\\', '/').split('/')
        val out = ArrayList<String>(parts.size)
        for (part in parts) {
            when {
                part.isEmpty() || part == "." -> continue
                part == ".." -> return null
                else -> out.add(part)
            }
        }
        return out.takeIf { it.isNotEmpty() }?.joinToString("/")
    }

    /** Pure JVM helper (also useful for tests): extracts raw cover image bytes from a local `.epub` file. */
    fun extractCoverBytesFromFile(epubFile: File): ByteArray? {
        if (!epubFile.exists() || !epubFile.isFile || epubFile.length() <= 0L) return null
        return runCatching {
            ZipFile(epubFile).use { zip ->
                val containerEntry = zip.getEntry("META-INF/container.xml") ?: return@use null
                val containerXml = zip.getInputStream(containerEntry).use {
                    readBoundedBytes(it, MAX_XML_BYTES)?.toString(Charsets.UTF_8)
                } ?: return@use null
                val opfPath = parseContainerOpfPath(containerXml) ?: return@use null
                val opfEntry = zip.getEntry(opfPath) ?: return@use null
                val opfXml = zip.getInputStream(opfEntry).use {
                    readBoundedBytes(it, MAX_XML_BYTES)?.toString(Charsets.UTF_8)
                } ?: return@use null
                val coverPath = parseCoverImagePath(opfXml, opfPath) ?: return@use null
                val coverEntry = zip.getEntry(coverPath) ?: return@use null
                zip.getInputStream(coverEntry).use { readBoundedBytes(it, MAX_COVER_BYTES) }
            }
        }.getOrNull()
    }

    /** Streaming fallback for content:// URIs without writing the EPUB to disk. */
    private fun extractCoverBytesFromStream(context: Context, uri: Uri): ByteArray? {
        // Pass 1: find container.xml (and grab opf path if found)
        val containerXml = context.contentResolver.openInputStream(uri)?.use { stream ->
            findEntryBytes(stream, targetPath = "META-INF/container.xml", maxBytes = MAX_XML_BYTES)
                ?.toString(Charsets.UTF_8)
        } ?: return null
        val opfPath = parseContainerOpfPath(containerXml) ?: return null

        // Pass 2: read OPF XML
        val opfXml = context.contentResolver.openInputStream(uri)?.use { stream ->
            findEntryBytes(stream, targetPath = opfPath, maxBytes = MAX_XML_BYTES)
                ?.toString(Charsets.UTF_8)
        } ?: return null
        val coverPath = parseCoverImagePath(opfXml, opfPath) ?: return null

        // Pass 3: read only the cover entry bytes
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            findEntryBytes(stream, targetPath = coverPath, maxBytes = MAX_COVER_BYTES)
        }
    }

    /** Loads a downsampled cover [Bitmap] with lightweight JPEG disk caching under `cacheDir/epub_covers/`. */
    fun loadCoverBitmap(context: Context, file: FileReference, targetPx: Int = 240): Bitmap? {
        val safeTarget = targetPx.coerceIn(64, 512)
        val cacheFile = diskCacheFile(context, file, safeTarget)
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            val cached = runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }.getOrNull()
            if (cached != null) return cached
        }

        val rawBytes = runCatching {
            val localPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                ?: if (file.providerType == ProviderType.LOCAL && !file.uriOrPath.startsWith("content://")) file.uriOrPath else null
            when {
                !localPath.isNullOrBlank() -> extractCoverBytesFromFile(File(localPath))
                file.uriOrPath.startsWith("content://") -> extractCoverBytesFromStream(context, Uri.parse(file.uriOrPath))
                else -> null
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed extracting EPUB cover for ${file.displayName}: ${err.message}")
        }.getOrNull() ?: return null

        val decoded = decodeSampledBitmap(rawBytes, safeTarget) ?: return null
        runCatching {
            val parent = cacheFile.parentFile ?: return@runCatching
            parent.mkdirs()
            val tmpFile = File(parent, ".${cacheFile.name}.tmp")
            tmpFile.outputStream().use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (!tmpFile.renameTo(cacheFile)) {
                tmpFile.copyTo(cacheFile, overwrite = true)
                tmpFile.delete()
            }
            com.example.core.storage.AppCacheManager.pruneSubdir(
                subdir = parent,
                maxBytes = 24L * 1024L * 1024L,
                maxFiles = 400
            )
        }
        return decoded
    }

    private fun diskCacheFile(context: Context, file: FileReference, targetPx: Int): File {
        val rawKey = "${file.uriOrPath}|${file.lastModifiedEpochMs}|${file.sizeBytes}|$targetPx"
        val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, CACHE_DIR_NAME), "cover_$hex.jpg")
    }

    private fun decodeSampledBitmap(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > targetPx * 2 || bounds.outHeight / sample > targetPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun findEntryBytes(input: InputStream, targetPath: String, maxBytes: Int): ByteArray? {
        ZipInputStream(input).use { zis ->
            var count = 0
            while (count < MAX_ENTRIES) {
                val entry = zis.nextEntry ?: break
                count++
                if (!entry.isDirectory && sanitizeZipEntryPath(entry.name) == targetPath) {
                    return readBoundedBytes(zis, maxBytes)
                }
                zis.closeEntry()
            }
        }
        return null
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun extractXmlAttr(tag: String, attrName: String): String? {
        val regex = Regex("""\b$attrName\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
        val match = regex.find(tag) ?: return null
        return match.groupValues[1].ifEmpty { match.groupValues[2] }.trim()
    }

    private data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val isImage: Boolean
    )
}
