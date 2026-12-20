package com.example.core.filesystem

import com.example.core.model.FileReference
import com.example.core.model.isPathInsideHiddenDirectory

enum class RecentFilesFilter(val label: String) {
    ALL("All New"),
    OPENED("Opened"),
    TODAY("Today"),
    WEEK("7 Days"),
    MONTH("30 Days")
}

/**
 * Pure, deterministic filtering, deduplication, and ranking engine for the Recent & New Files view.
 */
object RecentFilesEngine {
    const val RECENT_WINDOW_DAYS: Long = 30L
    const val MAX_RECENT_ITEMS: Int = 300
    const val DAY_MS: Long = 24L * 60L * 60L * 1000L
    const val META_LAST_ACCESSED_AT = "recentLastAccessedAt"
    const val META_IS_OPENED = "recentIsOpened"

    /**
     * Returns true if a device-indexed file should be excluded from Recent / New Files.
     */
    private fun isSensitiveTempOrSystemPath(lowerPath: String, lowerName: String): Boolean {
        return lowerPath.contains("/android/data/") ||
            lowerPath.contains("/android/obb/") ||
            lowerPath.contains("/.openfile_trash/") ||
            lowerPath.contains("/.thumbnails/") ||
            lowerPath.contains("/oflock_unlocked/") ||
            lowerPath.contains("/pdf_unlocked/") ||
            lowerPath.contains("/protected_cache/") ||
            lowerName.startsWith(".trashed-") ||
            lowerName.startsWith(".pending-")
    }

    fun isExcludedFromDeviceRecent(ref: FileReference, showHidden: Boolean): Boolean {
        if (ref.isDirectory) return true
        val normalizedPath = ref.uriOrPath.replace('\\', '/')
        val lowerPath = normalizedPath.lowercase()
        val lowerName = ref.displayName.lowercase()

        // Always exclude internal app caches, unlocked temp folders, trash folders, and Android pending/trashed placeholders
        if (isSensitiveTempOrSystemPath(lowerPath, lowerName)) {
            return true
        }
        if (!showHidden && (ref.isHidden || ref.displayName.startsWith(".") || isPathInsideHiddenDirectory(normalizedPath))) {
            return true
        }
        return false
    }

    /**
     * Returns the effective recency timestamp (newest of lastAccessedAt or lastModifiedEpochMs).
     */
    fun effectiveTimestampMs(ref: FileReference): Long {
        val accessed = ref.metadata[META_LAST_ACCESSED_AT]?.toLongOrNull() ?: 0L
        return maxOf(accessed, ref.lastModifiedEpochMs)
    }

    fun isOpenedInApp(ref: FileReference): Boolean {
        return ref.metadata[META_IS_OPENED] == "true"
    }

    /**
     * Merges files recently opened in the app with newly added/modified device files.
     * - Preserves opened metadata (`lastAccessedAt`) when a file exists in both lists.
     * - Filters device-only files to the rolling [windowDays] window (with a fallback to the
     *   newest files only if zero files were modified within [windowDays]).
     * - Excludes directories, Android/data/obb caches, trashed items, and hidden items when disabled.
     */
    fun mergeDeviceAndOpened(
        deviceFiles: List<FileReference>,
        openedFiles: List<Pair<FileReference, Long>>,
        nowEpochMs: Long = System.currentTimeMillis(),
        showHidden: Boolean = false,
        windowDays: Long = RECENT_WINDOW_DAYS,
        maxItems: Int = MAX_RECENT_ITEMS
    ): List<FileReference> {
        val mergedByPath = LinkedHashMap<String, FileReference>()

        // 1. Add opened files first with their exact lastAccessedAt metadata
        for ((ref, accessedAt) in openedFiles) {
            if (ref.isDirectory) continue
            val lowerOpenedPath = ref.uriOrPath.replace('\\', '/').lowercase()
            if (isSensitiveTempOrSystemPath(lowerOpenedPath, ref.displayName.lowercase())) continue
            if (!showHidden && (ref.isHidden || ref.displayName.startsWith(".") || isPathInsideHiddenDirectory(ref.uriOrPath))) {
                continue
            }
            val updatedMeta = ref.metadata + mapOf(
                META_IS_OPENED to "true",
                META_LAST_ACCESSED_AT to accessedAt.toString()
            )
            val tagged = ref.copy(metadata = updatedMeta)
            val existing = mergedByPath[ref.uriOrPath]
            if (existing == null || effectiveTimestampMs(tagged) > effectiveTimestampMs(existing)) {
                mergedByPath[ref.uriOrPath] = tagged
            }
        }

        // 2. Filter clean device candidates
        val validDeviceFiles = deviceFiles.filter { ref ->
            !isExcludedFromDeviceRecent(ref, showHidden) && ref.sizeBytes > 0L
        }

        val cutoffMs = nowEpochMs - windowDays * DAY_MS
        val inWindow = validDeviceFiles.filter { it.lastModifiedEpochMs >= cutoffMs }
        val chosenDeviceFiles = if (inWindow.isNotEmpty()) {
            inWindow
        } else {
            validDeviceFiles.sortedByDescending { it.lastModifiedEpochMs }.take(100)
        }

        for (ref in chosenDeviceFiles) {
            val existing = mergedByPath[ref.uriOrPath]
            if (existing == null) {
                mergedByPath[ref.uriOrPath] = ref
            } else {
                // Keep opened metadata while refreshing latest size/modified time from disk
                val mergedMeta = ref.metadata + mapOf(
                    META_IS_OPENED to "true",
                    META_LAST_ACCESSED_AT to (existing.metadata[META_LAST_ACCESSED_AT] ?: ref.lastModifiedEpochMs.toString())
                )
                mergedByPath[ref.uriOrPath] = ref.copy(metadata = mergedMeta)
            }
        }

        return mergedByPath.values
            .sortedByDescending { effectiveTimestampMs(it) }
            .take(maxItems)
    }

    /**
     * Applies a quick-access recency filter chip to the merged Recent & New Files list.
     */
    fun applyFilter(
        items: List<FileReference>,
        filter: RecentFilesFilter,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<FileReference> {
        return when (filter) {
            RecentFilesFilter.ALL -> items.sortedByDescending { effectiveTimestampMs(it) }
            RecentFilesFilter.OPENED -> items
                .filter { isOpenedInApp(it) }
                .sortedByDescending { it.metadata[META_LAST_ACCESSED_AT]?.toLongOrNull() ?: it.lastModifiedEpochMs }
            RecentFilesFilter.TODAY -> {
                val cutoff = nowEpochMs - DAY_MS
                items.filter { effectiveTimestampMs(it) >= cutoff }
                    .sortedByDescending { effectiveTimestampMs(it) }
            }
            RecentFilesFilter.WEEK -> {
                val cutoff = nowEpochMs - 7L * DAY_MS
                items.filter { effectiveTimestampMs(it) >= cutoff }
                    .sortedByDescending { effectiveTimestampMs(it) }
            }
            RecentFilesFilter.MONTH -> {
                val cutoff = nowEpochMs - 30L * DAY_MS
                items.filter { effectiveTimestampMs(it) >= cutoff }
                    .sortedByDescending { effectiveTimestampMs(it) }
            }
        }
    }
}
