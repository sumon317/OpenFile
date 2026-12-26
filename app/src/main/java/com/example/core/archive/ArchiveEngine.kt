package com.example.core.archive

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.storage.AppCacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * Supported archive creation formats.
 * Note: 7Z is supported for browsing and extraction via [SevenZFile], while creation
 * is intentionally limited to streaming formats (ZIP, TAR, TAR.GZ, TAR.XZ) to avoid
 * mobile OOMs from LZMA2 seekable dictionary buffers.
 */
enum class ArchiveCreationFormat(val extension: String, val label: String) {
    ZIP("zip", "ZIP Archive (.zip)"),
    TAR("tar", "TAR Archive (.tar)"),
    TAR_GZ("tar.gz", "GZip Compressed TAR (.tar.gz)"),
    TAR_XZ("tar.xz", "XZ Compressed TAR (.tar.xz)")
}

data class ArchiveEntryItem(
    val entryPath: String,
    val displayName: String,
    val isDirectory: Boolean,
    val uncompressedSize: Long,
    val compressedSize: Long,
    val lastModifiedEpochMs: Long,
    val isSuspiciousPath: Boolean
)

/**
 * Security-hardened Archive Engine supporting ZIP, TAR, TAR.GZ, GZ, XZ, and 7Z.
 * Enforces strict canonical Zip-Slip validation and zip-bomb size/ratio protections.
 */
object ArchiveEngine {

    private const val BUFFER_SIZE = 64 * 1024
    private const val PROGRESS_REPORT_BYTES = 1024 * 1024L
    const val DEFAULT_MAX_EXTRACT_BYTES = 16L * 1024 * 1024 * 1024 // 16 GB safety ceiling per extraction
    const val MAX_EXTRACT_ENTRIES = 50_000 // Safety ceiling against entry-count DoS bombs
    const val MAX_LIST_ENTRIES = 100_000
    const val DEFAULT_MAX_SINGLE_ENTRY_CACHE_BYTES = 256L * 1024 * 1024 // 256 MB safety ceiling for preview cache
    private const val MAX_THUMBNAIL_RAW_BYTES = 25L * 1024 * 1024 // 25 MB hard decompression cap for thumbnails

    /**
     * Validates that extracting [entryName] inside [destinationRoot] will never escape
     * [destinationRoot] via `../`, symlinks, or leading slashes (Zip-Slip protection).
     * Throws [SecurityException] if path traversal is detected.
     */
    fun validateSafeTargetFile(destinationRoot: File, entryName: String): File {
        val normalized = entryName.replace('\\', '/')
        val cleanedEntry = normalized.trimStart('/')
        if (entryName.startsWith('/') ||
            entryName.startsWith('\\') ||
            cleanedEntry.isEmpty() ||
            cleanedEntry == "." ||
            cleanedEntry == ".." ||
            cleanedEntry.contains("../") ||
            cleanedEntry.contains("/..") ||
            cleanedEntry.endsWith("/..") ||
            (cleanedEntry.length >= 2 && cleanedEntry[1] == ':')
        ) {
            throw SecurityException("Blocked Zip-Slip path traversal attempt in archive entry: '$entryName'")
        }
        val canonicalRoot = destinationRoot.canonicalFile
        val targetFile = File(canonicalRoot, cleanedEntry).canonicalFile
        val rootPrefix = canonicalRoot.path.trimEnd(File.separatorChar) + File.separator
        if (!targetFile.path.startsWith(rootPrefix)) {
            throw SecurityException("Blocked Zip-Slip escape outside destination directory: '$entryName'")
        }
        return targetFile
    }

    fun isSuspiciousEntryName(entryName: String): Boolean {
        val normalized = entryName.replace('\\', '/')
        return normalized.isEmpty() ||
            normalized.startsWith("/") ||
            normalized.contains("../") ||
            normalized.contains("/..") ||
            normalized.endsWith("/..") ||
            normalized == ".." ||
            normalized == "." ||
            (normalized.length >= 2 && normalized[1] == ':')
    }

    /**
     * Checks whether a `.zip` archive contains any password-encrypted entries.
     */
    fun isZipPasswordProtected(archiveFile: File): Boolean {
        if (!archiveFile.exists() || !archiveFile.isFile) return false
        val lower = archiveFile.name.lowercase()
        if (!lower.endsWith(".zip") && !lower.endsWith(".jar") && !lower.endsWith(".apk")) return false
        return runCatching {
            ZipFile(archiveFile).use { zf -> zf.isEncrypted }
        }.getOrDefault(false)
    }

