package com.example.core.filesystem

import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.core.model.FileReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/**
 * High-speed recursive file search engine for local storage and SAF directories.
 *
 * Speed architecture:
 *  1. **0–3 ms In-Memory Tree Snapshot Cache** (30s TTL per root, supports ancestor prefix reuse):
 *     Subsequent keystrokes filter an in-memory index with zero disk I/O.
 *  2. **Instant Direct-Child Hits** (0 ms) emitted immediately before I/O begins.
 *  3. **Indexed MediaStore SQL Query** (~5–20 ms) running in parallel with the filesystem walk
 *     so nested videos, photos, audio, and documents appear almost immediately.
 *  4. **Prioritized Parallel Multi-Worker Filesystem Walk**:
 *     Scans high-signal user folders (Youtube, DCIM, Download, Movies, Documents, etc.) before
 *     heavy `Android/data` caches, matches strings in memory before calling `stat()`/`toFileReference()`,
 *     skips `.openfile_trash`, and guards against circular symlinks.
 */
object RecursiveFileSearchEngine {

    private const val CACHE_TTL_MS = 30_000L
    private const val MAX_CACHED_ENTRIES = 150_000
    private const val MAX_CACHE_SNAPSHOTS = 4
    private const val MAX_WALK_DEPTH = 32
    private const val WORKER_COUNT = 4
    private const val PROGRESS_EMIT_INTERVAL_MS = 100L
    private const val TRASH_DIR_NAME = ".openfile_trash"

    private const val SAF_MAX_DEPTH = 8
    private const val SAF_MAX_VISITED = 4_000

    private val HIGH_PRIORITY_TOP_FOLDERS = setOf(
        "youtube", "dcim", "download", "downloads", "movies", "video", "videos",
        "pictures", "music", "documents", "recordings", "whatsapp", "telegram",
        "podcasts", "audiobooks", "alarms", "ringtones", "notifications", "sd", "others"
    )

    private data class IndexedEntry(
        val absolutePath: String,
        val parentPath: String,
        val name: String,
        val lowerName: String,
        val relativeParentLower: String,
        val isDirectory: Boolean,
        val isHidden: Boolean
    )

    private data class CachedTreeSnapshot(
        val rootPath: String,
        val createdAtMs: Long,
        val includesHidden: Boolean,
        val complete: Boolean,
        val entries: List<IndexedEntry>
    )

    private data class ScoredHit(
        val file: FileReference,
        val score: Int
    )

    private data class DirWorkItem(
        val dir: File,
        val relativeParentLower: String,
        val depth: Int,
        val insideHidden: Boolean
    )

    private val cacheLock = Any()
    private val snapshotCache = LinkedHashMap<String, CachedTreeSnapshot>(8, 0.75f, true)

