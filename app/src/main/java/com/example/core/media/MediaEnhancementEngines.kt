package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.components.MediaThumbnailCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Strips a `file://` URI prefix into a plain local filesystem path when applicable,
 * leaving `content://` and already-normalized paths untouched.
 */
fun normalizeLocalMediaPath(raw: String): String {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("file://", ignoreCase = true)) return trimmed
    return runCatching { Uri.parse(trimmed).path?.takeIf { it.isNotBlank() } }.getOrNull()
        ?: trimmed.removePrefix("file://").removePrefix("FILE://")
}

/**
 * Cached metadata for video grid cards: duration and resolution badge (#10).
 */
data class VideoCardMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fallbackResolutionLabel: String? = null
) {
    val resolutionLabel: String?
        get() = VideoMetadataCache.resolutionBadgeForDimensions(width, height) ?: fallbackResolutionLabel

    val formattedDuration: String?
        get() = if (durationMs > 0L) VideoMetadataCache.formatDuration(durationMs) else null
}

object VideoMetadataCache {
    private val cache = object : LruCache<String, VideoCardMetadata>(300) {}
    private val failedKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    fun keyFor(file: FileReference): String =
        "vid_meta:${file.uriOrPath}:${file.lastModifiedEpochMs}:${file.sizeBytes}"

    fun get(file: FileReference): VideoCardMetadata? = cache.get(keyFor(file))

    fun hasFailed(file: FileReference): Boolean = failedKeys.contains(keyFor(file))

    fun clear() {
        cache.evictAll()
        failedKeys.clear()
    }

    private val FILENAME_RES_REGEX = Regex(
        """(?i)(?:^|[^a-z0-9])(4320p|8k|2160p|4k|uhd|1440p|2k|qhd|1080p|1080i|fhd|720p|540p|480p|360p|240p)(?:$|[^a-z0-9])"""
    )

    fun resolutionBadgeForDimensions(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return null
        val shortSide = min(width, height)
        val longSide = max(width, height)
        return when {
            shortSide >= 4300 || longSide >= 7600 -> "8K"
            shortSide >= 2100 || longSide >= 3800 -> "4K"
            shortSide >= 1400 || longSide >= 2500 -> "1440p"
            shortSide >= 1000 || longSide >= 1900 -> "1080p"
            shortSide >= 700 || longSide >= 1200 -> "720p"
            shortSide >= 460 -> "480p"
            shortSide >= 340 -> "360p"
            else -> "${shortSide}p"
        }
    }