    /**
     * Lists all entries inside a `.zip`, `.tar`, `.tar.gz`, `.tgz`, `.tar.xz`, `.txz`, `.gz`, `.xz`, or `.7z` file.
     * Supports password-protected ZIP archives when [password] is supplied (header listing works even for encrypted entries).
     */
    suspend fun listArchiveEntries(
        archiveFile: File,
        password: String? = null
    ): Result<List<ArchiveEntryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            require(archiveFile.exists() && archiveFile.canRead()) {
                "Archive file is not readable: ${archiveFile.name}"
            }
            val lowerName = archiveFile.name.lowercase()
            if ((lowerName.endsWith(".zip") || lowerName.endsWith(".jar") || lowerName.endsWith(".apk")) &&
                (!password.isNullOrEmpty() || isZipPasswordProtected(archiveFile))
            ) {
                return@runCatching listZip4jEntries(archiveFile, password)
            }
            if (lowerName.endsWith(".7z")) {
                return@runCatching listSevenZEntries(archiveFile)
            }
            if (lowerName.endsWith(".gz") && !lowerName.endsWith(".tar.gz") && !lowerName.endsWith(".tgz")) {
                val targetName = archiveFile.name.removeSuffix(".gz").removeSuffix(".GZ")
                return@runCatching listOf(
                    ArchiveEntryItem(
                        entryPath = targetName,
                        displayName = targetName,
                        isDirectory = false,
                        uncompressedSize = archiveFile.length(),
                        compressedSize = archiveFile.length(),
                        lastModifiedEpochMs = archiveFile.lastModified(),
                        isSuspiciousPath = isSuspiciousEntryName(targetName)
                    )
                )
            }
            if (lowerName.endsWith(".xz") && !lowerName.endsWith(".tar.xz") && !lowerName.endsWith(".txz")) {
                val targetName = archiveFile.name.removeSuffix(".xz").removeSuffix(".XZ")
                return@runCatching listOf(
                    ArchiveEntryItem(
                        entryPath = targetName,
                        displayName = targetName,
                        isDirectory = false,
                        uncompressedSize = archiveFile.length(),
                        compressedSize = archiveFile.length(),
                        lastModifiedEpochMs = archiveFile.lastModified(),
                        isSuspiciousPath = isSuspiciousEntryName(targetName)
                    )
                )
            }

