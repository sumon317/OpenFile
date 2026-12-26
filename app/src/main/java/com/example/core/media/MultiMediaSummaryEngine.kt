package com.example.core.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.formatByteSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlin.coroutines.coroutineContext

enum class MediaSummaryKind {
    MIXED,
    AUDIO,
    VIDEO
}

data class MultiItemSummary(
    val totalCount: Int,
    val fileCount: Int,
    val folderCount: Int,
    val totalBytes: Long,
    val extensionsSummary: String,
    val locationLabel: String,
    val latestModifiedMs: Long,
    val mediaKind: MediaSummaryKind,
    val combinedDurationMs: Long = 0L,
    val unreadableMediaCount: Int = 0,
    val formatsDetail: String = "",
    val recursiveFolderBytes: Long = 0L,
    val recursiveFileCount: Int = 0,
    val recursiveSubfolderCount: Int = 0,
    val folderScanTruncated: Boolean = false,
    val folderScanComplete: Boolean = false
)

data class RecursiveFolderStats(
    val totalBytes: Long,
    val fileCount: Int,
    val subfolderCount: Int,
    val truncated: Boolean
)

fun isAudioFileReference(item: FileReference): Boolean {
    if (item.isDirectory) return false
    val ext = item.extension.lowercase()
    return ext in FileCategory.AUDIO.extensions || item.mimeType.startsWith("audio/", ignoreCase = true)
}

fun isVideoFileReference(item: FileReference): Boolean {
    if (item.isDirectory) return false
    val ext = item.extension.lowercase()
    return ext in FileCategory.VIDEOS.extensions || item.mimeType.startsWith("video/", ignoreCase = true)
}

/**
 * Pure JVM helper for aggregated properties, duration formatting, and M3U playlist export (#38, #39).
 */
object MultiMediaSummaryEngine {

    fun formatDurationHuman(totalDurationMs: Long): String {
        val totalSeconds = (totalDurationMs.coerceAtLeast(0L) / 1000L)
        if (totalSeconds <= 0L) return "Unknown"
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m ${seconds}s"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun formatExactBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val exact = NumberFormat.getIntegerInstance(Locale.US).format(safe)
        return "${formatByteSize(safe)} ($exact bytes)"
    }

    fun computeSharedLocationLabel(items: List<FileReference>): String {
        if (items.isEmpty()) return "Unknown"
        val parents = items.mapNotNull { item ->
            val raw = item.parentUriOrPath?.takeIf { it.isNotBlank() }
                ?: item.uriOrPath.substringBeforeLast('/', "").takeIf { it.isNotBlank() }
            raw?.replace('\\', '/')?.trimEnd('/')
        }.distinct()
        return when {
            parents.isEmpty() -> "Unknown"
            parents.size == 1 -> formatDisplayPath(parents.first())
            else -> "${parents.size} folders"
        }
    }

    private fun formatDisplayPath(path: String): String = when {
        path == "/storage/emulated/0" || path == "/sdcard" -> "Internal Storage"
        path.startsWith("/storage/emulated/0/") ->
            "Internal Storage › " + path.removePrefix("/storage/emulated/0/").replace("/", " › ")
        path.startsWith("/sdcard/") ->
            "Internal Storage › " + path.removePrefix("/sdcard/").replace("/", " › ")
        else -> path.replace("/", " › ").trimStart(' ', '›', ' ')
    }

    fun detectMediaKind(items: List<FileReference>): MediaSummaryKind {
        if (items.isEmpty()) return MediaSummaryKind.MIXED
        return when {
            items.all { isAudioFileReference(it) } -> MediaSummaryKind.AUDIO
            items.all { isVideoFileReference(it) } -> MediaSummaryKind.VIDEO
            else -> MediaSummaryKind.MIXED
        }
    }

    fun buildBaseSummary(items: List<FileReference>): MultiItemSummary {
        val fileCount = items.count { !it.isDirectory }
        val folderCount = items.count { it.isDirectory }
        val totalBytes = items.filter { !it.isDirectory }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val latestModified = items.maxOfOrNull { it.lastModifiedEpochMs } ?: 0L
        val extSummary = items
            .filter { !it.isDirectory }
            .mapNotNull { it.extension.takeIf { ext -> ext.isNotBlank() }?.uppercase() }
            .distinct()
            .take(5)
            .joinToString(", ")
        return MultiItemSummary(
            totalCount = items.size,
            fileCount = fileCount,
            folderCount = folderCount,
            totalBytes = totalBytes,
            extensionsSummary = extSummary,
            locationLabel = computeSharedLocationLabel(items),
            latestModifiedMs = latestModified,
            mediaKind = detectMediaKind(items)
        )
    }

