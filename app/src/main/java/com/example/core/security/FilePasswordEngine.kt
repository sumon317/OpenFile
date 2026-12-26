package com.example.core.security

import android.content.Context
import com.example.core.archive.ArchiveEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.coroutineContext

/**
 * Metadata read from an `.oflock` file header without decrypting its payload.
 */
data class LockedContainerHeader(
    val version: Int,
    val isDirectory: Boolean,
    val iterations: Int,
    val salt: ByteArray,
    val baseNonce: ByteArray,
    val isMultiEntry: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LockedContainerHeader) return false
        return version == other.version &&
            isDirectory == other.isDirectory &&
            iterations == other.iterations &&
            salt.contentEquals(other.salt) &&
            baseNonce.contentEquals(other.baseNonce)
    }

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + isDirectory.hashCode()
        result = 31 * result + iterations
        result = 31 * result + salt.contentHashCode()
        result = 31 * result + baseNonce.contentHashCode()
        return result
    }
}

/**
 * Summary returned by selective `.oflock` v2 extraction (#46).
 */
data class ManifestExtractionResult(
    val extractedFiles: List<File>,
    val createdCount: Int,
    val skippedCount: Int
)

/**
 * Result of temporarily unlocking a password-protected `.oflock` container for viewing or browsing.
 */
data class UnlockedTempResult(
    val unlockedFile: File,
    val originalName: String,
    val isDirectory: Boolean
)

/**
 * Active in-memory streaming decryption session for a single-file `.oflock` container (#22).
 * Keys live strictly in RAM and are never persisted to disk.
 */
data class LockedContainerStreamSession(
    val sessionId: String,
    val lockedFile: File,
    val originalName: String,
    val isDirectory: Boolean,
    internal val key: SecretKeySpec,
    internal val baseNonce: ByteArray,
    val dataStartOffset: Long,
    val plaintextSize: Long,
    val chunkCount: Int,
    val chunkSize: Int,
    val containerVersion: Int = 1,
    val entryBaseOffset: Long = 0L,
    val containerPlaintextSize: Long = plaintextSize
)

/**
 * Entry metadata inside a multi-file/folder `.oflock` v2 container (#46).
 */
data class LockedContainerEntry(
    val relativePath: String,
    val isDirectory: Boolean,
    val plaintextOffset: Long,
    val plaintextSize: Long,
    val lastModifiedMs: Long = 0L
) {
    val displayName: String
        get() = relativePath.trimEnd('/').substringAfterLast('/').ifBlank { relativePath }
}

/**
 * Active in-memory manifest session for an unlocked multi-entry `.oflock` v2 container (#46).
 * Only metadata and decryption key live in RAM; no entry is extracted to disk unless requested.
 */
data class LockedContainerManifestSession(
    val sessionId: String,
    val lockedFile: File,
    val containerName: String,
    val entries: List<LockedContainerEntry>,
    internal val key: SecretKeySpec,
    internal val baseNonce: ByteArray,
    val dataStartOffset: Long,
    val totalPlaintextSize: Long,
    val chunkCount: Int,
    val chunkSize: Int
)

object LockedManifestSessionRegistry {
    private val sessions = ConcurrentHashMap<String, LockedContainerManifestSession>()

    fun register(session: LockedContainerManifestSession): String {
        sessions[session.sessionId] = session
        return session.sessionId
    }

    fun get(sessionId: String?): LockedContainerManifestSession? =
        if (sessionId.isNullOrBlank()) null else sessions[sessionId]

    fun revoke(sessionId: String?) {
        if (!sessionId.isNullOrBlank()) {
            val removed = sessions.remove(sessionId)
            runCatching { removed?.key?.encoded?.fill(0) }
            runCatching { removed?.baseNonce?.fill(0) }
        }
    }

    fun clearAll() {
        sessions.values.forEach {
            runCatching { it.key.encoded.fill(0) }
            runCatching { it.baseNonce.fill(0) }
        }
        sessions.clear()
    }
}

/**
 * Thread-safe in-memory registry of active `.oflock` streaming sessions.
 * Sessions can be revoked individually on viewer close or cleared all at once.
 */
object LockedStreamSessionRegistry {
    private val sessions = ConcurrentHashMap<String, LockedContainerStreamSession>()

    fun register(session: LockedContainerStreamSession): String {
        sessions[session.sessionId] = session
        return session.sessionId
    }

    fun get(sessionId: String): LockedContainerStreamSession? = sessions[sessionId]

    fun revoke(sessionId: String?) {
        if (sessionId.isNullOrBlank()) return
        sessions.remove(sessionId)?.baseNonce?.fill(0)
    }

    fun clearAll() {
        sessions.values.forEach { it.baseNonce.fill(0) }
        sessions.clear()
    }

    fun activeCount(): Int = sessions.size
}

/**
 * Thrown when a user supplies an incorrect password for a PDF or `.oflock` container.
 */
class WrongPasswordException(message: String = "Incorrect password") : SecurityException(message)

/**
 * Operation mode for batch password protection in multi-select mode.
 */
enum class BatchCryptoMode {
    LOCK,
    UNLOCK
}

/**
 * Classification of selected local files/folders for dynamic Lock / Unlock UI labeling.
 */
enum class BatchSelectionKind {
    ALL_UNLOCKED,
    ALL_LOCKED,
    MIXED,
    EMPTY
}

data class BatchSelectionClassification(
    val kind: BatchSelectionKind,
    val lockableCount: Int,
    val unlockableCount: Int
)

data class BatchCryptoItemIssue(
    val fileName: String,
    val reason: String,
    val isSkipped: Boolean = false
)

/**
 * Live non-blocking progress snapshot for single or batch password lock/unlock operations.
 */
