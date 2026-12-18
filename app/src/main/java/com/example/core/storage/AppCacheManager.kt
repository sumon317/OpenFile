package com.example.core.storage

import java.io.File

/**
 * Bounded management of OpenFile's ephemeral caches.
 *
 * Archive entry previews, externally opened files, shared files, unlocked
 * documents, staged APKs, thumbnails and scratch renders are all written into
 * cacheDir while being used; without a bound they can grow to several
 * gigabytes over time. Everything inside cacheDir is disposable, so the whole
 * directory is managed here - callers can exclude entries that are owned by
 * another component (e.g. Coil's disk cache).
 */
object AppCacheManager {

    /** Default cap for ephemeral preview caches (archive entries, file previews). */
    const val DEFAULT_PREVIEW_CACHE_LIMIT_BYTES: Long = 512L * 1024L * 1024L

    private fun entries(cacheDir: File, excludeNames: Set<String>): List<File> =
        cacheDir.listFiles()?.filter { it.name !in excludeNames }.orEmpty()

    private fun filesOf(entry: File): List<File> =
        if (entry.isDirectory) entry.walkTopDown().filter { it.isFile }.toList() else listOf(entry)

    /** Total bytes currently held by the managed caches. */
    fun ephemeralCacheBytes(cacheDir: File, excludeNames: Set<String> = emptySet()): Long =
        entries(cacheDir, excludeNames).sumOf { entry -> filesOf(entry).sumOf { it.length() } }

    /**
     * Deletes the oldest files until the managed cache is at most [limitBytes].
     * The most recently written files survive, so the item being previewed right
     * now is never the first to go.
     *
     * @return bytes freed
     */
    @Synchronized
    fun prune(
        cacheDir: File,
        limitBytes: Long = DEFAULT_PREVIEW_CACHE_LIMIT_BYTES,
        excludeNames: Set<String> = emptySet()
    ): Long {
        val files = entries(cacheDir, excludeNames)
            .flatMap(::filesOf)
            .sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        var freed = 0L
        for (file in files) {
            if (total <= limitBytes) break
            val length = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                total -= length
                freed += length
            }
        }
        return freed
    }

    /**
     * Deletes all managed cache content (e.g. when the app leaves recents or is
     * killed, or from the Settings action).
     *
     * @return bytes freed
     */
    @Synchronized
    fun clearAll(cacheDir: File, excludeNames: Set<String> = emptySet()): Long {
        var freed = 0L
        entries(cacheDir, excludeNames).forEach { entry ->
            val bytes = filesOf(entry).sumOf { it.length() }
            val deleted = if (entry.isDirectory) {
                runCatching { entry.deleteRecursively() }.getOrDefault(false)
            } else {
                runCatching { entry.delete() }.getOrDefault(false)
            }
            if (deleted) freed += bytes
        }
        return freed
    }
}

/**
 * Decides whether ephemeral caches are cleared when the app goes away
 * (task removed from recents / process reclaimed). Mirrors the
 * "Auto-clear cache on exit" setting so exit handlers can read it synchronously.
 */
object EphemeralCachePolicy {

    @Volatile
    var autoClearOnExit: Boolean = true

    /** Clears ephemeral caches off the main thread when the policy allows it. */
    fun applyOnExit(cacheDir: File) {
        if (!autoClearOnExit) return
        runCatching {
            Thread({ AppCacheManager.clearAll(cacheDir) }, "openfile-cache-clear").start()
        }
    }
}
