package com.example.core.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.formatByteSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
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

val PLAYLIST_EXTENSIONS = setOf("m3u", "m3u8")

val PLAYLIST_MIME_TYPES = setOf(
    "audio/x-mpegurl",
    "audio/mpegurl",
    "application/vnd.apple.mpegurl",
    "application/x-mpegurl"
)

fun isPlaylistFile(extension: String, mimeType: String): Boolean {
    val ext = extension.lowercase(Locale.ROOT)
    val mime = mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
    return ext in PLAYLIST_EXTENSIONS || mime in PLAYLIST_MIME_TYPES
}

fun isPlaylistFileReference(item: FileReference): Boolean {
    if (item.isDirectory) return false
    return isPlaylistFile(item.extension, item.mimeType)
}

fun isAudioFileReference(item: FileReference): Boolean {
    if (item.isDirectory) return false
    if (isPlaylistFileReference(item)) return false
    val ext = item.extension.lowercase(Locale.ROOT)
    return ext in FileCategory.AUDIO.extensions || item.mimeType.startsWith("audio/", ignoreCase = true)
}

fun isVideoFileReference(item: FileReference): Boolean {
    if (item.isDirectory) return false
    if (isPlaylistFileReference(item)) return false
    val ext = item.extension.lowercase(Locale.ROOT)
    return ext in FileCategory.VIDEOS.extensions || item.mimeType.startsWith("video/", ignoreCase = true)
}

data class ParsedM3uEntry(
    val rawTarget: String,
    val displayTitle: String? = null
)

data class ParsedM3uPlaylist(
    val title: String? = null,
    val entries: List<ParsedM3uEntry> = emptyList()
)