    /**
     * Fallback resolution parser for video containers/remote streams where MediaMetadataRetriever
     * cannot extract frame dimensions (e.g. MKV/AVI/TS or SMB/FTP files).
     */
    fun parseResolutionFromFilename(fileName: String): String? {
        val token = FILENAME_RES_REGEX.find(fileName)?.groupValues?.getOrNull(1)?.lowercase() ?: return null
        return when (token) {
            "4320p", "8k" -> "8K"
            "2160p", "4k", "uhd" -> "4K"
            "1440p", "2k", "qhd" -> "1440p"
            "1080p", "1080i", "fhd" -> "1080p"
            "720p" -> "720p"
            "540p" -> "540p"
            "480p" -> "480p"
            "360p" -> "360p"
            "240p" -> "240p"
            else -> null
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    fun load(context: Context, file: FileReference): VideoCardMetadata? {
        val key = keyFor(file)
        cache.get(key)?.let { return it }
        if (failedKeys.contains(key)) return null

        val localPath = (file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (file.providerType == ProviderType.LOCAL) file.uriOrPath else null)
            ?.let(::normalizeLocalMediaPath)
        val isContentUri = file.uriOrPath.startsWith("content://", ignoreCase = true)

        val meta = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                when {
                    isContentUri -> retriever.setDataSource(context, Uri.parse(file.uriOrPath))
                    !localPath.isNullOrBlank() -> {
                        val localFile = File(localPath)
                        if (!localFile.exists() || !localFile.canRead()) return@runCatching null
                        retriever.setDataSource(localFile.absolutePath)
                    }
                    else -> return@runCatching null
                }
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val fallbackRes = if (width <= 0 || height <= 0) parseResolutionFromFilename(file.displayName) else null
                if (duration <= 0L && width <= 0 && height <= 0 && fallbackRes == null) null
                else VideoCardMetadata(
                    durationMs = duration,
                    width = width,
                    height = height,
                    fallbackResolutionLabel = fallbackRes
                )
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull() ?: parseResolutionFromFilename(file.displayName)?.let { fallbackRes ->
            VideoCardMetadata(durationMs = 0L, width = 0, height = 0, fallbackResolutionLabel = fallbackRes)
        }

        return if (meta != null) {
            cache.put(key, meta)
            meta
        } else {
            failedKeys.add(key)
            null
        }
    }
}

/**
 * Lightweight LRU cache for image card metadata (dimensions for resolution tier + megapixel
 * badges) read with `inJustDecodeBounds` so grid scrolling never decodes full bitmaps (#28).
 */
data class ImageCardMetadata(val width: Int, val height: Int)

object ImageMetadataCache {
    private val cache = object : LruCache<String, ImageCardMetadata>(400) {}
    private val failedKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    fun keyFor(file: FileReference): String =
        "img_meta:${file.uriOrPath}:${file.lastModifiedEpochMs}:${file.sizeBytes}"

    fun get(file: FileReference): ImageCardMetadata? = cache.get(keyFor(file))

    fun hasFailed(file: FileReference): Boolean = failedKeys.contains(keyFor(file))

    fun clear() {
        cache.evictAll()
        failedKeys.clear()
    }

    /** Raw camera extensions tagged with a subtle bottom-left `RAW` chip on rich image cards (#28). */
    val RAW_EXTENSIONS: Set<String> = setOf(
        "dng", "raw", "arw", "cr2", "cr3", "nef", "orf", "rw2", "raf", "srw", "pef"
    )

    private val HDR_NAME_REGEX = Regex("""(?i)(?:^|[^a-z0-9])hdr(?:10|10\+|plus)?(?:$|[^a-z0-9])""")

    /** Conditional bottom-left badge label (`RAW` or `HDR`) when clearly applicable (#28). */
    fun detectFormatTag(file: FileReference): String? {
        if (file.isDirectory) return null
        val ext = file.extension.trim().lowercase(Locale.ROOT)
        if (ext in RAW_EXTENSIONS) return "RAW"
        if (file.metadata["isHdr"]?.equals("true", ignoreCase = true) == true) return "HDR"
        if (HDR_NAME_REGEX.containsMatchIn(file.displayName)) return "HDR"
        return null
    }

    /** Coarse resolution tier for the top-left badge: 4K / 2K / FHD / HD (short side based). */
    fun resolutionTier(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return null
        val shortSide = min(width, height)
        return when {
            shortSide >= 2160 -> "4K"
            shortSide >= 1440 -> "2K"
            shortSide >= 1080 -> "FHD"
            shortSide >= 720 -> "HD"
            else -> null
        }
    }

    /** Compact megapixel label for the bottom-right badge, e.g. `32MP` or `2.1MP`. */
    fun megapixelLabel(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return null
        val mp = width.toLong() * height.toLong() / 1_000_000.0
        if (mp < 0.1) return null
        return if (mp >= 10.0) {
            String.format(Locale.US, "%.0fMP", mp)
        } else {
            String.format(Locale.US, "%.1fMP", mp)
        }
    }

    fun load(context: Context, file: FileReference): ImageCardMetadata? {
        val key = keyFor(file)
        cache.get(key)?.let { return it }
        if (failedKeys.contains(key)) return null

        val localPath = (file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (file.providerType == ProviderType.LOCAL) file.uriOrPath else null)
            ?.let(::normalizeLocalMediaPath)
        val isContentUri = file.uriOrPath.startsWith("content://", ignoreCase = true)

        val meta = runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            when {
                isContentUri -> context.contentResolver.openInputStream(Uri.parse(file.uriOrPath))
                    ?.use { BitmapFactory.decodeStream(it, null, opts) }
                !localPath.isNullOrBlank() -> {
                    val localFile = File(localPath)
                    if (!localFile.exists() || !localFile.canRead()) return@runCatching null
                    BitmapFactory.decodeFile(localFile.absolutePath, opts)
                }
                else -> return@runCatching null
            }
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                ImageCardMetadata(opts.outWidth, opts.outHeight)
            } else {
                // Bounds fallback via ExifInterface for formats where BitmapFactory cannot read
                // dimensions without full decoding (e.g. HEIC/RAW on older platform builds).
                val exif = runCatching {
                    if (isContentUri) {
                        context.contentResolver.openInputStream(Uri.parse(file.uriOrPath))
                            ?.use { androidx.exifinterface.media.ExifInterface(it) }
                    } else if (!localPath.isNullOrBlank()) {
                        androidx.exifinterface.media.ExifInterface(localPath)
                    } else null
                }.getOrNull()
                val ew = exif?.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_IMAGE_WIDTH, 0) ?: 0
                val eh = exif?.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_IMAGE_LENGTH, 0) ?: 0
                if (ew > 0 && eh > 0) ImageCardMetadata(ew, eh) else null
            }
        }.getOrNull()

        return if (meta != null) {
            cache.put(key, meta)
            meta
        } else {
            failedKeys.add(key)
            null
        }
    }
}

/**
 * Lightweight persistent video playback progress store for card progress bars & Resume badges (#10).
 */
