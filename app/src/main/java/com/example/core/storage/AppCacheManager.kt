package com.example.core.storage

import android.content.Context
import coil.Coil
import java.io.File
import java.util.concurrent.ConcurrentHashMap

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

    /** Shared Coil disk cache directory name excluded from raw directory deletes. */
    const val COIL_DISK_CACHE_DIR: String = "openfile_thumb_cache"

    /** Default cap for ephemeral preview caches (archive entries, file previews). */
    const val DEFAULT_PREVIEW_CACHE_LIMIT_BYTES: Long = 512L * 1024L * 1024L

    /** Default exclude set so raw deletes never corrupt Coil's live DiskCache journal. */
    val DEFAULT_EXCLUDES: Set<String> = setOf(COIL_DISK_CACHE_DIR)

    /** Temp unlock dirs holding files currently open in a viewer or media player. */
    private val activeProtectedDirs: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Subdirectories whose recently modified files are kept during background prune. */
    private val ACTIVE_UNLOCK_SUBDIRS: Set<String> = setOf("oflock_unlocked", "pdf_unlocked")
    private const val ACTIVE_UNLOCK_GRACE_MS: Long = 5L * 60L * 1000L

    fun registerActiveDir(dir: File) {
        val canon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        activeProtectedDirs.add(canon)
    }

    fun unregisterActiveDir(dir: File) {
        val canon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        activeProtectedDirs.remove(canon)
    }

    internal fun isProtectedByActiveSession(file: File, nowMs: Long = System.currentTimeMillis()): Boolean {
        val canon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        for (dir in activeProtectedDirs) {
            val prefix = dir.trimEnd(File.separatorChar) + File.separator
            if (canon == dir || canon.startsWith(prefix)) return true
        }
        val pathSegs = canon.split(File.separatorChar)
        if (pathSegs.any { it in ACTIVE_UNLOCK_SUBDIRS }) {
            val age = nowMs - file.lastModified()
            if (age in 0L..ACTIVE_UNLOCK_GRACE_MS) return true
        }
        return false
    }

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

    private fun removeEmptySubdirs(root: File, rootCanonical: String, preserveRoot: Boolean) {
        if (!root.isDirectory || isSymbolicLink(root)) return
        if (!isContainedIn(rootCanonical, root)) return
        root.listFiles()?.forEach { child ->
            if (child.isDirectory && !isSymbolicLink(child)) {
                removeEmptySubdirs(child, rootCanonical, preserveRoot = false)
            }
        }
        if (!preserveRoot && !isProtectedByActiveSession(root) && root.listFiles()?.isEmpty() == true) {
            runCatching { root.delete() }
        }
    }

    private fun deleteSafelyNoFollow(
        target: File,
        rootCanonical: String,
        respectActiveSessions: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isSymbolicLink(target)) {
            return runCatching { target.delete() }.getOrDefault(false)
        }
        if (!isContainedIn(rootCanonical, target)) return false
        if (respectActiveSessions && isProtectedByActiveSession(target, nowMs)) return false
        if (target.isDirectory) {
            target.listFiles()?.forEach { child ->
                deleteSafelyNoFollow(child, rootCanonical, respectActiveSessions, nowMs)
            }
        }
        if (respectActiveSessions && target.isDirectory && target.listFiles()?.isNotEmpty() == true) {
            return false
        }
        return runCatching { target.delete() }.getOrDefault(false)
    }

    /** Total bytes currently held by the managed caches. */
    fun ephemeralCacheBytes(cacheDir: File, excludeNames: Set<String> = DEFAULT_EXCLUDES): Long {
        val rootCanonical = runCatching { cacheDir.canonicalPath }.getOrDefault(cacheDir.absolutePath)
        return entries(cacheDir, excludeNames).sumOf { entry -> filesOf(entry, rootCanonical).sumOf { it.length() } }
    }

    /**
     * Deletes the oldest files until the managed cache is at most [limitBytes].
     * The most recently written files and active unlocked session dirs survive.
     *
     * @return bytes freed
     */
    @Synchronized
    fun prune(
        cacheDir: File,
        limitBytes: Long = DEFAULT_PREVIEW_CACHE_LIMIT_BYTES,
        excludeNames: Set<String> = DEFAULT_EXCLUDES
    ): Long {
        val nowMs = System.currentTimeMillis()
        val rootCanonical = runCatching { cacheDir.canonicalPath }.getOrDefault(cacheDir.absolutePath)
        val managedEntries = entries(cacheDir, excludeNames)
        val files = managedEntries
            .flatMap { entry -> filesOf(entry, rootCanonical) }
            .sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        var freed = 0L
        for (file in files) {
            if (total <= limitBytes) break
            if (isProtectedByActiveSession(file, nowMs)) continue
            val length = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                total -= length
                freed += length
            }
        }
        managedEntries.forEach { entry ->
            if (entry.isDirectory) {
                removeEmptySubdirs(entry, rootCanonical, preserveRoot = false)
            }
        }
        return freed
    }

    /**
     * Bounds a specific cache subdirectory (e.g. `docx_covers`, `epub_covers`, `zip_entry_thumbs`)
     * by total byte size and file count, deleting the oldest files first.
     */
    @Synchronized
    fun pruneSubdir(
        subdir: File,
        maxBytes: Long,
        maxFiles: Int = Int.MAX_VALUE
    ): Long {
        if (!subdir.exists() || !subdir.isDirectory) return 0L
        val rootCanonical = runCatching { subdir.canonicalPath }.getOrDefault(subdir.absolutePath)
        val files = filesOf(subdir, rootCanonical).sortedBy { it.lastModified() }
        var totalBytes = files.sumOf { it.length() }
        var remainingCount = files.size
        var freed = 0L
        for (file in files) {
            if (totalBytes <= maxBytes && remainingCount <= maxFiles) break
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                totalBytes -= len
                remainingCount--
                freed += len
            }
        }
        removeEmptySubdirs(subdir, rootCanonical, preserveRoot = true)
        return freed
    }

    /**
     * Deletes all managed cache content (e.g. when the app leaves recents or is
     * killed, or from the Settings action).
     *
     * @return bytes freed
     */
    @Synchronized
    fun clearAll(
        cacheDir: File,
        excludeNames: Set<String> = DEFAULT_EXCLUDES,
        respectActiveSessions: Boolean = false
    ): Long {
        val nowMs = System.currentTimeMillis()
        val rootCanonical = runCatching { cacheDir.canonicalPath }.getOrDefault(cacheDir.absolutePath)
        var freed = 0L
        entries(cacheDir, excludeNames).forEach { entry ->
            val bytes = filesOf(entry, rootCanonical).sumOf { it.length() }
            val deleted = deleteSafelyNoFollow(entry, rootCanonical, respectActiveSessions, nowMs)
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

    /**
     * Clears ephemeral caches off the main thread when the policy allows it.
     * Excludes Coil's disk cache directory and clears Coil via its API when [context] is provided.
     */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun applyOnExit(
        cacheDir: File,
        context: Context? = null,
        respectActiveSessions: Boolean = false
    ) {
        if (!autoClearOnExit) return
        runCatching {
            Thread({
                if (context != null) {
                    runCatching { Coil.imageLoader(context).diskCache?.clear() }
                    runCatching { Coil.imageLoader(context).memoryCache?.clear() }
                }
                AppCacheManager.clearAll(
                    cacheDir = cacheDir,
                    excludeNames = AppCacheManager.DEFAULT_EXCLUDES,
                    respectActiveSessions = respectActiveSessions
                )
            }, "openfile-cache-clear").start()
        }
    }
}