data class ResolvedM3uPlaylist(
    val title: String? = null,
    val playableItems: List<FileReference> = emptyList(),
    val missingCount: Int = 0,
    val remoteCount: Int = 0,
    val oversized: Boolean = false,
    val unreadable: Boolean = false
) {
    val isPrimaryVideo: Boolean
        get() = playableItems.firstOrNull()?.let { isVideoFileReference(it) } == true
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
     * Converts a local filesystem path into an RFC 3986 `file://` URI so external players
     * (notably libVLC/VLC opening a `.m3u` via a `content://` FD) treat entries as absolute
     * file URIs instead of concatenating them onto `fd://124/`. Existing URI schemes are kept.
     */
    fun formatM3uEntryTarget(rawPath: String): String {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return trimmed
        if (trimmed.contains("://")) return trimmed
        if (!trimmed.startsWith("/")) return trimmed
        val bytes = trimmed.toByteArray(Charsets.UTF_8)
        val out = StringBuilder("file://".length + bytes.size + 16)
        out.append("file://")
        for (b in bytes) {
            val u = b.toInt() and 0xFF
            val isSafe = (u in 'A'.code..'Z'.code) ||
                (u in 'a'.code..'z'.code) ||
                (u in '0'.code..'9'.code) ||
                u == '-'.code || u == '.'.code || u == '_'.code || u == '~'.code || u == '/'.code
            if (isSafe) {
                out.append(u.toChar())
            } else {
                out.append('%')
                out.append("0123456789ABCDEF"[u ushr 4])
                out.append("0123456789ABCDEF"[u and 0x0F])
            }
        }
        return out.toString()
    }

    /**
     * Normalizes schemeless absolute local paths inside an existing `.m3u`/`.m3u8` file to
     * `file://` URIs. Returns `null` if no line needed rewriting.
     */
    fun normalizeM3uForExternalPlayer(rawContent: String): String? {
        var changed = false
        val cleaned = rawContent.removePrefix("\uFEFF")
        val sb = StringBuilder(cleaned.length + 64)
        for (line in cleaned.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.startsWith("/") && !trimmed.contains("://")) {
                sb.appendLine(formatM3uEntryTarget(trimmed))
                changed = true
            } else {
                sb.appendLine(line)
            }
        }
        return if (changed) sb.toString() else null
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
            sb.appendLine(formatM3uEntryTarget(path))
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

    /**
     * Parses UTF-8 M3U/M3U8 playlist text (stripping BOM, supporting CRLF/LF/CR, `#PLAYLIST:`,
     * and `#EXTINF:` titles) without crashing on malformed lines.
     */
    fun parseM3uContent(rawContent: String, maxEntries: Int = 2_000): ParsedM3uPlaylist {
        val cleaned = rawContent.removePrefix("\uFEFF")
        val entries = mutableListOf<ParsedM3uEntry>()
        var playlistTitle: String? = null
        var pendingTitle: String? = null
        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                when {
                    line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                        playlistTitle = line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                    }
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val afterComma = line.substringAfter(',', "")
                        pendingTitle = afterComma.trim().takeIf { it.isNotEmpty() }
                    }
                }
                continue
            }
            entries.add(ParsedM3uEntry(rawTarget = line, displayTitle = pendingTitle))
            pendingTitle = null
            if (entries.size >= maxEntries) break
        }
        return ParsedM3uPlaylist(title = playlistTitle, entries = entries)
    }

    internal fun decodeFileUriPath(rawTarget: String): String {
        if (!rawTarget.startsWith("file://", ignoreCase = true)) {
            return rawTarget
        }
        val afterScheme = rawTarget.substring(7)
        val stripped = if (afterScheme.startsWith("localhost/", ignoreCase = true)) {
            afterScheme.substring(9)
        } else {
            afterScheme
        }
        if ('%' !in stripped) return stripped
        val out = ByteArrayOutputStream(stripped.length)
        var i = 0
        while (i < stripped.length) {
            val ch = stripped[i]
            if (ch == '%' && i + 2 < stripped.length) {
                val hi = stripped[i + 1].digitToIntOrNull(16)
                val lo = stripped[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    out.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            out.write(ch.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun isRemoteStreamUri(target: String): Boolean {
        val lower = target.lowercase(Locale.ROOT)
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("mms://")
    }

    private fun mediaMimeForExtension(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
        "mp4", "m4v", "f4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "flv" -> "video/x-flv"
        "ts", "m2ts", "mts" -> "video/mp2t"
        "mpg", "mpeg", "vob" -> "video/mpeg"
        "ogv" -> "video/ogg"
        "wmv" -> "video/x-ms-wmv"
        "rm", "rmvb" -> "video/vnd.rn-realvideo"
        "mp3" -> "audio/mpeg"
        "m4a", "m4b" -> "audio/mp4"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "aac" -> "audio/aac"
        "wma" -> "audio/x-ms-wma"
        "amr" -> "audio/amr"
        "mid", "midi" -> "audio/midi"
        "aiff", "aif" -> "audio/aiff"
        "mka" -> "audio/x-matroska"
        else -> when {
            ext.lowercase(Locale.ROOT) in FileCategory.VIDEOS.extensions -> "video/*"
            ext.lowercase(Locale.ROOT) in FileCategory.AUDIO.extensions -> "audio/*"
            else -> "application/octet-stream"
        }
    }

    /**
     * Pure-JVM resolver for local `.m3u` / `.m3u8` files (#54). Preserves playlist order,
     * supports absolute paths, `file://` URIs, and relative paths, and excludes non-media
     * or missing targets so ExoPlayer never crashes with `Source error`.
     */
    fun resolveLocalM3uPlaylist(
        playlistFile: File,
        maxFileBytes: Long = 2L * 1024L * 1024L,
        maxEntries: Int = 2_000
    ): ResolvedM3uPlaylist {
        if (!playlistFile.exists() || !playlistFile.isFile) {
            return ResolvedM3uPlaylist(unreadable = true)
        }
        if (playlistFile.length() > maxFileBytes) {
            return ResolvedM3uPlaylist(oversized = true)
        }
        val text = runCatching { playlistFile.readText(Charsets.UTF_8) }.getOrNull()
            ?: return ResolvedM3uPlaylist(unreadable = true)
        return resolveParsedM3uEntries(
            parsed = parseM3uContent(text, maxEntries = maxEntries),
            baseDir = playlistFile.parentFile,
            contentResolverFallback = null
        )
    }

    suspend fun resolveM3uPlaylist(
        context: Context,
        item: FileReference,
        maxFileBytes: Long = 2L * 1024L * 1024L,
        maxEntries: Int = 2_000
    ): ResolvedM3uPlaylist = withContext(Dispatchers.IO) {
        val localBacking = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (item.providerType == ProviderType.LOCAL && !item.uriOrPath.startsWith("content://")) {
                item.uriOrPath
            } else null
        val localFile = localBacking?.let { File(it) }
        val text: String
        val baseDir: File?
        if (localFile != null && localFile.exists() && localFile.isFile) {
            if (localFile.length() > maxFileBytes) {
                return@withContext ResolvedM3uPlaylist(oversized = true)
            }
            text = runCatching { localFile.readText(Charsets.UTF_8) }.getOrNull()
                ?: return@withContext ResolvedM3uPlaylist(unreadable = true)
            baseDir = localFile.parentFile
        } else if (item.uriOrPath.startsWith("content://")) {
            val bytes = runCatching {
                val uri = Uri.parse(item.uriOrPath)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = stream.read(chunk)
                        if (read <= 0) break
                        total += read
                        if (total > maxFileBytes) {
                            return@withContext ResolvedM3uPlaylist(oversized = true)
                        }
                        buf.write(chunk, 0, read)
                    }
                    buf.toByteArray()
                }
            }.getOrNull() ?: return@withContext ResolvedM3uPlaylist(unreadable = true)
            text = bytes.toString(Charsets.UTF_8)
            baseDir = null
        } else {
            return@withContext ResolvedM3uPlaylist(unreadable = true)
        }

        resolveParsedM3uEntries(
            parsed = parseM3uContent(text, maxEntries = maxEntries),
            baseDir = baseDir,
            contentResolverFallback = { rawUri, entryTitle ->
                runCatching {
                    val uri = Uri.parse(rawUri)
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        var displayName = entryTitle ?: rawUri.substringAfterLast('/').ifBlank { "Track" }
                        var sizeBytes = afd.length.coerceAtLeast(0L)
                        val mime = context.contentResolver.getType(uri).orEmpty().ifBlank {
                            mediaMimeForExtension(displayName.substringAfterLast('.', ""))
                        }
                        context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                            null,
                            null,
                            null
                        )?.use { c ->
                            if (c.moveToFirst()) {
                                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                if (nameIdx >= 0) {
                                    c.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                                }
                                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                                    sizeBytes = c.getLong(sizeIdx).coerceAtLeast(0L)
                                }
                            }
                        }
                        val ref = FileReference(
                            providerType = ProviderType.SAF,
                            uriOrPath = rawUri,
                            displayName = displayName,
                            parentUriOrPath = null,
                            isDirectory = false,
                            sizeBytes = sizeBytes,
                            mimeType = mime
                        )
                        if (isAudioFileReference(ref) || isVideoFileReference(ref)) ref else null
                    }
                }.getOrNull()
            }
        )
    }

    private fun resolveParsedM3uEntries(
        parsed: ParsedM3uPlaylist,
        baseDir: File?,
        contentResolverFallback: ((String, String?) -> FileReference?)?
    ): ResolvedM3uPlaylist {
        val playable = mutableListOf<FileReference>()
        var missing = 0
        var remote = 0
        for (entry in parsed.entries) {
            val target = entry.rawTarget
            when {
                isRemoteStreamUri(target) -> remote++
                target.startsWith("content://", ignoreCase = true) -> {
                    val resolved = contentResolverFallback?.invoke(target, entry.displayTitle)
                    if (resolved != null) playable.add(resolved) else missing++
                }
                else -> {
                    val decodedPath = decodeFileUriPath(target)
                    val candidate = if (decodedPath.startsWith("/")) {
                        File(decodedPath)
                    } else if (baseDir != null) {
                        File(baseDir, decodedPath)
                    } else {
                        null
                    }
                    if (candidate != null && candidate.exists() && candidate.isFile) {
                        val ext = candidate.extension.lowercase(Locale.ROOT)
                        val ref = FileReference(
                            providerType = ProviderType.LOCAL,
                            uriOrPath = candidate.absolutePath,
                            displayName = candidate.name,
                            parentUriOrPath = candidate.parent,
                            isDirectory = false,
                            sizeBytes = candidate.length().coerceAtLeast(0L),
                            lastModifiedEpochMs = candidate.lastModified().coerceAtLeast(0L),
                            mimeType = mediaMimeForExtension(ext)
                        )
                        if (isAudioFileReference(ref) || isVideoFileReference(ref)) {
                            playable.add(ref)
                        } else {
                            missing++
                        }
                    } else {
                        missing++
                    }
                }
            }
        }
        return ResolvedM3uPlaylist(
            title = parsed.title,
            playableItems = playable,
            missingCount = missing,
            remoteCount = remote
        )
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