    /**
     * Splits a user search query into normalized lowercase whitespace-separated tokens.
     */
    fun tokenizeQuery(query: String): List<String> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return emptyList()
        val tokens = ArrayList<String>(4)
        var start = 0
        val len = trimmed.length
        while (start < len) {
            while (start < len && trimmed[start].isWhitespace()) start++
            if (start >= len) break
            var end = start
            while (end < len && !trimmed[end].isWhitespace()) end++
            val token = trimmed.substring(start, end)
            if (token.isNotEmpty()) tokens.add(token)
            start = end
        }
        return tokens
    }

    /**
     * Returns true when every token in [query] appears in either [displayName] or [parentPathOrRelative]
     * (case-insensitive). Suitable for both inline single-folder filtering and recursive search.
     */
    fun matchesQuery(
        displayName: String,
        parentPathOrRelative: String?,
        query: String
    ): Boolean {
        val tokens = tokenizeQuery(query)
        if (tokens.isEmpty()) return true
        val lowerName = displayName.lowercase()
        val lowerParent = parentPathOrRelative?.lowercase().orEmpty()
        for (token in tokens) {
            if (!lowerName.contains(token) && (lowerParent.isEmpty() || !lowerParent.contains(token))) {
                return false
            }
        }
        return true
    }

    /**
     * Finds all case-insensitive occurrences of every whitespace-separated token in [query]
     * inside [text], returning sorted, merged, non-overlapping inclusive [IntRange]s.
     */
    fun findHighlightRanges(text: String, query: String): List<IntRange> {
        if (text.isEmpty() || query.isBlank()) return emptyList()
        val tokens = tokenizeQuery(query)
        if (tokens.isEmpty()) return emptyList()

        val rawRanges = ArrayList<IntRange>(4)
        for (token in tokens) {
            if (token.isEmpty()) continue
            var searchFrom = 0
            while (searchFrom < text.length) {
                val idx = text.indexOf(token, startIndex = searchFrom, ignoreCase = true)
                if (idx < 0) break
                val endInclusive = (idx + token.length - 1).coerceAtMost(text.lastIndex)
                if (endInclusive >= idx) {
                    rawRanges.add(idx..endInclusive)
                }
                searchFrom = idx + token.length
            }
        }
        if (rawRanges.size <= 1) return rawRanges

        rawRanges.sortWith(
            Comparator { a, b ->
                val cmp = a.first.compareTo(b.first)
                if (cmp != 0) cmp else a.last.compareTo(b.last)
            }
        )

        val merged = ArrayList<IntRange>(rawRanges.size)
        var currentStart = rawRanges[0].first
        var currentEnd = rawRanges[0].last
        for (i in 1 until rawRanges.size) {
            val next = rawRanges[i]
            if (next.first <= currentEnd + 1) {
                if (next.last > currentEnd) currentEnd = next.last
            } else {
                merged.add(currentStart..currentEnd)
                currentStart = next.first
                currentEnd = next.last
            }
        }
        merged.add(currentStart..currentEnd)
        return merged
    }

    /**
     * Computes a relevance score for a candidate file/folder against [queryTokens].
     * Returns `-1` when the candidate does not match all tokens.
     * Higher scores rank higher in search results.
     */
    fun scoreMatch(
        name: String,
        relativeParentPath: String,
        queryTokens: List<String>,
        fullQueryLower: String,
        isDirectChild: Boolean,
        isDirectory: Boolean
    ): Int {
        if (queryTokens.isEmpty()) return 0
        val lowerName = name.lowercase()
        val lowerParent = relativeParentPath.lowercase()

        var tokensInName = 0
        var anyTokenInParent = false
        for (token in queryTokens) {
            val inName = lowerName.contains(token)
            if (inName) {
                tokensInName++
            } else if (lowerParent.isNotEmpty() && lowerParent.contains(token)) {
                anyTokenInParent = true
            } else {
                return -1
            }
        }

        val dotIdx = lowerName.lastIndexOf('.')
        val baseName = if (!isDirectory && dotIdx > 0) lowerName.substring(0, dotIdx) else lowerName

        var score = when {
            lowerName == fullQueryLower || baseName == fullQueryLower -> 1000
            lowerName.startsWith(fullQueryLower) -> 760
            hasWordBoundaryMatch(lowerName, fullQueryLower) -> 620
            lowerName.contains(fullQueryLower) -> 480
            tokensInName == queryTokens.size -> {
                var multiScore = 390
                if (lowerName.startsWith(queryTokens[0])) multiScore += 60
                if (queryTokens.all { hasWordBoundaryMatch(lowerName, it) }) multiScore += 50
                multiScore
            }
            tokensInName > 0 -> 240 + (tokensInName * 45)
            anyTokenInParent -> 120
            else -> 100
        }

        if (isDirectChild) {
            score += 65
        }
        if (isDirectory && score >= 620) {
            score += 20
        }
        if (lowerParent.isNotEmpty()) {
            val depth = lowerParent.count { it == '/' } + 1
            score += (28 - depth * 4).coerceAtLeast(0)
        } else {
            score += 30
        }

        return score
    }

    private fun hasWordBoundaryMatch(lowerText: String, lowerNeedle: String): Boolean {
        if (lowerNeedle.isEmpty()) return false
        var idx = lowerText.indexOf(lowerNeedle)
        while (idx >= 0) {
            if (idx == 0) return true
            val prev = lowerText[idx - 1]
            if (!prev.isLetterOrDigit()) return true
            idx = lowerText.indexOf(lowerNeedle, idx + 1)
        }
        return false
    }

    /**
     * Returns true if a valid, non-expired in-memory directory tree snapshot covers [rootPath]
     * for the requested [showHidden] visibility.
     */
    fun hasFreshCache(rootPath: String, showHidden: Boolean): Boolean {
        return findUsableSnapshot(normalizePath(rootPath), showHidden) != null
    }

    /**
     * Invalidates cached directory snapshots. Pass `null` to clear all snapshots, or a path to
     * invalidate snapshots whose root is an ancestor or descendant of [changedPath].
     */
    fun invalidateCache(changedPath: String? = null) {
        synchronized(cacheLock) {
            if (changedPath.isNullOrBlank()) {
                snapshotCache.clear()
                return
            }
            val norm = normalizePath(changedPath)
            val iterator = snapshotCache.entries.iterator()
            while (iterator.hasNext()) {
                val root = iterator.next().key
                if (norm == root || norm.startsWith("$root/") || root.startsWith("$norm/")) {
                    iterator.remove()
                }
            }
        }
    }

    private fun findUsableSnapshot(normalizedRoot: String, showHidden: Boolean): CachedTreeSnapshot? {
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            // Exact root hit first
            snapshotCache[normalizedRoot]?.let { snap ->
                if (isSnapshotValid(snap, now, showHidden)) return snap
            }
            // Ancestor snapshot hit (e.g. searched Internal Storage, now searching Internal Storage/Youtube)
            var bestAncestor: CachedTreeSnapshot? = null
            for ((root, snap) in snapshotCache) {
                if (!isSnapshotValid(snap, now, showHidden)) continue
                if (normalizedRoot.startsWith("$root/")) {
                    if (bestAncestor == null || root.length > bestAncestor.rootPath.length) {
                        bestAncestor = snap
                    }
                }
            }
            return bestAncestor
        }
    }

    private fun isSnapshotValid(snap: CachedTreeSnapshot, nowMs: Long, showHidden: Boolean): Boolean {
        if (!snap.complete) return false
        if (nowMs - snap.createdAtMs > CACHE_TTL_MS) return false
        if (showHidden && !snap.includesHidden) return false
        return true
    }

    private fun putSnapshot(snapshot: CachedTreeSnapshot) {
        synchronized(cacheLock) {
            snapshotCache[snapshot.rootPath] = snapshot
            while (snapshotCache.size > MAX_CACHE_SNAPSHOTS) {
                val eldestKey = snapshotCache.entries.firstOrNull()?.key ?: break
                snapshotCache.remove(eldestKey)
            }
        }
    }

    private fun normalizePath(path: String): String {
        val cleaned = path.replace('\\', '/').trimEnd('/')
        return cleaned.ifEmpty { "/" }
    }

    /**
     * Searches [rootDir] and all of its subdirectories for [query], progressively streaming
     * relevance-ranked [FileReference] batches to [onPartialResults] and returning the final list.
     */
    suspend fun searchLocalDirectory(
        context: Context?,
        localProvider: LocalFileSystemProvider,
        rootDir: File,
        query: String,
        directChildren: List<FileReference> = emptyList(),
        showHidden: Boolean = false,
        maxResults: Int = 500,
        onPartialResults: (List<FileReference>) -> Unit = {}
    ): List<FileReference> = withContext(Dispatchers.IO) {
        val tokens = tokenizeQuery(query)
        val fullQueryLower = query.trim().lowercase()
        if (tokens.isEmpty() || !rootDir.exists() || !rootDir.isDirectory) {
            return@withContext emptyList()
        }

        val normalizedRoot = normalizePath(rootDir.absolutePath)
        val rootPrefixWithSlash = if (normalizedRoot == "/") "/" else "$normalizedRoot/"

        // Tier 0: Hot in-memory tree snapshot cache (0–3 ms, zero disk walk!)
        val cachedSnapshot = findUsableSnapshot(normalizedRoot, showHidden)
        if (cachedSnapshot != null) {
            val ranked = searchFromSnapshot(
                snapshot = cachedSnapshot,
                normalizedRoot = normalizedRoot,
                rootPrefixWithSlash = rootPrefixWithSlash,
                localProvider = localProvider,
                tokens = tokens,
                fullQueryLower = fullQueryLower,
                showHidden = showHidden,
                maxResults = maxResults
            )
            onPartialResults(ranked)
            return@withContext ranked
        }

        val hits = ConcurrentHashMap<String, ScoredHit>(256)
        val lastEmitMs = AtomicLong(0L)
        val emitLock = Any()

        fun buildSortedTop(): List<FileReference> {
            return hits.values
                .sortedWith(
                    Comparator<ScoredHit> { a, b ->
                        val scoreDiff = b.score.compareTo(a.score)
                        if (scoreDiff != 0) scoreDiff
                        else NaturalOrderComparator.compare(a.file.displayName, b.file.displayName)
                    }
                )
                .take(maxResults)
                .map { it.file }
        }

        fun maybeEmit(force: Boolean = false) {
            val now = System.currentTimeMillis()
            val shouldEmit = synchronized(emitLock) {
                if (force || now - lastEmitMs.get() >= PROGRESS_EMIT_INTERVAL_MS) {
                    lastEmitMs.set(now)
                    true
                } else {
                    false
                }
            }
            if (shouldEmit) {
                onPartialResults(buildSortedTop())
            }
        }

        // Tier 1A: 0 ms instant direct-child matches
        if (directChildren.isNotEmpty()) {
            var directAdded = false
            for (child in directChildren) {
                if (!showHidden && child.isHidden) continue
                if (child.displayName.equals(TRASH_DIR_NAME, ignoreCase = true)) continue
                val score = scoreMatch(
                    name = child.displayName,
                    relativeParentPath = "",
                    queryTokens = tokens,
                    fullQueryLower = fullQueryLower,
                    isDirectChild = true,
                    isDirectory = child.isDirectory
                )
                if (score >= 0) {
                    hits[child.uriOrPath] = ScoredHit(child, score)
                    directAdded = true
                }
            }
            if (directAdded) {
                maybeEmit(force = true)
            }
        }

        val collectedEntries = ConcurrentLinkedDeque<IndexedEntry>()
        val collectedCount = AtomicInteger(0)
        val cacheTruncated = AtomicBoolean(false)

        coroutineScope {
            // Tier 1B: Indexed Android MediaStore SQL query in parallel (~5–20 ms)
            val mediaStoreJob = launch(Dispatchers.IO) {
                if (context == null) return@launch
                queryMediaStoreMatches(
                    context = context,
                    localProvider = localProvider,
                    normalizedRoot = normalizedRoot,
                    rootPrefixWithSlash = rootPrefixWithSlash,
                    tokens = tokens,
                    fullQueryLower = fullQueryLower,
                    showHidden = showHidden,
                    maxResults = maxResults,
                    hits = hits,
                    onBatchFound = { maybeEmit(force = true) }
                )
            }

            // Tier 2: Prioritized parallel multi-worker filesystem walk
            val walkCompletedCleanly = walkDirectoryInParallel(
                rootDir = rootDir,
                normalizedRoot = normalizedRoot,
                localProvider = localProvider,
                tokens = tokens,
                fullQueryLower = fullQueryLower,
                showHidden = showHidden,
                hits = hits,
                collectedEntries = collectedEntries,
                collectedCount = collectedCount,
                cacheTruncated = cacheTruncated,
                onHitAdded = { maybeEmit(force = false) }
            )

            mediaStoreJob.join()

            if (walkCompletedCleanly && !cacheTruncated.get()) {
                val entryList = ArrayList<IndexedEntry>(collectedCount.get().coerceAtLeast(16))
                for (entry in collectedEntries) {
                    entryList.add(entry)
                }
                putSnapshot(
                    CachedTreeSnapshot(
                        rootPath = normalizedRoot,
                        createdAtMs = System.currentTimeMillis(),
                        includesHidden = showHidden,
                        complete = true,
                        entries = entryList
                    )
                )
            }
        }

        val finalResults = buildSortedTop()
        onPartialResults(finalResults)
        finalResults
    }

    private suspend fun searchFromSnapshot(
        snapshot: CachedTreeSnapshot,
        normalizedRoot: String,
        rootPrefixWithSlash: String,
        localProvider: LocalFileSystemProvider,
        tokens: List<String>,
        fullQueryLower: String,
        showHidden: Boolean,
        maxResults: Int
    ): List<FileReference> {
        val exactRoot = snapshot.rootPath == normalizedRoot
        val rootPrefixLen = rootPrefixWithSlash.length
        val matched = ArrayList<Pair<IndexedEntry, Int>>(64)

        var checkCounter = 0
        for (entry in snapshot.entries) {
            if ((++checkCounter and 0x3FF) == 0) {
                coroutineContext.ensureActive()
            }
            if (!showHidden && entry.isHidden) continue
            if (!exactRoot) {
                if (!entry.absolutePath.startsWith(rootPrefixWithSlash)) continue
            }

            val relParent = if (exactRoot) {
                entry.relativeParentLower
            } else {
                val parentNorm = entry.parentPath
                if (parentNorm == normalizedRoot) ""
                else if (parentNorm.length > rootPrefixLen) parentNorm.substring(rootPrefixLen).lowercase()
                else ""
            }
            val isDirect = entry.parentPath == normalizedRoot
            val score = scoreMatch(
                name = entry.name,
                relativeParentPath = relParent,
                queryTokens = tokens,
                fullQueryLower = fullQueryLower,
                isDirectChild = isDirect,
                isDirectory = entry.isDirectory
            )
            if (score >= 0) {
                matched.add(entry to score)
            }
        }

        if (matched.isEmpty()) return emptyList()

        matched.sortWith(
            Comparator { a, b ->
                val diff = b.second.compareTo(a.second)
                if (diff != 0) diff else NaturalOrderComparator.compare(a.first.name, b.first.name)
            }
        )

        val result = ArrayList<FileReference>(minOf(matched.size, maxResults))
        for ((entry, _) in matched) {
            if (result.size >= maxResults) break
            val file = File(entry.absolutePath)
            if (file.exists()) {
                result.add(localProvider.toFileReference(file))
            }
        }
        return result
    }

    private suspend fun queryMediaStoreMatches(
        context: Context,
        localProvider: LocalFileSystemProvider,
        normalizedRoot: String,
        rootPrefixWithSlash: String,
        tokens: List<String>,
        fullQueryLower: String,
        showHidden: Boolean,
        maxResults: Int,
        hits: ConcurrentHashMap<String, ScoredHit>,
        onBatchFound: () -> Unit
    ) {
        // MediaStore only indexes external shared storage; skip cleanly for app-internal or temp test dirs
        val externalRoot = runCatching {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()?.absolutePath?.let(::normalizePath)
        }.getOrNull()
        val isUnderExternal = externalRoot != null && (
            normalizedRoot == externalRoot ||
                normalizedRoot.startsWith("$externalRoot/") ||
                normalizedRoot.startsWith("/storage/")
            )
        if (!isUnderExternal) return

        // Pick the longest token for the SQL index pre-filter, then verify all tokens in Kotlin
        val primaryToken = tokens.maxByOrNull { it.length } ?: return
        val escapedRoot = escapeSqlLike(rootPrefixWithSlash) + "%"
        val escapedToken = "%" + escapeSqlLike(primaryToken) + "%"

        val projection = arrayOf(
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DISPLAY_NAME
        )
        val selection = "${MediaStore.Files.FileColumns.DATA} LIKE ? ESCAPE '\\' AND " +
            "(${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\' OR " +
            "${MediaStore.Files.FileColumns.DATA} LIKE ? ESCAPE '\\')"
        val selectionArgs = arrayOf(escapedRoot, escapedToken, escapedToken)

        var addedCount = 0
        runCatching {
            val uri = MediaStore.Files.getContentUri("external")
            context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                if (dataCol < 0) return@use
                var scanned = 0
                while (cursor.moveToNext() && scanned < maxResults * 6) {
                    if ((++scanned and 0x7F) == 0) {
                        coroutineContext.ensureActive()
                    }
                    val path = cursor.getString(dataCol) ?: continue
                    val normPath = normalizePath(path)
                    if (!normPath.startsWith(rootPrefixWithSlash)) continue
                    if (normPath.contains("/$TRASH_DIR_NAME/", ignoreCase = true) ||
                        normPath.endsWith("/$TRASH_DIR_NAME", ignoreCase = true)
                    ) continue

                    val relPath = normPath.substring(rootPrefixWithSlash.length)
                    if (!showHidden && isRelativePathHidden(relPath)) continue

                    val lastSlash = relPath.lastIndexOf('/')
                    val name = if (lastSlash >= 0) relPath.substring(lastSlash + 1) else relPath
                    val relParent = if (lastSlash >= 0) relPath.substring(0, lastSlash) else ""
                    if (name.isEmpty()) continue

                    val isDirect = lastSlash < 0
                    val preScore = scoreMatch(
                        name = name,
                        relativeParentPath = relParent,
                        queryTokens = tokens,
                        fullQueryLower = fullQueryLower,
                        isDirectChild = isDirect,
                        isDirectory = false
                    )
                    if (preScore < 0) continue

                    val file = File(path)
                    if (!file.exists()) continue
                    val ref = localProvider.toFileReference(file)
                    if (!showHidden && ref.isHidden) continue

                    val finalScore = if (ref.isDirectory) {
                        scoreMatch(
                            name = ref.displayName,
                            relativeParentPath = relParent,
                            queryTokens = tokens,
                            fullQueryLower = fullQueryLower,
                            isDirectChild = isDirect,
                            isDirectory = true
                        )
                    } else {
                        preScore
                    }

                    if (finalScore >= 0 && hits.putIfAbsent(ref.uriOrPath, ScoredHit(ref, finalScore)) == null) {
                        addedCount++
                        if (addedCount == 12 || addedCount == 40) {
                            onBatchFound()
                        }
                    }
                }
            }
        }
        if (addedCount > 0) {
            onBatchFound()
        }
    }

    private suspend fun walkDirectoryInParallel(
        rootDir: File,
        normalizedRoot: String,
        localProvider: LocalFileSystemProvider,
        tokens: List<String>,
        fullQueryLower: String,
        showHidden: Boolean,
        hits: ConcurrentHashMap<String, ScoredHit>,
        collectedEntries: ConcurrentLinkedDeque<IndexedEntry>,
        collectedCount: AtomicInteger,
        cacheTruncated: AtomicBoolean,
        onHitAdded: () -> Unit
    ): Boolean {
        // Containment checks compare against canonical paths (e.g. /sdcard -> /storage/emulated/0),
        // otherwise every child under a symlinked root is rejected as escaping.
        val canonicalRootPath = normalizePath(
            runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        )
        val visitedCanonicalDirs = ConcurrentHashMap.newKeySet<String>()
        runCatching { rootDir.canonicalPath }.getOrNull()?.let { visitedCanonicalDirs.add(it) }

        val topChildren = runCatching { rootDir.listFiles() }.getOrNull() ?: return true

        val highPriorityDirs = ArrayList<DirWorkItem>()
        val androidDirs = ArrayList<DirWorkItem>()
        val hiddenDirs = ArrayList<DirWorkItem>()

        for (child in topChildren) {
            coroutineContext.ensureActive()
            val name = child.name
            if (name.isEmpty() || name.equals(TRASH_DIR_NAME, ignoreCase = true)) continue
            val isHidden = name.startsWith(".")
            if (!showHidden && isHidden) continue
            val isDir = child.isDirectory
            val absPath = normalizePath(child.absolutePath)

            recordEntry(
                collectedEntries = collectedEntries,
                collectedCount = collectedCount,
                cacheTruncated = cacheTruncated,
                absolutePath = absPath,
                parentPath = normalizedRoot,
                name = name,
                relativeParentLower = "",
                isDirectory = isDir,
                isHidden = isHidden
            )

            val score = scoreMatch(
                name = name,
                relativeParentPath = "",
                queryTokens = tokens,
                fullQueryLower = fullQueryLower,
                isDirectChild = true,
                isDirectory = isDir
            )
            if (score >= 0 && !hits.containsKey(child.absolutePath)) {
                val ref = localProvider.toFileReference(child)
                hits.putIfAbsent(ref.uriOrPath, ScoredHit(ref, score))
                onHitAdded()
            }

            if (isDir) {
                if (!markDirVisitedIfSafe(child, visitedCanonicalDirs, canonicalRootPath)) continue
                val work = DirWorkItem(
                    dir = child,
                    relativeParentLower = name.lowercase(),
                    depth = 1,
                    insideHidden = isHidden
                )
                val lower = name.lowercase()
                when {
                    isHidden -> hiddenDirs.add(work)
                    lower == "android" -> androidDirs.add(work)
                    lower in HIGH_PRIORITY_TOP_FOLDERS -> highPriorityDirs.add(0, work)
                    else -> highPriorityDirs.add(work)
                }
            }
        }

        // Order: high-priority user folders first, then other user folders, then Android, then hidden
        val workQueue = ConcurrentLinkedDeque<DirWorkItem>()
        for (item in highPriorityDirs) workQueue.addLast(item)
        for (item in androidDirs) workQueue.addLast(item)
        for (item in hiddenDirs) workQueue.addLast(item)

        if (workQueue.isEmpty()) return true

        val workerTotal = minOf(WORKER_COUNT, maxOf(1, workQueue.size))
        val activeWorkers = AtomicInteger(workerTotal)

        coroutineScope {
            val jobs = (0 until workerTotal).map {
                async(Dispatchers.IO) {
                    val localStack = ArrayDeque<DirWorkItem>(32)
                    while (true) {
                        coroutineContext.ensureActive()
                        val current = if (localStack.isNotEmpty()) {
                            localStack.removeLast()
                        } else {
                            workQueue.pollFirst() ?: break
                        }

                        if (current.depth > MAX_WALK_DEPTH) continue
                        val children = runCatching { current.dir.listFiles() }.getOrNull() ?: continue
                        val parentNorm = normalizePath(current.dir.absolutePath)

                        for (child in children) {
                            coroutineContext.ensureActive()
                            val name = child.name
                            if (name.isEmpty() || name.equals(TRASH_DIR_NAME, ignoreCase = true)) continue
                            val isHidden = current.insideHidden || name.startsWith(".")
                            if (!showHidden && isHidden) continue

                            val isDir = child.isDirectory
                            val absPath = normalizePath(child.absolutePath)

                            recordEntry(
                                collectedEntries = collectedEntries,
                                collectedCount = collectedCount,
                                cacheTruncated = cacheTruncated,
                                absolutePath = absPath,
                                parentPath = parentNorm,
                                name = name,
                                relativeParentLower = current.relativeParentLower,
                                isDirectory = isDir,
                                isHidden = isHidden
                            )

                            val score = scoreMatch(
                                name = name,
                                relativeParentPath = current.relativeParentLower,
                                queryTokens = tokens,
                                fullQueryLower = fullQueryLower,
                                isDirectChild = false,
                                isDirectory = isDir
                            )
                            if (score >= 0 && !hits.containsKey(child.absolutePath)) {
                                val ref = localProvider.toFileReference(child)
                                hits.putIfAbsent(ref.uriOrPath, ScoredHit(ref, score))
                                onHitAdded()
                            }

                            if (isDir && current.depth < MAX_WALK_DEPTH) {
                                if (!markDirVisitedIfSafe(child, visitedCanonicalDirs, canonicalRootPath)) continue
                                val nextRelParent = if (current.relativeParentLower.isEmpty()) {
                                    name.lowercase()
                                } else {
                                    "${current.relativeParentLower}/${name.lowercase()}"
                                }
                                val nextItem = DirWorkItem(
                                    dir = child,
                                    relativeParentLower = nextRelParent,
                                    depth = current.depth + 1,
                                    insideHidden = isHidden
                                )
                                // Share subdirectories across idle workers when global queue is low
                                if (workQueue.size < workerTotal * 2) {
                                    workQueue.addLast(nextItem)
                                } else {
                                    localStack.addLast(nextItem)
                                }
                            }
                        }
                    }
                    activeWorkers.decrementAndGet()
                }
            }
            jobs.awaitAll()
        }

        return true
    }

    private fun recordEntry(
        collectedEntries: ConcurrentLinkedDeque<IndexedEntry>,
        collectedCount: AtomicInteger,
        cacheTruncated: AtomicBoolean,
        absolutePath: String,
        parentPath: String,
        name: String,
        relativeParentLower: String,
        isDirectory: Boolean,
        isHidden: Boolean
    ) {
        if (cacheTruncated.get()) return
        val newCount = collectedCount.incrementAndGet()
        if (newCount > MAX_CACHED_ENTRIES) {
            cacheTruncated.set(true)
            return
        }
        collectedEntries.addLast(
            IndexedEntry(
                absolutePath = absolutePath,
                parentPath = parentPath,
                name = name,
                lowerName = name.lowercase(),
                relativeParentLower = relativeParentLower,
                isDirectory = isDirectory,
                isHidden = isHidden
            )
        )
    }

    private fun markDirVisitedIfSafe(
        dir: File,
        visitedCanonicalDirs: MutableSet<String>,
        rootCanonicalNorm: String
    ): Boolean {
        val isSymlink = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { Files.isSymbolicLink(dir.toPath()) }.getOrDefault(false)
        } else {
            val canon = runCatching { dir.canonicalPath }.getOrNull()
            canon != null && canon != dir.absolutePath
        }
        if (!isSymlink) {
            // Normal non-symlink directory: avoid extra canonicalPath syscall per folder
            return true
        }
        val canonical = runCatching { dir.canonicalPath }.getOrNull() ?: return false
        val canonNorm = normalizePath(canonical)
        val dirNorm = normalizePath(dir.absolutePath)
        val rootNorm = normalizePath(rootCanonicalNorm)
        if (canonNorm != rootNorm && !canonNorm.startsWith("$rootNorm/")) {
            return false
        }
        if (dirNorm == canonNorm || dirNorm.startsWith("$canonNorm/")) {
            return false
        }
        return visitedCanonicalDirs.add(canonNorm)
    }

    private fun isRelativePathHidden(relPath: String): Boolean {
        if (relPath.startsWith(".")) return true
        return relPath.contains("/.")
    }

    private fun escapeSqlLike(input: String): String {
        val sb = StringBuilder(input.length + 4)
        for (ch in input) {
            when (ch) {
                '\\', '%', '_' -> {
                    sb.append('\\')
                    sb.append(ch)
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Bounded, cancellable recursive BFS search for Storage Access Framework (SAF / SD card) folders.
     */
    suspend fun searchSafDirectory(
        safProvider: SafDocumentProvider,
        rootDirectory: FileReference,
        query: String,
        directChildren: List<FileReference> = emptyList(),
        showHidden: Boolean = false,
        maxResults: Int = 300,
        onPartialResults: (List<FileReference>) -> Unit = {}
    ): List<FileReference> = withContext(Dispatchers.IO) {
        val tokens = tokenizeQuery(query)
        val fullQueryLower = query.trim().lowercase()
        if (tokens.isEmpty()) return@withContext emptyList()

        val hits = LinkedHashMap<String, ScoredHit>()
        var lastEmit = 0L

        fun rankedNow(): List<FileReference> = hits.values
            .sortedWith(
                Comparator<ScoredHit> { a, b ->
                    val diff = b.score.compareTo(a.score)
                    if (diff != 0) diff else NaturalOrderComparator.compare(a.file.displayName, b.file.displayName)
                }
            )
            .take(maxResults)
            .map { it.file }

        val queue = ArrayDeque<Triple<FileReference, String, Int>>()
        val visitedUris = HashSet<String>()
        visitedUris.add(rootDirectory.uriOrPath)

        // Immediate direct children first
        if (directChildren.isNotEmpty()) {
            for (child in directChildren) {
                if (!showHidden && child.isHidden) continue
                val score = scoreMatch(
                    name = child.displayName,
                    relativeParentPath = "",
                    queryTokens = tokens,
                    fullQueryLower = fullQueryLower,
                    isDirectChild = true,
                    isDirectory = child.isDirectory
                )
                if (score >= 0) {
                    hits[child.uriOrPath] = ScoredHit(child, score)
                }
                if (child.isDirectory && visitedUris.add(child.uriOrPath)) {
                    queue.addLast(Triple(child, child.displayName.lowercase(), 1))
                }
            }
            if (hits.isNotEmpty()) {
                lastEmit = System.currentTimeMillis()
                onPartialResults(rankedNow())
            }
        } else {
            queue.addLast(Triple(rootDirectory, "", 0))
        }

        var visitedCount = directChildren.size
        while (queue.isNotEmpty() && visitedCount < SAF_MAX_VISITED) {
            coroutineContext.ensureActive()
            val (dir, relParent, depth) = queue.removeFirst()
            if (depth > SAF_MAX_DEPTH) continue

            val children = safProvider.listChildren(dir, showHidden).getOrNull() ?: continue
            for (child in children) {
                coroutineContext.ensureActive()
                visitedCount++
                if (!showHidden && child.isHidden) continue
                val score = scoreMatch(
                    name = child.displayName,
                    relativeParentPath = relParent,
                    queryTokens = tokens,
                    fullQueryLower = fullQueryLower,
                    isDirectChild = depth == 0,
                    isDirectory = child.isDirectory
                )
                if (score >= 0) {
                    hits[child.uriOrPath] = ScoredHit(child, score)
                }
                if (child.isDirectory && depth < SAF_MAX_DEPTH && visitedUris.add(child.uriOrPath)) {
                    val nextRel = if (relParent.isEmpty()) child.displayName.lowercase() else "$relParent/${child.displayName.lowercase()}"
                    queue.addLast(Triple(child, nextRel, depth + 1))
                }
                if (visitedCount >= SAF_MAX_VISITED) break
            }

            val now = System.currentTimeMillis()
            if (now - lastEmit >= PROGRESS_EMIT_INTERVAL_MS && hits.isNotEmpty()) {
                lastEmit = now
                onPartialResults(rankedNow())
            }
        }

        val finalRanked = rankedNow()
        onPartialResults(finalRanked)
        finalRanked
    }
}
