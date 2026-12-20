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

    private fun isSymbolicLink(file: File): Boolean = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            java.nio.file.Files.isSymbolicLink(file.toPath())
        } else {
            val parentCanon = file.parentFile?.canonicalFile ?: return@runCatching false
            File(parentCanon, file.name).canonicalFile != File(parentCanon, file.name)
        }
    }.getOrDefault(false)

    private fun isContainedIn(rootCanonical: String, candidate: File): Boolean {
        val canon = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
        val prefix = rootCanonical.trimEnd(File.separatorChar) + File.separator
        return canon == rootCanonical || canon.startsWith(prefix)
    }

    private fun entries(cacheDir: File, excludeNames: Set<String>): List<File> =
        cacheDir.listFiles()?.filter { it.name !in excludeNames }.orEmpty()

    private fun filesOf(entry: File, rootCanonical: String? = null): List<File> {
        if (isSymbolicLink(entry)) return emptyList()
        if (rootCanonical != null && !isContainedIn(rootCanonical, entry)) return emptyList()
        if (!entry.isDirectory) return listOf(entry)
        val result = mutableListOf<File>()
        val stack = ArrayDeque<File>()
        stack.add(entry)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (isSymbolicLink(child)) continue
                if (rootCanonical != null && !isContainedIn(rootCanonical, child)) continue
                if (child.isDirectory) {
                    stack.add(child)
                } else if (child.isFile) {
                    result.add(child)
                }
            }
        }
        return result
    }

    private fun deleteSafelyNoFollow(target: File, rootCanonical: String): Boolean {
        if (isSymbolicLink(target)) {
            return runCatching { target.delete() }.getOrDefault(false)
        }
        if (!isContainedIn(rootCanonical, target)) return false
        if (target.isDirectory) {
            target.listFiles()?.forEach { child ->
                deleteSafelyNoFollow(child, rootCanonical)
            }
        }
        return runCatching { target.delete() }.getOrDefault(false)
    }

    /** Total bytes currently held by the managed caches. */
    fun ephemeralCacheBytes(cacheDir: File, excludeNames: Set<String> = emptySet()): Long {
        val rootCanonical = runCatching { cacheDir.canonicalPath }.getOrDefault(cacheDir.absolutePath)
        return entries(cacheDir, excludeNames).sumOf { entry -> filesOf(entry, rootCanonical).sumOf { it.length() } }
    }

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
        val rootCanonical = runCatching { cacheDir.canonicalPath }.getOrDefault(cacheDir.absolutePath)
        val files = entries(cacheDir, excludeNames)
            .flatMap { entry -> filesOf(entry, rootCanonical) }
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
        val rootCanonical = runCatching { cacheDir.canonicalPath }.getOrDefault(cacheDir.absolutePath)
        var freed = 0L
        entries(cacheDir, excludeNames).forEach { entry ->
            val bytes = filesOf(entry, rootCanonical).sumOf { it.length() }
            val deleted = deleteSafelyNoFollow(entry, rootCanonical)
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
