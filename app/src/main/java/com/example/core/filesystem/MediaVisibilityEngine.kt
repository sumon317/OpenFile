package com.example.core.filesystem

import android.content.Context
import android.media.MediaScannerConnection
import java.io.File
import java.util.LinkedList

/**
 * Manages `.nomedia` marker files. Android's media scanners (MediaStore) skip any
 * directory that contains a `.nomedia` file, which hides its media from gallery,
 * music and video apps - the conventional way to keep large or private folders out
 * of media indexes.
 */
object MediaVisibilityEngine {

    const val NOMEDIA_FILE_NAME = ".nomedia"

    fun noMediaMarker(folder: File): File = File(folder, NOMEDIA_FILE_NAME)

    fun hasNoMedia(folder: File): Boolean =
        folder.isDirectory && noMediaMarker(folder).exists()

    /**
     * Triggers Android's MediaScanner on [folder] so Gallery and MediaStore reflect
     * `.nomedia` visibility changes promptly without requiring a device reboot.
     */
    fun notifyMediaScanner(context: Context?, folder: File) {
        if (context == null) return
        runCatching {
            val paths = buildList {
                add(folder.absolutePath)
                add(noMediaMarker(folder).absolutePath)
            }.toTypedArray()
            MediaScannerConnection.scanFile(context.applicationContext, paths, null, null)
        }
    }

    /**
     * Creates an empty `.nomedia` marker inside [folder] so media scanners skip it.
     * Returns true when the marker exists afterwards.
     */
    fun hideFromMediaScanners(folder: File, context: Context? = null): Boolean {
        if (!folder.isDirectory) return false
        val marker = noMediaMarker(folder)
        val ok = if (marker.exists()) true else runCatching { marker.createNewFile() }.getOrDefault(false)
        if (ok) notifyMediaScanner(context, folder)
        return ok
    }

    /**
     * Deletes the `.nomedia` marker from [folder] so its media becomes visible to
     * media scanners again. Returns true when no marker remains.
     */
    fun showInMediaScanners(folder: File, context: Context? = null): Boolean {
        val marker = noMediaMarker(folder)
        val ok = if (!marker.exists()) true else runCatching { marker.delete() }.getOrDefault(false)
        if (ok) notifyMediaScanner(context, folder)
        return ok
    }

    /** Flips the folder's media visibility and returns the new hidden state (null on failure). */
    fun toggleMediaVisibility(folder: File, context: Context? = null): Boolean? {
        val hiddenNow = hasNoMedia(folder)
        val ok = if (hiddenNow) showInMediaScanners(folder, context) else hideFromMediaScanners(folder, context)
        return if (ok) !hiddenNow else null
    }

    /**
     * Breadth-first scan of [root] for folders containing a `.nomedia` marker.
     * Tracks canonical paths to prevent symlink-cycle loops and stays bounded by
     * [maxDepth] and [maxFolders].
     */
    fun findHiddenFolders(
        root: File,
        maxDepth: Int = 8,
        maxFolders: Int = 4000
    ): List<File> {
        if (!root.isDirectory) return emptyList()
        val found = mutableListOf<File>()
        val seenCanonical = HashSet<String>()
        val queue = LinkedList<Pair<File, Int>>()
        val rootKey = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
        seenCanonical.add(rootKey)
        queue.add(root to 0)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxFolders) {
            if (Thread.currentThread().isInterrupted) break
            val (dir, depth) = queue.poll() ?: break
            visited++
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            if (children.any { it.isFile && it.name == NOMEDIA_FILE_NAME }) {
                found.add(dir)
            }
            if (depth >= maxDepth) continue
            children.asSequence()
                .filter { it.isDirectory && !it.name.startsWith(".") }
                .forEach { child ->
                    val key = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    val rootPrefix = rootKey.trimEnd(File.separatorChar) + File.separator
                    if ((key == rootKey || key.startsWith(rootPrefix)) && seenCanonical.add(key)) {
                        queue.add(child to depth + 1)
                    }
                }
        }
        return found
    }
}
