package com.example.core.filesystem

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
     * Creates an empty `.nomedia` marker inside [folder] so media scanners skip it.
     * Returns true when the marker exists afterwards.
     */
    fun hideFromMediaScanners(folder: File): Boolean {
        if (!folder.isDirectory) return false
        val marker = noMediaMarker(folder)
        if (marker.exists()) return true
        return runCatching { marker.createNewFile() }.getOrDefault(false)
    }

    /**
     * Deletes the `.nomedia` marker from [folder] so its media becomes visible to
     * media scanners again. Returns true when no marker remains.
     */
    fun showInMediaScanners(folder: File): Boolean {
        val marker = noMediaMarker(folder)
        if (!marker.exists()) return true
        return runCatching { marker.delete() }.getOrDefault(false)
    }

    /** Flips the folder's media visibility and returns the new hidden state (null on failure). */
    fun toggleMediaVisibility(folder: File): Boolean? {
        val hiddenNow = hasNoMedia(folder)
        val ok = if (hiddenNow) showInMediaScanners(folder) else hideFromMediaScanners(folder)
        return if (ok) !hiddenNow else null
    }

    /**
     * Breadth-first scan of [root] for folders containing a `.nomedia` marker.
     * Bounded by [maxDepth] and [maxFolders] so it stays cheap on huge storages.
     */
    fun findHiddenFolders(
        root: File,
        maxDepth: Int = 8,
        maxFolders: Int = 4000
    ): List<File> {
        if (!root.isDirectory) return emptyList()
        val found = mutableListOf<File>()
        val queue = LinkedList<Pair<File, Int>>()
        queue.add(root to 0)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxFolders) {
            val (dir, depth) = queue.poll() ?: break
            visited++
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            if (children.any { it.isFile && it.name == NOMEDIA_FILE_NAME }) {
                found.add(dir)
            }
            if (depth >= maxDepth) continue
            children.asSequence()
                .filter { it.isDirectory && !it.name.startsWith(".") }
                .forEach { queue.add(it to depth + 1) }
        }
        return found
    }
}
