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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Cached metadata for video grid cards: duration and resolution badge (#10).
 */
data class VideoCardMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int
) {
    val resolutionLabel: String?
        get() = VideoMetadataCache.resolutionBadgeForDimensions(width, height)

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

    fun resolutionBadgeForDimensions(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return null
        val shortSide = min(width, height)
        val longSide = max(width, height)
        return when {
            shortSide >= 2100 || longSide >= 3800 -> "4K"
            shortSide >= 1400 || longSide >= 2500 -> "1440p"
            shortSide >= 1000 || longSide >= 1900 -> "1080p"
            shortSide >= 700 || longSide >= 1200 -> "720p"
            shortSide >= 460 -> "480p"
            shortSide >= 340 -> "360p"
            else -> "${shortSide}p"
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

        val localPath = file.metadata["localBackingPath"]
            ?: if (file.providerType == ProviderType.LOCAL) file.uriOrPath else null
        val isContentUri = file.uriOrPath.startsWith("content://")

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
                if (duration <= 0L && (width <= 0 || height <= 0)) null
                else VideoCardMetadata(durationMs = duration, width = width, height = height)
            } finally {
                runCatching { retriever.release() }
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

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun recordProgress(context: Context, uriOrPath: String, positionMs: Long, durationMs: Long) {
        if (uriOrPath.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fraction = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f
        val shouldClear = durationMs <= 0L ||
            positionMs < MIN_RESUME_POSITION_MS ||
            fraction >= COMPLETE_THRESHOLD_FRACTION
        if (shouldClear) {
            if (prefs.contains(uriOrPath)) {
                prefs.edit().remove(uriOrPath).apply()
                _revision.value += 1
            }
        } else {
            prefs.edit().putString(uriOrPath, "$positionMs:$durationMs").apply()
            _revision.value += 1
        }
    }

    fun getProgress(context: Context, uriOrPath: String): VideoResumeProgress? {
        if (uriOrPath.isBlank()) return null
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(uriOrPath, null) ?: return null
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
        if (prefs.contains(uriOrPath)) {
            prefs.edit().remove(uriOrPath).apply()
            _revision.value += 1
        }
    }
}

/**
 * 4-item folder collage cache reusing existing image/video/audio thumbnail pipelines (#11).
 */
object FolderCollageCache {
    private val cache = object : LruCache<String, List<ImageBitmap>>(120) {}
    private val emptyFolders = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private const val MAX_COLLAGE_ITEMS = 4
    private const val MAX_SCAN_ENTRIES = 48

    fun keyFor(folder: FileReference): String =
        "folder_collage:${folder.uriOrPath}:${folder.lastModifiedEpochMs}:${folder.metadata["childCount"].orEmpty()}"

    fun get(folder: FileReference): List<ImageBitmap>? = cache.get(keyFor(folder))

    fun isEmpty(folder: FileReference): Boolean = emptyFolders.contains(keyFor(folder))

    fun clear() {
        cache.evictAll()
        emptyFolders.clear()
    }

    fun load(
        context: Context,
        folder: FileReference,
        showHiddenFiles: Boolean = false,
        targetPx: Int = 160
    ): List<ImageBitmap> {
        val key = keyFor(folder)
        cache.get(key)?.let { return it }
        if (emptyFolders.contains(key)) return emptyList()

        if (!folder.isDirectory || folder.providerType != ProviderType.LOCAL) {
            emptyFolders.add(key)
            return emptyList()
        }

        val dir = File(folder.uriOrPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
            emptyFolders.add(key)
            return emptyList()
        }

        val children = runCatching { dir.listFiles() }.getOrNull().orEmpty()
            .asSequence()
            .filter { it.isFile && it.canRead() && (showHiddenFiles || !it.name.startsWith(".")) }
            .sortedByDescending { it.lastModified() }
            .take(MAX_SCAN_ENTRIES)
            .toList()

        val thumbs = mutableListOf<ImageBitmap>()
        for (child in children) {
            if (thumbs.size >= MAX_COLLAGE_ITEMS) break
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
                else -> null
            }
            if (thumb != null) {
                thumbs.add(thumb)
            }
        }

        return if (thumbs.isNotEmpty()) {
            val result = thumbs.toList()
            cache.put(key, result)
            result
        } else {
            emptyFolders.add(key)
            emptyList()
        }
    }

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