data class VideoResumeProgress(
    val positionMs: Long,
    val durationMs: Long
) {
    val fraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

object VideoResumeStore {
    private const val PREFS_NAME = "openfile_video_resume"
    private const val MIN_RESUME_POSITION_MS = 3_000L
    private const val COMPLETE_THRESHOLD_FRACTION = 0.95f
    private const val MAX_STORED_ENTRIES = 200

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    internal fun storageKeyFor(uriOrPath: String): String {
        val normalized = normalizeLocalMediaPath(uriOrPath)
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return "v2_" + digest.joinToString("") { "%02x".format(it) }
    }

    fun recordProgress(context: Context, uriOrPath: String, positionMs: Long, durationMs: Long) {
        if (uriOrPath.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hashedKey = storageKeyFor(uriOrPath)
        val fraction = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f
        val shouldClear = durationMs <= 0L ||
            positionMs < MIN_RESUME_POSITION_MS ||
            fraction >= COMPLETE_THRESHOLD_FRACTION
        if (shouldClear) {
            if (prefs.contains(hashedKey) || prefs.contains(uriOrPath)) {
                prefs.edit().remove(hashedKey).remove(uriOrPath).apply()
                _revision.value += 1
            }
        } else {
            val editor = prefs.edit()
                .remove(uriOrPath)
                .putString(hashedKey, "$positionMs:$durationMs")
            val allKeys = prefs.all.keys
            if (allKeys.size >= MAX_STORED_ENTRIES) {
                allKeys.asSequence()
                    .filter { it != hashedKey }
                    .take((allKeys.size - MAX_STORED_ENTRIES + 1).coerceAtLeast(1))
                    .forEach { editor.remove(it) }
            }
            editor.apply()
            _revision.value += 1
        }
    }

    fun getProgress(context: Context, uriOrPath: String): VideoResumeProgress? {
        if (uriOrPath.isBlank()) return null
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hashedKey = storageKeyFor(uriOrPath)
        val raw = prefs.getString(hashedKey, null) ?: prefs.getString(uriOrPath, null) ?: return null
        val parts = raw.split(':')
        if (parts.size != 2) return null
        val pos = parts[0].toLongOrNull() ?: return null
        val dur = parts[1].toLongOrNull() ?: return null
        if (dur <= 0L || pos < MIN_RESUME_POSITION_MS) return null
        val progress = VideoResumeProgress(positionMs = pos, durationMs = dur)
        return if (progress.fraction >= COMPLETE_THRESHOLD_FRACTION) null else progress
    }

    fun clearProgress(context: Context, uriOrPath: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hashedKey = storageKeyFor(uriOrPath)
        if (prefs.contains(hashedKey) || prefs.contains(uriOrPath)) {
            prefs.edit().remove(hashedKey).remove(uriOrPath).apply()
            _revision.value += 1
        }
    }
}

/**
 * Lightweight cached audio duration metadata for grid & list duration badge overlays (#43).
 */
data class AudioCardMetadata(
    val durationMs: Long = 0L
) {
    val formattedDuration: String
        get() = VideoMetadataCache.formatDuration(durationMs)
}

object AudioMetadataCache {
    private val cache = LruCache<String, AudioCardMetadata>(300)
    private val failedKeys = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

    fun keyFor(file: FileReference): String =
        "audio_meta:${file.uriOrPath}:${file.lastModifiedEpochMs}:${file.sizeBytes}"

    fun get(file: FileReference): AudioCardMetadata? = cache.get(keyFor(file))

    fun hasFailed(file: FileReference): Boolean = failedKeys.contains(keyFor(file))

    fun clear() {
        cache.evictAll()
        failedKeys.clear()
    }

    fun load(context: Context, file: FileReference): AudioCardMetadata? {
        val key = keyFor(file)
        cache.get(key)?.let { return it }
        if (failedKeys.contains(key)) return null

        val localPath = (file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (file.providerType == ProviderType.LOCAL) file.uriOrPath else null)
            ?.let(::normalizeLocalMediaPath)
        val isContentUri = file.uriOrPath.startsWith("content://", ignoreCase = true)
        if (localPath == null && !isContentUri) return null

        val retriever = MediaMetadataRetriever()
        return try {
            if (localPath != null) {
                val f = File(localPath)
                if (!f.exists() || !f.canRead()) {
                    failedKeys.add(key)
                    return null
                }
                retriever.setDataSource(localPath)
            } else {
                retriever.setDataSource(context, Uri.parse(file.uriOrPath))
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durationMs <= 0L) {
                failedKeys.add(key)
                null
            } else {
                val meta = AudioCardMetadata(durationMs = durationMs)
                cache.put(key, meta)
                meta
            }
        } catch (_: Exception) {
            failedKeys.add(key)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}

/**
 * Persistent audio playback resume store mirroring [VideoResumeStore] (#43).
 */
object AudioResumeStore {
    private const val PREFS_NAME = "openfile_audio_resume"
    private const val MIN_RESUME_POSITION_MS = 3_000L
    private const val COMPLETE_THRESHOLD_FRACTION = 0.95f
    private const val MAX_STORED_ENTRIES = 200

    @Volatile
    var resumeEnabled: Boolean = true

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    internal fun storageKeyFor(uriOrPath: String): String =
        VideoResumeStore.storageKeyFor(uriOrPath)

    fun recordProgress(context: Context, uriOrPath: String, positionMs: Long, durationMs: Long) {
        if (uriOrPath.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hashedKey = storageKeyFor(uriOrPath)
        val fraction = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f
        val shouldClear = durationMs <= 0L ||
            positionMs < MIN_RESUME_POSITION_MS ||
            fraction >= COMPLETE_THRESHOLD_FRACTION
        if (shouldClear) {
            if (prefs.contains(hashedKey)) {
                prefs.edit().remove(hashedKey).apply()
                _revision.value += 1
            }
        } else {
            val editor = prefs.edit().putString(hashedKey, "$positionMs:$durationMs")
            val allKeys = prefs.all.keys
            if (allKeys.size >= MAX_STORED_ENTRIES) {
                allKeys.asSequence()
                    .filter { it != hashedKey }
                    .take((allKeys.size - MAX_STORED_ENTRIES + 1).coerceAtLeast(1))
                    .forEach { editor.remove(it) }
            }
            editor.apply()
            _revision.value += 1
        }
    }

    fun getProgress(context: Context, uriOrPath: String): VideoResumeProgress? {
        if (uriOrPath.isBlank()) return null
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(storageKeyFor(uriOrPath), null) ?: return null
        val parts = raw.split(':')
        if (parts.size != 2) return null
        val pos = parts[0].toLongOrNull() ?: return null
        val dur = parts[1].toLongOrNull() ?: return null
        if (dur <= 0L || pos < MIN_RESUME_POSITION_MS) return null
        val progress = VideoResumeProgress(positionMs = pos, durationMs = dur)
        return if (progress.fraction >= COMPLETE_THRESHOLD_FRACTION) null else progress
    }

    fun clearProgress(context: Context, uriOrPath: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hashedKey = storageKeyFor(uriOrPath)
        if (prefs.contains(hashedKey)) {
            prefs.edit().remove(hashedKey).apply()
            _revision.value += 1
        }
    }
}

/**
 * Visual tile inside a smart 1-to-4 item folder collage preview.
 */
sealed class FolderCollageTile {
    data class Thumbnail(val bitmap: ImageBitmap) : FolderCollageTile()
    data class FileIcon(val extension: String, val displayName: String) : FolderCollageTile()
    data class Subfolder(val name: String) : FolderCollageTile()
}

/**
 * Computed collage representation for a directory:
 * - Empty folder (`isEmpty == true`): render a full-size folder icon.
 * - Loose files only: up to 4 file thumbnails/icons on top of the folder.
 * - Mixed loose files + subfolders: combined collage with both file thumbnails/icons and subfolder icons.
 * - Subfolders only: 1..4 subfolder icons (capped at 4 for >= 4 subfolders) so nested folders are obvious.
 */
data class FolderCollageSummary(
    val tiles: List<FolderCollageTile>,
    val looseFileCount: Int,
    val subfolderCount: Int
) {
    val isEmpty: Boolean get() = looseFileCount == 0 && subfolderCount == 0
}

/**
 * 4-item smart folder collage cache supporting loose media/non-media files, mixed file+subfolder
 * collages, subfolder-only collages (1..4 folder icons), and empty folder detection (#11).
 */
object FolderCollageCache {
    private val summaryCache = object : LruCache<String, FolderCollageSummary>(160) {}
    private const val MAX_COLLAGE_ITEMS = 4
    private const val MAX_SCAN_ENTRIES = 64

    fun keyFor(
        folder: FileReference,
        customPhotoPaths: List<String> = emptyList(),
        includePdfThumbnails: Boolean = true,
        showHiddenFiles: Boolean = false
    ): String {
        val customSuffix = if (customPhotoPaths.isEmpty()) "" else ":custom=${customPhotoPaths.joinToString("|")}"
        val pdfSuffix = if (includePdfThumbnails) ":pdf1" else ":pdf0"
        val hiddenSuffix = if (showHiddenFiles) ":h1" else ":h0"
        return "folder_collage_v2:${folder.uriOrPath}:${folder.lastModifiedEpochMs}:${folder.metadata["childCount"].orEmpty()}$customSuffix$pdfSuffix$hiddenSuffix"
    }

    fun getSummary(
        folder: FileReference,
        customPhotoPaths: List<String> = emptyList(),
        includePdfThumbnails: Boolean = true,
        showHiddenFiles: Boolean = false
    ): FolderCollageSummary? =
        summaryCache.get(keyFor(folder, customPhotoPaths, includePdfThumbnails, showHiddenFiles))

    fun get(folder: FileReference): List<ImageBitmap>? =
        summaryCache.get(keyFor(folder))?.tiles?.mapNotNull { (it as? FolderCollageTile.Thumbnail)?.bitmap }

    fun isEmpty(folder: FileReference): Boolean = summaryCache.get(keyFor(folder))?.isEmpty == true

    fun clear() {
        summaryCache.evictAll()
    }

    fun invalidate(folderPath: String) {
        val normalized = normalizeLocalMediaPath(folderPath).trimEnd('/')
        if (normalized.isEmpty()) return
        val prefix = "folder_collage_v2:$normalized:"
        val nestedPrefix = "folder_collage_v2:$normalized/"
        val snapshot = summaryCache.snapshot()
        for (k in snapshot.keys) {
            if (k.startsWith(prefix) || k.startsWith(nestedPrefix)) {
                summaryCache.remove(k)
            }
        }
    }

    /**
     * Lists selectable images and videos inside a folder for the "Customize Folder" photo picker.
     */
    fun listSelectableMediaInFolder(folderPath: String, maxItems: Int = 60): List<File> {
        val dir = File(folderPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return emptyList()
        return runCatching { dir.listFiles() }.getOrNull().orEmpty()
            .asSequence()
            .filter { f ->
                f.isFile && f.canRead() && !f.name.startsWith(".") && run {
                    val ext = f.extension.lowercase()
                    ext in FileCategory.IMAGES.extensions || ext in FileCategory.VIDEOS.extensions
                }
            }
            .sortedByDescending { it.lastModified() }
            .take(maxItems)
            .toList()
    }

    /**
     * Pure slot-allocation helper deciding how many loose-file vs subfolder tiles appear in the
     * 1-to-4 cell collage so mixed folders always display both loose files and subfolders.
     * Returns Pair(looseFileSlots, subfolderSlots).
     */
    fun allocateCollageSlots(looseFileCount: Int, subfolderCount: Int): Pair<Int, Int> {
        val files = looseFileCount.coerceAtLeast(0)
        val dirs = subfolderCount.coerceAtLeast(0)
        return when {
            files == 0 && dirs == 0 -> 0 to 0
            files == 0 -> 0 to min(dirs, MAX_COLLAGE_ITEMS)
            dirs == 0 -> min(files, MAX_COLLAGE_ITEMS) to 0
            else -> {
                val maxFilesFirst = min(files, MAX_COLLAGE_ITEMS - 1)
                val dirSlots = min(dirs, max(1, MAX_COLLAGE_ITEMS - maxFilesFirst))
                val fileSlots = min(files, MAX_COLLAGE_ITEMS - dirSlots)
                fileSlots to dirSlots
            }
        }
    }

    fun loadSummary(
        context: Context,
        folder: FileReference,
        showHiddenFiles: Boolean = false,
        targetPx: Int = 160,
        customPhotoPaths: List<String> = emptyList(),
        includePdfThumbnails: Boolean = true
    ): FolderCollageSummary {
        val key = keyFor(folder, customPhotoPaths, includePdfThumbnails)
        summaryCache.get(key)?.let { return it }

        if (customPhotoPaths.isNotEmpty()) {
            val customTiles = mutableListOf<FolderCollageTile>()
            for (rawPath in customPhotoPaths.take(MAX_COLLAGE_ITEMS)) {
                val thumb: ImageBitmap? = if (rawPath.startsWith("content://")) {
                    decodeContentUriThumbnail(context, rawPath, targetPx)
                } else {
                    val f = File(rawPath)
                    if (!f.exists() || !f.canRead()) {
                        null
                    } else {
                        val ext = f.extension.lowercase()
                        when {
                            ext in FileCategory.IMAGES.extensions -> decodeImageThumbnail(f, targetPx)
                            ext in FileCategory.VIDEOS.extensions -> {
                                val ref = childToRef(f, f.parent ?: folder.uriOrPath)
                                MediaThumbnailCache.loadVideoThumbnail(context, ref, targetPx = targetPx)
                            }
                            else -> decodeImageThumbnail(f, targetPx)
                        }
                    }
                }
                if (thumb != null) {
                    customTiles.add(FolderCollageTile.Thumbnail(thumb))
                }
            }
            if (customTiles.isNotEmpty()) {
                val summary = FolderCollageSummary(
                    tiles = customTiles,
                    looseFileCount = customTiles.size,
                    subfolderCount = 0
                )
                summaryCache.put(key, summary)
                return summary
            }
        }

        if (!folder.isDirectory || folder.providerType != ProviderType.LOCAL) {
            val empty = FolderCollageSummary(emptyList(), 0, 0)
            summaryCache.put(key, empty)
            return empty
        }

        val dir = File(folder.uriOrPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
            val empty = FolderCollageSummary(emptyList(), 0, 0)
            summaryCache.put(key, empty)
            return empty
        }

        val rawChildren = runCatching { dir.listFiles() }.getOrNull().orEmpty()
            .filter { it.canRead() && (showHiddenFiles || !it.name.startsWith(".")) }

        val looseFiles = rawChildren
            .asSequence()
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .take(MAX_SCAN_ENTRIES)
            .toList()

        val subfolders = rawChildren
            .asSequence()
            .filter { it.isDirectory }
            .sortedByDescending { it.lastModified() }
            .take(MAX_COLLAGE_ITEMS)
            .toList()

        val totalLooseCount = rawChildren.count { it.isFile }
        val totalSubfolderCount = rawChildren.count { it.isDirectory }
        val (fileSlots, dirSlots) = allocateCollageSlots(totalLooseCount, totalSubfolderCount)

        val tiles = mutableListOf<FolderCollageTile>()

        if (fileSlots > 0) {
            // Prefer visual media thumbnails first (including PDF page-1 previews when enabled),
            // then fall back to crisp file-type tiles for non-media files
            val mediaFiles = looseFiles.filter { f ->
                val ext = f.extension.lowercase()
                ext in FileCategory.IMAGES.extensions ||
                    ext in FileCategory.VIDEOS.extensions ||
                    ext in FileCategory.AUDIO.extensions ||
                    ext == "epub" ||
                    ext == "docx" ||
                    (includePdfThumbnails && ext == "pdf")
            }
            val otherFiles = looseFiles.filterNot { f ->
                val ext = f.extension.lowercase()
                ext in FileCategory.IMAGES.extensions ||
                    ext in FileCategory.VIDEOS.extensions ||
                    ext in FileCategory.AUDIO.extensions ||
                    ext == "epub" ||
                    ext == "docx" ||
                    (includePdfThumbnails && ext == "pdf")
            }

            for (child in mediaFiles) {
                if (tiles.size >= fileSlots) break
                val ext = child.extension.lowercase()
                val thumb: ImageBitmap? = when {
                    ext in FileCategory.IMAGES.extensions -> decodeImageThumbnail(child, targetPx)
                    ext in FileCategory.VIDEOS.extensions -> {
                        val ref = childToRef(child, folder.uriOrPath)
                        MediaThumbnailCache.loadVideoThumbnail(context, ref, targetPx = targetPx)
                    }
                    ext in FileCategory.AUDIO.extensions -> {
                        val ref = childToRef(child, folder.uriOrPath)
                        MediaThumbnailCache.loadAudioThumbnail(context, ref, targetPx = targetPx)
                    }
                    ext == "epub" -> {
                        val ref = childToRef(child, folder.uriOrPath)
                        MediaThumbnailCache.loadEpubThumbnail(context, ref, targetPx = targetPx)
                    }
                    ext == "docx" -> {
                        val ref = childToRef(child, folder.uriOrPath)
                        MediaThumbnailCache.loadDocxThumbnail(context, ref, targetPx = targetPx)
                    }
                    includePdfThumbnails && ext == "pdf" -> {
                        val ref = childToRef(child, folder.uriOrPath)
                        MediaThumbnailCache.loadPdfThumbnail(context, ref, targetPx = targetPx)
                    }
                    else -> null
                }
                if (thumb != null) {
                    tiles.add(FolderCollageTile.Thumbnail(thumb))
                } else {
                    tiles.add(FolderCollageTile.FileIcon(ext, child.name))
                }
            }
            for (child in otherFiles) {
                if (tiles.size >= fileSlots) break
                tiles.add(FolderCollageTile.FileIcon(child.extension.lowercase(), child.name))
            }
        }

        if (dirSlots > 0) {
            for (sub in subfolders.take(dirSlots)) {
                tiles.add(FolderCollageTile.Subfolder(sub.name))
            }
        }

        val summary = FolderCollageSummary(
            tiles = tiles.take(MAX_COLLAGE_ITEMS),
            looseFileCount = totalLooseCount,
            subfolderCount = totalSubfolderCount
        )
        summaryCache.put(key, summary)
        return summary
    }

    fun load(
        context: Context,
        folder: FileReference,
        showHiddenFiles: Boolean = false,
        targetPx: Int = 160
    ): List<ImageBitmap> = loadSummary(context, folder, showHiddenFiles, targetPx)
        .tiles
        .mapNotNull { (it as? FolderCollageTile.Thumbnail)?.bitmap }

    private fun childToRef(child: File, parentPath: String): FileReference = FileReference(
        providerType = ProviderType.LOCAL,
        uriOrPath = child.absolutePath,
        displayName = child.name,
        parentUriOrPath = parentPath,
        isDirectory = false,
        sizeBytes = child.length(),
        lastModifiedEpochMs = child.lastModified()
    )

    private fun decodeImageThumbnail(file: File, targetPx: Int): ImageBitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val sample = MediaThumbnailCache.calculateInSampleSize(bounds, targetPx, targetPx)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
        MediaThumbnailCache.centerCropToSquare(decoded, targetPx).asImageBitmap()
    }.getOrNull()

    private fun decodeContentUriThumbnail(context: Context, uriString: String, targetPx: Int): ImageBitmap? = runCatching {
        val uri = android.net.Uri.parse(uriString)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val sample = MediaThumbnailCache.calculateInSampleSize(bounds, targetPx, targetPx)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return@runCatching null
        MediaThumbnailCache.centerCropToSquare(decoded, targetPx).asImageBitmap()
    }.getOrNull()
}

/**
 * Lightweight multi-frame extractor for sequential animated video thumbnails (#14).
 */
object VideoAnimatedFramesCache {
    private val cache = object : LruCache<String, List<ImageBitmap>>(40) {}
    private val failedKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val sampleFractions = floatArrayOf(0.15f, 0.40f, 0.65f, 0.85f)

    fun keyFor(file: FileReference): String =
        "vid_anim:${file.uriOrPath}:${file.lastModifiedEpochMs}:${file.sizeBytes}"

    fun get(file: FileReference): List<ImageBitmap>? = cache.get(keyFor(file))

    fun clear() {
        cache.evictAll()
        failedKeys.clear()
    }

    fun loadFrames(context: Context, file: FileReference, targetPx: Int = 240): List<ImageBitmap> {
        val key = keyFor(file)
        cache.get(key)?.let { return it }
        if (failedKeys.contains(key)) return emptyList()

        val localPath = file.metadata["localBackingPath"]
            ?: if (file.providerType == ProviderType.LOCAL) file.uriOrPath else null
        val isContentUri = file.uriOrPath.startsWith("content://")

        val frames = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                when {
                    isContentUri -> retriever.setDataSource(context, Uri.parse(file.uriOrPath))
                    !localPath.isNullOrBlank() -> {
                        val localFile = File(localPath)
                        if (!localFile.exists() || !localFile.canRead()) return@runCatching emptyList()
                        retriever.setDataSource(localFile.absolutePath)
                    }
                    else -> return@runCatching emptyList()
                }
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                if (durationMs < 1_500L) return@runCatching emptyList()

                val out = mutableListOf<ImageBitmap>()
                for (fraction in sampleFractions) {
                    val timeUs = (durationMs * fraction * 1000f).toLong().coerceAtLeast(0L)
                    val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            targetPx,
                            targetPx
                        ) ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } else {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                    if (bmp != null) {
                        out.add(MediaThumbnailCache.centerCropToSquare(bmp, targetPx).asImageBitmap())
                    }
                }
                out.toList()
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrDefault(emptyList())

        return if (frames.size >= 2) {
            cache.put(key, frames)
            frames
        } else {
            failedKeys.add(key)
            emptyList()
        }
    }
}

/**
 * Dynamic cover-art palette & fast software blur engine for Now Playing (#15).
 */
data class CoverArtPalette(
    val accent: Color,
    val onAccent: Color,
    val surfaceTint: Color,
    val backdropTint: Color
)

object CoverArtThemeEngine {
    private val paletteCache = object : LruCache<String, CoverArtPalette>(64) {}
    private val blurCache = object : LruCache<String, ImageBitmap>(16) {}

    fun clear() {
        paletteCache.evictAll()
        blurCache.evictAll()
    }

    fun invalidateContaining(uriOrPath: String) {
        paletteCache.snapshot().keys
            .filter { it.contains(uriOrPath) }
            .forEach { paletteCache.remove(it) }
        blurCache.snapshot().keys
            .filter { it.contains(uriOrPath) }
            .forEach { blurCache.remove(it) }
    }

    fun getOrExtractPalette(cacheKey: String, image: ImageBitmap): CoverArtPalette {
        paletteCache.get(cacheKey)?.let { return it }
        val extracted = extractPalette(image.asAndroidBitmap())
        paletteCache.put(cacheKey, extracted)
        return extracted
    }

    fun getOrCreateBlurredBackdrop(cacheKey: String, image: ImageBitmap): ImageBitmap {
        blurCache.get(cacheKey)?.let { return it }
        val blurred = createBlurredBackdrop(image.asAndroidBitmap()).asImageBitmap()
        blurCache.put(cacheKey, blurred)
        return blurred
    }

    /**
     * Extracts a vibrant, readable accent color and matching dark surface tint from cover art.
     * Guarantees WCAG-friendly contrast for button foregrounds.
     */
    fun extractPalette(source: Bitmap): CoverArtPalette {
        val sample = Bitmap.createScaledBitmap(source, 24, 24, true)
        val pixels = IntArray(24 * 24)
        sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)
        if (sample !== source) sample.recycle()

        val hsv = FloatArray(3)
        // 12 hue buckets (30 degrees each) to find the strongest chromatic theme color
        val bucketWeight = FloatArray(12)
        val bucketR = FloatArray(12)
        val bucketG = FloatArray(12)
        val bucketB = FloatArray(12)
        var sumR = 0f
        var sumG = 0f
        var sumB = 0f
        var count = 0

        for (px in pixels) {
            val r = AndroidColor.red(px)
            val g = AndroidColor.green(px)
            val b = AndroidColor.blue(px)
            sumR += r
            sumG += g
            sumB += b
            count++

            AndroidColor.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            if (sat >= 0.22f && value in 0.18f..0.95f) {
                val idx = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                val weight = sat * sat * (0.4f + value)
                bucketWeight[idx] += weight
                bucketR[idx] += r * weight
                bucketG[idx] += g * weight
                bucketB[idx] += b * weight
            }
        }

        var bestIdx = -1
        var bestWeight = 0f
        for (i in 0 until 12) {
            if (bucketWeight[i] > bestWeight) {
                bestWeight = bucketWeight[i]
                bestIdx = i
            }
        }

        val baseArgb = if (bestIdx >= 0 && bestWeight > 0.15f) {
            val w = bucketWeight[bestIdx]
            AndroidColor.rgb(
                (bucketR[bestIdx] / w).roundToInt().coerceIn(0, 255),
                (bucketG[bestIdx] / w).roundToInt().coerceIn(0, 255),
                (bucketB[bestIdx] / w).roundToInt().coerceIn(0, 255)
            )
        } else if (count > 0) {
            AndroidColor.rgb(
                (sumR / count).roundToInt().coerceIn(0, 255),
                (sumG / count).roundToInt().coerceIn(0, 255),
                (sumB / count).roundToInt().coerceIn(0, 255)
            )
        } else {
            0xFF8B5CF6.toInt()
        }

        // Lift brightness into a pleasant, vivid accent range for dark backdrops
        val accentHsv = FloatArray(3)
        AndroidColor.colorToHSV(baseArgb, accentHsv)
        accentHsv[1] = accentHsv[1].coerceIn(0.32f, 0.85f)
        accentHsv[2] = accentHsv[2].coerceIn(0.72f, 0.96f)
        val accentColor = Color(AndroidColor.HSVToColor(accentHsv))

        // Choose dark or light icon/text color on top of the accent button for clear contrast
        val onAccent = if (accentColor.luminance() > 0.42f) Color(0xFF141218) else Color.White

        // Deep tinted surface & backdrop scrim derived from the same hue
        val surfaceHsv = floatArrayOf(accentHsv[0], (accentHsv[1] * 0.55f).coerceIn(0.12f, 0.45f), 0.22f)
        val backdropHsv = floatArrayOf(accentHsv[0], (accentHsv[1] * 0.45f).coerceIn(0.10f, 0.40f), 0.10f)

        return CoverArtPalette(
            accent = accentColor,
            onAccent = onAccent,
            surfaceTint = Color(AndroidColor.HSVToColor(surfaceHsv)),
            backdropTint = Color(AndroidColor.HSVToColor(backdropHsv))
        )
    }

    /**
     * Fast two-pass separable box blur on a downscaled copy (API 24+ compatible, <2ms).
     */
    fun createBlurredBackdrop(source: Bitmap, targetSize: Int = 96, radius: Int = 7): Bitmap {
        val w = targetSize.coerceAtLeast(16)
        val h = targetSize.coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val argb = if (small.config == Bitmap.Config.ARGB_8888) small else {
            small.copy(Bitmap.Config.ARGB_8888, true).also {
                if (small !== source) small.recycle()
            }
        }
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)

        val r = radius.coerceIn(1, min(w, h) / 3)
        repeat(2) {
            boxBlurHorizontal(pixels, temp, w, h, r)
            boxBlurVertical(temp, pixels, w, h, r)
        }

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        output.setPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()
        return output
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val px = src[rowOffset + i.coerceIn(0, w - 1)]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                dst[rowOffset + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val outPx = src[rowOffset + (x - r).coerceIn(0, w - 1)]
                val inPx = src[rowOffset + (x + r + 1).coerceIn(0, w - 1)]
                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val px = src[i.coerceIn(0, h - 1) * w + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val outPx = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inPx = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }
}