            val items = mutableListOf<ArchiveEntryItem>()
            openArchiveInputStream(archiveFile).use { ais ->
                var entry: ArchiveEntry? = ais.nextEntry
                while (entry != null) {
                    coroutineContext.ensureActive()
                    if (items.size >= MAX_EXTRACT_ENTRIES) {
                        throw SecurityException("Archive listing aborted: Exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
                    }
                    val rawName = entry.name
                    val cleanName = rawName.trimEnd('/').substringAfterLast('/')
                    items.add(
                        ArchiveEntryItem(
                            entryPath = rawName,
                            displayName = cleanName.ifEmpty { rawName },
                            isDirectory = entry.isDirectory,
                            uncompressedSize = entry.size.coerceAtLeast(0L),
                            compressedSize = if (entry is ZipArchiveEntry) entry.compressedSize.coerceAtLeast(0L) else 0L,
                            lastModifiedEpochMs = entry.lastModifiedDate?.time ?: archiveFile.lastModified(),
                            isSuspiciousPath = isSuspiciousEntryName(rawName)
                        )
                    )
                    entry = ais.nextEntry
                }
            }
            items
        }
    }

    private fun listZip4jEntries(archiveFile: File, password: String?): List<ArchiveEntryItem> {
        val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
        return zf.use { zip ->
            val headers = zip.fileHeaders
            if (headers.size > MAX_EXTRACT_ENTRIES) {
                throw SecurityException("Archive listing aborted: Exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
            }
            headers.map { header ->
                val rawName = header.fileName ?: "entry"
                val cleanName = rawName.trimEnd('/').substringAfterLast('/')
                ArchiveEntryItem(
                    entryPath = rawName,
                    displayName = cleanName.ifEmpty { rawName },
                    isDirectory = header.isDirectory,
                    uncompressedSize = header.uncompressedSize.coerceAtLeast(0L),
                    compressedSize = header.compressedSize.coerceAtLeast(0L),
                    lastModifiedEpochMs = header.lastModifiedTimeEpoch.takeIf { it > 0L } ?: archiveFile.lastModified(),
                    isSuspiciousPath = isSuspiciousEntryName(rawName)
                )
            }
        }
    }

    private fun listSevenZEntries(archiveFile: File): List<ArchiveEntryItem> {
        val entries = mutableListOf<ArchiveEntryItem>()
        SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
            var entry = sevenZ.nextEntry
            while (entry != null) {
                if (entries.size >= MAX_EXTRACT_ENTRIES) {
                    throw SecurityException("7Z listing aborted: Exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
                }
                val rawName = entry.name ?: "entry"
                val cleanName = rawName.trimEnd('/').substringAfterLast('/')
                entries.add(
                    ArchiveEntryItem(
                        entryPath = rawName,
                        displayName = cleanName.ifEmpty { rawName },
                        isDirectory = entry.isDirectory,
                        uncompressedSize = entry.size.coerceAtLeast(0L),
                        compressedSize = 0L,
                        lastModifiedEpochMs = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else archiveFile.lastModified(),
                        isSuspiciousPath = isSuspiciousEntryName(rawName)
                    )
                )
                entry = sevenZ.nextEntry
            }
        }
        return entries
    }

    /**
     * Cheaply estimates the uncompressed size of [archiveFile] from archive metadata when
     * the format allows it (ZIP central directory, 7Z headers); 0 when unknown.
     */
    fun estimateUncompressedBytes(archiveFile: File): Long = runCatching {
        val lower = archiveFile.name.lowercase()
        when {
            lower.endsWith(".zip") || lower.endsWith(".jar") || lower.endsWith(".apk") || lower.endsWith(".cbz") ->
                java.util.zip.ZipFile(archiveFile).use { zip ->
                    zip.entries().asSequence().sumOf { it.size.coerceAtLeast(0L) }
                }
            lower.endsWith(".7z") -> SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                var total = 0L
                var entry = sevenZ.nextEntry
                while (entry != null) {
                    total += entry.size.coerceAtLeast(0L)
                    entry = sevenZ.nextEntry
                }
                total
            }
            else -> 0L
        }
    }.getOrDefault(0L)

    /**
     * Extracts all (or [selectedEntryPaths] if non-null) from [archiveFile] into [destinationDir].
     * Enforces Zip-Slip canonical path validation and [maxAllowedBytes] zip-bomb protection.
     */
    suspend fun extractArchive(
        archiveFile: File,
        destinationDir: File,
        selectedEntryPaths: Set<String>? = null,
        maxAllowedBytes: Long = DEFAULT_MAX_EXTRACT_BYTES,
        password: String? = null,
        onProgress: suspend (extractedFiles: Int, totalExtractedBytes: Long, currentEntry: String) -> Unit = { _, _, _ -> }
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!destinationDir.exists() && !destinationDir.mkdirs()) {
                throw IllegalStateException("Cannot create extraction directory: ${destinationDir.absolutePath}")
            }
            val usableSpace = runCatching { destinationDir.usableSpace }.getOrDefault(0L)
            val effectiveMaxAllowedBytes = if (usableSpace > 0L) {
                // Reserve headroom (at most 32 MB) and still bound when space is tight.
                val reserve = minOf(32L * 1024 * 1024, usableSpace / 2)
                minOf(maxAllowedBytes, (usableSpace - reserve).coerceAtLeast(1L))
            } else {
                maxAllowedBytes
            }
            val lowerName = archiveFile.name.lowercase()
            if ((lowerName.endsWith(".zip") || lowerName.endsWith(".jar") || lowerName.endsWith(".apk")) &&
                (!password.isNullOrEmpty() || isZipPasswordProtected(archiveFile))
            ) {
                return@runCatching extractZip4j(
                    archiveFile = archiveFile,
                    destinationDir = destinationDir,
                    selectedEntryPaths = selectedEntryPaths,
                    maxAllowedBytes = effectiveMaxAllowedBytes,
                    password = password,
                    onProgress = onProgress
                )
            }
            if (lowerName.endsWith(".7z")) {
                return@runCatching extractSevenZ(
                    archiveFile = archiveFile,
                    destinationDir = destinationDir,
                    selectedEntryPaths = selectedEntryPaths,
                    maxAllowedBytes = effectiveMaxAllowedBytes,
                    onProgress = onProgress
                )
            }
            if (lowerName.endsWith(".gz") && !lowerName.endsWith(".tar.gz") && !lowerName.endsWith(".tgz")) {
                val targetName = archiveFile.name.removeSuffix(".gz").removeSuffix(".GZ")
                val safeTarget = validateSafeTargetFile(destinationDir, targetName)
                safeTarget.parentFile?.mkdirs()
                try {
                    FileInputStream(archiveFile).buffered().use { bis ->
                        GzipCompressorInputStream(bis).use { gis ->
                            BufferedOutputStream(FileOutputStream(safeTarget)).use { out ->
                                copyLimited(gis, out, effectiveMaxAllowedBytes)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { safeTarget.delete() }
                    throw t
                }
                onProgress(1, safeTarget.length(), targetName)
                return@runCatching 1
            }
            if (lowerName.endsWith(".xz") && !lowerName.endsWith(".tar.xz") && !lowerName.endsWith(".txz")) {
                val targetName = archiveFile.name.removeSuffix(".xz").removeSuffix(".XZ")
                val safeTarget = validateSafeTargetFile(destinationDir, targetName)
                safeTarget.parentFile?.mkdirs()
                try {
                    FileInputStream(archiveFile).buffered().use { bis ->
                        XZCompressorInputStream(bis).use { xis ->
                            BufferedOutputStream(FileOutputStream(safeTarget)).use { out ->
                                copyLimited(xis, out, effectiveMaxAllowedBytes)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { safeTarget.delete() }
                    throw t
                }
                onProgress(1, safeTarget.length(), targetName)
                return@runCatching 1
            }

            var extractedCount = 0
            var seenEntries = 0
            var totalBytesWritten = 0L
            val buffer = ByteArray(BUFFER_SIZE)
            val effectiveMaxBytes = if (usableSpace > 0L) {
                val reserve = minOf(32L * 1024 * 1024, usableSpace / 2)
                minOf(maxAllowedBytes, (usableSpace - reserve).coerceAtLeast(1L))
            } else {
                maxAllowedBytes
            }

            openArchiveInputStream(archiveFile).use { ais ->
                var entry: ArchiveEntry? = ais.nextEntry
                while (entry != null) {
                    coroutineContext.ensureActive()
                    seenEntries++
                    if (seenEntries > MAX_EXTRACT_ENTRIES) {
                        throw SecurityException("Extraction aborted: Archive exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
                    }
                    val currentEntry = entry
                    if (currentEntry is TarArchiveEntry && (currentEntry.isSymbolicLink || currentEntry.isLink)) {
                        entry = ais.nextEntry
                        continue
                    }
                    if (selectedEntryPaths == null || currentEntry.name in selectedEntryPaths) {
                        val safeTarget = validateSafeTargetFile(destinationDir, currentEntry.name)
                        if (currentEntry.isDirectory) {
                            safeTarget.mkdirs()
                        } else {
                            safeTarget.parentFile?.mkdirs()
                            try {
                                var lastReportedBytes = 0L
                                BufferedOutputStream(FileOutputStream(safeTarget)).use { out ->
                                    var read = ais.read(buffer)
                                    while (read > 0) {
                                        coroutineContext.ensureActive()
                                        totalBytesWritten += read
                                        if (totalBytesWritten > effectiveMaxBytes) {
                                            throw SecurityException("Extraction aborted: Archive exceeded maximum safe uncompressed size (${effectiveMaxBytes / (1024 * 1024)} MB).")
                                        }
                                        out.write(buffer, 0, read)
                                        if (totalBytesWritten - lastReportedBytes >= PROGRESS_REPORT_BYTES) {
                                            lastReportedBytes = totalBytesWritten
                                            onProgress(extractedCount, totalBytesWritten, currentEntry.name)
                                        }
                                        read = ais.read(buffer)
                                    }
                                }
                            } catch (t: Throwable) {
                                runCatching { safeTarget.delete() }
                                throw t
                            }
                            extractedCount++
                            onProgress(extractedCount, totalBytesWritten, currentEntry.name)
                        }
                    }
                    entry = ais.nextEntry
                }
            }
            extractedCount
        }
    }

    /**
     * Extracts a single entry from [archiveFile] into [cacheDir] for on-the-fly native viewing without unzipping.
     */
    suspend fun extractSingleEntryToCache(
        archiveFile: File,
        entryPath: String,
        cacheDir: File,
        maxAllowedBytes: Long = DEFAULT_MAX_SINGLE_ENTRY_CACHE_BYTES,
        password: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (isSuspiciousEntryName(entryPath)) {
                throw SecurityException("Blocked unsafe archive entry path: '$entryPath'")
            }
            val rawBase = entryPath.replace('\\', '/').trimEnd('/').substringAfterLast('/')
            val sanitizedName = rawBase
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .take(100)
                .ifBlank { "entry" }
            // Keep the ephemeral preview cache bounded before creating/writing a new entry.
            AppCacheManager.prune(cacheDir)
            val previewDir = File(cacheDir, "zip_entry_preview").apply { mkdirs() }
            val ext = if (sanitizedName.contains('.')) ".${sanitizedName.substringAfterLast('.')}" else ""
            val baseName = sanitizedName.substringBeforeLast('.').ifBlank { "entry" }
            val targetFile = File(previewDir, "${baseName}_${UUID.randomUUID().toString().take(8)}$ext")
            val rootPrefix = previewDir.canonicalFile.path.trimEnd(File.separatorChar) + File.separator
            if (!targetFile.canonicalFile.path.startsWith(rootPrefix)) {
                throw SecurityException("Blocked path escape during cache extraction")
            }

            val lowerName = archiveFile.name.lowercase()
            try {
                if ((lowerName.endsWith(".zip") || lowerName.endsWith(".jar") || lowerName.endsWith(".apk")) &&
                    (!password.isNullOrEmpty() || isZipPasswordProtected(archiveFile))
                ) {
                    val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                    zf.use { zip ->
                        val header = zip.getFileHeader(entryPath)
                            ?: throw NoSuchElementException("Entry '$entryPath' not found in ZIP archive")
                        if (header.isEncrypted && password.isNullOrEmpty()) {
                            throw SecurityException("Password required to open encrypted ZIP entry")
                        }
                        try {
                            zip.getInputStream(header).use { input ->
                                targetFile.outputStream().use { out ->
                                    copyLimited(input, out, maxAllowedBytes)
                                }
                            }
                        } catch (ze: ZipException) {
                            if (ze.type == ZipException.Type.WRONG_PASSWORD) {
                                throw SecurityException("Incorrect archive password")
                            }
                            throw ze
                        }
                    }
                    return@runCatching targetFile
                }
                if (lowerName.endsWith(".7z")) {
                    SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                        var seenEntries = 0
                        var entry = sevenZ.nextEntry
                        while (entry != null) {
                            coroutineContext.ensureActive()
                            seenEntries++
                            if (seenEntries > MAX_EXTRACT_ENTRIES) {
                                throw SecurityException("7Z preview aborted: Exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
                            }
                            if (entry.name == entryPath && !entry.isDirectory) {
                                targetFile.outputStream().use { out ->
                                    val buf = ByteArray(BUFFER_SIZE)
                                    var total = 0L
                                    var read = sevenZ.read(buf)
                                    while (read > 0) {
                                        coroutineContext.ensureActive()
                                        total += read
                                        if (total > maxAllowedBytes) {
                                            throw SecurityException("Preview extraction aborted: entry exceeded safe size limit.")
                                        }
                                        out.write(buf, 0, read)
                                        read = sevenZ.read(buf)
                                    }
                                }
                                return@runCatching targetFile
                            }
                            entry = sevenZ.nextEntry
                        }
                    }
                    throw NoSuchElementException("Entry '$entryPath' not found in 7z archive")
                }

                if (lowerName.endsWith(".gz") && !lowerName.endsWith(".tar.gz") && !lowerName.endsWith(".tgz")) {
                    FileInputStream(archiveFile).buffered().use { bis ->
                        GzipCompressorInputStream(bis).use { gis ->
                            targetFile.outputStream().use { out ->
                                copyLimited(gis, out, maxAllowedBytes)
                            }
                        }
                    }
                    return@runCatching targetFile
                }

                if (lowerName.endsWith(".xz") && !lowerName.endsWith(".tar.xz") && !lowerName.endsWith(".txz")) {
                    FileInputStream(archiveFile).buffered().use { bis ->
                        XZCompressorInputStream(bis).use { xis ->
                            targetFile.outputStream().use { out ->
                                copyLimited(xis, out, maxAllowedBytes)
                            }
                        }
                    }
                    return@runCatching targetFile
                }

                openArchiveInputStream(archiveFile).use { ais ->
                    var seenEntries = 0
                    var entry: ArchiveEntry? = ais.nextEntry
                    while (entry != null) {
                        coroutineContext.ensureActive()
                        seenEntries++
                        if (seenEntries > MAX_EXTRACT_ENTRIES) {
                            throw SecurityException("Archive preview aborted: Exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
                        }
                        if (entry is TarArchiveEntry && (entry.isSymbolicLink || entry.isLink)) {
                            entry = ais.nextEntry
                            continue
                        }
                        if (entry.name == entryPath && !entry.isDirectory) {
                            targetFile.outputStream().use { out ->
                                copyLimited(ais, out, maxAllowedBytes)
                            }
                            return@runCatching targetFile
                        }
                        entry = ais.nextEntry
                    }
                }
                throw NoSuchElementException("Entry '$entryPath' not found in archive")
            } catch (t: Throwable) {
                runCatching { if (targetFile.exists()) targetFile.delete() }
                throw t
            }
        }
    }

    /**
     * Extracts a downsampled thumbnail for an image entry in [archiveFile] and caches it in [cacheDir].
     * For standard ZIP/JAR/APK files, uses [java.util.zip.ZipFile] for random-access extraction
     * without decompressing unrelated entries.
     */
    fun getOrExtractEntryThumbnail(
        archiveFile: File,
        entryPath: String,
        cacheDir: File,
        maxDim: Int = 180
    ): File? {
        if (!archiveFile.exists() || !archiveFile.canRead()) return null
        if (isSuspiciousEntryName(entryPath)) return null
        val ext = entryPath.substringAfterLast('.', "").lowercase()
        if (ext !in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")) return null

        val thumbDir = File(cacheDir, "zip_entry_thumbs").apply { if (!exists()) mkdirs() }
        val archiveHash = (archiveFile.absolutePath + archiveFile.lastModified()).hashCode().toString(16)
        val entryHash = entryPath.hashCode().toString(16)
        val thumbFile = File(thumbDir, "${archiveHash}_${entryHash}.jpg")
        if (thumbFile.exists() && thumbFile.length() > 0L) {
            return thumbFile
        }

        return runCatching {
            val lower = archiveFile.name.lowercase()
            val rawBytes: ByteArray = when {
                lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".jar") -> {
                    java.util.zip.ZipFile(archiveFile).use { zf ->
                        val entry = zf.getEntry(entryPath) ?: return@runCatching null
                        if (entry.size > MAX_THUMBNAIL_RAW_BYTES) return@runCatching null
                        zf.getInputStream(entry).use { readLimitedBytes(it, MAX_THUMBNAIL_RAW_BYTES) }
                    } ?: return@runCatching null
                }
                lower.endsWith(".7z") -> {
                    SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                        var entry = sevenZ.nextEntry
                        var matched: ByteArray? = null
                        while (entry != null) {
                            if (entry.name == entryPath && !entry.isDirectory) {
                                if (entry.size <= MAX_THUMBNAIL_RAW_BYTES) {
                                    val buffer = java.io.ByteArrayOutputStream()
                                    val buf = ByteArray(BUFFER_SIZE)
                                    var total = 0L
                                    var exceeded = false
                                    var read = sevenZ.read(buf)
                                    while (read > 0) {
                                        total += read
                                        if (total > MAX_THUMBNAIL_RAW_BYTES) {
                                            exceeded = true
                                            break
                                        }
                                        buffer.write(buf, 0, read)
                                        read = sevenZ.read(buf)
                                    }
                                    if (!exceeded) {
                                        matched = buffer.toByteArray()
                                    }
                                }
                                break
                            }
                            entry = sevenZ.nextEntry
                        }
                        matched
                    } ?: return@runCatching null
                }
                else -> {
                    openArchiveInputStream(archiveFile).use { ais ->
                        var entry: ArchiveEntry? = ais.nextEntry
                        var matched: ByteArray? = null
                        while (entry != null) {
                            if (entry.name == entryPath && !entry.isDirectory) {
                                if (entry.size <= MAX_THUMBNAIL_RAW_BYTES) {
                                    matched = readLimitedBytes(ais, MAX_THUMBNAIL_RAW_BYTES)
                                }
                                break
                            }
                            entry = ais.nextEntry
                        }
                        matched
                    } ?: return@runCatching null
                }
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

            val maxActual = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxActual / (sampleSize * 2) >= maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@runCatching null

            try {
                val tmpFile = File(thumbDir, ".${thumbFile.name}.tmp")
                tmpFile.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                }
                if (!tmpFile.renameTo(thumbFile)) {
                    tmpFile.copyTo(thumbFile, overwrite = true)
                    tmpFile.delete()
                }
                AppCacheManager.pruneSubdir(
                    subdir = thumbDir,
                    maxBytes = 24L * 1024L * 1024L,
                    maxFiles = 500
                )
            } finally {
                bitmap.recycle()
            }
            thumbFile
        }.getOrNull()
    }

    private suspend fun extractSevenZ(
        archiveFile: File,
        destinationDir: File,
        selectedEntryPaths: Set<String>?,
        maxAllowedBytes: Long,
        onProgress: suspend (Int, Long, String) -> Unit
    ): Int {
        var extractedCount = 0
        var totalBytesWritten = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
            var seenEntries = 0
            var entry = sevenZ.nextEntry
            while (entry != null) {
                coroutineContext.ensureActive()
                seenEntries++
                if (seenEntries > MAX_EXTRACT_ENTRIES) {
                    throw SecurityException("7Z extraction aborted: Exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
                }
                val entryName = entry.name ?: "entry"
                if (selectedEntryPaths == null || entryName in selectedEntryPaths) {
                    val safeTarget = validateSafeTargetFile(destinationDir, entryName)
                    if (entry.isDirectory) {
                        safeTarget.mkdirs()
                    } else {
                        safeTarget.parentFile?.mkdirs()
                        try {
                            var lastReportedBytes = 0L
                            BufferedOutputStream(FileOutputStream(safeTarget)).use { out ->
                                var read = sevenZ.read(buffer)
                                while (read > 0) {
                                    coroutineContext.ensureActive()
                                    totalBytesWritten += read
                                    if (totalBytesWritten > maxAllowedBytes) {
                                        throw SecurityException("7Z extraction aborted: Exceeded safe uncompressed limit.")
                                    }
                                    out.write(buffer, 0, read)
                                    if (totalBytesWritten - lastReportedBytes >= PROGRESS_REPORT_BYTES) {
                                        lastReportedBytes = totalBytesWritten
                                        onProgress(extractedCount, totalBytesWritten, entryName)
                                    }
                                    read = sevenZ.read(buffer)
                                }
                            }
                        } catch (t: Throwable) {
                            runCatching { safeTarget.delete() }
                            throw t
                        }
                        extractedCount++
                        onProgress(extractedCount, totalBytesWritten, entryName)
                    }
                }
                entry = sevenZ.nextEntry
            }
        }
        return extractedCount
    }

    private suspend fun extractZip4j(
        archiveFile: File,
        destinationDir: File,
        selectedEntryPaths: Set<String>?,
        maxAllowedBytes: Long,
        password: String?,
        onProgress: suspend (Int, Long, String) -> Unit
    ): Int {
        var extractedCount = 0
        var totalBytesWritten = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        val zf = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
        zf.use { zip ->
            if (zip.isEncrypted && password.isNullOrEmpty()) {
                throw SecurityException("Password required to extract encrypted ZIP archive")
            }
            val headers = zip.fileHeaders
            if (headers.size > MAX_EXTRACT_ENTRIES) {
                throw SecurityException("Extraction aborted: Archive exceeded maximum safe entry count ($MAX_EXTRACT_ENTRIES).")
            }
            for (header in headers) {
                coroutineContext.ensureActive()
                val entryName = header.fileName ?: continue
                if (selectedEntryPaths != null && entryName !in selectedEntryPaths) continue
                val safeTarget = validateSafeTargetFile(destinationDir, entryName)
                if (header.isDirectory) {
                    safeTarget.mkdirs()
                } else {
                    safeTarget.parentFile?.mkdirs()
                    try {
                        var lastReportedBytes = 0L
                        zip.getInputStream(header).use { input ->
                            BufferedOutputStream(FileOutputStream(safeTarget)).use { out ->
                                var read = input.read(buffer)
                                while (read > 0) {
                                    coroutineContext.ensureActive()
                                    totalBytesWritten += read
                                    if (totalBytesWritten > maxAllowedBytes) {
                                        throw SecurityException("Extraction aborted: Archive exceeded maximum safe uncompressed size.")
                                    }
                                    out.write(buffer, 0, read)
                                    if (totalBytesWritten - lastReportedBytes >= PROGRESS_REPORT_BYTES) {
                                        lastReportedBytes = totalBytesWritten
                                        onProgress(extractedCount, totalBytesWritten, entryName)
                                    }
                                    read = input.read(buffer)
                                }
                            }
                        }
                    } catch (ze: ZipException) {
                        runCatching { safeTarget.delete() }
                        if (ze.type == ZipException.Type.WRONG_PASSWORD) {
                            throw SecurityException("Incorrect archive password")
                        }
                        throw ze
                    } catch (t: Throwable) {
                        runCatching { safeTarget.delete() }
                        throw t
                    }
                    extractedCount++
                    onProgress(extractedCount, totalBytesWritten, entryName)
                }
            }
        }
        return extractedCount
    }

    /**
     * Creates a new archive (`.zip`, `.tar`, `.tar.gz`, or `.tar.xz`) from [sourceFiles] inside [outputArchiveFile].
     * When [format] is [ArchiveCreationFormat.ZIP] and [password] is non-blank, creates an AES-256 encrypted ZIP.
     */
    suspend fun createArchive(
        sourceFiles: List<File>,
        outputArchiveFile: File,
        format: ArchiveCreationFormat,
        password: String? = null,
        onProgress: (processedFiles: Int, currentFileName: String) -> Unit = { _, _ -> },
        onBytesProgress: ((processedBytes: Long) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val parentDir = outputArchiveFile.parentFile
                ?: throw IllegalStateException("Cannot resolve parent directory for archive")
            if (!parentDir.exists() && !parentDir.mkdirs()) {
                throw java.io.IOException("Cannot create destination folder: ${parentDir.absolutePath}")
            }
            if (!parentDir.canWrite()) {
                throw java.io.IOException("Destination folder is not writable: ${parentDir.absolutePath}")
            }
            val tempOut = File(parentDir, ".${outputArchiveFile.name}.${UUID.randomUUID().toString().take(8)}.tmp")
            var count = 0
            var bytesDone = 0L
            try {
            when (format) {
                ArchiveCreationFormat.ZIP -> {
                    if (!password.isNullOrEmpty()) {
                        val params = ZipParameters().apply {
                            isEncryptFiles = true
                            encryptionMethod = EncryptionMethod.AES
                            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                            symbolicLinkAction = ZipParameters.SymbolicLinkAction.INCLUDE_LINK_ONLY
                        }
                        ZipFile(tempOut, password.toCharArray()).use { zf ->
                            for (src in sourceFiles) {
                                coroutineContext.ensureActive()
                                if (isSymlinkFile(src)) continue
                                if (src.isDirectory) {
                                    zf.addFolder(src, params)
                                } else {
                                    zf.addFile(src, params)
                                }
                                count++
                                bytesDone += if (src.isFile) src.length() else 0L
                                onProgress(count, src.name)
                                onBytesProgress?.invoke(bytesDone)
                            }
                        }
                    } else {
                        FileOutputStream(tempOut).buffered().use { fos ->
                            ZipArchiveOutputStream(fos).use { zos ->
                                for (src in sourceFiles) {
                                    count = addFileToZipRecursive(zos, src, parentPath = "", currentCount = count, onProgress = onProgress) { b ->
                                        bytesDone += b
                                        onBytesProgress?.invoke(bytesDone)
                                    }
                                }
                                zos.finish()
                            }
                        }
                    }
                }
                ArchiveCreationFormat.TAR -> {
                    FileOutputStream(tempOut).buffered().use { fos ->
                        TarArchiveOutputStream(fos).use { tos ->
                            tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                            for (src in sourceFiles) {
                                count = addFileToTarRecursive(tos, src, parentPath = "", currentCount = count, onProgress = onProgress) { b ->
                                    bytesDone += b
                                    onBytesProgress?.invoke(bytesDone)
                                }
                            }
                            tos.finish()
                        }
                    }
                }
                ArchiveCreationFormat.TAR_GZ -> {
                    FileOutputStream(tempOut).buffered().use { fos ->
                        GzipCompressorOutputStream(fos).use { gzos ->
                            TarArchiveOutputStream(gzos).use { tos ->
                                tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                                for (src in sourceFiles) {
                                    count = addFileToTarRecursive(tos, src, parentPath = "", currentCount = count, onProgress = onProgress) { b ->
                                        bytesDone += b
                                        onBytesProgress?.invoke(bytesDone)
                                    }
                                }
                                tos.finish()
                            }
                        }
                    }
                }
                ArchiveCreationFormat.TAR_XZ -> {
                    FileOutputStream(tempOut).buffered().use { fos ->
                        XZCompressorOutputStream(fos).use { xzos ->
                            TarArchiveOutputStream(xzos).use { tos ->
                                tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                                for (src in sourceFiles) {
                                    count = addFileToTarRecursive(tos, src, parentPath = "", currentCount = count, onProgress = onProgress) { b ->
                                        bytesDone += b
                                        onBytesProgress?.invoke(bytesDone)
                                    }
                                }
                                tos.finish()
                            }
                        }
                    }
                }
            }
            val backup = if (outputArchiveFile.exists()) {
                File(parentDir, ".${outputArchiveFile.name}.bak_${UUID.randomUUID().toString().take(8)}")
            } else null
            val movedOld = if (backup != null) outputArchiveFile.renameTo(backup) else false
            if (!tempOut.renameTo(outputArchiveFile)) {
                try {
                    tempOut.copyTo(outputArchiveFile, overwrite = true)
                    tempOut.delete()
                    if (movedOld) backup?.delete()
                } catch (copyErr: Throwable) {
                    if (movedOld && backup?.exists() == true) backup.renameTo(outputArchiveFile)
                    throw copyErr
                }
            } else if (movedOld) {
                backup?.delete()
            }
            outputArchiveFile
            } catch (t: Throwable) {
                runCatching { tempOut.delete() }
                throw t
            }
        }
    }

    /**
     * Verifies archive stream integrity without writing files to disk.
     */
    suspend fun verifyArchiveIntegrity(archiveFile: File): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = listArchiveEntries(archiveFile).getOrThrow()
            val suspicious = entries.firstOrNull { it.isSuspiciousPath }
            if (suspicious != null) {
                throw SecurityException("Suspicious path traversal entry detected: ${suspicious.entryPath}")
            }
            entries.size
        }
    }

    private fun isSymlinkFile(file: File): Boolean = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            java.nio.file.Files.isSymbolicLink(file.toPath())
        } else {
            val parentCanon = file.parentFile?.canonicalFile ?: return@runCatching false
            File(parentCanon, file.name).canonicalFile != File(parentCanon, file.name)
        }
    }.getOrDefault(false)

    private suspend fun addFileToZipRecursive(
        zos: ZipArchiveOutputStream,
        file: File,
        parentPath: String,
        currentCount: Int,
        onProgress: (Int, String) -> Unit,
        onBytesAdded: (Long) -> Unit = {}
    ): Int {
        coroutineContext.ensureActive()
        if (isSymlinkFile(file)) return currentCount
        val entryPath = if (parentPath.isEmpty()) file.name else "$parentPath/${file.name}"
        if (file.isDirectory) {
            val dirEntry = ZipArchiveEntry("$entryPath/")
            zos.putArchiveEntry(dirEntry)
            zos.closeArchiveEntry()
            var count = currentCount
            file.listFiles()?.forEach { child ->
                count = addFileToZipRecursive(zos, child, entryPath, count, onProgress, onBytesAdded)
            }
            return count
        } else {
            val entry = ZipArchiveEntry(file, entryPath)
            zos.putArchiveEntry(entry)
            file.inputStream().buffered(BUFFER_SIZE).use { input ->
                val buf = ByteArray(BUFFER_SIZE)
                var read = input.read(buf)
                while (read >= 0) {
                    coroutineContext.ensureActive()
                    zos.write(buf, 0, read)
                    if (read > 0) onBytesAdded(read.toLong())
                    read = input.read(buf)
                }
            }
            zos.closeArchiveEntry()
            val next = currentCount + 1
            onProgress(next, file.name)
            return next
        }
    }

    private suspend fun addFileToTarRecursive(
        tos: TarArchiveOutputStream,
        file: File,
        parentPath: String,
        currentCount: Int,
        onProgress: (Int, String) -> Unit,
        onBytesAdded: (Long) -> Unit = {}
    ): Int {
        coroutineContext.ensureActive()
        if (isSymlinkFile(file)) return currentCount
        val entryPath = if (parentPath.isEmpty()) file.name else "$parentPath/${file.name}"
        if (file.isDirectory) {
            val dirEntry = TarArchiveEntry(file, "$entryPath/")
            tos.putArchiveEntry(dirEntry)
            tos.closeArchiveEntry()
            var count = currentCount
            file.listFiles()?.forEach { child ->
                count = addFileToTarRecursive(tos, child, entryPath, count, onProgress, onBytesAdded)
            }
            return count
        } else {
            val entry = TarArchiveEntry(file, entryPath)
            entry.size = file.length()
            tos.putArchiveEntry(entry)
            file.inputStream().buffered(BUFFER_SIZE).use { input ->
                val buf = ByteArray(BUFFER_SIZE)
                var read = input.read(buf)
                while (read >= 0) {
                    coroutineContext.ensureActive()
                    tos.write(buf, 0, read)
                    if (read > 0) onBytesAdded(read.toLong())
                    read = input.read(buf)
                }
            }
            tos.closeArchiveEntry()
            val next = currentCount + 1
            onProgress(next, file.name)
            return next
        }
    }

    private fun openArchiveInputStream(archiveFile: File): ArchiveInputStream<out ArchiveEntry> {
        val lower = archiveFile.name.lowercase()
        val fis = BufferedInputStream(FileInputStream(archiveFile))
        return try {
            when {
                lower.endsWith(".zip") || lower.endsWith(".jar") || lower.endsWith(".apk") -> ZipArchiveInputStream(fis)
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> TarArchiveInputStream(GzipCompressorInputStream(fis))
                lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> TarArchiveInputStream(XZCompressorInputStream(fis))
                lower.endsWith(".tar") -> TarArchiveInputStream(fis)
                else -> ZipArchiveInputStream(fis)
            }
        } catch (t: Throwable) {
            runCatching { fis.close() }
            throw t
        }
    }

    private fun copyLimited(input: java.io.InputStream, output: java.io.OutputStream, maxBytes: Long) {
        val buf = ByteArray(BUFFER_SIZE)
        var total = 0L
        var read = input.read(buf)
        while (read > 0) {
            total += read
            if (total > maxBytes) {
                throw SecurityException("Decompression aborted: Exceeded maximum safe byte limit.")
            }
            output.write(buf, 0, read)
            read = input.read(buf)
        }
    }

    private fun readLimitedBytes(input: java.io.InputStream, maxBytes: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(BUFFER_SIZE)
        var total = 0L
        var read = input.read(buf)
        while (read > 0) {
            total += read
            if (total > maxBytes) {
                return null
            }
            out.write(buf, 0, read)
            read = input.read(buf)
        }
        return out.toByteArray()
    }
}
