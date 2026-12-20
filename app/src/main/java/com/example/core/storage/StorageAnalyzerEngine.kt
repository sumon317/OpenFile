package com.example.core.storage

import android.os.StatFs
import com.example.core.filesystem.ChecksumAndDuplicateEngine
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.filesystem.RootFileSystemProvider
import com.example.core.filesystem.SafDocumentProvider
import com.example.core.filesystem.VirtualFileSystemProvider
import com.example.core.shizuku.ShizukuFileSystemProvider
import com.example.core.model.CategoryUsageBucket
import com.example.core.model.FileCategory
import com.example.core.model.FileModifiedRangeBucket
import com.example.core.model.FileReference
import com.example.core.model.FileSizeRangeBucket
import com.example.core.model.ModifiedDateUsageBucket
import com.example.core.model.SizeRangeUsageBucket
import com.example.core.model.StorageAnalysisReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.EnumMap
import kotlin.coroutines.coroutineContext

/**
 * Asynchronous, cancellable storage analyzer engine.
 * Calculates category breakdowns, file size tiers, modification date distribution,
 * largest files, largest directories, extension statistics, and duplicate file groups
 * without blocking the UI thread.
 */
class StorageAnalyzerEngine(
    private val localProvider: LocalFileSystemProvider,
    private val safProvider: SafDocumentProvider? = null,
    private val shizukuProvider: ShizukuFileSystemProvider? = null,
    private val rootProvider: RootFileSystemProvider? = null
) {

    suspend fun analyzeDirectory(
        rootDir: File,
        includeDuplicateScan: Boolean = true,
        onProgress: (scannedFiles: Int, scannedBytes: Long, currentPath: String) -> Unit = { _, _, _ -> }
    ): Result<StorageAnalysisReport> = withContext(Dispatchers.IO) {
        runCatching {
            val scanTimestampMs = System.currentTimeMillis()
            val stat = runCatching { StatFs(rootDir.absolutePath) }.getOrNull()
            val totalCapacity = stat?.totalBytes ?: (64L * 1024 * 1024 * 1024)
            val freeCapacity = stat?.availableBytes ?: (32L * 1024 * 1024 * 1024)
            val usedCapacity = (totalCapacity - freeCapacity).coerceAtLeast(0L)

            val allFiles = mutableListOf<FileReference>()
            val directorySizes = mutableMapOf<File, Long>()
            val extensionStats = mutableMapOf<String, Pair<Int, Long>>()

            var scannedFiles = 0
            var scannedDirs = 0
            var scannedBytes = 0L
            var lastProgressEmitMs = 0L

            val stack = ArrayDeque<File>()
            val visitedCanonicalDirs = HashSet<String>()
            val rootCanonical = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
            visitedCanonicalDirs.add(rootCanonical)
            stack.add(rootDir)

            while (stack.isNotEmpty()) {
                coroutineContext.ensureActive()
                val dir = stack.removeLast()
                scannedDirs++
                val children = dir.listFiles() ?: continue
                var directBytes = 0L

                for (child in children) {
                    coroutineContext.ensureActive()
                    if (child.isDirectory) {
                        if (!localProvider.isRestrictedAndroidDirectory(child)) {
                            val childCanonical = runCatching { child.canonicalPath }.getOrNull()
                            val rootPrefix = rootCanonical.trimEnd(File.separatorChar) + File.separator
                            val withinRoot = childCanonical != null && (childCanonical == rootCanonical || childCanonical.startsWith(rootPrefix))
                            if (withinRoot && visitedCanonicalDirs.add(childCanonical!!)) {
                                stack.add(child)
                            }
                        } else if (child.name.equals("obb", ignoreCase = true)) {
                            // Include Android/obb game expansion files when Shizuku, SAF, or Root access is available
                            val obbBytes = scanRestrictedObbDirectory(
                                obbDir = child,
                                primaryRootPath = rootDir.absolutePath,
                                allFiles = allFiles,
                                extensionStats = extensionStats,
                                directorySizes = directorySizes,
                                onFileCounted = { size, name ->
                                    scannedFiles++
                                    scannedBytes += size
                                    val now = System.currentTimeMillis()
                                    if (scannedFiles % 10 == 0 && now - lastProgressEmitMs >= 100L) {
                                        lastProgressEmitMs = now
                                        onProgress(scannedFiles, scannedBytes, name)
                                    }
                                }
                            )
                            directBytes += obbBytes
                        }
                    } else {
                        val ref = localProvider.toFileReference(child)
                        val size = ref.sizeBytes
                        scannedFiles++
                        scannedBytes += size
                        directBytes += size
                        allFiles.add(ref)

                        // Extension bucket
                        val extKey = if (ref.extension.isBlank()) "(no ext)" else ".${ref.extension}"
                        val prevExt = extensionStats[extKey] ?: (0 to 0L)
                        extensionStats[extKey] = (prevExt.first + 1) to (prevExt.second + size)

                        if (scannedFiles % 25 == 0) {
                            val now = System.currentTimeMillis()
                            if (now - lastProgressEmitMs >= 100L) {
                                lastProgressEmitMs = now
                                onProgress(scannedFiles, scannedBytes, child.name)
                            }
                        }
                    }
                }

                // Accumulate size up to rootDir
                var ancestor: File? = dir
                while (ancestor != null && ancestor.absolutePath.startsWith(rootDir.absolutePath)) {
                    directorySizes[ancestor] = (directorySizes[ancestor] ?: 0L) + directBytes
                    if (ancestor == rootDir) break
                    ancestor = ancestor.parentFile
                }
            }

            val breakdown = buildBreakdownBuckets(allFiles, scanTimestampMs)

            val largestFiles = allFiles.sortedByDescending { it.sizeBytes }.take(200)
            val largestDirs = directorySizes.entries
                .filter { it.key != rootDir }
                .sortedByDescending { it.value }
                .take(100)
                .map { localProvider.toFileReference(it.key).copy(sizeBytes = it.value) to it.value }

            val topExtensions = extensionStats.entries
                .sortedByDescending { it.value.second }
                .take(15)
                .map { Triple(it.key, it.value.first, it.value.second) }

            val duplicateGroups = if (includeDuplicateScan) {
                ChecksumAndDuplicateEngine.findDuplicates(allFiles, localProvider)
            } else {
                emptyList()
            }

            StorageAnalysisReport(
                rootPath = rootDir.absolutePath,
                totalBytes = totalCapacity,
                usedBytes = usedCapacity.coerceAtLeast(scannedBytes),
                freeBytes = freeCapacity,
                scannedFilesCount = scannedFiles,
                scannedDirectoriesCount = scannedDirs,
                categoryBuckets = breakdown.categoryBuckets,
                largestFiles = largestFiles,
                largestDirectories = largestDirs,
                extensionDistribution = topExtensions,
                duplicateGroups = duplicateGroups,
                sizeBuckets = breakdown.sizeBuckets,
                modifiedDateBuckets = breakdown.modifiedDateBuckets,
                scannedAtMs = scanTimestampMs
            )
        }
    }

    data class BreakdownResult(
        val categoryBuckets: List<CategoryUsageBucket>,
        val sizeBuckets: List<SizeRangeUsageBucket>,
        val modifiedDateBuckets: List<ModifiedDateUsageBucket>
    )

    companion object {
        private val CATEGORY_COLOR_MAP = mapOf(
            "Images" to 0xFF00897B,
            "Videos" to 0xFFE53935,
            "Audio" to 0xFF8E24AA,
            "Documents" to 0xFF3949AB,
            "Archives" to 0xFFE37400,
            "Applications" to 0xFF2E7D32,
            "Other" to 0xFF546E7A
        )

        /**
         * Pure aggregation function that classifies scanned files into Type, Size Range,
         * and Modification Date buckets for visual disk usage charts.
         */
        fun buildBreakdownBuckets(
            files: List<FileReference>,
            referenceNowMs: Long = System.currentTimeMillis()
        ): BreakdownResult {
            val categoryTotals = mutableMapOf<String, Pair<Long, Int>>()
            val sizeTotals = EnumMap<FileSizeRangeBucket, Pair<Long, Int>>(FileSizeRangeBucket::class.java)
            val dateTotals = EnumMap<FileModifiedRangeBucket, Pair<Long, Int>>(FileModifiedRangeBucket::class.java)

            var totalBytes = 0L
            var totalFiles = 0

            for (ref in files) {
                if (ref.isDirectory) continue
                val size = ref.sizeBytes.coerceAtLeast(0L)
                totalBytes += size
                totalFiles++

                val catName = FileCategory.categorize(ref)?.title ?: "Other"
                val prevCat = categoryTotals[catName] ?: (0L to 0)
                categoryTotals[catName] = (prevCat.first + size) to (prevCat.second + 1)

                val sizeBucket = FileSizeRangeBucket.classify(size)
                val prevSize = sizeTotals[sizeBucket] ?: (0L to 0)
                sizeTotals[sizeBucket] = (prevSize.first + size) to (prevSize.second + 1)

                val dateBucket = FileModifiedRangeBucket.classify(ref.lastModifiedEpochMs, referenceNowMs)
                val prevDate = dateTotals[dateBucket] ?: (0L to 0)
                dateTotals[dateBucket] = (prevDate.first + size) to (prevDate.second + 1)
            }

            val bytesDenom = totalBytes.coerceAtLeast(1L).toFloat()
            val filesDenom = totalFiles.coerceAtLeast(1).toFloat()

            val categoryBuckets = categoryTotals.entries
                .sortedByDescending { it.value.first }
                .map { (name, pair) ->
                    CategoryUsageBucket(
                        categoryName = name,
                        bytesUsed = pair.first,
                        fileCount = pair.second,
                        fractionOfTotal = (pair.first.toFloat() / bytesDenom).coerceIn(0f, 1f),
                        colorHex = CATEGORY_COLOR_MAP[name] ?: 0xFF0B57D0
                    )
                }

            val sizeBuckets = FileSizeRangeBucket.entries.map { tier ->
                val (bytes, count) = sizeTotals[tier] ?: (0L to 0)
                SizeRangeUsageBucket(
                    range = tier,
                    bytesUsed = bytes,
                    fileCount = count,
                    fractionOfBytes = (bytes.toFloat() / bytesDenom).coerceIn(0f, 1f),
                    fractionOfFiles = (count.toFloat() / filesDenom).coerceIn(0f, 1f)
                )
            }

            val modifiedDateBuckets = FileModifiedRangeBucket.entries.map { tier ->
                val (bytes, count) = dateTotals[tier] ?: (0L to 0)
                ModifiedDateUsageBucket(
                    range = tier,
                    bytesUsed = bytes,
                    fileCount = count,
                    fractionOfBytes = (bytes.toFloat() / bytesDenom).coerceIn(0f, 1f),
                    fractionOfFiles = (count.toFloat() / filesDenom).coerceIn(0f, 1f)
                )
            }

            return BreakdownResult(
                categoryBuckets = categoryBuckets,
                sizeBuckets = sizeBuckets,
                modifiedDateBuckets = modifiedDateBuckets
            )
        }
    }

    private suspend fun scanRestrictedObbDirectory(
        obbDir: File,
        primaryRootPath: String,
        allFiles: MutableList<FileReference>,
        extensionStats: MutableMap<String, Pair<Int, Long>>,
        directorySizes: MutableMap<File, Long>,
        onFileCounted: (sizeBytes: Long, fileName: String) -> Unit
    ): Long {
        val providerAndRoot: Pair<VirtualFileSystemProvider, FileReference>? = when {
            shizukuProvider != null && shizukuProvider.shizukuManager.isReady() ->
                shizukuProvider to shizukuProvider.toShizukuReference(obbDir.absolutePath, isDirectory = true)
            safProvider != null -> {
                val granted = safProvider.findGrantedSafReferenceForLocalPath(obbDir.absolutePath, primaryRootPath)
                if (granted != null) safProvider to granted else null
            }
            rootProvider != null && rootProvider.isRootAvailable() ->
                rootProvider to rootProvider.toRootReference(obbDir.absolutePath, isDirectory = true)
            else -> null
        }

        val rootsToWalk = mutableListOf<Pair<VirtualFileSystemProvider, FileReference>>()
        if (providerAndRoot != null) {
            rootsToWalk.add(providerAndRoot)
        } else if (safProvider != null) {
            val grantedChildren = safProvider.findChildSafGrantsForParentLocalPath(obbDir.absolutePath, primaryRootPath)
            for (pkgName in grantedChildren) {
                if (pkgName == "*") continue
                val childRef = safProvider.findGrantedSafReferenceForLocalPath("${obbDir.absolutePath}/$pkgName", primaryRootPath)
                if (childRef != null) {
                    rootsToWalk.add(safProvider to childRef)
                }
            }
        }
        if (rootsToWalk.isEmpty()) return 0L

        var totalObbBytes = 0L
        var visitedDirs = 0
        val maxDirs = 200
        for ((provider, startRef) in rootsToWalk) {
            val queue = ArrayDeque<Pair<FileReference, Int>>()
            queue.add(startRef to 0)
            while (queue.isNotEmpty() && visitedDirs < maxDirs) {
                coroutineContext.ensureActive()
                val (dirRef, depth) = queue.removeFirst()
                visitedDirs++
                val children = provider.listChildren(dirRef, showHidden = false).getOrNull() ?: continue
                for (child in children) {
                    if (child.isDirectory) {
                        if (depth < 4) queue.add(child to (depth + 1))
                    } else {
                        val size = child.sizeBytes.coerceAtLeast(0L)
                        totalObbBytes += size
                        allFiles.add(child)
                        val extKey = if (child.extension.isBlank()) "(no ext)" else ".${child.extension}"
                        val prev = extensionStats[extKey] ?: (0 to 0L)
                        extensionStats[extKey] = (prev.first + 1) to (prev.second + size)
                        onFileCounted(size, child.displayName)
                    }
                }
            }
        }
        if (totalObbBytes > 0L) {
            directorySizes[obbDir] = (directorySizes[obbDir] ?: 0L) + totalObbBytes
        }
        return totalObbBytes
    }
}
