package com.example.core.media

import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Aggregated file count and byte total for a single category inside a folder (#27). */
data class FolderCategoryStat(
    val label: String,
    val count: Int,
    val bytes: Long
) {
    fun sharePercent(totalBytes: Long): Int =
        if (totalBytes <= 0L) 0 else ((bytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
}

/** Rich folder analytics rendered inside File Properties for directories (#27 follow-up). */
data class FolderDetails(
    val directFiles: Int,
    val directSubfolders: Int,
    val recursiveFiles: Int,
    val recursiveSubfolders: Int,
    val hiddenItems: Int,
    val totalSizeBytes: Long,
    val categoryBreakdown: List<FolderCategoryStat>,
    val largestFileName: String?,
    val largestFileSizeBytes: Long,
    val newestModifiedEpochMs: Long,
    val oldestModifiedEpochMs: Long,
    val truncated: Boolean
) {
    fun formatSummary(folderName: String): String = buildString {
        appendLine("Folder: $folderName")
        appendLine("Direct: $directFiles files, $directSubfolders subfolders")
        appendLine("Total (recursive): $recursiveFiles files, $recursiveSubfolders subfolders")
        if (hiddenItems > 0) appendLine("Hidden items: $hiddenItems")
        appendLine("Total size: ${formatBytes(totalSizeBytes)}")
        if (categoryBreakdown.isNotEmpty()) {
            appendLine("Breakdown:")
            categoryBreakdown.forEach { stat ->
                appendLine("  - ${stat.label}: ${stat.count} (${formatBytes(stat.bytes)}, ${stat.sharePercent(totalSizeBytes)}%)")
            }
        }
        if (largestFileName != null) {
            appendLine("Largest file: $largestFileName (${formatBytes(largestFileSizeBytes)})")
        }
        if (newestModifiedEpochMs > 0L) {
            appendLine("Newest modified: ${formatTimestamp(newestModifiedEpochMs)}")
        }
        if (oldestModifiedEpochMs > 0L) {
            appendLine("Oldest modified: ${formatTimestamp(oldestModifiedEpochMs)}")
        }
        if (truncated) {
            appendLine("Note: Scan capped at safety limit.")
        }
    }.trimEnd()

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }

        fun formatTimestamp(epochMs: Long): String {
            if (epochMs <= 0L) return "Unknown"
            return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
        }
    }
}

/**
 * Non-blocking, cancellable, symlink-safe recursive folder analyzer for the Properties sheet (#27).
 *
 * Security & stability guards:
 * - Never follows symbolic links (prevents escaping storage root and symlink loops).
 * - Tracks visited canonical directory paths as a second cycle guard.
 * - Caps total visited entries ([maxEntries]) and recursion depth ([maxDepth]).
 * - Cooperatively checks coroutine cancellation during traversal.
 */
object FolderDetailsEngine {

    const val DEFAULT_MAX_ENTRIES = 50_000
    const val DEFAULT_MAX_DEPTH = 32

    fun localDirectoryFor(file: FileReference): File? {
        if (!file.isDirectory) return null
        val backing = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
        val candidate = when {
            backing != null -> File(backing)
            file.providerType == ProviderType.LOCAL && !file.uriOrPath.startsWith("content://") -> File(file.uriOrPath)
            else -> return null
        }
        return candidate.takeIf { it.exists() && it.isDirectory && !isSymbolicLink(it) }
    }

    suspend fun analyze(
        rootDir: File,
        maxEntries: Int = DEFAULT_MAX_ENTRIES,
        maxDepth: Int = DEFAULT_MAX_DEPTH
    ): FolderDetails = withContext(Dispatchers.IO) {
        if (!rootDir.exists() || !rootDir.isDirectory || isSymbolicLink(rootDir)) {
            return@withContext FolderDetails(
                directFiles = 0,
                directSubfolders = 0,
                recursiveFiles = 0,
                recursiveSubfolders = 0,
                hiddenItems = 0,
                totalSizeBytes = 0L,
                categoryBreakdown = emptyList(),
                largestFileName = null,
                largestFileSizeBytes = 0L,
                newestModifiedEpochMs = 0L,
                oldestModifiedEpochMs = 0L,
                truncated = false
            )
        }

        val visitedDirs = HashSet<String>()
        val stack = ArrayDeque<Pair<File, Int>>()
        val rootCanon = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        visitedDirs.add(rootCanon)
        stack.add(rootDir to 0)

        var directFiles = 0
        var directSubfolders = 0
        var recursiveFiles = 0
        var recursiveSubfolders = 0
        var hiddenItems = 0
        var totalSizeBytes = 0L
        var visitedEntries = 0
        var truncated = false

        var largestName: String? = null
        var largestBytes = 0L
        var newestMs = 0L
        var oldestMs = Long.MAX_VALUE

        val categoryCounts = LinkedHashMap<String, Int>()
        val categoryBytes = LinkedHashMap<String, Long>()

        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (dir, depth) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                visitedEntries++
                if (visitedEntries > maxEntries) {
                    truncated = true
                    break
                }
                if (visitedEntries % 256 == 0) {
                    currentCoroutineContext().ensureActive()
                }
                if (isSymbolicLink(child)) continue

                val isHidden = child.name.startsWith(".") || runCatching { child.isHidden }.getOrDefault(false)
                if (isHidden) hiddenItems++

                if (child.isDirectory) {
                    if (depth == 0) directSubfolders++
                    recursiveSubfolders++
                    if (depth + 1 <= maxDepth) {
                        val canon = runCatching { child.canonicalPath }.getOrNull()
                        if (canon != null && visitedDirs.add(canon)) {
                            stack.add(child to (depth + 1))
                        }
                    } else {
                        truncated = true
                    }
                } else if (child.isFile) {
                    if (depth == 0) directFiles++
                    recursiveFiles++
                    val len = child.length().coerceAtLeast(0L)
                    totalSizeBytes += len

                    val cat = classifyCategory(child.extension)
                    categoryCounts[cat] = (categoryCounts[cat] ?: 0) + 1
                    categoryBytes[cat] = (categoryBytes[cat] ?: 0L) + len

                    if (largestName == null || len > largestBytes) {
                        largestName = child.name
                        largestBytes = len
                    }
                    val mod = child.lastModified()
                    if (mod > 0L) {
                        if (mod > newestMs) newestMs = mod
                        if (mod < oldestMs) oldestMs = mod
                    }
                }
            }
            if (truncated && visitedEntries > maxEntries) break
        }

        val breakdown = categoryCounts.entries
            .map { (label, count) -> FolderCategoryStat(label, count, categoryBytes[label] ?: 0L) }
            .sortedByDescending { it.bytes }

        FolderDetails(
            directFiles = directFiles,
            directSubfolders = directSubfolders,
            recursiveFiles = recursiveFiles,
            recursiveSubfolders = recursiveSubfolders,
            hiddenItems = hiddenItems,
            totalSizeBytes = totalSizeBytes,
            categoryBreakdown = breakdown,
            largestFileName = largestName,
            largestFileSizeBytes = largestBytes,
            newestModifiedEpochMs = newestMs,
            oldestModifiedEpochMs = if (oldestMs == Long.MAX_VALUE) 0L else oldestMs,
            truncated = truncated
        )
    }

    fun classifyCategory(extension: String): String {
        val ext = extension.trim().lowercase(Locale.ROOT)
        return when {
            ext in FileCategory.IMAGES.extensions -> "Images"
            ext in FileCategory.VIDEOS.extensions -> "Videos"
            ext in FileCategory.AUDIO.extensions -> "Audio"
            ext in FileCategory.ARCHIVES.extensions -> "Archives"
            ext in FileCategory.DOCUMENTS.extensions -> "Documents"
            ext == "apk" || ext == "apks" || ext == "xapk" -> "APKs"
            else -> "Other"
        }
    }

    private fun isSymbolicLink(file: File): Boolean = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            Files.isSymbolicLink(file.toPath())
        } else {
            val parentCanon = file.parentFile?.canonicalFile ?: return@runCatching false
            File(parentCanon, file.name).canonicalFile != File(parentCanon, file.name)
        }
    }.getOrDefault(false)
}