data class BatchCryptoProgressSnapshot(
    val mode: BatchCryptoMode,
    val currentFileName: String,
    val currentIndex: Int,
    val totalItems: Int,
    val completedItems: Int,
    val succeededItems: Int,
    val failedItems: Int,
    val skippedItems: Int,
    val processedBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long = 0L,
    val etaSeconds: Long? = null,
    val isRunning: Boolean = true,
    val isCancelled: Boolean = false,
    val issues: List<BatchCryptoItemIssue> = emptyList()
) {
    val progressFraction: Float
        get() = when {
            !isRunning && !isCancelled && totalItems > 0 -> 1f
            totalBytes > 0L -> (processedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            totalItems > 0 -> (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

/**
 * Unified password protection engine supporting:
 * 1. Native standard PDF encryption/decryption (add, change, remove, unlock for viewing) via PDFBox-Android.
 * 2. Chunked AES-256-GCM + PBKDF2-HMAC-SHA256 `.oflock` containers for any arbitrary file or folder.
 */
object FilePasswordEngine {

    const val LOCKED_EXTENSION = "oflock"
    const val LOCKED_MIME_TYPE = "application/x-openfile-locked"

    private val MAGIC = byteArrayOf(0x4F, 0x46, 0x4C, 0x4B) // "OFLK"
    private const val FORMAT_VERSION: Byte = 1
    private const val FORMAT_VERSION_V2: Byte = 2
    private const val FLAG_DIRECTORY: Byte = 1
    private const val FLAG_MULTI_ENTRY: Byte = 2
    private const val PBKDF2_ITERATIONS = 600_000
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val CHUNK_SIZE = 256 * 1024 // 256 KB streaming chunks

    private val pdfBoxInitialized = AtomicBoolean(false)

    fun ensurePdfBoxInitialized(context: Context?) {
        if (context == null) return
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
            }.onFailure {
                pdfBoxInitialized.set(false)
            }
        }
    }

    /**
     * Checks whether [file] is an OpenFile `.oflock` encrypted container (by magic bytes or extension).
     */
    fun isLockedContainer(file: File): Boolean {
        if (!file.exists() || !file.isFile) {
            return file.name.endsWith(".$LOCKED_EXTENSION", ignoreCase = true)
        }
        if (file.length() >= 4) {
            val header = ByteArray(4)
            val read = runCatching {
                FileInputStream(file).use { it.read(header) }
            }.getOrDefault(0)
            if (read == 4 && header.contentEquals(MAGIC)) {
                return true
            }
        }
        return file.name.endsWith(".$LOCKED_EXTENSION", ignoreCase = true)
    }

    /**
     * Inspects the unencrypted header of an `.oflock` container without requiring the password.
     */
    fun inspectLockedContainer(file: File): LockedContainerHeader? {
        if (!file.exists() || !file.isFile || file.length() < 38) return null
        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { dis ->
                readHeader(dis)
            }
        }.getOrNull()
    }

    /**
     * Returns true if [file] is a PDF that requires a user password to open.
     */
    suspend fun isPdfPasswordProtected(context: Context?, file: File): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile || !file.canRead()) return@withContext false
        ensurePdfBoxInitialized(context)
        try {
            PDDocument.load(file).use { false }
        } catch (_: InvalidPasswordException) {
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Returns true if [file] is a PDF with any encryption dictionary (user or owner password).
     */
    suspend fun isPdfEncrypted(context: Context?, file: File): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile || !file.canRead()) return@withContext false
        ensurePdfBoxInitialized(context)
        try {
            PDDocument.load(file).use { doc -> doc.isEncrypted }
        } catch (_: InvalidPasswordException) {
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Decrypts a password-protected PDF into a temporary cache file so Android's PdfRenderer and
     * PDFBox text/OCR engines can render and search it seamlessly.
     */
    suspend fun decryptPdfToTempFile(
        context: Context,
        pdfFile: File,
        password: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensurePdfBoxInitialized(context)
            val unlockDir = File(context.cacheDir, "pdf_unlocked").apply { mkdirs() }
            val safeBase = pdfFile.nameWithoutExtension
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .take(64)
                .ifBlank { "document" }
            val tempOut = File(unlockDir, "${safeBase}_${UUID.randomUUID().toString().take(8)}.pdf")
            try {
                PDDocument.load(pdfFile, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(tempOut)
                }
                tempOut
            } catch (e: InvalidPasswordException) {
                runCatching { tempOut.delete() }
                throw WrongPasswordException("Incorrect PDF password")
            } catch (t: Throwable) {
                runCatching { tempOut.delete() }
                throw t
            }
        }
    }

    /**
     * Adds a password to an unprotected PDF, or changes the password on an already protected PDF.
     */
    suspend fun addOrChangePdfPassword(
        context: Context?,
        pdfFile: File,
        currentPassword: String?,
        newPassword: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(newPassword.isNotEmpty()) { "Password cannot be empty" }
            require(pdfFile.exists() && pdfFile.isFile) { "PDF file does not exist" }
            ensurePdfBoxInitialized(context)

            val tempFile = File(pdfFile.parentFile ?: pdfFile.absoluteFile.parentFile, ".${pdfFile.name}.${UUID.randomUUID().toString().take(6)}.tmp")
            try {
                val doc = try {
                    if (currentPassword.isNullOrEmpty()) {
                        PDDocument.load(pdfFile)
                    } else {
                        PDDocument.load(pdfFile, currentPassword)
                    }
                } catch (_: InvalidPasswordException) {
                    throw WrongPasswordException("Current PDF password is incorrect")
                }

                doc.use { document ->
                    val ap = AccessPermission()
                    val policy = StandardProtectionPolicy(newPassword, newPassword, ap).apply {
                        encryptionKeyLength = 256
                        isPreferAES = true
                    }
                    document.protect(policy)
                    document.save(tempFile)
                }

                atomicReplace(tempFile, pdfFile)
                pdfFile
            } catch (t: Throwable) {
                runCatching { if (tempFile.exists()) tempFile.delete() }
                throw t
            }
        }
    }

    /**
     * Removes password protection from a PDF file in-place.
     */
    suspend fun removePdfPassword(
        context: Context?,
        pdfFile: File,
        currentPassword: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(pdfFile.exists() && pdfFile.isFile) { "PDF file does not exist" }
            ensurePdfBoxInitialized(context)

            val tempFile = File(pdfFile.parentFile ?: pdfFile.absoluteFile.parentFile, ".${pdfFile.name}.${UUID.randomUUID().toString().take(6)}.tmp")
            try {
                val doc = try {
                    PDDocument.load(pdfFile, currentPassword)
                } catch (_: InvalidPasswordException) {
                    throw WrongPasswordException("Incorrect PDF password")
                }
                doc.use { document ->
                    document.isAllSecurityToBeRemoved = true
                    document.save(tempFile)
                }
                atomicReplace(tempFile, pdfFile)
                pdfFile
            } catch (t: Throwable) {
                runCatching { if (tempFile.exists()) tempFile.delete() }
                throw t
            }
        }
    }

    /**
     * Classifies a list of local files/folders into Lock-only, Unlock-only, or Mixed batches.
     */
    fun classifyBatchTargets(targets: List<File>): BatchSelectionClassification {
        if (targets.isEmpty()) {
            return BatchSelectionClassification(BatchSelectionKind.EMPTY, 0, 0)
        }
        var lockable = 0
        var unlockable = 0
        for (file in targets) {
            if (!file.isDirectory && isLockedContainer(file)) {
                unlockable++
            } else {
                lockable++
            }
        }
        val kind = when {
            lockable > 0 && unlockable > 0 -> BatchSelectionKind.MIXED
            unlockable > 0 -> BatchSelectionKind.ALL_LOCKED
            lockable > 0 -> BatchSelectionKind.ALL_UNLOCKED
            else -> BatchSelectionKind.EMPTY
        }
        return BatchSelectionClassification(
            kind = kind,
            lockableCount = lockable,
            unlockableCount = unlockable
        )
    }

    /**
     * Computes the total byte size of a file or directory (recursively, with a safety depth cap).
     */
    fun computeRecursiveByteSize(target: File, maxDepth: Int = 24): Long {
        if (!target.exists()) return 0L
        if (target.isFile) return target.length().coerceAtLeast(0L)
        if (maxDepth <= 0) return 0L
        var total = 0L
        val children = target.listFiles() ?: return 0L
        for (child in children) {
            total += if (child.isDirectory) {
                computeRecursiveByteSize(child, maxDepth - 1)
            } else {
                child.length().coerceAtLeast(0L)
            }
        }
        return total
    }

    /**
     * Estimates remaining seconds from processed bytes and elapsed wall-clock time.
     * Returns null when throughput is not yet measurable.
     */
    fun estimateEtaSeconds(
        processedBytes: Long,
        totalBytes: Long,
        elapsedMillis: Long
    ): Long? {
        if (totalBytes <= 0L) return null
        if (processedBytes >= totalBytes) return 0L
        if (processedBytes <= 0L || elapsedMillis < 250L) return null
        val bytesPerSec = (processedBytes.toDouble() * 1000.0) / elapsedMillis.toDouble()
        if (bytesPerSec <= 1.0) return null
        val remainingBytes = (totalBytes - processedBytes).coerceAtLeast(0L)
        return kotlin.math.ceil(remainingBytes.toDouble() / bytesPerSec).toLong().coerceAtLeast(1L)
    }

    /**
     * Formats an ETA duration in seconds into a compact human-readable string.
     */
    fun formatEtaDuration(etaSeconds: Long?): String {
        if (etaSeconds == null) return "Calculating..."
        if (etaSeconds <= 0L) return "< 1s"
        val hours = etaSeconds / 3600L
        val minutes = (etaSeconds % 3600L) / 60L
        val seconds = etaSeconds % 60L
        return when {
            hours > 0L -> String.format(java.util.Locale.US, "%dh %02dm", hours, minutes)
            minutes > 0L -> String.format(java.util.Locale.US, "%dm %02ds", minutes, seconds)
            else -> "${seconds}s"
        }
    }

    /**
     * Formats throughput in bytes per second into a compact string (e.g. "24.5 MB/s").
     */
    fun formatThroughput(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytesPerSecond >= gb -> String.format(java.util.Locale.US, "%.1f GB/s", bytesPerSecond / gb)
            bytesPerSecond >= mb -> String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSecond / mb)
            bytesPerSecond >= kb -> String.format(java.util.Locale.US, "%.0f KB/s", bytesPerSecond / kb)
            else -> "$bytesPerSecond B/s"
        }
    }

    /**
     * Protects any local file or folder with a password.
     * - For `.pdf` files: applies native standard PDF encryption directly in-place.
     * - For any other file or folder: encrypts into an AES-256-GCM `.oflock` container.
     */
    suspend fun protectFileOrFolder(
        context: Context?,
        target: File,
        password: String,
        deleteOriginal: Boolean = true,
        onBytesProcessed: ((bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(password.isNotEmpty()) { "Password cannot be empty" }
            require(target.exists()) { "Target does not exist: ${target.name}" }

            if (target.isFile && target.extension.equals("pdf", ignoreCase = true) && !isLockedContainer(target)) {
                val pdfBytes = target.length().coerceAtLeast(0L)
                onBytesProcessed?.invoke(0L, pdfBytes)
                val protectedPdf = addOrChangePdfPassword(
                    context = context,
                    pdfFile = target,
                    currentPassword = null,
                    newPassword = password
                ).getOrThrow()
                onBytesProcessed?.invoke(pdfBytes, pdfBytes)
                return@runCatching protectedPdf
            }

            if (isLockedContainer(target)) {
                throw IllegalStateException("File is already password-protected. Use Change Password instead.")
            }

            val parentDir = target.parentFile ?: throw IllegalStateException("Cannot resolve parent directory")
            val outFile = resolveNonCollidingFile(parentDir, "${target.name}.$LOCKED_EXTENSION")
            val tempOut = File(parentDir, ".${outFile.name}.${UUID.randomUUID().toString().take(6)}.tmp")

            var stagedFolderZip: File? = null
            try {
                val payloadSource: File = if (target.isDirectory) {
                    val zipTmp = File(
                        context?.cacheDir ?: parentDir,
                        "oflock_dir_${UUID.randomUUID().toString().take(8)}.zip"
                    )
                    stagedFolderZip = zipTmp
                    zipDirectoryToFile(target, zipTmp)
                    zipTmp
                } else {
                    target
                }

                encryptFileToContainer(
                    payloadFile = payloadSource,
                    originalName = target.name,
                    isDirectory = target.isDirectory,
                    password = password,
                    outputFile = tempOut,
                    onBytesProcessed = onBytesProcessed
                )

                atomicReplace(tempOut, outFile)

                if (deleteOriginal) {
                    if (target.isDirectory) {
                        target.deleteRecursively()
                    } else {
                        target.delete()
                    }
                }
                outFile
            } catch (t: Throwable) {
                runCatching { tempOut.delete() }
                throw t
            } finally {
                runCatching { stagedFolderZip?.delete() }
            }
        }
    }

    /**
     * Temporarily unlocks an `.oflock` container into [cacheRoot] so the user can open a locked file
     * or browse a locked folder without permanently removing its password.
     */
    suspend fun unlockContainerToTemp(
        lockedFile: File,
        password: String,
        cacheRoot: File
    ): Result<UnlockedTempResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(lockedFile.exists() && lockedFile.isFile) { "Locked file not found" }
            val header = inspectLockedContainer(lockedFile)
            if (header != null && header.version == FORMAT_VERSION_V2.toInt()) {
                throw IllegalStateException("Multi-entry .oflock v2 container requires manifest unlock")
            }
            val sessionDir = File(cacheRoot, "oflock_unlocked/${UUID.randomUUID().toString().take(8)}").apply {
                mkdirs()
            }
            try {
                decryptContainerToDestination(
                    lockedFile = lockedFile,
                    password = password,
                    destinationParent = sessionDir,
                    extractFolderIntoNamedSubdir = true
                )
            } catch (t: Throwable) {
                runCatching { sessionDir.deleteRecursively() }
                throw t
            }
        }
    }

    /**
     * Permanently removes password protection from a PDF or `.oflock` container (v1 or v2),
     * restoring the original file or folder in the same parent directory.
     */
    suspend fun removePassword(
        context: Context?,
        target: File,
        currentPassword: String,
        deleteLockedContainer: Boolean = true,
        onBytesProcessed: ((bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(target.exists() && target.isFile) { "File not found: ${target.name}" }
            if (target.extension.equals("pdf", ignoreCase = true) && !isLockedContainer(target)) {
                val pdfBytes = target.length().coerceAtLeast(0L)
                onBytesProcessed?.invoke(0L, pdfBytes)
                val unlockedPdf = removePdfPassword(context, target, currentPassword).getOrThrow()
                onBytesProcessed?.invoke(pdfBytes, pdfBytes)
                return@runCatching unlockedPdf
            }
            if (!isLockedContainer(target)) {
                throw IllegalArgumentException("File is not password-protected")
            }
            val parentDir = target.parentFile ?: throw IllegalStateException("Cannot resolve parent directory")
            if (!parentDir.canWrite()) {
                throw java.io.IOException("Destination folder is not writable: ${parentDir.absolutePath}")
            }
            val header = inspectLockedContainer(target)
            if (header != null && header.version == FORMAT_VERSION_V2.toInt()) {
                val totalContainerBytes = target.length().coerceAtLeast(0L)
                onBytesProcessed?.invoke(0L, totalContainerBytes)
                val manifestSession = openMultiEntryManifest(target, currentPassword).getOrThrow()
                try {
                    val baseName = sanitizeSingleSegmentName(
                        target.name.removeSuffix(".$LOCKED_EXTENSION").ifBlank { "decrypted" }
                    )
                    val totalPlainBytes = manifestSession.totalPlaintextSize
                    val isSingleFile = manifestSession.entries.size == 1 && !manifestSession.entries[0].isDirectory
                    val restored: File = if (isSingleFile) {
                        val singleEntry = manifestSession.entries[0]
                        val stagingDir = File(parentDir, ".oflk_unpack_${UUID.randomUUID().toString().take(8)}")
                        if (!stagingDir.mkdirs()) {
                            throw java.io.IOException("Cannot create staging directory in ${parentDir.absolutePath}")
                        }
                        try {
                            val res = extractManifestEntriesDetailed(
                                manifestSession = manifestSession,
                                entries = listOf(singleEntry),
                                destDir = stagingDir,
                                conflictResolution = com.example.core.model.ConflictResolution.OVERWRITE,
                                onBytesProcessed = { done, total ->
                                    onBytesProcessed?.invoke(
                                        if (total > 0L) ((done.toDouble() / total.toDouble()) * totalContainerBytes).toLong() else totalContainerBytes,
                                        totalContainerBytes
                                    )
                                }
                            ).getOrThrow()
                            val extractedFile = res.extractedFiles.firstOrNull { it.isFile }
                                ?: throw IllegalStateException("No file extracted from encrypted container")
                            val targetOut = resolveNonCollidingFile(parentDir, sanitizeSingleSegmentName(singleEntry.displayName))
                            atomicReplace(extractedFile, targetOut)
                            targetOut
                        } finally {
                            runCatching { stagingDir.deleteRecursively() }
                        }
                    } else {
                        val destFolder = resolveNonCollidingFile(parentDir, baseName)
                        if (!destFolder.mkdirs()) {
                            throw java.io.IOException("Cannot create destination folder: ${destFolder.absolutePath}")
                        }
                        try {
                            extractManifestEntriesDetailed(
                                manifestSession = manifestSession,
                                entries = manifestSession.entries,
                                destDir = destFolder,
                                conflictResolution = com.example.core.model.ConflictResolution.KEEP_BOTH,
                                onBytesProcessed = { done, _ ->
                                    val mapped = if (totalPlainBytes > 0L) {
                                        ((done.toDouble() / totalPlainBytes.toDouble()) * totalContainerBytes).toLong()
                                    } else totalContainerBytes
                                    onBytesProcessed?.invoke(mapped.coerceAtMost(totalContainerBytes), totalContainerBytes)
                                }
                            ).getOrThrow()
                            destFolder
                        } catch (t: Throwable) {
                            runCatching { destFolder.deleteRecursively() }
                            throw t
                        }
                    }
                    onBytesProcessed?.invoke(totalContainerBytes, totalContainerBytes)
                    if (deleteLockedContainer) {
                        runCatching { target.delete() }
                    }
                    return@runCatching restored
                } finally {
                    runCatching { manifestSession.key.encoded.fill(0) }
                    runCatching { manifestSession.baseNonce.fill(0) }
                }
            }
            val unlocked = decryptContainerToDestination(
                lockedFile = target,
                password = currentPassword,
                destinationParent = parentDir,
                extractFolderIntoNamedSubdir = true,
                onBytesProcessed = onBytesProcessed
            )
            if (deleteLockedContainer) {
                runCatching { target.delete() }
            }
            unlocked.unlockedFile
        }
    }

    /**
     * Changes the password on an existing protected PDF or `.oflock` container.
     */
    suspend fun changePassword(
        context: Context?,
        target: File,
        currentPassword: String,
        newPassword: String,
        onBytesProcessed: ((bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(newPassword.isNotEmpty()) { "New password cannot be empty" }
            require(target.exists() && target.isFile) { "File not found: ${target.name}" }

            if (target.extension.equals("pdf", ignoreCase = true) && !isLockedContainer(target)) {
                return@runCatching addOrChangePdfPassword(
                    context = context,
                    pdfFile = target,
                    currentPassword = currentPassword,
                    newPassword = newPassword
                ).getOrThrow()
            }

            if (!isLockedContainer(target)) {
                throw IllegalArgumentException("File is not password-protected")
            }

            val parentDir = target.parentFile ?: throw IllegalStateException("Cannot resolve parent directory")
            val workDir = File(context?.cacheDir ?: parentDir, "oflock_rekey_${UUID.randomUUID().toString().take(8)}").apply {
                mkdirs()
            }
            val tempOut = File(parentDir, ".${target.name}.${UUID.randomUUID().toString().take(6)}.tmp")
            try {
                val header = inspectLockedContainer(target)
                if (header != null && header.version == FORMAT_VERSION_V2.toInt()) {
                    rekeyV2Container(target, currentPassword, newPassword, tempOut, onBytesProcessed)
                } else {
                    // Decrypt raw payload + metadata (without even unzipping if folder)
                    val rawPayload = File(workDir, "payload.bin")
                    val meta = decryptContainerRawPayload(target, currentPassword, rawPayload, onBytesProcessed)
                    encryptFileToContainer(
                        payloadFile = rawPayload,
                        originalName = meta.first,
                        isDirectory = meta.second,
                        password = newPassword,
                        outputFile = tempOut
                    )
                }
                atomicReplace(tempOut, target)
                target
            } catch (t: Throwable) {
                runCatching { tempOut.delete() }
                throw t
            } finally {
                runCatching { workDir.deleteRecursively() }
            }
        }
    }

    /**
     * Opens a seekable, on-demand streaming decryption session for a single-file `.oflock`
     * container without extracting the file to disk (#22).
     *
     * Verifies the password immediately against metadata chunk 0 and computes the exact
     * plaintext byte length in O(1) time for standard 256 KB chunked containers.
     */
    suspend fun openStreamingSession(
        lockedFile: File,
        password: String
    ): Result<LockedContainerStreamSession> = withContext(Dispatchers.IO) {
        runCatching {
            require(lockedFile.exists() && lockedFile.isFile) { "Locked file not found" }
            val fileLen = lockedFile.length()
            RandomAccessFile(lockedFile, "r").use { raf ->
                val headerBytes = ByteArray(4 + 1 + 1 + 4 + SALT_BYTES + NONCE_BYTES)
                raf.readFully(headerBytes)
                val header = DataInputStream(ByteArrayInputStream(headerBytes)).use { readHeader(it) }
                if (header.version == FORMAT_VERSION_V2.toInt()) {
                    throw IllegalStateException("Multi-entry .oflock v2 container requires manifest unlock")
                }
                val key = deriveAesKey(password, header.salt, header.iterations)

                val metaLen = raf.readInt()
                if (metaLen <= 0 || metaLen > 1024 * 1024) {
                    throw IllegalStateException("Corrupted encrypted container metadata")
                }
                val metaCipher = ByteArray(metaLen)
                raf.readFully(metaCipher)
                val metaPlain = try {
                    gcmDecryptChunk(
                        key = key,
                        nonce = deriveChunkNonce(header.baseNonce, 0),
                        aad = "OFLK:META:0".toByteArray(Charsets.UTF_8),
                        cipherBytes = metaCipher
                    )
                } catch (_: AEADBadTagException) {
                    throw WrongPasswordException("Incorrect password")
                }

                val (originalName, isDirectory) = DataInputStream(ByteArrayInputStream(metaPlain)).use { metaIn ->
                    val nameLen = metaIn.readInt()
                    require(nameLen in 1..4096) { "Invalid metadata name length" }
                    val nameBytes = ByteArray(nameLen)
                    metaIn.readFully(nameBytes)
                    val isDir = metaIn.readBoolean()
                    sanitizeSingleSegmentName(String(nameBytes, Charsets.UTF_8)) to isDir
                }

                if (isDirectory) {
                    throw IllegalStateException("Streaming decryption is only supported for single files")
                }

                val dataStartOffset = raf.filePointer
                val gcmTagBytes = GCM_TAG_BITS / 8
                val fullChunkDiskBytes = 5L + CHUNK_SIZE.toLong() + gcmTagBytes.toLong()
                val remainingDiskBytes = (fileLen - dataStartOffset).coerceAtLeast(0L)

                // Fast O(1) size calculation for standard fixed-256KB-chunk containers
                val fullChunks = if (remainingDiskBytes > 5L + gcmTagBytes) {
                    (remainingDiskBytes - 1L) / fullChunkDiskBytes
                } else {
                    0L
                }
                val lastChunkOffset = dataStartOffset + fullChunks * fullChunkDiskBytes
                raf.seek(lastChunkOffset)
                val isFinalByte = raf.readByte().toInt()
                val lastCipherLen = raf.readInt()
                if (isFinalByte != 1 || lastCipherLen < gcmTagBytes ||
                    lastChunkOffset + 5L + lastCipherLen.toLong() != fileLen
                ) {
                    throw IllegalStateException("Container layout is not seekable; falling back to extraction")
                }

                val lastPlainLen = (lastCipherLen - gcmTagBytes).toLong().coerceAtLeast(0L)
                val plaintextSize = fullChunks * CHUNK_SIZE.toLong() + lastPlainLen
                val chunkCount = (fullChunks + 1L).toInt()

                LockedContainerStreamSession(
                    sessionId = UUID.randomUUID().toString(),
                    lockedFile = lockedFile,
                    originalName = originalName,
                    isDirectory = false,
                    key = key,
                    baseNonce = header.baseNonce,
                    dataStartOffset = dataStartOffset,
                    plaintextSize = plaintextSize,
                    chunkCount = chunkCount,
                    chunkSize = CHUNK_SIZE
                )
            }
        }
    }

    /**
     * Reads up to [length] decrypted bytes starting at [plaintextOffset] from [session] into [dest].
     * Uses an optional caller-owned LRU [chunkCache] (max 2 chunks) to avoid re-decrypting the
     * same 256 KB block across consecutive small reads.
     */
    fun readDecryptedRange(
        session: LockedContainerStreamSession,
        raf: RandomAccessFile,
        plaintextOffset: Long,
        dest: ByteArray,
        destOffset: Int,
        length: Int,
        chunkCache: LinkedHashMap<Int, ByteArray>? = null
    ): Int {
        if (length <= 0 || plaintextOffset >= session.plaintextSize) return 0
        val gcmTagBytes = GCM_TAG_BITS / 8
        val fullChunkDiskBytes = 5L + session.chunkSize.toLong() + gcmTagBytes.toLong()

        var totalCopied = 0
        var cursor = session.entryBaseOffset + plaintextOffset
        val maxReadable = kotlin.math.min(length.toLong(), session.plaintextSize - plaintextOffset).toInt()
        val aadPrefix = if (session.containerVersion == FORMAT_VERSION_V2.toInt()) "OFLK2:DATA" else "OFLK:DATA"

        while (totalCopied < maxReadable) {
            val zeroBasedChunk = (cursor / session.chunkSize.toLong()).toInt()
            val chunkIndex = zeroBasedChunk + 1
            val offsetInChunk = (cursor % session.chunkSize.toLong()).toInt()

            val plainChunk = chunkCache?.get(chunkIndex) ?: run {
                val diskOffset = session.dataStartOffset + zeroBasedChunk.toLong() * fullChunkDiskBytes
                raf.seek(diskOffset)
                val isFinalByte = raf.readByte().toInt()
                if (isFinalByte != 0 && isFinalByte != 1) {
                    throw IllegalStateException("Corrupted encrypted chunk marker at chunk $chunkIndex")
                }
                val isFinal = isFinalByte == 1
                val cipherLen = raf.readInt()
                if (cipherLen < gcmTagBytes || cipherLen > session.chunkSize + 1024) {
                    throw IllegalStateException("Corrupted encrypted chunk length at chunk $chunkIndex")
                }
                val cipherBytes = ByteArray(cipherLen)
                raf.readFully(cipherBytes)
                val decrypted = try {
                    gcmDecryptChunk(
                        key = session.key,
                        nonce = deriveChunkNonce(session.baseNonce, chunkIndex),
                        aad = "$aadPrefix:$chunkIndex:${if (isFinal) 1 else 0}".toByteArray(Charsets.UTF_8),
                        cipherBytes = cipherBytes
                    )
                } catch (_: AEADBadTagException) {
                    throw WrongPasswordException("Chunk $chunkIndex integrity verification failed")
                }
                if (chunkCache != null) {
                    if (chunkCache.size >= 2) {
                        val eldestKey = chunkCache.entries.firstOrNull()?.key
                        if (eldestKey != null) {
                            chunkCache.remove(eldestKey)?.fill(0)
                        }
                    }
                    chunkCache[chunkIndex] = decrypted
                }
                decrypted
            }

            if (offsetInChunk >= plainChunk.size) break
            val toCopy = kotlin.math.min(maxReadable - totalCopied, plainChunk.size - offsetInChunk)
            System.arraycopy(plainChunk, offsetInChunk, dest, destOffset + totalCopied, toCopy)
            totalCopied += toCopy
            cursor += toCopy.toLong()
        }
        return totalCopied
    }

    /**
     * Deletes any temporary decrypted PDFs and unlocked `.oflock` previews under [cacheDir].
     */
    fun cleanupTempUnlockedFiles(cacheDir: File) {
        runCatching { File(cacheDir, "pdf_unlocked").deleteRecursively() }
        runCatching { File(cacheDir, "oflock_unlocked").deleteRecursively() }
        runCatching { File(cacheDir, "protected_cache").deleteRecursively() }
        runCatching {
            cacheDir.listFiles()?.forEach { child ->
                if (child.name.startsWith("oflock_dir_") || child.name.startsWith("oflock_rekey_")) {
                    child.deleteRecursively()
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Internal AES-256-GCM Chunked Container Implementation
    // -------------------------------------------------------------------------

    private suspend fun encryptFileToContainer(
        payloadFile: File,
        originalName: String,
        isDirectory: Boolean,
        password: String,
        outputFile: File,
        onBytesProcessed: ((bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ) {
        val totalPayloadBytes = payloadFile.length().coerceAtLeast(0L)
        onBytesProcessed?.invoke(0L, totalPayloadBytes)
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val baseNonce = ByteArray(NONCE_BYTES).also { rng.nextBytes(it) }
        val key = deriveAesKey(password, salt, PBKDF2_ITERATIONS)

        DataOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { dos ->
            // Write unencrypted header
            dos.write(MAGIC)
            dos.writeByte(FORMAT_VERSION.toInt())
            dos.writeByte(if (isDirectory) FLAG_DIRECTORY.toInt() else 0)
            dos.writeInt(PBKDF2_ITERATIONS)
            dos.write(salt)
            dos.write(baseNonce)

            // Chunk 0: encrypted metadata
            val metaPlain = ByteArrayOutputStream().apply {
                DataOutputStream(this).use { metaOut ->
                    val nameBytes = originalName.toByteArray(Charsets.UTF_8)
                    metaOut.writeInt(nameBytes.size)
                    metaOut.write(nameBytes)
                    metaOut.writeBoolean(isDirectory)
                }
            }.toByteArray()
            val metaCipher = gcmEncryptChunk(
                key = key,
                nonce = deriveChunkNonce(baseNonce, 0),
                aad = "OFLK:META:0".toByteArray(Charsets.UTF_8),
                plain = metaPlain,
                length = metaPlain.size
            )
            dos.writeInt(metaCipher.size)
            dos.write(metaCipher)

            // Data chunks: 1..N
            val buffer = ByteArray(CHUNK_SIZE)
            var chunkIndex = 1
            BufferedInputStream(FileInputStream(payloadFile)).use { input ->
                var currentRead = readFullChunk(input, buffer)
                if (currentRead == 0) {
                    // Empty file: write 1 empty final chunk
                    val emptyCipher = gcmEncryptChunk(
                        key = key,
                        nonce = deriveChunkNonce(baseNonce, chunkIndex),
                        aad = "OFLK:DATA:$chunkIndex:1".toByteArray(Charsets.UTF_8),
                        plain = buffer,
                        length = 0
                    )
                    dos.writeByte(1)
                    dos.writeInt(emptyCipher.size)
                    dos.write(emptyCipher)
                } else {
                    val nextBuffer = ByteArray(CHUNK_SIZE)
                    var processedBytes = 0L
                    while (currentRead > 0) {
                        coroutineContext.ensureActive()
                        val nextRead = readFullChunk(input, nextBuffer)
                        val isFinal = nextRead == 0
                        val cipherChunk = gcmEncryptChunk(
                            key = key,
                            nonce = deriveChunkNonce(baseNonce, chunkIndex),
                            aad = "OFLK:DATA:$chunkIndex:${if (isFinal) 1 else 0}".toByteArray(Charsets.UTF_8),
                            plain = buffer,
                            length = currentRead
                        )
                        dos.writeByte(if (isFinal) 1 else 0)
                        dos.writeInt(cipherChunk.size)
                        dos.write(cipherChunk)
                        processedBytes += currentRead.toLong()
                        onBytesProcessed?.invoke(processedBytes.coerceAtMost(totalPayloadBytes), totalPayloadBytes)
                        chunkIndex++
                        if (nextRead > 0) {
                            System.arraycopy(nextBuffer, 0, buffer, 0, nextRead)
                        }
                        currentRead = nextRead
                    }
                }
            }
            dos.flush()
        }
    }

    private suspend fun decryptContainerToDestination(
        lockedFile: File,
        password: String,
        destinationParent: File,
        extractFolderIntoNamedSubdir: Boolean,
        onBytesProcessed: ((bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ): UnlockedTempResult {
        val rawTemp = File(destinationParent, ".oflk_dec_${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            val (originalName, isDirectory) = decryptContainerRawPayload(
                lockedFile = lockedFile,
                password = password,
                payloadOutFile = rawTemp,
                onBytesProcessed = onBytesProcessed
            )
            val safeName = sanitizeSingleSegmentName(originalName)
            val canonicalParent = destinationParent.canonicalFile
            val parentPrefix = canonicalParent.path.trimEnd(File.separatorChar) + File.separator
            return if (isDirectory) {
                val targetDir = if (extractFolderIntoNamedSubdir) {
                    resolveNonCollidingFile(canonicalParent, safeName)
                } else {
                    canonicalParent
                }
                if (targetDir.canonicalFile != canonicalParent && !targetDir.canonicalFile.path.startsWith(parentPrefix)) {
                    throw SecurityException("Blocked unsafe folder name in encrypted container")
                }
                targetDir.mkdirs()
                unzipFileSafely(rawTemp, targetDir)
                rawTemp.delete()
                UnlockedTempResult(
                    unlockedFile = targetDir,
                    originalName = safeName,
                    isDirectory = true
                )
            } else {
                val targetFile = resolveNonCollidingFile(canonicalParent, safeName)
                if (!targetFile.canonicalFile.path.startsWith(parentPrefix)) {
                    throw SecurityException("Blocked unsafe file name in encrypted container")
                }
                atomicReplace(rawTemp, targetFile)
                UnlockedTempResult(
                    unlockedFile = targetFile,
                    originalName = safeName,
                    isDirectory = false
                )
            }
        } catch (t: Throwable) {
            runCatching { rawTemp.delete() }
            throw t
        }
    }

    private suspend fun decryptContainerRawPayload(
        lockedFile: File,
        password: String,
        payloadOutFile: File,
        onBytesProcessed: ((bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ): Pair<String, Boolean> {
        val totalContainerBytes = lockedFile.length().coerceAtLeast(0L)
        onBytesProcessed?.invoke(0L, totalContainerBytes)
        DataInputStream(BufferedInputStream(FileInputStream(lockedFile))).use { dis ->
            val header = readHeader(dis)
            if (header.version == FORMAT_VERSION_V2.toInt()) {
                throw IllegalStateException("Multi-entry .oflock v2 container requires manifest unlock")
            }
            val key = deriveAesKey(password, header.salt, header.iterations)

            // Decrypt metadata chunk 0
            val metaLen = dis.readInt()
            if (metaLen <= 0 || metaLen > 1024 * 1024) {
                throw IllegalStateException("Corrupted encrypted container metadata")
            }
            val metaCipher = ByteArray(metaLen)
            dis.readFully(metaCipher)
            val metaPlain = try {
                gcmDecryptChunk(
                    key = key,
                    nonce = deriveChunkNonce(header.baseNonce, 0),
                    aad = "OFLK:META:0".toByteArray(Charsets.UTF_8),
                    cipherBytes = metaCipher
                )
            } catch (_: AEADBadTagException) {
                throw WrongPasswordException("Incorrect password")
            }

            val (originalName, isDirectory) = DataInputStream(ByteArrayInputStream(metaPlain)).use { metaIn ->
                val nameLen = metaIn.readInt()
                require(nameLen in 1..4096) { "Invalid metadata name length" }
                val nameBytes = ByteArray(nameLen)
                metaIn.readFully(nameBytes)
                val isDir = metaIn.readBoolean()
                String(nameBytes, Charsets.UTF_8) to isDir
            }

            // Decrypt data chunks
            BufferedOutputStream(FileOutputStream(payloadOutFile)).use { out ->
                var chunkIndex = 1
                var reachedFinal = false
                var processedContainerBytes = (4 + 1 + 1 + 4 + SALT_BYTES + NONCE_BYTES + 4 + metaLen).toLong()
                while (!reachedFinal) {
                    coroutineContext.ensureActive()
                    val isFinalByte = dis.readByte().toInt()
                    if (isFinalByte != 0 && isFinalByte != 1) {
                        throw IllegalStateException("Corrupted encrypted chunk marker")
                    }
                    val isFinal = isFinalByte == 1
                    val cipherLen = dis.readInt()
                    if (cipherLen < 16 || cipherLen > CHUNK_SIZE + 1024) {
                        throw IllegalStateException("Corrupted encrypted data chunk")
                    }
                    val cipherChunk = ByteArray(cipherLen)
                    dis.readFully(cipherChunk)
                    val plain = try {
                        gcmDecryptChunk(
                            key = key,
                            nonce = deriveChunkNonce(header.baseNonce, chunkIndex),
                            aad = "OFLK:DATA:$chunkIndex:${if (isFinal) 1 else 0}".toByteArray(Charsets.UTF_8),
                            cipherBytes = cipherChunk
                        )
                    } catch (_: AEADBadTagException) {
                        throw WrongPasswordException("Incorrect password or corrupted file")
                    }
                    if (plain.isNotEmpty()) {
                        out.write(plain)
                    }
                    processedContainerBytes += (cipherLen.toLong() + 5L)
                    onBytesProcessed?.invoke(
                        if (isFinal) totalContainerBytes else processedContainerBytes.coerceAtMost(totalContainerBytes),
                        totalContainerBytes
                    )
                    if (!isFinal && chunkIndex == Int.MAX_VALUE) {
                        throw IllegalStateException("Encrypted container exceeded maximum chunk limit")
                    }
                    chunkIndex++
                    reachedFinal = isFinal
                }
                // Reject unauthenticated trailing bytes appended after the final chunk
                if (dis.read() != -1) {
                    throw WrongPasswordException("Container integrity check failed (unexpected trailing data)")
                }
                out.flush()
                onBytesProcessed?.invoke(totalContainerBytes, totalContainerBytes)
            }
            return originalName to isDirectory
        }
    }

    private fun readHeader(dis: DataInputStream): LockedContainerHeader {
        val magic = ByteArray(4)
        dis.readFully(magic)
        if (!magic.contentEquals(MAGIC)) {
            throw IllegalArgumentException("Not a valid OpenFile encrypted container")
        }
        val version = dis.readByte().toInt()
        if (version != FORMAT_VERSION.toInt() && version != FORMAT_VERSION_V2.toInt()) {
            throw IllegalArgumentException("Unsupported encrypted container version: $version")
        }
        val flags = dis.readByte().toInt()
        val isDirectory = (flags and FLAG_DIRECTORY.toInt()) != 0
        val isMultiEntry = version == FORMAT_VERSION_V2.toInt() || (flags and FLAG_MULTI_ENTRY.toInt()) != 0
        val iterations = dis.readInt()
        require(iterations in 10_000..1_000_000) { "Invalid key derivation parameters" }
        val salt = ByteArray(SALT_BYTES)
        dis.readFully(salt)
        val baseNonce = ByteArray(NONCE_BYTES)
        dis.readFully(baseNonce)
        return LockedContainerHeader(
            version = version,
            isDirectory = isDirectory,
            iterations = iterations,
            salt = salt,
            baseNonce = baseNonce,
            isMultiEntry = isMultiEntry
        )
    }

    // ---- #46 In-place multi-file/folder `.oflock` v2 container engine ----

    private fun validateRelativeEntryPath(rawPath: String): String {
        val cleaned = rawPath.replace('\\', '/').trim('/')
        require(cleaned.isNotEmpty()) { "Empty entry path in encrypted container" }
        require('\u0000' !in cleaned) { "Invalid control character in entry path" }
        val segments = cleaned.split('/')
        require(segments.none { it.isEmpty() || it == "." || it == ".." }) {
            "Unsafe entry path in encrypted container: $rawPath"
        }
        return cleaned
    }

    private fun encodeManifestJson(entries: List<LockedContainerEntry>): ByteArray {
        val arr = org.json.JSONArray()
        for (entry in entries) {
            val obj = org.json.JSONObject()
            obj.put("p", validateRelativeEntryPath(entry.relativePath))
            obj.put("d", entry.isDirectory)
            obj.put("o", entry.plaintextOffset)
            obj.put("s", entry.plaintextSize)
            obj.put("m", entry.lastModifiedMs)
            arr.put(obj)
        }
        return arr.toString().toByteArray(Charsets.UTF_8)
    }

    private fun decodeManifestJson(plainBytes: ByteArray): List<LockedContainerEntry> {
        val arr = org.json.JSONArray(String(plainBytes, Charsets.UTF_8))
        val out = ArrayList<LockedContainerEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val rel = validateRelativeEntryPath(obj.getString("p"))
            val isDir = obj.optBoolean("d", false)
            val offset = obj.optLong("o", 0L)
            val size = obj.optLong("s", 0L)
            val mod = obj.optLong("m", 0L)
            require(offset >= 0L && size >= 0L) { "Invalid entry bounds in container manifest" }
            out.add(LockedContainerEntry(rel, isDir, offset, size, mod))
        }
        return out
    }

    /**
     * Encrypts one or more local files/folders into a single seekable `.oflock` v2 container
     * stored in-place without dumping temporary zip archives or decrypted caches (#46).
     */
    suspend fun createMultiEntryContainer(
        sources: List<File>,
        outputFile: File,
        password: String,
        iterations: Int = PBKDF2_ITERATIONS,
        onBytesProcessed: ((processedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(password.isNotEmpty()) { "Password cannot be empty" }
            require(sources.isNotEmpty()) { "Select at least one file or folder" }
            val parent = outputFile.parentFile ?: throw IllegalStateException("Cannot resolve parent directory")
            if (!parent.exists()) parent.mkdirs()

            // Collect entries & precompute sequential offsets so manifest lives at chunk 0 (O(1) browse & seek).
            val collectedFiles = mutableListOf<Pair<LockedContainerEntry, File?>>()
            var cursorOffset = 0L

            fun walk(file: File, relPath: String) {
                if (java.nio.file.Files.isSymbolicLink(file.toPath())) return
                val safeRel = validateRelativeEntryPath(relPath)
                if (file.isDirectory) {
                    collectedFiles.add(
                        LockedContainerEntry(safeRel, true, 0L, 0L, file.lastModified()) to null
                    )
                    val children = file.listFiles()?.sortedBy { it.name.lowercase() }.orEmpty()
                    for (child in children) {
                        walk(child, "$safeRel/${child.name}")
                    }
                } else if (file.isFile) {
                    val len = file.length()
                    collectedFiles.add(
                        LockedContainerEntry(safeRel, false, cursorOffset, len, file.lastModified()) to file
                    )
                    cursorOffset += len
                }
            }

            for (src in sources.sortedBy { it.name.lowercase() }) {
                coroutineContext.ensureActive()
                require(src.exists()) { "Source not found: ${src.name}" }
                walk(src, sanitizeSingleSegmentName(src.name))
            }

            val entries = collectedFiles.map { it.first }
            val totalPlainBytes = cursorOffset
            val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
            val baseNonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
            val key = deriveAesKey(password, salt, iterations)
            val tempOut = File(parent, ".${outputFile.name}.${UUID.randomUUID().toString().take(6)}.tmp")

            try {
                DataOutputStream(BufferedOutputStream(FileOutputStream(tempOut))).use { dos ->
                    dos.write(MAGIC)
                    dos.writeByte(FORMAT_VERSION_V2.toInt())
                    dos.writeByte(FLAG_MULTI_ENTRY.toInt())
                    dos.writeInt(iterations)
                    dos.write(salt)
                    dos.write(baseNonce)

                    val manifestPlain = encodeManifestJson(entries)
                    val manifestCipher = gcmEncryptChunk(
                        key = key,
                        nonce = deriveChunkNonce(baseNonce, 0),
                        aad = "OFLK2:META:0".toByteArray(Charsets.UTF_8),
                        plain = manifestPlain,
                        length = manifestPlain.size
                    )
                    dos.writeInt(manifestCipher.size)
                    dos.write(manifestCipher)

                    val chunkBuf = ByteArray(CHUNK_SIZE)
                    var chunkFill = 0
                    var chunkIndex = 1
                    var writtenPlain = 0L

                    fun flushChunk(isFinal: Boolean) {
                        val plainSlice = if (chunkFill == chunkBuf.size) chunkBuf else chunkBuf.copyOf(chunkFill)
                        val cipher = gcmEncryptChunk(
                            key = key,
                            nonce = deriveChunkNonce(baseNonce, chunkIndex),
                            aad = "OFLK2:DATA:$chunkIndex:${if (isFinal) 1 else 0}".toByteArray(Charsets.UTF_8),
                            plain = plainSlice,
                            length = plainSlice.size
                        )
                        dos.writeByte(if (isFinal) 1 else 0)
                        dos.writeInt(cipher.size)
                        dos.write(cipher)
                        chunkIndex++
                        chunkFill = 0
                    }

                    for ((entry, diskFile) in collectedFiles) {
                        coroutineContext.ensureActive()
                        if (diskFile == null) continue
                        var entryRead = 0L
                        FileInputStream(diskFile).use { fis ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val space = CHUNK_SIZE - chunkFill
                                val n = fis.read(chunkBuf, chunkFill, space)
                                if (n <= 0) break
                                chunkFill += n
                                entryRead += n.toLong()
                                writtenPlain += n.toLong()
                                if (chunkFill == CHUNK_SIZE && writtenPlain < totalPlainBytes) {
                                    flushChunk(isFinal = false)
                                }
                            }
                        }
                        if (entryRead != entry.plaintextSize) {
                            throw IllegalStateException("File size changed during encryption: ${entry.relativePath}")
                        }
                        onBytesProcessed?.invoke(writtenPlain, totalPlainBytes)
                    }
                    // Always emit a single final authenticated chunk (supports empty files/folders-only containers).
                    flushChunk(isFinal = true)
                    dos.flush()
                }
                atomicReplace(tempOut, outputFile)
                outputFile
            } catch (t: Throwable) {
                runCatching { tempOut.delete() }
                throw t
            } finally {
                runCatching { key.encoded.fill(0) }
                runCatching { baseNonce.fill(0) }
            }
        }
    }

    /**
     * Unlocks and validates the encrypted manifest of an `.oflock` v2 container in RAM
     * without extracting any entry to disk (#46).
     */
    suspend fun openMultiEntryManifest(
        lockedFile: File,
        password: String
    ): Result<LockedContainerManifestSession> = withContext(Dispatchers.IO) {
        runCatching {
            require(lockedFile.exists() && lockedFile.isFile) { "Locked container not found" }
            val fileLen = lockedFile.length()
            RandomAccessFile(lockedFile, "r").use { raf ->
                val headerBytes = ByteArray(4 + 1 + 1 + 4 + SALT_BYTES + NONCE_BYTES)
                raf.readFully(headerBytes)
                val header = DataInputStream(ByteArrayInputStream(headerBytes)).use { readHeader(it) }
                if (header.version != FORMAT_VERSION_V2.toInt()) {
                    throw IllegalStateException("Not a multi-entry .oflock v2 container")
                }
                val key = deriveAesKey(password, header.salt, header.iterations)
                val metaLen = raf.readInt()
                if (metaLen <= 0 || metaLen > 16 * 1024 * 1024) {
                    throw IllegalStateException("Corrupted encrypted container manifest")
                }
                val metaCipher = ByteArray(metaLen)
                raf.readFully(metaCipher)
                val metaPlain = try {
                    gcmDecryptChunk(
                        key = key,
                        nonce = deriveChunkNonce(header.baseNonce, 0),
                        aad = "OFLK2:META:0".toByteArray(Charsets.UTF_8),
                        cipherBytes = metaCipher
                    )
                } catch (_: AEADBadTagException) {
                    throw WrongPasswordException("Incorrect password")
                }

                val entries = decodeManifestJson(metaPlain)
                val dataStartOffset = raf.filePointer
                val gcmTagBytes = GCM_TAG_BITS / 8
                val fullChunkDiskBytes = 5L + CHUNK_SIZE.toLong() + gcmTagBytes.toLong()
                val remainingDiskBytes = (fileLen - dataStartOffset).coerceAtLeast(0L)
                val fullChunks = if (remainingDiskBytes > 5L + gcmTagBytes) {
                    (remainingDiskBytes - 1L) / fullChunkDiskBytes
                } else 0L
                val lastChunkOffset = dataStartOffset + fullChunks * fullChunkDiskBytes
                raf.seek(lastChunkOffset)
                val isFinalByte = raf.readByte().toInt()
                val lastCipherLen = raf.readInt()
                if (isFinalByte != 1 || lastCipherLen < gcmTagBytes ||
                    lastChunkOffset + 5L + lastCipherLen.toLong() != fileLen
                ) {
                    throw IllegalStateException("Corrupted encrypted container layout")
                }
                val lastPlainLen = (lastCipherLen - gcmTagBytes).toLong().coerceAtLeast(0L)
                val totalPlaintextSize = fullChunks * CHUNK_SIZE.toLong() + lastPlainLen
                entries.forEach { e ->
                    if (!e.isDirectory) {
                        require(e.plaintextOffset + e.plaintextSize <= totalPlaintextSize) {
                            "Container manifest entry exceeds payload bounds: ${e.relativePath}"
                        }
                    }
                }
                LockedContainerManifestSession(
                    sessionId = UUID.randomUUID().toString(),
                    lockedFile = lockedFile,
                    containerName = lockedFile.name,
                    entries = entries,
                    key = key,
                    baseNonce = header.baseNonce,
                    dataStartOffset = dataStartOffset,
                    totalPlaintextSize = totalPlaintextSize,
                    chunkCount = (fullChunks + 1L).toInt(),
                    chunkSize = CHUNK_SIZE
                )
            }
        }
    }

    /**
     * Opens a zero-copy byte-range streaming session for a single file entry inside a v2 container (#46).
     */
    fun openEntryStreamingSession(
        manifestSession: LockedContainerManifestSession,
        entry: LockedContainerEntry
    ): LockedContainerStreamSession {
        require(!entry.isDirectory) { "Cannot stream a directory entry" }
        require(entry.plaintextOffset >= 0L && entry.plaintextOffset + entry.plaintextSize <= manifestSession.totalPlaintextSize) {
            "Entry bounds exceed container size"
        }
        return LockedContainerStreamSession(
            sessionId = UUID.randomUUID().toString(),
            lockedFile = manifestSession.lockedFile,
            originalName = sanitizeSingleSegmentName(entry.displayName),
            isDirectory = false,
            key = SecretKeySpec(manifestSession.key.encoded.copyOf(), "AES"),
            baseNonce = manifestSession.baseNonce.copyOf(),
            dataStartOffset = manifestSession.dataStartOffset,
            plaintextSize = entry.plaintextSize,
            chunkCount = manifestSession.chunkCount,
            chunkSize = manifestSession.chunkSize,
            containerVersion = FORMAT_VERSION_V2.toInt(),
            entryBaseOffset = entry.plaintextOffset,
            containerPlaintextSize = manifestSession.totalPlaintextSize
        )
    }

    /**
     * Selectively decrypts a single file, selected batch, or all entries from a v2 container into [destDir] (#46).
     * Reuses canonical Zip-Slip path validation and never writes unselected entries to disk.
     */
    suspend fun extractManifestEntries(
        manifestSession: LockedContainerManifestSession,
        entries: List<LockedContainerEntry>,
        destDir: File,
        conflictResolution: com.example.core.model.ConflictResolution = com.example.core.model.ConflictResolution.KEEP_BOTH,
        onProgress: ((current: Int, total: Int, name: String) -> Unit)? = null
    ): Result<List<File>> = extractManifestEntriesDetailed(
        manifestSession = manifestSession,
        entries = entries,
        destDir = destDir,
        conflictResolution = conflictResolution,
        onProgress = onProgress
    ).map { it.extractedFiles }

    /**
     * Detailed selective extraction returning created and skipped counts, validating directory
     * creation, respecting cancellation, and never writing unselected entries to disk (#46).
     */
    suspend fun extractManifestEntriesDetailed(
        manifestSession: LockedContainerManifestSession,
        entries: List<LockedContainerEntry>,
        destDir: File,
        conflictResolution: com.example.core.model.ConflictResolution = com.example.core.model.ConflictResolution.KEEP_BOTH,
        onProgress: ((current: Int, total: Int, name: String) -> Unit)? = null,
        onBytesProcessed: ((doneBytes: Long, totalBytes: Long) -> Unit)? = null
    ): Result<ManifestExtractionResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (!destDir.exists() && !destDir.mkdirs()) {
                throw java.io.IOException("Cannot create destination folder: ${destDir.absolutePath}")
            }
            if (!destDir.isDirectory || !destDir.canWrite()) {
                throw java.io.IOException("Destination folder is not writable: ${destDir.absolutePath}")
            }
            val extracted = mutableListOf<File>()
            var skippedCount = 0
            val total = entries.size
            val totalBytes = entries.sumOf { if (it.isDirectory) 0L else it.plaintextSize }
            var doneBytes = 0L
            val chunkCache = LinkedHashMap<Int, ByteArray>(4, 0.75f, true)
            try {
                RandomAccessFile(manifestSession.lockedFile, "r").use { raf ->
                    for ((idx, entry) in entries.withIndex()) {
                        coroutineContext.ensureActive()
                        onProgress?.invoke(idx + 1, total, entry.displayName)
                        val safeRel = validateRelativeEntryPath(entry.relativePath)
                        val rawTarget = com.example.core.archive.ArchiveEngine.validateSafeTargetFile(destDir, safeRel)
                        if (entry.isDirectory) {
                            if (!rawTarget.exists() && !rawTarget.mkdirs()) {
                                throw java.io.IOException("Cannot create folder: ${rawTarget.absolutePath}")
                            }
                            extracted.add(rawTarget)
                            continue
                        }
                        rawTarget.parentFile?.let { parent ->
                            if (!parent.exists() && !parent.mkdirs()) {
                                throw java.io.IOException("Cannot create folder: ${parent.absolutePath}")
                            }
                        }
                        val targetFile = when {
                            !rawTarget.exists() -> rawTarget
                            conflictResolution == com.example.core.model.ConflictResolution.SKIP -> {
                                skippedCount++
                                doneBytes += entry.plaintextSize
                                onBytesProcessed?.invoke(doneBytes, totalBytes)
                                continue
                            }
                            conflictResolution == com.example.core.model.ConflictResolution.OVERWRITE -> rawTarget
                            else -> resolveNonCollidingFile(rawTarget.parentFile ?: destDir, rawTarget.name)
                        }
                        val tempFile = if (targetFile.exists() && conflictResolution == com.example.core.model.ConflictResolution.OVERWRITE) {
                            File(targetFile.parentFile ?: destDir, ".${targetFile.name}.${UUID.randomUUID().toString().take(6)}.tmp")
                        } else targetFile

                        val entryStream = LockedContainerStreamSession(
                            sessionId = "extract",
                            lockedFile = manifestSession.lockedFile,
                            originalName = entry.displayName,
                            isDirectory = false,
                            key = manifestSession.key,
                            baseNonce = manifestSession.baseNonce,
                            dataStartOffset = manifestSession.dataStartOffset,
                            plaintextSize = entry.plaintextSize,
                            chunkCount = manifestSession.chunkCount,
                            chunkSize = manifestSession.chunkSize,
                            containerVersion = FORMAT_VERSION_V2.toInt(),
                            entryBaseOffset = entry.plaintextOffset,
                            containerPlaintextSize = manifestSession.totalPlaintextSize
                        )
                        try {
                            BufferedOutputStream(FileOutputStream(tempFile)).use { bos ->
                                val buf = ByteArray(64 * 1024)
                                var offset = 0L
                                while (offset < entry.plaintextSize) {
                                    coroutineContext.ensureActive()
                                    val read = readDecryptedRange(
                                        session = entryStream,
                                        raf = raf,
                                        plaintextOffset = offset,
                                        dest = buf,
                                        destOffset = 0,
                                        length = buf.size,
                                        chunkCache = chunkCache
                                    )
                                    if (read <= 0) break
                                    bos.write(buf, 0, read)
                                    offset += read.toLong()
                                    doneBytes += read.toLong()
                                    onBytesProcessed?.invoke(doneBytes, totalBytes)
                                }
                                bos.flush()
                            }
                            if (tempFile != targetFile) {
                                atomicReplace(tempFile, targetFile)
                            }
                            if (entry.lastModifiedMs > 0L) {
                                runCatching { targetFile.setLastModified(entry.lastModifiedMs) }
                            }
                            extracted.add(targetFile)
                        } catch (t: Throwable) {
                            runCatching { tempFile.delete() }
                            throw t
                        }
                    }
                }
            } finally {
                chunkCache.values.forEach { it.fill(0) }
                chunkCache.clear()
            }
            ManifestExtractionResult(
                extractedFiles = extracted,
                createdCount = extracted.size,
                skippedCount = skippedCount
            )
        }
    }

    private suspend fun rekeyV2Container(
        source: File,
        currentPassword: String,
        newPassword: String,
        outputFile: File,
        onBytesProcessed: ((bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ) {
        val session = openMultiEntryManifest(source, currentPassword).getOrThrow()
        val newSalt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val newNonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        val header = inspectLockedContainer(source)
        val iterations = header?.iterations ?: PBKDF2_ITERATIONS
        val newKey = deriveAesKey(newPassword, newSalt, iterations)
        val chunkCache = LinkedHashMap<Int, ByteArray>(4, 0.75f, true)
        try {
            val wholeStream = LockedContainerStreamSession(
                sessionId = "rekey",
                lockedFile = source,
                originalName = source.name,
                isDirectory = false,
                key = session.key,
                baseNonce = session.baseNonce,
                dataStartOffset = session.dataStartOffset,
                plaintextSize = session.totalPlaintextSize,
                chunkCount = session.chunkCount,
                chunkSize = session.chunkSize,
                containerVersion = FORMAT_VERSION_V2.toInt(),
                entryBaseOffset = 0L,
                containerPlaintextSize = session.totalPlaintextSize
            )
            DataOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { dos ->
                dos.write(MAGIC)
                dos.writeByte(FORMAT_VERSION_V2.toInt())
                dos.writeByte(FLAG_MULTI_ENTRY.toInt())
                dos.writeInt(iterations)
                dos.write(newSalt)
                dos.write(newNonce)
                val manifestPlain = encodeManifestJson(session.entries)
                val manifestCipher = gcmEncryptChunk(
                    key = newKey,
                    nonce = deriveChunkNonce(newNonce, 0),
                    aad = "OFLK2:META:0".toByteArray(Charsets.UTF_8),
                    plain = manifestPlain,
                    length = manifestPlain.size
                )
                dos.writeInt(manifestCipher.size)
                dos.write(manifestCipher)
                RandomAccessFile(source, "r").use { raf ->
                    var offset = 0L
                    var chunkIndex = 1
                    val buf = ByteArray(CHUNK_SIZE)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = readDecryptedRange(
                            session = wholeStream,
                            raf = raf,
                            plaintextOffset = offset,
                            dest = buf,
                            destOffset = 0,
                            length = CHUNK_SIZE,
                            chunkCache = chunkCache
                        )
                        offset += read.coerceAtLeast(0).toLong()
                        onBytesProcessed?.invoke(offset, session.totalPlaintextSize)
                        val isFinal = offset >= session.totalPlaintextSize
                        val plainSlice = if (read == buf.size) buf else buf.copyOf(read.coerceAtLeast(0))
                        val cipher = gcmEncryptChunk(
                            key = newKey,
                            nonce = deriveChunkNonce(newNonce, chunkIndex),
                            aad = "OFLK2:DATA:$chunkIndex:${if (isFinal) 1 else 0}".toByteArray(Charsets.UTF_8),
                            plain = plainSlice,
                            length = plainSlice.size
                        )
                        dos.writeByte(if (isFinal) 1 else 0)
                        dos.writeInt(cipher.size)
                        dos.write(cipher)
                        chunkIndex++
                        if (isFinal) break
                    }
                }
                dos.flush()
            }
        } finally {
            chunkCache.values.forEach { it.fill(0) }
            chunkCache.clear()
            runCatching { newKey.encoded.fill(0) }
            runCatching { newNonce.fill(0) }
            runCatching { session.key.encoded.fill(0) }
            runCatching { session.baseNonce.fill(0) }
        }
    }

    private fun deriveAesKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun deriveChunkNonce(baseNonce: ByteArray, chunkIndex: Int): ByteArray {
        val nonce = baseNonce.copyOf()
        val idxBytes = ByteBuffer.allocate(4).putInt(chunkIndex).array()
        for (i in 0 until 4) {
            nonce[NONCE_BYTES - 4 + i] = (nonce[NONCE_BYTES - 4 + i].toInt() xor idxBytes[i].toInt()).toByte()
        }
        return nonce
    }

    private fun gcmEncryptChunk(
        key: SecretKeySpec,
        nonce: ByteArray,
        aad: ByteArray,
        plain: ByteArray,
        length: Int
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(plain, 0, length)
    }

    private fun gcmDecryptChunk(
        key: SecretKeySpec,
        nonce: ByteArray,
        aad: ByteArray,
        cipherBytes: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(cipherBytes)
    }

    private fun readFullChunk(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val r = input.read(buffer, total, buffer.size - total)
            if (r < 0) break
            total += r
        }
        return total
    }

    private suspend fun zipDirectoryToFile(sourceDir: File, outZip: File) {
        val outCanonical = runCatching { outZip.canonicalPath }.getOrDefault(outZip.absolutePath)
        val visitedDirs = HashSet<String>()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outZip))).use { zos ->
            suspend fun addRec(current: File, relPath: String) {
                coroutineContext.ensureActive()
                val curCanonical = runCatching { current.canonicalPath }.getOrDefault(current.absolutePath)
                if (curCanonical == outCanonical) return
                if (current.isDirectory) {
                    if (!visitedDirs.add(curCanonical)) return // Prevent symlink directory loops
                    val children = current.listFiles().orEmpty()
                    if (relPath.isNotEmpty()) {
                        zos.putNextEntry(ZipEntry("$relPath/"))
                        zos.closeEntry()
                    }
                    for (child in children) {
                        if (isSymbolicLinkFile(child)) continue
                        val nextRel = if (relPath.isEmpty()) child.name else "$relPath/${child.name}"
                        addRec(child, nextRel)
                    }
                } else {
                    zos.putNextEntry(ZipEntry(relPath))
                    FileInputStream(current).buffered().use { it.copyTo(zos, 64 * 1024) }
                    zos.closeEntry()
                }
            }
            addRec(sourceDir, "")
        }
    }

    private fun isSymbolicLinkFile(file: File): Boolean {
        return runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                java.nio.file.Files.isSymbolicLink(file.toPath())
            } else {
                val parentCanonical = file.parentFile?.canonicalFile ?: return@runCatching false
                File(parentCanonical, file.name).canonicalFile != File(parentCanonical, file.name)
            }
        }.getOrDefault(false)
    }

    private suspend fun unzipFileSafely(zipFile: File, targetDir: File) {
        val maxEntries = ArchiveEngine.MAX_EXTRACT_ENTRIES
        val maxBytes = 16L * 1024L * 1024L * 1024L
        var entryCount = 0
        var totalWritten = 0L
        val buffer = ByteArray(64 * 1024)
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                coroutineContext.ensureActive()
                entryCount++
                if (entryCount > maxEntries) {
                    throw SecurityException("Unlock aborted: container exceeded maximum entry count ($maxEntries).")
                }
                val safeTarget = ArchiveEngine.validateSafeTargetFile(targetDir, entry.name)
                if (entry.isDirectory) {
                    safeTarget.mkdirs()
                } else {
                    safeTarget.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(safeTarget)).use { out ->
                        var r = zis.read(buffer)
                        while (r > 0) {
                            coroutineContext.ensureActive()
                            totalWritten += r
                            if (totalWritten > maxBytes) {
                                throw SecurityException("Unlock aborted: container exceeded maximum safe uncompressed size.")
                            }
                            out.write(buffer, 0, r)
                            r = zis.read(buffer)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    internal fun sanitizeSingleSegmentName(raw: String): String {
        val cleaned = raw
            .replace('\u0000', '_')
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()
            .filter { ch -> ch >= ' ' && ch != '\u007F' }
        return if (cleaned.isBlank() || cleaned == "." || cleaned == ".." || cleaned.all { it == '.' }) {
            "unlocked_item"
        } else {
            cleaned.take(200)
        }
    }

    internal fun resolveNonCollidingFile(parentDir: File, desiredName: String): File {
        var candidate = File(parentDir, desiredName)
        if (!candidate.exists()) return candidate
        val dotIndex = desiredName.lastIndexOf('.')
        val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
        val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parentDir, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun atomicReplace(sourceTemp: File, destination: File) {
        if (isSymbolicLinkFile(destination)) {
            throw SecurityException("Refusing to overwrite symbolic link destination: ${destination.name}")
        }
        if (destination.exists()) {
            val backup = File(destination.parentFile, ".${destination.name}.bak_${UUID.randomUUID().toString().replace("-", "").take(12)}")
            val movedOld = destination.renameTo(backup)
            if (sourceTemp.renameTo(destination)) {
                if (movedOld) runCatching { backup.delete() }
                return
            }
            // Fallback copy if rename across mount/filesystem fails
            try {
                FileInputStream(sourceTemp).use { input ->
                    FileOutputStream(destination).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
                sourceTemp.delete()
                if (movedOld) runCatching { backup.delete() }
            } catch (t: Throwable) {
                if (movedOld && backup.exists()) {
                    runCatching { backup.renameTo(destination) }
                }
                throw t
            }
        } else {
            if (!sourceTemp.renameTo(destination)) {
                FileInputStream(sourceTemp).use { input ->
                    FileOutputStream(destination).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
                sourceTemp.delete()
            }
        }
    }
}