    /**
     * Generates a standard UTF-8 M3U playlist containing only non-directory items.
     */
    fun buildM3uPlaylistContent(items: List<FileReference>, playlistTitle: String = ""): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        val cleanTitle = playlistTitle.replace('\n', ' ').replace('\r', ' ').trim()
        if (cleanTitle.isNotEmpty()) {
            sb.appendLine("#PLAYLIST:$cleanTitle")
        }
        items.filter { !it.isDirectory }.forEach { item ->
            val safeName = item.displayName.replace('\n', ' ').replace('\r', ' ')
            val path = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: item.uriOrPath
            sb.appendLine("#EXTINF:-1,$safeName")
            sb.appendLine(path)
        }
        return sb.toString()
    }

    fun sanitizePlaylistFileName(rawName: String): String {
        val stripped = rawName
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_")
            .trim()
            .trim('.')
            .ifBlank { "OpenFile_Playlist" }
        return if (stripped.endsWith(".m3u", ignoreCase = true) || stripped.endsWith(".m3u8", ignoreCase = true)) {
            stripped
        } else {
            "$stripped.m3u"
        }
    }

    fun formatBitrateLabel(bitratesBps: Collection<Int>): String? {
        val valid = bitratesBps.filter { it > 0 }.map { it / 1000 }.distinct().sortedDescending()
        if (valid.isEmpty()) return null
        return valid.take(3).joinToString(" / ") { "$it kbps" }
    }

    /**
     * Walks one or more local directories iteratively (symlink-safe, bounded, cancellable)
     * to compute combined recursive size and item counts for Selection Summary (#53).
     */
    suspend fun computeRecursiveFolderStats(
        directories: List<File>,
        maxFiles: Int = 100_000
    ): RecursiveFolderStats {
        var totalBytes = 0L
        var fileCount = 0
        var subfolderCount = 0
        var truncated = false
        val visitedDirs = HashSet<String>()
        val stack = ArrayDeque<File>()
        directories.forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                val canon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                if (visitedDirs.add(canon)) {
                    stack.add(dir)
                }
            }
        }
        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                val isLink = runCatching {
                    java.nio.file.Files.isSymbolicLink(child.toPath())
                }.getOrDefault(false)
                if (isLink) continue
                if (child.isDirectory) {
                    val canon = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    if (visitedDirs.add(canon)) {
                        subfolderCount++
                        stack.add(child)
                    }
                } else if (child.isFile) {
                    totalBytes += child.length().coerceAtLeast(0L)
                    fileCount++
                    if (fileCount >= maxFiles) {
                        truncated = true
                        return RecursiveFolderStats(totalBytes, fileCount, subfolderCount, truncated)
                    }
                }
            }
        }
        return RecursiveFolderStats(totalBytes, fileCount, subfolderCount, truncated)
    }

    suspend fun loadEnrichedSummary(context: Context, items: List<FileReference>): MultiItemSummary =
        withContext(Dispatchers.IO) {
            val base = buildBaseSummary(items)
            val folderStats = if (base.folderCount > 0) {
                val localDirs = items.filter { it.isDirectory }.mapNotNull { item ->
                    val rawPath = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                        ?: if (item.providerType == ProviderType.LOCAL && !item.uriOrPath.startsWith("content://")) {
                            item.uriOrPath
                        } else null
                    rawPath?.let { File(it) }?.takeIf { it.exists() && it.isDirectory }
                }
                if (localDirs.isNotEmpty()) computeRecursiveFolderStats(localDirs) else null
            } else null
            val baseWithFolders = if (folderStats != null) {
                base.copy(
                    recursiveFolderBytes = folderStats.totalBytes,
                    recursiveFileCount = folderStats.fileCount,
                    recursiveSubfolderCount = folderStats.subfolderCount,
                    folderScanTruncated = folderStats.truncated,
                    folderScanComplete = true
                )
            } else base

            if (base.mediaKind == MediaSummaryKind.MIXED) return@withContext baseWithFolders

            var totalDurationMs = 0L
            var unreadableCount = 0
            val codecs = LinkedHashSet<String>()
            val resolutions = LinkedHashSet<String>()
            val bitrates = mutableListOf<Int>()
            var channelsLabel: String? = null

            for (item in items) {
                val localPath = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                    ?: if (item.providerType == ProviderType.LOCAL && !item.uriOrPath.startsWith("content://")) item.uriOrPath else null
                val localFile = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile }
                val retriever = MediaMetadataRetriever()
                var durationFound = false
                try {
                    val ready = runCatching {
                        if (localFile != null) retriever.setDataSource(localFile.absolutePath)
                        else retriever.setDataSource(context, Uri.parse(item.uriOrPath))
                    }.isSuccess
                    if (ready) {
                        val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                        if (dur > 0L) {
                            totalDurationMs += dur
                            durationFound = true
                        }
                        val br = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                            ?.toIntOrNull()
                        if (br != null && br > 0) bitrates += br
                        if (base.mediaKind == MediaSummaryKind.VIDEO) {
                            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                                ?.toIntOrNull() ?: 0
                            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                                ?.toIntOrNull() ?: 0
                            val minDim = minOf(w, h)
                            val maxDim = maxOf(w, h)
                            val tier = when {
                                maxDim >= 3800 || minDim >= 2100 -> "4K"
                                maxDim >= 1900 || minDim >= 1060 -> "1080p"
                                maxDim >= 1260 || minDim >= 700 -> "720p"
                                minDim >= 460 -> "480p"
                                w > 0 && h > 0 -> "${w}×${h}"
                                else -> null
                            }
                            if (tier != null) resolutions += tier
                        }
                    }
                } catch (_: Throwable) {
                    // Best effort — unreadable containers are counted gracefully below.
                } finally {
                    try { retriever.release() } catch (_: Throwable) {}
                }
                if (!durationFound) unreadableCount++

                val extractor = MediaExtractor()
                var pfd: android.os.ParcelFileDescriptor? = null
                try {
                    val ready = runCatching {
                        if (localFile != null) {
                            extractor.setDataSource(localFile.absolutePath)
                        } else {
                            pfd = context.contentResolver.openFileDescriptor(Uri.parse(item.uriOrPath), "r")
                            val fd = pfd?.fileDescriptor ?: error("no fd")
                            extractor.setDataSource(fd)
                        }
                    }.isSuccess
                    if (ready) {
                        val wantedPrefix = if (base.mediaKind == MediaSummaryKind.VIDEO) "video/" else "audio/"
                        for (i in 0 until extractor.trackCount) {
                            val format = runCatching { extractor.getTrackFormat(i) }.getOrNull() ?: continue
                            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                            if (mime.startsWith(wantedPrefix)) {
                                codecs += codecShortName(mime)
                                if (base.mediaKind == MediaSummaryKind.AUDIO && channelsLabel == null) {
                                    val ch = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                        runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrNull()
                                    } else null
                                    channelsLabel = when (ch) {
                                        1 -> "Mono"
                                        2 -> "Stereo"
                                        6 -> "5.1"
                                        else -> null
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Skip gracefully
                } finally {
                    try { extractor.release() } catch (_: Throwable) {}
                    try { pfd?.close() } catch (_: Throwable) {}
                }
            }

            val detailParts = buildList {
                if (base.extensionsSummary.isNotBlank()) add(base.extensionsSummary)
                if (resolutions.isNotEmpty()) add(resolutions.take(3).joinToString(" / "))
                formatBitrateLabel(bitrates)?.let { add(it) }
                if (codecs.isNotEmpty()) add(codecs.take(3).joinToString(" / "))
                if (channelsLabel != null) add(channelsLabel)
            }

            baseWithFolders.copy(
                combinedDurationMs = totalDurationMs,
                unreadableMediaCount = unreadableCount,
                formatsDetail = detailParts.joinToString(" • ")
            )
        }

    private fun codecShortName(mime: String): String = when (mime.lowercase()) {
        "video/avc" -> "H.264"
        "video/hevc" -> "H.265"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/av01" -> "AV1"
        "audio/mpeg" -> "MP3"
        "audio/mp4a-latm" -> "AAC"
        "audio/flac" -> "FLAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/raw" -> "PCM"
        else -> mime.substringAfter('/').uppercase()
    }
}
