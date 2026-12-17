package com.example.core.storage

import java.io.File

/**
 * Bounded management of OpenFile's ephemeral preview/scratch caches.
 *
 * Archive entry previews, externally opened files, shared files and unlocked
 * documents are copied into cacheDir while being viewed; without a bound they can
 * grow to several gigabytes over time.
 */
object AppCacheManager {

    /** Default cap for ephemeral preview caches (archive entries, file previews). */
    const val DEFAULT_PREVIEW_CACHE_LIMIT_BYTES: Long = 512L * 1024L * 1024L

    private val EPHEMERAL_DIRS = listOf(
        "zip_entry_preview",
        "opened_externally",
        "shared_open",
        "pdf_unlocked",
        "oflock_unlocked"
    )

    private fun ephemeralEntries(cacheDir: File): List<File> {
        val dirs = EPHEMERAL_DIRS.map { File(cacheDir, it) }.filter { it.exists() }
        val loosePreviews = cacheDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("preview_") }
            .orEmpty()
        return dirs + loosePreviews
    }

    private fun filesOf(entry: File): List<File> =
        if (entry.isDirectory) entry.walkTopDown().filter { it.isFile }.toList() else listOf(entry)

    /** Total bytes currently held by ephemeral caches. */
    fun ephemeralCacheBytes(cacheDir: File): Long =
        ephemeralEntries(cacheDir).sumOf { entry -> filesOf(entry).sumOf { it.length() } }

    /**
     * Deletes the oldest files until the ephemeral cache is at most [limitBytes].
     * The most recently written files survive, so the item being previewed right
     * now is never the first to go.
     *
     * @return bytes freed
     */
    @Synchronized
    fun prune(cacheDir: File, limitBytes: Long = DEFAULT_PREVIEW_CACHE_LIMIT_BYTES): Long {
        val files = ephemeralEntries(cacheDir)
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
     * Deletes all ephemeral cache content (e.g. when the app leaves recents or is
     * killed, or from the Settings action).
     *
     * @return bytes freed
     */
    @Synchronized
    fun clearAll(cacheDir: File): Long {
        var freed = 0L
        ephemeralEntries(cacheDir).forEach { entry ->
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
